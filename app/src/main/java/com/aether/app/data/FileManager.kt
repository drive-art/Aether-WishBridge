package com.aether.app.data

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.aether.app.tools.SecretRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * File management for user-facing operations:
 * - Plus menu: Photo/File/Camera/Clipboard
 * - Share target from other apps
 * - Result cards with preview, save/share/open actions
 * - Before/after photo slider
 * - Auto-save to Download/Aletheia with human names
 * - Path only on long press
 * - "Take all as archive" button
 */
class FileManager(
    private val context: Context,
    private val container: com.aether.app.AppContainer,
) {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val fileMutex = Mutex()
    private val _recentFiles = MutableStateFlow<List<ManagedFile>>(emptyList())
    val recentFiles = _recentFiles.asStateFlow()

    private val downloadDir by lazy {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Aletheia")
        if (!dir.exists()) dir.mkdirs()
        dir
    }

    /** Pick file from storage (plus menu -> File). */
    suspend fun pickFile(activity: Activity, requestCode: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        activity.startActivityForResult(intent, requestCode)
    }

    /** Pick photo from gallery (plus menu -> Photo). */
    suspend fun pickPhoto(activity: Activity, requestCode: Int) {
        val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        activity.startActivityForResult(intent, requestCode)
    }

    /** Take photo with camera (plus menu -> Camera). */
    suspend fun takePhoto(activity: Activity, requestCode: Int): Uri? {
        return withContext(Dispatchers.IO) {
            val file = createImageFile()
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file,
                )
            } else {
                android.net.Uri.fromFile(file)
            }

            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            activity.startActivityForResult(intent, requestCode)
            uri
        }
    }

    /** Handle paste from clipboard (plus menu -> Clipboard). */
    suspend fun pasteFromClipboard(): ClipData? {
        return withContext(Dispatchers.Main) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            if (clipboard.hasPrimaryClip()) {
                clipboard.primaryClip
            } else null
        }
    }

    /** Handle shared files from other apps. */
    suspend fun handleSharedContent(intent: Intent): List<ManagedFile> {
        return withContext(Dispatchers.IO) {
            val files = mutableListOf<ManagedFile>()

            if (intent.action == Intent.ACTION_SEND) {
                intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { uri ->
                    files += processUri(uri)
                }
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.forEach { uri ->
                    files += processUri(uri)
                }
            } else if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.forEach { uri ->
                    files += processUri(uri)
                }
            }

            _recentFiles.value = (files.toList() + _recentFiles.value).take(50)
            files
        }
    }

    /** Process a URI into a managed file. */
    private suspend fun processUri(uri: Uri): ManagedFile {
        val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
        val humanName = generateHumanName(mimeType, extension)

        // Copy to our download dir with human name
        val destFile = File(downloadDir, humanName)
        copyUriToFile(uri, destFile)

        val managed = ManagedFile(
            id = java.util.UUID.randomUUID().toString(),
            originalUri = uri.toString(),
            localPath = destFile.absolutePath,
            humanName = humanName,
            mimeType = mimeType,
            size = destFile.length(),
            createdAt = System.currentTimeMillis(),
            isImage = mimeType.startsWith("image/"),
        )

        _recentFiles.value = (listOf(managed) + _recentFiles.value).take(50)
        return managed
    }

    /** Copy URI content to local file. */
    private suspend fun copyUriToFile(uri: Uri, dest: File) {
        withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext
            val output = FileOutputStream(dest)
            input.copyTo(output)
            input.close()
            output.close()
        }
    }

    /** Generate human-readable filename. */
    private fun generateHumanName(mimeType: String, extension: String?): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val prefix = when {
            mimeType.startsWith("image/") -> "IMG_"
            mimeType.startsWith("video/") -> "VID_"
            mimeType.startsWith("audio/") -> "AUD_"
            mimeType.startsWith("text/") -> "TXT_"
            else -> "FILE_"
        }
        val ext = extension?.let { ".${it}" } ?: ""
        return "${prefix}${timestamp}${ext}"
    }

    /** Create image file for camera capture. */
    private fun createImageFile(): File {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        return File(downloadDir, "IMG_${timestamp}.jpg")
    }

    /** Save file with before/after comparison. */
    suspend fun saveWithComparison(
        originalUri: Uri,
        modifiedBytes: ByteArray,
        operationName: String,
    ): ComparisonResult {
        return withContext(Dispatchers.IO) {
            val originalFile = File(downloadDir, "ORIG_${generateHumanName("image/jpeg", "jpg")}")
            val modifiedFile = File(downloadDir, "MOD_${generateHumanName("image/jpeg", "jpg")}")

            copyUriToFile(originalUri, originalFile)
            FileOutputStream(modifiedFile).use { it.write(modifiedBytes) }

            ComparisonResult(
                originalPath = originalFile.absolutePath,
                modifiedPath = modifiedFile.absolutePath,
                operationName = operationName,
                timestamp = System.currentTimeMillis(),
            )
        }
    }

    /** Create archive of all recent files. */
    suspend fun createArchive(): File {
        return fileMutex.withLock {
            val archiveFile = File(downloadDir, "Aletheia_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}.zip")
            val zipOut = ZipOutputStream(FileOutputStream(archiveFile))

            for (file in _recentFiles.value) {
                val srcFile = File(file.localPath)
                if (srcFile.exists()) {
                    zipOut.putNextEntry(ZipEntry(file.humanName))
                    FileInputStream(srcFile).use { it.copyTo(zipOut) }
                    zipOut.closeEntry()
                }
            }

            zipOut.close()
            archiveFile
        }
    }

    /** Get file path (only on long press). */
    suspend fun getFilePath(fileId: String): String? {
        return _recentFiles.value.firstOrNull { it.id == fileId }?.localPath
    }

    /** Delete a managed file. */
    suspend fun deleteFile(fileId: String) {
        fileMutex.withLock {
            val file = _recentFiles.value.firstOrNull { it.id == fileId }
            file?.let { File(it.localPath).delete() }
            _recentFiles.value = _recentFiles.value.filter { it.id != fileId }
        }
    }
}

/** Managed file with human-friendly info. */
@kotlinx.serialization.Serializable
data class ManagedFile(
    val id: String,
    val originalUri: String,
    val localPath: String,
    val humanName: String,
    val mimeType: String,
    val size: Long,
    val createdAt: Long,
    val isImage: Boolean,
) {
    val displayName: String = humanName
    val displaySize: String = formatSize(size)
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "${bytes}B"
    if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0)
    return String.format("%.1f MB", bytes / (1024.0 * 1024))
}

/** Before/after comparison result. */
@kotlinx.serialization.Serializable
data class ComparisonResult(
    val originalPath: String,
    val modifiedPath: String,
    val operationName: String,
    val timestamp: Long,
)
