package com.smarttourism

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DestinationGuideScreen(
    viewModel: TourismViewModel,
    onBack: () -> Unit
) {
    val destination = viewModel.lastSelectedDestination.collectAsState().value
    val language = LanguageManager.current.value

    // Guide texts are kept per language: switching language loads them again in that language
    var cultureContent by remember(language.code) { mutableStateOf("") }
    var languageContent by remember(language.code) { mutableStateOf("") }
    var safetyContent by remember(language.code) { mutableStateOf("") }
    var bestTimeContent by remember(language.code) { mutableStateOf("") }
    var foodContent by remember(language.code) { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(0) }

    val tabs = listOf("Culture", "Language", "Safety", "Best Time", "Food")
    val scope = rememberCoroutineScope()

    suspend fun generateContent(tab: Int) {
        if (destination == null) return
        isLoading = true
        val prompt = when (tab) {
            0 -> "Give a concise cultural guide for $destination, India. Include: local traditions and festivals (2-3 key ones), dress code and etiquette, religious customs and Dos and Donts. Keep it brief and practical for travelers. Use bullet points."
            1 -> "Give basic language phrases for $destination, India. Include the local language name and 8-10 essential phrases like Hello, Thank you, How much, Where is, Help, Yes, No, Good morning, Please, Sorry with their local language translation and simple pronunciation guide. Format as: English | Local | Pronunciation"
            2 -> "Give safety tips for traveling to $destination, India. Include: general safety rating out of 10, top 3-4 safety tips, emergency numbers police 100 ambulance 108 tourist helpline 1800111363, any specific local advisories. Keep it practical and concise."
            3 -> "Give best time to visit $destination, India. Include: best months or season to visit and why, months or season to avoid and why, best time of day for top 3 attractions in $destination, current season weather overview. Keep it concise with bullet points."
            4 -> "Give a food guide for $destination, India. Include: 4-5 must-try local dishes with brief description, famous local restaurants or food streets, vegetarian vs non-vegetarian options, approximate meal costs for budget mid and luxury. Keep it practical for travelers."
            else -> ""
        }
        // Ask Groq to answer directly in the app's language
        val languageNote = if (language.code == "en") "" else
            " Write the whole answer in ${language.english} (${language.native})."

        val text = try {
            GroqAi.chat(listOf("user" to prompt + languageNote))
        } catch (e: GroqAi.GroqException) {
            "⚠️ Groq error: ${e.message}"
        } catch (e: Exception) {
            tr("Unable to load content:") + " ${e.message}"
        }

        when (tab) {
            0 -> cultureContent = text
            1 -> languageContent = text
            2 -> safetyContent = text
            3 -> bestTimeContent = text
            4 -> foodContent = text
        }
        isLoading = false
    }

    LaunchedEffect(destination, language.code) {
        if (destination != null) {
            generateContent(selectedTab)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(tr("Destination Guide"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        if (destination != null) {
                            Text(tr(destination), fontSize = 12.sp, color = Color(0xFFB2DFDB))
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1A1A2E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        if (destination == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("📍", fontSize = 48.sp)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        tr("No destination selected"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF1A1A2E)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        tr("Go to Discover a Destination first\nto get your personalized guide"),
                        color = Color.Gray,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF5F5F5))
                    .padding(padding)
            ) {
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.White,
                    contentColor = Color(0xFF1A1A2E),
                    edgePadding = 8.dp
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = {
                                selectedTab = index
                                scope.launch {
                                    val content = when (index) {
                                        0 -> cultureContent
                                        1 -> languageContent
                                        2 -> safetyContent
                                        3 -> bestTimeContent
                                        4 -> foodContent
                                        else -> ""
                                    }
                                    if (content.isEmpty()) {
                                        generateContent(index)
                                    }
                                }
                            },
                            text = {
                                Text(
                                    tr(title),
                                    fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.sp
                                )
                            }
                        )
                    }
                }

                if (isLoading) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color(0xFF1A1A2E))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                tr("Generating guide for {0}...", tr(destination)),
                                color = Color.Gray,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    val content = when (selectedTab) {
                        0 -> cultureContent
                        1 -> languageContent
                        2 -> safetyContent
                        3 -> bestTimeContent
                        4 -> foodContent
                        else -> ""
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    ) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(2.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        when (selectedTab) {
                                            0 -> "🎭"
                                            1 -> "🗣️"
                                            2 -> "🛡️"
                                            3 -> "🗓️"
                                            4 -> "🍽️"
                                            else -> "📖"
                                        },
                                        fontSize = 24.sp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        tr("{0} Guide", tr(tabs[selectedTab])) + " — " + tr(destination),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = Color(0xFF1A1A2E)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    content,
                                    fontSize = 14.sp,
                                    color = Color(0xFF333333),
                                    lineHeight = 22.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "✨ " + tr("Powered by Groq AI"),
                            fontSize = 11.sp,
                            color = Color.Gray,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }
            }
        }
    }
}
