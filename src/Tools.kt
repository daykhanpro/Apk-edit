package com.beehepbe.apkeditor

import android.graphics.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** PNG, JPG, WEBP suratlaryny aýlamak, aýna we ak-gara */
@Composable
fun ImageTools(s: Session, name: String) {
    val low = name.lowercase()
    if (low.endsWith(".9.png") || low.substringAfterLast('.') !in setOf("png", "jpg", "jpeg", "webp")) return
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun change(op: Int) {
        scope.launch {
            busy = true
            try {
                val bytes = withContext(Dispatchers.IO) {
                    val data = s.open(name).use { it.readBytes() }
                    val src = BitmapFactory.decodeByteArray(data, 0, data.size) ?: error("Surat okalmady")
                    val out = if (op == 2) {
                        Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888).also {
                            val gray = ColorMatrix().apply { setSaturation(0f) }
                            Canvas(it).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(gray) })
                        }
                    } else {
                        val m = Matrix().apply { if (op == 0) postRotate(90f) else postScale(-1f, 1f) }
                        Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
                    }
                    val format = when (low.substringAfterLast('.')) {
                        "png" -> Bitmap.CompressFormat.PNG
                        "webp" -> Bitmap.CompressFormat.WEBP
                        else -> Bitmap.CompressFormat.JPEG
                    }
                    ByteArrayOutputStream().also { out.compress(format, 95, it) }.toByteArray()
                }
                s.saveBytes(name, bytes)
            } catch (e: Throwable) { s.toast("Ýalňyşlyk: ${e.message}") }
            busy = false
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Aýla", "Aýna", "Ak-gara").forEachIndexed { i, t -> OutlinedButton(enabled = !busy, onClick = { change(i) }) { Text(t) } }
    }
}

/** Islendik faýlda berlen salgydan baýtlary çalyşýar (ölçeg üýtgemeýär) */
@Composable
fun HexPatch(s: Session, name: String, onClose: () -> Unit) {
    var at by remember { mutableStateOf("") }
    var hex by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onClose, title = { Text("Bayt üýtget") },
        text = {
            Column {
                OutlinedTextField(at, { at = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Salgy (hex), mysal: 0000A0") })
                OutlinedTextField(hex, { hex = it }, Modifier.fillMaxWidth(), label = { Text("Täze baýtlar: 4F 6B") })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                try {
                    val start = at.trim().toInt(16)
                    val parts = hex.trim().split(Regex("\\s+")).map { require(it.length <= 2); it.toInt(16).also { v -> require(v >= 0) }.toByte() }
                    val data = s.open(name).use { it.readBytes() }
                    require(start >= 0 && start + parts.size <= data.size) { "Salgy faýldan daşda" }
                    parts.forEachIndexed { i, b -> data[start + i] = b }
                    s.saveBytes(name, data)
                    onClose()
                } catch (e: Throwable) { s.toast("Ýalňyş maglumat: ${e.message}") }
            }) { Text("Sakla") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Ýatyr") } })
}
