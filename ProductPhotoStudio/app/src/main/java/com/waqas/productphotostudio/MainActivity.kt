package com.waqas.productphotostudio

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private var onImagePicked: ((Bitmap?) -> Unit)? = null
    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val bitmap = uri?.let {
            try {
                val source = ImageDecoder.createSource(contentResolver, it)
                ImageDecoder.decodeBitmap(source)
            } catch (_: Exception) { null }
        }
        onImagePicked?.invoke(bitmap)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var selected by remember { mutableStateOf<Bitmap?>(null) }
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Text("Product Photo Studio", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Make your product photos store-ready")
                        Box(
                            Modifier.fillMaxWidth().weight(1f).background(
                                MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp)
                            ).padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected != null) {
                                Image(selected!!.asImageBitmap(), contentDescription = "Selected product photo", modifier = Modifier.fillMaxSize())
                            } else {
                                Text("Your product photo will appear here")
                            }
                        }
                        Button(
                            onClick = {
                                onImagePicked = { selected = it }
                                imagePicker.launch("image/*")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Choose Product Photo") }
                        Text("Test version 0.1.0", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
