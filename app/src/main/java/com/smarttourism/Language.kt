package com.smarttourism

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

// ─────────────────────────────────────────────────────────────────────────────
//  SafarAI app language
//  • Every text on screen goes through tr("English text").
//  • When a language is picked, Groq AI translates all app texts once,
//    and the result is saved on the phone. After that it works instantly.
//  • Texts from the server (destination names, descriptions) are translated
//    the first time they appear.
// ─────────────────────────────────────────────────────────────────────────────

data class AppLanguage(
    val code: String,
    val english: String,
    val native: String,
    val rtl: Boolean = false
)

val APP_LANGUAGES = listOf(
    AppLanguage("en", "English", "English"),
    AppLanguage("hi", "Hindi", "हिन्दी"),
    AppLanguage("kn", "Kannada", "ಕನ್ನಡ"),
    AppLanguage("ta", "Tamil", "தமிழ்"),
    AppLanguage("te", "Telugu", "తెలుగు"),
    AppLanguage("ml", "Malayalam", "മലയാളം"),
    AppLanguage("bn", "Bengali", "বাংলা"),
    AppLanguage("mr", "Marathi", "मराठी"),
    AppLanguage("gu", "Gujarati", "ગુજરાતી"),
    AppLanguage("pa", "Punjabi", "ਪੰਜਾਬੀ"),
    AppLanguage("or", "Odia", "ଓଡ଼ିଆ"),
    AppLanguage("as", "Assamese", "অসমীয়া"),
    AppLanguage("ur", "Urdu", "اردو", rtl = true),
    AppLanguage("kok", "Konkani", "कोंकणी"),
    AppLanguage("ne", "Nepali", "नेपाली"),
    AppLanguage("fr", "French", "Français"),
    AppLanguage("de", "German", "Deutsch"),
    AppLanguage("es", "Spanish", "Español"),
    AppLanguage("it", "Italian", "Italiano"),
    AppLanguage("pt", "Portuguese", "Português"),
    AppLanguage("ru", "Russian", "Русский"),
    AppLanguage("ar", "Arabic", "العربية", rtl = true),
    AppLanguage("ja", "Japanese", "日本語"),
    AppLanguage("ko", "Korean", "한국어"),
    AppLanguage("zh", "Chinese", "简体中文")
)

/** Returns the text in the app's current language (or the English text while it is being translated). */
fun tr(text: String): String {
    val language = LanguageManager.current.value
    if (language.code == "en" || text.isBlank()) return text
    val translated = LanguageManager.translations[text]
    if (translated != null) return translated
    LanguageManager.request(text)
    return text
}

/** Same as tr(), for texts with blanks: tr("Upload {0} Document", "Passport"). */
fun tr(template: String, vararg args: Any?): String {
    var result = tr(template)
    args.forEachIndexed { index, value -> result = result.replace("{$index}", value?.toString() ?: "") }
    return result
}

object LanguageManager {
    private const val PREFS_NAME = "safarai_language"
    private const val BATCH_SIZE = 30

    /** The language the whole app is shown in. */
    val current = mutableStateOf(APP_LANGUAGES.first())

    /** English text -> translated text, for the current language. */
    val translations = mutableStateMapOf<String, String>()

    /** How many texts are still waiting to be translated. */
    val pendingCount = mutableStateOf(0)

    /** Last translation error (for example no internet), or null. */
    val lastError = mutableStateOf<String?>(null)

    private var prefs: SharedPreferences? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val wakeUp = Channel<Unit>(Channel.CONFLATED)
    private val lock = Any()
    private val visibleQueue = LinkedHashSet<String>()     // texts on the screen right now (done first)
    private val backgroundQueue = LinkedHashSet<String>()  // all other app texts
    private val failed = HashSet<String>()

    @Volatile
    private var generation = 0

    init {
        scope.launch {
            while (true) {
                wakeUp.receive()
                delay(300) // collect texts for a moment, then translate them together
                try {
                    processQueue()
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { lastError.value = e.message ?: "Translation failed" }
                }
            }
        }
    }

    /** Call once when the app starts (MainActivity does this). */
    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val code = prefs?.getString("language", "en") ?: "en"
        applyLanguage(APP_LANGUAGES.firstOrNull { it.code == code } ?: APP_LANGUAGES.first())
    }

    /** Called when the user picks a language. The choice is remembered. */
    fun setLanguage(language: AppLanguage) {
        prefs?.edit()?.putString("language", language.code)?.apply()
        applyLanguage(language)
    }

    /** Try again after an error (for example after the internet comes back). */
    fun retry() = applyLanguage(current.value)

    private fun applyLanguage(language: AppLanguage) {
        synchronized(lock) {
            generation++
            visibleQueue.clear()
            backgroundQueue.clear()
            failed.clear()
        }
        lastError.value = null
        pendingCount.value = 0
        current.value = language
        translations.clear()
        if (language.code == "en") return

        translations.putAll(loadCache(language.code))
        synchronized(lock) {
            for (text in UI_TEXTS) {
                if (!translations.containsKey(text)) backgroundQueue.add(text)
            }
        }
        wakeUp.trySend(Unit)
    }

    /** Called by tr() for a text that has no translation yet. */
    fun request(text: String) {
        if (prefs == null || current.value.code == "en") return
        synchronized(lock) {
            if (text in failed || text in visibleQueue) return
            backgroundQueue.remove(text)
            visibleQueue.add(text)
        }
        wakeUp.trySend(Unit)
    }

    private suspend fun processQueue() {
        while (true) {
            val language = current.value
            val (gen, batch) = synchronized(lock) {
                Pair(generation, (visibleQueue.take(BATCH_SIZE) + backgroundQueue.take(BATCH_SIZE)).take(BATCH_SIZE))
            }
            val remaining = synchronized(lock) { visibleQueue.size + backgroundQueue.size }
            withContext(Dispatchers.Main) { pendingCount.value = remaining }
            if (batch.isEmpty() || language.code == "en") return

            val result: Map<String, String>? = try {
                translateBatch(batch, language)
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { lastError.value = e.message ?: "Translation failed" }
                null
            }

            if (gen != generation) continue // language changed meanwhile: start over

            if (result == null) {
                // Stop for now (no internet / bad key). The user can tap the red message to retry.
                synchronized(lock) {
                    failed.addAll(visibleQueue)
                    failed.addAll(backgroundQueue)
                    visibleQueue.clear()
                    backgroundQueue.clear()
                }
                withContext(Dispatchers.Main) { pendingCount.value = 0 }
                return
            }

            synchronized(lock) {
                val done = batch.toSet()
                visibleQueue.removeAll(done)
                backgroundQueue.removeAll(done)
                failed.addAll(batch.filter { !result.containsKey(it) })
            }
            if (result.isNotEmpty()) {
                val all = withContext(Dispatchers.Main) {
                    translations.putAll(result)
                    HashMap(translations)
                }
                saveCache(language.code, all)
            }
        }
    }

    private suspend fun translateBatch(texts: List<String>, language: AppLanguage): Map<String, String> {
        val input = JSONObject()
        texts.forEachIndexed { i, text -> input.put("t${i + 1}", text) }

        val instructions = "You translate the screens of SafarAI, an Indian travel app. " +
            "Translate every value in the JSON object from English into ${language.english} (${language.native}). " +
            "Keep the same keys. Keep emojis, numbers, ₹ amounts, line breaks and placeholders such as {0} and {1} exactly as they are. " +
            "Keep the names SafarAI, Groq, QR and PIN in English letters. " +
            "Use short, natural wording that a mobile app would use. " +
            "Reply with only the JSON object."

        val reply = GroqAi.chat(listOf("system" to instructions, "user" to input.toString()), quick = true)
        val json = extractJsonObject(reply) ?: throw GroqAi.GroqException("Could not read the translation")

        val out = HashMap<String, String>()
        texts.forEachIndexed { i, original ->
            val translated = json.optString("t${i + 1}", "").trim()
            if (translated.isNotEmpty() && placeholdersOf(original) == placeholdersOf(translated)) {
                out[original] = translated
            }
        }
        return out
    }

    private fun placeholdersOf(text: String): Set<String> =
        Regex("\\{\\d+\\}").findAll(text).map { it.value }.toSet()

    private fun extractJsonObject(text: String): JSONObject? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            JSONObject(text.substring(start, end + 1))
        } catch (e: Exception) {
            null
        }
    }

    private fun loadCache(code: String): Map<String, String> {
        val raw = prefs?.getString("tr_$code", null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val map = HashMap<String, String>()
            obj.keys().forEach { key -> map[key] = obj.optString(key) }
            map
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun saveCache(code: String, map: Map<String, String>) {
        prefs?.edit()?.putString("tr_$code", JSONObject(map).toString())?.apply()
    }
}

// ── Language pickers ─────────────────────────────────────────────────────────

/** Big dropdown field (Login screen). */
@Composable
fun LanguageDropdownField(modifier: Modifier = Modifier) {
    val current = LanguageManager.current.value
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = if (current.code == "en") current.native else "${current.native}  (${current.english})",
            onValueChange = {},
            readOnly = true,
            label = { Text(tr("Language")) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth()
        )
        // Invisible layer on top of the field so a tap anywhere opens the menu
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { expanded = true }
        )
        LanguageMenu(expanded = expanded, onDismiss = { expanded = false })
    }
}

/** Small "🌐 Language" chip (Welcome and Home screens). */
@Composable
fun LanguageChip(
    modifier: Modifier = Modifier,
    contentColor: Color = Color.White,
    containerColor: Color = Color.White.copy(alpha = 0.18f)
) {
    val current = LanguageManager.current.value
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = containerColor,
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .clickable { expanded = true }
        ) {
            Text(
                "🌐 ${current.native}",
                color = contentColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        LanguageMenu(expanded = expanded, onDismiss = { expanded = false })
    }
}

@Composable
private fun LanguageMenu(expanded: Boolean, onDismiss: () -> Unit) {
    val current = LanguageManager.current.value
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 420.dp)
    ) {
        APP_LANGUAGES.forEach { language ->
            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            language.native,
                            fontWeight = if (language == current) FontWeight.Bold else FontWeight.Normal
                        )
                        if (language.code != "en") {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(language.english, fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                },
                trailingIcon = if (language == current) {
                    { Text("✓", color = Color(0xFF2E7D6E), fontWeight = FontWeight.Bold) }
                } else {
                    null
                },
                onClick = {
                    onDismiss()
                    if (language != current) LanguageManager.setLanguage(language)
                }
            )
        }
    }
}

/** Small message at the bottom of the screen while the app is being translated. */
@Composable
fun TranslationStatusPill(modifier: Modifier = Modifier) {
    val language = LanguageManager.current.value
    val pending = LanguageManager.pendingCount.value
    val error = LanguageManager.lastError.value
    if (language.code == "en") return

    if (pending > 0) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF1A1A2E),
            shadowElevation = 4.dp,
            modifier = modifier
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("🌐 ${language.native} … $pending", color = Color.White, fontSize = 12.sp)
            }
        }
    } else if (error != null) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFB00020),
            shadowElevation = 4.dp,
            modifier = modifier
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(20.dp))
                .clickable { LanguageManager.retry() }
        ) {
            Text(
                "⚠️ Translation failed: $error  ·  Tap to retry",
                color = Color.White,
                fontSize = 12.sp,
                maxLines = 3,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

// ── Every fixed text in the app, so the whole app can be translated at once ──
// (Made automatically from the tr("...") calls in all screens.)
val UI_TEXTS = listOf(
    "Attractions Explorer",
    "No destination selected",
    "Base: {0}",
    "{0} spots",
    "{0} stamps",
    "Pick a destination first",
    "Go to Discover a Destination and tap \"Select for Trip Planning\" on a place you like.",
    "Discover a Destination",
    "Must-See",
    "Popular",
    "Hidden Gems",
    "My Day",
    "Passport",
    "Finding the best spots in {0}…",
    "Couldn't load attractions",
    "Check your internet connection.",
    "Retry",
    "The places you really shouldn't miss.",
    "Loved by most visitors. Go at the suggested time to beat the crowds.",
    "Lesser-known places locals love. Fewer crowds, more stories.",
    "Free entry",
    "Up to 2 hrs",
    "Half day",
    "Step-free",
    "Family",
    "Indoor",
    "It's raining in {0} right now. Indoor spots are shown first.",
    "No spots match these filters",
    "Turn off a filter to see more places.",
    "In my day",
    "My day",
    "Must-see",
    "Local's pick",
    "Picked for you",
    "Free",
    "Eco",
    "Best time:",
    "About {0} here",
    "Love it",
    "Not for me",
    "Saved",
    "Save",
    "Visited",
    "I've been here",
    "Map",
    "Build your perfect day",
    "Tap \"＋ My day\" on any spot. SafarAI puts them in the best order, adds travel time and a lunch break, and gives you one Google Maps route.",
    "Browse must-see spots",
    "{0} spots · {1} day(s)",
    "Entry fees about {0} per person",
    "Plan the full trip",
    "Clear",
    "Times include driving between spots (approx.). Check each spot's best time to avoid crowds.",
    "Day {0}",
    "Route",
    "{0} min drive",
    "Lunch break (1 hr)",
    "until {0}",
    "Explorer Passport",
    "{0} stamps · {1} places · {2} on your bucket list",
    "Legendary Explorer",
    "Seasoned Traveller",
    "Curious Wanderer",
    "New Explorer",
    "Your stamps",
    "Tap \"✅ I've been here\" on a spot to collect its stamp.",
    "Bucket list",
    "Save spots you dream of visiting. They'll wait for you here.",
    "Find hidden gems",
    "Remove",
    "Your travel taste",
    "SafarAI learns from your 👍 and 👎 and puts places you'll enjoy first (marked ✨ Picked for you).",
    "Rate a few spots to see your taste here.",
    "The assistant couldn't answer:",
    "No internet connection. Please try again.",
    "What should I pack for {0}?",
    "Plan a 3-day trip to {0}",
    "Best places to visit in December under ₹15,000",
    "Is it safe to travel solo in India?",
    "Which hill stations are good in summer?",
    "SafarAI Assistant",
    "AI travel help, any time",
    "New chat",
    "Ask about places, food, budget…",
    "Send",
    "Hi! I'm SafarAI Assistant 👋\nAsk me anything about travelling in India: places to visit, budgets, food, packing or safety.",
    "Try asking:",
    "SafarAI is typing…",
    "Coming Soon!\nThis feature is under development.",
    "Unable to load content:",
    "Destination Guide",
    "Go to Discover a Destination first\nto get your personalized guide",
    "Generating guide for {0}...",
    "{0} Guide",
    "Powered by Groq AI",
    "Upload failed:",
    "Could not read this image. Try another one.",
    "Digital Travel ID",
    "Your Travel ID QR Code",
    "Scan QR + enter PIN shown below to verify",
    "QR Expired",
    "Tap refresh below",
    "Share this PIN with the person you're showing documents to",
    "Expires in {0}s · Single use only",
    "PIN & QR expired — tap refresh",
    "Generating...",
    "Get New PIN & QR",
    "Select Category",
    "Uploading...",
    "Upload {0} Document",
    "{0} Documents ({1})",
    "No {0} documents uploaded yet",
    "Delete Document",
    "Are you sure you want to delete this {0} document?",
    "Delete",
    "Cancel",
    "Image Error",
    "How can we help today?",
    "Last destination",
    "English text",
    "Language",
    "...",
    "Please enter email and password",
    "Please enter a valid email address",
    "Password must be at least 6 characters",
    "No account found. Please create an account first.",
    "Incorrect password.",
    "Wrong email or password. New here? Tap Create Account.",
    "Invalid email format.",
    "Sign in failed:",
    "Account created successfully!",
    "Email already registered. Please sign in.",
    "Account creation failed:",
    "Welcome Back",
    "Sign in to continue your journey",
    "Email",
    "Password (min 6 characters)",
    "Sign In",
    "Create Account",
    "Language Preference",
    "The whole app will switch to this language",
    "Need Help?",
    "Chat with SafarAI Assistant",
    "Plan My Trip",
    "{0} nights",
    "Planning your trip to {0}…",
    "Getting there",
    "Getting around",
    "Stay",
    "Budget",
    "Itinerary",
    "Tips",
    "Trip saved",
    "Couldn't save the trip. Check your internet.",
    "Save trip",
    "Share",
    "Your trip",
    "Starting from",
    "e.g. Bengaluru",
    "Locate",
    "Start: {0}",
    "Back home on {0}",
    "Nights",
    "Adults",
    "Children (under 12)",
    "Comfort level",
    "Mid-range",
    "Luxury",
    "Step-free access needed",
    "We'll add accessibility tips for stays and transport.",
    "Your total budget (₹)",
    "e.g. 40000",
    "Update my plan",
    "Plan my trip",
    "Estimated total",
    "≈ {0} per adult",
    "Fits your budget · {0} to spare",
    "{0} over your budget",
    "Approximate one-way times and prices for {0} travellers. Tap an option to use it in your budget.",
    "Taking the train instead of flying saves about {0} kg of CO₂ per person, one way.",
    "From the airport or station",
    "comfort",
    "Not a practical option for this route",
    "one way",
    "per person",
    "CO₂ / person",
    "Return trip for {0}: {1}",
    "Local transport in {0}",
    "No local transport details available.",
    "Easy to find",
    "Rare",
    "Limited",
    "Apps that work here",
    "Stay safe and avoid scams",
    "per night",
    "{0} room(s) for {1} travellers · {2} nights",
    "Best areas to stay",
    "Compare live prices",
    "Prices above are typical ranges. These sites show today's lowest prices for your dates and group.",
    "Total",
    "Fits your budget?",
    "Enter your total budget in \"Your trip\" above to compare.",
    "Yes! You have {0} to spare.",
    "You're {0} over. Here's how to bring it down:",
    "Saves {0}",
    "Apply",
    "Split with friends",
    "Each adult pays {0}",
    "Each child (half share): {0}",
    "{0} travellers · total {1}",
    "SafarAI trip split",
    "Send split to friends",
    "Travel day",
    "{0} from {1}",
    "Check in and rest",
    "Evening: walk around and try local food",
    "Loading attractions for your itinerary…",
    "Add sightseeing",
    "Load attractions to fill your days automatically.",
    "Load attractions",
    "Showing SafarAI's top picks. Choose your own spots in Attractions Explorer.",
    "Your spots need {0} days but the trip has {1} sightseeing days. Add a night or remove some spots.",
    "Going home",
    "Check out and pick up souvenirs",
    "{0} back to {1}",
    "Change spots in Attractions Explorer",
    "Right now in {0}: {1}, {2}°C",
    "Happening during your trip",
    "No major festivals on your dates.",
    "Festivals fill up hotels fast. Book your stay early.",
    "Booking tips",
    "Train tickets open about 60 days before travel. Book early, especially for 3AC and sleeper.",
    "Fares are usually lowest 3–6 weeks before the flight. Compare a few dates.",
    "My saved trips ({0})",
    "My SafarAI trip",
    "from {0}",
    "{0} adults",
    "{0} children",
    "return",
    "Total about {0} ({1} per adult)",
    "Planned with SafarAI",
    "Share trip",
    "No app available to share.",
    "Tell us your travel style",
    "Budget Range",
    "Enter your min and max budget for the trip",
    "Min (₹)",
    "e.g. 1000",
    "Max (₹)",
    "e.g. 10000",
    "Travel style",
    "Travel Month",
    "When are you planning to travel?",
    "Travelling in {0}",
    "Eco-consciousness",
    "Find Destinations ✈️",
    "SafarAI Recommendations",
    "Avoid Crowds",
    "RL model finding best destinations...",
    "No destinations match your crowd preference.\nTry turning off the filter.",
    "RL Model — {0}",
    "{0} interactions • exploration {1}%",
    "Great time to visit in {0}",
    "Not ideal in {0}",
    "Avg temp in {0}: {1}",
    "Cost",
    "Crowd",
    "Now",
    "Show less",
    "Show more details",
    "About",
    "Current Weather",
    "Good to visit",
    "Conditions poor",
    "Feels {0}°C",
    "Best Seasons",
    "Activities",
    "Local Cuisine",
    "Ideal stay: {0} days",
    "Travel tags",
    "Thanks! Model updated.",
    "Noted. We'll improve.",
    "Selected for Trip Planning",
    "Select for Trip Planning",
    "📦 Packing",
    "✅ Checklist",
    "📄 Documents",
    "Travel Preparation",
    "No destination selected yet",
    "Go to Discover a Destination first\nto get personalized preparation lists",
    "Valid ID / Passport",
    "Cash & Cards",
    "Phone & Charger",
    "Power bank",
    "First aid kit",
    "Medications",
    "Water bottle",
    "Sunscreen SPF 50+",
    "Swimwear",
    "Beach towel",
    "Sunglasses",
    "Flip flops",
    "Snorkeling gear",
    "Waterproof bag",
    "Trekking shoes",
    "Rain jacket",
    "Insect repellent",
    "Torch/Headlamp",
    "Trekking pole",
    "Warm layers",
    "Binoculars",
    "Comfortable walking shoes",
    "Modest clothing",
    "Camera",
    "Guidebook",
    "Hat/Cap",
    "Sunscreen",
    "Comfortable shoes",
    "Local phrasebook",
    "Dress code outfits",
    "Scarf/Dupatta",
    "Trekking gear",
    "Helmet",
    "Safety harness",
    "Gloves",
    "Thermal wear",
    "Waterproof jacket",
    "Energy bars",
    "Light clothing",
    "Hat",
    "Heavy jacket",
    "Thermals",
    "Woollen socks",
    "Beanie/Cap",
    "Raincoat/Poncho",
    "Waterproof shoes",
    "Umbrella",
    "Zip-lock bags",
    "Quick-dry clothes",
    "Light breathable clothes",
    "Cap/Hat",
    "Hydration salts",
    "🎒 Essentials",
    "{0} Specific",
    "🌤️ Season Based",
    "Book accommodation",
    "Book transport tickets",
    "Check weather forecast",
    "Inform family/friends of itinerary",
    "Buy travel insurance",
    "Download offline maps",
    "Exchange currency",
    "Charge all devices",
    "Check in online",
    "Confirm hotel booking",
    "Pack all items",
    "Carry all documents",
    "Charge phone fully",
    "Download destination guide",
    "Register at hotel",
    "Note local emergency numbers",
    "Locate nearest hospital",
    "Check local transport options",
    "Note nearest police station",
    "Save offline maps",
    "📋 Before the Trip",
    "🌅 Day of Travel",
    "📍 At the Destination",
    "Government issued Photo ID (Aadhaar/Passport/Driving License)",
    "Travel tickets (flight/train/bus)",
    "Hotel booking confirmation",
    "Travel insurance document",
    "Emergency contact list",
    "Scanned copies of all IDs (stored digitally)",
    "Vaccination certificates (if required)",
    "Medical prescriptions",
    "Bank/ATM cards",
    "Travel itinerary printout",
    "Inner Line Permit (ILP) — required for this destination",
    "Forest department entry permit",
    "Photography permit (if applicable)",
    "Wildlife sanctuary entry pass",
    "No special permits required for {0}",
    "Special permits required for {0}!",
    "📌 Mandatory Documents",
    "📎 Recommended Documents",
    "🪪 Permits & Special Documents",
    "Back",
    "This takes about 10–20 seconds the first time.",
    "Welcome to SafarAI",
    "Turning Trips Into Experiences",
    "Discover destinations",
    "Plan smarter trips",
    "Get packing assistance",
    "Travel with confidence",
    "Start Exploring",
    "Find destinations based on your interests",
    "Packing list, checklist & documents",
    "Culture, language & safety tips",
    "Popular spots & hidden gems",
    "Store your travel documents",
    "Hotels, transport & budget",
    "Nature",
    "Heritage",
    "Beach",
    "Culture",
    "Adventure",
    "Spiritual",
    "Food",
    "Photography",
    "Shopping",
    "Wildlife",
    "Any",
    "Jan",
    "Feb",
    "Mar",
    "Apr",
    "May",
    "Jun",
    "Jul",
    "Aug",
    "Sep",
    "Oct",
    "Nov",
    "Dec",
    "Safety",
    "Best Time",
    "Tickets",
    "Hotel",
    "Insurance",
    "Other",
    "Low",
    "Medium",
    "High",
    "Flight (economy)",
    "Flight (premium)",
    "Train (Sleeper)",
    "Train (3AC)",
    "Train (2AC)",
    "Bus (non-AC)",
    "Bus (AC sleeper)",
    "Bus (Volvo sleeper)",
    "Self-drive car",
    "Cab (sedan)",
    "Cab (SUV)",
    "See trains",
    "💸 Cheapest",
    "⚡ Fastest",
    "🌱 Greenest",
    "⭐ Best value",
    "Getting there & back",
    "Local travel",
    "Entry fees",
    "Buffer (10%)",
    "Switch to {0}",
    "Stay in {0} places",
    "Make it {0} nights",
    "Clear sky",
    "Partly cloudy",
    "Foggy",
    "Rain",
    "Snow",
    "Thunderstorm",
    "Cloudy",
    "Location permission is off. Type your city instead.",
    "Couldn't find your location. Type your city instead.",
    "Enter where you are starting from."
)
