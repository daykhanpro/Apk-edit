package com.beehepbe.apkeditor

import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.delay
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.Slider
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
    data class Text(val value: String, val latin1: Boolean = false) : Content
    data class Xml(val value: String) : Content
    data class Hex(val value: String, val note: String?) : Content
    class Img(val bitmap: Bitmap, val w: Int, val h: Int) : Content
}

private const val TEXT_LIMIT = 4_000_000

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
                Content.Hex(hexDump(head), "Juda uly faýl (4 MB-dan köp): diňe ilkinji 4 KB görkezilýär")
            }
            else -> {
                val bytes = s.open(name).use { it.readUpTo(TEXT_LIMIT) }
                val n = minOf(bytes.size, 8000)
                val noNul = (0 until n).none { bytes[it] == 0.toByte() }
                when {
                    isBinaryXml(bytes) -> try { Content.Xml(decodeAxml(bytes)) } catch (e: Exception) { hexOf(bytes) }
                    noNul -> decodeStrict(bytes)?.let { Content.Text(it) } ?: Content.Text(String(bytes, Charsets.ISO_8859_1), true)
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
            .padding(vertical = if (LocalConfiguration.current.screenHeightDp < 480) 4.dp else 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = tint)
        if (LocalConfiguration.current.screenHeightDp >= 480) Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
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
        var q by remember { mutableStateOf("") }
        var n by remember(q) { mutableStateOf(0) }
        var font by remember { mutableStateOf(12) }
        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
        val v = rememberScrollState()
        val h = rememberScrollState()
        val hits = remember(text, q) {
            if (q.isEmpty()) emptyList() else generateSequence(text.indexOf(q, 0, true)) { text.indexOf(q, it + q.length, true) }
                .takeWhile { it >= 0 }.take(1000).toList()
        }
        val mark = MaterialTheme.colorScheme.tertiaryContainer
        val shown = remember(text, hits, mark) {
            AnnotatedString.Builder(text).apply { hits.forEach { addStyle(SpanStyle(background = mark), it, it + q.length) } }.toAnnotatedString()
        }
        LaunchedEffect(hits, n) {
            val l = layout ?: return@LaunchedEffect
            val at = hits.getOrNull(n) ?: return@LaunchedEffect
            v.animateScrollTo(l.getLineTop(l.getLineForOffset(at)).toInt())
            h.animateScrollTo(l.getHorizontalPosition(at, true).toInt())
        }
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), singleLine = true, label = { Text("Gözle") })
            TextButton(enabled = hits.isNotEmpty(), onClick = { n = (n - 1 + hits.size) % hits.size }) { Text("↑") }
            TextButton(enabled = hits.isNotEmpty(), onClick = { n = (n + 1) % hits.size }) { Text(if (hits.isEmpty()) "0" else "${n + 1}/${hits.size} ↓") }
            TextButton(onClick = { if (font > 8) font-- }) { Text("A−") }
            TextButton(onClick = { if (font < 24) font++ }) { Text("A+") }
        }
        SelectionContainer(Modifier.weight(1f)) {
            Box(Modifier.fillMaxSize().verticalScroll(v).horizontalScroll(h).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(shown, style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = font.sp, lineHeight = (font * 1.4f).sp), onTextLayout = { layout = it })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileViewer(s: Session, name: String, onRenamed: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val row = s.rows.firstOrNull { it.name == name }
    LaunchedEffect(row == null) { if (row == null) onClose() }
    val deleted = row?.status == Status.DELETED
    val size = row?.size ?: 0L
    val file = s.mods[name]

    var ownSaved by remember(name) { mutableStateOf<File?>(null) }
    var content by remember(name) { mutableStateOf<Content>(Content.Loading) }
    LaunchedEffect(name, file, deleted) {
        if (file != null && file == ownSaved) return@LaunchedEffect
        content = Content.Loading
        content = if (deleted) Content.Deleted else loadContent(s, name, size)
    }

    val original = (content as? Content.Text)?.value
    var text by remember(original) { mutableStateOf(original ?: "") }
    var savedText by remember(original) { mutableStateOf(original) }
    val dirty = original != null && text != savedText
    fun save() {
        ownSaved = s.saveText(name, text, if ((content as? Content.Text)?.latin1 == true) Charsets.ISO_8859_1 else Charsets.UTF_8)
        savedText = text
    }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun safe(a: () -> Unit) { if (dirty) pending = a else a() }
    var ask by remember { mutableStateOf<String?>(null) }
    var editStrings by remember { mutableStateOf(false) }
    var editSmali by remember { mutableStateOf(false) }
    var patch by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var renameText by remember(name) { mutableStateOf(name) }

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
                if (content is Content.Xml || name.endsWith(".arsc")) Button(onClick = { editStrings = true }, enabled = !deleted) { Text("Tekstler") }
                if (name.endsWith(".dex")) Button(onClick = { editSmali = true }, enabled = !deleted) { Text("Smali") }
                if (content is Content.Hex) TextButton(onClick = { patch = true }) { Text("Bayt") }
                if (content is Content.Text) {
                    Button(onClick = { save() }, enabled = dirty) { Text("Sakla") }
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
                    is Content.Text -> CodeEditor(c.value, if (c.latin1) "Latin-1" else "UTF-8", onChange = { text = it }, modifier = Modifier.fillMaxSize())
                    is Content.Xml -> CodeViewer(c.value, "Binary XML okalýan görnüşe öwrüldi • diňe okamak")
                    is Content.Hex -> CodeViewer(c.value.ifEmpty { "—" }, (c.note ?: "Binary faýl") + " • diňe okamak")
                    is Content.Img -> Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        var zoom by remember { mutableStateOf(1f) }
                        var move by remember { mutableStateOf(Offset.Zero) }
                        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().pointerInput(Unit) {
                            detectTransformGestures { _, pan, z, _ ->
                                zoom = (zoom * z).coerceIn(1f, 8f)
                                move = if (zoom == 1f) Offset.Zero else move + pan
                            }
                        }) {
                            Image(c.bitmap.asImageBitmap(), name, Modifier.fillMaxSize().graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = move.x, translationY = move.y), contentScale = ContentScale.Fit)
                        }
                        ImageTools(s, name)
                        Text("${c.w} × ${c.h}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Content.Audio -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        var ready by remember(name, file) { mutableStateOf(false) }
                        var pos by remember(name, file) { mutableStateOf(0f) }
                        LaunchedEffect(name, file) {
                            player.reset(); playing = false
                            try {
                                val temp = withContext(Dispatchers.IO) {
                                    File(context.cacheDir, "play").also { f -> s.open(name).use { i -> f.outputStream().use { i.copyTo(it) } } }
                                }
                                player.setDataSource(temp.path)
                                player.prepare()
                                player.setOnCompletionListener { playing = false }
                                ready = true
                            } catch (e: Exception) { s.toast("Ýalňyşlyk: ${e.message}") }
                        }
                        LaunchedEffect(playing) { while (playing) { pos = player.currentPosition.toFloat(); delay(300) } }
                        FilledIconButton(enabled = ready, onClick = {
                            if (playing) player.pause() else player.start()
                            playing = !playing
                        }, modifier = Modifier.size(84.dp)) {
                            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Diňle", Modifier.size(44.dp))
                        }
                        val len = if (ready) player.duration.coerceAtLeast(1) else 1
                        Slider(pos, { pos = it; if (ready) player.seekTo(it.toInt()) }, Modifier.padding(horizontal = 24.dp), valueRange = 0f..len.toFloat())
                        fun time(ms: Int) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
                        Text("${time(pos.toInt())} / ${time(if (ready) len else 0)}")
                    }
                }
            }

            if (!WindowInsets.isImeVisible) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                ActionItem(Icons.Rounded.Download, "Telefona", !deleted) { safe { export.launch(name.substringAfterLast('/')) } }
                ActionItem(Icons.Rounded.SwapHoriz, "Çalyş", !deleted) { safe { replace.launch(arrayOf("*/*")) } }
                ActionItem(Icons.Rounded.DriveFileRenameOutline, "Ady", !deleted) { safe { renameText = name; showRename = true } }
                if (row?.status == Status.MODIFIED || deleted) {
                    ActionItem(Icons.Rounded.Restore, if (deleted) "Dikelt" else "Gaýtar") { if (deleted) s.revert(name) else ask = "Gaýtar" }
                }
                if (!deleted) ActionItem(Icons.Rounded.Delete, "Poz") { ask = "Poz" }
            }
        }
    }

    if (editStrings) StringsScreen(s, name) { editStrings = false }

    if (editSmali) SmaliScreen(s, name) { editSmali = false }

    if (patch) HexPatch(s, name) { patch = false }

    pending?.let { a ->
        Ask("Saklanmadyk tekst bar", "Dowam etmezden öň saklanar.", "Sakla we dowam et", { save(); pending = null; a() }) { pending = null }
    }
    ask?.let { what ->
        Ask("$what?", name, what, { ask = null; if (what == "Poz") s.delete(name) else s.revert(name) }) { ask = null }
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
