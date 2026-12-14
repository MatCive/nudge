package app.nudge.tutor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nudge.tutor.R
import app.nudge.tutor.tutor.ProxyStatus
import app.nudge.tutor.tutor.TutorConnection
import java.text.NumberFormat
import java.util.Currency

/** Main screen card: is the tutor connected, this month's spend, open the chat. */
@Composable
fun TutorCard(
    connection: TutorConnection?,
    status: ProxyStatus?,
    onOpenChat: () -> Unit,
    onConnect: () -> Unit,
) {
    Card(modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(stringResource(R.string.tutor_card_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            if (connection == null) {
                Text(stringResource(R.string.tutor_card_not_connected), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onConnect) { Text(stringResource(R.string.connect_open)) }
            } else {
                Text(stringResource(R.string.connect_connected, connection.deviceName), style = MaterialTheme.typography.bodyMedium)
                if (status != null) {
                    val euro = NumberFormat.getCurrencyInstance().apply { currency = Currency.getInstance("EUR") }
                    Text(
                        stringResource(R.string.tutor_card_spend, euro.format(status.monthSpentEur), euro.format(status.monthBudgetEur)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onOpenChat) { Text(stringResource(R.string.tutor_card_open_chat)) }
                    OutlinedButton(onClick = onConnect) { Text(stringResource(R.string.tutor_card_connection)) }
                }
            }
        }
    }
}
