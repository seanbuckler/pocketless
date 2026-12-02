package app.pocketless.wear

import android.app.Activity
import android.app.RemoteInput
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.input.RemoteInputIntentHelper

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A fresh launch (app icon, tile, complication, or a Galaxy Home-key double press)
        // jumps straight into listening: one press, then talk.
        val listenOnStart = savedInstanceState == null
        setContent {
            MaterialTheme {
                AppScaffold {
                    PocketlessApp(listenOnStart = listenOnStart)
                }
            }
        }
    }
}

@Composable
private fun PocketlessApp(listenOnStart: Boolean) {
    val context = LocalContext.current
    val vm: AskViewModel = viewModel(
        factory = viewModelFactory { initializer { AskViewModel(PhoneRelay(context)) } },
    )
    val state by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val prompt = stringResource(R.string.voice_prompt)

    val keyboard = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            RemoteInput.getResultsFromIntent(data)?.getCharSequence(REMOTE_INPUT_KEY)?.let { vm.ask(it.toString()) }
        }
    }
    val openKeyboard = {
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(
            intent,
            listOf(RemoteInput.Builder(REMOTE_INPUT_KEY).setLabel(prompt).build()),
        )
        keyboard.launch(intent)
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { vm.ask(it) }
        }
    }
    val listen = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        try {
            voice.launch(intent)
        } catch (e: ActivityNotFoundException) {
            // No speech recognizer on this watch: fall back to the keyboard/handwriting input.
            openKeyboard()
        }
    }

    LaunchedEffect(Unit) { if (listenOnStart) listen() }
    LaunchedEffect(state) {
        if (state is AskUiState.Answered) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (state is AskUiState.Failed) haptics.performHapticFeedback(HapticFeedbackType.Reject)
    }

    AskScreen(
        state = state,
        onListen = listen,
        onType = openKeyboard,
        onRetry = vm::retry,
        onNew = vm::newConversation,
    )
}

@Composable
internal fun AskScreen(
    state: AskUiState,
    onListen: () -> Unit,
    onType: () -> Unit,
    onRetry: () -> Unit,
    onNew: () -> Unit,
) {
    val listState = rememberScalingLazyListState()
    ScreenScaffold(scrollState = listState) { contentPadding ->
        ScalingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (state) {
                AskUiState.Idle -> {
                    item { Title("Pocketless") }
                    item { Caption("Ask Claude anything") }
                    item { Wide { Button(onClick = onListen, modifier = it) { Text("Speak") } } }
                    item { Wide { FilledTonalButton(onClick = onType, modifier = it) { Text("Type") } } }
                }
                is AskUiState.Thinking -> {
                    item { Caption(state.question) }
                    item {
                        Box(Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(40.dp))
                        }
                    }
                    item { Caption("Asking Claude…") }
                }
                is AskUiState.Answered -> {
                    item { Caption(state.question) }
                    item {
                        Text(
                            text = state.answer,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = RoundInset),
                        )
                    }
                    item { Wide { Button(onClick = onListen, modifier = it) { Text("Follow up") } } }
                    item { Wide { FilledTonalButton(onClick = onNew, modifier = it) { Text("New question") } } }
                }
                is AskUiState.Failed -> {
                    item { Caption(state.question) }
                    item {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = RoundInset),
                        )
                    }
                    item { Wide { Button(onClick = onRetry, modifier = it) { Text("Try again") } } }
                    item { Wide { FilledTonalButton(onClick = onNew, modifier = it) { Text("Start over") } } }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)

@Composable
private fun Caption(text: String) = Text(
    text = text,
    modifier = Modifier.padding(horizontal = RoundInset),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
    maxLines = 3,
)

@Composable
private fun Wide(content: @Composable (Modifier) -> Unit) =
    content(remember { Modifier.fillMaxWidth().padding(horizontal = 8.dp) })

private const val REMOTE_INPUT_KEY = "question"

/** Keeps text inside the visible circle on round watches (~10% of a 225dp screen). */
private val RoundInset = 20.dp
