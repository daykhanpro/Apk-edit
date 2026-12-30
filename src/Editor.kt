package com.beehepbe.apkeditor

import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val kwRe = Regex("\\b(function|var|let|const|return|if|else|for|while|do|new|this|class|extends|import|export|from|true|false|null|undefined|switch|case|break|continue|async|await|try|catch|finally|throw|typeof|in|of|default|public|private|static|void|int|string|val|fun)\\b")
private val numRe = Regex("\\b\\d+(\\.\\d+)?\\b")
private val tagRe = Regex("</?[a-zA-Z][\\w:.-]*|/?>")
private val strRe = Regex("\"[^\"\\n]*\"|'[^'\\n]*'")
private val cmtRe = Regex("<!--[\\s\\S]*?-->|/\\*[\\s\\S]*?\\*/|(?<!:)//[^\\n]*")

private class Palette(val kw: Color, val num: Color, val tag: Color, val str: Color, val cmt: Color, val match: Color, val current: Color)

private val DarkPalette = Palette(
    Color(0xFFC792EA), Color(0xFF4FD8C4), Color(0xFF82AAFF), Color(0xFFC3E88D),
    Color(0xFF6B7794), Color(0x66F2C46D), Color(0xCCFF9800)
)
private val LightPalette = Palette(
    Color(0xFF7B3FC4), Color(0xFF00796B), Color(0xFF1F5FBF), Color(0xFFB35C00),
    Color(0xFF8A94AC), Color(0x66FFD54F), Color(0xCCFF9800)
)

private class Highlighter(
    val p: Palette,
    val syntax: Boolean,
    val query: String,
    val current: Int
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        val b = AnnotatedString.Builder(s)
        if (syntax) {
            for (m in kwRe.findAll(s)) b.addStyle(SpanStyle(color = p.kw), m.range.first, m.range.last + 1)
            for (m in numRe.findAll(s)) b.addStyle(SpanStyle(color = p.num), m.range.first, m.range.last + 1)
            for (m in tagRe.findAll(s)) b.addStyle(SpanStyle(color = p.tag), m.range.first, m.range.last + 1)
            for (m in strRe.findAll(s)) b.addStyle(SpanStyle(color = p.str), m.range.first, m.range.last + 1)
            for (m in cmtRe.findAll(s)) b.addStyle(SpanStyle(color = p.cmt), m.range.first, m.range.last + 1)
        }
        if (query.isNotEmpty()) {
            var i = s.indexOf(query, 0, ignoreCase = true)
            var n = 0
            while (i >= 0 && n < 1000) {
                b.addStyle(SpanStyle(background = if (i == current) p.current else p.match), i, i + query.length)
                i = s.indexOf(query, i + query.length, ignoreCase = true)
                n++
            }
        }
        return TransformedText(b.toAnnotatedString(), OffsetMapping.Identity)
    }
}

private fun findAll(text: String, q: String): List<Int> {
    val out = ArrayList<Int>()
    var i = text.indexOf(q, 0, ignoreCase = true)
    while (i >= 0 && out.size < 5000) {
        out.add(i)
        i = text.indexOf(q, i + q.length, ignoreCase = true)
    }
    return out
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CodeEditor(initial: String, encoding: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    var tf by remember(initial) { mutableStateOf(TextFieldValue(initial)) }
    val undoStack = remember(initial) { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember(initial) { mutableStateListOf<TextFieldValue>() }
    var lastPush by remember(initial) { mutableLongStateOf(0L) }
    var fontSize by remember { mutableIntStateOf(13) }
    var showFind by remember { mutableStateOf(false) }
    var find by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf("") }
    var idx by remember { mutableIntStateOf(0) }
    var showGoto by remember { mutableStateOf(false) }
    var gotoText by remember { mutableStateOf("") }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val vs = rememberScrollState()
    val hs = rememberScrollState()
    val scope = rememberCoroutineScope()

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = if (dark) DarkPalette else LightPalette
    val text = tf.text
    val matches = remember(text, find) { if (find.isEmpty()) emptyList() else findAll(text, find) }
    val safeIdx = if (matches.isEmpty()) 0 else idx.coerceIn(0, matches.size - 1)
    val current = matches.getOrNull(safeIdx)
    val wide = LocalConfiguration.current.screenHeightDp < 480
    val shownFind = if (showFind) find else ""
    val transformation = remember(palette, text.length <= 40_000, shownFind, current) {
        Highlighter(palette, text.length <= 40_000, shownFind, current ?: -1)
    }
    val lineCount = remember(text) { text.count { it == '\n' } + 1 }
    val gutter = remember(lineCount) { (1..lineCount).joinToString("\n") }
    val cursorLine = remember(text, tf.selection.start) {
        val pos = tf.selection.start.coerceIn(0, text.length)
        val before = text.substring(0, pos)
        (before.count { it == '\n' } + 1) to (pos - (before.lastIndexOf('\n') + 1) + 1)
    }

    fun update(new: TextFieldValue) {
        if (new.text != tf.text) {
            val now = System.currentTimeMillis()
            if (undoStack.isEmpty() || now - lastPush > 700) {
                undoStack.add(tf)
                if (undoStack.size > 100) undoStack.removeAt(0)
                lastPush = now
            }
            redoStack.clear()
            onChange(new.text)
        }
        tf = new
    }

    fun reveal(offset: Int) {
        val l = layout ?: return
        val o = offset.coerceIn(0, l.layoutInput.text.length)
        val y = l.getLineTop(l.getLineForOffset(o)).toInt()
        val x = l.getHorizontalPosition(o, true).toInt()
        scope.launch { vs.animateScrollTo(maxOf(0, y - 220)) }
        scope.launch { hs.animateScrollTo(maxOf(0, x - 200)) }
    }

    fun select(offset: Int, length: Int) {
        tf = tf.copy(selection = TextRange(offset, offset + length))
        reveal(offset)
    }

    fun insert(s: String) {
        val sel = tf.selection
        update(TextFieldValue(tf.text.replaceRange(sel.min, sel.max, s), TextRange(sel.min + s.length)))
    }

    fun step(delta: Int) {
        if (matches.isEmpty()) return
        idx = ((safeIdx + delta) % matches.size + matches.size) % matches.size
        select(matches[idx], find.length)
    }

    LaunchedEffect(find) {
        idx = 0
        if (matches.isNotEmpty()) reveal(matches[0])
    }

    Column(modifier) {
        // ---- Gural paneli ----
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(enabled = undoStack.isNotEmpty(), onClick = {
                redoStack.add(tf)
                tf = undoStack.removeAt(undoStack.size - 1)
                onChange(tf.text)
                lastPush = 0L
            }) { Icon(Icons.AutoMirrored.Rounded.Undo, "Yza") }
            IconButton(enabled = redoStack.isNotEmpty(), onClick = {
                undoStack.add(tf)
                tf = redoStack.removeAt(redoStack.size - 1)
                onChange(tf.text)
                lastPush = 0L
            }) { Icon(Icons.AutoMirrored.Rounded.Redo, "Öňe") }
            IconButton(onClick = { showFind = !showFind }) { Icon(Icons.Rounded.Search, "Gözle") }
            TextButton(onClick = { gotoText = ""; showGoto = true }) { Text("Setire git") }
            TextButton(onClick = { if (fontSize > 9) fontSize-- }) { Text("A−") }
            TextButton(onClick = { if (fontSize < 24) fontSize++ }) { Text("A+") }
        }

        // ---- Gözle / çalyş ----
        if (showFind) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        find, { find = it }, Modifier.weight(1f), singleLine = true, label = { Text("Gözle") },
                        trailingIcon = { if (find.isNotEmpty()) IconButton(onClick = { find = "" }) { Icon(Icons.Rounded.Close, "Arassala") } }
                    )
                    Text(
                        if (matches.isEmpty()) "0" else "${safeIdx + 1}/${matches.size}",
                        Modifier.padding(horizontal = 6.dp),
                        style = MaterialTheme.typography.labelLarge
                    )
                    IconButton(onClick = { step(-1) }, enabled = matches.isNotEmpty()) { Icon(Icons.Rounded.KeyboardArrowUp, "Öňki") }
                    IconButton(onClick = { step(1) }, enabled = matches.isNotEmpty()) { Icon(Icons.Rounded.KeyboardArrowDown, "Indiki") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(replace, { replace = it }, Modifier.weight(1f), singleLine = true, label = { Text("Çalyş") })
                    OutlinedButton(enabled = current != null, onClick = {
                        val c = current ?: return@OutlinedButton
                        update(TextFieldValue(text.replaceRange(c, c + find.length, replace), TextRange(c + replace.length)))
                    }) { Text("Şuny") }
                    OutlinedButton(enabled = matches.isNotEmpty(), onClick = {
                        update(TextFieldValue(text.replace(find, replace, ignoreCase = true), TextRange(0)))
                    }) { Text("Hemmesini") }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // ---- Redaktor ----
        val style = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = fontSize.sp,
            lineHeight = (fontSize * 1.5f).sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        val minWidth = (LocalConfiguration.current.screenWidthDp - 64).dp
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .verticalScroll(vs)
        ) {
            Text(
                gutter,
                Modifier
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 8.dp),
                style = style.copy(color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.End)
            )
            Box(Modifier.weight(1f).horizontalScroll(hs)) {
                BasicTextField(
                    value = tf,
                    onValueChange = { update(it) },
                    modifier = Modifier
                        .widthIn(min = minWidth)
                        .padding(start = 8.dp, end = 32.dp, bottom = 160.dp),
                    textStyle = style,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = transformation,
                    onTextLayout = { layout = it }
                )
            }
        }

        // ---- Çalt simwollar ----
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
            listOf("<", ">", "/", "\"", "'", "=", "{", "}", "(", ")", "[", "]", ";", ":", "#", "Tab").forEach { sym ->
                TextButton(onClick = { insert(if (sym == "Tab") "    " else sym) }) {
                    Text(sym, style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 16.sp))
                }
            }
        }
        if (!WindowInsets.isImeVisible && !wide) Text(
            "Setir ${cursorLine.first}, sütün ${cursorLine.second}  •  $lineCount setir  •  ${fmtSize(text.length.toLong())}  •  $encoding" +
                if (text.length > 40_000) "  •  reňk öçük (uly faýl)" else "",
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }

    if (showGoto) {
        AlertDialog(
            onDismissRequest = { showGoto = false },
            title = { Text("Setire git") },
            text = {
                OutlinedTextField(
                    gotoText, { gotoText = it.filter { c -> c.isDigit() } }, singleLine = true,
                    label = { Text("1 – $lineCount") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showGoto = false
                    val n = (gotoText.toIntOrNull() ?: 1).coerceIn(1, lineCount)
                    var off = 0
                    repeat(n - 1) { val nl = text.indexOf('\n', off); if (nl >= 0) off = nl + 1 }
                    select(off, 0)
                }) { Text("Git") }
            },
            dismissButton = { TextButton(onClick = { showGoto = false }) { Text("Ýap") } }
        )
    }
}
