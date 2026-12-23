package org.foonix.core.scripting

import kotlinx.serialization.Serializable

sealed interface ScriptNode {
    data class Literal(val text: String) : ScriptNode
    data class Variable(val name: String) : ScriptNode
    data class Conditional(val children: List<ScriptNode>) : ScriptNode
    data class Dimmed(val children: List<ScriptNode>) : ScriptNode
    data class FunctionCall(val name: String, val args: List<List<ScriptNode>>) : ScriptNode
}

data class ScriptDocument(
    val source: String,
    val nodes: List<ScriptNode>,
)

@Serializable
data class FormattedSpan(
    val text: String,
    val colorHex: String? = null,
    val dimmed: Boolean = false,
)

@Serializable
data class FormatResult(
    val plainText: String,
    val spans: List<FormattedSpan>,
) {
    val isEmpty: Boolean get() = plainText.isEmpty()
}

data class FormatContext(
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val positionMs: Long = 0L,
    val listIndex: Int = 0,
    val listTotal: Int = 0,
    val nowMs: Long = System.currentTimeMillis(),
)
