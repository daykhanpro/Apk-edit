package com.beehepbe.apkeditor

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import java.io.File
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Date
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

private class Counter(out: OutputStream) : FilterOutputStream(out) {
    var count = 0L
    override fun write(b: Int) { out.write(b); count++ }
    override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); count += len }
}

private val oldSignature = Regex("META-INF/([^/]+\\.(SF|RSA|DSA|EC)|MANIFEST\\.MF)")

/** mods: faýl = çalşyldy ýa-da goşuldy, null = pozuldy */
fun buildApk(source: File, mods: Map<String, File?>, work: File, result: File) {
    val counter = Counter(work.outputStream().buffered())
    ZipFile(source).use { zip ->
        ZipOutputStream(counter).use { out ->
            fun put(name: String, stored: Boolean, size: Long, crcValue: Long, open: () -> InputStream) {
                val entry = ZipEntry(name)
                if (stored) {
                    // resources.arsc we .so faýllary deňlenen (aligned) bolmaly
                    entry.method = ZipEntry.STORED
                    entry.size = size
                    entry.compressedSize = size
                    entry.crc = crcValue
                    val align = if (name.endsWith(".so")) 16384 else 4
                    val start = counter.count + 30 + name.toByteArray().size + 6
                    val pad = ((align - start % align) % align).toInt()
                    val extra = ByteArray(6 + pad)
                    extra[0] = 0x35; extra[1] = 0xd9.toByte()
                    extra[2] = (2 + pad).toByte(); extra[3] = ((2 + pad) shr 8).toByte()
                    extra[4] = align.toByte(); extra[5] = (align shr 8).toByte()
                    entry.extra = extra
                }
                out.putNextEntry(entry)
                open().use { it.copyTo(out) }
                out.closeEntry()
            }

            val done = HashSet<String>()
            for (old in zip.entries()) {
                val name = old.name
                if (!done.add(name) || oldSignature.matches(name)) continue
                if (name in mods && mods[name] == null) continue
                val file = mods[name]
                put(
                    name,
                    old.method == ZipEntry.STORED,
                    file?.length() ?: old.size,
                    file?.let { crc(it) } ?: old.crc
                ) { file?.inputStream() ?: zip.getInputStream(old) }
            }
            // Täze goşulan faýllar
            for ((name, file) in mods) {
                if (file == null || name in done || oldSignature.matches(name)) continue
                val stored = name.endsWith(".so") || name == "resources.arsc"
                put(name, stored, file.length(), if (stored) crc(file) else 0L) { file.inputStream() }
            }
        }
    }
    sign(work, result)
}

private fun crc(file: File): Long {
    val crc = CRC32()
    file.inputStream().use { input ->
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            crc.update(buffer, 0, n)
        }
    }
    return crc.value
}

private fun sign(input: File, output: File) {
    val alias = "apk_editor"
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    if (!store.containsAlias(alias)) {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
            .setKeySize(2048)
            .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
            .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
            .setCertificateNotAfter(Date(System.currentTimeMillis() + 30L * 365 * 86_400_000))
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
            .apply { initialize(spec) }.generateKeyPair()
    }
    val signer = ApkSigner.SignerConfig.Builder(
        "editor",
        store.getKey(alias, null) as PrivateKey,
        listOf(store.getCertificate(alias) as X509Certificate)
    ).build()
    ApkSigner.Builder(listOf(signer))
        .setInputApk(input).setOutputApk(output)
        .setMinSdkVersion(29)
        .setV1SigningEnabled(false)
        .setV2SigningEnabled(true)
        .setV3SigningEnabled(true)
        .build().sign()
}
