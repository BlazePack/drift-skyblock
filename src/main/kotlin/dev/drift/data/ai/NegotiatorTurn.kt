package dev.drift.data.ai

enum class NegotiatorAction {
    CHAT,
    AGREED,
    DECLINE,
}

data class NegotiatorTurn(
    val message: String,
    val action: NegotiatorAction,
    val agreedPrice: Double? = null,
)
