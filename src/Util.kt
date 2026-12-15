package com.beehepbe.apkeditor

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

val textTypes = setOf("html", "htm", "js", "css", "json", "txt", "xml", "md", "properties", "svg", "csv", "version", "kt", "java", "yml", "yaml", "ini", "cfg", "smali")
val imageTypes = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
val audioTypes = setOf("mp3", "ogg", "wav", "m4a", "aac", "flac")

fun fmtSize(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "%.1f KB".format(n / 1024.0)
    n < 1024L * 1024 * 1024 -> "%.1f MB".format(n / 1048576.0)
    else -> "%.2f GB".format(n / 1073741824.0)
}

fun InputStream.readUpTo(max: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var total = 0
    while (total < max) {
        val n = read(buf, 0, minOf(buf.size, max - total))
        if (n < 0) break
        out.write(buf, 0, n)
        total += n
    }
    return out.toByteArray()
}

fun hexDump(b: ByteArray): String {
    val sb = StringBuilder()
    for (i in b.indices step 16) {
        sb.append("%06X  ".format(i))
        for (j in 0 until 16) {
            if (i + j < b.size) sb.append("%02X ".format(b[i + j].toInt() and 0xFF)) else sb.append("   ")
            if (j == 7) sb.append(' ')
        }
        sb.append(' ')
        for (j in 0 until minOf(16, b.size - i)) {
            val c = b[i + j].toInt() and 0xFF
            sb.append(if (c in 32..126) c.toChar() else '.')
        }
        sb.append('\n')
    }
    return sb.toString()
}

// ---------------- Binary XML (AXML) -> okalýan XML ----------------

fun isBinaryXml(b: ByteArray) =
    b.size > 8 && b[0] == 3.toByte() && b[1] == 0.toByte() && b[2] == 8.toByte() && b[3] == 0.toByte()

private fun readStringPool(buf: ByteBuffer, start: Int): List<String> {
    val headerSize = buf.getShort(start + 2).toInt() and 0xFFFF
    val count = buf.getInt(start + 8)
    val flags = buf.getInt(start + 16)
    val stringsStart = buf.getInt(start + 20)
    val utf8 = (flags and 0x100) != 0
    val out = ArrayList<String>(count)
    for (i in 0 until count) {
        val off = buf.getInt(start + headerSize + i * 4)
        var p = start + stringsStart + off
        if (utf8) {
            val first = buf.get(p).toInt() and 0xFF
            p += if ((first and 0x80) != 0) 2 else 1
            var blen = buf.get(p).toInt() and 0xFF
            if ((blen and 0x80) != 0) {
                blen = ((blen and 0x7F) shl 8) or (buf.get(p + 1).toInt() and 0xFF)
                p += 2
            } else p += 1
            out.add(String(buf.array(), p, blen, Charsets.UTF_8))
        } else {
            var len = buf.getShort(p).toInt() and 0xFFFF
            p += 2
            if ((len and 0x8000) != 0) {
                len = ((len and 0x7FFF) shl 16) or (buf.getShort(p).toInt() and 0xFFFF)
                p += 2
            }
            out.add(String(buf.array(), p, len * 2, Charsets.UTF_16LE))
        }
    }
    return out
}

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun axmlValue(raw: Int, type: Int, data: Int, str: (Int) -> String): String {
    if (raw >= 0) return str(raw)
    return when (type) {
        0x03 -> str(data)
        0x01 -> "@0x%08x".format(data)
        0x02 -> "?0x%08x".format(data)
        0x04 -> java.lang.Float.intBitsToFloat(data).toString()
        0x10 -> data.toString()
        0x11 -> "0x%x".format(data)
        0x12 -> if (data != 0) "true" else "false"
        in 0x1c..0x1f -> "#%08x".format(data)
        else -> "0x%x".format(data)
    }
}

fun decodeAxml(data: ByteArray): String {
    val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    var strings = emptyList<String>()
    fun str(i: Int) = if (i < 0 || i >= strings.size) "" else strings[i]
    val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
    val prefixes = HashMap<Int, String>()
    val pending = ArrayList<Pair<String, String>>()
    var depth = 0
    var pos = 8
    while (pos + 8 <= data.size) {
        val type = buf.getShort(pos).toInt() and 0xFFFF
        val size = buf.getInt(pos + 4)
        if (size <= 0) break
        when (type) {
            0x0001 -> strings = readStringPool(buf, pos)
            0x0100 -> {
                val uriIdx = buf.getInt(pos + 20)
                val prefix = str(buf.getInt(pos + 16))
                prefixes[uriIdx] = prefix
                pending.add(prefix to str(uriIdx))
            }
            0x0102 -> {
                val indent = "    ".repeat(depth)
                sb.append(indent).append('<').append(str(buf.getInt(pos + 20)))
                for ((p, u) in pending) sb.append("\n").append(indent).append("    xmlns:").append(p).append("=\"").append(esc(u)).append('"')
                pending.clear()
                val attrStart = buf.getShort(pos + 24).toInt() and 0xFFFF
                val attrCount = buf.getShort(pos + 28).toInt() and 0xFFFF
                for (k in 0 until attrCount) {
                    val a = pos + 16 + attrStart + k * 20
                    val nsIdx = buf.getInt(a)
                    val prefix = if (nsIdx >= 0) prefixes[nsIdx] else null
                    val name = (if (prefix != null) "$prefix:" else "") + str(buf.getInt(a + 4)).ifEmpty { "?" }
                    val value = axmlValue(buf.getInt(a + 8), buf.get(a + 15).toInt() and 0xFF, buf.getInt(a + 16)) { str(it) }
                    sb.append("\n").append(indent).append("    ").append(name).append("=\"").append(esc(value)).append('"')
                }
                sb.append(">\n")
                depth++
            }
            0x0103 -> {
                depth = maxOf(0, depth - 1)
                sb.append("    ".repeat(depth)).append("</").append(str(buf.getInt(pos + 20))).append(">\n")
            }
            0x0104 -> sb.append("    ".repeat(depth)).append(esc(str(buf.getInt(pos + 16)))).append('\n')
        }
        pos += size
    }
    return sb.toString()
}
