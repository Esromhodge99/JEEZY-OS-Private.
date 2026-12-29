package com.jeezy.os

data class Turn(val role: String, val content: String)

object ChatRules {
    fun bound(turns: List<Turn>, limit: Int = 20, maxChars: Int = 16000): List<Turn> {
        require(limit > 0 && maxChars > 0)
        val result = mutableListOf<Turn>()
        var remaining = maxChars
        for (turn in turns.takeLast(limit).asReversed()) {
            if (remaining == 0) break
            val text = turn.content.takeLast(remaining)
            result.add(turn.copy(content = text))
            remaining -= text.length
        }
        return result.asReversed()
    }
    fun validConfig(endpoint: String, model: String) =
        endpoint.startsWith("https://") && model.isNotBlank()
}

enum class Phase { IDLE, RUNNING, CANCELLED, ERROR, DONE }
data class ChatState(val phase: Phase = Phase.IDLE, val message: String = "") {
    fun start() = ChatState(Phase.RUNNING)
    fun cancel() = if (phase == Phase.RUNNING) ChatState(Phase.CANCELLED) else this
    fun fail(message: String) = if (phase == Phase.RUNNING) ChatState(Phase.ERROR, message) else this
    fun done() = if (phase == Phase.RUNNING) ChatState(Phase.DONE) else this
}
