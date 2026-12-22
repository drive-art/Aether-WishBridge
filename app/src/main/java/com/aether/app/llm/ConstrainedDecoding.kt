package com.aether.app.llm

import com.aether.app.core.ToolCallData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Constrained decoding for tool calls using GBNF/JSON Schema.
 * Ensures tool call outputs are structurally valid by construction.
 */
internal class ConstrainedDecoding(
    private val localModelManager: com.aether.app.local.LocalModelManager,
) {
    // JSON Schemas for each tool
    private val toolSchemas = mapOf(
        "read_file" to readFileSchema,
        "write_file" to writeFileSchema,
        "edit_file" to editFileSchema,
        "multi_edit" to multiEditSchema,
        "list_dir" to listDirSchema,
        "grep" to grepSchema,
        "search_files" to searchFilesSchema,
        "shell" to shellSchema,
        "file_info" to fileInfoSchema,
        "apply_patch" to applyPatchSchema,
        "git_status" to gitStatusSchema,
        "git_diff" to gitDiffSchema,
        "git_log" to gitLogSchema,
        "git_show" to gitShowSchema,
        "todo_write" to todoWriteSchema,
    )

    /** Get GBNF grammar for a tool. */
    fun getGrammar(toolName: String): String? {
        return toolSchemas[toolName]?.let { toGBNF(it) }
    }

    /** Get JSON Schema for a tool. */
    fun getJsonSchema(toolName: String): JsonObject? {
        return toolSchemas[toolName]
    }

    /** Validate tool call arguments against schema. */
    fun validateArguments(toolName: String, argumentsJson: String): ValidationResult {
        val schema = toolSchemas[toolName] ?: return ValidationResult.Valid

        return try {
            val json = Json { ignoreUnknownKeys = true }.decodeFromString<JsonElement>(argumentsJson)
            if (validateJson(json, schema)) {
                ValidationResult.Valid
            } else {
                ValidationResult.Invalid("Arguments don't match schema for $toolName")
            }
        } catch (e: Exception) {
            ValidationResult.Invalid("Invalid JSON: ${e.message}")
        }
    }

    /** Validate JSON against schema (simplified). */
    private fun validateJson(element: JsonElement, schema: JsonObject): Boolean {
        if (!schema.containsKey("type")) return true

        val type = schema["type"]?.content
        return when (type) {
            "object" -> validateObject(element, schema)
            "array" -> validateArray(element, schema)
            "string" -> element is JsonPrimitive && element.content is String
            "number" -> element is JsonPrimitive && element.content is Number
            "boolean" -> element is JsonPrimitive && element.content is Boolean
            "null" -> element is JsonPrimitive && element.content == null
            else -> true
        }
    }

    private fun validateObject(element: JsonElement, schema: JsonObject): Boolean {
        if (element !is JsonObject) return false

        val required = schema["required"]?.content?.split(",")?.map { it.trim() } ?: emptyList()
        val properties = schema["properties"]?.jsonObject ?: return true

        // Check required fields
        for (field in required) {
            if (!element.containsKey(field)) return false
        }

        // Validate each property
        for ((key, value) in element) {
            val propSchema = properties[key]?.jsonObject ?: continue
            if (!validateJson(value, propSchema)) return false
        }

        return true
    }

    private fun validateArray(element: JsonElement, schema: JsonObject): Boolean {
        if (element !is kotlinx.serialization.json.JsonArray) return false
        val itemsSchema = schema["items"]?.jsonObject ?: return true
        return element.all { validateJson(it, itemsSchema) }
    }

    /** Convert JSON Schema to GBNF grammar. */
    private fun toGBNF(schema: JsonObject): String {
        val sb = StringBuilder()
        sb.appendLine("root ::= object")
        sb.appendLine()

        if (schema.containsKey("properties")) {
            val props = schema["properties"]?.jsonObject ?: return sb.toString()
            for ((key, value) in props) {
                val propSchema = value.jsonObject
                sb.appendLine("$key ::= ${jsonTypeToGBNF(propSchema)}")
            }
        }

        return sb.toString()
    }

    private fun jsonTypeToGBNF(schema: JsonObject?): String {
        val type = schema?.get("type")?.content ?: "string"
        return when (type) {
            "string" -> "\"[^\"]*\""
            "number" -> "[0-9]+(\\.[0-9]+)?"
            "boolean" -> "true | false"
            "array" -> "[ ws* (value (ws* ',' ws* value)*)? ws* ]"
            "object" -> "{ ws* (member (ws* ',' ws* member)*)? ws* }"
            else -> "value"
        }
    }

    // Tool schemas
    private val readFileSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "offset" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1))),
            "limit" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1))),
        )),
        "required" to JsonPrimitive("path"),
    ))

    private val writeFileSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "content" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
        )),
        "required" to JsonPrimitive("path,content"),
    ))

    private val editFileSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "old_string" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "new_string" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "replace_all" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
        )),
        "required" to JsonPrimitive("path,old_string,new_string"),
    ))

    private val multiEditSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "edits" to JsonObject(mapOf(
                "type" to JsonPrimitive("array"),
                "items" to JsonObject(mapOf(
                    "type" to JsonPrimitive("object"),
                    "properties" to JsonObject(mapOf(
                        "old_string" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
                        "new_string" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
                        "replace_all" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
                    )),
                    "required" to JsonPrimitive("old_string,new_string"),
                )),
            )),
        )),
        "required" to JsonPrimitive("path,edits"),
    ))

    private val listDirSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "offset" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1))),
            "limit" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1))),
            "recursive" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
        )),
        "required" to JsonPrimitive("path"),
    ))

    private val grepSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "pattern" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "include" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "offset" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1))),
            "limit" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1))),
        )),
        "required" to JsonPrimitive("pattern"),
    ))

    private val searchFilesSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "pattern" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "offset" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1))),
            "limit" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1))),
            "recursive" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
        )),
        "required" to JsonPrimitive("pattern"),
    ))

    private val shellSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "command" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "cwd" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "timeout_seconds" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1), "maximum" to JsonPrimitive(600))),
        )),
        "required" to JsonPrimitive("command"),
    ))

    private val fileInfoSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
        )),
        "required" to JsonPrimitive("path"),
    ))

    private val applyPatchSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "patch" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "dry_run" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
        )),
        "required" to JsonPrimitive("patch"),
    ))

    private val gitStatusSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
        )),
    ))

    private val gitDiffSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "staged" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
        )),
    ))

    private val gitLogSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "limit" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1), "maximum" to JsonPrimitive(100))),
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "stat" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
        )),
    ))

    private val gitShowSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "hash" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "no_patch" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
        )),
    ))

    private val todoWriteSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "todos" to JsonObject(mapOf(
                "type" to JsonPrimitive("array"),
                "items" to JsonObject(mapOf(
                    "type" to JsonPrimitive("object"),
                    "properties" to JsonObject(mapOf(
                        "content" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
                        "status" to JsonObject(mapOf("type" to JsonPrimitive("string"), "enum" to JsonPrimitive("pending,in_progress,completed"))),
                    )),
                    "required" to JsonPrimitive("content,status"),
                )),
            )),
        )),
        "required" to JsonPrimitive("todos"),
    ))

    sealed class ValidationResult {
        object Valid : ValidationResult()
        data class Invalid(val reason: String) : ValidationResult()
    }
}
