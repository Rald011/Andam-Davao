package com.example.andamdavao

import com.example.andamdavao.service.NotificationChannels
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationChannelsTest {

    @Test
    fun vibrationStateUsesDifferentChannelIds() {
        assertNotEquals(
            NotificationChannels.channelId(NotificationChannels.CATEGORY_EMERGENCY, true),
            NotificationChannels.channelId(NotificationChannels.CATEGORY_EMERGENCY, false)
        )
    }

    @Test
    fun emergencyPatternIsLongerThanWeatherPattern() {
        assertTrue(
            NotificationChannels.patternFor(NotificationChannels.CATEGORY_EMERGENCY).size >
                NotificationChannels.patternFor(NotificationChannels.CATEGORY_WEATHER).size
        )
    }
}
