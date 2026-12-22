package com.novaguard.child

import com.novaguard.child.domain.enforcement.BlockDecision
import com.novaguard.child.domain.enforcement.BlockReason
import com.novaguard.child.domain.enforcement.LimitEvaluator
import com.novaguard.child.domain.enforcement.UsageSnapshot
import com.novaguard.child.domain.model.AppLimit
import com.novaguard.child.domain.model.AppLimitSettings
import com.novaguard.child.domain.model.CustomSchedule
import com.novaguard.child.domain.model.ModeSchedule
import com.novaguard.child.domain.model.PairingTarget
import com.novaguard.child.domain.model.TimeWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LimitEvaluatorTest {

    private val minute = 60_000L
    private val noon = 12 * 60

    private fun settings(
        master: Boolean = true,
        deviceLimit: Int? = null,
        apps: List<AppLimit> = emptyList(),
        study: ModeSchedule = ModeSchedule(false, TimeWindow(16 * 60, 18 * 60)),
        sleep: ModeSchedule = ModeSchedule(false, TimeWindow(22 * 60, 7 * 60)),
        schedules: List<CustomSchedule> = emptyList()
    ) = AppLimitSettings(master, deviceLimit, apps, study, sleep, schedules)

    private fun eval(s: AppLimitSettings, pkg: String, minuteOfDay: Int, day: Int, usage: UsageSnapshot, exempt: Boolean = false) =
        LimitEvaluator.evaluate(s, pkg, minuteOfDay, day, usage, exempt)

    @Test
    fun masterSwitchOff_allowsEverything() {
        val s = settings(master = false, deviceLimit = 1)
        val usage = UsageSnapshot(deviceMillis = 500 * minute)
        assertEquals(BlockDecision.Allowed, eval(s, "com.x", noon, 1, usage))
    }

    @Test
    fun exemptPackage_isNeverBlocked() {
        val s = settings(deviceLimit = 1)
        val usage = UsageSnapshot(deviceMillis = 500 * minute)
        assertEquals(BlockDecision.Allowed, eval(s, "com.launcher", noon, 1, usage, exempt = true))
    }

    @Test
    fun appLimit_blocksOnlyThatApp_whenReached() {
        val s = settings(apps = listOf(AppLimit("1", "Video", "com.video", 30, true)))
        val usage = UsageSnapshot(perAppMillis = mapOf("com.video" to 30 * minute), deviceMillis = 30 * minute)
        val blocked = eval(s, "com.video", noon, 1, usage)
        assertTrue(blocked is BlockDecision.Blocked && blocked.reason == BlockReason.APP_LIMIT)
        assertEquals(BlockDecision.Allowed, eval(s, "com.other", noon, 1, usage))
    }

    @Test
    fun appLimit_notReachedOrDisabled_allows() {
        val enabled = settings(apps = listOf(AppLimit("1", "Video", "com.video", 30, true)))
        val disabled = settings(apps = listOf(AppLimit("1", "Video", "com.video", 30, false)))
        val usage = UsageSnapshot(perAppMillis = mapOf("com.video" to 29 * minute))
        assertEquals(BlockDecision.Allowed, eval(enabled, "com.video", noon, 1, usage))
        val over = UsageSnapshot(perAppMillis = mapOf("com.video" to 90 * minute))
        assertEquals(BlockDecision.Allowed, eval(disabled, "com.video", noon, 1, over))
    }

    @Test
    fun deviceLimit_blocksAnyApp_whenReached() {
        val s = settings(deviceLimit = 120)
        val usage = UsageSnapshot(deviceMillis = 120 * minute)
        val d = eval(s, "com.any", noon, 3, usage)
        assertTrue(d is BlockDecision.Blocked && d.reason == BlockReason.DEVICE_LIMIT)
    }

    @Test
    fun sleepMode_acrossMidnight_blocksAtNightAndEarlyMorning() {
        val s = settings(sleep = ModeSchedule(true, TimeWindow(22 * 60, 7 * 60)))
        val usage = UsageSnapshot()
        assertTrue(eval(s, "com.x", 23 * 60, 2, usage) is BlockDecision.Blocked)
        assertTrue(eval(s, "com.x", 6 * 60, 2, usage) is BlockDecision.Blocked)
        assertEquals(BlockDecision.Allowed, eval(s, "com.x", 8 * 60, 2, usage))
    }

    @Test
    fun studyMode_blocksInsideWindowOnly() {
        val s = settings(study = ModeSchedule(true, TimeWindow(16 * 60, 18 * 60)))
        val usage = UsageSnapshot()
        val inside = eval(s, "com.x", 17 * 60, 4, usage)
        assertTrue(inside is BlockDecision.Blocked && inside.reason == BlockReason.STUDY_MODE)
        assertEquals(BlockDecision.Allowed, eval(s, "com.x", 18 * 60, 4, usage))
    }

    @Test
    fun customSchedule_respectsDays() {
        val schedule = CustomSchedule("s", "School", setOf(1, 2, 3, 4, 5), TimeWindow(8 * 60, 14 * 60), true)
        val s = settings(schedules = listOf(schedule))
        val usage = UsageSnapshot()
        assertTrue(eval(s, "com.x", 9 * 60, 2, usage) is BlockDecision.Blocked)
        assertEquals(BlockDecision.Allowed, eval(s, "com.x", 9 * 60, 6, usage))
    }

    @Test
    fun customSchedule_acrossMidnight_spillsIntoNextDay() {
        val friday = CustomSchedule("s", "Late", setOf(5), TimeWindow(23 * 60, 6 * 60), true)
        assertTrue(LimitEvaluator.isScheduleActive(friday, 23 * 60 + 30, 5))
        assertTrue(LimitEvaluator.isScheduleActive(friday, 2 * 60, 6))
        assertTrue(!LimitEvaluator.isScheduleActive(friday, 2 * 60, 5))
    }

    @Test
    fun warnings_appearWithinFiveMinutes() {
        val s = settings(apps = listOf(AppLimit("1", "Video", "com.video", 30, true)))
        val usage = UsageSnapshot(perAppMillis = mapOf("com.video" to 26 * minute))
        val warnings = LimitEvaluator.warnings(s, usage)
        assertEquals(1, warnings.size)
        assertEquals(4, warnings[0].remainingMinutes)
        assertTrue(LimitEvaluator.warnings(s, UsageSnapshot(perAppMillis = mapOf("com.video" to 10 * minute))).isEmpty())
    }

    @Test
    fun qrPayload_isParsed_andGarbageRejected() {
        val session = "0123456789abcdef0123456789abcdef"
        val target = PairingTarget.fromQrPayload("novaguard://pair?v=1&session=$session&code=ABCD2345")
        assertNotNull(target)
        assertEquals(session, target!!.sessionId)
        assertEquals("ABCD2345", target.code)
        assertNull(PairingTarget.fromQrPayload("https://example.com"))
        assertNull(PairingTarget.fromQrPayload("novaguard://pair?v=1&session=zz&code=ABCD2345"))
        assertEquals("ABCD2345", PairingTarget.normaliseCode(" abcd-2345 "))
        assertNull(PairingTarget.normaliseCode("short"))
    }
}
