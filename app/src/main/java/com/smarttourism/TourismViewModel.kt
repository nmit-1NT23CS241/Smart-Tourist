package com.smarttourism

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class UiState(
    val isLoading: Boolean = false,
    val recommendations: List<Recommendation> = emptyList(),
    val modelInfo: ModelInfo? = null,
    val error: String? = null,
    val feedbackSent: Boolean = false
)

class TourismViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState

    var budgetMin = MutableStateFlow(1000)
    var budgetMax = MutableStateFlow(10000)
    var travelType = MutableStateFlow("nature")
    var sustainabilityPref = MutableStateFlow(7)
    var travelMonth = MutableStateFlow(0)

    var lastSelectedDestination = MutableStateFlow<String?>(null)
    var lastSelectedDestinationType = MutableStateFlow<String?>(null)
    var lastSelectedDestinationSeasons = MutableStateFlow<List<String>>(emptyList())
    var lastSelectedDestinationPermits = MutableStateFlow(false)
    var lastSelectedDestinationId = MutableStateFlow<Int?>(null)      // used to send Explorer feedback to the RL model
    var lastSelectedIdealDays = MutableStateFlow<Int?>(null)          // used to pre-fill nights in Plan My Trip

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    init {
        loadLastDestination()
    }

    private fun getUserId(): String {
        return auth.currentUser?.uid ?: "anonymous"
    }

    private fun loadLastDestination() {
        val userId = getUserId()
        if (userId == "anonymous") return
        db.collection("user_data").document(userId)
            .get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    lastSelectedDestination.value = doc.getString("lastDestination")
                    lastSelectedDestinationType.value = doc.getString("lastDestinationType")
                    lastSelectedDestinationPermits.value = doc.getBoolean("lastDestinationPermits") ?: false
                    lastSelectedDestinationId.value = doc.getLong("lastDestinationId")?.toInt()
                    lastSelectedIdealDays.value = doc.getLong("lastDestinationIdealDays")?.toInt()
                    @Suppress("UNCHECKED_CAST")
                    lastSelectedDestinationSeasons.value =
                        (doc.get("lastDestinationSeasons") as? List<String>) ?: emptyList()
                }
            }
    }

    fun selectDestination(recommendation: Recommendation) {
        lastSelectedDestination.value = recommendation.name
        lastSelectedDestinationType.value = recommendation.type
        lastSelectedDestinationSeasons.value = recommendation.best_seasons ?: emptyList()
        lastSelectedDestinationPermits.value = recommendation.permits_required ?: false
        lastSelectedDestinationId.value = recommendation.id
        lastSelectedIdealDays.value = recommendation.ideal_days?.toInt()

        val userId = getUserId()
        if (userId != "anonymous") {
            db.collection("user_data").document(userId).set(
                mapOf(
                    "lastDestination" to recommendation.name,
                    "lastDestinationType" to recommendation.type,
                    "lastDestinationSeasons" to (recommendation.best_seasons ?: emptyList<String>()),
                    "lastDestinationPermits" to (recommendation.permits_required ?: false),
                    "lastDestinationId" to recommendation.id,
                    "lastDestinationIdealDays" to (recommendation.ideal_days?.toInt() ?: 0)
                )
            )
        }
    }

    fun refreshUserData() {
        lastSelectedDestination.value = null
        lastSelectedDestinationType.value = null
        lastSelectedDestinationSeasons.value = emptyList()
        lastSelectedDestinationPermits.value = false
        lastSelectedDestinationId.value = null
        lastSelectedIdealDays.value = null
        loadLastDestination()
    }

    fun getRecommendations() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val prefs = UserPreferences(
                    budget_min = budgetMin.value,
                    budget_max = budgetMax.value,
                    travel_type = travelType.value,
                    sustainability_pref = sustainabilityPref.value,
                    user_id = getUserId(),
                    travel_month = travelMonth.value
                )
                val response = RetrofitClient.api.getRecommendations(prefs)
                if (response.isSuccessful) {
                    val body = response.body()!!
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        recommendations = body.recommendations,
                        modelInfo = body.model_info
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "Server error: ${response.code()}"
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = "Connection error: ${e.message}"
                )
            }
        }
    }

    fun sendFeedback(destinationId: Int, liked: Boolean) {
        viewModelScope.launch {
            try {
                val fb = FeedbackRequest(
                    user_id = getUserId(),
                    destination_id = destinationId,
                    liked = liked,
                    budget_min = budgetMin.value,
                    budget_max = budgetMax.value,
                    travel_type = travelType.value,
                    sustainability_pref = sustainabilityPref.value
                )
                RetrofitClient.api.sendFeedback(fb)
            } catch (_: Exception) {}
        }
    }
}
