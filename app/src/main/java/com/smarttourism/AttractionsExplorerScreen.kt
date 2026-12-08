package com.smarttourism

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

// ─────────────────────────────────────────────────────────────────────────────
//  ⭐ Attractions Explorer
//  Destination Guide = "know before you go".  Explorer = "decide what to do":
//  spot cards, crowd-smart timing, weather-aware picks, Build My Day,
//  Explorer Passport stamps and a taste profile that learns from 👍 / 👎.
// ─────────────────────────────────────────────────────────────────────────────

private val ExplorerOrange = Color(0xFFE65100)
private val CategoryColors = mapOf(
    "must_see" to Color(0xFFE65100),
    "popular" to Color(0xFFC2185B),
    "hidden_gem" to Color(0xFF6A1B9A)
)

@Composable
fun AttractionsExplorerScreen(
    viewModel: TourismViewModel,
    trip: TripViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val destination = viewModel.lastSelectedDestination.collectAsState().value
    val destinationId = viewModel.lastSelectedDestinationId.collectAsState().value
    val travelStyle = viewModel.travelType.collectAsState().value
    val language = LanguageManager.current.value

    LaunchedEffect(Unit) { trip.ensureUserData(travelStyle) }
    LaunchedEffect(destination, language.code) {
        if (destination != null) trip.loadExplorer(destination)
    }

    var tab by rememberSaveable { mutableStateOf(0) }

    val data = trip.explorer?.takeIf { it.destination == destination }
    val weather = trip.weather

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TripBackground)
    ) {
        HeroHeader(
            title = tr("Attractions Explorer"),
            colors = listOf(Color(0xFFEF6C00), Color(0xFFBF360C)),
            onBack = onBack,
            trailing = {
                if (weather != null && data != null) {
                    HeaderChip("${weather.emoji} ${weather.tempC.roundToInt()}°C")
                }
            }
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
                if (data != null) {
                    HeaderChip("🏠 " + tr("Base: {0}", tr(data.baseTown)))
                    HeaderChip("📍 " + tr("{0} spots", data.spots.size))
                }
                HeaderChip("🏅 " + tr("{0} stamps", trip.visited.size))
                if (weather != null) HeaderChip("${weather.emoji} ${tr(weather.label)}")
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
        } else {
            ExplorerBody(
                destination = destination,
                data = data,
                weather = weather,
                trip = trip,
                tab = tab,
                onTabChange = { tab = it },
                onLikeDestination = { liked ->
                    // Positive feedback on a spot also rewards the destination in the RL model
                    if (liked && destinationId != null) viewModel.sendFeedback(destinationId, true)
                },
                onNavigate = onNavigate
            )
        }
    }
}

@Composable
private fun ExplorerBody(
    destination: String,
    data: ExplorerData?,
    weather: WeatherNow?,
    trip: TripViewModel,
    tab: Int,
    onTabChange: (Int) -> Unit,
    onLikeDestination: (Boolean) -> Unit,
    onNavigate: (String) -> Unit
) {

    val tabs = listOf(
        "⭐ " + tr("Must-See"),
        "🔥 " + tr("Popular"),
        "💎 " + tr("Hidden Gems"),
        "🗺️ " + tr("My Day") + if (trip.selectedForDay.isNotEmpty()) " (${trip.selectedForDay.size})" else "",
        "🏅 " + tr("Passport")
    )
    ScrollableTabRow(
        selectedTabIndex = tab,
        containerColor = Color.White,
        contentColor = ExplorerOrange,
        edgePadding = 8.dp
    ) {
        tabs.forEachIndexed { index, title ->
            Tab(
                selected = tab == index,
                onClick = { onTabChange(index) },
                text = {
                    Text(
                        title,
                        fontSize = 13.sp,
                        fontWeight = if (tab == index) FontWeight.Bold else FontWeight.Normal
                    )
                }
            )
        }
    }

    when {
        data == null && trip.explorerLoading ->
            LoadingState(tr("Finding the best spots in {0}…", tr(destination)))

        data == null ->
            EmptyState(
                emoji = "📡",
                title = tr("Couldn't load attractions"),
                message = trip.explorerError ?: tr("Check your internet connection."),
                buttonText = tr("Retry"),
                onButton = { trip.loadExplorer(destination, force = true) }
            )

        tab <= 2 -> SpotListTab(
            data = data,
            category = listOf("must_see", "popular", "hidden_gem")[tab],
            trip = trip,
            rainy = weather?.isRainy == true,
            onLike = onLikeDestination
        )

        tab == 3 -> MyDayTab(
            data = data,
            trip = trip,
            onBrowse = { onTabChange(0) },
            onPlanTrip = { onNavigate("plan_trip") }
        )

        else -> PassportTab(trip = trip, onBrowse = { onTabChange(2) })
    }
}

// ── Must-See / Popular / Hidden Gems ─────────────────────────────────────────

@Composable
private fun SpotListTab(
    data: ExplorerData,
    category: String,
    trip: TripViewModel,
    rainy: Boolean,
    onLike: (Boolean) -> Unit
) {
    var freeOnly by remember { mutableStateOf(false) }
    var timeFilter by remember { mutableStateOf(0) }      // 0 = any, 1 = up to 2 hrs, 2 = half day
    var stepFree by remember { mutableStateOf(false) }
    var familyOnly by remember { mutableStateOf(false) }
    var indoorOnly by remember { mutableStateOf(false) }
    var typeFilter by remember { mutableStateOf<String?>(null) }

    val inCategory = data.spots.filter { it.category == category }
    val availableTypes = inCategory.map { it.type }.distinct()
    val spots = rankSpots(inCategory, trip.interests, rainy).filter { s ->
        (!freeOnly || s.entryFee == 0) &&
            (timeFilter == 0 || (timeFilter == 1 && s.hours <= 2.0) || (timeFilter == 2 && s.hours > 2.0)) &&
            (!stepFree || s.accessible) &&
            (!familyOnly || s.familyFriendly) &&
            (!indoorOnly || s.indoor) &&
            (typeFilter == null || s.type == typeFilter)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Intro line explaining the tab
        item {
            Text(
                when (category) {
                    "must_see" -> tr("The places you really shouldn't miss.")
                    "popular" -> tr("Loved by most visitors. Go at the suggested time to beat the crowds.")
                    else -> tr("Lesser-known places locals love. Fewer crowds, more stories.")
                },
                fontSize = 13.sp,
                color = TripMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
            )
        }

        // Filters (E5)
        item {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChoiceChip("🆓 " + tr("Free entry"), freeOnly, ExplorerOrange) { freeOnly = !freeOnly }
                ChoiceChip("⌛ " + tr("Up to 2 hrs"), timeFilter == 1, ExplorerOrange) { timeFilter = if (timeFilter == 1) 0 else 1 }
                ChoiceChip("🕐 " + tr("Half day"), timeFilter == 2, ExplorerOrange) { timeFilter = if (timeFilter == 2) 0 else 2 }
                ChoiceChip("♿ " + tr("Step-free"), stepFree, ExplorerOrange) { stepFree = !stepFree }
                ChoiceChip("👨‍👩‍👧 " + tr("Family"), familyOnly, ExplorerOrange) { familyOnly = !familyOnly }
                ChoiceChip("🏠 " + tr("Indoor"), indoorOnly, ExplorerOrange) { indoorOnly = !indoorOnly }
            }
        }
        if (availableTypes.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableTypes.forEach { type ->
                        ChoiceChip(
                            "${spotTypeEmoji(type)} ${tr(spotTypeLabel(type))}",
                            typeFilter == type,
                            Color(0xFF5D4037)
                        ) { typeFilter = if (typeFilter == type) null else type }
                    }
                }
            }
        }

        // Weather-aware banner (E3)
        if (rainy) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE3F2FD)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "🌧️ " + tr("It's raining in {0} right now. Indoor spots are shown first.", tr(data.baseTown)),
                        fontSize = 13.sp,
                        color = Color(0xFF0D47A1),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        if (spots.isEmpty()) {
            item {
                EmptyState("🔍", tr("No spots match these filters"), tr("Turn off a filter to see more places."))
            }
        }

        items(spots, key = { it.key }) { spot ->
            SpotCard(
                spot = spot,
                data = data,
                trip = trip,
                onLike = onLike,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun SpotCard(
    spot: Spot,
    data: ExplorerData,
    trip: TripViewModel,
    onLike: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val inDay = spot.key in trip.selectedForDay
    val saved = trip.isSaved(spot)
    val visited = trip.isVisited(spot)
    val feedback = trip.spotFeedback[spot.key]
    val pickedForYou = (trip.interests[spot.type] ?: 0.0) >= 0.3
    val accent = CategoryColors[spot.category] ?: ExplorerOrange

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (inDay) Color(0xFFFFF3E0) else Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Title row
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(accent.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text(spot.emoji, fontSize = 24.sp) }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(spot.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TripInk)
                    if (spot.area.isNotBlank()) {
                        Text("📍 ${spot.area}", fontSize = 12.sp, color = TripMuted)
                    }
                }
                // Add to "My Day" (E4)
                FilledTonalButton(
                    onClick = { trip.toggleDaySpot(spot) },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (inDay) ExplorerOrange else Color(0xFFFFE0B2),
                        contentColor = if (inDay) Color.White else Color(0xFFBF360C)
                    )
                ) {
                    Text(if (inDay) "✓ " + tr("In my day") else "＋ " + tr("My day"), fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Badges (E6)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TagPill(
                    when (spot.category) {
                        "must_see" -> "⭐ " + tr("Must-see")
                        "popular" -> "🔥 " + tr("Popular")
                        else -> "💎 " + tr("Local's pick")
                    },
                    accent.copy(alpha = 0.12f), accent
                )
                if (pickedForYou) TagPill("✨ " + tr("Picked for you"), Color(0xFFFFF8E1), Color(0xFF8D6E00))
                TagPill("${spotTypeEmoji(spot.type)} ${tr(spotTypeLabel(spot.type))}")
                TagPill(
                    if (spot.entryFee == 0) "🆓 " + tr("Free") else "🎟️ ${rupees(spot.entryFee)}",
                    Color(0xFFE8F5E9), Color(0xFF1B5E20)
                )
                if (spot.eco) TagPill("🌱 " + tr("Eco"), Color(0xFFE8F5E9), Color(0xFF2E7D32))
                if (spot.accessible) TagPill("♿ " + tr("Step-free"), Color(0xFFE3F2FD), Color(0xFF0D47A1))
                if (spot.familyFriendly) TagPill("👨‍👩‍👧 " + tr("Family"))
                if (spot.indoor) TagPill("🏠 " + tr("Indoor"))
            }

            if (spot.why.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(spot.why, fontSize = 14.sp, color = Color(0xFF333344), lineHeight = 20.sp)
            }

            // Crowd-smart timing (E2)
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF7F5F2), RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                InfoLine("⏰", if (spot.bestTime.isNotBlank()) tr("Best time:") + " " + spot.bestTime else "")
                InfoLine("👥", spot.crowdTip)
                InfoLine("⌛", tr("About {0} here", formatHours(spot.hours)))
            }

            // Actions (E7, E8)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChoiceChip("👍 " + tr("Love it"), feedback == true, TripTeal) {
                    trip.rateSpot(spot, true)
                    onLike(true)
                }
                ChoiceChip("👎 " + tr("Not for me"), feedback == false, Color(0xFF757575)) {
                    trip.rateSpot(spot, false)
                    onLike(false)
                }
                ChoiceChip(if (saved) "❤️ " + tr("Saved") else "🤍 " + tr("Save"), saved, Color(0xFFC2185B)) {
                    trip.toggleSaved(spot, data.destination)
                }
                ChoiceChip(if (visited) "🏅 " + tr("Visited") else "✅ " + tr("I've been here"), visited, Color(0xFF6A1B9A)) {
                    trip.toggleVisited(spot, data.destination)
                }
                LinkButton("🗺️ " + tr("Map"), mapsPlaceUrl("${spot.name}, ${spot.area}", data.baseTown))
            }
        }
    }
}

// ── My Day (Build My Day, E4) ────────────────────────────────────────────────

@Composable
private fun MyDayTab(
    data: ExplorerData,
    trip: TripViewModel,
    onBrowse: () -> Unit,
    onPlanTrip: () -> Unit
) {
    val selected = trip.selectedSpots(data)
    if (selected.isEmpty()) {
        EmptyState(
            emoji = "🗺️",
            title = tr("Build your perfect day"),
            message = tr("Tap \"＋ My day\" on any spot. SafarAI puts them in the best order, adds travel time and a lunch break, and gives you one Google Maps route."),
            buttonText = tr("Browse must-see spots"),
            onButton = onBrowse
        )
        return
    }

    val days = buildDayPlans(selected, data.centerLat, data.centerLng)
    val totalFee = selected.sumOf { it.entryFee }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        tr("{0} spots · {1} day(s)", selected.size, days.size),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFFBF360C)
                    )
                    Text(
                        tr("Entry fees about {0} per person", rupees(totalFee)),
                        fontSize = 13.sp,
                        color = Color(0xFF6D4C41)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onPlanTrip,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("🏨 " + tr("Plan the full trip"), fontSize = 13.sp) }
                        OutlinedButton(onClick = { trip.clearDay() }, shape = RoundedCornerShape(10.dp)) {
                            Text(tr("Clear"), fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        items(days, key = { it.day }) { day ->
            DayTimelineCard(day = day, near = data.baseTown)
        }

        item {
            Text(
                tr("Times include driving between spots (approx.). Check each spot's best time to avoid crowds."),
                fontSize = 12.sp,
                color = TripMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** One day as a timeline (also used by Plan My Trip's itinerary). */
@Composable
fun DayTimelineCard(day: DayPlan, near: String, title: String? = null) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title ?: tr("Day {0}", day.day), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TripInk)
                    Text(
                        "${formatClock(day.stops.first().startMin)} – ${formatClock(day.stops.last().endMin)}" +
                            if (day.totalFee > 0) " · 🎟️ ${rupees(day.totalFee)}" else "",
                        fontSize = 12.sp,
                        color = TripMuted
                    )
                }
                LinkButton("🗺️ " + tr("Route"), mapsRouteUrl(day.stops.map { it.spot }, near), filled = true, color = ExplorerOrange)
            }
            Spacer(modifier = Modifier.height(12.dp))

            day.stops.forEachIndexed { index, stop ->
                if (stop.travelMinBefore > 0) {
                    TimelineNote("🚗 " + tr("{0} min drive", stop.travelMinBefore))
                }
                if (stop.lunchBefore) {
                    TimelineNote("🍽️ " + tr("Lunch break (1 hr)"))
                }
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        formatClock(stop.startMin),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ExplorerOrange,
                        modifier = Modifier
                            .width(72.dp)
                            .padding(top = 2.dp)
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(12.dp)
                            .background(ExplorerOrange, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${stop.spot.emoji} ${stop.spot.name}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TripInk)
                        Text(
                            tr("until {0}", formatClock(stop.endMin)) +
                                if (stop.spot.bestTime.isNotBlank()) " · ⏰ ${stop.spot.bestTime}" else "",
                            fontSize = 12.sp,
                            color = TripMuted
                        )
                    }
                }
                if (index < day.stops.size - 1) Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun TimelineNote(text: String) {
    Row(modifier = Modifier.padding(start = 77.dp, top = 2.dp, bottom = 6.dp)) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(22.dp)
                .background(Color(0xFFFFCC80))
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(text, fontSize = 12.sp, color = Color(0xFF8D6E63), modifier = Modifier.padding(top = 3.dp))
    }
}

// ── Explorer Passport (E7) + taste profile (E8) ──────────────────────────────

@Composable
private fun PassportTab(trip: TripViewModel, onBrowse: () -> Unit) {
    val visited = trip.visited.distinctBy { it.key }.sortedByDescending { it.at }
    val saved = trip.saved
    val places = visited.map { shortPlaceName(it.destination) }.distinct().size
    val dateFormat = remember { DateTimeFormatter.ofPattern("d MMM yyyy") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Passport cover
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A2E))
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("🏅 " + tr("Explorer Passport"), color = Color(0xFFFFD54F), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        tr("{0} stamps · {1} places · {2} on your bucket list", visited.size, places, saved.size),
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val level = when {
                        visited.size >= 20 -> "🏆 " + tr("Legendary Explorer")
                        visited.size >= 10 -> "🥇 " + tr("Seasoned Traveller")
                        visited.size >= 3 -> "🥈 " + tr("Curious Wanderer")
                        else -> "🥉 " + tr("New Explorer")
                    }
                    TagPill(level, Color(0xFFFFD54F), Color(0xFF1A1A2E))
                }
            }
        }

        // Stamps
        item { SectionTitle("🗂️ " + tr("Your stamps")) }
        if (visited.isEmpty()) {
            item {
                Text(
                    tr("Tap \"✅ I've been here\" on a spot to collect its stamp."),
                    fontSize = 13.sp,
                    color = TripMuted
                )
            }
        } else {
            items(visited.chunked(3)) { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { entry ->
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            PassportStamp(
                                entry = entry,
                                color = CategoryColors.values.elementAt((entry.key.hashCode() and 0x7fffffff) % 3)
                            )
                            Text(
                                Instant.ofEpochMilli(entry.at).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFormat),
                                fontSize = 10.sp,
                                color = TripMuted
                            )
                        }
                    }
                    repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }

        // Bucket list
        item { SectionTitle("❤️ " + tr("Bucket list")) }
        if (saved.isEmpty()) {
            item {
                Column {
                    Text(tr("Save spots you dream of visiting. They'll wait for you here."), fontSize = 13.sp, color = TripMuted)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = onBrowse, shape = RoundedCornerShape(10.dp)) {
                        Text("💎 " + tr("Find hidden gems"))
                    }
                }
            }
        } else {
            items(saved.distinctBy { it.key }, key = { it.key }) { entry ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.emoji, fontSize = 24.sp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TripInk)
                            Text(tr(shortPlaceName(entry.destination)), fontSize = 12.sp, color = TripMuted)
                        }
                        TextButton(onClick = { trip.markVisited(entry) }) { Text("✅", fontSize = 18.sp) }
                        TextButton(onClick = { trip.removeSaved(entry.key) }) { Text(tr("Remove"), fontSize = 12.sp) }
                    }
                }
            }
        }

        // Travel taste (what the app has learned)
        item { SectionTitle("✨ " + tr("Your travel taste")) }
        item {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        tr("SafarAI learns from your 👍 and 👎 and puts places you'll enjoy first (marked ✨ Picked for you)."),
                        fontSize = 12.sp,
                        color = TripMuted,
                        lineHeight = 17.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    val taste = trip.interests.filter { it.value != 0.0 }.toList().sortedByDescending { it.second }
                    if (taste.isEmpty()) {
                        Text(tr("Rate a few spots to see your taste here."), fontSize = 13.sp, color = TripMuted)
                    }
                    taste.forEach { (type, weight) ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                            Text(
                                "${spotTypeEmoji(type)} ${tr(spotTypeLabel(type))}",
                                fontSize = 13.sp,
                                modifier = Modifier.width(130.dp)
                            )
                            ProgressBar(
                                fraction = ((weight + 1.5) / 3.0).toFloat(),
                                color = if (weight >= 0) TripTeal else Color(0xFFBDBDBD),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
