package dev.confusionengine.app.device

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import java.io.File

enum class DeviceTier { LIMITED, MODERATE, CAPABLE, STRONG }

data class DeviceProfile(
    val totalRamMb: Int,
    val availableRamMb: Int,
    val cores: Int,
    val soc: String,
    val sdk: Int,
    val abi: String,
    val freeStorageMb: Long,
)

/**
 * A concrete, pre-flight answer to "will this run, how long, how good".
 * The UI shows all four numbers before Generate is enabled.
 */
data class GenerationPlan(
    val tier: DeviceTier,
    val modelLabel: String,
    val modelSizeMb: Int,
    val width: Int,
    val height: Int,
    val steps: Int,
    val guidance: Float,
    val batch: Int,
    val secondsPerImage: Int,
    val qualityStars: Int,
    val qualityLabel: String,
    val storageNeededMb: Int,
    val note: String,
)

object DeviceAdvisor {

    fun scan(context: Context): DeviceProfile {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
        val stat = StatFs(context.filesDir.absolutePath)

        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL
        } else {
            Build.HARDWARE
        }

        return DeviceProfile(
            totalRamMb = (memoryInfo.totalMem / (1024 * 1024)).toInt(),
            availableRamMb = (memoryInfo.availMem / (1024 * 1024)).toInt(),
            cores = Runtime.getRuntime().availableProcessors(),
            soc = soc,
            sdk = Build.VERSION.SDK_INT,
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            freeStorageMb = stat.availableBytes / (1024 * 1024),
        )
    }

    fun tier(profile: DeviceProfile): DeviceTier = when {
        profile.totalRamMb < 3800 -> DeviceTier.LIMITED
        profile.totalRamMb < 6000 -> DeviceTier.MODERATE
        profile.totalRamMb < 9000 -> DeviceTier.CAPABLE
        else -> DeviceTier.STRONG
    }

    fun recommend(profile: DeviceProfile): GenerationPlan {
        val tier = tier(profile)
        val plan = when (tier) {
            DeviceTier.LIMITED -> GenerationPlan(
                tier = tier,
                modelLabel = "SD 1.5 · int8 ONNX",
                modelSizeMb = 900,
                width = 512, height = 512,
                steps = 14, guidance = 6.5f, batch = 1,
                secondsPerImage = 80,
                qualityStars = 2,
                qualityLabel = "Draft",
                storageNeededMb = 1100,
                note = "Runs, but slowly. If you have a PC, the BYOK remote mode is much better here.",
            )
            DeviceTier.MODERATE -> GenerationPlan(
                tier = tier,
                modelLabel = "SD 1.5 · int8 ONNX",
                modelSizeMb = 900,
                width = 512, height = 512,
                steps = 20, guidance = 7.0f, batch = 1,
                secondsPerImage = 50,
                qualityStars = 3,
                qualityLabel = "Solid",
                storageNeededMb = 1100,
                note = "The reliable baseline. Keep to 512² and one image per run.",
            )
            DeviceTier.CAPABLE -> GenerationPlan(
                tier = tier,
                modelLabel = "SD 1.5 · fp16 ONNX",
                modelSizeMb = 1700,
                width = 512, height = 768,
                steps = 24, guidance = 7.0f, batch = 2,
                secondsPerImage = 28,
                qualityStars = 4,
                qualityLabel = "Great",
                storageNeededMb = 2000,
                note = "Portrait and landscape work. Two images at a time is fine.",
            )
            DeviceTier.STRONG -> GenerationPlan(
                tier = tier,
                modelLabel = "SD 1.5 · fp16 ONNX",
                modelSizeMb = 1700,
                width = 512, height = 768,
                steps = 28, guidance = 7.0f, batch = 3,
                secondsPerImage = 18,
                qualityStars = 5,
                qualityLabel = "Excellent",
                storageNeededMb = 2000,
                note = "Headroom for portrait/landscape and batches of three. SDXL is still not recommended on phones.",
            )
        }

        if (profile.freeStorageMb < plan.storageNeededMb + 500) {
            return plan.copy(
                note = "Only ${profile.freeStorageMb} MB free. Free up space first — " +
                    "a model needs about ${plan.storageNeededMb} MB.",
                batch = 1,
            )
        }
        if (profile.availableRamMb < 1500) {
            return plan.copy(
                note = "Low free RAM right now. Close other apps, or use remote mode.",
                batch = 1,
            )
        }
        return plan
    }

    fun bytesToMb(bytes: Long): Long = bytes / (1024 * 1024)
}
