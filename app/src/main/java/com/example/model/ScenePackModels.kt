package com.example.model

/**
 * 10 standardized scene categories for the expandable Scene Pack architecture.
 */
enum class SceneCategory(val displayName: String) {
    CITY_URBAN("City & Urban"),
    TOWN_VILLAGE("Town & Village"),
    NATURE_ADVENTURE("Nature & Adventure"),
    INDOOR_COMMERCIAL("Indoor & Commercial"),
    FANTASY_MEDIEVAL("Fantasy & Medieval"),
    SCIFI_FUTURISTIC("Sci-Fi & Futuristic"),
    SPORTS_RECREATION("Sports & Recreation"),
    TRANSPORTATION("Transportation"),
    EDUCATION("Education"),
    SPECIAL("Special Environments")
}

enum class SceneComplexity(val displayName: String) {
    LOW("Lite"),
    MEDIUM("Balanced"),
    HIGH("Detailed")
}

enum class SceneFilterMode(val displayName: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    RECENT("Recent")
}

/**
 * Declarative modular scene pack entry.
 * New environments can be registered dynamically via ScenePackRegistry.register()
 * without modifying the renderer or scene manager.
 */
data class ScenePackEntry(
    val id: String,
    val name: String,
    val description: String,
    val category: SceneCategory,
    val basePreset: EnvironmentPreset,
    val defaultLighting: LightingPreset,
    val defaultWeather: WeatherPreset = WeatherPreset.CLEAR,
    val skyTopHex: String,
    val horizonHex: String,
    val groundHex: String,
    val accentHex: String,
    val defaultProps: List<SceneProp> = emptyList(),
    val defaultCameraDistance: Float = 9.5f,
    val fogDensity: Float = 0.012f,
    val complexity: SceneComplexity = SceneComplexity.MEDIUM,
    val tags: List<String> = emptyList(),
    val isBuiltin: Boolean = true
)
