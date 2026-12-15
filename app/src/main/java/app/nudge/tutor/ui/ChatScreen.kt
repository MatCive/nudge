package app.nudge.tutor.ui

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.nudge.tutor.R
import app.nudge.tutor.tutor.ChatImage
import app.nudge.tutor.tutor.ChatMessage
import app.nudge.tutor.tutor.MessageState
import app.nudge.tutor.tutor.Role
import app.nudge.tutor.tutor.TutorError
import app.nudge.tutor.voice.ConversationState
import app.nudge.tutor.voice.DictationState
import org.json.JSONArray
import org.json.JSONObject

/** The chat with the tutor: conversation (rendered in a WebView for Markdown and formulas), attached images and input. */
@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    pendingImages: List<ChatImage>,
    busy: Boolean,
    connected: Boolean,
    setupDone: Boolean,
    largerText: Boolean,
    voice: VoiceUi,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onRemoveImage: (Long) -> Unit,
    onNewConversation: () -> Unit,
    onConnect: () -> Unit,
    onClose: () -> Unit,
    onAttach: (AttachSource) -> Unit,
    onHistory: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    var confirmNew by remember { mutableStateOf(false) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            // Title and close on one line, the other actions on a scrollable line below: on phones with
            // large text (e.g. Galaxy A55 with a big font size) a single row squeezed the title to one
            // letter per line and pushed "Chiudi" off screen.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.chat_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp).weight(1f),
                )
                TextButton(onClick = onClose) { Text(stringResource(R.string.chat_close), maxLines = 1) }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (voice.available) {
                    TextButton(onClick = voice.onConversationToggle, enabled = connected && setupDone) {
                        Text(
                            stringResource(if (voice.conversation == ConversationState.OFF) R.string.voice_conversation_start else R.string.voice_conversation_stop),
                            maxLines = 1,
                        )
                    }
                }
                TextButton(onClick = onHistory) { Text(stringResource(R.string.history_button), maxLines = 1) }
                TextButton(onClick = { if (messages.isEmpty()) onNewConversation() else confirmNew = true }, enabled = messages.isNotEmpty()) {
                    Text(stringResource(R.string.chat_new), maxLines = 1)
                }
            }
            HorizontalDivider()

            if (!connected || !setupDone) {
                NotConnectedCard(if (!connected) R.string.chat_not_connected else R.string.chat_setup_needed, onConnect)
            }

            ConversationView(messages = messages, largerText = largerText, speakingId = voice.speakingId, onRead = voice.onRead, modifier = Modifier.weight(1f).fillMaxWidth())

            val last = messages.lastOrNull()
            if (!busy && last?.state == MessageState.ERROR && last.error != TutorError.NOT_CONNECTED &&
                last.error != TutorError.NO_CONSENT && last.error != TutorError.DAILY_LIMIT
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center) {
                    OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.chat_retry)) }
                }
            }

            if (pendingImages.isNotEmpty()) {
                PendingImages(pendingImages, onRemoveImage)
            }

            val dictationError: String? = when (voice.dictation) {
                DictationState.NoSpeech -> stringResource(R.string.voice_no_speech)
                DictationState.Unavailable -> stringResource(R.string.voice_unavailable)
                DictationState.Failed -> stringResource(R.string.voice_failed)
                else -> null
            }
            val listeningPartial = (voice.dictation as? DictationState.Listening)?.partial
            val placeholder = when {
                listeningPartial != null -> listeningPartial.ifEmpty { stringResource(R.string.voice_listening) }
                pendingImages.isNotEmpty() -> stringResource(R.string.chat_hint_with_image)
                else -> stringResource(R.string.chat_hint)
            }

            if (voice.conversation != ConversationState.OFF) {
                ConversationBanner(voice)
            } else {
            // The text field gets the whole width and the buttons go on the line below: in one row the
            // buttons took all the space and the field shrank to a sliver where nothing could be typed.
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(placeholder) },
                    supportingText = if (dictationError != null) {
                        { Text(dictationError) }
                    } else {
                        null
                    },
                    maxLines = 5,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AttachButton(onAttach, Modifier.weight(1f))
                    if (voice.available) {
                        val listening = voice.dictation is DictationState.Listening
                        OutlinedButton(
                            onClick = { voice.onMic { heard -> input = listOf(input.trim(), heard).filter { it.isNotEmpty() }.joinToString(" ") } },
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            contentPadding = CompactPadding,
                        ) {
                            ButtonLabel(stringResource(if (listening) R.string.voice_mic_done else R.string.voice_mic))
                        }
                    }
                    if (busy) {
                        OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f).heightIn(min = 56.dp), contentPadding = CompactPadding) {
                            ButtonLabel(stringResource(R.string.chat_stop))
                        }
                    } else {
                        Button(
                            onClick = {
                                onSend(input)
                                input = ""
                            },
                            enabled = connected && setupDone && (input.isNotBlank() || pendingImages.isNotEmpty()),
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            contentPadding = CompactPadding,
                        ) {
                            ButtonLabel(stringResource(R.string.chat_send))
                        }
                    }
                }
            }
            }
        }
    }

    if (confirmNew) {
        AlertDialog(
            onDismissRequest = { confirmNew = false },
            title = { Text(stringResource(R.string.chat_new_title)) },
            text = { Text(stringResource(R.string.chat_new_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmNew = false
                    onNewConversation()
                }) { Text(stringResource(R.string.chat_new)) }
            },
            dismissButton = { TextButton(onClick = { confirmNew = false }) { Text(stringResource(R.string.panel_cancel)) } },
        )
    }
}

private val CompactPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)

/** A button label that stays readable with large system fonts: centred, wrapping instead of being cut. */
@Composable
private fun ButtonLabel(text: String) {
    Text(text = text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** Ways to add a picture to the question besides the floating button. */
enum class AttachSource { CAMERA, IMAGE, PDF }

@Composable
private fun AttachButton(onAttach: (AttachSource) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), contentPadding = CompactPadding) {
            ButtonLabel(stringResource(R.string.import_attach))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(
                AttachSource.CAMERA to R.string.import_camera,
                AttachSource.IMAGE to R.string.import_image,
                AttachSource.PDF to R.string.import_pdf,
            ).forEach { (source, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        open = false
                        onAttach(source)
                    },
                )
            }
        }
    }
}

/** Voice state and actions for the chat (phase 5). */
class VoiceUi(
    val available: Boolean,
    val dictation: DictationState,
    val conversation: ConversationState,
    val speakingId: Long?,
    /** Starts dictation (or ends it if listening); the callback receives the text. */
    val onMic: ((String) -> Unit) -> Unit,
    val onRead: (Long) -> Unit,
    val onConversationToggle: () -> Unit,
    val onConversationResume: () -> Unit,
)

@Composable
private fun ConversationBanner(voice: VoiceUi) {
    Card(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        // Text above, buttons below, so large fonts cannot squeeze the text to a sliver.
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            val listening = voice.dictation as? DictationState.Listening
            Text(
                text = when (voice.conversation) {
                    ConversationState.LISTENING -> listening?.partial?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.voice_state_listening)
                    ConversationState.THINKING -> stringResource(R.string.voice_state_thinking)
                    ConversationState.SPEAKING -> stringResource(R.string.voice_state_speaking)
                    ConversationState.PAUSED -> stringResource(R.string.voice_state_paused)
                    ConversationState.OFF -> ""
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (voice.conversation == ConversationState.LISTENING) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (voice.conversation == ConversationState.PAUSED) {
                    Button(onClick = voice.onConversationResume, modifier = Modifier.weight(1f).heightIn(min = 56.dp), contentPadding = CompactPadding) {
                        ButtonLabel(stringResource(R.string.voice_talk))
                    }
                }
                OutlinedButton(onClick = voice.onConversationToggle, modifier = Modifier.weight(1f).heightIn(min = 56.dp), contentPadding = CompactPadding) {
                    ButtonLabel(stringResource(R.string.chat_stop))
                }
            }
        }
    }
}

@Composable
private fun NotConnectedCard(message: Int, onConnect: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(stringResource(message), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onConnect) { Text(stringResource(R.string.parent_open)) }
        }
    }
}

@Composable
private fun PendingImages(images: List<ChatImage>, onRemove: (Long) -> Unit) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(images, key = { it.id }) { image ->
            val bitmap = remember(image.id) {
                BitmapFactory.decodeByteArray(image.jpeg, 0, image.jpeg.size, BitmapFactory.Options().apply { inSampleSize = 4 })
            }
            Box {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.chat_attached_image),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(96.dp).clip(RoundedCornerShape(10.dp)),
                    )
                }
                TextButton(onClick = { onRemove(image.id) }, modifier = Modifier.align(Alignment.TopEnd).widthIn(min = 40.dp)) {
                    Text("✕", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** JSON for chat.js: the messages with the texts the student should see. */
@Composable
private fun conversationJson(messages: List<ChatMessage>, largerText: Boolean, speakingId: Long?): String {
    val notes = mapOf(
        TutorError.NOT_CONNECTED to stringResource(R.string.chat_error_not_connected),
        TutorError.NO_CONSENT to stringResource(R.string.chat_setup_needed),
        TutorError.UNAUTHORIZED to stringResource(R.string.chat_error_unauthorized),
        TutorError.BUDGET to stringResource(R.string.chat_error_budget),
        TutorError.DAILY_LIMIT to stringResource(R.string.chat_error_daily),
        TutorError.RATE_LIMITED to stringResource(R.string.chat_error_rate),
        TutorError.TOO_LARGE to stringResource(R.string.chat_error_too_large),
        TutorError.NETWORK to stringResource(R.string.chat_error_network),
        TutorError.BUSY to stringResource(R.string.chat_error_busy),
        TutorError.REFUSED to stringResource(R.string.chat_error_refused),
        TutorError.TRUNCATED to stringResource(R.string.chat_error_truncated),
        TutorError.GENERIC to stringResource(R.string.chat_error_generic),
    )
    val empty = stringResource(R.string.chat_empty)
    val listen = stringResource(R.string.voice_listen)
    val stop = stringResource(R.string.chat_stop)
    return remember(messages, notes, empty, largerText) {
        val array = JSONArray()
        for (m in messages) {
            val thumbs = JSONArray()
            m.images.forEach { thumbs.put(it.thumbnailDataUrl) }
            array.put(
                JSONObject()
                    .put("id", m.id)
                    .put("role", if (m.role == Role.STUDENT) "student" else "tutor")
                    .put("text", m.text)
                    .put("thumbs", thumbs)
                    .put("state", m.state.name.lowercase())
                    .put("note", m.error?.let { notes[it] } ?: ""),
            )
        }
        JSONObject().put("messages", array).put("empty", empty).put("textScale", if (largerText) 1.25 else 1.0)
            .put("listenLabel", listen).put("stopLabel", stop).put("speakingId", speakingId ?: JSONObject.NULL).toString()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun ConversationView(
    messages: List<ChatMessage>,
    largerText: Boolean,
    speakingId: Long?,
    onRead: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    val currentOnRead by rememberUpdatedState(onRead)
    val currentSpeaking by rememberUpdatedState(speakingId)
    val webView = remember {
        WebView(context).apply {
            setBackgroundColor(AndroidColor.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.allowContentAccess = false
            settings.allowFileAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                override fun onPageFinished(view: WebView, url: String) {
                    ready = true
                }
            }
            // Only our own page is ever loaded (navigation is blocked), so the bridge is safe.
            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun read(id: String) {
                        id.toLongOrNull()?.let { messageId -> post { currentOnRead(messageId) } }
                    }
                },
                "NudgeBridge",
            )
            loadUrl("file:///android_asset/chat/index.html")
        }
    }
    // Rendering the whole conversation is cheap but resets the scroll; while an answer streams,
    // only that message is updated.
    val structure = remember { arrayOfNulls<List<Pair<Long, MessageState>>>(1) }
    val json = conversationJson(messages, largerText, speakingId)
    LaunchedEffect(ready, json) {
        if (!ready) return@LaunchedEffect
        val shape = messages.map { it.id to it.state }
        val last = messages.lastOrNull()
        if (shape == structure[0] && last != null && last.state == MessageState.STREAMING) {
            val text = JSONObject.quote(last.text)
            webView.evaluateJavascript("nudgeUpdate(${last.id}, $text, 'streaming')", null)
        } else {
            webView.evaluateJavascript("nudgeRender($json)", null)
            webView.evaluateJavascript("nudgeSpeaking(${currentSpeaking ?: "null"})", null)
        }
        structure[0] = shape
    }
    LaunchedEffect(ready, speakingId) {
        if (ready) webView.evaluateJavascript("nudgeSpeaking(${speakingId ?: "null"})", null)
    }
    AndroidView(factory = { webView }, modifier = modifier)
}
