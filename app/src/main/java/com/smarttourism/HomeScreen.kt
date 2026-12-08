package com.smarttourism

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class HomeCard(
    val emoji: String,
    val title: String,
    val subtitle: String,
    val route: String,
    val color: Color
)

@Composable
fun HomeScreen(
    viewModel: TourismViewModel,
    onNavigate: (String) -> Unit
) {
    val cards = listOf(
        HomeCard("🧭", "Discover a Destination", "Find destinations based on your interests", "preferences", Color(0xFF2E7D6E)),
        HomeCard("🎒", "Travel Preparation", "Packing list, checklist & documents", "travel_preparation", Color(0xFF1565C0)),
        HomeCard("📖", "Destination Guide", "Culture, language & safety tips", "destination_guide", Color(0xFF6A1B9A)),
        HomeCard("⭐", "Attractions Explorer", "Popular spots & hidden gems", "attractions", Color(0xFFE65100)),
        HomeCard("🪪", "Digital Travel ID", "Store your travel documents", "digital_id", Color(0xFF00695C)),
        HomeCard("🏨", "Plan My Trip", "Hotels, transport & budget", "plan_trip", Color(0xFFC62828)),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F5F0))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF2E7D6E))
                    .padding(24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "SafarAI",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            tr("How can we help today?"),
                            fontSize = 16.sp,
                            color = Color(0xFFB2DFDB)
                        )
                    }
                    // Change language from the Home screen too
                    LanguageChip()
                }
            }

            // Last destination banner
            val lastDest = viewModel.lastSelectedDestination.collectAsState().value
            if (lastDest != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📍", fontSize = 20.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                tr("Last destination"),
                                fontSize = 11.sp,
                                color = Color(0xFF388E3C)
                            )
                            Text(
                                tr(lastDest),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color(0xFF1B5E20)
                            )
                        }
                    }
                }
            }

            // Cards grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(cards) { card ->
                    HomeCardItem(card = card, onClick = { onNavigate(card.route) })
                }
            }
        }

        // SafarAI Assistant (AI chatbot) button
        FloatingActionButton(
            onClick = { onNavigate("chat") },
            containerColor = Color(0xFF2E7D6E),
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Text("💬", fontSize = 24.sp)
        }
    }
}

@Composable
fun HomeCardItem(card: HomeCard, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.9f)
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(3.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(card.color.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(card.emoji, fontSize = 26.sp)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                tr(card.title),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color(0xFF1A1A2E),
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                tr(card.subtitle),
                fontSize = 11.sp,
                color = Color(0xFF9E9E9E),
                textAlign = TextAlign.Center,
                lineHeight = 15.sp
            )
        }
    }
}
