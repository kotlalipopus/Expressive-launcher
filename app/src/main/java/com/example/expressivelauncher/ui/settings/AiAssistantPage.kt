@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)


package com.example.expressivelauncher.ui.settings

import com.example.expressivelauncher.data.uiString

import android.Manifest
import android.content.Intent
import com.example.expressivelauncher.ai.ExpressiveSupportClient
import android.provider.Settings as SysSettings
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.expressivelauncher.LauncherViewModel
import com.example.expressivelauncher.R
import com.example.expressivelauncher.ai.AiEndpointConfig
import com.example.expressivelauncher.ai.CloudAiClient
import com.example.expressivelauncher.ai.MascotActivity
import com.example.expressivelauncher.ai.MascotEmotion
import com.example.expressivelauncher.ai.MascotExpression
import com.example.expressivelauncher.ai.MascotGaze
import com.example.expressivelauncher.ai.MascotGesture
import com.example.expressivelauncher.ai.TtsVoiceOption
import com.example.expressivelauncher.ai.VoiceController
import com.example.expressivelauncher.data.AiButtonPlacement
import com.example.expressivelauncher.data.AiCharacterStyle
import com.example.expressivelauncher.data.AiProvider
import com.example.expressivelauncher.data.Settings
import com.example.expressivelauncher.ui.assistant.MascotCharacter
import kotlinx.coroutines.launch

private data class ApiQuickPreset(
    val title: String,
    val provider: AiProvider,
    val baseUrl: String,
    val model: String,
)

private val API_PRESETS = listOf(
    ApiQuickPreset("Groq (бесплатно)", AiProvider.OPENAI_COMPAT, "https://api.groq.com/openai/v1", "qwen/qwen3.8-27b"),
    ApiQuickPreset("Cerebras (1M/день)", AiProvider.OPENAI_COMPAT, "https://api.cerebras.ai/v1", "llama-3.3-70b"),
    ApiQuickPreset("Gemini (бесплатно)", AiProvider.GEMINI, "https://generativelanguage.googleapis.com/v1beta", "gemini-3.5-flash-lite"),
    ApiQuickPreset("OpenRouter", AiProvider.OPENAI_COMPAT, "https://openrouter.ai/api/v1", "google/gemini-2.5-flash"),
    ApiQuickPreset("Mistral", AiProvider.OPENAI_COMPAT, "https://api.mistral.ai/v1", "mistral-small-latest"),
    ApiQuickPreset("DeepSeek", AiProvider.OPENAI_COMPAT, "https://api.deepseek.com/v1", "deepseek-chat"),
    ApiQuickPreset("OpenAI", AiProvider.OPENAI_COMPAT, "https://api.openai.com/v1", "gpt-4o-mini"),
    ApiQuickPreset("Claude", AiProvider.ANTHROPIC, "https://api.anthropic.com/v1", "claude-sonnet-4-20250514"),
    ApiQuickPreset("Ollama", AiProvider.OPENAI_COMPAT, "http://127.0.0.1:11434/v1", "qwen2.5:7b"),
)

@Composable
internal fun AiAssistantPage(vm: LauncherViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by vm.settings.collectAsState()
    val isRu = context.resources.configuration.locales[0].language.equals("ru", ignoreCase = true)
    fun upd(f: (Settings) -> Settings) = vm.updateSettings(f)

    // Запрашиваем доступ к микрофону, если пользователь включает голосовой вызов «Кумо»
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            upd { it.copy(aiWakeWordEnabled = true) }
        } else {
            com.example.expressivelauncher.ui.components.LauncherToast.show(context.uiString(R.string.ai_mic_denied))
        }
    }

    // Загружаем доступные голоса TTS устройства
    var voiceOptions by remember { mutableStateOf<List<TtsVoiceOption>>(emptyList()) }
    LaunchedEffect(isRu) {
        VoiceController.loadAvailableVoices(context, isRu) { voiceOptions = it }
    }

    // Живое превью персонажа: можно нажать, чтобы увидеть разные эмоции (через 3.5 сек мягко возвращается в спокойную анимацию)
    var demoIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(demoIdx) {
        if (demoIdx != 0) {
            kotlinx.coroutines.delay(3500L)
            demoIdx = 0
        }
    }
    val demoEmotions = remember {
        listOf(
            Triple(MascotEmotion.NEUTRAL, MascotGesture.NONE, 0.6f),
            Triple(MascotEmotion.HAPPY, MascotGesture.BOUNCE, 0.85f),
            Triple(MascotEmotion.EXCITED, MascotGesture.CELEBRATE, 0.92f),
            Triple(MascotEmotion.CURIOUS, MascotGesture.TILT, 0.78f),
            Triple(MascotEmotion.SURPRISED, MascotGesture.WINK, 0.85f),
            Triple(MascotEmotion.EMBARRASSED, MascotGesture.TILT, 0.86f),
            Triple(MascotEmotion.IRONIC, MascotGesture.WINK, 0.75f),
            Triple(MascotEmotion.ANGRY, MascotGesture.SHAKE, 0.82f),
            Triple(MascotEmotion.SLEEPY, MascotGesture.YAWN, 0.80f),
        )
    }
    val (emo, gest, intensity) = demoEmotions[demoIdx % demoEmotions.size]

    SettingsSection(stringResource(R.string.preview)) {
        GroupItem(onClick = { demoIdx++ }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MascotCharacter(
                    expression = MascotExpression(emo, intensity, MascotGaze.USER, gest, seq = demoIdx),
                    activity = MascotActivity.IDLE,
                    size = 96.dp,
                    style = s.aiCharacterStyle,
                    compact = false,
                    animateIdle = true,
                    onPoke = { demoIdx++ },
                )
                Text(
                    text = stringResource(R.string.ai_preview_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    SettingsSection(stringResource(R.string.ai_title)) {
        ToggleItem(
            Icons.Rounded.AutoAwesome,
            stringResource(R.string.ai_enable),
            stringResource(R.string.ai_enable_hint),
            s.aiAssistantEnabled,
        ) { v -> upd { it.copy(aiAssistantEnabled = v) } }

        ChoiceItem(
            Icons.Rounded.Palette,
            stringResource(R.string.ai_character_style),
            null,
            listOf(
                AiCharacterStyle.CLASSIC_BLUE to stringResource(R.string.ai_style_blue),
                AiCharacterStyle.DYNAMIC to stringResource(R.string.ai_style_dynamic),
            ),
            s.aiCharacterStyle,
        ) { v -> upd { it.copy(aiCharacterStyle = v) } }

        ChoiceItem(
            Icons.Rounded.Place,
            stringResource(R.string.ai_button_placement),
            null,
            listOf(
                AiButtonPlacement.SEARCH_BAR to stringResource(R.string.ai_btn_search_bar),
                AiButtonPlacement.FLOATING_CORNER to stringResource(R.string.ai_btn_floating),
                AiButtonPlacement.PAGE_INDICATOR to stringResource(R.string.ai_btn_indicator),
                AiButtonPlacement.HIDDEN to stringResource(R.string.ai_btn_hidden),
            ),
            s.aiButtonPlacement,
        ) { v -> upd { it.copy(aiButtonPlacement = v) } }
    }

    val supportStatus by ExpressiveSupportClient.status.collectAsState()
    var quotaLoadFailed by remember { mutableStateOf(false) }
    LaunchedEffect(s.aiWorkerUrl) {
        ExpressiveSupportClient.hydrateFromCache(context)
        quotaLoadFailed = ExpressiveSupportClient.refreshStatus(context, s.aiWorkerUrl).isFailure
    }
    if (supportStatus.packCredits <= 0) {
        SettingsSection(stringResource(R.string.support_free_daily_limits)) {
            GroupItem {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    if (supportStatus.loaded && !quotaLoadFailed) {
                        SupportQuotaRow(
                            stringResource(R.string.ai_usage_kumo_requests),
                            supportStatus.launcherAi
                        )
                    } else {
                        Text(
                            if (quotaLoadFailed) {
                                stringResource(R.string.ai_usage_limits_failed)
                            } else {
                                stringResource(R.string.ai_usage_limits_loading)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    SettingsSection(stringResource(R.string.ai_voice_section)) {
        ToggleItem(
            Icons.Rounded.Mic,
            stringResource(R.string.ai_auto_listen),
            stringResource(R.string.ai_auto_listen_hint),
            s.aiAutoListenOnOpen,
        ) { v -> upd { it.copy(aiAutoListenOnOpen = v) } }

        ToggleItem(
            Icons.Rounded.Hearing,
            stringResource(R.string.ai_wake_word),
            stringResource(R.string.ai_wake_word_hint),
            s.aiWakeWordEnabled,
        ) { v ->
            if (v && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                upd { it.copy(aiWakeWordEnabled = v) }
            }
        }

        ActionItem(
            icon = Icons.Rounded.AutoAwesome,
            title = stringResource(R.string.ai_system_assist),
            subtitle = stringResource(R.string.ai_system_assist_hint),
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(SysSettings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.onFailure {
                    runCatching {
                        context.startActivity(
                            Intent(SysSettings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
            },
        )

        ToggleItem(
            Icons.Rounded.RecordVoiceOver,
            stringResource(R.string.ai_voice_speak),
            stringResource(R.string.ai_voice_speak_hint),
            s.aiVoiceAutoSpeak,
        ) { v -> upd { it.copy(aiVoiceAutoSpeak = v) } }

        val voiceChoices = remember(voiceOptions) {
            listOf("" to context.uiString(R.string.ai_tts_voice_auto)) + voiceOptions.map { it.id to it.label }
        }
        ChoiceItem(
            Icons.Rounded.GraphicEq,
            stringResource(R.string.ai_tts_voice),
            null,
            voiceChoices,
            s.aiVoiceName,
        ) { v -> upd { it.copy(aiVoiceName = v) } }

        GroupItem {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val sample = stringResource(R.string.ai_tts_test_sample)
                OutlinedButton(
                    onClick = { VoiceController.previewVoice(context, sample, s.aiVoiceName) },
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.ai_tts_test),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }

    // Раздел подключения любых других ИИ по API
    SettingsSection(stringResource(R.string.ai_provider_section)) {
        ChoiceItem(
            Icons.Rounded.Hub,
            stringResource(R.string.ai_provider_label),
            null,
            listOf(
                AiProvider.CLOUDFLARE_FREE to stringResource(R.string.ai_provider_cloudflare),
                AiProvider.OPENAI_COMPAT to stringResource(R.string.ai_provider_openai),
                AiProvider.GEMINI to stringResource(R.string.ai_provider_gemini),
                AiProvider.ANTHROPIC to stringResource(R.string.ai_provider_anthropic),
            ),
            s.aiProvider,
        ) { v -> upd { it.copy(aiProvider = v) } }

        var showKey by remember { mutableStateOf(false) }
        var testing by remember { mutableStateOf(false) }
        var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

        if (s.aiProvider == AiProvider.CLOUDFLARE_FREE) {
            GroupItem {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.ai_worker_url), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.ai_worker_url_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = s.aiWorkerUrl,
                        onValueChange = { v -> upd { it.copy(aiWorkerUrl = v.trim()) } },
                        placeholder = { Text("https://ai.example.com") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            GroupItem {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(stringResource(R.string.ai_presets_label), style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (preset in API_PRESETS) {
                            AssistChip(
                                onClick = {
                                    testResult = null
                                    upd {
                                        it.copy(
                                            aiProvider = preset.provider,
                                            aiApiBaseUrl = preset.baseUrl,
                                            aiApiModel = preset.model,
                                        )
                                    }
                                },
                                label = { Text(preset.title) },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = s.aiApiBaseUrl,
                        onValueChange = { v -> testResult = null; upd { it.copy(aiApiBaseUrl = v.trim()) } },
                        label = { Text(stringResource(R.string.ai_api_base_url)) },
                        placeholder = {
                            Text(
                                when (s.aiProvider) {
                                    AiProvider.GEMINI -> "https://generativelanguage.googleapis.com/v1beta"
                                    AiProvider.ANTHROPIC -> "https://api.anthropic.com/v1"
                                    else -> "https://api.openai.com/v1"
                                },
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = s.aiApiModel,
                        onValueChange = { v -> testResult = null; upd { it.copy(aiApiModel = v.trim()) } },
                        label = { Text(stringResource(R.string.ai_api_model)) },
                        placeholder = {
                            Text(
                                when (s.aiProvider) {
                                    AiProvider.GEMINI -> "gemini-2.5-flash"
                                    AiProvider.ANTHROPIC -> "claude-sonnet-4-20250514"
                                    else -> "gpt-4o-mini"
                                },
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = s.aiApiKey,
                        onValueChange = { v -> testResult = null; upd { it.copy(aiApiKey = v.trim()) } },
                        label = { Text(stringResource(R.string.ai_api_key)) },
                        supportingText = { Text(stringResource(R.string.ai_api_key_hint)) },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            enabled = !testing,
                            onClick = {
                                testing = true
                                testResult = null
                                scope.launch {
                                    testResult = CloudAiClient.testConnection(AiEndpointConfig.fromSettings(s), isRu)
                                    testing = false
                                }
                            },
                        ) {
                            if (testing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Text(stringResource(R.string.ai_testing_connection), modifier = Modifier.padding(start = 8.dp))
                            } else {
                                Text(stringResource(R.string.ai_test_connection))
                            }
                        }
                        testResult?.let { (ok, msg) ->
                            Icon(
                                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                null,
                                tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    SettingsSection(stringResource(R.string.ai_privacy_section)) {
        ToggleItem(
            Icons.Rounded.PrivacyTip,
            stringResource(R.string.ai_share_apps),
            stringResource(R.string.ai_share_apps_hint),
            s.aiShareAppList,
        ) { v -> upd { it.copy(aiShareAppList = v) } }

        GroupItem {
            Column(Modifier.padding(12.dp)) {
                InfoCard(Icons.Rounded.Cloud, stringResource(R.string.ai_cloud_info))
            }
        }
    }
}
