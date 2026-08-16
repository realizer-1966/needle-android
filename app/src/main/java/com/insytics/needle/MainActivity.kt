package com.insytics.needle

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Minimal on-device tool-calling agent.
 *
 * Shows a chat transcript, runs the Needle engine (statically linked via JNI),
 * executes local tools, and displays the current light state. Fully offline —
 * the 45M model runs entirely on-device in ~28MB RAM.
 */
class MainActivity : ComponentActivity() {

    private val engine by lazy { NeedleEngine }
    private val tools = ToolRegistry
    private val agent by lazy { NeedleAgent(engine, tools) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize the engine once with the tool schema.
        val rc = runCatching { engine.init(toolsJson = tools.schemaJson()) }.getOrElse { -1 }
        if (rc < 0) {
            Toast.makeText(this, "engine init failed (rc=$rc)", Toast.LENGTH_LONG).show()
        }

        setContent {
            MaterialTheme {
                ChatScreen(agent, tools)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(agent: NeedleAgent, tools: ToolRegistry) {
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Refresh the transcript after each state change by keeping a counter.
    var version by remember { mutableStateOf(0) }
    val currentMessages = remember(version) { agent.transcript }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Needle On-Device Agent", fontSize = 18.sp)
                        Text("45M · 28MB RAM · offline", fontSize = 11.sp, color = Color.Gray)
                    }
                },
                actions = {
                    TextButton(onClick = {
                        agent.reset()
                        version++
                    }) { Text("Reset") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Status panel: current light state + engine version.
            StatusPanel(tools, version)

            // Transcript.
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(currentMessages, key = { "${it.role}-${it.text}" }) { msg ->
                    MessageBubble(msg)
                }
            }

            // Input row.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("e.g. turn on the kitchen light") },
                    enabled = !busy
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val q = input.trim()
                        if (q.isEmpty() || busy) return@Button
                        input = ""
                        busy = true
                        version++
                        scope.launch {
                            try {
                                agent.run(q)
                            } finally {
                                busy = false
                                version++
                            }
                        }
                    },
                    enabled = !busy
                ) { Text("Run") }
            }
        }
    }
}

@Composable
fun StatusPanel(tools: ToolRegistry, version: Int) {
    var status by remember { mutableStateOf(tools.statusText()) }
    LaunchedEffect(version) { status = tools.statusText() }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = "Light state\n$status",
            modifier = Modifier
                .padding(8.dp)
                .verticalScroll(rememberScrollState()),
            fontSize = 12.sp
        )
    }
}

@Composable
fun MessageBubble(msg: NeedleAgent.Message) {
    val bg = when (msg.role) {
        "user" -> MaterialTheme.colorScheme.primaryContainer
        "assistant" -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val align = if (msg.role == "user") Alignment.CenterEnd else Alignment.CenterStart
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = align) {
        Surface(color = bg, shape = MaterialTheme.shapes.medium) {
            Text(
                text = msg.text,
                modifier = Modifier.padding(8.dp),
                fontSize = 13.sp
            )
        }
    }
}
