package com.beehepbe.apkeditor

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var dark by remember { mutableStateOf(false) }
            val colors = if (dark) darkColorScheme(primary = Color(0xFF6FD6C4))
            else lightColorScheme(primary = Color(0xFF006B5E), background = Color.White, surface = Color.White)
            SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightStatusBars = !dark
            }
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) { Editor { dark = !dark } }
            }
        }
    }
}

private val textTypes = setOf("html", "htm", "js", "css", "json", "txt", "xml", "md", "properties", "svg", "csv")
private val imageTypes = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
private val audioTypes = setOf("mp3", "ogg", "wav", "m4a", "aac", "flac")

@Composable
fun Editor(toggleTheme: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = remember { File(context.cacheDir, "source.apk") }
    var names by remember { mutableStateOf(listOf<String>()) }
    val mods = remember { mutableStateMapOf<String, File?>() }
    var folder by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    fun task(done: String? = null, work: () -> Unit) = scope.launch {
        busy = true
        try {
            withContext(Dispatchers.IO) { work() }
            done?.let { toast(it) }
        } catch (e: Exception) {
            toast("Ýalňyşlyk: ${e.message}")
        }
        busy = false
    }
    fun open(name: String): java.io.InputStream {
        mods[name]?.let { return it.inputStream() }
        val zip = ZipFile(source)
        val stream = zip.getInputStream(zip.getEntry(name))
        return object : java.io.FilterInputStream(stream) {
            override fun close() { super.close(); zip.close() }
        }
    }
    fun copyTo(uri: Uri, name: String) = context.contentResolver.openOutputStream(uri, "wt")!!.use { out ->
        open(name).use { it.copyTo(out) }
    }

    val pickApk = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) task {
            names = emptyList(); mods.clear(); folder = ""; query = ""
            context.contentResolver.openInputStream(uri)!!.use { i -> source.outputStream().use { i.copyTo(it) } }
            names = ZipFile(source).use { z -> z.entries().toList().filter { !it.isDirectory }.map { it.name } }
        }
    }
    val export = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { uri ->
        val name = selected
        if (uri != null && name != null) task("Telefona ýazdyryldy") { copyTo(uri, name) }
    }
    val replace = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        val name = selected
        if (uri != null && name != null) task("Faýl çalşyldy") {
            val file = File.createTempFile("mod", null, context.cacheDir)
            context.contentResolver.openInputStream(uri)!!.use { i -> file.outputStream().use { i.copyTo(it) } }
            mods[name] = file
        }
    }
    val saveApk = rememberLauncherForActivityResult(CreateDocument("application/vnd.android.package-archive")) { uri ->
        if (uri != null) task("Täze APK taýýar") {
            val work = File(context.cacheDir, "work.apk")
            val result = File(context.cacheDir, "signed.apk")
            buildApk(source, mods.toMap(), work, result)
            context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> result.inputStream().use { it.copyTo(out) } }
            work.delete(); result.delete()
        }
    }

    BackHandler(folder.isNotEmpty()) { folder = folder.dropLast(1).substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" } }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Apk editor", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = toggleTheme) { Text("Tema") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pickApk.launch(arrayOf("*/*")) }, enabled = !busy) { Text("APK aç") }
            OutlinedButton(onClick = { saveApk.launch("edited.apk") }, enabled = !busy && names.isNotEmpty()) { Text("APK ýazdyr") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        if (names.isEmpty()) {
            Text("Faýllaryny görmek üçin APK saýlaň.", Modifier.padding(top = 24.dp))
            return@Column
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Gözleg (mysal: .png, index)") }, singleLine = true)
        Text("/$folder", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.labelLarge)

        val rows = remember(names, folder, query) {
            if (query.isNotBlank()) names.filter { it.contains(query, true) }
            else names.filter { it.startsWith(folder) }
                .map { val rest = it.removePrefix(folder); if ('/' in rest) folder + rest.substringBefore('/') + "/" else it }
                .distinct()
                .sortedWith(compareBy<String> { !it.endsWith("/") }.thenBy { it })
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(rows, key = { it }) { name ->
                val isFolder = name.endsWith("/")
                ElevatedCard(Modifier.fillMaxWidth().clickable(enabled = !busy) { if (isFolder) folder = name else selected = name }) {
                    val label = if (query.isNotBlank()) name else name.removePrefix(folder)
                    val mark = if (name !in mods) "" else if (mods[name] == null) "  (pozuldy)" else "  (üýtgedildi)"
                    Text((if (isFolder) "📁 " else "📄 ") + label + mark, Modifier.padding(14.dp))
                }
            }
        }
    }

    selected?.let { name ->
        val type = name.substringAfterLast('.', "").lowercase()
        val deleted = name in mods && mods[name] == null
        val version = mods[name]
        val bytes = remember(name, version, deleted) {
            if (deleted || type !in textTypes + imageTypes) null
            else {
                val size = version?.length() ?: ZipFile(source).use { it.getEntry(name).size }
                if (size < 3_000_000) open(name).use { it.readBytes() } else null
            }
        }
        val original = remember(bytes) {
            if (bytes != null && type in textTypes && bytes.size < 200_000 && 0.toByte() !in bytes) bytes.decodeToString() else null
        }
        var text by remember(original) { mutableStateOf(original ?: "") }
        val player = remember { MediaPlayer() }
        DisposableEffect(Unit) { onDispose { player.release() } }

        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(name.substringAfterLast('/'), style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val bitmap = remember(bytes) {
                        if (bytes != null && type in imageTypes) BitmapFactory.decodeByteArray(bytes, 0, bytes.size) else null
                    }
                    when {
                        bitmap != null -> Image(bitmap.asImageBitmap(), name, Modifier.fillMaxWidth().heightIn(max = 260.dp))
                        original != null -> OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().height(260.dp))
                        type in audioTypes && !deleted -> Button(onClick = {
                            task {
                                val temp = File(context.cacheDir, "play.$type")
                                open(name).use { i -> temp.outputStream().use { i.copyTo(it) } }
                                player.reset(); player.setDataSource(temp.path); player.prepare(); player.start()
                            }
                        }) { Text("Diňle") }
                        else -> Text("Bu faýly görkezip bolmaýar, ýöne ýazdyryp ýa-da çalşyp bolýar.")
                    }
                    Row {
                        TextButton(onClick = { export.launch(name.substringAfterLast('/')) }, enabled = !deleted) { Text("Skaçat") }
                        TextButton(onClick = { replace.launch(arrayOf("*/*")) }) { Text("Çalyş") }
                        TextButton(onClick = { if (deleted) mods.remove(name) else mods.put(name, null); Unit }) {
                            Text(if (deleted) "Dikelt" else "Poz")
                        }
                    }
                    if (name in mods) TextButton(onClick = { mods.remove(name) }) { Text("Asyl ýagdaýyna gaýtar") }
                }
            },
            confirmButton = {
                if (original != null) TextButton(onClick = {
                    val file = File.createTempFile("mod", null, context.cacheDir)
                    file.writeText(text)
                    mods[name] = file
                    selected = null
                }) { Text("Sakla") }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Ýap") } }
        )
    }
}
