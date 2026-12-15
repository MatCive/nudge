package app.nudge.tutor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.nudge.tutor.R
import app.nudge.tutor.language.AppLanguage
import app.nudge.tutor.parent.PinHasher
import app.nudge.tutor.profile.HelpLevel
import app.nudge.tutor.profile.SchoolLevel
import app.nudge.tutor.profile.StudentProfile
import app.nudge.tutor.profile.Tone
import app.nudge.tutor.tutor.TutorConnection

/** Parent area: every change is saved at once. */
@Composable
fun ParentScreen(
    profile: StudentProfile,
    consent: Boolean,
    connection: TutorConnection?,
    onProfileChange: (StudentProfile) -> Unit,
    onConsentChange: (Boolean) -> Unit,
    onConnection: () -> Unit,
    onChangePin: (String) -> Unit,
    onOpenHistory: () -> Unit,
    appLanguage: String,
    onAppLanguage: (String) -> Unit,
    onClose: () -> Unit,
    extraSections: @Composable () -> Unit = {},
) {
    var changingPin by remember { mutableStateOf(false) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.parent_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClose) { Text(stringResource(R.string.chat_close)) }
                }
                Text(stringResource(R.string.parent_autosave), style = MaterialTheme.typography.bodySmall)

                Section(stringResource(R.string.parent_consent_title)) {
                    SwitchRow(stringResource(R.string.parent_consent_body), consent, onConsentChange)
                    if (!consent) {
                        Text(stringResource(R.string.parent_consent_required), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }

                Section(stringResource(R.string.parent_student_title)) {
                    TextInput(stringResource(R.string.parent_nickname), profile.nickname) { onProfileChange(profile.copy(nickname = it.take(40))) }
                    Text(stringResource(R.string.parent_nickname_hint), style = MaterialTheme.typography.bodySmall)
                    NumberInput(stringResource(R.string.parent_birth_year), profile.birthYear, 4) { onProfileChange(profile.copy(birthYear = it)) }
                    Label(stringResource(R.string.parent_school))
                    Choices(
                        options = SchoolLevel.entries,
                        selected = profile.schoolLevel,
                        label = { stringResource(schoolLabel(it)) },
                        onSelect = { onProfileChange(profile.copy(schoolLevel = it)) },
                    )
                    TextInput(stringResource(R.string.parent_track), profile.schoolTrack) { onProfileChange(profile.copy(schoolTrack = it.take(80))) }
                    NumberInput(stringResource(R.string.parent_school_year), profile.schoolYear, 2) {
                        onProfileChange(profile.copy(schoolYear = it?.coerceIn(1, 13)))
                    }
                    Label(stringResource(R.string.parent_subjects))
                    SubjectChips(profile.subjects) { onProfileChange(profile.copy(subjects = it)) }
                }

                Section(stringResource(R.string.parent_tutor_title)) {
                    Label(stringResource(R.string.parent_help_level))
                    Choices(
                        options = HelpLevel.entries,
                        selected = profile.helpLevel,
                        label = { stringResource(helpLabel(it)) },
                        onSelect = { onProfileChange(profile.copy(helpLevel = it)) },
                    )
                    Label(stringResource(R.string.parent_tone))
                    Choices(
                        options = Tone.entries,
                        selected = profile.tone,
                        label = { stringResource(toneLabel(it)) },
                        onSelect = { onProfileChange(profile.copy(tone = it)) },
                    )
                    Label(stringResource(R.string.parent_language))
                    Choices(
                        options = listOf("it", "en"),
                        selected = profile.language,
                        label = { stringResource(if (it == "it") R.string.parent_language_it else R.string.parent_language_en) },
                        onSelect = { onProfileChange(profile.copy(language = it)) },
                    )
                    OutlinedTextField(
                        value = profile.notes,
                        onValueChange = { onProfileChange(profile.copy(notes = it.take(1000))) },
                        label = { Text(stringResource(R.string.parent_notes)) },
                        supportingText = { Text(stringResource(R.string.parent_notes_hint)) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Section(stringResource(R.string.parent_support_title)) {
                    SwitchRow(stringResource(R.string.parent_larger_text), profile.largerText) { onProfileChange(profile.copy(largerText = it)) }
                    SwitchRow(stringResource(R.string.parent_short_sentences), profile.shortSentences) { onProfileChange(profile.copy(shortSentences = it)) }
                    SwitchRow(stringResource(R.string.parent_auto_read), profile.autoReadAloud) { onProfileChange(profile.copy(autoReadAloud = it)) }
                    Label(stringResource(R.string.parent_speech_rate))
                    Choices(
                        options = listOf(0.8f, 1.0f, 1.25f),
                        selected = profile.speechRate,
                        label = {
                            stringResource(
                                when (it) {
                                    0.8f -> R.string.speech_rate_slow
                                    1.25f -> R.string.speech_rate_fast
                                    else -> R.string.speech_rate_normal
                                },
                            )
                        },
                        onSelect = { onProfileChange(profile.copy(speechRate = it)) },
                    )
                }

                Section(stringResource(R.string.parent_limits_title)) {
                    NumberInput(stringResource(R.string.parent_daily_limit), profile.dailyQuestionLimit.takeIf { it > 0 }, 3) {
                        onProfileChange(profile.copy(dailyQuestionLimit = it ?: 0))
                    }
                    Text(stringResource(R.string.parent_daily_limit_hint), style = MaterialTheme.typography.bodySmall)
                }

                Section(stringResource(R.string.history_parent_title)) {
                    SwitchRow(stringResource(R.string.parent_history_enabled), profile.historyEnabled) { onProfileChange(profile.copy(historyEnabled = it)) }
                    Label(stringResource(R.string.parent_history_keep))
                    Choices(
                        options = listOf(30, 90, 365, 0),
                        selected = profile.historyDays,
                        label = { days ->
                            if (days == 0) stringResource(R.string.parent_history_forever) else stringResource(R.string.parent_history_days, days)
                        },
                        onSelect = { onProfileChange(profile.copy(historyDays = it)) },
                    )
                    Text(stringResource(R.string.parent_history_hint), style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = onOpenHistory) { Text(stringResource(R.string.parent_history_open)) }
                }

                extraSections()

                Section(stringResource(R.string.tutor_card_title)) {
                    Text(
                        if (connection != null) stringResource(R.string.connect_connected, connection.deviceName) else stringResource(R.string.tutor_card_not_connected),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = onConnection) { Text(stringResource(R.string.tutor_card_connection)) }
                }

                Section(stringResource(R.string.app_language_title)) {
                    Choices(
                        options = AppLanguage.CHOICES,
                        selected = appLanguage,
                        label = { tag ->
                            when (tag) {
                                "it" -> "Italiano"
                                "en" -> "English"
                                else -> stringResource(R.string.app_language_system)
                            }
                        },
                        onSelect = onAppLanguage,
                    )
                    Text(stringResource(R.string.app_language_hint), style = MaterialTheme.typography.bodySmall)
                }

                Section(stringResource(R.string.parent_pin_title)) {
                    OutlinedButton(onClick = { changingPin = true }) { Text(stringResource(R.string.parent_change_pin)) }
                }
            }
        }
    }
    if (changingPin) ChangePinDialog(onDismiss = { changingPin = false }, onChange = { onChangePin(it); changingPin = false })
}

private fun schoolLabel(level: SchoolLevel) = when (level) {
    SchoolLevel.PRIMARY -> R.string.school_primary
    SchoolLevel.LOWER_SECONDARY -> R.string.school_lower_secondary
    SchoolLevel.UPPER_SECONDARY -> R.string.school_upper_secondary
    SchoolLevel.UNIVERSITY -> R.string.school_university
}

private fun helpLabel(level: HelpLevel) = when (level) {
    HelpLevel.HINTS -> R.string.help_hints
    HelpLevel.GUIDE -> R.string.help_guide
    HelpLevel.EXPLAIN -> R.string.help_explain
}

private fun toneLabel(tone: Tone) = when (tone) {
    Tone.FRIENDLY -> R.string.tone_friendly
    Tone.CALM -> R.string.tone_calm
    Tone.PLAYFUL -> R.string.tone_playful
}

@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge)
}

@Composable
fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun TextInput(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun NumberInput(label: String, value: Int?, maxDigits: Int, onChange: (Int?) -> Unit) {
    OutlinedTextField(
        value = value?.toString().orEmpty(),
        onValueChange = { text -> onChange(text.filter(Char::isDigit).take(maxDigits).toIntOrNull()) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun <T> Choices(options: List<T>, selected: T?, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    Column {
        options.forEach { option ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = option == selected, onClick = { onSelect(option) }, role = Role.RadioButton)
                    .padding(vertical = 2.dp),
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Spacer(Modifier.padding(start = 8.dp))
                Text(label(option), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectChips(subjects: List<String>, onChange: (List<String>) -> Unit) {
    var other by remember { mutableStateOf("") }
    val all = (StudentProfile.COMMON_SUBJECTS + subjects).distinct()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { subject ->
            val on = subject in subjects
            FilterChip(
                selected = on,
                onClick = { onChange(if (on) subjects - subject else subjects + subject) },
                label = { Text(subject) },
            )
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = other,
            onValueChange = { other = it.take(60) },
            label = { Text(stringResource(R.string.parent_other_subject)) },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick = {
                val name = other.trim()
                if (name.isNotEmpty() && name !in subjects) onChange(subjects + name)
                other = ""
            },
            enabled = other.isNotBlank(),
        ) { Text(stringResource(R.string.parent_add)) }
    }
}

@Composable
private fun ChangePinDialog(onDismiss: () -> Unit, onChange: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val valid = PinHasher.isValidPin(pin) && pin == confirm
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.parent_change_pin)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(pin to { v: String -> pin = v }, confirm to { v: String -> confirm = v }).forEachIndexed { i, (value, set) ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { set(it.filter(Char::isDigit).take(PinHasher.MAX_LENGTH)) },
                        label = { Text(stringResource(if (i == 0) R.string.pin_label else R.string.pin_confirm)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                }
                Text(stringResource(R.string.pin_invalid, PinHasher.MIN_LENGTH, PinHasher.MAX_LENGTH), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { Button(onClick = { onChange(pin) }, enabled = valid) { Text(stringResource(R.string.parent_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.panel_cancel)) } },
    )
}
