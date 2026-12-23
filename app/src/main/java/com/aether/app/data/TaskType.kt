package com.aether.app.data

import kotlinx.serialization.Serializable

@Serializable
enum class TaskType {
    /** General questions, explanations, conversations */
    QUESTION,
    /** Code tasks: write, debug, refactor, review code */
    CODE,
    /** Photo/image analysis tasks */
    PHOTO,
    /** File operations: read, write, search, organize files */
    FILE,
    /** General tasks: planning, research, multi-step operations */
    TASK
}

internal fun detectTaskType(input: String): TaskType {
    val lower = input.lowercase()
    val trimmed = lower.trim()
    
    // Photo/image keywords - check first since "analyze this image" could match code
    if (trimmed.contains("photo") || trimmed.contains("image") || trimmed.contains("picture") ||
        trimmed.contains("screenshot") || trimmed.contains("scan") || trimmed.contains("ocr") ||
        trimmed.contains("visual") || trimmed.contains("look at this") || trimmed.contains("analyze this image") ||
        trimmed.contains("describe this") || trimmed.contains("what is in this") || trimmed.contains("read this image")) {
        return TaskType.PHOTO
    }
    
    // File operation keywords - require explicit file context
    if (trimmed.contains("file") || trimmed.contains("folder") || trimmed.contains("directory") ||
        (trimmed.contains("read") && (trimmed.contains("file") || trimmed.contains("txt") || trimmed.contains("json") || trimmed.contains("xml") || trimmed.contains("csv"))) ||
        (trimmed.contains("write") && (trimmed.contains("file") || trimmed.contains("save"))) ||
        (trimmed.contains("search") && (trimmed.contains("file") || trimmed.contains("folder"))) ||
        (trimmed.contains("list") && (trimmed.contains("file") || trimmed.contains("folder") || trimmed.contains("directory"))) ||
        (trimmed.contains("organize") && (trimmed.contains("file") || trimmed.contains("folder"))) ||
        (trimmed.contains("delete") && (trimmed.contains("file") || trimmed.contains("folder"))) ||
        (trimmed.contains("copy") && (trimmed.contains("file") || trimmed.contains("folder"))) ||
        (trimmed.contains("move") && (trimmed.contains("file") || trimmed.contains("folder")))) {
        return TaskType.FILE
    }
    
    // Code keywords - strong signals
    if (trimmed.contains("code") || trimmed.contains("function") || trimmed.contains("class") ||
        trimmed.contains("debug") || trimmed.contains("error") || trimmed.contains("bug") ||
        trimmed.contains("refactor") || trimmed.contains("optimize") || trimmed.contains("implement") ||
        (trimmed.contains("write a") && (trimmed.contains("script") || trimmed.contains("program") || trimmed.contains("function") || trimmed.contains("class") || trimmed.contains("api"))) ||
        (trimmed.contains("review") && (trimmed.contains("code") || trimmed.contains("pr") || trimmed.contains("pull request"))) ||
        (trimmed.contains("test") && (trimmed.contains("unit") || trimmed.contains("integration") || trimmed.contains("e2e"))) ||
        trimmed.contains("compile") || trimmed.contains("build") || trimmed.contains("gradle") ||
        trimmed.contains("maven") || trimmed.contains("npm") || trimmed.contains("yarn") ||
        trimmed.contains("python") || trimmed.contains("kotlin") || trimmed.contains("java") ||
        trimmed.contains("javascript") || trimmed.contains("typescript") || trimmed.contains("go") ||
        trimmed.contains("rust") || trimmed.contains("cpp") || trimmed.contains("c++") ||
        trimmed.contains("sql") || trimmed.contains("database") || trimmed.contains("query") ||
        trimmed.contains("regex") || trimmed.contains("endpoint") ||
        trimmed.contains("frontend") || trimmed.contains("backend") || trimmed.contains("fullstack") ||
        trimmed.contains("react") || trimmed.contains("vue") || trimmed.contains("angular") ||
        trimmed.contains("spring") || trimmed.contains("django") || trimmed.contains("flask") ||
        trimmed.contains("express") || trimmed.contains("fastapi") || trimmed.contains("nextjs") ||
        trimmed.contains("docker") || trimmed.contains("kubernetes") || trimmed.contains("ci/cd") ||
        (trimmed.contains("git") && (trimmed.contains("commit") || trimmed.contains("push") || trimmed.contains("pull") || trimmed.contains("merge") || trimmed.contains("branch")))) {
        return TaskType.CODE
    }
    
    // Task keywords (planning, research, multi-step) - broader but lower priority
    if (trimmed.contains("plan") || trimmed.contains("research") || trimmed.contains("investigate") ||
        trimmed.contains("analyze") || trimmed.contains("compare") || trimmed.contains("summarize") ||
        (trimmed.contains("create a") && (trimmed.contains("plan") || trimmed.contains("project") || trimmed.contains("roadmap"))) ||
        (trimmed.contains("help me") && (trimmed.contains("plan") || trimmed.contains("organize") || trimmed.contains("structure"))) ||
        trimmed.contains("step by step") || trimmed.contains("break down") || trimmed.contains("outline") ||
        trimmed.contains("strategy") || trimmed.contains("workflow") || trimmed.contains("process")) {
        return TaskType.TASK
    }
    
    // Default to question for general queries - safe fallback
    return TaskType.QUESTION
}

/** Returns true if detection had low confidence (ambiguous input). */
internal fun isAmbiguous(input: String): Boolean {
    val trimmed = input.trim().lowercase()
    // Very short or generic queries
    return trimmed.length < 10 || trimmed.matches(Regex("^(hi|hello|hey|ok|thanks|thank you|yes|no|sure|why|how|what|when|where)\\W*$"))
}

internal fun taskTypeToConversationKind(type: TaskType): ConversationKind {
    return when (type) {
        TaskType.QUESTION -> ConversationKind.CHAT
        TaskType.CODE -> ConversationKind.CODE
        TaskType.PHOTO -> ConversationKind.CODE  // Photo analysis uses code tools
        TaskType.FILE -> ConversationKind.CODE   // File operations use code tools
        TaskType.TASK -> ConversationKind.CODE   // Multi-step tasks use code tools
    }
}
