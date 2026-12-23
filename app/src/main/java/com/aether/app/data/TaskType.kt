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
    
    // Photo/image keywords
    if (lower.contains("photo") || lower.contains("image") || lower.contains("picture") ||
        lower.contains("screenshot") || lower.contains("scan") || lower.contains("ocr") ||
        lower.contains("visual") || lower.contains("look at this") || lower.contains("analyze this image")) {
        return TaskType.PHOTO
    }
    
    // File operation keywords
    if (lower.contains("file") || lower.contains("folder") || lower.contains("directory") ||
        lower.contains("read") && (lower.contains("file") || lower.contains("txt") || lower.contains("json") || lower.contains("xml") || lower.contains("csv")) ||
        lower.contains("write") && (lower.contains("file") || lower.contains("save")) ||
        lower.contains("search") && (lower.contains("file") || lower.contains("folder")) ||
        lower.contains("list") && (lower.contains("file") || lower.contains("folder") || lower.contains("directory")) ||
        lower.contains("organize") && (lower.contains("file") || lower.contains("folder")) ||
        lower.contains("delete") && (lower.contains("file") || lower.contains("folder")) ||
        lower.contains("copy") && (lower.contains("file") || lower.contains("folder")) ||
        lower.contains("move") && (lower.contains("file") || lower.contains("folder"))) {
        return TaskType.FILE
    }
    
    // Code keywords
    if (lower.contains("code") || lower.contains("function") || lower.contains("class") ||
        lower.contains("debug") || lower.contains("error") || lower.contains("bug") ||
        lower.contains("refactor") || lower.contains("optimize") || lower.contains("implement") ||
        lower.contains("write a") && (lower.contains("script") || lower.contains("program") || lower.contains("function") || lower.contains("class") || lower.contains("api")) ||
        lower.contains("review") && (lower.contains("code") || lower.contains("pr") || lower.contains("pull request")) ||
        lower.contains("test") && (lower.contains("unit") || lower.contains("integration") || lower.contains("e2e")) ||
        lower.contains("compile") || lower.contains("build") || lower.contains("gradle") ||
        lower.contains("maven") || lower.contains("npm") || lower.contains("yarn") ||
        lower.contains("python") || lower.contains("kotlin") || lower.contains("java") ||
        lower.contains("javascript") || lower.contains("typescript") || lower.contains("go") ||
        lower.contains("rust") || lower.contains("cpp") || lower.contains("c++") ||
        lower.contains("sql") || lower.contains("database") || lower.contains("query") ||
        lower.contains("regex") || lower.contains("api") || lower.contains("endpoint") ||
        lower.contains("frontend") || lower.contains("backend") || lower.contains("fullstack") ||
        lower.contains("react") || lower.contains("vue") || lower.contains("angular") ||
        lower.contains("spring") || lower.contains("django") || lower.contains("flask") ||
        lower.contains("express") || lower.contains("fastapi") || lower.contains("nextjs") ||
        lower.contains("docker") || lower.contains("kubernetes") || lower.contains("ci/cd") ||
        lower.contains("git") && (lower.contains("commit") || lower.contains("push") || lower.contains("pull") || lower.contains("merge") || lower.contains("branch"))) {
        return TaskType.CODE
    }
    
    // Task keywords (planning, research, multi-step)
    if (lower.contains("plan") || lower.contains("research") || lower.contains("investigate") ||
        lower.contains("analyze") || lower.contains("compare") || lower.contains("summarize") ||
        lower.contains("create a") && (lower.contains("plan") || lower.contains("project") || lower.contains("roadmap")) ||
        lower.contains("help me") && (lower.contains("plan") || lower.contains("organize") || lower.contains("structure")) ||
        lower.contains("step by step") || lower.contains("break down") || lower.contains("outline") ||
        lower.contains("strategy") || lower.contains("workflow") || lower.contains("process")) {
        return TaskType.TASK
    }
    
    // Default to question for general queries
    return TaskType.QUESTION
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
