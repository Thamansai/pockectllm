package com.example.engine

import com.example.data.model.ChatTemplateStyle
import com.example.data.model.ChatTurn

object ChatTemplateFormatter {

    fun format(
        style: ChatTemplateStyle,
        systemPrompt: String,
        turns: List<ChatTurn>
    ): String {
        val cleanSystem = systemPrompt.trim()
        return when (style) {
            ChatTemplateStyle.CHATML -> formatChatMl(cleanSystem, turns)
            ChatTemplateStyle.LLAMA3 -> formatLlama3(cleanSystem, turns)
            ChatTemplateStyle.GEMMA -> formatGemma(cleanSystem, turns)
            ChatTemplateStyle.GENERIC -> formatGeneric(cleanSystem, turns)
        }
    }

    private fun formatChatMl(systemPrompt: String, turns: List<ChatTurn>): String = buildString {
        if (systemPrompt.isNotEmpty()) {
            append("<|im_start|>system\n")
            append(systemPrompt)
            append("<|im_end|>\n")
        }
        turns.forEach { turn ->
            val role = when (turn.role.lowercase()) {
                "system", "user", "assistant" -> turn.role.lowercase()
                else -> "user"
            }
            append("<|im_start|>")
            append(role)
            append("\n")
            append(turn.content.trim())
            append("<|im_end|>\n")
        }
        append("<|im_start|>assistant\n")
    }

    private fun formatLlama3(systemPrompt: String, turns: List<ChatTurn>): String = buildString {
        append("<|begin_of_text|>")
        if (systemPrompt.isNotEmpty()) {
            append("<|start_header_id|>system<|end_header_id|>\n\n")
            append(systemPrompt)
            append("<|eot_id|>")
        }
        turns.forEach { turn ->
            val role = when (turn.role.lowercase()) {
                "system", "user", "assistant" -> turn.role.lowercase()
                else -> "user"
            }
            append("<|start_header_id|>")
            append(role)
            append("<|end_header_id|>\n\n")
            append(turn.content.trim())
            append("<|eot_id|>")
        }
        append("<|start_header_id|>assistant<|end_header_id|>\n\n")
    }

    private fun formatGemma(systemPrompt: String, turns: List<ChatTurn>): String = buildString {
        var prependedSystem = false
        turns.forEach { turn ->
            val role = if (turn.role.equals("assistant", ignoreCase = true)) "model" else "user"
            append("<start_of_turn>")
            append(role)
            append("\n")
            if (role == "user" && !prependedSystem && systemPrompt.isNotEmpty()) {
                append(systemPrompt)
                append("\n\n")
                prependedSystem = true
            }
            append(turn.content.trim())
            append("<end_of_turn>\n")
        }
        append("<start_of_turn>model\n")
    }

    private fun formatGeneric(systemPrompt: String, turns: List<ChatTurn>): String = buildString {
        if (systemPrompt.isNotEmpty()) {
            append("System: ")
            append(systemPrompt)
            append("\n\n")
        }
        turns.forEach { turn ->
            val label = when (turn.role.lowercase()) {
                "system" -> "System"
                "assistant" -> "Assistant"
                else -> "User"
            }
            append(label)
            append(": ")
            append(turn.content.trim())
            append("\n\n")
        }
        append("Assistant: ")
    }

    fun stopTokens(style: ChatTemplateStyle): List<String> = when (style) {
        ChatTemplateStyle.CHATML -> listOf("<|im_end|>", "<|endoftext|>")
        ChatTemplateStyle.LLAMA3 -> listOf("<|eot_id|>", "<|end_of_text|>")
        ChatTemplateStyle.GEMMA -> listOf("<end_of_turn>")
        ChatTemplateStyle.GENERIC -> listOf("\nUser:", "\nSystem:")
    }

    fun splitThinking(raw: String): Pair<String?, String> {
        val startIdx = raw.indexOf("<think>")
        if (startIdx < 0) return null to raw
        val endIdx = raw.indexOf("</think>", startIndex = startIdx + 7)
        return if (endIdx >= 0) {
            val thinking = raw.substring(startIdx + 7, endIdx).trim()
            val after = (raw.substring(0, startIdx) + raw.substring(endIdx + 8)).trim()
            thinking.ifEmpty { null } to after
        } else {
            val thinking = raw.substring(startIdx + 7).trim()
            val before = raw.substring(0, startIdx).trim()
            thinking.ifEmpty { null } to before
        }
    }

    fun trimStopTokens(text: String, style: ChatTemplateStyle): String {
        var result = text
        for (stop in stopTokens(style)) {
            val idx = result.indexOf(stop)
            if (idx >= 0) {
                result = result.substring(0, idx)
            }
        }
        return result
    }
}
