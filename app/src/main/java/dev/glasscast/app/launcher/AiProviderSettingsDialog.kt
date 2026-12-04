package dev.glasscast.app.launcher

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Check
import com.adamglin.phosphoricons.regular.House
import com.adamglin.phosphoricons.regular.Keyboard
import com.adamglin.phosphoricons.regular.X
import dev.chrisbanes.haze.HazeState
import dev.glasscast.app.core.ai.AiConfig
import dev.glasscast.app.core.ai.parseAiBaseUrl
import dev.glasscast.app.core.icons.GridPreset
import dev.glasscast.app.ui.theme.GlassButton
import dev.glasscast.app.ui.theme.GlassChip
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.LocalGlassTint
import dev.glasscast.app.ui.theme.GlassIconButton
import dev.glasscast.app.ui.theme.GlassSectionLabel
import dev.glasscast.app.ui.theme.GlassShapes

private val aiPresets = listOf(
    "OpenRouter" to AiConfig(),
    "Gemini" to AiConfig("https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
    "OpenAI" to AiConfig("https://api.openai.com/v1", "gpt-4o-mini"),
    "Ollama Local" to AiConfig(
        if (Build.PRODUCT.startsWith("sdk")) "http://10.0.2.2:11434/v1" else "http://localhost:11434/v1",
        "gemma3",
    ),
)

@Composable
internal fun AiProviderSettingsDialog(
    config: AiConfig,
    hazeState: HazeState,
    keyboardEnabled: Boolean,
    gridPreset: GridPreset,
    onSelectGridPreset: (GridPreset) -> Unit,
    onOpenImeSettings: () -> Unit,
    onOpenImePicker: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onSave: (AiConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(config) }
    val endpoint = parseAiBaseUrl(draft.baseUrl)
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = GlassColors.Card,
        unfocusedContainerColor = GlassColors.Card,
        errorContainerColor = GlassColors.Rose.copy(alpha = 0.08f),
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        focusedLabelColor = LocalGlassTint.current.color,
        unfocusedLabelColor = GlassColors.TextMuted,
        errorLabelColor = GlassColors.Rose,
        cursorColor = LocalGlassTint.current.color,
    )
    val fieldShape = GlassShapes.Tile

    LauncherModal(onDismiss) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .launcherModalSurface("Settings", GlassShapes.Sheet, hazeState)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Settings", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                GlassIconButton(PhosphorIcons.Regular.X, "Close settings", onClick = onDismiss)
            }

            GlassSectionLabel("System")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (keyboardEnabled) {
                    GlassChip("Switch keyboard", onClick = onOpenImePicker, leading = PhosphorIcons.Regular.Keyboard)
                } else {
                    GlassChip(
                        "Enable keyboard",
                        onClick = onOpenImeSettings,
                        leading = PhosphorIcons.Regular.Keyboard,
                        selected = true,
                    )
                }
                GlassChip("Default launcher", onClick = onOpenHomeSettings, leading = PhosphorIcons.Regular.House)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Home grid", color = GlassColors.TextMuted, fontSize = 12.sp)
                GridPreset.entries.forEach { preset ->
                    GlassChip(
                        label = preset.label,
                        selected = gridPreset == preset,
                        compact = true,
                        role = Role.RadioButton,
                        onClick = { onSelectGridPreset(preset) },
                    )
                }
            }

            GlassSectionLabel("AI provider", Modifier.padding(top = 6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                aiPresets.forEach { (name, preset) ->
                    val selected = draft.baseUrl.trimEnd('/') == preset.baseUrl
                    GlassChip(
                        label = name,
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = {
                            draft = preset.copy(apiKey = if (selected) draft.apiKey else "")
                        },
                    )
                }
            }

            TextField(
                value = draft.baseUrl,
                onValueChange = { draft = draft.copy(baseUrl = it) },
                label = { Text("Base URL") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                isError = draft.baseUrl.isNotBlank() && endpoint == null,
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            TextField(
                value = draft.model,
                onValueChange = { draft = draft.copy(model = it) },
                label = { Text("Model") },
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            TextField(
                value = draft.apiKey,
                onValueChange = { draft = draft.copy(apiKey = it) },
                label = { Text("API Key") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                GlassButton("Cancel", onClick = onDismiss)
                GlassButton(
                    text = "Save",
                    primary = true,
                    leading = PhosphorIcons.Regular.Check,
                    enabled = endpoint != null && draft.model.isNotBlank(),
                    onClick = {
                        val previousEndpoint = parseAiBaseUrl(config.baseUrl)
                        val sameOrigin = previousEndpoint?.host.equals(endpoint?.host, ignoreCase = true) &&
                            previousEndpoint?.scheme.equals(endpoint?.scheme, ignoreCase = true) &&
                            previousEndpoint?.port == endpoint?.port
                        val key = if (sameOrigin || draft.apiKey != config.apiKey) draft.apiKey.trim() else ""
                        onSave(AiConfig(draft.baseUrl.trim().trimEnd('/'), draft.model.trim(), key))
                    },
                )
            }
        }
    }
}
