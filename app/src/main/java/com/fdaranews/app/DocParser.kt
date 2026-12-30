package com.fdaranews.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import org.xml.sax.InputSource
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.StringReader
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

data class UploadedDoc(
    val id: String,
    val name: String,
    val format: String, // "DOCX" or "TXT"
    val addedAtMillis: Long,
    val paragraphs: List<String>,
)

object DocParser {
    const val MAX_FILE_BYTES = 10 * 1024 * 1024 // 10 MB cap
    const val MAX_XML_BYTES = 15 * 1024 * 1024  // 15 MB expanded XML cap (zip-bomb guard)

    fun extractParagraphsFromTxt(text: String): List<String> {
        val norm = text.replace("\r\n", "\n").replace("\r", "\n")
        val blocks = norm.split(Regex("""\n\s*\n+"""))
        val out = ArrayList<String>()
        for (b in blocks) {
            val lines = b.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            if (lines.size > 1 && lines.all { it.length < 140 }) {
                for (l in lines) out.add(l)
            } else {
                out.add(lines.joinToString(" "))
            }
        }
        return out.filter { it.isNotBlank() }
    }

    /** Extracts paragraph text from a DOCX input stream (ZIP containing word/document.xml). */
    fun extractParagraphsFromDocx(input: InputStream): List<String> {
        var xmlBytes: ByteArray? = null
        ZipInputStream(input).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = zis.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_XML_BYTES) {
                            throw IllegalStateException("DOCX content exceeds size limit")
                        }
                        out.write(buf, 0, n)
                    }
                    xmlBytes = out.toByteArray()
                    break
                }
            }
        }
        val bytes = xmlBytes ?: throw IllegalArgumentException("Not a valid DOCX file (missing word/document.xml)")
        return parseWordDocumentXml(bytes.toString(Charsets.UTF_8))
    }

    /** Parses OOXML word/document.xml into non-empty paragraphs with XXE disabled. */
    fun parseWordDocumentXml(xml: String): List<String> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        try { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) } catch (_: Exception) {}
        try { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) } catch (_: Exception) {}
        try { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) } catch (_: Exception) {}
        val builder = factory.newDocumentBuilder()
        builder.setErrorHandler(null)
        val doc = builder.parse(InputSource(StringReader(xml.trim().removePrefix("\uFEFF"))))
        val pNodes = doc.getElementsByTagName("w:p")
        val out = ArrayList<String>()
        for (i in 0 until pNodes.length) {
            val pEl = pNodes.item(i) as? org.w3c.dom.Element ?: continue
            val tNodes = pEl.getElementsByTagName("w:t")
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent ?: "")
            }
            val cleaned = sb.toString().replace(Regex("""\s+"""), " ").trim()
            if (cleaned.isNotEmpty()) out.add(cleaned)
        }
        return out
    }

    /** Reads a DOCX or TXT file from a content URI via ContentResolver. */
    fun readFromUri(context: Context, uri: Uri): UploadedDoc {
        val name = queryDisplayName(context, uri) ?: "document.txt"
        val lower = name.lowercase(Locale.US)
        val mime = context.contentResolver.getType(uri)?.lowercase(Locale.US).orEmpty()
        val isDocx = lower.endsWith(".docx") || mime.contains("wordprocessingml")
        val isTxt = lower.endsWith(".txt") || mime == "text/plain"
        if (!isDocx && !isTxt) {
            throw IllegalArgumentException("Unsupported format. Please select a .docx or .txt file.")
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_FILE_BYTES) throw IllegalStateException("File exceeds 10 MB limit")
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: throw IllegalStateException("Could not open selected file")

        val paras = if (isDocx) {
            extractParagraphsFromDocx(bytes.inputStream())
        } else {
            extractParagraphsFromTxt(bytes.toString(Charsets.UTF_8))
        }
        if (paras.isEmpty()) throw IllegalArgumentException("No readable text found in " + name)
        val id = Feeds.itemId(name + ":" + System.currentTimeMillis(), name)
        return UploadedDoc(
            id = id,
            name = name,
            format = if (isDocx) "DOCX" else "TXT",
            addedAtMillis = System.currentTimeMillis(),
            paragraphs = paras,
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }
}

class UploadedDocsStore(private val dir: File) {
    init { if (!dir.exists()) dir.mkdirs() }

    @Synchronized
    fun list(): List<UploadedDoc> {
        val files = dir.listFiles { f -> f.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { f ->
            try {
                val o = JSONObject(f.readText())
                val arr = o.optJSONArray("paragraphs") ?: JSONArray()
                UploadedDoc(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    format = o.optString("format", "TXT"),
                    addedAtMillis = o.optLong("addedAt"),
                    paragraphs = List(arr.length()) { arr.optString(it) },
                )
            } catch (_: Exception) { null }
        }.sortedByDescending { it.addedAtMillis }
    }

    @Synchronized
    fun save(doc: UploadedDoc) {
        val o = JSONObject()
            .put("id", doc.id)
            .put("name", doc.name)
            .put("format", doc.format)
            .put("addedAt", doc.addedAtMillis)
            .put("paragraphs", JSONArray(doc.paragraphs))
        File(dir, doc.id + ".json").writeText(o.toString())
    }

    @Synchronized
    fun delete(id: String) {
        File(dir, id + ".json").delete()
    }

    @Synchronized
    fun clear() {
        dir.listFiles()?.forEach { try { it.delete() } catch (_: Exception) {} }
    }

    companion object {
        fun forContext(context: Context): UploadedDocsStore =
            UploadedDocsStore(File(context.applicationContext.filesDir, "uploaded_docs"))
    }
}
