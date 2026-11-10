package com.scrollrevise.app.data

import android.content.Context
import android.util.Log
import java.io.File

/** Loads the built-in sample packs (assets/packs) and any packs you've imported (stored in app files). */
class ContentRepository(private val context: Context) {

    private var cache: List<Pack>? = null

    fun allPacks(): List<Pack> = cache ?: load().also { cache = it }

    private fun load(): List<Pack> {
        val packs = ArrayList<Pack>()
        val assetNames = context.assets.list("packs").orEmpty().filter { it.endsWith(".json") }.sorted()
        for (name in assetNames) {
            runCatching {
                val text = context.assets.open("packs/$name").bufferedReader().use { it.readText() }
                PackParser.parse(text, builtIn = true)
            }.onSuccess(packs::add).onFailure { Log.w(TAG, "Bad built-in pack $name", it) }
        }
        val files = importedDir().listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }
        for (file in files) {
            runCatching { PackParser.parse(file.readText(), builtIn = false) }
                .onSuccess(packs::add).onFailure { Log.w(TAG, "Bad imported pack ${file.name}", it) }
        }
        return packs.distinctBy { it.id }
    }

    /** Validates and saves a pack. Re-importing a pack with the same id replaces it (progress is kept). */
    fun importPack(json: String): Pack {
        val pack = PackParser.parse(json, builtIn = false)
        if (allPacks().any { it.builtIn && it.id == pack.id }) {
            throw PackFormatException("The id \"${pack.id}\" is used by a built-in sample pack. Give your pack a different \"id\".")
        }
        File(importedDir(), "${pack.id}.json").writeText(json)
        cache = null
        return pack
    }

    fun deletePack(id: String) {
        File(importedDir(), "$id.json").delete()
        cache = null
    }

    private fun importedDir() = File(context.filesDir, "packs").apply { mkdirs() }

    private companion object {
        const val TAG = "ContentRepository"
    }
}
