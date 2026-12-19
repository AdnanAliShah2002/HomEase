package com.example

import com.example.service.AgoraVoiceManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgoraTokenBuilderTest {

    @Test
    fun testExpectedChannelNameIsNormalizedAndScopedToJob() {
        val jobId = "A1B2C3D4-E5F6-7890-ABCD-EF1234567890"
        val channel = AgoraVoiceManager.expectedChannelName(jobId)
        assertEquals("job_a1b2c3d4e5f67890", channel)
        assertEquals(20, channel.length)
        assertEquals(channel, AgoraVoiceManager.expectedChannelName(jobId.lowercase()))
    }

    @Test
    fun testDifferentJobsProduceDifferentChannels() {
        val ch1 = AgoraVoiceManager.expectedChannelName("11111111-2222-3333-4444-555555555555")
        val ch2 = AgoraVoiceManager.expectedChannelName("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee")
        assertNotEquals(ch1, ch2)
        assertTrue(ch1.startsWith("job_"))
        assertTrue(ch2.startsWith("job_"))
    }
}
