package com.productphotostudio

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private val Ink = Color(0xFF111827)
private val Muted = Color(0xFF667085)
private val Accent = Color(0xFF7657F6)
private val SurfaceSoft = Color(0xFFF5F3FF)
private enum class StudioStyle(val title: String, val subtitle: String, val key: String) {
    CLEAN("Clean Studio", "Bright, minimal product backdrop", "clean"),
    LUXURY("Luxury", "Deep charcoal premium backdrop", "luxury"),
    LIFESTYLE("Lifestyle", "Soft natural green backdrop", "lifestyle")
}
private val httpClient = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS)
    .callTimeout(150, TimeUnit.SECONDS).build()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ProductPhotoStudioScreen() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductPhotoStudioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var style by remember { mutableStateOf(StudioStyle.CLEAN) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Choose a product photo to begin.") }
    var outputBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            outputBitmap = null
            busy = true
            status = "Loading your photo…"
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        val source = ImageDecoder.createSource(context.contentResolver, uri)
                        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            val maxSide = 2400
                            val scale = minOf(1f, maxSide.toFloat() / maxOf(info.size.width, info.size.height))
                            decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                        }
                    }.getOrNull()
                }
                bitmap = loaded
                busy = false
                status = if (loaded != null) "Photo loaded. Choose a style and create your product image." else "Could not open this photo. Please try another image."
            }
        }
    }

    fun saveImage(image: Bitmap) {
        scope.launch {
            busy = true
            status = "Saving high-quality image…"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "ProductStudio_${System.currentTimeMillis()}.jpg")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Product Photo Studio")
                    }
                    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("Gallery could not create an image entry.")
                    val stream = context.contentResolver.openOutputStream(uri) ?: error("Could not open image output.")
                    stream.use { if (!image.compress(Bitmap.CompressFormat.JPEG, 96, it)) error("Image encoding failed.") }
                    uri
                }
            }
            busy = false
            status = result.fold({ "Saved to Pictures / Product Photo Studio." }, { "Save failed: ${it.message ?: "Unknown error"}" })
        }
    }

    fun createScene() {
        val input = bitmap ?: return
        scope.launch {
            busy = true
            status = "Creating your ${style.title} image…"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    check(BuildConfig.API_BASE_URL.startsWith("https://") && !BuildConfig.API_BASE_URL.contains("YOUR_BACKEND")) {
                        "Secure image service is not deployed yet."
                    }
                    val output = ByteArrayOutputStream()
                    check(input.compress(Bitmap.CompressFormat.JPEG, 94, output)) { "Could not prepare photo." }
                    val payload = JSONObject()
                        .put("imageBase64", android.util.Base64.encodeToString(output.toByteArray(), android.util.Base64.NO_WRAP))
                        .put("style", style.key).toString()
                    val request = Request.Builder()
                        .url(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/product-scene")
                        .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()
                    httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            val detail = response.body?.string()?.take(300) ?: "HTTP ${response.code}"
                            error("Image service: $detail")
                        }
                        val bytes = response.body?.bytes() ?: error("Empty image response.")
                        (BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Server returned an unreadable image.")) to (response.header("x-studio-mode") ?: "unknown")
                    }
                }
            }
            busy = false
            result.fold(
                { (image, mode) -> outputBitmap = image; status = if (mode == "solid-color-fallback") "AI scene access is not enabled on your Knockout account; a clean background-color replacement was applied. Save or share it." else "Your ${style.title} AI scene is ready. Save or share it." },
                { status = it.message ?: "Image generation failed." }
            )
        }
    }

    Scaffold(containerColor = Color.White, topBar = {
        TopAppBar(title = {
            Column {
                Text("PRODUCT PHOTO", fontSize = 11.sp, color = Muted, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                Text("Studio", fontSize = 23.sp, color = Ink, fontWeight = FontWeight.ExtraBold)
            }
        }, actions = {
            Surface(color = SurfaceSoft, shape = RoundedCornerShape(30.dp)) {
                Text("PRO", modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp), color = Accent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            Spacer(Modifier.width(16.dp))
        }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White))
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(10.dp))
            Text("Make every product\nlook premium.", fontSize = 29.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Spacer(Modifier.height(8.dp))
            Text("Studio-quality product images, made simple.", fontSize = 14.sp, color = Muted)
            Spacer(Modifier.height(22.dp))
            Box(
                Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFFF4F5F8)).border(1.dp, Color(0xFFE6E8EF), RoundedCornerShape(24.dp))
                    .clickable(enabled = !busy) { picker.launch("image/*") },
                contentAlignment = Alignment.Center
            ) {
                val shown = outputBitmap ?: bitmap
                if (shown != null) {
                    androidx.compose.foundation.Image(shown.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.AddPhotoAlternate, null, tint = Accent, modifier = Modifier.size(42.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Add your product photo", color = Ink, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(5.dp))
                        Text("JPG or PNG • Tap to browse gallery", color = Muted, fontSize = 12.sp)
                    }
                }
                if (busy) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Accent)
            }
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Choose your style", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.weight(1f))
                Text("3 PRESETS", fontSize = 10.sp, color = Muted, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            Spacer(Modifier.height(12.dp))
            StudioStyle.values().forEach { item ->
                val selected = style == item
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 9.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (selected) SurfaceSoft else Color(0xFFF8F9FB))
                        .border(if (selected) 1.5.dp else 1.dp, if (selected) Accent else Color(0xFFEAECF0), RoundedCornerShape(16.dp))
                        .clickable { style = item }.padding(15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(item.subtitle, color = Muted, fontSize = 12.sp)
                    }
                    if (selected) Icon(Icons.Rounded.Check, null, tint = Accent)
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = { createScene() }, enabled = bitmap != null && !busy,
                modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                Icon(Icons.Rounded.AutoAwesome, null); Spacer(Modifier.width(8.dp))
                Text("Create Product Image", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { outputBitmap?.let { saveImage(it) } ?: run { status = "Create Product Image pehle complete karein; original photo generated output nahi hai." } },
                    enabled = outputBitmap != null && !busy,
                    modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Rounded.Download, null); Spacer(Modifier.width(6.dp)); Text("Save HD")
                }
                OutlinedButton(onClick = {
                    val image = outputBitmap
                    if (image == null) {
                        status = "Create Product Image pehle complete karein; original photo generated output nahi hai."
                    } else scope.launch {
                        val uri = withContext(Dispatchers.IO) {
                            runCatching {
                                val values = ContentValues().apply {
                                    put(MediaStore.Images.Media.DISPLAY_NAME, "ProductStudio_Share.jpg")
                                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                                    if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Product Photo Studio")
                                }
                                val target = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                                    ?: error("Could not prepare share image.")
                                val stream = context.contentResolver.openOutputStream(target) ?: error("Could not open share image.")
                                stream.use { if (!image.compress(Bitmap.CompressFormat.JPEG, 95, it)) error("Image encoding failed.") }
                                target
                            }
                        }
                        uri.fold({ target -> context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "image/jpeg"; putExtra(Intent.EXTRA_STREAM, target); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }, "Share product image")) }, { status = it.message ?: "Share failed." })
                    }
                }, enabled = outputBitmap != null && !busy,
                    modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Rounded.IosShare, null); Spacer(Modifier.width(6.dp)); Text("Share")
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(status, color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(28.dp))
            Text("Your product stays the hero.", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("The secure image service changes the background while retaining the source product pixels.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(30.dp))
        }
    }
}
