package com.smarttourism

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max

/** One trip the user saved (Plan My Trip → Save). */
data class SavedTrip(
    val id: String,
    val destination: String,
    val startDate: String,
    val nights: Int,
    val travellers: Int,
    val total: Int,
    val summary: String,
    val createdAt: Long
)

/**
 * Shared state for Attractions Explorer and Plan My Trip.
 * Lives as long as the app is open, so switching between the two screens keeps everything.
 */
class TripViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val prefs = application.getSharedPreferences("safarai_trip", Context.MODE_PRIVATE)
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun uid(): String? = auth.currentUser?.uid

    // ═════════════════════════ Attractions Explorer ═════════════════════════

    var explorer by mutableStateOf<ExplorerData?>(null)
        private set
    var explorerLoading by mutableStateOf(false)
        private set
    var explorerError by mutableStateOf<String?>(null)
        private set
    var weather by mutableStateOf<WeatherNow?>(null)
        private set

    /** Spot keys picked for "Build My Day", in the order they were picked. */
    var selectedForDay by mutableStateOf<List<String>>(emptyList())
        private set

    // Explorer passport (bucket list, visited stamps, taste profile)
    var saved by mutableStateOf<List<PassportEntry>>(emptyList())
        private set
    var visited by mutableStateOf<List<PassportEntry>>(emptyList())
        private set
    var interests by mutableStateOf<Map<String, Double>>(emptyMap())
        private set
    var spotFeedback by mutableStateOf<Map<String, Boolean>>(emptyMap())
        private set

    private var loadedForUser: String? = "not-loaded"

    /** Loads the passport and saved trips for whoever is signed in (call when a screen opens). */
    fun ensureUserData(travelStyle: String) {
        val id = uid() ?: "local"
        if (loadedForUser == id) return
        loadedForUser = id

        // 1) Phone copy first (instant), 2) then Firestore (if signed in)
        applyPassportJson(prefs.getString("passport_$id", null), travelStyle)
        val userId = uid() ?: return
        db.collection("explorer").document(userId).get()
            .addOnSuccessListener { doc ->
                val raw = doc.getString("passport")
                if (raw != null) applyPassportJson(raw, travelStyle)
            }
        loadSavedTrips()
    }

    private fun applyPassportJson(raw: String?, travelStyle: String) {
        if (raw == null) {
            saved = emptyList()
            visited = emptyList()
            spotFeedback = emptyMap()
            interests = initialInterestFor(travelStyle)
            return
        }
        try {
            val o = JSONObject(raw)
            saved = entriesFrom(o.optJSONArray("saved"))
            visited = entriesFrom(o.optJSONArray("visited"))
            val i = o.optJSONObject("interests")
            val map = HashMap<String, Double>()
            if (i != null) {
                for (key in i.keys()) map[key] = i.optDouble(key, 0.0)
            }
            interests = if (map.isEmpty()) initialInterestFor(travelStyle) else map
            val f = o.optJSONObject("feedback")
            val fb = HashMap<String, Boolean>()
            if (f != null) {
                for (key in f.keys()) fb[key] = f.optBoolean(key)
            }
            spotFeedback = fb
        } catch (e: Exception) {
            interests = initialInterestFor(travelStyle)
        }
    }

    private fun entriesFrom(arr: JSONArray?): List<PassportEntry> {
        if (arr == null) return emptyList()
        val list = mutableListOf<PassportEntry>()
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            list += PassportEntry(
                key = e.optString("key"),
                name = e.optString("name"),
                destination = e.optString("destination"),
                emoji = e.optString("emoji", "📍"),
                type = e.optString("type"),
                at = e.optLong("at")
            )
        }
        return list
    }

    private fun savePassport() {
        fun toArray(list: List<PassportEntry>) = JSONArray().apply {
            list.forEach { e ->
                put(
                    JSONObject()
                        .put("key", e.key).put("name", e.name).put("destination", e.destination)
                        .put("emoji", e.emoji).put("type", e.type).put("at", e.at)
                )
            }
        }
        val o = JSONObject()
            .put("saved", toArray(saved))
            .put("visited", toArray(visited))
            .put("interests", JSONObject(interests))
            .put("feedback", JSONObject(spotFeedback))
        val raw = o.toString()
        prefs.edit().putString("passport_${uid() ?: "local"}", raw).apply()
        uid()?.let { id ->
            db.collection("explorer").document(id)
                .set(mapOf("passport" to raw, "updatedAt" to System.currentTimeMillis()))
        }
    }

    private fun entryFor(spot: Spot, destination: String) =
        PassportEntry(spot.key, spot.name, destination, spot.emoji, spot.type, System.currentTimeMillis())

    fun isSaved(spot: Spot) = saved.any { it.key == spot.key }
    fun isVisited(spot: Spot) = visited.any { it.key == spot.key }

    fun toggleSaved(spot: Spot, destination: String) {
        saved = if (isSaved(spot)) saved.filter { it.key != spot.key } else saved + entryFor(spot, destination)
        savePassport()
    }

    fun toggleVisited(spot: Spot, destination: String) {
        visited = if (isVisited(spot)) visited.filter { it.key != spot.key } else visited + entryFor(spot, destination)
        savePassport()
    }

    fun removeSaved(key: String) {
        saved = saved.filter { it.key != key }
        savePassport()
    }

    /** Bucket list → "I've been here": moves it to the stamps. */
    fun markVisited(entry: PassportEntry) {
        if (visited.none { it.key == entry.key }) {
            visited = visited + entry.copy(at = System.currentTimeMillis())
        }
        saved = saved.filter { it.key != entry.key }
        savePassport()
    }

    /** "Love it" / "Not for me" on a spot → updates the on-phone taste profile. */
    fun rateSpot(spot: Spot, liked: Boolean) {
        if (spotFeedback[spot.key] == liked) return
        spotFeedback = spotFeedback + (spot.key to liked)
        interests = updateInterest(interests, spot.type, liked)
        savePassport()
    }

    fun toggleDaySpot(spot: Spot) {
        selectedForDay = if (spot.key in selectedForDay) selectedForDay - spot.key else selectedForDay + spot.key
    }

    fun clearDay() {
        selectedForDay = emptyList()
    }

    fun selectedSpots(data: ExplorerData): List<Spot> =
        selectedForDay.mapNotNull { key -> data.spots.firstOrNull { it.key == key } }

    /** Gets the attractions for a destination (from the phone if already loaded once). */
    fun loadExplorer(destination: String, force: Boolean = false) {
        val language = LanguageManager.current.value
        val current = explorer
        if (!force && current != null && current.destination == destination && current.languageCode == language.code) return
        if (explorerLoading) return

        val cacheKey = "explorer_${language.code}_${slug(destination)}"
        if (!force) {
            val cached = prefs.getString(cacheKey, null)
            val parsed = if (cached != null) parseExplorer(cached, destination, language.code) else null
            if (parsed != null) {
                explorer = parsed
                explorerError = null
                loadWeather(parsed)
                return
            }
        }

        explorerLoading = true
        explorerError = null
        viewModelScope.launch {
            try {
                val reply = GroqAi.chat(
                    listOf(
                        "system" to explorerInstructions(language),
                        "user" to "Destination: $destination, India"
                    ),
                    quick = true
                )
                val json = extractJson(reply) ?: throw GroqAi.GroqException("Could not read the attractions. Tap retry.")
                val data = parseExplorer(json.toString(), destination, language.code)
                    ?: throw GroqAi.GroqException("No attractions found. Tap retry.")
                prefs.edit().putString(cacheKey, json.toString()).apply()
                explorer = data
                loadWeather(data)
            } catch (e: Exception) {
                explorerError = e.message ?: "Something went wrong"
            } finally {
                explorerLoading = false
            }
        }
    }

    private fun explorerInstructions(language: AppLanguage): String =
        "You are a local travel expert for India. Return ONLY a JSON object, no other text, in exactly this shape:\n" +
            "{\"base_town\":\"main town to stay in\",\"center_lat\":0.0,\"center_lng\":0.0," +
            "\"spots\":[{\"name\":\"official English name\",\"category\":\"must_see|popular|hidden_gem\"," +
            "\"type\":\"nature|heritage|spiritual|food|adventure|photography|shopping|culture|beach|wildlife\"," +
            "\"emoji\":\"one emoji\",\"why\":\"one sentence on what makes it special\"," +
            "\"best_time\":\"best time of day, e.g. 7–9 AM\",\"crowd_tip\":\"short tip to avoid crowds\"," +
            "\"hours\":1.5,\"entry_fee_inr\":0,\"indoor\":false,\"family_friendly\":true," +
            "\"wheelchair_friendly\":false,\"eco_friendly\":true,\"area\":\"locality or nearby town\",\"lat\":0.0,\"lng\":0.0}]}\n" +
            "Rules: give 5 must_see, 5 popular and 5 hidden_gem spots (15 in total) in and around the destination. " +
            "Hidden gems must be genuinely lesser-known places that locals love. Numbers must be plain numbers. " +
            "lat/lng are approximate decimal degrees. entry_fee_inr is the usual adult ticket for Indian visitors (0 if free). " +
            "Mark wheelchair_friendly true only for step-free places. " +
            "Write \"why\", \"best_time\", \"crowd_tip\" and \"area\" in ${language.english} (${language.native}). " +
            "Keep \"name\", \"category\" and \"type\" in English."

    private fun parseExplorer(raw: String, destination: String, languageCode: String): ExplorerData? {
        try {
            val o = JSONObject(raw)
            val arr = o.optJSONArray("spots") ?: return null
            val spots = mutableListOf<Spot>()
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val name = s.optString("name").trim()
                if (name.isEmpty()) continue
                val category = s.optString("category", "popular").let {
                    if (it in listOf("must_see", "popular", "hidden_gem")) it else "popular"
                }
                val type = s.optString("type", "culture").lowercase().let { if (it in SPOT_TYPES) it else "culture" }
                val emoji = s.optString("emoji").trim()
                val hours = s.optDouble("hours", 1.5)
                spots += Spot(
                    key = spotKey(destination, name),
                    name = name,
                    category = category,
                    type = type,
                    emoji = if (emoji.isEmpty() || emoji.length > 8) spotTypeEmoji(type) else emoji,
                    why = s.optString("why"),
                    bestTime = s.optString("best_time"),
                    crowdTip = s.optString("crowd_tip"),
                    hours = if (hours.isNaN() || hours <= 0) 1.5 else hours,
                    entryFee = s.optInt("entry_fee_inr", 0).coerceAtLeast(0),
                    indoor = s.optBoolean("indoor", false),
                    familyFriendly = s.optBoolean("family_friendly", true),
                    accessible = s.optBoolean("wheelchair_friendly", false),
                    eco = s.optBoolean("eco_friendly", false),
                    area = s.optString("area"),
                    lat = coordinate(s.optDouble("lat", Double.NaN)),
                    lng = coordinate(s.optDouble("lng", Double.NaN))
                )
            }
            if (spots.isEmpty()) return null
            val uniqueSpots = spots.distinctBy { it.key }
            return ExplorerData(
                destination = destination,
                baseTown = o.optString("base_town").ifBlank { shortPlaceName(destination) },
                languageCode = languageCode,
                centerLat = coordinate(o.optDouble("center_lat", Double.NaN)),
                centerLng = coordinate(o.optDouble("center_lng", Double.NaN)),
                spots = uniqueSpots
            )
        } catch (e: Exception) {
            return null
        }
    }

    private fun coordinate(value: Double): Double? = if (value.isNaN() || value == 0.0) null else value

    /** Live weather from Open-Meteo (free, no key needed). */
    private fun loadWeather(data: ExplorerData) {
        val lat = data.centerLat
        val lng = data.centerLng
        if (lat == null || lng == null) {
            weather = null
            return
        }
        viewModelScope.launch {
            weather = withContext(Dispatchers.IO) {
                try {
                    val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lng" +
                        "&current=temperature_2m,weather_code,precipitation"
                    http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                        if (!response.isSuccessful) {
                            null
                        } else {
                            val current = JSONObject(response.body?.string() ?: "{}").getJSONObject("current")
                            WeatherNow(
                                tempC = current.optDouble("temperature_2m", 0.0),
                                code = current.optInt("weather_code", 0),
                                precipitationMm = current.optDouble("precipitation", 0.0)
                            )
                        }
                    }
                } catch (e: Exception) {
                    null
                }
            }
        }
    }

    // ═════════════════════════ Plan My Trip ═════════════════════════

    var fromCity by mutableStateOf("")
    var fromLat by mutableStateOf<Double?>(null)
    var fromLng by mutableStateOf<Double?>(null)
    var startDate by mutableStateOf(LocalDate.now().plusDays(21))
    var nights by mutableStateOf(3)
    var adults by mutableStateOf(2)
    var children by mutableStateOf(0)
    var tier by mutableStateOf("mid")
    var needsStepFree by mutableStateOf(false)
    var budget by mutableStateOf(0)

    var locating by mutableStateOf(false)
        private set
    var locationMessage by mutableStateOf<String?>(null)
        private set

    var plan by mutableStateOf<TripPlan?>(null)
        private set
    var planLoading by mutableStateOf(false)
        private set
    var planError by mutableStateOf<String?>(null)
        private set

    var selectedTransport by mutableStateOf<String?>(null)
    var selectedStayTier by mutableStateOf("mid")

    var savedTrips by mutableStateOf<List<SavedTrip>>(emptyList())
        private set

    /** Fills the trip form from what the user chose in Discover a Destination. */
    fun prefillFromDiscover(budgetMax: Int, idealDays: Int?) {
        if (budget == 0 && budgetMax > 0) budget = budgetMax
        if (idealDays != null && idealDays in 2..15 && plan == null) nights = idealDays - 1
    }

    fun updateFromCity(text: String) {
        fromCity = text
        fromLat = null
        fromLng = null
    }

    /** 📍 Use my location: last known GPS position + city name. */
    @SuppressLint("MissingPermission")
    fun detectLocation() {
        val fine = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            locationMessage = "Location permission is off. Type your city instead."
            return
        }
        locating = true
        locationMessage = null
        viewModelScope.launch {
            val location = withContext(Dispatchers.IO) {
                try {
                    val manager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                    manager.getProviders(true)
                        .mapNotNull { provider ->
                            try {
                                manager.getLastKnownLocation(provider)
                            } catch (e: SecurityException) {
                                null
                            }
                        }
                        .maxByOrNull { it.time }
                } catch (e: Exception) {
                    null
                }
            }
            if (location == null) {
                locationMessage = "Couldn't find your location. Type your city instead."
            } else {
                val city = reverseGeocode(location.latitude, location.longitude)
                fromCity = city ?: "My location"
                fromLat = location.latitude
                fromLng = location.longitude
            }
            locating = false
        }
    }

    private suspend fun reverseGeocode(lat: Double, lng: Double): String? = withContext(Dispatchers.IO) {
        try {
            if (!Geocoder.isPresent()) return@withContext null
            @Suppress("DEPRECATION")
            val address = Geocoder(app, Locale.ENGLISH).getFromLocation(lat, lng, 1)?.firstOrNull()
            address?.locality ?: address?.subAdminArea ?: address?.adminArea
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun geocode(place: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        try {
            if (!Geocoder.isPresent() || place.isBlank()) return@withContext null
            @Suppress("DEPRECATION")
            val address = Geocoder(app, Locale.ENGLISH).getFromLocationName("$place, India", 1)?.firstOrNull()
            if (address == null) null else Pair(address.latitude, address.longitude)
        } catch (e: Exception) {
            null
        }
    }

    /** ✨ Plan my trip: one AI call for the descriptive parts, then our own maths for distances and money. */
    fun generatePlan(destination: String) {
        if (planLoading) return
        if (fromCity.isBlank()) {
            planError = "Enter where you are starting from."
            return
        }
        planLoading = true
        planError = null
        val language = LanguageManager.current.value
        val endDate = startDate.plusDays(nights.toLong())

        viewModelScope.launch {
            try {
                val request = buildString {
                    append("From: $fromCity\n")
                    append("To: $destination, India\n")
                    append("Dates: $startDate to $endDate ($nights nights)\n")
                    append("Travellers: $adults adults, $children children\n")
                    append("Comfort level: $tier\n")
                    if (needsStepFree) append("One traveller needs step-free / wheelchair access.\n")
                }
                val reply = GroqAi.chat(
                    listOf("system" to planInstructions(language, startDate), "user" to request),
                    quick = true
                )
                val o = extractJson(reply) ?: throw GroqAi.GroqException("Could not read the trip plan. Tap retry.")
                val baseTown = o.optString("base_town").ifBlank { shortPlaceName(destination) }

                // Destination coordinates: attractions data → phone geocoder → AI
                val ex = explorer?.takeIf { it.destination == destination }
                val destCoords: Pair<Double, Double>? =
                    if (ex?.centerLat != null && ex.centerLng != null) Pair(ex.centerLat, ex.centerLng)
                    else geocode(baseTown) ?: pairOf(o.optDouble("dest_lat", Double.NaN), o.optDouble("dest_lng", Double.NaN))

                // Start coordinates: GPS → phone geocoder → AI
                val gpsLat = fromLat
                val gpsLng = fromLng
                val fromCoords: Pair<Double, Double>? =
                    if (gpsLat != null && gpsLng != null) Pair(gpsLat, gpsLng)
                    else geocode(fromCity) ?: pairOf(o.optDouble("from_lat", Double.NaN), o.optDouble("from_lng", Double.NaN))

                val km = if (destCoords != null && fromCoords != null) {
                    haversineKm(fromCoords.first, fromCoords.second, destCoords.first, destCoords.second)
                } else {
                    o.optDouble("distance_km", 1000.0).let { if (it.isNaN() || it <= 0) 1000.0 else it }
                }

                val newPlan = parsePlan(o, destination, baseTown, fromCity, km, destCoords)
                plan = newPlan
                selectedStayTier = tier
                selectedTransport = bestValueMode(transportOptions())
            } catch (e: Exception) {
                planError = e.message ?: "Something went wrong"
            } finally {
                planLoading = false
            }
        }
    }

    private fun pairOf(a: Double, b: Double): Pair<Double, Double>? =
        if (a.isNaN() || b.isNaN() || (a == 0.0 && b == 0.0)) null else Pair(a, b)

    private fun planInstructions(language: AppLanguage, date: LocalDate): String =
        "You are an expert Indian travel planner. Return ONLY a JSON object (no other text) in exactly this shape:\n" +
            "{\"base_town\":\"best town or city to stay in\",\"dest_lat\":0.0,\"dest_lng\":0.0,\"from_lat\":0.0,\"from_lng\":0.0,\"distance_km\":0," +
            "\"transport\":{" +
            "\"flight\":{\"available\":true,\"hub\":\"nearest airport with code\",\"note\":\"short note\"}," +
            "\"train\":{\"available\":true,\"hub\":\"nearest major railway station\",\"note\":\"short note\"}," +
            "\"bus\":{\"available\":true,\"hub\":\"main bus stand\",\"note\":\"short note\"}," +
            "\"car\":{\"available\":true,\"hub\":\"\",\"note\":\"road and route note\"}}," +
            "\"last_mile\":\"how to get from the airport/station to the base town, with time and cost\"," +
            "\"local_transport\":[{\"mode\":\"Auto-rickshaw\",\"emoji\":\"🛺\",\"availability\":\"easy|limited|rare\",\"fare\":\"typical fare\",\"tip\":\"short tip\"}]," +
            "\"local_apps\":[\"apps or services that work there\"]," +
            "\"local_tips\":[\"safety and scam-avoidance tips, including one for solo and women travellers\"]," +
            "\"stays\":{\"budget\":{\"min\":800,\"max\":1500,\"types\":\"e.g. hostels, homestays\",\"areas\":[{\"name\":\"area\",\"why\":\"short reason\"}]}," +
            "\"mid\":{\"min\":2000,\"max\":4000,\"types\":\"\",\"areas\":[]},\"luxury\":{\"min\":6000,\"max\":12000,\"types\":\"\",\"areas\":[]}}," +
            "\"stay_tip\":\"one tip\",\"accessible_tip\":\"tips for travellers who need step-free access\"," +
            "\"food_per_day\":{\"budget\":400,\"mid\":900,\"luxury\":2000}," +
            "\"local_transport_per_day\":{\"budget\":200,\"mid\":500,\"luxury\":1500}," +
            "\"entry_fees_per_day\":200," +
            "\"booking_tips\":[\"4 practical tips to save money or time when booking this trip\"]," +
            "\"festivals\":[\"festivals or events near the destination during the travel dates (empty list if none)\"]}\n" +
            "Rules: stay prices are per night for one double room, food and local transport are per person per day, all in Indian Rupees, realistic for ${date.month} ${date.year}. " +
            "Set \"available\": false when a mode does not really serve this destination (for example no trains to islands). " +
            "Give 4–6 local transport modes and 2 areas for every stay level. " +
            "Write all descriptive text (notes, hubs, tips, types, why, fare, mode names, last_mile, festivals) in ${language.english} (${language.native}). " +
            "Keep the JSON keys and the words easy/limited/rare in English."

    private fun parsePlan(
        o: JSONObject,
        destination: String,
        baseTown: String,
        from: String,
        km: Double,
        destCoords: Pair<Double, Double>?
    ): TripPlan {
        val transport = o.optJSONObject("transport")
        val modeInfo = HashMap<String, ModeInfo>()
        for (mode in listOf("flight", "train", "bus", "car")) {
            val x = transport?.optJSONObject(mode) ?: continue
            modeInfo[mode] = ModeInfo(x.optBoolean("available", true), x.optString("hub"), x.optString("note"))
        }

        val localModes = mutableListOf<LocalMode>()
        val localArr = o.optJSONArray("local_transport")
        if (localArr != null) {
            for (i in 0 until localArr.length()) {
                val m = localArr.optJSONObject(i) ?: continue
                localModes += LocalMode(
                    name = m.optString("mode"),
                    emoji = m.optString("emoji", "🚏").ifBlank { "🚏" },
                    availability = m.optString("availability", "limited").lowercase(),
                    fare = m.optString("fare"),
                    tip = m.optString("tip")
                )
            }
        }

        val defaults = mapOf("budget" to Pair(800, 1500), "mid" to Pair(2000, 4000), "luxury" to Pair(6000, 12000))
        val staysObj = o.optJSONObject("stays")
        val stays = listOf("budget", "mid", "luxury").map { tierName ->
            val s = staysObj?.optJSONObject(tierName)
            val (dMin, dMax) = defaults.getValue(tierName)
            val lowPrice = s?.optInt("min", dMin)?.takeIf { it > 0 } ?: dMin
            val highPrice = s?.optInt("max", dMax)?.takeIf { it > 0 } ?: dMax
            val areas = mutableListOf<StayArea>()
            val areaArr = s?.optJSONArray("areas")
            if (areaArr != null) {
                for (i in 0 until areaArr.length()) {
                    val a = areaArr.optJSONObject(i) ?: continue
                    if (a.optString("name").isNotBlank()) areas += StayArea(a.optString("name"), a.optString("why"))
                }
            }
            StayTier(tierName, minOf(lowPrice, highPrice), maxOf(lowPrice, highPrice), s?.optString("types") ?: "", areas)
        }

        fun tierMap(key: String, d: Map<String, Int>): Map<String, Int> {
            val x = o.optJSONObject(key)
            return d.mapValues { (k, v) -> x?.optInt(k, v)?.takeIf { it > 0 } ?: v }
        }

        return TripPlan(
            destination = destination,
            baseTown = baseTown,
            fromCity = from,
            straightKm = km,
            modeInfo = modeInfo,
            lastMile = o.optString("last_mile"),
            localModes = localModes,
            localApps = stringList(o.optJSONArray("local_apps")),
            localTips = stringList(o.optJSONArray("local_tips")),
            stays = stays,
            stayTip = o.optString("stay_tip"),
            accessibleTip = o.optString("accessible_tip"),
            foodPerDay = tierMap("food_per_day", mapOf("budget" to 400, "mid" to 900, "luxury" to 2000)),
            localPerDay = tierMap("local_transport_per_day", mapOf("budget" to 200, "mid" to 500, "luxury" to 1500)),
            entryPerDay = o.optInt("entry_fees_per_day", 200).coerceAtLeast(0),
            bookingTips = stringList(o.optJSONArray("booking_tips")),
            festivals = stringList(o.optJSONArray("festivals")),
            destLat = destCoords?.first,
            destLng = destCoords?.second
        )
    }

    private fun stringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty()) out += s
        }
        return out
    }

    // ── Live numbers (recalculated whenever the user changes something) ──

    fun transportOptions(): List<TransportOption> {
        val p = plan ?: return emptyList()
        return estimateTransport(p.straightKm, adults, children, tier, p.fromCity, p.baseTown, startDate, p.modeInfo)
    }

    /** Spots used in the itinerary: the ones picked in "Build My Day", or the top must-see spots. */
    fun itinerarySpots(): List<Spot> {
        val p = plan ?: return emptyList()
        val ex = explorer?.takeIf { it.destination == p.destination } ?: return emptyList()
        val picked = selectedSpots(ex)
        if (picked.isNotEmpty()) return picked
        val exploreDays = max(1, nights - 1)
        val ranked = rankSpots(ex.spots, interests, weather?.isRainy == true)
        val mustSee = ranked.filter { it.category == "must_see" }
        val others = ranked.filter { it.category != "must_see" }
        return (mustSee + others).take(exploreDays * 3)
    }

    fun itineraryDays(): List<DayPlan> {
        val p = plan ?: return emptyList()
        val ex = explorer?.takeIf { it.destination == p.destination } ?: return emptyList()
        return buildDayPlans(itinerarySpots(), ex.centerLat, ex.centerLng)
    }

    private fun entryFeesPerPerson(nightsCount: Int): Int {
        val p = plan ?: return 0
        val spots = itinerarySpots()
        return if (spots.isNotEmpty()) spots.sumOf { it.entryFee } else p.entryPerDay * max(1, nightsCount)
    }

    fun budgetFor(
        transportMode: String? = selectedTransport,
        stayTier: String = selectedStayTier,
        nightsCount: Int = nights
    ): BudgetResult? {
        val p = plan ?: return null
        val option = transportOptions().firstOrNull { it.mode == transportMode && it.available }
        val stay = p.stays.firstOrNull { it.tier == stayTier }
        return computeBudget(
            nights = nightsCount,
            adults = adults,
            children = children,
            stay = stay,
            transport = option,
            foodPerDayPerPerson = p.foodPerDay[stayTier] ?: 900,
            localPerDayPerPerson = p.localPerDay[stayTier] ?: 500,
            entryFeesPerPerson = entryFeesPerPerson(nightsCount)
        )
    }

    /** Ideas to save money, biggest saving first (for "Fits your budget?"). */
    fun savings(): List<Saving> {
        val current = budgetFor() ?: return emptyList()
        val out = mutableListOf<Saving>()

        val cheaperRide = transportOptions()
            .filter { it.available && it.mode != selectedTransport }
            .map { option -> option to (current.total - (budgetFor(transportMode = option.mode)?.total ?: current.total)) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
        if (cheaperRide != null) {
            out += Saving("transport", cheaperRide.first.mode, "Switch to {0}", cheaperRide.first.title, cheaperRide.second)
        }

        val tiers = listOf("budget", "mid", "luxury")
        val index = tiers.indexOf(selectedStayTier)
        if (index > 0) {
            val lower = tiers[index - 1]
            val saving = current.total - (budgetFor(stayTier = lower)?.total ?: current.total)
            if (saving > 0) out += Saving("stay", lower, "Stay in {0} places", tierLabel(lower), saving)
        }

        if (nights > 1) {
            val saving = current.total - (budgetFor(nightsCount = nights - 1)?.total ?: current.total)
            if (saving > 0) out += Saving("nights", (nights - 1).toString(), "Make it {0} nights", (nights - 1).toString(), saving)
        }
        return out.sortedByDescending { it.amount }
    }

    fun applySaving(saving: Saving) {
        when (saving.kind) {
            "transport" -> selectedTransport = saving.value
            "stay" -> selectedStayTier = saving.value
            "nights" -> nights = saving.value.toIntOrNull() ?: nights
        }
    }

    // ── Saved trips (Firestore "trips" collection) ──

    fun loadSavedTrips() {
        val id = uid() ?: return
        db.collection("trips").whereEqualTo("userId", id).get()
            .addOnSuccessListener { snapshot ->
                savedTrips = snapshot.documents.map { d ->
                    SavedTrip(
                        id = d.id,
                        destination = d.getString("destination") ?: "",
                        startDate = d.getString("startDate") ?: "",
                        nights = (d.getLong("nights") ?: 0L).toInt(),
                        travellers = (d.getLong("travellers") ?: 0L).toInt(),
                        total = (d.getLong("total") ?: 0L).toInt(),
                        summary = d.getString("summary") ?: "",
                        createdAt = d.getLong("createdAt") ?: 0L
                    )
                }.sortedByDescending { it.createdAt }
            }
    }

    /** Saves the current plan. onDone(true) when it worked. */
    fun saveTrip(summary: String, total: Int, onDone: (Boolean) -> Unit) {
        val p = plan ?: return onDone(false)
        val id = uid()
        val now = System.currentTimeMillis()
        val trip = SavedTrip("", p.destination, startDate.toString(), nights, adults + children, total, summary, now)
        if (id == null) {
            savedTrips = listOf(trip.copy(id = "local-$now")) + savedTrips
            onDone(true)
            return
        }
        db.collection("trips").add(
            mapOf(
                "userId" to id,
                "destination" to trip.destination,
                "startDate" to trip.startDate,
                "nights" to trip.nights,
                "travellers" to trip.travellers,
                "total" to trip.total,
                "summary" to trip.summary,
                "createdAt" to now
            )
        ).addOnSuccessListener { ref ->
            savedTrips = listOf(trip.copy(id = ref.id)) + savedTrips
            onDone(true)
        }.addOnFailureListener {
            onDone(false)
        }
    }

    fun deleteTrip(trip: SavedTrip) {
        savedTrips = savedTrips.filter { it.id != trip.id }
        if (!trip.id.startsWith("local-")) db.collection("trips").document(trip.id).delete()
    }
}

// ── Small helpers ────────────────────────────────────────────────────────────

fun shortPlaceName(destination: String): String =
    destination.substringBefore("(").trim().ifBlank { destination }

fun tierLabel(tier: String): String = when (tier) {
    "budget" -> "Budget"
    "luxury" -> "Luxury"
    else -> "Mid-range"
}

/** Finds the JSON object inside an AI reply (ignores any extra text around it). */
fun extractJson(text: String): JSONObject? {
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    return try {
        JSONObject(text.substring(start, end + 1))
    } catch (e: Exception) {
        null
    }
}
