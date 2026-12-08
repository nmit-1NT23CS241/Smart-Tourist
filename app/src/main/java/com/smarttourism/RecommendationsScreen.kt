package com.smarttourism

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecommendationsScreen(viewModel: TourismViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()
    var avoidCrowds by remember { mutableStateOf(false) }

    val filteredRecommendations = remember(uiState.recommendations, avoidCrowds) {
        if (avoidCrowds) uiState.recommendations.filter { it.crowd_level != "High" }
        else uiState.recommendations
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("SafarAI Recommendations"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (uiState.recommendations.isNotEmpty()) {
                        FilterChip(
                            selected = avoidCrowds,
                            onClick = { avoidCrowds = !avoidCrowds },
                            label = {
                                Text(
                                    tr("Avoid Crowds"),
                                    fontSize = 12.sp,
                                    fontWeight = if (avoidCrowds) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            modifier = Modifier.padding(end = 8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White,
                                selectedLabelColor = Color(0xFF2E7D6E),
                                containerColor = Color(0x33FFFFFF),
                                labelColor = Color.White
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = avoidCrowds,
                                borderColor = Color.White,
                                selectedBorderColor = Color.White,
                                borderWidth = 1.dp,
                                selectedBorderWidth = 1.dp
                            )
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF2E7D6E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF5F5F0))
                .padding(padding)
        ) {
            when {
                uiState.isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = Color(0xFF2E7D6E))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(tr("RL model finding best destinations..."), color = Color(0xFF6B6B80))
                    }
                }
                uiState.error != null -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("⚠️ ${uiState.error}", color = Color(0xFFB00020), textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { viewModel.getRecommendations() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D6E))
                        ) { Text(tr("Retry")) }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        uiState.modelInfo?.let { info ->
                            item {
                                ModelInfoBanner(info.interactions, info.learning_mode, info.exploration_rate)
                            }
                        }
                        if (filteredRecommendations.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(40.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        tr("No destinations match your crowd preference.\nTry turning off the filter."),
                                        textAlign = TextAlign.Center,
                                        color = Color(0xFF6B6B80),
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        } else {
                            items(filteredRecommendations) { rec ->
                                RecommendationCard(
                                    recommendation = rec,
                                    viewModel = viewModel,
                                    onLike = { viewModel.sendFeedback(rec.id, true) },
                                    onDislike = { viewModel.sendFeedback(rec.id, false) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ModelInfoBanner(interactions: Int, learningMode: String, explorationRate: Double) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🤖", fontSize = 20.sp)
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    tr("RL Model — {0}", tr(learningMode.replaceFirstChar { it.uppercase() })),
                    fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1B5E20)
                )
                Text(
                    tr("{0} interactions • exploration {1}%", interactions, (explorationRate * 100).roundToInt()),
                    fontSize = 11.sp, color = Color(0xFF388E3C)
                )
            }
        }
    }
}

@Composable
fun RecommendationCard(
    recommendation: Recommendation,
    viewModel: TourismViewModel,
    onLike: () -> Unit,
    onDislike: () -> Unit
) {
    val typeEmoji = mapOf(
        "nature" to "🌿", "heritage" to "🏛️", "beach" to "🏖️",
        "culture" to "🎭", "adventure" to "🧗"
    )
    val crowdColor = when (recommendation.crowd_level) {
        "Low" -> Color(0xFF2E7D32)
        "Medium" -> Color(0xFFF57F17)
        else -> Color(0xFFC62828)
    }
    var feedbackGiven by remember { mutableStateOf<Boolean?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var selectedForTrip by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selectedForTrip) Color(0xFFE8F5E9) else Color.White
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(typeEmoji[recommendation.type] ?: "📍", fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            tr(recommendation.name),
                            fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF1A1A2E)
                        )
                    }
                    Text(
                        "📍 " + tr(recommendation.state),
                        fontSize = 12.sp, color = Color(0xFF6B6B80),
                        modifier = Modifier.padding(start = 24.dp, top = 2.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .background(Color(0xFF2E7D6E), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        "${(recommendation.score * 100).roundToInt()}%",
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp
                    )
                }
            }

            // Season suitability badge
            recommendation.season_suitability?.let { suitability ->
                if (recommendation.travel_month_name != null && suitability != "okay") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .background(
                                if (suitability == "best") Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
                                RoundedCornerShape(20.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            if (suitability == "best")
                                "✅ " + tr("Great time to visit in {0}", tr(recommendation.travel_month_name ?: ""))
                            else
                                "⚠️ " + tr("Not ideal in {0}", tr(recommendation.travel_month_name ?: "")),
                            fontSize = 11.sp,
                            color = if (suitability == "best") Color(0xFF2E7D6E) else Color(0xFFB00020),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Seasonal temperature
            recommendation.seasonal_temp?.let { temp ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "🌡️ " + tr("Avg temp in {0}: {1}", tr(recommendation.travel_month_name ?: ""), temp),
                    fontSize = 12.sp, color = Color(0xFF555555)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color(0xFFF0F0F0))
            Spacer(modifier = Modifier.height(12.dp))

            // Stats row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatItem("💰", "₹${"%,d".format(recommendation.estimated_cost)}", tr("Cost"))
                StatItem("🌱", "${recommendation.sustainability}/10", tr("Eco"))
                StatItem("👥", tr(recommendation.crowd_level), tr("Crowd"), crowdColor)
                recommendation.weather?.let {
                    StatItem("🌡️", "${it.temp_c}°C", tr("Now"))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "✓ " + tr(recommendation.match_reason),
                fontSize = 12.sp, color = Color(0xFF2E7D6E), fontWeight = FontWeight.Medium
            )

            // Expand toggle
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (expanded) tr("Show less") else tr("Show more details"),
                    fontSize = 12.sp, color = Color(0xFF2E7D6E), fontWeight = FontWeight.Medium
                )
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null, tint = Color(0xFF2E7D6E), modifier = Modifier.size(16.dp)
                )
            }

            // Expanded content
            AnimatedVisibility(visible = expanded) {
                Column {
                    HorizontalDivider(color = Color(0xFFF0F0F0))
                    Spacer(modifier = Modifier.height(10.dp))

                    Text(tr("About"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF1A1A2E))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(tr(recommendation.description), fontSize = 13.sp, color = Color(0xFF555555), lineHeight = 20.sp)

                    // Weather section
                    recommendation.weather?.let { w ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(tr("Current Weather"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF1A1A2E))
                        Spacer(modifier = Modifier.height(6.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (w.is_suitable) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        tr(w.description),
                                        fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                        color = if (w.is_suitable) Color(0xFF2E7D6E) else Color(0xFFB00020)
                                    )
                                    Text(
                                        if (w.is_suitable) tr("Good to visit") else tr("Conditions poor"),
                                        fontSize = 11.sp,
                                        color = if (w.is_suitable) Color(0xFF2E7D6E) else Color(0xFFB00020),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text("🌡️ ${w.temp_c}°C", fontSize = 12.sp, color = Color(0xFF555555))
                                    Text(tr("Feels {0}°C", w.feels_like), fontSize = 12.sp, color = Color(0xFF555555))
                                    Text("💧 ${w.humidity}%", fontSize = 12.sp, color = Color(0xFF555555))
                                    Text("💨 ${w.wind_kmh} km/h", fontSize = 12.sp, color = Color(0xFF555555))
                                }
                            }
                        }
                    }

                    // Best seasons
                    recommendation.best_seasons?.takeIf { it.isNotEmpty() }?.let { seasons ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(tr("Best Seasons"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF1A1A2E))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("🗓️ " + tr(seasons.joinToString(", ")), fontSize = 12.sp, color = Color(0xFF555555))
                    }

                    // Activities
                    recommendation.activities?.takeIf { it.isNotEmpty() }?.let { activities ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(tr("Activities"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF1A1A2E))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("🎯 " + tr(activities.joinToString(", ")), fontSize = 12.sp, color = Color(0xFF555555))
                    }

                    // Local cuisine
                    recommendation.local_cuisine?.takeIf { it.isNotEmpty() }?.let { cuisine ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(tr("Local Cuisine"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF1A1A2E))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("🍽️ " + tr(cuisine.joinToString(", ")), fontSize = 12.sp, color = Color(0xFF555555))
                    }

                    // Ideal days
                    recommendation.ideal_days?.let { days ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            "📅 " + tr("Ideal stay: {0} days", days.toInt()),
                            fontSize = 12.sp, color = Color(0xFF555555), fontWeight = FontWeight.Medium
                        )
                    }

                    // Tags
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(tr("Travel tags"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF1A1A2E))
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        recommendation.tags.forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .background(Color(0xFFE8F5E9), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    tr(tag.replaceFirstChar { it.uppercase() }),
                                    fontSize = 11.sp, color = Color(0xFF2E7D6E), fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            // Feedback buttons
            if (feedbackGiven == null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { feedbackGiven = true; onLike() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF2E7D6E)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("Love it"), fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = { feedbackGiven = false; onDislike() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF9E9E9E)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(tr("Not for me"), fontSize = 13.sp)
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    if (feedbackGiven == true) tr("Thanks! Model updated.") else tr("Noted. We'll improve."),
                    fontSize = 13.sp, color = Color(0xFF2E7D6E), fontWeight = FontWeight.Medium
                )
            }

            // Select for Trip button
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    viewModel.selectDestination(recommendation)
                    selectedForTrip = true
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (selectedForTrip) Color(0xFF2E7D6E) else Color(0xFF1565C0)
                ),
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (selectedForTrip) Color(0xFF2E7D6E) else Color(0xFF1565C0)
                )
            ) {
                Text(
                    if (selectedForTrip) "✅ " + tr("Selected for Trip Planning") else "📍 " + tr("Select for Trip Planning"),
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
fun StatItem(emoji: String, value: String, label: String, valueColor: Color = Color(0xFF1A1A2E)) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 16.sp)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = valueColor)
        Text(label, fontSize = 10.sp, color = Color(0xFF9E9E9E))
    }
}
