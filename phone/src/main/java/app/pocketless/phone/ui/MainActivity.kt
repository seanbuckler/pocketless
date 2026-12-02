package app.pocketless.phone.ui

import android.content.Intent
import androidx.core.net.toUri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pocketless.phone.data.ClaudeModel
import app.pocketless.phone.data.KeyStatus

class MainActivity : ComponentActivity() {

    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep the API key entry screen out of screenshots, screen recordings and the recents preview.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        setContent { PocketlessTheme { SettingsScreen(viewModel) } }
    }
}

@Composable
internal fun PocketlessTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
private fun SettingsScreen(vm: SettingsViewModel) {
    val keyStatus by vm.keyStatus.collectAsStateWithLifecycle()
    val model by vm.model.collectAsStateWithLifecycle()
    val keyError by vm.keyError.collectAsStateWithLifecycle()
    val test by vm.test.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsContent(
        keyStatus = keyStatus,
        model = model,
        keyError = keyError,
        test = test,
        onSaveKey = vm::saveKey,
        onRemoveKey = { vm.removeKey() },
        onSelectModel = { vm.selectModel(it) },
        onRunTest = { vm.runTest() },
        onOpenUrl = { context.openUrl(it) },
    )
}

/** Stateless settings UI, so every state can be rendered in screenshot tests. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsContent(
    keyStatus: KeyStatus,
    model: ClaudeModel,
    keyError: String?,
    test: TestState,
    onSaveKey: (String, () -> Unit) -> Unit,
    onRemoveKey: () -> Unit,
    onSelectModel: (ClaudeModel) -> Unit,
    onRunTest: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    Scaffold(topBar = { TopAppBar(title = { Text("Pocketless") }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            StatusCard(ready = keyStatus.saved)

            Section("Anthropic API key") {
                if (keyStatus.saved) {
                    Text("Saved key ${keyStatus.hint.orEmpty()}, encrypted on this phone.")
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onRemoveKey) { Text("Remove key") }
                    }
                } else {
                    val input = rememberTextFieldState()
                    OutlinedSecureTextField(
                        state = input,
                        label = { Text("sk-ant-…") },
                        textObfuscationMode = TextObfuscationMode.Hidden,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Done,
                        ),
                        isError = keyError != null,
                        supportingText = { keyError?.let { Text(it) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(onClick = { onSaveKey(input.text.toString()) { input.clearText() } }) {
                            Text("Save key")
                        }
                        TextButton(onClick = { onOpenUrl(CONSOLE_KEYS_URL) }) { Text("Get a key") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Tip: create a separate workspace for Pocketless in the Claude Console and give it a " +
                        "monthly spend limit. If the key ever leaks, the damage is capped.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Section("Model") {
                ClaudeModel.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = option == model,
                                onClick = { onSelectModel(option) },
                                role = Role.RadioButton,
                            )
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == model, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(option.label, style = MaterialTheme.typography.bodyLarge)
                            Text(option.blurb, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Section("Test connection") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onRunTest, enabled = keyStatus.saved && test != TestState.Running) {
                        Text("Send test message")
                    }
                    if (test == TestState.Running) {
                        Spacer(Modifier.width(12.dp))
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
                when (val t = test) {
                    is TestState.Passed -> Text("✅ ${t.reply}", modifier = Modifier.padding(top = 8.dp))
                    is TestState.Failed -> Text(
                        "⚠️ ${t.message}",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    else -> Unit
                }
            }

            Section("On your watch") {
                Text(
                    "Install Pocketless on your Wear OS watch, then open it from the app list, the " +
                        "Pocketless tile, or a watch-face complication. On Galaxy watches you can also " +
                        "set it as the Home key double-press app.",
                )
            }

            Text(
                "Pocketless is an unofficial, open-source app. It is not affiliated with or endorsed by " +
                    "Anthropic. Claude is a trademark of Anthropic, PBC.",
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = { onOpenUrl(SOURCE_URL) }) { Text("Source code & privacy policy") }
        }
    }
}

@Composable
private fun StatusCard(ready: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (ready) "Ready: your watch can ask Claude" else "Add your API key to get started",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "Your key stays on this phone. The watch never sees it.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

private fun android.content.Context.openUrl(url: String) {
    startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
}

private const val CONSOLE_KEYS_URL = "https://console.anthropic.com/settings/keys"
private const val SOURCE_URL = "https://github.com/seanbuckler/pocketless"
