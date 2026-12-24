package com.aether.app.tools

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.aether.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.regex.Pattern

/**
 * Security hardening: log sanitization, certificate pinning, signature verification.
 */
class SecurityHardening(private val context: Context) {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    // Patterns for secrets/tokens in logs
    private val secretPatterns = listOf(
        Pattern.compile("(?:api[_-]?key|token|secret|password|auth[_-]?token|bearer)[\\\"']?\\\\s*[:=]\\\\s*[\\\"']?([a-zA-Z0-9._-]{20,})", Pattern.CASE_INSENSITIVE),
        Pattern.compile("(?:sk-|pk-)[a-zA-Z0-9]{32,}"), // OpenAI-style keys
        Pattern.compile("ghp_[a-zA-Z0-9]{36}"), // GitHub PAT
        Pattern.compile("glpat-[a-zA-Z0-9_-]{20,}"), // GitLab PAT
        Pattern.compile("xoxb-[a-zA-Z0-9-]{50,}"), // Slack bot token
        Pattern.compile("Bearer\\\\s+[a-zA-Z0-9._-]{20,}"),
        Pattern.compile("Authorization:\\\\s*[\\\"']?[a-zA-Z0-9._-]{20,}"),
    )

    // Our app's certificate fingerprint (SHA-256)
    private val expectedCertFingerprint: String by lazy { computeOwnFingerprint() }

    /** Sanitize log message by removing secrets. */
    fun sanitizeLog(message: String): String {
        var sanitized = message
        for (pattern in secretPatterns) {
            val matcher = pattern.matcher(sanitized)
            sanitized = matcher.replaceAll { "[REDACTED]" }
        }
        return sanitized
    }

    /** Sanitize a map of key-value pairs (e.g., tool arguments). */
    fun sanitizeMap(map: Map<String, Any>): Map<String, Any> {
        val sanitized = mutableMapOf<String, Any>()
        for ((key, value) in map) {
            val lowerKey = key.lowercase()
            if (lowerKey.contains("key") || lowerKey.contains("token") || lowerKey.contains("secret") ||
                lowerKey.contains("password") || lowerKey.contains("auth")) {
                sanitized[key] = "[REDACTED]"
            } else if (value is String) {
                sanitized[key] = sanitizeLog(value)
            } else if (value is Map<*, *>) {
                @Suppress("UNCHECKED_CAST")
                sanitized[key] = sanitizeMap(value as Map<String, Any>)
            } else {
                sanitized[key] = value
            }
        }
        return sanitized
    }

    /** Verify APK signature matches expected fingerprint. */
    suspend fun verifyAppSignature(apkPath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val cert = getApkCertificate(apkPath)
            val fingerprint = computeFingerprint(cert)
            return@withContext fingerprint == expectedCertFingerprint
        } catch (e: Exception) {
            Log.e("SecurityHardening", "Signature verification failed", e)
            return@withContext false
        }
    }

    /** Verify candidate APK signature. */
    suspend fun verifyCandidateSignature(apkPath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val cert = getApkCertificate(apkPath)
            val fingerprint = computeFingerprint(cert)
            // Compare with our stored fingerprint
            return@withContext fingerprint == expectedCertFingerprint
        } catch (e: Exception) {
            Log.e("SecurityHardening", "Candidate signature verification failed", e)
            return@withContext false
        }
    }

    private fun getApkCertificate(apkPath: String): X509Certificate {
        val packageManager = context.packageManager
        val packageInfo = packageManager.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: throw IllegalArgumentException("Cannot read archive $apkPath")
        val signingInfo = packageInfo.signingInfo
            ?: throw IllegalArgumentException("No signing info in archive $apkPath")
        val signatures = signingInfo.signingCertificateHistory
        return CertificateFactory.getInstance("X.509").generateCertificate(
            java.io.ByteArrayInputStream(signatures[0].toByteArray())
        ) as X509Certificate
    }

    private fun computeFingerprint(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    private fun computeOwnFingerprint(): String {
        try {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                ?: throw IllegalStateException("Cannot read own package info")
            val signingInfo = packageInfo.signingInfo
                ?: throw IllegalStateException("No signing info for own package")
            val signatures = signingInfo.signingCertificateHistory
            val cert = CertificateFactory.getInstance("X.509").generateCertificate(
                java.io.ByteArrayInputStream(signatures[0].toByteArray())
            ) as X509Certificate
            return computeFingerprint(cert)
        } catch (e: Exception) {
            Log.e("SecurityHardening", "Failed to compute own fingerprint", e)
            return ""
        }
    }

    /** Get our certificate fingerprint for external verification. */
    fun getOurFingerprint(): String = expectedCertFingerprint
}

/** Secure logger that automatically sanitizes. */
class SecureLogger(private val tag: String, private val hardening: SecurityHardening) {
    fun v(msg: String) { Log.v(tag, hardening.sanitizeLog(msg)) }
    fun d(msg: String) { Log.d(tag, hardening.sanitizeLog(msg)) }
    fun i(msg: String) { Log.i(tag, hardening.sanitizeLog(msg)) }
    fun w(msg: String) { Log.w(tag, hardening.sanitizeLog(msg)) }
    fun e(msg: String) { Log.e(tag, hardening.sanitizeLog(msg)) }
    fun e(msg: String, tr: Throwable) { Log.e(tag, hardening.sanitizeLog(msg), tr) }
    fun wtf(msg: String) { Log.wtf(tag, hardening.sanitizeLog(msg)) }
}

/** File writer that sanitizes on write. */
class SecureFileWriter(private val file: File, private val hardening: SecurityHardening) {
    private val outputStream = FileOutputStream(file, true)

    fun write(line: String) {
        val sanitized = hardening.sanitizeLog(line)
        outputStream.write("${sanitized}\n".toByteArray(StandardCharsets.UTF_8))
    }

    fun flush() { outputStream.flush() }
    fun close() { outputStream.close() }
}
