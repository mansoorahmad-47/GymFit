package com.gymfit.app.ui.coach

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.gymfit.app.data.chat.ChatImageStore
import com.gymfit.app.data.settings.AiEndpoint
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.data.settings.inputsFor
import com.gymfit.app.ui.components.*
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import java.io.File

@Composable
internal fun CoachComposer(
    vm: CoachViewModel,
    settings: AppSettings,
    endpoint: AiEndpoint,
    composer: FocusRequester,
    incompatible: Boolean,
    pickModel: () -> Unit,
) {
    val c = GymFit.colors
    val context = LocalContext.current
    val caps = settings.inputsFor(endpoint)
    val room = vm.pendingImages.size < ChatImageStore.MAX_ATTACHMENTS
    val audio = caps.audio && room && vm.pendingImages.none { it.isAudio }
    var focused by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    var capture by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = capture
        capture = null
        if (uri != null) {
            if (ok) vm.addImages(listOf(uri), camera = true)
            else context.contentResolver.delete(uri, null, null)
        }
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(ChatImageStore.MAX_ATTACHMENTS)) {
        vm.addImages(it)
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val type = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            when {
                type.startsWith("text/") -> vm.importText(uri)
                type.startsWith("image/") && caps.photos -> vm.addImages(listOf(uri))
                type.startsWith("audio/") && audio -> vm.addImages(listOf(uri), audio = true)
                else -> vm.reportError("This file isn’t supported by the selected model.")
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && audio) vm.record()
        else if (!granted) vm.reportError("Allow microphone access in Android settings to record a voice note.")
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.cancelRecording() }
    DisposableEffect(vm) { onDispose { vm.cancelRecording() } }

    if (sheet) GfSheet({ sheet = false }) {
        Text("Add to message", style = GymFitType.title, color = c.ink, modifier = Modifier.padding(20.dp))
        if (caps.photos) {
            AttachmentAction(Icons.Outlined.PhotoCamera, "Camera", "Take a photo") {
                sheet = false
                try {
                    val dir = File(context.cacheDir, "coach_camera").apply { mkdirs() }
                    val file = File.createTempFile("photo_", ".jpg", dir)
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".coach.camera", file)
                    capture = uri
                    camera.launch(uri)
                } catch (_: Exception) {
                    capture?.let { context.contentResolver.delete(it, null, null) }
                    capture = null
                    vm.reportError("Couldn’t open the camera. Choose a photo instead.")
                }
            }
            AttachmentAction(Icons.Outlined.PhotoLibrary, "Photos", "Choose from your library") {
                sheet = false
                photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
        AttachmentAction(Icons.Outlined.FolderOpen, "Files",
            "Insert text up to 32 KB" + (if (caps.photos) " · Images" else "") + (if (audio) " · MP3 or WAV up to 4 MB" else "")) {
            sheet = false
            files.launch(buildList {
                add("text/plain"); add("text/markdown"); add("text/csv")
                if (caps.photos) add("image/*")
                if (audio) addAll(listOf("audio/mpeg", "audio/wav", "audio/x-wav"))
            }.toTypedArray())
        }
        if (!caps.photos || !caps.audio) TextAction("Choose another model", onClick = { sheet = false; pickModel() },
            modifier = Modifier.padding(horizontal = 16.dp))
    }

    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!vm.recording) IconAction(Icons.Filled.Add, "Add to message", onClick = { sheet = true },
            modifier = Modifier.background(c.surfaceRaised, CircleShape), enabled = !vm.busy && room)
        Column(Modifier.weight(1f).background(c.surfaceRaised, RoundedCornerShape(26.dp)).padding(3.dp)) {
            if (vm.recording) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconAction(Icons.Filled.Close, "Discard recording", onClick = vm::cancelRecording)
                    Text("%d:%02d".format(vm.elapsed / 60, vm.elapsed % 60), style = GymFitType.bodyStrong, color = c.ink)
                    Row(Modifier.weight(1f).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically) {
                        repeat(17) { index ->
                            Box(Modifier.width(3.dp).height((4 + vm.micLevel * (10 + index * 13 % 24)).dp)
                                .background(c.accentText, CircleShape))
                        }
                    }
                    IconAction(Icons.Filled.Check, "Attach recording", onClick = vm::finishRecording,
                        modifier = Modifier.background(c.ink, CircleShape), tint = c.bg)
                }
            } else {
                val expanded = focused || vm.draft.isNotEmpty() || vm.pendingImages.isNotEmpty()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(vm.draft, { vm.draft = it },
                        modifier = Modifier.weight(1f).focusRequester(composer).onFocusChanged { focused = it.isFocused }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        enabled = !vm.attachingImages, maxLines = 5, textStyle = GymFitType.body.copy(color = c.ink),
                        cursorBrush = SolidColor(c.accentText),
                        decorationBox = { field ->
                            Box {
                                if (vm.draft.isEmpty()) Text(if (vm.attachingImages) "Preparing…" else "Ask anything",
                                    style = GymFitType.body, color = c.inkMuted)
                                field()
                            }
                        })
                    if (!expanded) ComposerActions(vm, audio, incompatible) {
                        permission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
                if (expanded) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clip(CircleShape).clickable(enabled = !vm.busy, role = Role.Button,
                        onClickLabel = "Select model", onClick = pickModel).padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(settings.modelDisplayName(endpoint.id, settings.modelFor(endpoint)).ifBlank { "Choose model" },
                            style = GymFitType.meta, color = c.inkMuted, modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Filled.ArrowDropDown, null, tint = c.inkMuted, modifier = Modifier.size(18.dp))
                    }
                    ComposerActions(vm, audio, incompatible) { permission.launch(Manifest.permission.RECORD_AUDIO) }
                }
            }
        }
    }
}

@Composable
private fun ComposerActions(vm: CoachViewModel, audio: Boolean, incompatible: Boolean, record: () -> Unit) {
    val c = GymFit.colors
    if (vm.sending) {
        IconAction(Icons.Filled.Stop, "Stop response", onClick = vm::stopReply,
            modifier = Modifier.background(c.ink, CircleShape), tint = c.bg)
        return
    }
    if (audio) IconAction(Icons.Outlined.Mic, "Record voice note", onClick = record, enabled = !vm.busy)
    val ready = !vm.busy && !incompatible && (vm.draft.isNotBlank() || vm.pendingImages.isNotEmpty())
    IconAction(Icons.Filled.ArrowUpward, "Send", enabled = ready,
        modifier = Modifier.background(if (ready) c.accent else c.borderControl, CircleShape), tint = c.onAccent,
        onClick = { vm.send(vm.draft); vm.draft = "" })
}

@Composable
private fun AttachmentAction(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, note: String, click: () -> Unit) {
    val c = GymFit.colors
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = click).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, null, tint = c.ink)
        Column {
            Text(title, style = GymFitType.bodyStrong, color = c.ink)
            Text(note, style = GymFitType.caption, color = c.inkMuted)
        }
    }
}
