package com.smarttourism

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth

@Composable
fun LoginScreen(
    viewModel: TourismViewModel,
    onLoginSuccess: () -> Unit,
    onOpenChat: () -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val auth = FirebaseAuth.getInstance()

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshUserData()
        onLoginSuccess()
    }

    fun validateInputs(): Boolean {
        if (email.isBlank() || password.isBlank()) {
            loginError = tr("Please enter email and password")
            return false
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            loginError = tr("Please enter a valid email address")
            return false
        }
        if (password.length < 6) {
            loginError = tr("Password must be at least 6 characters")
            return false
        }
        return true
    }

    fun signIn() {
        focusManager.clearFocus() // hides the keyboard
        if (!validateInputs()) return
        isLoading = true
        auth.signInWithEmailAndPassword(email.trim(), password)
            .addOnSuccessListener {
                isLoading = false
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            .addOnFailureListener { e ->
                isLoading = false
                val msg = e.message ?: ""
                loginError = when {
                    msg.contains("no user record", ignoreCase = true) -> tr("No account found. Please create an account first.")
                    msg.contains("password is invalid", ignoreCase = true) -> tr("Incorrect password.")
                    msg.contains("credential is incorrect", ignoreCase = true) -> tr("Wrong email or password. New here? Tap Create Account.")
                    msg.contains("badly formatted", ignoreCase = true) -> tr("Invalid email format.")
                    msg.contains("network", ignoreCase = true) -> tr("No internet connection. Please try again.")
                    else -> tr("Sign in failed:") + " " + msg
                }
            }
    }

    fun createAccount() {
        focusManager.clearFocus() // hides the keyboard
        if (!validateInputs()) return
        isLoading = true
        auth.createUserWithEmailAndPassword(email.trim(), password)
            .addOnSuccessListener {
                isLoading = false
                Toast.makeText(context, tr("Account created successfully!"), Toast.LENGTH_SHORT).show()
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            .addOnFailureListener { e ->
                isLoading = false
                val msg = e.message ?: ""
                loginError = when {
                    msg.contains("already in use", ignoreCase = true) -> tr("Email already registered. Please sign in.")
                    msg.contains("badly formatted", ignoreCase = true) -> tr("Invalid email format.")
                    msg.contains("network", ignoreCase = true) -> tr("No internet connection. Please try again.")
                    else -> tr("Account creation failed:") + " " + msg
                }
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8F5EF))
            .verticalScroll(rememberScrollState())
            .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(30.dp))

        Text(text = tr("Welcome Back"), fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = tr("Sign in to continue your journey"), color = Color.Gray)
        Spacer(modifier = Modifier.height(30.dp))

        OutlinedTextField(
            value = email,
            onValueChange = { email = it; loginError = "" },
            label = { Text(tr("Email")) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = loginError.isNotEmpty()
        )
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it; loginError = "" },
            label = { Text(tr("Password (min 6 characters)")) },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = null
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = loginError.isNotEmpty()
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (loginError.isNotEmpty()) {
            Text(text = loginError, color = Color.Red, fontSize = 13.sp)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = { signIn() },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D6E)),
            shape = MaterialTheme.shapes.medium,
            enabled = !isLoading
        ) {
            if (isLoading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(tr("Sign In"))
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = { createAccount() },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        ) {
            Text(tr("Create Account"))
        }

        Spacer(modifier = Modifier.height(30.dp))

        Text(text = tr("Language Preference"), fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = tr("The whole app will switch to this language"),
            fontSize = 12.sp,
            color = Color.Gray
        )
        Spacer(modifier = Modifier.height(10.dp))

        // Picking a language here changes every screen of the app (see Language.kt)
        LanguageDropdownField()

        Spacer(modifier = Modifier.height(30.dp))

        // Need Help? → opens the SafarAI Assistant chatbot
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenChat() },
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = tr("Need Help?"), fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = "💬 " + tr("Chat with SafarAI Assistant"))
                }
                Text("›", fontSize = 28.sp, color = Color(0xFF2E7D6E))
            }
        }

        Spacer(modifier = Modifier.height(40.dp))
    }
}
