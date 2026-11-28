package com.example.matchdelay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DelayPolicyTest {
    private fun policy(
        source: String = "com.example.chat",
        own: String = "com.example.matchdelay",
        selected: Set<String> = setOf("com.example.chat"),
        enabled: Boolean = true,
        notificationsEnabled: Boolean = true,
        channelEnabled: Boolean = true,
        ongoing: Boolean = false,
        groupSummary: Boolean = false,
        seconds: Int = 30,
    ) = shouldDelayNotification(
        source, own, selected, enabled, notificationsEnabled, channelEnabled,
        ongoing, groupSummary, seconds,
    )

    @Test fun delaysSelectedAppWhenAllRequiredSettingsAllowIt() {
        assertTrue(policy())
    }

    @Test fun doesNotDelayOwnOrUnselectedApps() {
        assertFalse(policy(source = "com.example.matchdelay"))
        assertFalse(policy(selected = emptySet()))
    }

    @Test fun doesNotDelayWhenFeatureOrNotificationDeliveryIsDisabled() {
        assertFalse(policy(enabled = false))
        assertFalse(policy(notificationsEnabled = false))
        assertFalse(policy(channelEnabled = false))
    }

    @Test fun doesNotDelayOngoingOrGroupSummaryNotifications() {
        assertFalse(policy(ongoing = true))
        assertFalse(policy(groupSummary = true))
    }

    @Test fun zeroOrNegativeDelayPassesNotificationThrough() {
        assertFalse(policy(seconds = 0))
        assertFalse(policy(seconds = -1))
    }
}
