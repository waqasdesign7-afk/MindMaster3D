package com.waqas.productphotostudio

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.OutputStream

class MainActivity : ComponentActivity() {
    private var onPicked: ((Bitmap?) -> Unit)? = null
    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val bitmap = uri?.let { try {
            if (Build.VERSION.SDK_INT >= 28) {
                val src = android.graphics.ImageDecoder.createSource(contentResolver, it)
                android.graphics.ImageDecoder.decodeBitmap(src) { decoder, _, _ -> decoder.isMutableRequired = false }
            } else {
                @Suppress("DEPRECATION")
                android.graphics.MediaStore.Images.Media.getBitmap(contentResolver, it)
            }
        } catch (_: Exception) { null } }
        onPicked?.invoke(bitmap)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var photo by remember { mutableStateOf<Bitmap?>(null) }
            var bg by remember { mutableIntStateOf(Color.WHITE) }
            var category by remember { mutableStateOf("Auto / General") }
            var style by remember { mutableStateOf("Clean Studio") }
            var busy by remember { mutableStateOf(false) }
            val colors = listOf(Color.WHITE, Color.BLACK, Color.rgb(242,242,238), Color.rgb(225,239,247), Color.rgb(245,229,210), Color.rgb(31,39,56))
            MaterialTheme(colorScheme = darkColorScheme(
                primary = androidx.compose.ui.graphics.Color(0xFF65D8D0),
                background = androidx.compose.ui.graphics.Color(0xFF10151D),
                surface = androidx.compose.ui.graphics.Color(0xFF1A2330)
            )) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("PRODUCT PHOTO STUDIO", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                    Text("Create clean product visuals", color = MaterialTheme.colorScheme.onBackground)
                    Box(Modifier.fillMaxWidth().height(310.dp).background(androidx.compose.ui.graphics.Color(bg), RoundedCornerShape(18.dp)).border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha=.35f), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                        if (photo != null) Image(photo!!.asImageBitmap(), contentDescription = "Product photo preview", modifier = Modifier.fillMaxSize().padding(12.dp))
                        else Text("Choose a product photo to begin", color = androidx.compose.ui.graphics.Color.DarkGray)
                    }
                    Button(onClick = { onPicked = { photo = it }; picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text(if (photo == null) "Choose Product Photo" else "Change Photo") }
                    Text("1. Product category", fontWeight = FontWeight.Bold)
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(category) }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            listOf("Auto / General","Fashion & Clothing","Shoes","Watch & Jewellery","Perfume & Beauty","Food & Beverage","Electronics","Home & Decor").forEach { item ->
                                DropdownMenuItem(text = { Text(item) }, onClick = { category = item; expanded = false })
                            }
                        }
                    }
                    Text("2. Background style", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Clean Studio","Luxury","Lifestyle").forEach { item ->
                            FilterChip(selected = style == item, onClick = { style = item }, label = { Text(item) })
                        }
                    }
                    Text("3. Background colour", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        colors.forEach { c ->
                            Box(Modifier.size(38.dp).background(androidx.compose.ui.graphics.Color(c), CircleShape).border(if (bg == c) 3.dp else 1.dp, if (bg == c) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha=.3f), CircleShape).clickable { bg = c })
                        }
                    }
                    Text("Selected: $style • $category", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = {
                        val image = photo
                        if (image == null) { Toast.makeText(this@MainActivity, "Pehle product photo select karein", Toast.LENGTH_SHORT).show() }
                        else {
                            val output = renderImage(image, bg)
                            val uri = saveImage(output)
                            if (uri != null) {
                                Toast.makeText(this@MainActivity, "Image Gallery mein save ho gayi", Toast.LENGTH_SHORT).show()
                            } else Toast.makeText(this@MainActivity, "Save nahi ho saka. Dobara try karein.", Toast.LENGTH_LONG).show()
                        }
                    }, enabled = photo != null, modifier = Modifier.fillMaxWidth()) { Text("Save High-Quality Image") }
                    OutlinedButton(onClick = {
                        val image = photo
                        if (image == null) Toast.makeText(this@MainActivity, "Pehle photo select karein", Toast.LENGTH_SHORT).show()
                        else {
                            val uri = saveImage(renderImage(image, bg))
                            if (uri != null) {
                                val send = Intent(Intent.ACTION_SEND).apply { type = "image/jpeg"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                                startActivity(Intent.createChooser(send, "Share product photo"))
                            } else Toast.makeText(this@MainActivity, "Share ke liye image save nahi ho saki", Toast.LENGTH_LONG).show()
                        }
                    }, enabled = photo != null, modifier = Modifier.fillMaxWidth()) { Text("Save & Share") }
                    HorizontalDivider()
                    Text("AI background removal and generated scenes need a connected AI service. They are not active in this build; this editor currently applies a studio canvas behind the full photo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha=.7f))
                    Text("Version 0.2.0 • Local editing and export", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    private fun renderImage(source: Bitmap, background: Int): Bitmap {
        val w = 1600; val h = 1600
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(background)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val scale = minOf((w * .88f) / source.width, (h * .88f) / source.height)
        val dw = source.width * scale; val dh = source.height * scale
        val rect = RectF((w-dw)/2f, (h-dh)/2f, (w+dw)/2f, (h+dh)/2f)
        canvas.drawBitmap(source, null, rect, paint)
        return out
    }

    private fun saveImage(bitmap: Bitmap): Uri? {
        val name = "ProductStudio_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ProductPhotoStudio")
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            uri
        } catch (_: Exception) { contentResolver.delete(uri, null, null); null }
    }
}
