package dev.confusionengine.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class EulerAncestralSchedulerTest {

    @Test
    fun `initial noise matches the high-noise end of the schedule`() {
        val scheduler = EulerAncestralScheduler()
        // SD1.5's largest sigma is about 14.6; the t=0 sigma is about 0.03.
        assertTrue(scheduler.initNoiseSigma > 10f)
        assertTrue(scheduler.initNoiseSigma < 20f)
    }

    @Test
    fun `schedule runs from high noise to zero`() {
        val schedule = EulerAncestralScheduler().schedule(20)
        assertEquals(20, schedule.timesteps.size)
        assertEquals(21, schedule.sigmas.size)
        assertEquals(999f, schedule.timesteps.first(), 0.01f)
        assertEquals(0f, schedule.timesteps.last(), 0.01f)
        assertEquals(0f, schedule.sigmas.last(), 0.0001f)
        for (i in 0 until schedule.sigmas.lastIndex) {
            assertTrue(schedule.sigmas[i] >= schedule.sigmas[i + 1])
        }
    }

    @Test
    fun `final step returns the predicted clean sample`() {
        val scheduler = EulerAncestralScheduler()
        val sample = floatArrayOf(2f, -3f, 0.5f)
        val eps = floatArrayOf(0.1f, -0.2f, 0.3f)
        val sigma = 4f
        val result = scheduler.step(eps, sample, sigma, 0f, Random(1))
        for (i in sample.indices) {
            assertEquals(sample[i] - sigma * eps[i], result[i], 0.0001f)
        }
    }
}
