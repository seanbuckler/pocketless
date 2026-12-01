package app.pocketless.phone.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pocketless.phone.PocketlessApp
import app.pocketless.phone.api.CompletionResult
import app.pocketless.phone.data.ApiKeys
import app.pocketless.phone.data.ClaudeModel
import app.pocketless.phone.data.KeyStatus
import app.pocketless.phone.relay.RelayHandler
import app.pocketless.protocol.Role
import app.pocketless.protocol.Turn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface TestState {
    data object Idle : TestState
    data object Running : TestState
    data class Passed(val reply: String) : TestState
    data class Failed(val message: String) : TestState
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PocketlessApp

    val keyStatus: StateFlow<KeyStatus> = app.settings.keyStatus
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), KeyStatus(false, null))

    val model: StateFlow<ClaudeModel> = app.settings.selectedModel
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ClaudeModel.DEFAULT)

    private val _keyError = MutableStateFlow<String?>(null)
    val keyError: StateFlow<String?> = _keyError.asStateFlow()

    private val _test = MutableStateFlow<TestState>(TestState.Idle)
    val test: StateFlow<TestState> = _test.asStateFlow()

    /** Returns true when the key was accepted, so the UI can clear its text field. */
    fun saveKey(raw: String, onSaved: () -> Unit) {
        when (val v = ApiKeys.validate(raw)) {
            is ApiKeys.Validation.Invalid -> _keyError.value = v.reason
            is ApiKeys.Validation.Valid -> viewModelScope.launch {
                app.settings.saveApiKey(v.key)
                _keyError.value = null
                _test.value = TestState.Idle
                onSaved()
            }
        }
    }

    fun removeKey() = viewModelScope.launch {
        app.settings.clearApiKey()
        _test.value = TestState.Idle
    }

    fun selectModel(model: ClaudeModel) = viewModelScope.launch { app.settings.setModel(model) }

    /** Sends one real request with the saved key, exactly as the watch would. */
    fun runTest() = viewModelScope.launch {
        _test.value = TestState.Running
        val key = app.settings.apiKey()
        if (key == null) {
            _test.value = TestState.Failed("Save an API key first.")
            return@launch
        }
        val result = app.claude.complete(
            apiKey = key,
            model = app.settings.model().apiId,
            system = RelayHandler.SYSTEM_PROMPT,
            turns = listOf(Turn(Role.USER, "Say hello to me on my watch in one short sentence.")),
            maxTokens = 60,
        )
        _test.value = when (result) {
            is CompletionResult.Ok -> TestState.Passed(result.text)
            is CompletionResult.Error -> TestState.Failed(result.message)
        }
    }
}
