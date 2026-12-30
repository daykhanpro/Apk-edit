package com.beehepbe.apkeditor

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        setContent {
            var mode by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
            val dark = when (mode) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
            ProTheme(dark) {
                App(mode) {
                    mode = it
                    prefs.edit().putInt("theme", it).apply()
                }
            }
        }
    }
}

private class NavTab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    NavTab("Baş sahypa", Icons.Rounded.Home),
    NavTab("Faýllar", Icons.Rounded.Folder),
    NavTab("Üýtgeşme", Icons.Rounded.Edit),
    NavTab("Sazlama", Icons.Rounded.Settings)
)

@Composable
fun App(themeMode: Int, setTheme: (Int) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = remember { Session(context, scope) }

    var tab by remember { mutableIntStateOf(0) }
    var folder by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<String?>(null) }
    var pendingAdd by remember { mutableStateOf<Uri?>(null) }
    var addPath by remember { mutableStateOf("") }

    var strings by remember { mutableStateOf<String?>(null) }
    var smali by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    val saveApk = rememberLauncherForActivityResult(CreateDocument("application/vnd.android.package-archive")) { uri ->
        if (uri != null) s.saveApk(uri)
    }
    val pickAdd = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) {
            pendingAdd = uri
            addPath = (if (folder == "*apk/") "" else folder) + (s.displayName(uri) ?: "file")
        }
    }

    var warnSave by remember { mutableStateOf(false) }
    fun doSave() {
        val base = (s.info?.label ?: "app").replace(Regex("[^A-Za-z0-9._-]"), "_")
        saveApk.launch("${base}_edited.apk")
    }
    fun save() { if (s.fromInstalled) warnSave = true else doSave() }
    if (warnSave) Ask("Üns ber", "Täze APK-nyň goly başga. Gurmak üçin asyl programmany öçürmeli bolarsyň, onuň maglumatlary pozular.", "Ýazdyr", { warnSave = false; doSave() }) { warnSave = false }
    s.output?.let { uri ->
        Ask("Täze APK taýýar", "Häzir gurnamalymy? Öňki nusga gurlan bolsa, ilki ony öçür.", "Gurnamak", {
            s.output = null
            try {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
            } catch (e: Exception) { s.toast("Gurnaýjy açylmady: ${e.message}") }
        }) { s.output = null }
    }
    var guard by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun guarded(a: () -> Unit) { if (s.unsaved) guard = a else a() }
    fun openPicker() { picking = true }

    BackHandler(enabled = selected == null && (tab != 0 || s.unsaved)) {
        if (tab == 1 && folder.isNotEmpty()) {
            folder = folder.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        } else if (tab != 0) tab = 0
        else guarded { (context as? android.app.Activity)?.finish() }
    }

    guard?.let { act ->
        Ask("Üýtgeşmeler ýitiriler", "Täze APK ýazdyrmadyk bolsaň, üýtgeşmeler pozular.", "Dowam et", { guard = null; act() }) { guard = null }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    tabs.forEachIndexed { i, t ->
                        NavigationBarItem(
                            selected = tab == i,
                            onClick = { tab = i },
                            icon = {
                                if (i == 2 && s.changes.isNotEmpty()) {
                                    BadgedBox(badge = { Badge { Text("${s.changes.size}") } }) { Icon(t.icon, t.label) }
                                } else Icon(t.icon, t.label)
                            },
                            label = { Text(t.label) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (tab) {
                    0 -> HomeScreen(s, onTool = { p ->
                        if (p.endsWith("/")) { folder = p; tab = 1 }
                        else if (p.endsWith(".arsc")) strings = p
                        else if (p.endsWith(".dex")) smali = p
                        else selected = p
                    }, onOpen = { guarded { openPicker() } }, onSave = { save() }, onClose = {
                        guarded { s.closeApk(); folder = ""; selected = null }
                    })
                    1 -> FilesScreen(
                        s, folder, setFolder = { folder = it },
                        onOpenFile = { selected = it },
                        onAdd = { pickAdd.launch(arrayOf("*/*")) },
                        onPick = { openPicker() }
                    )
                    2 -> ChangesScreen(s, onOpenFile = { selected = it }, onSave = { save() }, onPick = { openPicker() })
                    else -> SettingsScreen(themeMode, setTheme)
                }
            }
        }

        selected?.let { name ->
            FileViewer(s, name, onRenamed = { selected = it }, onClose = { selected = null })
        }

        strings?.let { n -> StringsScreen(s, n) { strings = null } }

        smali?.let { n -> SmaliScreen(s, n) { smali = null } }

        if (picking) {
            AppPicker(onPick = { path ->
                picking = false; folder = ""; selected = null
                s.load(Uri.fromFile(java.io.File(path)))
            }, onClose = { picking = false })
        }

        if (s.busy) {
            BackHandler { }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Text(s.busyText, color = Color.White)
                }
            }
        }
    }

    pendingAdd?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingAdd = null },
            title = { Text("APK-nyň içindäki ýol") },
            text = {
                Column {
                    OutlinedTextField(addPath, { addPath = it }, Modifier.fillMaxWidth(), label = { Text("Mysal: assets/logo.png") })
                    if (s.rows.any { it.name == addPath.trim().trimStart('/') && it.status != Status.DELETED }) Text("Bu faýl bar, üstünden ýazylar!", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = { TextButton(onClick = { s.addFile(addPath, uri); pendingAdd = null }) { Text("Goş") } },
            dismissButton = { TextButton(onClick = { pendingAdd = null }) { Text("Ýap") } }
        )
    }
}
