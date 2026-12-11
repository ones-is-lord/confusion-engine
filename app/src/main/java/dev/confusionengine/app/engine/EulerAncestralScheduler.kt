package dev.confusionengine.app.engine

import java.util.Random
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Euler ancestral sampler, matching diffusers' `EulerAncestralDiscreteScheduler`
 * with the SD1.5 scaled-linear beta schedule.
 *
 * Works for classic SD1.5 (20-30 steps, CFG 7) and for SD-Turbo style models
 * (1-4 steps, CFG 1). LCM models need different math; see README.
 */
class EulerAncestralScheduler(private val numTrainTimesteps: Int = 1000) {

    data class Schedule(val timesteps: FloatArray, val sigmas: FloatArray)

    private val trainSigmas: FloatArray = FloatArray(numTrainTimesteps + 1).also { arr ->
        val betaStart = sqrt(0.00085f)
        val betaEnd = sqrt(0.012f)
        var cumulativeAlpha = 1.0f
        for (i in 0 until numTrainTimesteps) {
            val t = i.toFloat() / (numTrainTimesteps - 1)
            val beta = (betaStart + (betaEnd - betaStart) * t).let { it * it }
            cumulativeAlpha *= (1f - beta)
            arr[i] = sqrt((1f - cumulativeAlpha) / cumulativeAlpha)
        }
        arr[numTrainTimesteps] = 0f
    }

    /**
     * Diffusers uses the largest training sigma here (roughly 14.6 for SD1.5),
     * not sigmas[0]. Using the small t=0 value starts txt2img from almost-clean
     * latents and produces noisy or frozen images.
     */
    val initNoiseSigma: Float get() = trainSigmas.maxOrNull() ?: 1f

    fun schedule(steps: Int): Schedule {
        require(steps >= 1) { "steps must be >= 1" }
        // Diffusers' default "linspace" spacing:
        //   timesteps = linspace(0, 999, steps)[::-1]
        // so the first timestep is 999 and the last is 0. The timesteps are
        // floats (not integers), so interpolate the training sigmas exactly the
        // way np.interp does upstream instead of rounding to an integer index.
        val timesteps = FloatArray(steps) { i ->
            if (steps == 1) 0f
            else (numTrainTimesteps - 1).toFloat() * (steps - 1 - i) / (steps - 1)
        }
        val sigmas = FloatArray(steps + 1)
        for (i in 0 until steps) sigmas[i] = sigmaAt(timesteps[i])
        sigmas[steps] = 0f
        return Schedule(timesteps, sigmas)
    }

    /** Linear interpolation over the ascending training sigmas (np.interp). */
    private fun sigmaAt(timestep: Float): Float {
        val lower = floor(timestep).toInt().coerceIn(0, numTrainTimesteps - 1)
        val upper = (lower + 1).coerceAtMost(numTrainTimesteps - 1)
        val fraction = timestep - lower
        return trainSigmas[lower] * (1f - fraction) + trainSigmas[upper] * fraction
    }

    /** UNet input is scaled so its variance stays near 1 across the trajectory. */
    fun scaleModelInput(sample: FloatArray, sigma: Float): FloatArray {
        val inv = 1f / sqrt(sigma * sigma + 1f)
        return FloatArray(sample.size) { sample[it] * inv }
    }

    fun step(
        modelOutput: FloatArray,
        sample: FloatArray,
        sigma: Float,
        sigmaNext: Float,
        rng: Random,
    ): FloatArray {
        val next = FloatArray(sample.size)
        // Diffusers' EulerAncestralDiscreteScheduler: split sigmaNext into a
        // deterministic "down" part and an ancestral noise "up" part.
        val sigmaUp = if (sigmaNext > 0f) {
            sqrt(sigmaNext * sigmaNext * (sigma * sigma - sigmaNext * sigmaNext) / (sigma * sigma))
        } else {
            0f
        }
        val sigmaDown = sqrt((sigmaNext * sigmaNext - sigmaUp * sigmaUp).coerceAtLeast(0f))
        for (i in sample.indices) {
            val x0 = sample[i] - sigma * modelOutput[i]
            val derivative = (sample[i] - x0) / sigma
            var value = sample[i] + derivative * (sigmaDown - sigma)
            if (sigmaUp > 0f) {
                value += (rng.nextGaussian() * sigmaUp).toFloat()
            }
            next[i] = value
        }
        return next
    }
}
