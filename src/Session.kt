package com.beehepbe.apkeditor

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.ZipFile

enum class Status { ORIGINAL, MODIFIED, DELETED, ADDED }

data class ApkEntry(val name: String, val size: Long, val packed: Long)
data class FileRow(val name: String, val size: Long, val status: Status)

class ApkInfo(
    val label: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val permissions: Int,
    val icon: Bitmap?,
    val fileSize: Long,
    val fileName: String
)

/** Açylan APK-nyň ähli ýagdaýy we amallary. Hemmesi offline. */
class Session(private val context: Context, private val scope: CoroutineScope) {
    private val source = File(context.cacheDir, "source.apk")

    var originals by mutableStateOf(listOf<ApkEntry>())
        private set
    var info by mutableStateOf<ApkInfo?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    /** faýl = çalşyldy/goşuldy, null = pozuldy */
    val mods = mutableStateMapOf<String, File?>()

    var busyText by mutableStateOf("")
        private set
    private var savedMods by mutableStateOf(mapOf<String, File?>())
    val unsaved: Boolean get() = mods.toMap() != savedMods
    var output by mutableStateOf<Uri?>(null)
    var fromInstalled = false
    var query by mutableStateOf("")
    var sort by mutableStateOf(0)
    val scroll = HashMap<String, androidx.compose.foundation.lazy.LazyListState>()
    private fun resetView() { savedMods = emptyMap(); output = null; query = ""; sort = 0; scroll.clear() }

    val loaded: Boolean get() = info != null

    val rows: List<FileRow> by derivedStateOf {
        val names = HashSet<String>()
        val result = ArrayList<FileRow>()
        for (e in originals) {
            names.add(e.name)
            val changed = e.name in mods
            val f = mods[e.name]
            result.add(
                FileRow(
                    e.name,
                    f?.length() ?: e.size,
                    if (!changed) Status.ORIGINAL else if (f == null) Status.DELETED else Status.MODIFIED
                )
            )
        }
        for ((n, f) in mods) if (n !in names && f != null) result.add(FileRow(n, f.length(), Status.ADDED))
        result
    }

    val changes: List<FileRow> by derivedStateOf { rows.filter { it.status != Status.ORIGINAL } }

    private fun origNames(): Set<String> = originals.mapTo(HashSet()) { it.name }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    private fun task(done: String? = null, after: (() -> Unit)? = null, work: () -> Unit) {
        scope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) { work() }
                done?.let { toast(it) }
                after?.invoke()
            } catch (e: Exception) {
                toast("Ýalňyşlyk: ${e.message}")
            }
            busy = false
            busyText = ""
        }
    }

    fun displayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (e: Exception) {
        null
    }

    private fun temp(): File = File.createTempFile("mod", null, context.cacheDir)

    private fun copyFromUri(uri: Uri, to: File) {
        context.contentResolver.openInputStream(uri)!!.use { i -> to.outputStream().use { i.copyTo(it) } }
    }

    private fun setMod(name: String, file: File) {
        val old = mods[name]
        mods[name] = file
        old?.delete()
    }

    fun open(name: String): InputStream {
        mods[name]?.let { return it.inputStream() }
        val zip = ZipFile(source)
        val entry = zip.getEntry(name)
        if (entry == null) {
            zip.close()
            throw FileNotFoundException(name)
        }
        return object : FilterInputStream(zip.getInputStream(entry)) {
            override fun close() { super.close(); zip.close() }
        }
    }

    // ---------- APK açmak / ýapmak ----------

    fun load(uri: Uri) = task {
        busyText = "APK okalýar…"
        val tmp = File(context.cacheDir, "incoming.apk")
        copyFromUri(uri, tmp)
        val list = ZipFile(tmp).use { z ->
            z.entries().toList().filter { !it.isDirectory }
                .map { ApkEntry(it.name, it.size, it.compressedSize) }
                .distinctBy { it.name }
        }
        if (list.isEmpty()) throw IllegalStateException("Faýl boş ýa-da APK däl")
        tmp.copyTo(source, overwrite = true)
        tmp.delete()
        val parsed = readInfo(source, displayName(uri) ?: "app.apk")
        mods.values.forEach { it?.delete() }
        mods.clear()
        resetView()
        fromInstalled = uri.scheme == "file"
        info = parsed
        originals = list
    }

    fun closeApk() {
        resetView()
        mods.values.forEach { it?.delete() }
        mods.clear()
        originals = emptyList()
        info = null
    }

    private fun readInfo(file: File, fileName: String): ApkInfo {
        val pm = context.packageManager
        val pi = pm.getPackageArchiveInfo(file.path, PackageManager.GET_PERMISSIONS)
        val ai = pi?.applicationInfo
        if (ai != null) {
            ai.sourceDir = file.path
            ai.publicSourceDir = file.path
        }
        val icon = try { ai?.loadIcon(pm)?.toBitmap(192, 192) } catch (e: Throwable) { null }
        val label = try { ai?.loadLabel(pm)?.toString() } catch (e: Throwable) { null }
        return ApkInfo(
            label = label ?: fileName.removeSuffix(".apk"),
            packageName = pi?.packageName ?: "—",
            versionName = pi?.versionName ?: "—",
            versionCode = pi?.longVersionCode ?: 0L,
            minSdk = ai?.minSdkVersion ?: 0,
            targetSdk = ai?.targetSdkVersion ?: 0,
            permissions = pi?.requestedPermissions?.size ?: 0,
            icon = icon,
            fileSize = file.length(),
            fileName = fileName
        )
    }

    // ---------- Faýl amallary ----------

    fun saveText(name: String, text: String, charset: java.nio.charset.Charset = Charsets.UTF_8): File {
        val f = temp()
        f.writeBytes(text.toByteArray(charset))
        setMod(name, f)
        toast("Saklandy")
        return f
    }

    fun saveBytes(name: String, bytes: ByteArray) {
        val f = temp()
        f.writeBytes(bytes)
        setMod(name, f)
        toast("Saklandy")
    }

    fun replaceWith(name: String, uri: Uri) = task("Faýl çalşyldy") {
        val f = temp()
        copyFromUri(uri, f)
        setMod(name, f)
    }

    fun addFile(path: String, uri: Uri) {
        val n = path.trim().trimStart('/')
        if (n.isEmpty() || n.endsWith("/")) {
            toast("Faýl ýoly nädogry")
            return
        }
        task("Faýl goşuldy") {
            val f = temp()
            copyFromUri(uri, f)
            setMod(n, f)
        }
    }

    fun rename(old: String, newName: String, onDone: () -> Unit) {
        val n = newName.trim().trimStart('/')
        if (n.isEmpty() || n.endsWith("/") || n == old) {
            toast("Täze ad nädogry")
            return
        }
        if (rows.any { it.name == n && it.status != Status.DELETED }) {
            toast("Bu ady bolan faýl eýýäm bar")
            return
        }
        task("Ady üýtgedildi", onDone) {
            val f = temp()
            open(old).use { i -> f.outputStream().use { i.copyTo(it) } }
            setMod(n, f)
            if (old in origNames()) {
                mods[old]?.delete()
                mods[old] = null
            } else mods.remove(old)?.delete()
        }
    }

    fun delete(name: String) {
        if (name in origNames()) {
            mods[name]?.delete()
            mods[name] = null
        } else mods.remove(name)?.delete()
    }

    /** Üýtgeşmäni yzyna gaýtarýar (pozulany dikeldýär, goşulany aýyrýar) */
    fun revert(name: String) { mods.remove(name)?.delete() }

    fun revertAll() {
        mods.values.forEach { it?.delete() }
        mods.clear()
    }

    fun export(uri: Uri, name: String) = task("Telefona ýazdyryldy") {
        context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> open(name).use { it.copyTo(out) } }
    }

    fun saveApk(uri: Uri) = task("Täze APK taýýar") {
        val work = File(context.cacheDir, "work.apk")
        val result = File(context.cacheDir, "signed.apk")
        busyText = "APK gurulýar we gol çekilýär…"
        val snapshot = mods.toMap()
        buildApk(source, snapshot, work, result)
        busyText = "Telefona ýazylýar…"
        context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> result.inputStream().use { it.copyTo(out) } }
        savedMods = snapshot
        output = uri
        work.delete()
        result.delete()
    }
}
