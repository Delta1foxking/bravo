package com.jarvisapp

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val DJ_GOLD = Color(0xFFD4AF37)
private val DJ_DARK = Color(0xFF0F0A06)
private val DJ_PANEL = Color(0xFF1F1812)
private val DJ_BRONZE = Color(0xFF8B6914)
private val DJ_LED = Color(0xFF00FF88)
private val DJ_RED = Color(0xFFFF3B30)
private val DJ_BLUE = Color(0xFF3B82F6)

data class TrackInfo(val id: Long, val title: String, val artist: String, val durationMs: Long, val uri: Uri)
data class DjMessage(val sender: String, val text: String, val isUser: Boolean, val timestamp: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisDjScreen(
    onBack: () -> Unit,
    apiKey: ApiKeyEntry?,
    context: Context
) {
    val scope = rememberCoroutineScope()
    val engine = remember { DjAudioEngine(context) }
    var amplitude by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) { engine.start() }
    DisposableEffect(Unit) { onDispose { engine.release() } }

    var library by remember { mutableStateOf(listOf<TrackInfo>()) }
    var showLibrary by remember { mutableStateOf(false) }
    var trackA by remember { mutableStateOf<TrackInfo?>(null) }
    var trackB by remember { mutableStateOf<TrackInfo?>(null) }
    var playingA by remember { mutableStateOf(false) }
    var playingB by remember { mutableStateOf(false) }
    var cross by remember { mutableFloatStateOf(0.5f) }
    var volA by remember { mutableFloatStateOf(1f) }
    var volB by remember { mutableFloatStateOf(1f) }
    var bpmA by remember { mutableFloatStateOf(0f) }
    var bpmB by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(cross) { engine.crossfade = cross }
    LaunchedEffect(playingA) { engine.deckAPlaying = playingA }
    LaunchedEffect(playingB) { engine.deckBPlaying = playingB }
    LaunchedEffect(volA) { engine.deckAVolume = volA }
    LaunchedEffect(volB) { engine.deckBVolume = volB }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.all { it }) scope.launch { library = scanLibrary(context) }
    }
    fun ensureLibraryPerms() {
        val perms = if (android.os.Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_AUDIO) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        val granted = perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (granted) scope.launch { library = scanLibrary(context) } else permLauncher.launch(perms)
    }

    var command by remember { mutableStateOf("") }
    val messages = remember { mutableStateListOf<DjMessage>() }
    var isThinking by remember { mutableStateOf(false) }
    val timeFormat = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }

    LaunchedEffect(Unit) {
        messages.add(DjMessage("DJ", "JARVIS DJ online.", false, timeFormat.format(java.util.Date())))
    }

    fun addMsg(sender: String, text: String, isUser: Boolean) {
        messages.add(DjMessage(sender, text, isUser, timeFormat.format(java.util.Date())))
    }

    val djSystemPrompt = "You are JARVIS DJ — a professional club DJ AI. You know beat-matching, BPM compatibility, harmonic mixing (Camelot wheel), energy flow, track selection, and transitions. Give short, concrete DJ decisions."

    fun executeCommand(cmd: String) {
        addMsg("You", cmd, true)
        command = ""
        isThinking = true
        scope.launch {
            try {
                var reply = ""
                if (apiKey != null) {
                    val r = AiController.sendChat(apiKey, djSystemPrompt, cmd, 400, 0.5f)
                    reply = if (r.success) r.content else "API error: ${r.error}"
                } else {
                    reply = "No API key active. Add one in API Settings."
                }
                addMsg("DJ", reply, false)
            } catch (e: Exception) {
                addMsg("DJ", "Error: ${e.message ?: "unknown"}", false)
            } finally { isThinking = false }
        }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(DJ_DARK, Color(0xFF0A0603), DJ_PANEL)))) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = DJ_GOLD) }
                Text("JARVIS DJ", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = DJ_GOLD)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { ensureLibraryPerms(); showLibrary = true }) { Icon(Icons.Default.LibraryMusic, "Library", tint = DJ_GOLD) }
            }

            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    Modifier.weight(1f).background(DJ_PANEL, RoundedCornerShape(16.dp)).border(2.dp, DJ_GOLD, RoundedCornerShape(16.dp)).padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("DECK A", color = DJ_GOLD, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.size(110.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF2A2A2A), Color(0xFF000000)))).border(3.dp, DJ_GOLD, CircleShape), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2, size.height / 2)
                            for (r in 20..52 step 5) drawCircle(color = Color.White.copy(alpha = 0.07f), radius = r.dp.toPx(), center = center, style = Stroke(width = 1.dp.toPx()))
                        }
                        Box(Modifier.size(18.dp).background(DJ_GOLD, CircleShape))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(trackA?.title ?: "No track loaded", color = Color.White, fontSize = 10.sp, maxLines = 1)
                    Text(if (bpmA > 0) "${bpmA.toInt()} BPM" else "— BPM", color = DJ_BRONZE, fontSize = 9.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(modifier = Modifier.size(36.dp).background(Color(0xFF2A2018), CircleShape), onClick = {
                            if (trackA == null) { ensureLibraryPerms(); showLibrary = true } else playingA = !playingA
                        }) { Icon(if (playingA) Icons.Default.Pause else Icons.Default.PlayArrow, "Play", tint = DJ_GOLD) }
                        IconButton(modifier = Modifier.size(36.dp).background(Color(0xFF2A2018), CircleShape), onClick = { ensureLibraryPerms(); showLibrary = true }) {
                            Icon(Icons.Default.FolderOpen, "Load", tint = DJ_GOLD)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Slider(value = volA, onValueChange = { volA = it }, modifier = Modifier.height(18.dp), colors = SliderDefaults.colors(thumbColor = DJ_GOLD, activeTrackColor = DJ_GOLD, inactiveTrackColor = Color.DarkGray))
                }

                Column(Modifier.width(64.dp).background(DJ_PANEL, RoundedCornerShape(12.dp)).border(1.dp, DJ_BRONZE, RoundedCornerShape(12.dp)).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("MIXER", color = DJ_BRONZE, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("FADER", color = DJ_BRONZE, fontSize = 8.sp)
                    Slider(value = cross, onValueChange = { cross = it }, modifier = Modifier.height(20.dp), colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = DJ_GOLD, inactiveTrackColor = DJ_BLUE))
                }

                Column(
                    Modifier.weight(1f).background(DJ_PANEL, RoundedCornerShape(16.dp)).border(2.dp, DJ_BLUE, RoundedCornerShape(16.dp)).padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("DECK B", color = DJ_BLUE, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.size(110.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF2A2A2A), Color(0xFF000000)))).border(3.dp, DJ_BLUE, CircleShape), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2, size.height / 2)
                            for (r in 20..52 step 5) drawCircle(color = Color.White.copy(alpha = 0.07f), radius = r.dp.toPx(), center = center, style = Stroke(width = 1.dp.toPx()))
                        }
                        Box(Modifier.size(18.dp).background(DJ_BLUE, CircleShape))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(trackB?.title ?: "No track loaded", color = Color.White, fontSize = 10.sp, maxLines = 1)
                    Text(if (bpmB > 0) "${bpmB.toInt()} BPM" else "— BPM", color = DJ_BRONZE, fontSize = 9.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(modifier = Modifier.size(36.dp).background(Color(0xFF2A2018), CircleShape), onClick = {
                            if (trackB == null) { ensureLibraryPerms(); showLibrary = true } else playingB = !playingB
                        }) { Icon(if (playingB) Icons.Default.Pause else Icons.Default.PlayArrow, "Play", tint = DJ_BLUE) }
                        IconButton(modifier = Modifier.size(36.dp).background(Color(0xFF2A2018), CircleShape), onClick = { ensureLibraryPerms(); showLibrary = true }) {
                            Icon(Icons.Default.FolderOpen, "Load", tint = DJ_BLUE)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Slider(value = volB, onValueChange = { volB = it }, modifier = Modifier.height(18.dp), colors = SliderDefaults.colors(thumbColor = DJ_BLUE, activeTrackColor = DJ_BLUE, inactiveTrackColor = Color.DarkGray))
                }
            }

            Column(Modifier.fillMaxWidth().background(Color(0xFF141414), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(DJ_LED, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text("DJ Console", color = DJ_GOLD, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.weight(1f))
                    if (isThinking) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = DJ_GOLD)
                        Spacer(Modifier.width(4.dp))
                        Text("Processing...", color = DJ_GOLD, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
                    items(messages) { msg ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start) {
                            Column(horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(msg.sender, color = if (msg.isUser) DJ_BLUE else DJ_GOLD, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.width(4.dp))
                                    Text(msg.timestamp, color = Color.Gray, fontSize = 8.sp)
                                }
                                Box(Modifier.background(if (msg.isUser) Color(0xFF1E3A5F) else Color(0xFF1A1A1A), RoundedCornerShape(10.dp)).border(1.dp, if (msg.isUser) DJ_BLUE.copy(alpha = 0.5f) else DJ_GOLD.copy(alpha = 0.4f), RoundedCornerShape(10.dp)).padding(8.dp)) {
                                    Text(msg.text, color = Color.White, fontSize = 11.sp, maxLines = 8)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = command, onValueChange = { command = it }, modifier = Modifier.weight(1f), placeholder = { Text("Ask DJ anything…", color = Color.Gray, fontSize = 12.sp) }, shape = RoundedCornerShape(20.dp), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = DJ_GOLD, unfocusedBorderColor = DJ_BRONZE))
                    Spacer(Modifier.width(6.dp))
                    IconButton(onClick = { if (command.isNotBlank() && !isThinking) executeCommand(command) }, enabled = command.isNotBlank() && !isThinking, modifier = Modifier.size(44.dp).background(if (command.isNotBlank()) DJ_GOLD else DJ_BRONZE, CircleShape)) {
                        Icon(Icons.Default.Send, "Send", tint = Color.Black)
                    }
                }
            }
        }

        if (showLibrary) {
            ModalBottomSheet(onDismissRequest = { showLibrary = false }, containerColor = DJ_PANEL) {
                Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).padding(16.dp)) {
                    Text("Music Library", color = DJ_GOLD, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (library.isEmpty()) Text("No tracks found.", color = Color.Gray)
                    else LazyColumn {
                        items(library) { track ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, color = Color.White, fontWeight = FontWeight.Medium)
                                    Text(track.artist, color = Color.Gray, fontSize = 12.sp)
                                }
                                TextButton(onClick = { trackA = track; showLibrary = false; playingA = true; scope.launch { engine.loadDeckA(fileFromUri(context, track.uri)); engine.deckAPlaying = true } }) { Text("→ A", color = DJ_GOLD) }
                                TextButton(onClick = { trackB = track; showLibrary = false; playingB = true; scope.launch { engine.loadDeckB(fileFromUri(context, track.uri)); engine.deckBPlaying = true } }) { Text("→ B", color = DJ_BLUE) }
                            }
                            HorizontalDivider(color = DJ_BRONZE)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun scanLibrary(context: Context): List<TrackInfo> = withContext(Dispatchers.IO) {
    val list = mutableListOf<TrackInfo>()
    val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION)
    context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, null, null, "${MediaStore.Audio.Media.TITLE} ASC")?.use { c ->
        val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        while (c.moveToNext()) {
            val id = c.getLong(idCol)
            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
            list.add(TrackInfo(id, c.getString(titleCol) ?: "Unknown", c.getString(artistCol) ?: "Unknown", c.getLong(durCol), uri))
        }
    }
    list
}

private fun fileFromUri(context: Context, uri: Uri): File {
    val file = File(context.cacheDir, "dj_track_${System.currentTimeMillis()}.tmp")
    context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
    return file
}