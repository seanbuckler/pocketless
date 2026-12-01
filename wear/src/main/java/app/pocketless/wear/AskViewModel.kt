package app.pocketless.wear

import app.pocketless.protocol.AskResponse
import app.pocketless.protocol.Role
import app.pocketless.protocol.Turn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AskUiState {
    data object Idle : AskUiState
    data class Thinking(val question: String) : AskUiState
    data class Answered(val question: String, val answer: String) : AskUiState
    data class Failed(val question: String, val message: String) : AskUiState
}

/**
 * Holds one conversation in memory. Nothing is written to disk on the watch:
 * closing the app (or tapping "New") forgets it.
 */
class AskViewModel(private val asker: Asker) : ViewModel() {

    private val _state = MutableStateFlow<AskUiState>(AskUiState.Idle)
    val state: StateFlow<AskUiState> = _state.asStateFlow()

    private val turns = mutableListOf<Turn>()
    private var inFlight: Job? = null

    fun ask(question: String) {
        val text = question.trim()
        if (text.isEmpty() || inFlight?.isActive == true) return
        turns += Turn(Role.USER, text)
        _state.value = AskUiState.Thinking(text)
        inFlight = viewModelScope.launch {
            when (val response = asker.ask(turns.toList())) {
                is AskResponse.Success -> {
                    turns += Turn(Role.ASSISTANT, response.text)
                    _state.value = AskUiState.Answered(text, response.text)
                }
                is AskResponse.Failure -> {
                    // Drop the unanswered question so a retry doesn't send it twice.
                    turns.removeAt(turns.lastIndex)
                    _state.value = AskUiState.Failed(text, response.message)
                }
            }
        }
    }

    fun retry() {
        val failed = _state.value as? AskUiState.Failed ?: return
        ask(failed.question)
    }

    fun newConversation() {
        inFlight?.cancel()
        turns.clear()
        _state.value = AskUiState.Idle
    }

    /** Test hook. */
    internal fun history(): List<Turn> = turns.toList()
}
