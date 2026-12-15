package app.nudge.tutor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.nudge.tutor.R
import app.nudge.tutor.parent.ParentPin
import app.nudge.tutor.parent.PinHasher

/**
 * Shows [content] only after the parent PIN. The first time, it asks the parent to create one.
 * The parent area then stays unlocked for a few minutes.
 */
@Composable
fun PinGate(onCancel: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var unlocked by remember { mutableStateOf(ParentPin.isUnlocked) }
    if (unlocked) {
        content()
        return
    }
    val creating = remember { !ParentPin.isSet(context) }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val wrong = stringResource(R.string.pin_wrong)
    val lockedTemplate = stringResource(R.string.pin_locked)
    val mismatch = stringResource(R.string.pin_mismatch)
    val invalid = stringResource(R.string.pin_invalid, PinHasher.MIN_LENGTH, PinHasher.MAX_LENGTH)

    fun submit() {
        if (creating) {
            message = when {
                !PinHasher.isValidPin(pin) -> invalid
                pin != confirm -> mismatch
                else -> {
                    ParentPin.set(context, pin)
                    unlocked = true
                    null
                }
            }
        } else {
            when (val result = ParentPin.check(context, pin)) {
                ParentPin.Check.Ok -> unlocked = true
                ParentPin.Check.Wrong -> message = wrong
                is ParentPin.Check.LockedOut -> message = lockedTemplate.format(result.secondsLeft)
            }
            pin = ""
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
                Text(
                    stringResource(if (creating) R.string.pin_create_title else R.string.pin_enter_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(if (creating) R.string.pin_create_body else R.string.pin_enter_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(16.dp))
                PinField(pin, { pin = it.filter(Char::isDigit).take(PinHasher.MAX_LENGTH) }, stringResource(R.string.pin_label))
                if (creating) {
                    Spacer(Modifier.height(12.dp))
                    PinField(confirm, { confirm = it.filter(Char::isDigit).take(PinHasher.MAX_LENGTH) }, stringResource(R.string.pin_confirm))
                }
                message?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { submit() }, modifier = Modifier.heightIn(min = 56.dp)) {
                        Text(stringResource(if (creating) R.string.pin_create_button else R.string.pin_enter_button))
                    }
                    TextButton(onClick = onCancel) { Text(stringResource(R.string.panel_cancel)) }
                }
                if (!creating) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.pin_forgot),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}
