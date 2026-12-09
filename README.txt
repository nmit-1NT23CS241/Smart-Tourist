SafarAI (SmartTourism) - complete Android Studio project
========================================================

BEFORE YOU OPEN IT (2 files only you have)
1. google-services.json  (REQUIRED)
   Copy it from your old project:  SmartTourism\app\google-services.json
   into this project's               app\  folder (next to app\build.gradle.kts).
   Or download it: Firebase console > Project settings > Your apps > com.smarttourism.
2. safarai_logo.png  (optional)
   Copy it from your old project's  app\src\main\res\drawable\
   into this project's              app\src\main\res\drawable\
   Without it, the Welcome screen shows a compass instead..

OPEN AND RUN
1. Android Studio > File > Open > choose this "SmartTourism" folder > OK.
2. Wait for "Gradle sync" to finish (first time 5-10 min: it downloads Gradle and libraries).
   - If it asks to install "Android SDK Platform 35", click Install.
   - If it offers to upgrade the Android Gradle Plugin, you can skip it.
3. Pick your phone/emulator and press Run.

WHAT IS WHERE  (app/src/main/java/com/smarttourism/)
  MainActivity.kt              App start + navigation between all screens
  WelcomeScreen.kt             Welcome page (logo, Start Exploring, language chip)
  LoginScreen.kt               Firebase email login, language picker, "Need Help?" chatbot link
  HomeScreen.kt                6 feature cards, language chip, chatbot button
  PreferencesScreen.kt         Budget, travel style, month, eco slider
  RecommendationsScreen.kt     RL recommendations from the server, Love it / Not for me
  TravelPreparationScreen.kt   Packing list, checklist, documents
  DestinationGuideScreen.kt    AI guide: culture, language, safety, best time, food
  AttractionsExplorerScreen.kt Must-see / popular / hidden gems, My Day route, Passport
  PlanMyTripScreen.kt          Transport compare, local transport, stays, budget, itinerary, tips
  DigitalTravelIDScreen.kt     Travel documents with QR code + PIN
  ChatScreen.kt                SafarAI Assistant (AI chatbot)
  ComingSoonScreen.kt          Placeholder screen (not used any more)
  TourismViewModel.kt          Preferences, recommendations, selected destination
  TripViewModel.kt             Data for Explorer + Plan My Trip (AI, weather, GPS, Firestore)
  TripModels.kt                Calculations: day planner, distances, transport costs, CO2, budget
  TripUi.kt                    Shared UI pieces (headers, chips, donut chart, buttons)
  Language.kt                  25 app languages (AI translation, saved on the phone)
  GroqAi.kt                    Groq AI connection (used by guide, chatbot, translation)
  Models.kt / ApiService.kt / RetrofitClient.kt   Connection to the FastAPI server on Render

SERVER
  The recommendations (RL model + datasets) run on https://smart-tourist-8hwp.onrender.com
  That Python code is not part of this Android project..

NOTE
  The Groq API key lives in local.properties as  GROQ_API_KEY=gsk_...
  local.properties is git-ignored, so the key never goes to GitHub. After cloning,
  add that line yourself (new keys: https://console.groq.com/keys)..
