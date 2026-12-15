package com.example.model

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Reusable saved actor template stored offline so creators can reuse dressed-up
 * characters (outfit, colors, hair, accessories, held prop, voice, prosody)
 * across multiple projects.
 */
data class SavedActorTemplate(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val profile: CharacterProfile,
    val savedAtMs: Long = System.currentTimeMillis()
)

/**
 * Offline Episode Series grouping multiple story projects under a shared cast
 * and intro/outro template.
 */
data class EpisodeSeries(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val introTemplate: String = "",
    val outroTemplate: String = "",
    val sharedActorIds: List<String> = emptyList(),
    val episodeProjectIds: List<String> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Lightweight 100% offline JSON persistence store for Reusable Actor Library
 * and Episode Series Manager (zero cloud cost, no login required).
 */
class LocalCreatorLibraryStore(private val storageDir: File) {

    constructor(context: Context) : this(File(context.filesDir, "creator_library"))

    private val actorsFile: File get() = File(storageDir, "actor_library.json")
    private val seriesFile: File get() = File(storageDir, "episode_series.json")

    init {
        storageDir.mkdirs()
    }

    fun loadSavedActors(): List<SavedActorTemplate> {
        if (!actorsFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(actorsFile.readText())
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("displayName").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val accNames = obj.optJSONArray("accessories")?.let { a ->
                    (0 until a.length()).mapNotNull { idx ->
                        runCatching { AccessoryType.valueOf(a.getString(idx)) }.getOrNull()
                    }
                }.orEmpty()
                val profile = CharacterProfile(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    name = name,
                    skinColorHex = obj.optString("skinColorHex", "#E8B892"),
                    hairColorHex = obj.optString("hairColorHex", "#231F20"),
                    eyeColorHex = obj.optString("eyeColorHex", "#1B2430"),
                    shirtColorHex = obj.optString("shirtColorHex", "#3A5AFE"),
                    pantsColorHex = obj.optString("pantsColorHex", "#253042"),
                    shoesColorHex = obj.optString("shoesColorHex", "#171B24"),
                    accessoryColorHex = obj.optString("accessoryColorHex", "#F2B85B"),
                    accentColorHex = obj.optString("accentColorHex", "#FFD166"),
                    hairStyle = runCatching { HairStyle.valueOf(obj.optString("hairStyle")) }.getOrDefault(HairStyle.SHORT),
                    accessory = runCatching { AccessoryType.valueOf(obj.optString("accessory")) }.getOrDefault(AccessoryType.NONE),
                    accessories = accNames,
                    outfitTop = runCatching { OutfitTopStyle.valueOf(obj.optString("outfitTop")) }.getOrDefault(OutfitTopStyle.T_SHIRT),
                    outfitBottom = runCatching { OutfitBottomStyle.valueOf(obj.optString("outfitBottom")) }.getOrDefault(OutfitBottomStyle.JEANS),
                    shoeStyle = runCatching { ShoeStyle.valueOf(obj.optString("shoeStyle")) }.getOrDefault(ShoeStyle.SNEAKERS),
                    heldProp = runCatching { HeldPropType.valueOf(obj.optString("heldProp")) }.getOrDefault(HeldPropType.NONE)
                )
                SavedActorTemplate(
                    id = profile.id,
                    displayName = name,
                    profile = profile,
                    savedAtMs = obj.optLong("savedAtMs", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveActor(template: SavedActorTemplate) {
        val current = loadSavedActors().filterNot { it.displayName.equals(template.displayName, ignoreCase = true) }
        val updated = listOf(template) + current
        val arr = JSONArray()
        for (item in updated) {
            val c = item.profile
            val accArr = JSONArray().apply { c.resolvedAccessories.forEach { put(it.name) } }
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("displayName", item.displayName)
                    put("savedAtMs", item.savedAtMs)
                    put("skinColorHex", c.skinColorHex)
                    put("hairColorHex", c.hairColorHex)
                    put("eyeColorHex", c.eyeColorHex)
                    put("shirtColorHex", c.shirtColorHex)
                    put("pantsColorHex", c.pantsColorHex)
                    put("shoesColorHex", c.shoesColorHex)
                    put("accessoryColorHex", c.accessoryColorHex)
                    put("accentColorHex", c.accentColorHex)
                    put("hairStyle", c.hairStyle.name)
                    put("accessory", c.accessory.name)
                    put("accessories", accArr)
                    put("outfitTop", c.outfitTop.name)
                    put("outfitBottom", c.outfitBottom.name)
                    put("shoeStyle", c.shoeStyle.name)
                    put("heldProp", c.heldProp.name)
                }
            )
        }
        storageDir.mkdirs()
        actorsFile.writeText(arr.toString())
    }

    fun deleteSavedActor(actorId: String) {
        val remaining = loadSavedActors().filterNot { it.id == actorId }
        val arr = JSONArray()
        for (item in remaining) {
            val c = item.profile
            val accArr = JSONArray().apply { c.resolvedAccessories.forEach { put(it.name) } }
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("displayName", item.displayName)
                    put("savedAtMs", item.savedAtMs)
                    put("skinColorHex", c.skinColorHex)
                    put("hairColorHex", c.hairColorHex)
                    put("eyeColorHex", c.eyeColorHex)
                    put("shirtColorHex", c.shirtColorHex)
                    put("pantsColorHex", c.pantsColorHex)
                    put("shoesColorHex", c.shoesColorHex)
                    put("accessoryColorHex", c.accessoryColorHex)
                    put("accentColorHex", c.accentColorHex)
                    put("hairStyle", c.hairStyle.name)
                    put("accessory", c.accessory.name)
                    put("accessories", accArr)
                    put("outfitTop", c.outfitTop.name)
                    put("outfitBottom", c.outfitBottom.name)
                    put("shoeStyle", c.shoeStyle.name)
                    put("heldProp", c.heldProp.name)
                }
            )
        }
        storageDir.mkdirs()
        actorsFile.writeText(arr.toString())
    }

    fun loadSeries(): List<EpisodeSeries> {
        if (!seriesFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(seriesFile.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val title = o.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                EpisodeSeries(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    title = title,
                    description = o.optString("description", ""),
                    introTemplate = o.optString("introTemplate", ""),
                    outroTemplate = o.optString("outroTemplate", ""),
                    sharedActorIds = o.optJSONArray("sharedActorIds")?.let { a ->
                        (0 until a.length()).map { a.getString(it) }
                    }.orEmpty(),
                    episodeProjectIds = o.optJSONArray("episodeProjectIds")?.let { a ->
                        (0 until a.length()).map { a.getString(it) }
                    }.orEmpty(),
                    updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveSeries(series: EpisodeSeries) {
        val current = loadSeries().filterNot { it.id == series.id }
        val updated = listOf(series) + current
        val arr = JSONArray()
        for (s in updated) {
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("description", s.description)
                    put("introTemplate", s.introTemplate)
                    put("outroTemplate", s.outroTemplate)
                    put("sharedActorIds", JSONArray(s.sharedActorIds))
                    put("episodeProjectIds", JSONArray(s.episodeProjectIds))
                    put("updatedAtMs", s.updatedAtMs)
                }
            )
        }
        storageDir.mkdirs()
        seriesFile.writeText(arr.toString())
    }
}
