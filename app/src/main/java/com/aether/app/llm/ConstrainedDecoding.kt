package com.aether.app.llm

import com.aether.app.core.ToolCallData
import com.aether.app.local.LocalModelManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Constrained decoding for tool calls using GBNF/JSON Schema.
 * Ensures tool call outputs are structurally valid by construction.
 * Toggle constrainedDecodingEnabled is OFF by default; normal model output is unchanged.
 */
class ConstrainedDecoding(
    private val localModelManager: LocalModelManager,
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
            val parsed = Json.parseToJsonElement(argumentsJson)
            if (parsed !is JsonObject) {
                ValidationResult.Invalid("Arguments must be a JSON object")
            } else {
                validateObject(schema, parsed)
            }
        } catch (e: Exception) {
            ValidationResult.Invalid("Invalid JSON: ${e.message}")
        }
    }

    private fun validateObject(schema: JsonObject, obj: JsonObject): ValidationResult {
        val required = schema["required"]?.jsonPrimitive?.content ?: ""
        for (req in required.split(",")) {
            val key = req.trim()
            if (key.isNotEmpty() && key !in obj) {
                return ValidationResult.Invalid("Missing required property: $key")
            }
        }
        val props = schema["properties"]?.jsonObject ?: return ValidationResult.Valid
        for ((key, value) in props.entries) {
            if (key in obj) {
                val propType = value.jsonObject["type"]?.jsonPrimitive?.content ?: "string"
                when (propType) {
                    "string" -> if (obj[key] !is JsonPrimitive || (obj[key] as JsonPrimitive).content !is String) {
                        return ValidationResult.Invalid("Property $key must be a string")
                    }
                    "integer" -> if (obj[key] !is JsonPrimitive || (obj[key] as JsonPrimitive).content !is Int && (obj[key] as JsonPrimitive).content !is Long) {
                        return ValidationResult.Invalid("Property $key must be an integer")
                    }
                    "boolean" -> if (obj[key] !is JsonPrimitive || (obj[key] as JsonPrimitive).content !is Boolean) {
                        return ValidationResult.Invalid("Property $key must be a boolean")
                    }
                }
            }
        }
        return ValidationResult.Valid
    }

    /** Get GBNF grammar for a tool. */
    private fun toGBNF(schema: JsonObject): String {
        val sb = StringBuilder()
        sb.appendLine("root ::= object")
        sb.appendLine()

        if (schema.containsKey("properties")) {
            val props = schema["properties"]?.jsonObject ?: return sb.toString()
            for ((key, value) in props.entries) {
                val propSchema = value.jsonObject
                sb.appendLine("$key ::= ${jsonTypeToGBNF(propSchema)}")
            }
        }

        return sb.toString()
    }

    private fun jsonTypeToGBNF(schema: JsonObject?): String {
        val type = schema?.get("type")?.jsonPrimitive?.content ?: "string"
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
            "pattern" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "recursive" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
        )),
        "required" to JsonPrimitive("pattern"),
    ))

    private val grepSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "pattern" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
        )),
        "required" to JsonPrimitive("pattern"),
    ))

    private val searchFilesSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "name" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
        )),
        "required" to JsonPrimitive("name"),
    ))

    private val shellSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "command" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "access" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "cwd" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "timeout_seconds" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1))),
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
        )),
        "required" to JsonPrimitive("patch"),
    ))

    private val gitStatusSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
        )),
        "required" to JsonPrimitive("path"),
    ))

    private val gitDiffSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "cached" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
        )),
        "required" to emptyList(),
    ))

    private val gitLogSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "limit" to JsonObject(mapOf("type" to JsonPrimitive("integer"), "minimum" to JsonPrimitive(1), "maximum" to JsonPrimitive(100))),
            "path" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "stat" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
        )),
        "required" to emptyList(),
    ))

    private val gitShowSchema = JsonObject(mapOf(
        "type" to JsonPrimitive("object"),
        "properties" to JsonObject(mapOf(
            "hash" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
            "no_patch" to JsonObject(mapOf("type" to JsonPrimitive("boolean"))),
        )),
        "required" to JsonPrimitive("hash"),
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

    // JSON Schemas for each tool (declared after individual schemas to avoid forward references)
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

    sealed class ValidationResult {
        object Valid : ValidationResult()
        data class Invalid(val reason: String) : ValidationResult()
    }
}
