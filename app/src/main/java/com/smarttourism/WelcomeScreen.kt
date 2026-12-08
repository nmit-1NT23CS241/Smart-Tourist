package com.smarttourism

import android.annotation.SuppressLint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@SuppressLint("DiscouragedApi")
@Composable
fun WelcomeScreen(
    onContinue: () -> Unit
) {
    val context = LocalContext.current

    // Shows your logo if the file res/drawable/safarai_logo (.png/.jpg/.xml) exists.
    // If the logo file is missing, a built-in compass logo is shown instead (no crash, no build error).
    val logoId = remember {
        context.resources.getIdentifier("safarai_logo", "drawable", context.packageName)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8F5EF))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (logoId != 0) {
                Image(
                    painter = painterResource(id = logoId),
                    contentDescription = "SafarAI Logo",
                    modifier = Modifier
                        .size(400.dp)
                        .weight(1f, fill = false) // shrinks on small phones so the button stays visible
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(160.dp)
                        .background(Color(0xFF2E7D6E), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🧭", fontSize = 80.sp)
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = tr("Welcome to SafarAI"),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1A1A2E),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = tr("Turning Trips Into Experiences"),
                fontSize = 18.sp,
                color = Color(0xFF2E7D6E),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "🌍 " + tr("Discover destinations") + "\n" +
                    "✈️ " + tr("Plan smarter trips") + "\n" +
                    "🧳 " + tr("Get packing assistance") + "\n" +
                    "📍 " + tr("Travel with confidence"),
                fontSize = 16.sp,
                color = Color.DarkGray
            )
            Spacer(modifier = Modifier.height(40.dp))
            Button(
                onClick = onContinue,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2E7D6E)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text(
                    text = tr("Start Exploring"),
                    fontSize = 18.sp
                )
            }
        }

        // Language picker in the top corner
        LanguageChip(
            contentColor = Color(0xFF2E7D6E),
            containerColor = Color(0xFF2E7D6E).copy(alpha = 0.10f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        )
    }
}
