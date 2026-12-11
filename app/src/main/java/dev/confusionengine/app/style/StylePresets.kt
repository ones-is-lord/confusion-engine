package dev.confusionengine.app.style

/**
 * Styles are deliberately few and tightly specified. Locking the look (base
 * checkpoint + fixed prompt fragments + fixed sampler settings) is what makes
 * generation both consistent and cheap enough for a phone.
 */
data class StylePreset(
    val id: String,
    val label: String,
    val positive: String,
    val negative: String,
    val steps: Int,
    val guidance: Float,
)

data class SizePreset(val label: String, val width: Int, val height: Int)

object StylePresets {

    val sizes = listOf(
        SizePreset("Square 512", 512, 512),
        SizePreset("Portrait 512x768", 512, 768),
        SizePreset("Landscape 768x512", 768, 512),
    )

    val all = listOf(
        StylePreset(
            id = "anime_cel",
            label = "Anime / Cel",
            positive = "masterpiece, best quality, anime illustration, clean cel shading, " +
                "crisp lineart, vibrant flat colors, detailed expressive eyes, " +
                "professional key visual",
            negative = "3d, realistic, photorealistic, sketch, messy lines, washed out colors, " +
                "oversaturated, dull",
            steps = 28,
            guidance = 7.0f,
        ),
        StylePreset(
            id = "manga_ink",
            label = "Manga / Ink",
            positive = "masterpiece, best quality, black and white manga illustration, " +
                "confident ink linework, screentone shading, high contrast, " +
                "dynamic composition, cross-hatching",
            negative = "color, colored, 3d, photorealistic, soft airbrush, muddy grays, " +
                "low contrast",
            steps = 28,
            guidance = 7.5f,
        ),
        StylePreset(
            id = "american_comic",
            label = "American Comic",
            positive = "masterpiece, best quality, american comic book art, bold ink outlines, " +
                "flat cel colors, halftone dot shading, dramatic lighting, " +
                "dynamic heroic composition",
            negative = "anime, manga, 3d, photorealistic, pastel, watercolor, " +
                "thin lines, washed out",
            steps = 30,
            guidance = 7.5f,
        ),
        StylePreset(
            id = "illustration",
            label = "Illustration",
            positive = "masterpiece, best quality, digital illustration, painterly rendering, " +
                "soft cinematic lighting, detailed shading, concept art, " +
                "rich color grading",
            negative = "3d render, photorealistic, photo, flat cel shading, sketch, " +
                "muddy colors",
            steps = 30,
            guidance = 7.0f,
        ),
    )

    fun byId(id: String): StylePreset = all.firstOrNull { it.id == id } ?: all.first()
}
