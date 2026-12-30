package com.beehepbe.apkeditor

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class App1(val name: String, val info: ApplicationInfo, val version: String, val size: Long, val date: Long)

/** Diňe ulanyjynyň gurnan, ekranda nyşany bar programmalary */
@Composable
fun AppPicker(onPick: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val pm = context.packageManager
    var apps by remember { mutableStateOf<List<App1>?>(null) }
    var q by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(0) }
    BackHandler { onClose() }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.applicationInfo }
                .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName != context.packageName }
                .distinctBy { it.packageName }
                .map {
                    val p = pm.getPackageInfo(it.packageName, 0)
                    App1(it.loadLabel(pm).toString(), it, p.versionName ?: "—", java.io.File(it.sourceDir).length(), p.lastUpdateTime)
                }
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            ScreenHeader("Programma saýla", apps?.let { "${it.size} programma" }) { TextButton(onClick = onClose) { Text("Ýap") } }
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true, label = { Text("Gözleg") })
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Ady", "Ölçegi", "Täzeleri").forEachIndexed { i, t -> FilterChip(sort == i, { sort = i }, { Text(t) }) }
            }
            val list = apps?.let { l -> when (sort) { 1 -> l.sortedByDescending { it.size }; 2 -> l.sortedByDescending { it.date }; else -> l.sortedBy { it.name.lowercase() } } }
            if (list == null) CircularProgressIndicator(Modifier.padding(32.dp).align(Alignment.CenterHorizontally))
            else LazyColumn(Modifier.weight(1f)) {
                items(list.filter { it.name.contains(q.trim(), true) || it.info.packageName.contains(q.trim(), true) }, key = { it.info.packageName }) { a ->
                    val icon by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, a) { value = withContext(Dispatchers.IO) { a.info.loadIcon(pm).toBitmap(96, 96).asImageBitmap() } }
                    Row(Modifier.fillMaxWidth().clickable { onPick(a.info.sourceDir) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp)) { icon?.let { Image(it, null, Modifier.fillMaxSize()) } }
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(a.name, style = MaterialTheme.typography.bodyLarge)
                            Text(a.info.packageName, style = MaterialTheme.typography.bodySmall)
                            Text("v${a.version} • ${fmtSize(a.size)}", style = MaterialTheme.typography.labelSmall)
                            if (a.info.splitSourceDirs != null) Text("Bölekli APK: diňe base.apk açylar", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}
