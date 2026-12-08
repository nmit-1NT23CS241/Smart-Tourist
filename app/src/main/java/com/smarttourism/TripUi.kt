package com.smarttourism

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Small building blocks shared by Attractions Explorer and Plan My Trip.

val TripInk = Color(0xFF1A1A2E)
val TripMuted = Color(0xFF6B6B80)
val TripBackground = Color(0xFFF5F5F0)
val TripTeal = Color(0xFF2E7D6E)

/** Colourful header with a back button (immersive top of the screen). */
@Composable
fun HeroHeader(
    title: String,
    colors: List<Color>,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(colors))
    ) {
        Column(modifier = Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"), tint = Color.White)
                }
                Text(
                    title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    modifier = Modifier.weight(1f)
                )
                trailing()
            }
            Column(modifier = Modifier.padding(start = 12.dp)) {
                content()
            }
        }
    }
}

/** Small rounded label, e.g. "🌱 Eco" or "💸 Cheapest". */
@Composable
fun TagPill(
    text: String,
    background: Color = Color(0xFFF0F0F0),
    textColor: Color = TripInk,
    modifier: Modifier = Modifier
) {
    Text(
        text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = textColor,
        maxLines = 1,
        modifier = modifier
            .background(background, RoundedCornerShape(20.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    )
}

/** Translucent chip used on coloured headers. */
@Composable
fun HeaderChip(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = modifier
            .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        color = TripInk,
        modifier = modifier.padding(top = 4.dp, bottom = 2.dp)
    )
}

/** "– 2 +" control (min 48dp touch targets for accessibility). */
@Composable
fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = TripInk, modifier = Modifier.weight(1f))
        OutlinedButton(
            onClick = { if (value > min) onChange(value - 1) },
            enabled = value > min,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(44.dp)
        ) { Text("–", fontSize = 18.sp) }
        Text(
            value.toString(),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(40.dp)
        )
        OutlinedButton(
            onClick = { if (value < max) onChange(value + 1) },
            enabled = value < max,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(44.dp)
        ) { Text("+", fontSize = 18.sp) }
    }
}

/** Opens a website / Google Maps. Never crashes if no browser is installed. */
@Composable
fun LinkButton(text: String, url: String, modifier: Modifier = Modifier, filled: Boolean = false, color: Color = TripTeal) {
    val uriHandler = LocalUriHandler.current
    val open = {
        try {
            uriHandler.openUri(url)
        } catch (e: Exception) {
            // no browser available: ignore
        }
    }
    if (filled) {
        Button(
            onClick = { open() },
            colors = ButtonDefaults.buttonColors(containerColor = color),
            shape = RoundedCornerShape(10.dp),
            modifier = modifier
        ) { Text(text, fontSize = 13.sp) }
    } else {
        OutlinedButton(
            onClick = { open() },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
            shape = RoundedCornerShape(10.dp),
            modifier = modifier
        ) { Text(text, fontSize = 13.sp) }
    }
}

/** Ring chart for the budget. */
@Composable
fun DonutChart(parts: List<Pair<Float, Color>>, modifier: Modifier = Modifier, thickness: Dp = 22.dp) {
    val total = parts.sumOf { it.first.toDouble() }.toFloat()
    Canvas(modifier = modifier) {
        val stroke = thickness.toPx()
        val diameter = size.minDimension - stroke
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        if (total <= 0f) {
            drawArc(Color(0xFFE0E0E0), 0f, 360f, false, topLeft, Size(diameter, diameter), style = Stroke(stroke))
            return@Canvas
        }
        var start = -90f
        parts.forEach { (value, color) ->
            val sweep = value / total * 360f
            if (sweep > 0f) {
                drawArc(color, start, sweep, false, topLeft, Size(diameter, diameter), style = Stroke(stroke))
            }
            start += sweep
        }
    }
}

/** Horizontal bar (0..1). */
@Composable
fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFFECECEC))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(color)
        )
    }
}

@Composable
fun EmptyState(
    emoji: String,
    title: String,
    message: String,
    buttonText: String? = null,
    onButton: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(emoji, fontSize = 52.sp)
        Spacer(modifier = Modifier.height(12.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TripInk, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(6.dp))
        Text(message, fontSize = 14.sp, color = TripMuted, textAlign = TextAlign.Center, lineHeight = 20.sp)
        if (buttonText != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onButton,
                colors = ButtonDefaults.buttonColors(containerColor = TripTeal),
                shape = RoundedCornerShape(12.dp)
            ) { Text(buttonText) }
        }
    }
}

@Composable
fun LoadingState(message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = TripTeal)
        Spacer(modifier = Modifier.height(14.dp))
        Text(message, color = TripMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(6.dp))
        Text(tr("This takes about 10–20 seconds the first time."), color = TripMuted, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

/** Light info line with an emoji in front. */
@Composable
fun InfoLine(emoji: String, text: String, color: Color = Color(0xFF444455)) {
    if (text.isBlank()) return
    Row(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(emoji, fontSize = 13.sp, modifier = Modifier.width(24.dp))
        Text(text, fontSize = 13.sp, color = color, lineHeight = 18.sp)
    }
}

/** Selectable chip used for filters and options. */
@Composable
fun ChoiceChip(text: String, selected: Boolean, color: Color = TripTeal, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) Color.White else TripInk,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) color else Color.White)
            .border(1.dp, if (selected) color else Color(0xFFDADADA), RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

/** Round "stamp" for the Explorer Passport. */
@Composable
fun PassportStamp(entry: PassportEntry, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .border(3.dp, color, CircleShape)
                .padding(5.dp)
                .background(color.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(entry.emoji, fontSize = 28.sp)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            entry.name,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = TripInk,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 14.sp
        )
        Text(
            tr(shortPlaceName(entry.destination)),
            fontSize = 10.sp,
            color = TripMuted,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
