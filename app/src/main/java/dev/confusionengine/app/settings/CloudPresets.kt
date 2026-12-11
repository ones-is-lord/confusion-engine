package dev.confusionengine.app.settings

/**
 * Known OpenAI-compatible image endpoints. These are starting points, not
 * guarantees: providers move models and change prices, so the fields stay
 * editable and the UI asks you to run a real test render.
 */
data class CloudPreset(
    val id: String,
    val label: String,
    val baseUrl: String,
    val model: String,
    val note: String,
)

object CloudPresets {
    val all = listOf(
        CloudPreset(
            id = "openai",
            label = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            model = "gpt-image-1",
            note = "Paid. Accepts 1024×1024, 1024×1536 and 1536×1024.",
        ),
        CloudPreset(
            id = "deepinfra",
            label = "DeepInfra",
            baseUrl = "https://api.deepinfra.com/v1/openai",
            model = "black-forest-labs/FLUX-1-schnell",
            note = "OpenAI-compatible images endpoint. Free credits on sign-up, then billed.",
        ),
        CloudPreset(
            id = "together",
            label = "Together",
            baseUrl = "https://api.together.xyz/v1",
            model = "black-forest-labs/FLUX.1-schnell-Free",
            note = "Has a free tier on selected FLUX models, rate limited.",
        ),
        CloudPreset(
            id = "siliconflow",
            label = "SiliconFlow",
            baseUrl = "https://api.siliconflow.com/v1",
            model = "Kwai-Kolors/Kolors",
            note = "Free tier on some models, then billed.",
        ),
    )

    val custom = CloudPreset(
        id = "custom",
        label = "Custom",
        baseUrl = "",
        model = "",
        note = "Any provider that implements POST /images/generations.",
    )
}
