package dev.glasscast.app.launcher.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Eye
import com.adamglin.phosphoricons.regular.EyeSlash
import dev.glasscast.app.ui.theme.GhostIconButton
import dev.glasscast.app.ui.theme.GlassColors
import dev.glasscast.app.ui.theme.SegmentedTextRow
import dev.glasscast.app.ui.theme.UnderlineField

/** Provider presets plus Base URL / Model / API key; every valid edit auto-saves via [SettingsState]. */
@Composable
internal fun AiProviderSection(state: SettingsState) {
    val draft = state.draft
    var showKey by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        SettingsSectionLabel("AI")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = SettingsInset, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Provider", color = GlassColors.TextPrimary, fontSize = 15.sp, modifier = Modifier.padding(end = 12.dp))
            SegmentedTextRow(
                options = AiPresets.map { it.name },
                selectedIndex = state.selectedPresetIndex,
                onSelect = state::selectPreset,
                compact = true,
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = SettingsInset).padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column {
                UnderlineField(
                    value = draft.baseUrl,
                    onValueChange = state::setBaseUrl,
                    label = "Base URL",
                    placeholder = "https://…/v1",
                    isError = state.urlInvalid,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next,
                    ),
                )
                if (state.urlInvalid) {
                    Text(
                        "Use an https:// URL (http:// only for local hosts)",
                        color = GlassColors.Rose,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            UnderlineField(
                value = draft.model,
                onValueChange = state::setModel,
                label = "Model",
                placeholder = "provider/model",
                isError = draft.model.isBlank(),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
            )
            UnderlineField(
                value = draft.predictModel,
                onValueChange = state::setPredictModel,
                label = "Typing prediction model",
                placeholder = "Same as Model (fast, non-thinking is best)",
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
            )
            Row(verticalAlignment = Alignment.Bottom) {
                UnderlineField(
                    value = draft.apiKey,
                    onValueChange = state::setApiKey,
                    label = "API key",
                    placeholder = "Not needed for local models",
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.weight(1f),
                )
                GhostIconButton(
                    icon = if (showKey) PhosphorIcons.Regular.EyeSlash else PhosphorIcons.Regular.Eye,
                    contentDescription = if (showKey) "Hide API key" else "Show API key",
                    onClick = { showKey = !showKey },
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}
