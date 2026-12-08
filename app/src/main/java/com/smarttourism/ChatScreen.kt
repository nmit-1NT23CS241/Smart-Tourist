package com.smarttourism

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────────────────────
//  SafarAI Assistant — AI travel chatbot (uses Groq, see GroqAi.kt)
//  Opened from "Need Help?" on the Login screen and the 💬 button on Home.
// ─────────────────────────────────────────────────────────────────────────────

data class ChatMessage(
    val fromUser: Boolean,
    val text: String,
    val isError: Boolean = false
)

/** Keeps the conversation while the app is open, even if you leave the chat screen. */
object ChatSession {
    val messages = mutableStateListOf<ChatMessage>()
    val isThinking = mutableStateOf(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun clear() {
        if (!isThinking.value) messages.clear()
    }

    /** Sends a question. Returns false if it could not be sent right now. */
    fun send(text: String, destination: String?): Boolean {
        val question = text.trim()
        if (question.isEmpty() || isThinking.value) return false
        messages.add(ChatMessage(fromUser = true, text = question))
        isThinking.value = true

        scope.launch {
            val language = LanguageManager.current.value
            val conversation = buildList<Pair<String, String>> {
                add("system" to assistantInstructions(language, destination))
                messages.filter { !it.isError }.takeLast(12).forEach { message ->
                    add((if (message.fromUser) "user" else "assistant") to message.text)
                }
            }
            val reply = try {
                val answer = GroqAi.chat(conversation).replace("**", "").trim()
                ChatMessage(fromUser = false, text = answer.ifEmpty { "…" })
            } catch (e: GroqAi.GroqException) {
                ChatMessage(false, "⚠️ " + tr("The assistant couldn't answer:") + " " + (e.message ?: ""), isError = true)
            } catch (e: Exception) {
                ChatMessage(false, "⚠️ " + tr("No internet connection. Please try again."), isError = true)
            }
            messages.add(reply)
            isThinking.value = false
        }
        return true
    }
}

private fun assistantInstructions(language: AppLanguage, destination: String?): String = buildString {
    append("You are SafarAI Assistant, the friendly travel helper inside the SafarAI app for travelling in India. ")
    append("Give short, practical answers (under 150 words). Use simple bullet points when listing things. Do not use tables. ")
    append("Use Indian Rupees (₹) for prices. You help with destinations, budgets, itineraries, transport, packing, food, culture, festivals, weather and safety. ")
    append("When it helps, point the user to the app's features: Discover a Destination (AI recommendations from budget, travel style, month and eco preference), ")
    append("Travel Preparation (packing list, checklist and documents), Destination Guide (culture, language, safety, best time, food) and ")
    append("Digital Travel ID (store travel documents with a QR code and PIN). Attractions Explorer and Plan My Trip are coming soon. ")
    append("Emergency numbers in India: police 100, ambulance 108, tourist helpline 1800-11-1363. ")
    if (destination != null) append("The user's chosen destination is $destination. ")
    if (language.code == "en") {
        append("Reply in English, unless the user writes in another language; then reply in that language.")
    } else {
        append("Always reply in ${language.english} (${language.native}).")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: TourismViewModel,
    onBack: () -> Unit
) {
    val destination = viewModel.lastSelectedDestination.collectAsState().value
    val messages = ChatSession.messages
    val isThinking = ChatSession.isThinking.value
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val suggestions = buildList<String> {
        if (destination != null) {
            add(tr("What should I pack for {0}?", tr(destination)))
            add(tr("Plan a 3-day trip to {0}", tr(destination)))
        }
        add(tr("Best places to visit in December under ₹15,000"))
        add(tr("Is it safe to travel solo in India?"))
        add(tr("Which hill stations are good in summer?"))
    }

    fun sendInput() {
        if (ChatSession.send(input, destination)) input = ""
    }

    // Always show the newest message
    LaunchedEffect(messages.size, isThinking) {
        listState.animateScrollToItem(messages.size + if (isThinking) 1 else 0)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(tr("SafarAI Assistant"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(tr("AI travel help, any time"), fontSize = 12.sp, color = Color(0xFFB2DFDB))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (messages.isNotEmpty()) {
                        TextButton(onClick = { ChatSession.clear() }, enabled = !isThinking) {
                            Text(tr("New chat"), color = Color.White)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF2E7D6E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        },
        bottomBar = {
            Surface(color = Color.White, shadowElevation = 8.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text(tr("Ask about places, food, budget…"), fontSize = 14.sp) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendInput() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF2E7D6E),
                            unfocusedBorderColor = Color(0xFFE0E0E0)
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = { sendInput() },
                        enabled = input.isNotBlank() && !isThinking,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color(0xFF2E7D6E),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = tr("Send"))
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF5F5F0))
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Welcome message + suggested questions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChatBubble(
                        ChatMessage(
                            fromUser = false,
                            text = tr("Hi! I'm SafarAI Assistant 👋\nAsk me anything about travelling in India: places to visit, budgets, food, packing or safety.")
                        )
                    )
                    if (messages.isEmpty()) {
                        Text(
                            tr("Try asking:"),
                            fontSize = 12.sp,
                            color = Color(0xFF6B6B80),
                            modifier = Modifier.padding(start = 4.dp, top = 6.dp)
                        )
                        suggestions.forEach { question ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFB2DFDB)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { ChatSession.send(question, destination) }
                            ) {
                                Text(
                                    question,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    fontSize = 13.sp,
                                    color = Color(0xFF2E7D6E)
                                )
                            }
                        }
                    }
                }
            }

            items(messages) { message ->
                ChatBubble(message)
            }

            if (isThinking) {
                item {
                    ChatBubble(ChatMessage(fromUser = false, text = tr("SafarAI is typing…")))
                }
            }
        }
    }
}

@Composable
fun ChatBubble(message: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!message.fromUser) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(Color(0xFF2E7D6E), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("🧭", fontSize = 15.sp)
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.fromUser) 16.dp else 4.dp,
                bottomEnd = if (message.fromUser) 4.dp else 16.dp
            ),
            color = when {
                message.fromUser -> Color(0xFF2E7D6E)
                message.isError -> Color(0xFFFFEBEE)
                else -> Color.White
            },
            shadowElevation = 1.dp,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Text(
                message.text,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                color = if (message.fromUser) Color.White else Color(0xFF1A1A2E),
                fontSize = 14.sp,
                lineHeight = 21.sp
            )
        }
    }
}
