package com.beehepbe.apkeditor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.android.tools.smali.baksmali.Adaptors.ClassDefinition
import com.android.tools.smali.baksmali.BaksmaliOptions
import com.android.tools.smali.baksmali.formatter.BaksmaliWriter
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile
import com.android.tools.smali.dexlib2.writer.io.FileDataStore
import com.android.tools.smali.dexlib2.writer.pool.DexPool
import com.android.tools.smali.smali.Smali
import com.android.tools.smali.smali.SmaliOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.io.StringWriter

private fun readDex(s: Session, name: String) = DexBackedDexFile(null, s.open(name).use { it.readBytes() })

private fun disassemble(dex: DexBackedDexFile, type: String): String {
    val out = StringWriter()
    val writer = BaksmaliWriter(out)
    ClassDefinition(BaksmaliOptions(), dex.classes.first { it.type == type }).writeTo(writer)
    writer.close()
    return out.toString()
}

/** Diňe bir klasy ýygnap, galanlary bilen täze dex ýazýar */
private fun assemble(cache: File, dex: DexBackedDexFile, type: String, text: String): ByteArray {
    val src = File(cache, "edit.smali").apply { writeText(text) }
    val one = File(cache, "one.dex").apply { delete() }
    val all = File(cache, "all.dex").apply { delete() }
    val options = SmaliOptions().apply { apiLevel = dex.opcodes.api; outputDexFile = one.path; jobs = 1 }
    val log = ByteArrayOutputStream()
    val old = System.err
    val ok = try {
        System.setErr(PrintStream(log))
        Smali.assemble(options, listOf(src.path))
    } finally { System.setErr(old) }
    require(ok) { log.toString().take(600) }
    val changed = DexBackedDexFile(null, one.readBytes()).classes.single()
    require(changed.type == type) { "Klasyň adyny üýtgetme" }
    val pool = DexPool(dex.opcodes)
    dex.classes.forEach { pool.internClass(if (it.type == type) changed else it) }
    pool.writeTo(FileDataStore(all))
    return all.readBytes()
}

@Composable
fun SmaliScreen(s: Session, name: String, onClose: () -> Unit) {
    val cache = LocalContext.current.cacheDir
    val scope = rememberCoroutineScope()
    var dex by remember { mutableStateOf<DexBackedDexFile?>(null) }
    var types by remember { mutableStateOf(listOf<String>()) }
    var q by remember { mutableStateOf("") }
    var type by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    var edited by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(true) }
    var leave by remember { mutableStateOf(false) }

    fun work(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            try { block() } catch (e: Throwable) { message = e.message ?: e.javaClass.simpleName }
            busy = false
        }
    }
    fun closeClass() { type = null; code = null }
    fun back() {
        if (busy && dex != null) return
        if (code != null && edited != code) leave = true else if (type != null) closeClass() else onClose()
    }
    BackHandler { back() }
    LaunchedEffect(name) {
        work {
            val d = withContext(Dispatchers.IO) { readDex(s, name) }
            types = withContext(Dispatchers.IO) { d.classes.map { it.type }.sorted() }
            dex = d
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            ScreenHeader(type?.trimEnd(';')?.substringAfterLast('/') ?: "Kod (smali)", type ?: name) {
                TextButton(onClick = { back() }) { Text("Yza") }
                if (code != null) Button(enabled = !busy && edited != code, onClick = {
                    work {
                        val text = edited
                        val bytes = withContext(Dispatchers.IO) { assemble(cache, dex!!, type!!, text) }
                        s.saveBytes(name, bytes)
                        dex = DexBackedDexFile(null, bytes)
                        code = text
                    }
                }) { Text("Sakla") }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            val c = code
            if (c != null) CodeEditor(c, "UTF-8", onChange = { edited = it }, modifier = Modifier.weight(1f))
            else {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true, label = { Text("Klas gözle") })
                val shown = remember(types, q) { types.filter { it.contains(q.trim().replace('.', '/'), true) } }
                LazyColumn(Modifier.weight(1f)) {
                    items(shown) { t ->
                        Text(t.removePrefix("L").removeSuffix(";"), Modifier.fillMaxWidth().clickable(enabled = !busy) {
                            type = t
                            work {
                                val text = withContext(Dispatchers.IO) { disassemble(dex!!, t) }
                                edited = text
                                code = text
                            }
                        }.padding(16.dp, 10.dp))
                        HorizontalDivider()
                    }
                }
            }
        }
    }
    message?.let { m -> Ask("Ýalňyşlyk", m, "Bolýar", { message = null; if (code == null) type = null }) { message = null; if (code == null) type = null } }
    if (leave) Ask("Saklanmady", "Üýtgedilen kod ýitiriler.", "Ýap", { leave = false; closeClass() }) { leave = false }
}
