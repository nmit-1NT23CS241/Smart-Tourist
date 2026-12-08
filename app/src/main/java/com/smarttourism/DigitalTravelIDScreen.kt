package com.smarttourism

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class TravelDocument(
    val id: String = "",
    val category: String = "",
    val base64Image: String = "",
    val uploadedAt: Long = System.currentTimeMillis(),
    val userId: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DigitalTravelIDScreen(navController: NavController) {
    val context = LocalContext.current
    val db = FirebaseFirestore.getInstance()
    val auth = FirebaseAuth.getInstance()
    val userId = auth.currentUser?.uid ?: "anonymous"

    // ── Block screenshots on this screen only ────────────────────────────────
    DisposableEffect(Unit) {
        val window = (context as Activity).window
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        onDispose {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    val categories = listOf("Passport", "Tickets", "Hotel", "Insurance", "Other")
    var selectedCategory by remember { mutableStateOf("Passport") }
    var documents by remember { mutableStateOf<List<TravelDocument>>(emptyList()) }
    var isUploading by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf<TravelDocument?>(null) }

    // ── PIN + Token state ─────────────────────────────────────────────────────
    var currentPin by remember { mutableStateOf("----") }
    var currentToken by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }
    var expiresIn by remember { mutableStateOf(0) }

    // ── Generate PIN + Token on screen open ───────────────────────────────────
    LaunchedEffect(Unit) {
        isGenerating = true
        generateAccess(userId) { pin, token ->
            currentPin = pin
            currentToken = token
            expiresIn = 60
            isGenerating = false
        }
    }

    // ── Countdown timer ───────────────────────────────────────────────────────
    LaunchedEffect(currentToken) {
        if (currentToken.isEmpty()) return@LaunchedEffect
        expiresIn = 60
        while (expiresIn > 0) {
            kotlinx.coroutines.delay(1000)
            expiresIn--
        }
        currentPin = "----"
        currentToken = ""
    }

    // ── Listen for documents ──────────────────────────────────────────────────
    LaunchedEffect(Unit) {
        db.collection("travel_documents")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    documents = snapshot.documents.mapNotNull { doc ->
                        doc.toObject(TravelDocument::class.java)?.copy(id = doc.id)
                    }.sortedByDescending { it.uploadedAt }
                }
            }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            isUploading = true
            val base64 = uriToBase64(context, it)
            if (base64 != null) {
                val doc = hashMapOf(
                    "category" to selectedCategory,
                    "base64Image" to base64,
                    "uploadedAt" to System.currentTimeMillis(),
                    "userId" to userId
                )
                db.collection("travel_documents").add(doc)
                    .addOnCompleteListener { task ->
                        isUploading = false
                        if (!task.isSuccessful) {
                            Toast.makeText(
                                context,
                                tr("Upload failed:") + " " + (task.exception?.message ?: ""),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
            } else {
                isUploading = false
                Toast.makeText(context, tr("Could not read this image. Try another one."), Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ── QR with token embedded ────────────────────────────────────────────────
    val qrUrl = "https://smart-tourist-8hwp.onrender.com/documents/$userId?token=$currentToken"
    val qrBitmap = remember(currentToken) {
        if (currentToken.isEmpty()) return@remember null
        try {
            val writer = com.google.zxing.qrcode.QRCodeWriter()
            val bitMatrix = writer.encode(qrUrl, com.google.zxing.BarcodeFormat.QR_CODE, 512, 512)
            val width = bitMatrix.width; val height = bitMatrix.height
            val bmp = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.RGB_565)
            for (x in 0 until width) for (y in 0 until height)
                bmp.setPixel(x, y, if (bitMatrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            bmp.asImageBitmap()
        } catch (e: Exception) { null }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Digital Travel ID"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1A1A2E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF5F5F5))
                .padding(padding)
                .padding(16.dp)
        ) {

            // ── QR + PIN Card ─────────────────────────────────────────────────
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(3.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(tr("Your Travel ID QR Code"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF1A1A2E))
                    Text(tr("Scan QR + enter PIN shown below to verify"), fontSize = 12.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(12.dp))

                    // QR
                    when {
                        isGenerating -> {
                            Box(
                                modifier = Modifier.size(180.dp).background(Color(0xFFEEEEEE), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color(0xFF1A1A2E), modifier = Modifier.size(32.dp), strokeWidth = 2.dp)
                            }
                        }
                        currentToken.isEmpty() -> {
                            Box(
                                modifier = Modifier.size(180.dp).background(Color(0xFFEEEEEE), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("⏱️", fontSize = 32.sp)
                                    Text(tr("QR Expired"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE53935))
                                    Text(tr("Tap refresh below"), fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                        }
                        qrBitmap != null -> {
                            Image(bitmap = qrBitmap, contentDescription = "QR Code", modifier = Modifier.size(180.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // PIN section
                    Text(
                        tr("Share this PIN with the person you're showing documents to"),
                        fontSize = 11.sp, color = Color.Gray, textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        currentPin.forEach { digit ->
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .background(
                                        if (digit == '-') Color(0xFFEEEEEE) else Color(0xFF1A1A2E),
                                        RoundedCornerShape(8.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = digit.toString(),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (digit == '-') Color.Gray else Color.White
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (currentToken.isNotEmpty()) {
                        Text(
                            "⏱️ " + tr("Expires in {0}s · Single use only", expiresIn),
                            fontSize = 11.sp,
                            color = if (expiresIn <= 30) Color(0xFFE53935) else Color(0xFF2E7D6E)
                        )
                    } else if (!isGenerating) {
                        Text(tr("PIN & QR expired — tap refresh"), fontSize = 11.sp, color = Color(0xFFE53935))
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            isGenerating = true
                            currentPin = "----"
                            currentToken = ""
                            generateAccess(userId) { pin, token ->
                                currentPin = pin
                                currentToken = token
                                expiresIn = 60
                                isGenerating = false
                            }
                        },
                        enabled = !isGenerating,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF1A1A2E))
                    ) {
                        if (isGenerating) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF1A1A2E))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Generating..."), fontSize = 13.sp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Get New PIN & QR"), fontSize = 13.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("ST-${userId.take(8).uppercase()}", fontSize = 13.sp, color = Color.Gray)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Category selector ─────────────────────────────────────────────
            Text(tr("Select Category"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.Gray)
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories.size) { index ->
                    val cat = categories[index]
                    val selected = cat == selectedCategory
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) Color(0xFF1A1A2E) else Color.White,
                        shadowElevation = if (selected) 4.dp else 1.dp,
                        modifier = Modifier.clickable { selectedCategory = cat }
                    ) {
                        Text(
                            text = tr(cat),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            color = if (selected) Color.White else Color(0xFF1A1A2E),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Upload button ─────────────────────────────────────────────────
            Button(
                onClick = { imagePickerLauncher.launch("image/*") },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16213E)),
                shape = RoundedCornerShape(12.dp),
                enabled = !isUploading
            ) {
                if (isUploading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(tr("Uploading..."))
                } else {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(tr("Upload {0} Document", tr(selectedCategory)))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val filtered = documents.filter { it.category == selectedCategory }
            Text(tr("{0} Documents ({1})", tr(selectedCategory), filtered.size), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Color(0xFF1A1A2E))
            Spacer(modifier = Modifier.height(8.dp))

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                    Text(tr("No {0} documents uploaded yet", tr(selectedCategory)), color = Color.Gray, fontSize = 13.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered) { doc ->
                        DocumentCard(doc = doc, onDelete = { showDeleteDialog = doc })
                    }
                }
            }
        }
    }

    showDeleteDialog?.let { doc ->
        AlertDialog(
            onDismissRequest = { showDeleteDialog = null },
            title = { Text(tr("Delete Document")) },
            text = { Text(tr("Are you sure you want to delete this {0} document?", tr(doc.category))) },
            confirmButton = {
                TextButton(onClick = {
                    db.collection("travel_documents").document(doc.id).delete()
                    showDeleteDialog = null
                }) { Text(tr("Delete"), color = Color.Red) }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = null }) { Text(tr("Cancel")) } }
        )
    }
}

// ── Calls backend to generate PIN + Token ─────────────────────────────────────
// Long timeouts because the free Render server can take ~60 s to wake up.
private val accessClient = okhttp3.OkHttpClient.Builder()
    .connectTimeout(60, TimeUnit.SECONDS)
    .readTimeout(90, TimeUnit.SECONDS)
    .build()

fun generateAccess(userId: String, onResult: (pin: String, token: String) -> Unit) {
    val request = okhttp3.Request.Builder()
        .url("https://smart-tourist-8hwp.onrender.com/documents/generate-access/$userId")
        .post(ByteArray(0).toRequestBody())
        .build()

    Thread {
        val result: Pair<String, String> = try {
            accessClient.newCall(request).execute().use { response ->
                val body = response.body?.string()
                if (response.isSuccessful && body != null) {
                    val json = org.json.JSONObject(body)
                    Pair(json.getString("pin"), json.getString("token"))
                } else {
                    Pair("----", "")
                }
            }
        } catch (e: Exception) {
            Pair("----", "")
        }
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            onResult(result.first, result.second)
        }
    }.start()
}

@Composable
fun DocumentCard(doc: TravelDocument, onDelete: () -> Unit) {
    val bitmap = remember(doc.base64Image) {
        try {
            val bytes = Base64.decode(doc.base64Image, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (e: Exception) { null }
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth().height(160.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (bitmap != null) {
                Image(bitmap = bitmap, contentDescription = doc.category, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFFE0E0E0)), contentAlignment = Alignment.Center) {
                    Text(tr("Image Error"), fontSize = 12.sp, color = Color.Gray)
                }
            }
            Surface(color = Color(0xCC1A1A2E), shape = RoundedCornerShape(bottomEnd = 12.dp), modifier = Modifier.align(Alignment.TopStart)) {
                Text(tr(doc.category), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onDelete, modifier = Modifier.align(Alignment.TopEnd).size(36.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.White)
            }
        }
    }
}

// Phone photos are 3–10 MB, but one Firestore document can hold max 1 MB.
// So the picked image is shrunk (max 1280 px) and saved as JPEG before upload.
fun uriToBase64(context: Context, uri: Uri): String? {
    return try {
        // 1) Read only the image size
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        // 2) Load a smaller copy of the image
        val maxSide = 1280
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSide || bounds.outHeight / (sample * 2) >= maxSide) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null

        // 3) Scale to max 1280 px and compress
        val scale = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
        val bitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt(),
                (decoded.height * scale).toInt(),
                true
            )
        } else {
            decoded
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 75, out)
        Base64.encodeToString(out.toByteArray(), Base64.DEFAULT)
    } catch (e: Exception) {
        null
    }
}
