package com.smarttourism

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

// ─────────────────────────────────────────────────────────────────────────────
//  🏨 Plan My Trip
//  P1 setup · P2 transport comparison (+CO₂ and badges) · P3 local transport
//  P4 stays + booking links · P5 budget chart · P6 fits-your-budget + savings
//  P7 split with friends · P8 day-by-day itinerary · P9 save & share · P10 tips
// ─────────────────────────────────────────────────────────────────────────────

private val PlanRed = Color(0xFFC62828)
private val GoodGreen = Color(0xFF2E7D32)
private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

@Composable
fun PlanMyTripScreen(
    viewModel: TourismViewModel,
    trip: TripViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val destination = viewModel.lastSelectedDestination.collectAsState().value
    val budgetMax = viewModel.budgetMax.collectAsState().value
    val idealDays = viewModel.lastSelectedIdealDays.collectAsState().value
    val travelStyle = viewModel.travelType.collectAsState().value
    val language = LanguageManager.current.value
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        trip.ensureUserData(travelStyle)
        trip.prefillFromDiscover(budgetMax, idealDays)
    }
    // Attractions are needed for the itinerary and the map position
    LaunchedEffect(destination, language.code) {
        if (destination != null) trip.loadExplorer(destination)
    }

    var tab by rememberSaveable { mutableStateOf(0) }
    val plan = trip.plan?.takeIf { it.destination == destination }

    // Live numbers: they update as soon as the user changes travellers, nights, transport or stay
    val options = if (plan != null) trip.transportOptions() else emptyList()
    val badges = transportBadges(options)
    val selectedOption = options.firstOrNull { it.mode == trip.selectedTransport && it.available }
    val selectedStay = plan?.stays?.firstOrNull { it.tier == trip.selectedStayTier }
    val budget = if (plan != null) trip.budgetFor() else null
    val savingIdeas = if (plan != null) trip.savings() else emptyList()
    val days = if (plan != null) trip.itineraryDays() else emptyList()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TripBackground)
    ) {
        HeroHeader(
            title = tr("Plan My Trip"),
            colors = listOf(Color(0xFFD32F2F), Color(0xFF8E0000)),
            onBack = onBack
        ) {
            Text(
                if (destination != null) tr(destination) else tr("No destination selected"),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                maxLines = 2
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (plan != null) {
                    HeaderChip("📍 ${plan.fromCity} → ${tr(plan.baseTown)}")
                    HeaderChip("📏 ~${plan.straightKm.roundToInt()} km")
                }
                HeaderChip("🗓️ " + tr("{0} nights", trip.nights))
                HeaderChip("👥 ${trip.adults + trip.children}")
            }
        }

        if (destination == null) {
            EmptyState(
                emoji = "🧭",
                title = tr("Pick a destination first"),
                message = tr("Go to Discover a Destination and tap \"Select for Trip Planning\" on a place you like."),
                buttonText = tr("Discover a Destination"),
                onButton = { onNavigate("preferences") }
            )
        } else LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item { TripSetupCard(trip = trip, destination = destination, hasPlan = plan != null) }

            if (trip.savedTrips.isNotEmpty()) {
                item { SavedTripsCard(trip = trip, context = context) }
            }

            if (trip.planLoading) {
                item { LoadingState(tr("Planning your trip to {0}…", tr(destination))) }
            }

            val error = trip.planError
            if (error != null && !trip.planLoading) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))
                    ) {
                        Text("⚠️ " + tr(error), color = Color(0xFFB00020), fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            if (plan != null && budget != null) {
                item { SummaryCard(trip = trip, budget = budget, option = selectedOption, stay = selectedStay) }

                item {
                    val tabs = listOf(
                        "🚆 " + tr("Getting there"),
                        "🛺 " + tr("Getting around"),
                        "🏨 " + tr("Stay"),
                        "💰 " + tr("Budget"),
                        "🗓️ " + tr("Itinerary"),
                        "💡 " + tr("Tips")
                    )
                    ScrollableTabRow(
                        selectedTabIndex = tab,
                        containerColor = Color.White,
                        contentColor = PlanRed,
                        edgePadding = 8.dp,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        tabs.forEachIndexed { index, title ->
                            Tab(
                                selected = tab == index,
                                onClick = { tab = index },
                                text = {
                                    Text(title, fontSize = 13.sp, fontWeight = if (tab == index) FontWeight.Bold else FontWeight.Normal)
                                }
                            )
                        }
                    }
                }

                when (tab) {
                    0 -> transportSection(trip, plan, options, badges)
                    1 -> localSection(plan)
                    2 -> staySection(trip, plan)
                    3 -> budgetSection(trip, budget, savingIdeas, context)
                    4 -> itinerarySection(trip, plan, selectedOption, days, onNavigate)
                    else -> tipsSection(trip, plan, selectedOption)
                }

                // Save & share (P9)
                item {
                    val summary = tripSummary(trip, plan, selectedOption, selectedStay, budget, days)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                trip.saveTrip(summary, budget.total) { ok ->
                                    Toast.makeText(
                                        context,
                                        if (ok) tr("Trip saved") else tr("Couldn't save the trip. Check your internet."),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PlanRed),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                        ) { Text("💾 " + tr("Save trip")) }
                        OutlinedButton(
                            onClick = { shareText(context, summary) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                        ) { Text("📤 " + tr("Share")) }
                    }
                }
            }
        }
    }
}

// ── P1: trip setup ───────────────────────────────────────────────────────────

@Composable
private fun TripSetupCard(trip: TripViewModel, destination: String, hasPlan: Boolean) {
    val context = LocalContext.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("🧳 " + tr("Your trip"))

            OutlinedTextField(
                value = trip.fromCity,
                onValueChange = { trip.updateFromCity(it) },
                label = { Text(tr("Starting from")) },
                placeholder = { Text(tr("e.g. Bengaluru")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    if (trip.locating) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(onClick = { trip.detectLocation() }) { Text("📍 " + tr("Locate"), fontSize = 12.sp) }
                    }
                }
            )
            trip.locationMessage?.let { Text(tr(it), fontSize = 12.sp, color = PlanRed) }

            // Dates (native calendar)
            OutlinedButton(
                onClick = {
                    val d = trip.startDate
                    DatePickerDialog(
                        context,
                        { _, year, month, day -> trip.startDate = LocalDate.of(year, month + 1, day) },
                        d.year, d.monthValue - 1, d.dayOfMonth
                    ).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("🗓️ " + tr("Start: {0}", trip.startDate.format(dateFormat)), color = TripInk)
            }
            Text(
                tr("Back home on {0}", trip.startDate.plusDays(trip.nights.toLong()).format(dateFormat)),
                fontSize = 12.sp,
                color = TripMuted
            )

            Stepper(tr("Nights"), trip.nights, 1, 14, { trip.nights = it })
            Stepper(tr("Adults"), trip.adults, 1, 10, { trip.adults = it })
            Stepper(tr("Children (under 12)"), trip.children, 0, 8, { trip.children = it })

            Text(tr("Comfort level"), fontSize = 14.sp, color = TripInk)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChoiceChip("🎒 " + tr("Budget"), trip.tier == "budget", PlanRed) { trip.tier = "budget"; trip.selectedStayTier = "budget" }
                ChoiceChip("🧳 " + tr("Mid-range"), trip.tier == "mid", PlanRed) { trip.tier = "mid"; trip.selectedStayTier = "mid" }
                ChoiceChip("💎 " + tr("Luxury"), trip.tier == "luxury", PlanRed) { trip.tier = "luxury"; trip.selectedStayTier = "luxury" }
            }

            // Inclusive travel
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("♿ " + tr("Step-free access needed"), fontSize = 14.sp, color = TripInk)
                    Text(tr("We'll add accessibility tips for stays and transport."), fontSize = 11.sp, color = TripMuted)
                }
                Switch(
                    checked = trip.needsStepFree,
                    onCheckedChange = { trip.needsStepFree = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = TripTeal)
                )
            }

            OutlinedTextField(
                value = if (trip.budget == 0) "" else trip.budget.toString(),
                onValueChange = { text ->
                    val digits = text.filter { it.isDigit() }.take(8)
                    trip.budget = digits.toIntOrNull() ?: 0
                },
                label = { Text(tr("Your total budget (₹)")) },
                placeholder = { Text(tr("e.g. 40000")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { trip.generatePlan(destination) },
                enabled = !trip.planLoading,
                colors = ButtonDefaults.buttonColors(containerColor = PlanRed),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text(
                    if (hasPlan) "🔄 " + tr("Update my plan") else "✨ " + tr("Plan my trip"),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ── Summary at the top of the plan ───────────────────────────────────────────

@Composable
private fun SummaryCard(trip: TripViewModel, budget: BudgetResult, option: TransportOption?, stay: StayTier?) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A2E))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tr("Estimated total"), color = Color(0xFFB0B3C6), fontSize = 12.sp)
                    Text(rupees(budget.total), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 30.sp)
                    Text(tr("≈ {0} per adult", rupees(budget.perAdult)), color = Color(0xFFB0B3C6), fontSize = 13.sp)
                }
                DonutChart(
                    parts = budget.lines.map { it.amount.toFloat() to Color(it.color) },
                    modifier = Modifier.size(76.dp),
                    thickness = 12.dp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (trip.budget > 0) {
                    val diff = trip.budget - budget.total
                    if (diff >= 0) {
                        TagPill("✅ " + tr("Fits your budget · {0} to spare", rupees(diff)), Color(0xFFC8E6C9), Color(0xFF1B5E20))
                    } else {
                        TagPill("⚠️ " + tr("{0} over your budget", rupees(-diff)), Color(0xFFFFCDD2), Color(0xFFB71C1C))
                    }
                }
                if (option != null) TagPill("${option.emoji} ${tr(option.title)}", Color(0xFF2C2C48), Color.White)
                if (stay != null) TagPill("🏨 " + tr(tierLabel(stay.tier)), Color(0xFF2C2C48), Color.White)
            }
        }
    }
}

// ── P2: getting there ────────────────────────────────────────────────────────

private fun LazyListScope.transportSection(
    trip: TripViewModel,
    plan: TripPlan,
    options: List<TransportOption>,
    badges: Map<String, List<String>>
) {
    item {
        Text(
            tr("Approximate one-way times and prices for {0} travellers. Tap an option to use it in your budget.", trip.adults + trip.children),
            fontSize = 13.sp,
            color = TripMuted,
            modifier = Modifier.padding(16.dp)
        )
    }
    items(options.sortedByDescending { it.available }, key = { it.mode }) { option ->
        TransportCard(
            option = option,
            badges = badges[option.mode] ?: emptyList(),
            selected = option.mode == trip.selectedTransport,
            travellers = trip.adults + trip.children,
            onSelect = { if (option.available) trip.selectedTransport = option.mode }
        )
    }
    // Eco comparison
    val flight = options.firstOrNull { it.mode == "flight" && it.available }
    val train = options.firstOrNull { it.mode == "train" && it.available }
    if (flight != null && train != null && flight.co2PerPersonKg > train.co2PerPersonKg) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))
            ) {
                Text(
                    "🌱 " + tr("Taking the train instead of flying saves about {0} kg of CO₂ per person, one way.",
                        (flight.co2PerPersonKg - train.co2PerPersonKg).roundToInt()),
                    fontSize = 13.sp,
                    color = Color(0xFF1B5E20),
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
    if (plan.lastMile.isNotBlank()) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("🚏 " + tr("From the airport or station"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(plan.lastMile, fontSize = 13.sp, color = Color(0xFF444455), lineHeight = 19.sp)
                }
            }
        }
    }
}

@Composable
private fun TransportCard(
    option: TransportOption,
    badges: List<String>,
    selected: Boolean,
    travellers: Int,
    onSelect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable(enabled = option.available) { onSelect() },
        shape = RoundedCornerShape(16.dp),
        border = if (selected) BorderStroke(2.dp, PlanRed) else null,
        colors = CardDefaults.cardColors(containerColor = if (option.available) Color.White else Color(0xFFF2F2F2))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = selected,
                    onClick = onSelect,
                    enabled = option.available,
                    colors = RadioButtonDefaults.colors(selectedColor = PlanRed)
                )
                Text(option.emoji, fontSize = 24.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(tr(option.title), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (option.available) TripInk else TripMuted)
                    Text("★".repeat(option.comfort) + "☆".repeat(5 - option.comfort) + "  " + tr("comfort"), fontSize = 11.sp, color = Color(0xFFFFA000))
                }
            }
            if (!option.available) {
                Text(
                    "🚫 " + tr("Not a practical option for this route") + if (option.note.isNotBlank()) " · ${option.note}" else "",
                    fontSize = 12.sp,
                    color = TripMuted,
                    modifier = Modifier.padding(start = 12.dp, top = 4.dp)
                )
            } else {
                if (badges.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 12.dp, top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        badges.forEach { TagPill(tr(it), Color(0xFFFFF3E0), Color(0xFFBF360C)) }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    Metric("⏱️", formatHours(option.hours), tr("one way"))
                    Metric("💰", rupees(option.perPersonOneWay), tr("per person"))
                    Metric("🌱", "${option.co2PerPersonKg.roundToInt()} kg", tr("CO₂ / person"))
                }
                Text(
                    tr("Return trip for {0}: {1}", travellers, rupees(option.returnTotal)),
                    fontSize = 12.sp,
                    color = TripMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                )
                if (option.hub.isNotBlank()) InfoLine("📍", option.hub)
                if (option.note.isNotBlank()) InfoLine("ℹ️", option.note)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    option.links.forEach { (label, url) -> LinkButton("🔗 " + tr(label), url, color = PlanRed) }
                }
            }
        }
    }
}

@Composable
private fun Metric(emoji: String, value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 16.sp)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TripInk)
        Text(label, fontSize = 10.sp, color = TripMuted)
    }
}

// ── P3: getting around ───────────────────────────────────────────────────────

private fun LazyListScope.localSection(plan: TripPlan) {
    item { SectionTitle("🛺 " + tr("Local transport in {0}", tr(plan.baseTown)), Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
    if (plan.localModes.isEmpty()) {
        item { Text(tr("No local transport details available."), color = TripMuted, modifier = Modifier.padding(horizontal = 16.dp)) }
    }
    items(plan.localModes) { mode ->
        val (label, bg, fg) = when (mode.availability) {
            "easy" -> Triple(tr("Easy to find"), Color(0xFFE8F5E9), Color(0xFF1B5E20))
            "rare" -> Triple(tr("Rare"), Color(0xFFFFEBEE), Color(0xFFB71C1C))
            else -> Triple(tr("Limited"), Color(0xFFFFF8E1), Color(0xFF8D6E00))
        }
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 5.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                Text(mode.emoji, fontSize = 26.sp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(mode.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TripInk, modifier = Modifier.weight(1f))
                        TagPill(label, bg, fg)
                    }
                    if (mode.fare.isNotBlank()) InfoLine("💰", mode.fare)
                    if (mode.tip.isNotBlank()) InfoLine("💡", mode.tip)
                }
            }
        }
    }
    if (plan.localApps.isNotEmpty()) {
        item {
            Column(modifier = Modifier.padding(16.dp)) {
                SectionTitle("📱 " + tr("Apps that work here"))
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) { plan.localApps.forEach { TagPill(it, Color.White) } }
            }
        }
    }
    if (plan.localTips.isNotEmpty()) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("🛡️ " + tr("Stay safe and avoid scams"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    plan.localTips.forEach { InfoLine("•", it) }
                }
            }
        }
    }
}

// ── P4: stay ─────────────────────────────────────────────────────────────────

private fun LazyListScope.staySection(trip: TripViewModel, plan: TripPlan) {
    item {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            plan.stays.forEach { stay ->
                val selected = stay.tier == trip.selectedStayTier
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { trip.selectedStayTier = stay.tier },
                    shape = RoundedCornerShape(14.dp),
                    border = if (selected) BorderStroke(2.dp, PlanRed) else null,
                    colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFFFFEBEE) else Color.White)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            when (stay.tier) { "budget" -> "🎒"; "luxury" -> "💎"; else -> "🧳" },
                            fontSize = 22.sp
                        )
                        Text(tr(tierLabel(stay.tier)), fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center)
                        Text(
                            "${rupees(stay.minPrice)}–${rupees(stay.maxPrice)}",
                            fontSize = 11.sp,
                            color = TripMuted,
                            textAlign = TextAlign.Center
                        )
                        Text(tr("per night"), fontSize = 10.sp, color = TripMuted)
                    }
                }
            }
        }
    }

    val stay = plan.stays.firstOrNull { it.tier == trip.selectedStayTier } ?: return
    val checkOut = trip.startDate.plusDays(trip.nights.toLong())
    val rooms = roomsNeeded(trip.adults, trip.children)

    item {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                InfoLine("🛏️", tr("{0} room(s) for {1} travellers · {2} nights", rooms, trip.adults + trip.children, trip.nights))
                if (stay.types.isNotBlank()) InfoLine("🏠", stay.types)
                Spacer(modifier = Modifier.height(8.dp))
                if (stay.areas.isNotEmpty()) {
                    Text("📍 " + tr("Best areas to stay"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    stay.areas.forEach { area ->
                        Column(modifier = Modifier.padding(top = 6.dp)) {
                            Text(area.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TripInk)
                            if (area.why.isNotBlank()) Text(area.why, fontSize = 12.sp, color = TripMuted)
                        }
                    }
                }
                if (plan.stayTip.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    InfoLine("💡", plan.stayTip)
                }
                if (trip.needsStepFree && plan.accessibleTip.isNotBlank()) {
                    InfoLine("♿", plan.accessibleTip, Color(0xFF0D47A1))
                }
            }
        }
    }

    item {
        Column(modifier = Modifier.padding(16.dp)) {
            SectionTitle("🔎 " + tr("Compare live prices"))
            Text(
                tr("Prices above are typical ranges. These sites show today's lowest prices for your dates and group."),
                fontSize = 12.sp,
                color = TripMuted
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinkButton("Booking.com", bookingUrl(plan.baseTown, trip.startDate, checkOut, trip.adults, trip.children, rooms), filled = true, color = Color(0xFF003580))
                LinkButton("Airbnb", airbnbUrl(plan.baseTown, trip.startDate, checkOut, trip.adults, trip.children), filled = true, color = Color(0xFFFF385C))
                LinkButton("Google Hotels", googleHotelsUrl(plan.baseTown, trip.startDate, checkOut), filled = true, color = Color(0xFF1A73E8))
            }
        }
    }
}

// ── P5, P6, P7: budget ───────────────────────────────────────────────────────

private fun LazyListScope.budgetSection(
    trip: TripViewModel,
    budget: BudgetResult,
    savings: List<Saving>,
    context: Context
) {
    item {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(190.dp)) {
                    DonutChart(
                        parts = budget.lines.map { it.amount.toFloat() to Color(it.color) },
                        modifier = Modifier.fillMaxSize(),
                        thickness = 24.dp
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tr("Total"), fontSize = 12.sp, color = TripMuted)
                        Text(rupees(budget.total), fontWeight = FontWeight.Bold, fontSize = 22.sp, color = TripInk)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                budget.lines.forEach { line ->
                    val share = if (budget.total > 0) line.amount.toFloat() / budget.total else 0f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .background(Color(line.color), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("${line.emoji} ${tr(line.label)}", fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(rupees(line.amount), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            " ${(share * 100).roundToInt()}%",
                            fontSize = 11.sp,
                            color = TripMuted,
                            modifier = Modifier.width(40.dp),
                            textAlign = TextAlign.End
                        )
                    }
                }
            }
        }
    }

    // P6: fits your budget?
    item {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("🎯 " + tr("Fits your budget?"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(6.dp))
                when {
                    trip.budget == 0 -> Text(
                        tr("Enter your total budget in \"Your trip\" above to compare."),
                        fontSize = 13.sp,
                        color = TripMuted
                    )
                    budget.total <= trip.budget -> {
                        Text(
                            "🎉 " + tr("Yes! You have {0} to spare.", rupees(trip.budget - budget.total)),
                            fontSize = 14.sp,
                            color = GoodGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                        ProgressBar(budget.total.toFloat() / trip.budget, GoodGreen, Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                    else -> {
                        Text(
                            "⚠️ " + tr("You're {0} over. Here's how to bring it down:", rupees(budget.total - trip.budget)),
                            fontSize = 14.sp,
                            color = Color(0xFFB71C1C),
                            fontWeight = FontWeight.SemiBold
                        )
                        ProgressBar(1f, Color(0xFFE53935), Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    }
                }
                if (trip.budget > 0 && savings.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    savings.take(3).forEach { saving ->
                        val argText = if (saving.kind == "nights") saving.arg else tr(saving.arg)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .background(Color(0xFFF7F7F7), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr(saving.title, argText), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(tr("Saves {0}", rupees(saving.amount)), fontSize = 12.sp, color = GoodGreen)
                            }
                            TextButton(onClick = { trip.applySaving(saving) }) { Text(tr("Apply")) }
                        }
                    }
                }
            }
        }
    }

    // P7: split with friends
    item {
        val people = trip.adults + trip.children
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFEDE7F6)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("👥 " + tr("Split with friends"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF4527A0))
                Spacer(modifier = Modifier.height(6.dp))
                Text(tr("Each adult pays {0}", rupees(budget.perAdult)), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (trip.children > 0) Text(tr("Each child (half share): {0}", rupees(budget.perChild)), fontSize = 13.sp)
                Text(tr("{0} travellers · total {1}", people, rupees(budget.total)), fontSize = 12.sp, color = TripMuted)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        val text = buildString {
                            appendLine("👥 " + tr("SafarAI trip split"))
                            budget.lines.forEach { appendLine("${it.emoji} ${tr(it.label)}: ${rupees(it.amount)}") }
                            appendLine("💰 " + tr("Total") + ": " + rupees(budget.total))
                            appendLine(tr("Each adult pays {0}", rupees(budget.perAdult)))
                            if (trip.children > 0) appendLine(tr("Each child (half share): {0}", rupees(budget.perChild)))
                        }
                        shareText(context, text)
                    },
                    shape = RoundedCornerShape(10.dp)
                ) { Text("📤 " + tr("Send split to friends")) }
            }
        }
    }
}

// ── P8: itinerary ────────────────────────────────────────────────────────────

private fun LazyListScope.itinerarySection(
    trip: TripViewModel,
    plan: TripPlan,
    option: TransportOption?,
    days: List<DayPlan>,
    onNavigate: (String) -> Unit
) {
    val totalDays = trip.nights + 1
    val sightseeingDays = (trip.nights - 1).coerceAtLeast(1)

    item {
        DayCard(
            title = tr("Day {0}", 1) + " · " + tr("Travel day"),
            date = trip.startDate,
            lines = listOfNotNull(
                option?.let { "${it.emoji} " + tr("{0} from {1}", tr(it.title), plan.fromCity) + " (~${formatHours(it.hours)})" },
                if (plan.lastMile.isNotBlank()) "🚏 " + plan.lastMile else null,
                "🏨 " + tr("Check in and rest"),
                "🌆 " + tr("Evening: walk around and try local food")
            )
        )
    }

    val explorerReady = trip.explorer?.destination == plan.destination
    if (!explorerReady) {
        item {
            if (trip.explorerLoading) {
                LoadingState(tr("Loading attractions for your itinerary…"))
            } else {
                EmptyState(
                    emoji = "⭐",
                    title = tr("Add sightseeing"),
                    message = tr("Load attractions to fill your days automatically."),
                    buttonText = tr("Load attractions"),
                    onButton = { trip.loadExplorer(plan.destination) }
                )
            }
        }
    } else {
        if (trip.selectedForDay.isEmpty()) {
            item {
                Text(
                    "✨ " + tr("Showing SafarAI's top picks. Choose your own spots in Attractions Explorer."),
                    fontSize = 12.sp,
                    color = TripMuted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
        if (days.size > sightseeingDays) {
            item {
                Text(
                    "⚠️ " + tr("Your spots need {0} days but the trip has {1} sightseeing days. Add a night or remove some spots.", days.size, sightseeingDays),
                    fontSize = 12.sp,
                    color = Color(0xFFB71C1C),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
        items(days, key = { it.day }) { day ->
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                DayTimelineCard(
                    day = day,
                    near = plan.baseTown,
                    title = tr("Day {0}", day.day + 1) + " · " + trip.startDate.plusDays(day.day.toLong()).format(DateTimeFormatter.ofPattern("d MMM"))
                )
            }
        }
    }

    item {
        DayCard(
            title = tr("Day {0}", totalDays) + " · " + tr("Going home"),
            date = trip.startDate.plusDays(trip.nights.toLong()),
            lines = listOfNotNull(
                "🧳 " + tr("Check out and pick up souvenirs"),
                option?.let { "${it.emoji} " + tr("{0} back to {1}", tr(it.title), plan.fromCity) }
            )
        )
    }

    item {
        OutlinedButton(
            onClick = { onNavigate("attractions") },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) { Text("⭐ " + tr("Change spots in Attractions Explorer")) }
    }
}

@Composable
private fun DayCard(title: String, date: LocalDate, lines: List<String>) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8F6))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = PlanRed)
            Text(date.format(dateFormat), fontSize = 12.sp, color = TripMuted)
            Spacer(modifier = Modifier.height(8.dp))
            lines.forEach { line ->
                Text(line, fontSize = 13.sp, color = Color(0xFF333344), lineHeight = 19.sp, modifier = Modifier.padding(vertical = 2.dp))
            }
        }
    }
}

// ── P10: tips ────────────────────────────────────────────────────────────────

private fun LazyListScope.tipsSection(trip: TripViewModel, plan: TripPlan, option: TransportOption?) {
    val weather = trip.weather
    if (weather != null && trip.explorer?.destination == plan.destination) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE3F2FD))
            ) {
                Text(
                    "${weather.emoji} " + tr("Right now in {0}: {1}, {2}°C", tr(plan.baseTown), tr(weather.label), weather.tempC.roundToInt()),
                    fontSize = 14.sp,
                    color = Color(0xFF0D47A1),
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }

    item {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("🎉 " + tr("Happening during your trip"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(6.dp))
                if (plan.festivals.isEmpty()) {
                    Text(tr("No major festivals on your dates."), fontSize = 13.sp, color = TripMuted)
                } else {
                    plan.festivals.forEach { InfoLine("🎊", it) }
                    InfoLine("⚠️", tr("Festivals fill up hotels fast. Book your stay early."))
                }
            }
        }
    }

    item {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("💡 " + tr("Booking tips"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(6.dp))
                if (option?.mode == "train") InfoLine("🚆", tr("Train tickets open about 60 days before travel. Book early, especially for 3AC and sleeper."))
                if (option?.mode == "flight") InfoLine("✈️", tr("Fares are usually lowest 3–6 weeks before the flight. Compare a few dates."))
                plan.bookingTips.forEach { InfoLine("•", it) }
            }
        }
    }
}

// ── P9: saved trips + sharing ────────────────────────────────────────────────

@Composable
private fun SavedTripsCard(trip: TripViewModel, context: Context) {
    var open by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { open = !open },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("📁 " + tr("My saved trips ({0})", trip.savedTrips.size), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(if (open) "▲" else "▼", color = TripMuted)
            }
            if (open) {
                trip.savedTrips.forEach { saved ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFF7F7F7), RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Text(tr(saved.destination), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "🗓️ ${saved.startDate} · " + tr("{0} nights", saved.nights) + " · 👥 ${saved.travellers} · 💰 ${rupees(saved.total)}",
                            fontSize = 12.sp,
                            color = TripMuted
                        )
                        Row {
                            TextButton(onClick = { shareText(context, saved.summary) }) { Text("📤 " + tr("Share")) }
                            TextButton(onClick = { trip.deleteTrip(saved) }) { Text("🗑️ " + tr("Delete")) }
                        }
                    }
                }
            }
        }
    }
}

private fun tripSummary(
    trip: TripViewModel,
    plan: TripPlan,
    option: TransportOption?,
    stay: StayTier?,
    budget: BudgetResult?,
    days: List<DayPlan>
): String = buildString {
    appendLine("✈️ " + tr("My SafarAI trip"))
    appendLine("📍 " + tr(plan.destination) + " (" + tr("from {0}", plan.fromCity) + ")")
    append("🗓️ ${trip.startDate} · " + tr("{0} nights", trip.nights) + " · " + tr("{0} adults", trip.adults))
    if (trip.children > 0) append(", " + tr("{0} children", trip.children))
    appendLine()
    if (option != null) {
        appendLine("${option.emoji} ${tr(option.title)} · ~${formatHours(option.hours)} · ${rupees(option.returnTotal)} " + tr("return"))
    }
    if (stay != null) {
        appendLine(
            "🏨 ${tr(tierLabel(stay.tier))} · ${rupees(stay.minPrice)}–${rupees(stay.maxPrice)} " + tr("per night") +
                (stay.areas.firstOrNull()?.let { " · ${it.name}" } ?: "")
        )
    }
    if (budget != null) {
        appendLine("💰 " + tr("Total about {0} ({1} per adult)", rupees(budget.total), rupees(budget.perAdult)))
    }
    days.forEach { day ->
        appendLine("🗺️ " + tr("Day {0}", day.day + 1) + ": " + day.stops.joinToString(" → ") { it.spot.name })
    }
    append(tr("Planned with SafarAI"))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(Intent.createChooser(intent, tr("Share trip")))
    } catch (e: Exception) {
        Toast.makeText(context, tr("No app available to share."), Toast.LENGTH_SHORT).show()
    }
}
