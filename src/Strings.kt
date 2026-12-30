package com.beehepbe.apkeditor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** resources.arsc we binary XML içindäki tekst howdany */
class StringPool(private val data: ByteArray) {
    private val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    private val p = if (data[0] == 2.toByte()) 12 else 8
    private val head = b.getShort(p + 2).toInt()
    private val size = b.getInt(p + 4)
    private val count = b.getInt(p + 8)
    private val styles = b.getInt(p + 12)
    private val flags = b.getInt(p + 16)
    private val start = b.getInt(p + 20)
    private val styleStart = b.getInt(p + 24)
    private val utf8 = flags and 0x100 != 0
    private val raw = ArrayList<ByteArray>()
    val strings = ArrayList<String>()

    init {
        require(b.getShort(p).toInt() == 1) { "Tekst howdany tapylmady" }
        for (i in 0 until count) {
            val from = p + start + b.getInt(p + head + i * 4)
            var q = from
            fun byte() = data[q++].toInt() and 0xFF
            fun short() = byte() or (byte() shl 8)
            fun len8(): Int { val a = byte(); return if (a and 0x80 != 0) ((a and 0x7F) shl 8) or byte() else a }
            if (utf8) {
                len8()
                val n = len8()
                strings.add(String(data, q, n, Charsets.UTF_8))
                q += n + 1
            } else {
                var n = short()
                if (n and 0x8000 != 0) n = ((n and 0x7FFF) shl 16) or short()
                strings.add(String(data, q, n * 2, Charsets.UTF_16LE))
                q += n * 2 + 2
            }
            raw.add(data.copyOfRange(from, q))
        }
    }

    private fun encode(s: String): ByteArray {
        val o = ByteArrayOutputStream()
        if (utf8) {
            val bytes = s.toByteArray()
            require(s.length < 32768 && bytes.size < 32768) { "Tekst juda uzyn" }
            for (n in listOf(s.length, bytes.size)) {
                if (n > 127) o.write((n shr 8) or 0x80)
                o.write(n and 0xFF)
            }
            o.write(bytes); o.write(0)
        } else {
            require(s.length < 32768) { "Tekst juda uzyn" }
            o.write(s.length and 0xFF); o.write(s.length shr 8)
            o.write(s.toByteArray(Charsets.UTF_16LE)); o.write(0); o.write(0)
        }
        return o.toByteArray()
    }

    fun build(edits: Map<Int, String>): ByteArray {
        val body = ByteArrayOutputStream()
        val offsets = IntArray(count) { i -> body.size().also { body.write(edits[i]?.let(::encode) ?: raw[i]) } }
        while (body.size() % 4 != 0) body.write(0)
        val styleData = if (styles > 0) data.copyOfRange(p + styleStart, p + size) else ByteArray(0)
        val newStart = head + (count + styles) * 4
        val newSize = newStart + body.size() + styleData.size
        val out = ByteBuffer.allocate(data.size - size + newSize).order(ByteOrder.LITTLE_ENDIAN)
        out.put(data, 0, p + head)
        offsets.forEach { out.putInt(it) }
        out.put(data, p + head + count * 4, styles * 4)
        out.put(body.toByteArray()).put(styleData)
        out.put(data, p + size, data.size - p - size)
        out.putInt(4, out.capacity())
        out.putInt(p + 4, newSize)
        out.putInt(p + 16, flags and 1.inv())
        out.putInt(p + 20, newStart)
        out.putInt(p + 24, if (styles > 0) newStart + body.size() else 0)
        return out.array()
    }
}

@Composable
fun StringsScreen(s: Session, name: String, onClose: () -> Unit) {
    var pool by remember { mutableStateOf<StringPool?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val edits = remember { mutableStateMapOf<Int, String>() }
    var q by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Int?>(null) }
    var leave by remember { mutableStateOf(false) }
    fun close() { if (edits.isEmpty()) onClose() else leave = true }
    BackHandler { close() }
    LaunchedEffect(name) {
        try { pool = withContext(Dispatchers.IO) { StringPool(s.open(name).use { it.readBytes() }) } }
        catch (e: Throwable) { error = e.message ?: "Okap bolmady" }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            ScreenHeader("Tekstler", name) {
                TextButton(onClick = { close() }) { Text("Ýap") }
                Button(enabled = edits.isNotEmpty(), onClick = {
                    try { s.saveBytes(name, pool!!.build(edits)); onClose() }
                    catch (e: Throwable) { s.toast("Ýalňyşlyk: ${e.message}") }
                }) { Text("Sakla (${edits.size})") }
            }
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true, label = { Text("Gözleg") })
            if (name.endsWith(".xml")) Text("Diňe bahalary üýtget: atlary üýtgetseň APK işlemez.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            val all = pool?.strings
            if (all == null) Text(error ?: "Okalýar…", Modifier.padding(16.dp))
            else {
                val shown = remember(all, q) { all.indices.filter { all[it].contains(q, true) } }
                LazyColumn(Modifier.weight(1f)) {
                    items(shown) { i ->
                        Text(edits[i] ?: all[i].ifEmpty { "(boş)" }, Modifier.fillMaxWidth().clickable { editing = i }.padding(16.dp, 10.dp),
                            maxLines = 3, color = if (i in edits) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        HorizontalDivider()
                    }
                }
            }
        }
    }
    editing?.let { i ->
        var v by remember(i) { mutableStateOf(edits[i] ?: pool!!.strings[i]) }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text("Teksti üýtget") },
            text = { OutlinedTextField(v, { v = it }, Modifier.fillMaxWidth(), maxLines = 8) },
            confirmButton = { TextButton(onClick = { if (v == pool!!.strings[i]) edits.remove(i) else edits[i] = v; editing = null }) { Text("Bolýar") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Ýatyr") } })
    }
    if (leave) Ask("Saklanmady", "Üýtgedilen tekstler ýitiriler.", "Ýap", onClose) { leave = false }
}
