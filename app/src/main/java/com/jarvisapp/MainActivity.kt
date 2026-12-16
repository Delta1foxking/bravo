package com.jarvisapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF6366F1))) {
                JarvisApp()
            }
        }
    }
}

data class ChatMessage(val text: String, val isUser: Boolean, val id: String = java.util.UUID.randomUUID().toString())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("jarvis_api_prefs", context.MODE_PRIVATE) }

    var savedKeys by remember { mutableStateOf(listOf<ApiKeyEntry>()) }
    var activeKeyIndex by remember { mutableIntStateOf(-1) }
    val connState by AiController.connection.collectAsState()

    LaunchedEffect(Unit) {
        val raw = prefs.getString("keys_json", null) ?: return@LaunchedEffect
        try {
            val arr = org.json.JSONArray(raw)
            val list = mutableListOf<ApiKeyEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(ApiKeyEntry(o.optString("key"), o.optString("model", "gpt-3.5-turbo"), o.optString("url", "https://api.openai.com/v1/chat/completions")))
            }
            savedKeys = list
            activeKeyIndex = prefs.getInt("active_index", -1)
            if (activeKeyIndex in savedKeys.indices) AiController.verifyApiKey(savedKeys[activeKeyIndex])
        } catch (_: Exception) {}
    }

    fun persist(list: List<ApiKeyEntry>, idx: Int) {
        val arr = org.json.JSONArray()
        list.forEach { arr.put(JSONObject().put("key", it.key).put("model", it.model).put("url", it.url)) }
        prefs.edit().putString("keys_json", arr.toString()).putInt("active_index", idx).apply()
    }

    var screen by remember { mutableStateOf("chat") }
    var showDj by remember { mutableStateOf(false) }
    var showKeys by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val chat = remember { mutableStateListOf<ChatMessage>() }

    fun send() {
        val prompt = input.trim()
        if (prompt.isEmpty() || busy) return
        val key = if (activeKeyIndex in savedKeys.indices) savedKeys[activeKeyIndex] else null
        if (key == null) { chat.add(ChatMessage("Add an API key first.", false)); return }
        chat.add(ChatMessage(prompt, true)); input = ""; busy = true
        scope.launch {
            val r = AiController.sendChat(key, "You are JARVIS, a helpful assistant.", prompt)
            chat.add(ChatMessage(if (r.success) r.content else "Error: ${r.error}", false))
            busy = false
        }
    }

    if (showDj) {
        val key = if (activeKeyIndex in savedKeys.indices) savedKeys[activeKeyIndex] else null
        JarvisDjScreen(onBack = { showDj = false }, apiKey = key, context = context)
        return
    }

    if (showKeys) {
        ApiKeyScreen(
            savedKeys = savedKeys,
            activeIndex = activeKeyIndex,
            connState = connState,
            onUpdate = { l, i -> savedKeys = l; activeKeyIndex = i; persist(l, i); if (i in l.indices) scope.launch { AiController.verifyApiKey(l[i]) } },
            onBack = { showKeys = false }
        )
        return
    }

    Column(Modifier.fillMaxSize().background(Color.White)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("JARVIS", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(9.dp).background(
                when (connState) { ConnectionState.CONNECTED -> Color(0xFF16A34A); ConnectionState.CONNECTING -> Color(0xFFF59E0B); else -> Color(0xFFDC2626) },
                RoundedCornerShape(50)
            ))
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { showDj = true }) { Icon(Icons.Default.MusicNote, "DJ", tint = Color(0xFFD4AF37)) }
            IconButton(onClick = { showKeys = true }) { Icon(Icons.Default.Key, "Keys") }
        }
        HorizontalDivider()
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(chat, key = { it.id }) { m ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (m.isUser) Alignment.CenterEnd else Alignment.CenterStart) {
                    Box(Modifier.background(if (m.isUser) Color(0xFF6366F1) else Color(0xFFF3F4F6), RoundedCornerShape(18.dp)).padding(12.dp)) {
                        Text(m.text, color = if (m.isUser) Color.White else Color.Black)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f), placeholder = { Text("Message JARVIS...") }, shape = RoundedCornerShape(25.dp))
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = { send() }, enabled = !busy && input.isNotBlank()) {
                Icon(Icons.Default.Send, "Send", tint = Color(0xFF6366F1))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeyScreen(
    savedKeys: List<ApiKeyEntry>,
    activeIndex: Int,
    connState: ConnectionState,
    onUpdate: (List<ApiKeyEntry>, Int) -> Unit,
    onBack: () -> Unit
) {
    var newKey by remember { mutableStateOf("") }
    var newModel by remember { mutableStateOf("gpt-3.5-turbo") }
    var newUrl by remember { mutableStateOf("https://api.openai.com/v1/chat/completions") }
    var showAdd by remember { mutableStateOf(false) }
    var test by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().background(Color.White)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
            Text("API Settings", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        HorizontalDivider()
        Column(Modifier.padding(16.dp)) {
            Text("Saved Keys", fontWeight = FontWeight.Bold)
            if (savedKeys.isEmpty()) Text("None saved.", color = Color.Gray)
            savedKeys.forEachIndexed { idx, e ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(if (idx == activeIndex) Color(0xFF16A34A) else Color.LightGray, RoundedCornerShape(50)))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Key #${idx + 1}${if (idx == activeIndex) " (Active)" else ""}")
                        Text(e.key.take(8) + "••••", color = Color.Gray, fontSize = 12.sp)
                    }
                    TextButton(onClick = { onUpdate(savedKeys, idx) }) { Text("Use") }
                    TextButton(onClick = { val l = savedKeys.toMutableList().also { it.removeAt(idx) }; onUpdate(l, if (idx == activeIndex) -1 else activeIndex) }) { Text("Del", color = Color.Red) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = { showAdd = !showAdd }, modifier = Modifier.fillMaxWidth()) { Text(if (showAdd) "Cancel" else "Add Key") }
            if (showAdd) {
                OutlinedTextField(newKey, { newKey = it }, label = { Text("API Key") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(newModel, { newModel = it }, label = { Text("Model") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(newUrl, { newUrl = it }, label = { Text("URL") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    if (newKey.isNotBlank()) {
                        val l = savedKeys + ApiKeyEntry(newKey, newModel, newUrl)
                        onUpdate(l, l.size - 1); newKey = ""; showAdd = false
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Save") }
            }
            Spacer(Modifier.height(16.dp)); Divider(); Spacer(Modifier.height(12.dp))
            Text("Status: ${connState.name}", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                if (activeIndex in savedKeys.indices) {
                    test = "Testing..."
                    scope.launch { val ok = AiController.verifyApiKey(savedKeys[activeIndex]); test = if (ok) "Success" else "Failed" }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Test Connection") }
            if (test.isNotEmpty()) Text(test, color = if (test.startsWith("Success")) Color(0xFF16A34A) else Color.Red)
        }
    }
}