package com.beehepbe.apkeditor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

sealed interface Content {
    data object Loading : Content
    data object Deleted : Content
    data object Audio : Content
    data class Text(val value: String) : Content
    data class Xml(val value: String) : Content
    data class Hex(val value: String, val note: String?) : Content
    class Img(val bitmap: Bitmap, val w: Int, val h: Int) : Content
}

private const val TEXT_LIMIT = 500_000

private fun hexOf(bytes: ByteArray) = Content.Hex(
    hexDump(bytes.copyOf(minOf(bytes.size, 4096))),
    if (bytes.size > 4096) "Diňe ilkinji 4 KB görkezilýär" else null
)

private fun decodeStrict(bytes: ByteArray): String? = try {
    Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes)).toString()
} catch (e: CharacterCodingException) {
    null
}

suspend fun loadContent(s: Session, name: String, size: Long): Content = withContext(Dispatchers.IO) {
    val ext = name.substringAfterLast('.', "").lowercase()
    try {
        when {
            ext in audioTypes -> Content.Audio
            ext in imageTypes && size < 30_000_000 -> {
                val bytes = s.open(name).use { it.readUpTo(30_000_000) }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                if (bmp != null) Content.Img(bmp, bounds.outWidth, bounds.outHeight) else hexOf(bytes)
            }
            size > TEXT_LIMIT -> {
                val head = s.open(name).use { it.readUpTo(4096) }
                Content.Hex(hexDump(head), "Uly faýl: diňe ilkinji 4 KB görkezilýär")
            }
            else -> {
                val bytes = s.open(name).use { it.readUpTo(TEXT_LIMIT) }
                val n = minOf(bytes.size, 8000)
                val noNul = (0 until n).none { bytes[it] == 0.toByte() }
                when {
                    isBinaryXml(bytes) -> try { Content.Xml(decodeAxml(bytes)) } catch (e: Exception) { hexOf(bytes) }
                    noNul -> decodeStrict(bytes)?.let { Content.Text(it) } ?: hexOf(bytes)
                    else -> hexOf(bytes)
                }
            }
        }
    } catch (e: Exception) {
        Content.Hex("", "Okap bolmady: ${e.message}")
    }
}

@Composable
private fun RowScope.ActionItem(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Column(
        Modifier
            .weight(1f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = tint)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

@Composable
private fun CodeViewer(text: String, note: String?) {
    Column(Modifier.fillMaxSize()) {
        if (note != null) {
            Text(
                note,
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
        SelectionContainer(Modifier.weight(1f)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(text, style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp))
            }
        }
    }
}

@Composable
fun FileViewer(s: Session, name: String, onRenamed: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val row = s.rows.firstOrNull { it.name == name }
    LaunchedEffect(row == null) { if (row == null) onClose() }
    val deleted = row?.status == Status.DELETED
    val size = row?.size ?: 0L
    val file = s.mods[name]

    var content by remember(name, file, deleted) { mutableStateOf<Content>(Content.Loading) }
    LaunchedEffect(name, file, deleted) {
        content = if (deleted) Content.Deleted else loadContent(s, name, size)
    }

    val original = (content as? Content.Text)?.value
    var text by remember(original) { mutableStateOf(original ?: "") }
    val dirty = original != null && text != original
    var confirmDiscard by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var renameText by remember(name) { mutableStateOf(name) }
    var showFind by remember { mutableStateOf(false) }
    var find by remember { mutableStateOf("") }
    var replaceWith by remember { mutableStateOf("") }

    val export = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) s.export(uri, name)
    }
    val replace = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) s.replaceWith(name, uri)
    }

    // Audio
    val player = remember { MediaPlayer() }
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { try { player.release() } catch (e: Exception) { } } }

    fun close() { if (dirty) confirmDiscard = true else onClose() }
    BackHandler { close() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { close() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Yza") }
                Column(Modifier.weight(1f)) {
                    Text(name.substringAfterLast('/'), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        fmtSize(size) + (row?.let { " • " + when (it.status) {
                            Status.MODIFIED -> "üýtgedildi"
                            Status.DELETED -> "pozuldy"
                            Status.ADDED -> "täze"
                            Status.ORIGINAL -> "asyl"
                        } } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (content is Content.Text) {
                    IconButton(onClick = { showFind = !showFind }) { Icon(Icons.Rounded.FindReplace, "Gözle we çalyş") }
                    Button(onClick = { s.saveText(name, text) }, enabled = dirty) { Text("Sakla") }
                    Box(Modifier.size(6.dp))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (val c = content) {
                    Content.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    Content.Deleted -> Text(
                        "Bu faýl täze APK-dan pozular.\nDikeltmek üçin aşakdaky «Dikelt» düwmesine bas.",
                        Modifier.align(Alignment.Center).padding(32.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    is Content.Text -> Column(Modifier.fillMaxSize()) {
                        if (showFind) {
                            val count = if (find.isEmpty()) 0 else text.split(find).size - 1
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(find, { find = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Gözle") }, supportingText = { if (find.isNotEmpty()) Text("$count tapyldy") })
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(replaceWith, { replaceWith = it }, Modifier.weight(1f), singleLine = true, label = { Text("Çalyş") })
                                    OutlinedButton(onClick = { text = text.replace(find, replaceWith) }, enabled = find.isNotEmpty() && count > 0) { Text("Hemmesini") }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp),
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp),
                            shape = MaterialTheme.shapes.medium
                        )
                    }
                    is Content.Xml -> CodeViewer(c.value, "Binary XML okalýan görnüşe öwrüldi • diňe okamak")
                    is Content.Hex -> CodeViewer(c.value.ifEmpty { "—" }, (c.note ?: "Binary faýl") + " • diňe okamak")
                    is Content.Img -> Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(c.bitmap.asImageBitmap(), name, Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
                        Text("${c.w} × ${c.h}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Content.Audio -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledIconButton(
                            onClick = {
                                if (playing) {
                                    try { player.reset() } catch (e: Exception) { }
                                    playing = false
                                } else scope.launch {
                                    try {
                                        val ext = name.substringAfterLast('.', "mp3")
                                        val temp = withContext(Dispatchers.IO) {
                                            File(context.cacheDir, "play.$ext").also { f ->
                                                s.open(name).use { i -> f.outputStream().use { i.copyTo(it) } }
                                            }
                                        }
                                        player.reset()
                                        player.setDataSource(temp.path)
                                        player.prepare()
                                        player.setOnCompletionListener { playing = false }
                                        player.start()
                                        playing = true
                                    } catch (e: Exception) {
                                        s.toast("Ýalňyşlyk: ${e.message}")
                                    }
                                }
                            },
                            Modifier.size(84.dp)
                        ) { Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, "Diňle", Modifier.size(44.dp)) }
                        Text(if (playing) "Çalynýar…" else "Diňlemek üçin bas", Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                ActionItem(Icons.Rounded.Download, "Çykar", !deleted) { export.launch(name.substringAfterLast('/')) }
                ActionItem(Icons.Rounded.SwapHoriz, "Çalyş", !deleted) { replace.launch(arrayOf("*/*")) }
                ActionItem(Icons.Rounded.DriveFileRenameOutline, "At", !deleted) { renameText = name; showRename = true }
                if (row?.status == Status.MODIFIED || deleted) {
                    ActionItem(Icons.Rounded.Restore, if (deleted) "Dikelt" else "Gaýtar") { s.revert(name) }
                }
                if (!deleted) ActionItem(Icons.Rounded.Delete, "Poz") { s.delete(name) }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Üýtgeşmeler saklanmady") },
            text = { Text("Ýapsaň, ýazanlaryň ýitirilýär.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onClose() }) { Text("Ýap") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Galmak") } }
        )
    }
    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Faýlyň ýoluny üýtget") },
            text = { OutlinedTextField(renameText, { renameText = it }, Modifier.fillMaxWidth(), label = { Text("Täze ýol (mysal: assets/new.png)") }) },
            confirmButton = {
                TextButton(onClick = {
                    showRename = false
                    val n = renameText.trim().trimStart('/')
                    s.rename(name, n) { onRenamed(n) }
                }) { Text("Ýatda sakla") }
            },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("Ýap") } }
        )
    }
}
