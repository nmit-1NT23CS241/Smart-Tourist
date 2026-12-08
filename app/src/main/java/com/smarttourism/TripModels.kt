package com.smarttourism

import java.net.URLEncoder
import java.time.LocalDate
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// ─────────────────────────────────────────────────────────────────────────────
//  Data + calculations for Attractions Explorer and Plan My Trip.
//  Everything here is plain Kotlin (no screens), so the numbers are easy to
//  explain: distances use the haversine formula, costs use per-km rates.
// ─────────────────────────────────────────────────────────────────────────────

// ── Attractions ──────────────────────────────────────────────────────────────

data class Spot(
    val key: String,
    val name: String,
    val category: String,        // must_see | popular | hidden_gem
    val type: String,            // nature, heritage, spiritual, food, adventure, photography, shopping, culture, beach, wildlife
    val emoji: String,
    val why: String,
    val bestTime: String,
    val crowdTip: String,
    val hours: Double,
    val entryFee: Int,
    val indoor: Boolean,
    val familyFriendly: Boolean,
    val accessible: Boolean,
    val eco: Boolean,
    val area: String,
    val lat: Double?,
    val lng: Double?
)

data class ExplorerData(
    val destination: String,
    val baseTown: String,
    val languageCode: String,
    val centerLat: Double?,
    val centerLng: Double?,
    val spots: List<Spot>
)

/** A visited stamp or a bucket-list entry. */
data class PassportEntry(
    val key: String,
    val name: String,
    val destination: String,
    val emoji: String,
    val type: String,
    val at: Long
)

data class WeatherNow(val tempC: Double, val code: Int, val precipitationMm: Double) {
    val isRainy: Boolean
        get() = precipitationMm >= 0.2 || code in 51..67 || code in 80..82 || code >= 95

    val emoji: String
        get() = when {
            code == 0 -> "☀️"
            code in 1..3 -> "⛅"
            code in 45..48 -> "🌫️"
            code in 51..67 || code in 80..82 -> "🌧️"
            code in 71..77 || code in 85..86 -> "❄️"
            code >= 95 -> "⛈️"
            else -> "🌤️"
        }

    val label: String
        get() = when {
            code == 0 -> "Clear sky"
            code in 1..3 -> "Partly cloudy"
            code in 45..48 -> "Foggy"
            code in 51..67 || code in 80..82 -> "Rain"
            code in 71..77 || code in 85..86 -> "Snow"
            code >= 95 -> "Thunderstorm"
            else -> "Cloudy"
        }
}

val SPOT_TYPES = listOf(
    "nature", "heritage", "spiritual", "food", "adventure",
    "photography", "shopping", "culture", "beach", "wildlife"
)

fun spotTypeEmoji(type: String): String = when (type) {
    "nature" -> "🌿"
    "heritage" -> "🏛️"
    "spiritual" -> "🛕"
    "food" -> "🍛"
    "adventure" -> "🧗"
    "photography" -> "📸"
    "shopping" -> "🛍️"
    "culture" -> "🎭"
    "beach" -> "🏖️"
    "wildlife" -> "🐘"
    else -> "📍"
}

fun spotTypeLabel(type: String): String = type.replaceFirstChar { it.uppercase() }

fun spotKey(destination: String, name: String): String =
    slug(destination).take(30) + "__" + slug(name).take(40)

fun slug(text: String): String =
    text.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

/** Starting point of the travel-taste profile: the travel style picked in Discover counts a little. */
fun initialInterestFor(travelStyle: String): Map<String, Double> = when (travelStyle) {
    "nature" -> mapOf("nature" to 0.3, "wildlife" to 0.2)
    "heritage" -> mapOf("heritage" to 0.3, "culture" to 0.2)
    "beach" -> mapOf("beach" to 0.3, "food" to 0.1)
    "culture" -> mapOf("culture" to 0.3, "spiritual" to 0.2, "food" to 0.1)
    "adventure" -> mapOf("adventure" to 0.3, "nature" to 0.2)
    else -> emptyMap()
}

/** Updates the taste profile after "Love it" / "Not for me" (a simple reward-based update). */
fun updateInterest(weights: Map<String, Double>, type: String, liked: Boolean): Map<String, Double> {
    val old = weights[type] ?: 0.0
    val new = (old + if (liked) 0.3 else -0.3).coerceIn(-1.5, 1.5)
    return weights + (type to new)
}

/** Order spots: rainy → indoor first; then what the user likes; then the AI's own order. */
fun rankSpots(spots: List<Spot>, weights: Map<String, Double>, rainy: Boolean): List<Spot> =
    spots.withIndex()
        .sortedByDescending { (index, spot) ->
            var score = -index * 0.05
            score += weights[spot.type] ?: 0.0
            if (rainy && spot.indoor) score += 2.0
            score
        }
        .map { it.value }

// ── Day planner ("Build My Day") ─────────────────────────────────────────────

data class DayStop(
    val spot: Spot,
    val startMin: Int,
    val endMin: Int,
    val travelMinBefore: Int,
    val lunchBefore: Boolean
)

data class DayPlan(val day: Int, val stops: List<DayStop>) {
    val totalFee: Int get() = stops.sumOf { it.spot.entryFee }
}

fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2) * sin(dLng / 2)
    return 2 * r * asin(sqrt(a))
}

/** Nearest-neighbour route: always go to the closest spot not visited yet. */
fun orderByNearest(spots: List<Spot>, startLat: Double?, startLng: Double?): List<Spot> {
    if (spots.size <= 1) return spots
    if (spots.any { it.lat == null || it.lng == null }) return spots

    val remaining = spots.toMutableList()
    val ordered = mutableListOf<Spot>()
    var curLat: Double
    var curLng: Double
    if (startLat != null && startLng != null) {
        curLat = startLat
        curLng = startLng
    } else {
        val first = remaining.removeAt(0)
        ordered.add(first)
        curLat = first.lat!!
        curLng = first.lng!!
    }
    while (remaining.isNotEmpty()) {
        val next = remaining.minByOrNull { haversineKm(curLat, curLng, it.lat!!, it.lng!!) }!!
        remaining.remove(next)
        ordered.add(next)
        curLat = next.lat!!
        curLng = next.lng!!
    }
    return ordered
}

/** Driving minutes between two spots (hill/city roads ≈ 28 km/h, roads are ~1.4× longer than a straight line). */
fun travelMinutes(a: Spot, b: Spot): Int {
    val aLat = a.lat
    val aLng = a.lng
    val bLat = b.lat
    val bLng = b.lng
    if (aLat == null || aLng == null || bLat == null || bLng == null) return 30
    val km = haversineKm(aLat, aLng, bLat, bLng) * 1.4
    val minutes = (km / 28.0 * 60).roundToInt() + 5
    return (((minutes + 4) / 5) * 5).coerceIn(10, 240)
}

/** Splits the chosen spots into days with time slots and a lunch break. */
fun buildDayPlans(
    spots: List<Spot>,
    centerLat: Double?,
    centerLng: Double?,
    dayStart: Int = 9 * 60,
    dayEnd: Int = 18 * 60 + 30,
    maxStops: Int = 5
): List<DayPlan> {
    val ordered = orderByNearest(spots, centerLat, centerLng)
    val days = mutableListOf<DayPlan>()
    var current = mutableListOf<DayStop>()
    var time = dayStart
    var lunchDone = false
    var previous: Spot? = null

    for (spot in ordered) {
        val raw = (spot.hours * 60).roundToInt().coerceIn(30, 360)
        val duration = ((raw + 14) / 15) * 15
        val prev = previous
        val travel = if (prev == null) 0 else travelMinutes(prev, spot)
        var start = time + travel
        var lunch = false
        if (!lunchDone && start >= 13 * 60) {
            lunch = true
            lunchDone = true
            start += 60
        }
        val end = start + duration

        if (current.isNotEmpty() && (end > dayEnd || current.size >= maxStops)) {
            days.add(DayPlan(days.size + 1, current))
            current = mutableListOf()
            lunchDone = false
            val newEnd = dayStart + duration
            current.add(DayStop(spot, dayStart, newEnd, 0, false))
            time = newEnd
        } else {
            current.add(DayStop(spot, start, end, travel, lunch))
            time = end
        }
        previous = spot
    }
    if (current.isNotEmpty()) days.add(DayPlan(days.size + 1, current))
    return days
}

fun formatClock(minutes: Int): String {
    val h = (minutes / 60) % 24
    val m = minutes % 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    val amPm = if (h < 12) "AM" else "PM"
    return "$h12:${m.toString().padStart(2, '0')} $amPm"
}

fun formatHours(hours: Double): String {
    val totalMin = (hours * 60).roundToInt()
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h == 0 -> "${m}m"
        m == 0 -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

/** ₹ with Indian digit grouping: 123456 → ₹1,23,456 */
fun rupees(amount: Int): String {
    val negative = amount < 0
    val digits = kotlin.math.abs(amount).toString()
    val grouped = if (digits.length <= 3) {
        digits
    } else {
        val last3 = digits.takeLast(3)
        val rest = digits.dropLast(3)
        rest.reversed().chunked(2).joinToString(",").reversed() + "," + last3
    }
    return (if (negative) "-₹" else "₹") + grouped
}

// ── Links (open in the browser / Google Maps) ────────────────────────────────

fun enc(text: String): String = URLEncoder.encode(text, "UTF-8")

fun mapsPlaceUrl(name: String, near: String): String =
    "https://www.google.com/maps/search/?api=1&query=" + enc("$name, $near")

fun mapsRouteUrl(stops: List<Spot>, near: String): String {
    if (stops.isEmpty()) return "https://www.google.com/maps"
    fun q(s: Spot) = enc("${s.name}, ${s.area}, $near")
    if (stops.size == 1) return "https://www.google.com/maps/search/?api=1&query=" + q(stops[0])
    val waypoints = stops.drop(1).dropLast(1).joinToString("%7C") { q(it) }
    return "https://www.google.com/maps/dir/?api=1" +
        "&origin=" + q(stops.first()) +
        "&destination=" + q(stops.last()) +
        (if (waypoints.isNotEmpty()) "&waypoints=$waypoints" else "") +
        "&travelmode=driving"
}

fun mapsDirectionsUrl(from: String, to: String): String =
    "https://www.google.com/maps/dir/?api=1&origin=" + enc(from) + "&destination=" + enc(to) + "&travelmode=driving"

fun bookingUrl(town: String, checkIn: LocalDate, checkOut: LocalDate, adults: Int, children: Int, rooms: Int): String =
    "https://www.booking.com/searchresults.html?ss=" + enc(town) +
        "&checkin=$checkIn&checkout=$checkOut&group_adults=$adults&group_children=$children&no_rooms=$rooms"

fun airbnbUrl(town: String, checkIn: LocalDate, checkOut: LocalDate, adults: Int, children: Int): String =
    "https://www.airbnb.co.in/s/" + enc(town).replace("+", "%20") +
        "/homes?checkin=$checkIn&checkout=$checkOut&adults=$adults&children=$children"

fun googleHotelsUrl(town: String, checkIn: LocalDate, checkOut: LocalDate): String =
    "https://www.google.com/search?q=" + enc("hotels in $town from $checkIn to $checkOut")

fun flightsUrl(from: String, to: String, date: LocalDate): String =
    "https://www.google.com/travel/flights?q=" + enc("Flights from $from to $to on $date")

fun trainsSearchUrl(from: String, to: String): String =
    "https://www.google.com/search?q=" + enc("trains from $from to $to")

fun redBusUrl(from: String, to: String): String =
    "https://www.redbus.in/bus-tickets/" + slug(from).replace('_', '-') + "-to-" + slug(to).replace('_', '-')

const val IRCTC_URL = "https://www.irctc.co.in/nget/train-search"

// ── Getting there (transport comparison) ─────────────────────────────────────

/** What the AI says about a travel mode for this destination. */
data class ModeInfo(val available: Boolean, val hub: String, val note: String)

data class TransportOption(
    val mode: String,               // flight | train | bus | car | cab
    val emoji: String,
    val title: String,
    val hours: Double,              // one way, door to door (approx.)
    val oneWayTotal: Int,           // whole group, one way
    val perPersonOneWay: Int,
    val co2PerPersonKg: Double,     // one way
    val comfort: Int,               // 1–5
    val available: Boolean,
    val hub: String,
    val note: String,
    val links: List<Pair<String, String>>   // (button text, url)
) {
    val returnTotal: Int get() = oneWayTotal * 2
}

private fun round100(x: Double): Int = max(100, (x / 100.0).roundToInt() * 100)

/**
 * Estimates every way to get there. Distances come from GPS/coordinates;
 * prices use typical Indian per-km rates (2025–26), so they are clearly "approx.".
 */
fun estimateTransport(
    straightKm: Double,
    adults: Int,
    children: Int,
    tier: String,
    fromCity: String,
    toTown: String,
    date: LocalDate,
    info: Map<String, ModeInfo>
): List<TransportOption> {
    val travellers = max(1, adults + children)
    val cars = ceil(travellers / 4.0).toInt()
    val roadKm = straightKm * 1.35
    val railKm = straightKm * 1.3
    val options = mutableListOf<TransportOption>()

    // ✈️ Flight
    run {
        val perAdult = round100((1800 + 3.6 * straightKm) * if (tier == "luxury") 1.6 else 1.0)
        val total = (perAdult * (adults + children * 0.9)).roundToInt()
        val i = info["flight"]
        options += TransportOption(
            mode = "flight", emoji = "✈️",
            title = if (tier == "luxury") "Flight (premium)" else "Flight (economy)",
            hours = 2.5 + straightKm / 650.0,
            oneWayTotal = total,
            perPersonOneWay = total / travellers,
            co2PerPersonKg = 0.16 * straightKm * 1.09,
            comfort = if (tier == "luxury") 5 else 4,
            available = straightKm >= 300 && i?.available != false,
            hub = i?.hub ?: "",
            note = i?.note ?: "",
            links = listOf("Google Flights" to flightsUrl(fromCity, toTown, date))
        )
    }

    // 🚆 Train
    run {
        val (className, perKm, base, comfort) = when (tier) {
            "budget" -> Quad("Sleeper", 0.45, 40.0, 2)
            "luxury" -> Quad("2AC", 1.8, 100.0, 4)
            else -> Quad("3AC", 1.25, 80.0, 3)
        }
        val perAdult = round100(base + perKm * railKm)
        val total = (perAdult * (adults + children * 0.5)).roundToInt()
        val i = info["train"]
        options += TransportOption(
            mode = "train", emoji = "🚆",
            title = "Train ($className)",
            hours = railKm / 50.0 + 0.5,
            oneWayTotal = total,
            perPersonOneWay = total / travellers,
            co2PerPersonKg = 0.025 * railKm,
            comfort = comfort,
            available = railKm >= 50 && i?.available != false,
            hub = i?.hub ?: "",
            note = i?.note ?: "",
            links = listOf("IRCTC" to IRCTC_URL, "See trains" to trainsSearchUrl(fromCity, toTown))
        )
    }

    // 🚌 Bus
    run {
        val perKm = when (tier) { "budget" -> 1.1; "luxury" -> 2.3; else -> 1.7 }
        val perAdult = round100(perKm * roadKm)
        val total = (perAdult * (adults + children * 0.6)).roundToInt()
        val i = info["bus"]
        options += TransportOption(
            mode = "bus", emoji = "🚌",
            title = when (tier) { "budget" -> "Bus (non-AC)"; "luxury" -> "Bus (Volvo sleeper)"; else -> "Bus (AC sleeper)" },
            hours = roadKm / 42.0,
            oneWayTotal = total,
            perPersonOneWay = total / travellers,
            co2PerPersonKg = 0.035 * roadKm,
            comfort = if (tier == "luxury") 3 else 2,
            available = roadKm in 20.0..1600.0 && i?.available != false,
            hub = i?.hub ?: "",
            note = i?.note ?: "",
            links = listOf("redBus" to redBusUrl(fromCity, toTown))
        )
    }

    val carInfo = info["car"]

    // 🚗 Self-drive
    run {
        val perCar = round100(roadKm / 14.0 * 105.0 + roadKm * 1.2)
        val total = perCar * cars
        options += TransportOption(
            mode = "car", emoji = "🚗",
            title = "Self-drive car",
            hours = roadKm / 55.0 + floor(roadKm / 250.0) * 0.4,
            oneWayTotal = total,
            perPersonOneWay = total / travellers,
            co2PerPersonKg = 0.17 * roadKm * cars / travellers,
            comfort = 3,
            available = roadKm <= 2500 && carInfo?.available != false,
            hub = "",
            note = carInfo?.note ?: "",
            links = listOf("Route" to mapsDirectionsUrl(fromCity, toTown))
        )
    }

    // 🚕 Outstation cab
    run {
        val perKm = when (tier) { "budget" -> 12.0; "luxury" -> 20.0; else -> 14.0 }
        val perCar = round100(perKm * roadKm + 400)
        val total = perCar * cars
        options += TransportOption(
            mode = "cab", emoji = "🚕",
            title = if (tier == "luxury") "Cab (SUV)" else "Cab (sedan)",
            hours = roadKm / 50.0,
            oneWayTotal = total,
            perPersonOneWay = total / travellers,
            co2PerPersonKg = 0.17 * roadKm * cars / travellers,
            comfort = 4,
            available = roadKm <= 1200 && carInfo?.available != false,
            hub = "",
            note = carInfo?.note ?: "",
            links = listOf("Route" to mapsDirectionsUrl(fromCity, toTown))
        )
    }

    return options
}

private data class Quad(val a: String, val b: Double, val c: Double, val d: Int)

/** Badges: Cheapest, Fastest, Greenest, Best value (only among options that are available). */
fun transportBadges(options: List<TransportOption>): Map<String, List<String>> {
    val ok = options.filter { it.available }
    if (ok.isEmpty()) return emptyMap()
    val badges = mutableMapOf<String, MutableList<String>>()
    fun add(mode: String, badge: String) = badges.getOrPut(mode) { mutableListOf() }.add(badge)

    val minCost = ok.minOf { it.oneWayTotal }.coerceAtLeast(1)
    val minHours = ok.minOf { it.hours }.coerceAtLeast(0.1)
    add(ok.minByOrNull { it.oneWayTotal }!!.mode, "💸 Cheapest")
    add(ok.minByOrNull { it.hours }!!.mode, "⚡ Fastest")
    add(ok.minByOrNull { it.co2PerPersonKg }!!.mode, "🌱 Greenest")
    add(ok.minByOrNull { it.oneWayTotal.toDouble() / minCost + it.hours / minHours }!!.mode, "⭐ Best value")
    return badges
}

fun bestValueMode(options: List<TransportOption>): String? {
    val ok = options.filter { it.available }
    if (ok.isEmpty()) return null
    val minCost = ok.minOf { it.oneWayTotal }.coerceAtLeast(1)
    val minHours = ok.minOf { it.hours }.coerceAtLeast(0.1)
    return ok.minByOrNull { it.oneWayTotal.toDouble() / minCost + it.hours / minHours }!!.mode
}

// ── Stay, local transport, plan ──────────────────────────────────────────────

data class StayArea(val name: String, val why: String)

data class StayTier(
    val tier: String,          // budget | mid | luxury
    val minPrice: Int,         // per night, one double room
    val maxPrice: Int,
    val types: String,
    val areas: List<StayArea>
) {
    val avgPrice: Int get() = (minPrice + maxPrice) / 2
}

data class LocalMode(
    val name: String,
    val emoji: String,
    val availability: String,  // easy | limited | rare
    val fare: String,
    val tip: String
)

data class TripPlan(
    val destination: String,
    val baseTown: String,
    val fromCity: String,
    val straightKm: Double,
    val modeInfo: Map<String, ModeInfo>,
    val lastMile: String,
    val localModes: List<LocalMode>,
    val localApps: List<String>,
    val localTips: List<String>,
    val stays: List<StayTier>,
    val stayTip: String,
    val accessibleTip: String,
    val foodPerDay: Map<String, Int>,
    val localPerDay: Map<String, Int>,
    val entryPerDay: Int,
    val bookingTips: List<String>,
    val festivals: List<String>,
    val destLat: Double?,
    val destLng: Double?
)

fun roomsNeeded(adults: Int, children: Int): Int = max(1, ceil((adults + children * 0.5) / 2.0).toInt())

// ── Budget ───────────────────────────────────────────────────────────────────

data class BudgetLine(val key: String, val emoji: String, val label: String, val amount: Int, val color: Long)

data class BudgetResult(
    val lines: List<BudgetLine>,
    val subtotal: Int,
    val buffer: Int,
    val total: Int,
    val perAdult: Int,
    val perChild: Int
)

fun computeBudget(
    nights: Int,
    adults: Int,
    children: Int,
    stay: StayTier?,
    transport: TransportOption?,
    foodPerDayPerPerson: Int,
    localPerDayPerPerson: Int,
    entryFeesPerPerson: Int
): BudgetResult {
    val days = nights + 1
    val people = adults + children * 0.6
    val rooms = roomsNeeded(adults, children)

    val stayCost = (stay?.avgPrice ?: 0) * nights * rooms
    val transportCost = transport?.returnTotal ?: 0
    val food = (foodPerDayPerPerson * days * people).roundToInt()
    val local = (localPerDayPerPerson * days * max(1.0, people * 0.7)).roundToInt()
    val entry = (entryFeesPerPerson * people).roundToInt()

    val lines = listOf(
        BudgetLine("stay", "🏨", "Stay", stayCost, 0xFF1565C0),
        BudgetLine("transport", "🚆", "Getting there & back", transportCost, 0xFFC62828),
        BudgetLine("food", "🍛", "Food", food, 0xFFE65100),
        BudgetLine("local", "🛺", "Local travel", local, 0xFF6A1B9A),
        BudgetLine("entry", "🎟️", "Entry fees", entry, 0xFF2E7D6E)
    )
    val subtotal = lines.sumOf { it.amount }
    val buffer = (subtotal * 0.10).roundToInt()
    val total = subtotal + buffer
    val shares = adults + children * 0.5
    val perAdult = if (shares > 0) (total / shares).roundToInt() else total
    return BudgetResult(
        lines = lines + BudgetLine("buffer", "🛟", "Buffer (10%)", buffer, 0xFF757575),
        subtotal = subtotal,
        buffer = buffer,
        total = total,
        perAdult = perAdult,
        perChild = perAdult / 2
    )
}

/** A money-saving idea for "Fits your budget?" */
data class Saving(
    val kind: String,       // transport | stay | nights
    val value: String,      // mode / tier / new nights
    val title: String,      // English template with {0}
    val arg: String,
    val amount: Int
)
