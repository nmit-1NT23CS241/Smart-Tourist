package com.smarttourism

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TravelPreparationScreen(
    viewModel: TourismViewModel,
    onBack: () -> Unit
) {
    val lastDest = viewModel.lastSelectedDestination.collectAsState().value
    val lastDestType = viewModel.lastSelectedDestinationType.collectAsState().value
    val lastDestSeasons = viewModel.lastSelectedDestinationSeasons.collectAsState().value
    val lastDestPermits = viewModel.lastSelectedDestinationPermits.collectAsState().value

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf(tr("📦 Packing"), tr("✅ Checklist"), tr("📄 Documents"))

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(tr("Travel Preparation"), fontWeight = FontWeight.Bold)
                        if (lastDest != null) {
                            Text(tr(lastDest), fontSize = 12.sp, color = Color(0xFFB2DFDB))
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1565C0),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF5F5F0))
                .padding(padding)
        ) {
            if (lastDest == null) {
                // No destination selected yet
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🧭", fontSize = 48.sp)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            tr("No destination selected yet"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color(0xFF1A1A2E)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            tr("Go to Discover a Destination first\nto get personalized preparation lists"),
                            fontSize = 13.sp,
                            color = Color(0xFF9E9E9E),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                // Tab row
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.White,
                    contentColor = Color(0xFF1565C0)
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title, fontSize = 12.sp) }
                        )
                    }
                }

                when (selectedTab) {
                    0 -> PackingListTab(destType = lastDestType ?: "nature", seasons = lastDestSeasons)
                    1 -> ChecklistTab(destType = lastDestType ?: "nature")
                    2 -> DocumentsTab(permitsRequired = lastDestPermits, destName = lastDest)
                }
            }
        }
    }
}

@Composable
fun PackingListTab(destType: String, seasons: List<String>) {
    val essentials = listOf(
        tr("Valid ID / Passport"), tr("Cash & Cards"), tr("Phone & Charger"),
        tr("Power bank"), tr("First aid kit"), tr("Medications"), tr("Water bottle")
    )

    val typeSpecific = when (destType) {
        "beach" -> listOf(tr("Sunscreen SPF 50+"), tr("Swimwear"), tr("Beach towel"), tr("Sunglasses"), tr("Flip flops"), tr("Snorkeling gear"), tr("Waterproof bag"))
        "nature" -> listOf(tr("Trekking shoes"), tr("Rain jacket"), tr("Insect repellent"), tr("Torch/Headlamp"), tr("Trekking pole"), tr("Warm layers"), tr("Binoculars"))
        "heritage" -> listOf(tr("Comfortable walking shoes"), tr("Modest clothing"), tr("Camera"), tr("Guidebook"), tr("Hat/Cap"), tr("Sunscreen"))
        "culture" -> listOf(tr("Modest clothing"), tr("Comfortable shoes"), tr("Camera"), tr("Local phrasebook"), tr("Dress code outfits"), tr("Scarf/Dupatta"))
        "adventure" -> listOf(tr("Trekking gear"), tr("Helmet"), tr("Safety harness"), tr("Gloves"), tr("Thermal wear"), tr("Waterproof jacket"), tr("Energy bars"))
        else -> listOf(tr("Comfortable shoes"), tr("Light clothing"), tr("Camera"), tr("Sunscreen"), tr("Hat"))
    }

    val isWinter = seasons.any { it.contains("Winter", true) || it.contains("Dec", true) || it.contains("Jan", true) || it.contains("Feb", true) }
    val isMonsoon = seasons.any { it.contains("Monsoon", true) || it.contains("Rain", true) }

    val seasonalItems = when {
        isWinter -> listOf(tr("Heavy jacket"), tr("Thermals"), tr("Gloves"), tr("Woollen socks"), tr("Beanie/Cap"))
        isMonsoon -> listOf(tr("Raincoat/Poncho"), tr("Waterproof shoes"), tr("Umbrella"), tr("Zip-lock bags"), tr("Quick-dry clothes"))
        else -> listOf(tr("Light breathable clothes"), tr("Sunscreen"), tr("Sunglasses"), tr("Cap/Hat"), tr("Hydration salts"))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        PackingSection(tr("🎒 Essentials"), essentials, Color(0xFF2E7D6E))
        Spacer(modifier = Modifier.height(12.dp))
        PackingSection("${if (destType == "beach") "🏖️" else if (destType == "nature") "🌿" else if (destType == "heritage") "🏛️" else if (destType == "adventure") "🧗" else "🎭"} " + tr("{0} Specific", tr(destType.replaceFirstChar { it.uppercase() })), typeSpecific, Color(0xFF1565C0))
        Spacer(modifier = Modifier.height(12.dp))
        PackingSection(tr("🌤️ Season Based"), seasonalItems, Color(0xFF6A1B9A))
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun PackingSection(title: String, items: List<String>, color: Color) {
    var expanded by remember { mutableStateOf(true) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = color)
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = color
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    items.forEach { item ->
                        var checked by remember { mutableStateOf(false) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { checked = it },
                                colors = CheckboxDefaults.colors(checkedColor = color)
                            )
                            Text(
                                item,
                                fontSize = 13.sp,
                                color = if (checked) Color(0xFF9E9E9E) else Color(0xFF1A1A2E),
                                textDecoration = if (checked) androidx.compose.ui.text.style.TextDecoration.LineThrough else null
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChecklistTab(destType: String) {
    val beforeTrip = listOf(
        tr("Book accommodation"), tr("Book transport tickets"), tr("Check weather forecast"),
        tr("Inform family/friends of itinerary"), tr("Buy travel insurance"),
        tr("Download offline maps"), tr("Exchange currency"), tr("Charge all devices")
    )

    val dayOf = listOf(
        tr("Check in online"), tr("Confirm hotel booking"), tr("Pack all items"),
        tr("Carry all documents"), tr("Charge phone fully"), tr("Download destination guide")
    )

    val atDestination = listOf(
        tr("Register at hotel"), tr("Note local emergency numbers"),
        tr("Locate nearest hospital"), tr("Check local transport options"),
        tr("Note nearest police station"), tr("Save offline maps")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        ChecklistSection(tr("📋 Before the Trip"), beforeTrip, Color(0xFF2E7D6E))
        Spacer(modifier = Modifier.height(12.dp))
        ChecklistSection(tr("🌅 Day of Travel"), dayOf, Color(0xFF1565C0))
        Spacer(modifier = Modifier.height(12.dp))
        ChecklistSection(tr("📍 At the Destination"), atDestination, Color(0xFF6A1B9A))
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun ChecklistSection(title: String, items: List<String>, color: Color) {
    var expanded by remember { mutableStateOf(true) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = color)
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = color
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    items.forEach { item ->
                        var checked by remember { mutableStateOf(false) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { checked = it },
                                colors = CheckboxDefaults.colors(checkedColor = color)
                            )
                            Text(
                                item,
                                fontSize = 13.sp,
                                color = if (checked) Color(0xFF9E9E9E) else Color(0xFF1A1A2E),
                                textDecoration = if (checked) androidx.compose.ui.text.style.TextDecoration.LineThrough else null
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DocumentsTab(permitsRequired: Boolean, destName: String) {
    val mandatoryDocs = listOf(
        tr("Government issued Photo ID (Aadhaar/Passport/Driving License)"),
        tr("Travel tickets (flight/train/bus)"),
        tr("Hotel booking confirmation"),
        tr("Travel insurance document"),
        tr("Emergency contact list")
    )

    val recommendedDocs = listOf(
        tr("Scanned copies of all IDs (stored digitally)"),
        tr("Vaccination certificates (if required)"),
        tr("Medical prescriptions"),
        tr("Bank/ATM cards"),
        tr("Travel itinerary printout")
    )

    val permitDocs = if (permitsRequired) listOf(
        tr("Inner Line Permit (ILP) — required for this destination"),
        tr("Forest department entry permit"),
        tr("Photography permit (if applicable)"),
        tr("Wildlife sanctuary entry pass")
    ) else listOf(
        tr("No special permits required for {0}", tr(destName))
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        if (permitsRequired) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("⚠️", fontSize = 20.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        tr("Special permits required for {0}!", tr(destName)),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color(0xFFB00020)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        DocumentSection(tr("📌 Mandatory Documents"), mandatoryDocs, Color(0xFFC62828))
        Spacer(modifier = Modifier.height(12.dp))
        DocumentSection(tr("📎 Recommended Documents"), recommendedDocs, Color(0xFF1565C0))
        Spacer(modifier = Modifier.height(12.dp))
        DocumentSection(tr("🪪 Permits & Special Documents"), permitDocs, Color(0xFF6A1B9A))
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun DocumentSection(title: String, items: List<String>, color: Color) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = color)
            Spacer(modifier = Modifier.height(10.dp))
            items.forEach { item ->
                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text("•", fontSize = 13.sp, color = color, modifier = Modifier.padding(top = 1.dp, end = 8.dp))
                    Text(item, fontSize = 13.sp, color = Color(0xFF1A1A2E), lineHeight = 18.sp)
                }
            }
        }
    }
}
