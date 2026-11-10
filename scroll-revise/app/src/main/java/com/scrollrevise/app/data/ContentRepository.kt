package com.scrollrevise.app.data

import android.content.Context
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Loads the built-in sample packs (assets/packs, with pictures in assets/packs/images) and any
 * packs you've imported. Imported packs live in app storage: packs/<id>.json, plus packs/<id>/…
 * for pictures when the pack was imported as a .zip.
 */
class ContentRepository(private val context: Context) {

    private var cache: List<Pack>? = null

    fun allPacks(): List<Pack> = cache ?: load().also { cache = it }

    private fun load(): List<Pack> {
        val packs = ArrayList<Pack>()
        val assetNames = context.assets.list("packs").orEmpty().filter { it.endsWith(".json") }.sorted()
        for (name in assetNames) {
            runCatching {
                val text = context.assets.open("packs/$name").bufferedReader().use { it.readText() }
                PackParser.parse(text, builtIn = true, imageRoot = "asset:packs/")
            }.onSuccess(packs::add).onFailure { Log.w(TAG, "Bad built-in pack $name", it) }
        }
        val files = importedDir().listFiles { f -> f.isFile && f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }
        for (file in files) {
            val imageRoot = "file:" + File(importedDir(), file.name.removeSuffix(".json")).absolutePath + "/"
            runCatching { PackParser.parse(file.readText(), builtIn = false, imageRoot = imageRoot) }
                .onSuccess(packs::add).onFailure { Log.w(TAG, "Bad imported pack ${file.name}", it) }
        }
        return packs.distinctBy { it.id }
    }

    /**
     * Validates and saves a pack: either a .json file, or a .zip holding one .json plus its pictures.
     * Re-importing a pack with the same id replaces it (progress is kept).
     */
    fun importPack(bytes: ByteArray): Pack {
        val isZip = bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        return if (isZip) importZip(bytes) else save(String(bytes, Charsets.UTF_8), emptyMap())
    }

    private fun importZip(bytes: ByteArray): Pack {
        val entries = LinkedHashMap<String, ByteArray>()
        var total = 0L
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = entry.name.replace('\\', '/').trimStart('/')
                val fileName = name.substringAfterLast('/')
                if (name.startsWith("__MACOSX/") || fileName.startsWith(".")) continue
                if (name.split('/').any { it == ".." }) continue
                val data = readLimited(zip, MAX_UNZIPPED_BYTES - total)
                total += data.size
                entries[name] = data
            }
        }
        val jsonName = entries.keys.filter { it.endsWith(".json", ignoreCase = true) }
            .minByOrNull { it.count { c -> c == '/' } }
            ?: throw PackFormatException("There's no .json pack file inside that zip.")
        val folder = jsonName.substringBeforeLast('/', "")
        val images = entries.filterKeys { it != jsonName && it.substringAfterLast('.').lowercase() in IMAGE_TYPES }
            .mapNotNull { (name, data) ->
                val relative = if (folder.isEmpty()) name else name.removePrefix("$folder/").takeIf { it != name }
                relative?.let { it to data }
            }.toMap()
        return save(String(entries.getValue(jsonName), Charsets.UTF_8), images)
    }

    private fun save(json: String, images: Map<String, ByteArray>): Pack {
        val parsed = PackParser.parse(json, builtIn = false)
        if (allPacks().any { it.builtIn && it.id == parsed.id }) {
            throw PackFormatException("The id \"${parsed.id}\" is used by a built-in sample pack. Give your pack a different \"id\".")
        }
        val dir = File(importedDir(), parsed.id)
        if (images.isNotEmpty() || dir.exists()) {
            dir.deleteRecursively()
            for ((relative, data) in images) {
                val out = File(dir, relative)
                if (!out.canonicalPath.startsWith(dir.canonicalPath + File.separator)) continue
                out.parentFile?.mkdirs()
                out.writeBytes(data)
            }
        }
        File(importedDir(), "${parsed.id}.json").writeText(json)
        cache = null
        return allPacks().first { it.id == parsed.id }
    }

    fun deletePack(id: String) {
        File(importedDir(), "$id.json").delete()
        File(importedDir(), id).deleteRecursively()
        cache = null
    }

    private fun importedDir() = File(context.filesDir, "packs").apply { mkdirs() }

    private fun readLimited(input: InputStream, limit: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var read = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            read += n
            if (read > limit) throw PackFormatException("That zip is too big (max 25 MB once unpacked).")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private companion object {
        const val TAG = "ContentRepository"
        const val MAX_UNZIPPED_BYTES = 25L * 1024 * 1024
        val IMAGE_TYPES = setOf("gif", "png", "jpg", "jpeg", "webp")
    }
}
