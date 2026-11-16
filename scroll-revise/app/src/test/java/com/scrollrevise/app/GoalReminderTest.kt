package com.scrollrevise.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalReminderTest {
    private val min = 60_000L

    @Test fun remindsOnlyTheDayAfterAMissedGoalAndOnlyIfTodayIsStillShort() {
        assertTrue(GoalReminder.shouldRemind(45 * min, 10 * min, 120))   // missed yesterday, short today
        assertFalse(GoalReminder.shouldRemind(125 * min, 0, 120))        // yesterday's goal was reached
        assertFalse(GoalReminder.shouldRemind(30 * min, 120 * min, 120)) // already reached it today
        assertTrue(GoalReminder.shouldRemind(0, 0, 120))                 // nothing at all yesterday
    }

    @Test fun saysHowFarOffYouWere() {
        assertEquals("Yesterday: 45 min of your 2 h goal. Today so far: 10 min.", GoalReminder.message(45 * min, 10 * min, 120))
    }
}
