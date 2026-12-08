package com.smarttourism

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Loads the language the user picked last time (and its saved translations)
        LanguageManager.init(applicationContext)

        setContent {
            MaterialTheme {
                val language = LanguageManager.current.value

                // Urdu and Arabic are read right-to-left
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (language.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    // Outer box = dark strip behind the phone's status bar / navigation bar
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF1A1A2E))
                            .safeDrawingPadding()
                    ) {
                        // Inner box = app background (keeps screens from going under the status bar)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFFF5F5F0))
                        ) {
                            val navController = rememberNavController()
                            val viewModel: TourismViewModel = viewModel()
                            val tripViewModel: TripViewModel = viewModel()   // Attractions Explorer + Plan My Trip

                            NavHost(navController = navController, startDestination = "welcome") {
                                composable("welcome") {
                                    WelcomeScreen(
                                        onContinue = { navController.navigate("login") }
                                    )
                                }
                                composable("login") {
                                    LoginScreen(
                                        viewModel = viewModel,
                                        onLoginSuccess = {
                                            navController.navigate("home") {
                                                popUpTo("welcome") { inclusive = true }
                                            }
                                        },
                                        onOpenChat = { navController.navigate("chat") }
                                    )
                                }
                                composable("home") {
                                    HomeScreen(
                                        viewModel = viewModel,
                                        onNavigate = { route -> navController.navigate(route) }
                                    )
                                }
                                composable("preferences") {
                                    PreferencesScreen(
                                        viewModel = viewModel,
                                        onNavigateToRecommendations = {
                                            navController.navigate("recommendations")
                                        }
                                    )
                                }
                                composable("recommendations") {
                                    RecommendationsScreen(
                                        viewModel = viewModel,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable("travel_preparation") {
                                    TravelPreparationScreen(
                                        viewModel = viewModel,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable("destination_guide") {
                                    DestinationGuideScreen(
                                        viewModel = viewModel,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable("attractions") {
                                    AttractionsExplorerScreen(
                                        viewModel = viewModel,
                                        trip = tripViewModel,
                                        onBack = { navController.popBackStack() },
                                        onNavigate = { route -> navController.navigate(route) }
                                    )
                                }
                                composable("digital_id") {
                                    DigitalTravelIDScreen(navController = navController)
                                }
                                composable("plan_trip") {
                                    PlanMyTripScreen(
                                        viewModel = viewModel,
                                        trip = tripViewModel,
                                        onBack = { navController.popBackStack() },
                                        onNavigate = { route -> navController.navigate(route) }
                                    )
                                }
                                composable("chat") {
                                    ChatScreen(
                                        viewModel = viewModel,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }

                            // "Translating…" message at the bottom while a new language loads
                            TranslationStatusPill(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
