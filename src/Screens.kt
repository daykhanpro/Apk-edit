package com.beehepbe.apkeditor

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// ======================= Umumy bölekler =======================

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing()
    }
}

@Composable
fun Tag(text: String, container: Color = MaterialTheme.colorScheme.primaryContainer, content: Color = MaterialTheme.colorScheme.onPrimaryContainer) {
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(50)) {
        Text(
            text,
            Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun StatusTag(status: Status) {
    val c = MaterialTheme.colorScheme
    when (status) {
        Status.MODIFIED -> Tag("Üýtgedildi", c.tertiaryContainer, c.onTertiaryContainer)
        Status.DELETED -> Tag("Pozuldy", c.errorContainer, c.onErrorContainer)
        Status.ADDED -> Tag("Täze", c.primaryContainer, c.onPrimaryContainer)
        Status.ORIGINAL -> {}
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier
                .size(88.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(title, Modifier.padding(top = 20.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(
            text,
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (action != null) Button(onClick = onAction, Modifier.padding(top = 20.dp)) { Text(action) }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, text: String) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun kindStyle(name: String): Pair<ImageVector, Color> {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        name.endsWith("/") -> Icons.Rounded.Folder to Color(0xFFF2C46D)
        ext in imageTypes -> Icons.Rounded.Image to Color(0xFFEC6FA3)
        ext in audioTypes -> Icons.Rounded.Audiotrack to Color(0xFFFFA64D)
        ext == "xml" -> Icons.Rounded.Code to Color(0xFF3FC98A)
        ext in setOf("html", "htm", "js", "css", "json", "properties", "svg", "smali", "kt", "java") -> Icons.Rounded.Code to Color(0xFF6FA8FF)
        ext in textTypes -> Icons.Rounded.Description to Color(0xFF6FA8FF)
        ext == "dex" || ext == "so" -> Icons.Rounded.Memory to Color(0xFFB18CFF)
        ext == "arsc" -> Icons.Rounded.Inventory2 to Color(0xFF4FD8C4)
        else -> Icons.Rounded.Extension to Color(0xFF9AA4BC)
    }
}

@Composable
fun KindIcon(name: String, size: Int = 42) {
    val (icon, color) = kindStyle(name)
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, Modifier.size((size * 0.55f).dp), tint = color) }
}

// ======================= Baş sahypa =======================

@Composable
fun HomeScreen(s: Session, onOpen: () -> Unit, onSave: () -> Unit, onClose: () -> Unit, onTool: (String) -> Unit) {
    val info = s.info
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ScreenHeader("APK Editor", "Offline")
        }
        if (info == null) {
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(heroBrush())
                        .padding(24.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.Android, null, Modifier.size(52.dp), tint = MaterialTheme.colorScheme.onPrimary)
                        Text(
                            "Programma aç",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            "Içindäki faýllary gör, üýtget, çalyş we täze APK-ny öz gol bilen ýazdyr. Hemmesi telefonyňda, internetsiz.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                        )
                        Button(
                            onClick = onOpen,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onPrimary,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Rounded.FileOpen, null, Modifier.size(20.dp))
                            Text("  Programma saýla", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            item {
                Panel(Modifier.fillMaxWidth()) {
                    InfoRow(Icons.Rounded.Code, "Kod redaktor", "HTML, JS, CSS, JSON, XML faýllary ýerinde üýtget. Gözle we çalyş bar.")
                    InfoRow(Icons.Rounded.Visibility, "AndroidManifest görkeziji", "Binary XML-i okalýan görnüşe öwürýär.")
                    InfoRow(Icons.Rounded.Image, "Surat we ses", "Suratlary gör, sesleri diňle, ikisini hem çalyş.")
                    InfoRow(Icons.Rounded.Shield, "Offline we howpsuz", "Internet rugsady ýok. Täze APK telefonyň öz açary bilen gol çekilýär.")
                }
            }
        } else {
            item {
                Panel(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (info.icon != null) {
                            Image(
                                info.icon.asImageBitmap(), null,
                                Modifier
                                    .size(68.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                        } else {
                            Box(
                                Modifier
                                    .size(68.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Rounded.Android, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                        }
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(info.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(info.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Tag("v${info.versionName}")
                                Tag(fmtSize(info.fileSize), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Kod (smali)" to "classes.dex", "Tekstler" to "resources.arsc", "Manifest" to "AndroidManifest.xml", "Suratlar (res)" to "res/", "Assets" to "assets/")
                        .filter { t -> s.rows.any { it.name.startsWith(t.second) } }
                        .chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { (label, path) -> Panel(Modifier.weight(1f), onClick = { onTool(path) }) {
                                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        KindIcon(path, 36)
                                        Text(label, Modifier.padding(start = 10.dp), maxLines = 1)
                                    }
                                } }
                            }
                        }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSave, Modifier.fillMaxWidth(), enabled = !s.busy) {
                        Icon(Icons.Rounded.Save, null, Modifier.size(20.dp))
                        Text("  Täze APK ýazdyr" + if (s.changes.isNotEmpty()) " (${s.changes.size})" else "")
                    }
                    OutlinedButton(onClick = onOpen, Modifier.fillMaxWidth(), enabled = !s.busy) {
                        Icon(Icons.Rounded.FileOpen, null, Modifier.size(20.dp))
                        Text("  Başga programma aç")
                    }
                    TextButton(onClick = onClose, Modifier.fillMaxWidth()) { Text("APK-ny ýap") }
                }
            }
            item {
                val files = s.originals
                val stats = listOf(
                    "Faýl" to "${files.size}",
                    "DEX" to "${files.count { it.name.endsWith(".dex") && '/' !in it.name }}",
                    "Kitaphana (.so)" to "${files.count { it.name.startsWith("lib/") }}",
                    "Assets" to "${files.count { it.name.startsWith("assets/") }}",
                    "Resurs" to "${files.count { it.name.startsWith("res/") }}",
                    "Rugsat" to "${info.permissions}",
                    "Min SDK" to "${info.minSdk}",
                    "Target SDK" to "${info.targetSdk}"
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    stats.chunked(4).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { (label, value) ->
                                Panel(Modifier.weight(1f)) {
                                    Column(Modifier.padding(8.dp)) {
                                        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ======================= Faýllar =======================

private data class Item(
    val path: String,
    val label: String,
    val isFolder: Boolean,
    val size: Long,
    val count: Int,
    val status: Status
)

private fun buildItems(rows: List<FileRow>, folder: String, query: String, sort: Int): List<Item> {
    val apks = rows.filter { it.name.endsWith(".apk", true) }
    val list: List<Item> = if (query.isBlank() && folder == "*apk/") {
        apks.map { Item(it.name, it.name, false, it.size, 1, it.status) }
    } else if (query.isNotBlank()) {
        rows.filter { it.name.contains(query.trim(), true) }
            .map { Item(it.name, it.name, false, it.size, 1, it.status) }
    } else {
        val map = LinkedHashMap<String, Item>()
        for (r in rows) {
            if (!r.name.startsWith(folder)) continue
            val rest = r.name.removePrefix(folder)
            val slash = rest.indexOf('/')
            if (slash < 0) {
                map[r.name] = Item(r.name, rest, false, r.size, 1, r.status)
            } else {
                val key = folder + rest.substring(0, slash + 1)
                val prev = map[key]
                val changed = r.status != Status.ORIGINAL || prev?.status == Status.MODIFIED
                map[key] = Item(
                    key, rest.substring(0, slash), true,
                    (prev?.size ?: 0L) + r.size, (prev?.count ?: 0) + 1,
                    if (changed) Status.MODIFIED else Status.ORIGINAL
                )
            }
        }
        if (folder.isEmpty() && apks.isNotEmpty()) map["*apk/"] = Item("*apk/", "APK faýllar", true, apks.sumOf { it.size }, apks.size, Status.ORIGINAL)
        map.values.toList()
    }
    val byName = compareBy<Item>({ !it.isFolder }, { it.label.lowercase() })
    return when (sort) {
        1 -> list.sortedWith(compareBy<Item> { !it.isFolder }.thenByDescending { it.size })
        2 -> list.sortedWith(compareBy<Item> { it.status == Status.ORIGINAL }.then(byName))
        else -> list.sortedWith(byName)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FilesScreen(
    s: Session,
    folder: String,
    setFolder: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onAdd: () -> Unit,
    onPick: () -> Unit
) {
    if (!s.loaded) {
        EmptyState(Icons.Rounded.Folder, "Programma saýlanmady", "Faýllaryny görmek üçin ilki Programma saýla.", "Programma saýla", onPick)
        return
    }
    val query = s.query
    val sort = s.sort
    var menu by remember { mutableStateOf(false) }
    var marked by remember(folder) { mutableStateOf(setOf<String>()) }
    var delAsk by remember { mutableStateOf(false) }
    if (delAsk) Ask("Pozulsynmy?", "${marked.size} faýl", "Poz", { marked.forEach { s.delete(it) }; marked = emptySet(); delAsk = false }) { delAsk = false }
    if (marked.isNotEmpty()) androidx.activity.compose.BackHandler { marked = emptySet() }
    val rows = s.rows
    val items = remember(rows, folder, query, sort) { buildItems(rows, folder, query, sort) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Faýllar", "${rows.count { it.status != Status.DELETED }} faýl") {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.Tune, "Tertip") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        listOf("Ady boýunça", "Ölçegi boýunça", "Üýtgedilenler ilki").forEachIndexed { i, t ->
                            DropdownMenuItem(
                                text = { Text(t) },
                                onClick = { s.sort = i; menu = false },
                                leadingIcon = if (sort == i) ({ Icon(Icons.Rounded.Check, null) }) else null
                            )
                        }
                    }
                }
            }
            if (marked.isNotEmpty()) Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${marked.size} saýlandy", Modifier.weight(1f))
                TextButton(onClick = { delAsk = true }) { Text("Poz") }
                TextButton(onClick = { marked.forEach { s.revert(it) }; marked = emptySet() }) { Text("Gaýtar") }
                TextButton(onClick = { marked = emptySet() }) { Text("Ýatyr") }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { s.query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                placeholder = { Text("Gözleg: .png, index, lib/") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { s.query = "" }) { Icon(Icons.Rounded.Close, "Arassala") }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.large
            )
            if (query.isBlank()) {
                val segs = folder.trimEnd('/').split('/').filter { it.isNotEmpty() }
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = { setFolder("") },
                        label = { Text("APK") },
                        leadingIcon = { Icon(Icons.Rounded.Home, null, Modifier.size(16.dp)) }
                    )
                    segs.forEachIndexed { i, seg ->
                        Text("/", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AssistChip(onClick = { setFolder(segs.take(i + 1).joinToString("/") + "/") }, label = { Text(if (seg == "*apk") "APK faýllar" else seg) })
                    }
                }
            }
            if (items.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Hiç zat tapylmady", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f),
                    state = s.scroll.getOrPut("$folder|$query|$sort") { androidx.compose.foundation.lazy.LazyListState() },
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { it.path }) { item ->
                        fun toggle() { marked = if (item.path in marked) marked - item.path else marked + item.path }
                        Panel(Modifier.fillMaxWidth().combinedClickable(
                            onClick = { if (item.isFolder) setFolder(item.path) else if (marked.isNotEmpty()) toggle() else onOpenFile(item.path) },
                            onLongClick = { if (!item.isFolder) toggle() }
                        )) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (item.path in marked) Icon(Icons.Rounded.Check, "Saýlandy", Modifier.size(42.dp)) else KindIcon(if (item.isFolder) item.path else item.label)
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(
                                        item.label.substringAfterLast('/'),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textDecoration = if (item.status == Status.DELETED) TextDecoration.LineThrough else null
                                    )
                                    Text(
                                        if (item.isFolder) "${item.count} faýl • ${fmtSize(item.size)}" else (if (query.isNotBlank() || folder == "*apk/") item.path.substringBeforeLast('/', "/") + " • " else "") + fmtSize(item.size),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!item.isFolder || item.status != Status.ORIGINAL) StatusTag(item.status)
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onAdd,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            icon = { Icon(Icons.Rounded.Add, null) },
            text = { Text("Faýl goş") }
        )
    }
}

// ======================= Üýtgeşmeler =======================

@Composable
fun ChangesScreen(s: Session, onOpenFile: (String) -> Unit, onSave: () -> Unit, onPick: () -> Unit) {
    if (!s.loaded) {
        EmptyState(Icons.Rounded.Edit, "Programma saýlanmady", "Üýtgeşmeleri görmek üçin ilki Programma saýla.", "Programma saýla", onPick)
        return
    }
    val changes = s.changes
    var confirm by remember { mutableStateOf(false) }
    var undo by remember { mutableStateOf<String?>(null) }
    undo?.let { n -> Ask("Gaýtarylsynmy?", n, "Gaýtar", { s.revert(n); undo = null }) { undo = null } }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Üýtgeşmeler", if (changes.isEmpty()) "Heniz üýtgeşme ýok" else "${changes.size} faýl üýtgedildi")
        if (changes.isEmpty()) {
            EmptyState(Icons.Rounded.Edit, "Üýtgeşme ýok", "Faýl saýlap redaktirle, çalyş, at üýtget ýa-da poz.")
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(changes, key = { it.name }) { row ->
                    Panel(Modifier.fillMaxWidth(), onClick = { onOpenFile(row.name) }) {
                        Row(Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            KindIcon(row.name)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(
                                    row.name.substringAfterLast('/'),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    row.name.substringBeforeLast('/', "").ifEmpty { "/" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusTag(row.status)
                            IconButton(onClick = { undo = row.name }) { Icon(Icons.Rounded.Restore, "Gaýtar") }
                        }
                    }
                }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSave, Modifier.fillMaxWidth(), enabled = !s.busy) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(20.dp))
                    Text("  Täze APK ýazdyr")
                }
                OutlinedButton(onClick = { confirm = true }, Modifier.fillMaxWidth()) { Text("Hemmesini gaýtar") }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Hemme üýtgeşmeler gaýtarylsynmy?") },
            text = { Text("${changes.size} faýlyň üýtgeşmesi pozular. Asyl APK-na täsir etmeýär.") },
            confirmButton = { TextButton(onClick = { s.revertAll(); confirm = false }) { Text("Gaýtar") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Ýok") } }
        )
    }
}

// ======================= Sazlamalar =======================

@Composable
fun SettingsScreen(themeMode: Int, setTheme: (Int) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { ScreenHeader("Sazlamalar") }
        item {
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DarkMode, null, tint = MaterialTheme.colorScheme.primary)
                        Text("  Tema", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Awtomatik", "Açyk", "Garaňky").forEachIndexed { i, t ->
                            FilterChip(selected = themeMode == i, onClick = { setTheme(i) }, label = { Text(t) })
                        }
                    }
                }
            }
        }
        item {
            Panel(Modifier.fillMaxWidth()) {
                InfoRow(Icons.Rounded.Shield, "Doly offline", "Bu programmada INTERNET rugsady ýok. Faýllaryň hiç haçan telefonyňdan çykmaýar.")
                InfoRow(Icons.Rounded.Save, "Gol (signature)", "Täze APK V2 + V3 gol bilen, telefonyň Android Keystore açary arkaly gol çekilýär. Gol asyl APK-nyňkydan tapawutly bolany üçin, ýazdyrylan programmany gurmazdan öň asyl nusgany öçürmeli bolup biler.")
                InfoRow(Icons.Rounded.Info, "Wersiýa", "2.0")
            }
        }
    }
}

@Composable
fun Ask(title: String, text: String, ok: String, onOk: () -> Unit, onNo: () -> Unit) {
    AlertDialog(onDismissRequest = onNo, title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = onOk) { Text(ok) } },
        dismissButton = { TextButton(onClick = onNo) { Text("Ýatyr") } })
}
