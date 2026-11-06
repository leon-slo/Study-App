package com.studygate.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

internal data class StudyTask(val title: String, val minutes: Int)

/** Local, offline persistence. No account, location, network or usage-history permission. */
internal object StudyState {
    private const val PREFS = "study_gate_v1"
    private const val EMERGENCY_PAUSE_MILLIS = 30 * 60 * 1000L
    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun today(): String = LocalDate.now().toString()

    fun tasks(ctx: Context): List<StudyTask> {
        val json = prefs(ctx).getString("tasks", null)
        if (json == null) return listOf(
            StudyTask("Main study topic", 45),
            StudyTask("Problem-solving practice", 45),
            StudyTask("Active recall / self-test", 20)
        )
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { index ->
                val obj = arr.getJSONObject(index)
                StudyTask(obj.getString("title"), obj.getInt("minutes"))
            }
        } catch (_: Exception) { emptyList() }
    }

    fun replaceTasks(ctx: Context, tasks: List<StudyTask>) {
        check(!isSessionActive(ctx)) { "Cannot edit study plan during an active session" }
        val arr = JSONArray()
        tasks.forEach { arr.put(JSONObject().put("title", it.title).put("minutes", it.minutes)) }
        prefs(ctx).edit().putString("tasks", arr.toString()).apply()
    }

    fun startTime(ctx: Context): LocalTime =
        try { LocalTime.parse(prefs(ctx).getString("startTime", "17:00")) }
        catch (_: Exception) { LocalTime.of(17, 0) }

    fun selectedDays(ctx: Context): Set<Int> =
        prefs(ctx).getString("days", "1,2,3,4,5")
            .orEmpty().split(",").mapNotNull { it.toIntOrNull() }
            .filter { it in 1..7 }.toSet()

    fun schedule(ctx: Context, time: LocalTime, days: Set<Int>) {
        check(!isSessionActive(ctx)) { "Cannot change schedule during an active session" }
        prefs(ctx).edit().putString("startTime", time.toString())
            .putString("days", days.sorted().joinToString(",")).apply()
    }

    fun autoEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("autoEnabled", false)

    fun setAutoEnabled(ctx: Context, enabled: Boolean) {
        check(!isSessionActive(ctx)) { "Cannot change activation during an active session" }
        require(tasks(ctx).isNotEmpty()) { "Add study tasks first" }
        prefs(ctx).edit().putBoolean("autoEnabled", enabled).apply()
    }

    fun approvedToday(ctx: Context): Boolean =
        prefs(ctx).getString("approvedDate", "") == today()

    /** Stored on disk so the safety pause survives closing the app or rebooting the phone. */
    fun emergencyPauseRemainingMillis(ctx: Context): Long =
        (prefs(ctx).getLong("emergencyPauseUntil", 0L) - System.currentTimeMillis())
            .coerceAtLeast(0L)

    fun isEmergencyPaused(ctx: Context): Boolean =
        emergencyPauseRemainingMillis(ctx) > 0L

    /** Unconditional local recovery route. No mentor code or network connection is required. */
    fun startEmergencyPause(ctx: Context) {
        check(isLocked(ctx)) { "There is no active study lock." }
        prefs(ctx).edit()
            .putLong("emergencyPauseUntil", System.currentTimeMillis() + EMERGENCY_PAUSE_MILLIS)
            .apply()
    }

    /** Session validity is separate from whether an emergency pause temporarily lifts blocking. */
    fun isSessionActive(ctx: Context): Boolean {
        if (tasks(ctx).isEmpty() || approvedToday(ctx)) return false
        val date = today()
        val manual = prefs(ctx).getString("manualDate", "") == date
        val day = LocalDate.now().dayOfWeek.value
        val scheduled = autoEnabled(ctx) && day in selectedDays(ctx) &&
            !LocalTime.now().isBefore(startTime(ctx))
        return manual || scheduled
    }

    fun isLocked(ctx: Context): Boolean =
        isSessionActive(ctx) && !isEmergencyPaused(ctx)

    fun startNow(ctx: Context) {
        require(tasks(ctx).isNotEmpty()) { "Add study tasks first" }
        check(!approvedToday(ctx)) { "Today is already approved" }
        // Starting or resuming a session explicitly ends any existing emergency pause.
        // Otherwise currentChallenge() sees an unlocked state and throws
        // "No active lock session", even though the manual session date was recorded.
        prefs(ctx).edit()
            .putString("manualDate", today())
            .remove("emergencyPauseUntil")
            .apply()
        currentChallenge(ctx)
    }

    /** A new unpredictable challenge is minted once per local calendar day. */
    fun currentChallenge(ctx: Context): String {
        require(isLocked(ctx)) { "No active lock session" }
        val p = prefs(ctx)
        val date = today()
        if (p.getString("challengeDate", "") == date) {
            p.getString("challenge", "")?.takeIf { it.length == 8 }?.let { return it }
        }
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rand = SecureRandom()
        val token = CharArray(8) { chars[rand.nextInt(chars.length)] }.concatToString()
        p.edit().putString("challengeDate", date)
            .putString("challenge", token)
            .remove("failedAttempts").remove("nextTryAt").apply()
        return token
    }

    enum class VerifyResult { APPROVED, WRONG, COOLDOWN, NO_SESSION }

    fun verify(ctx: Context, input: String): VerifyResult {
        if (!isLocked(ctx)) return VerifyResult.NO_SESSION
        val p = prefs(ctx)
        if (System.currentTimeMillis() < p.getLong("nextTryAt", 0L))
            return VerifyResult.COOLDOWN
        val date = today()
        val challenge = currentChallenge(ctx)
        if (input.matches(Regex("[0-9]{8}")) && MentorCode.matches(date, challenge, input)) {
            p.edit().putString("approvedDate", date)
                .remove("failedAttempts").remove("nextTryAt").apply()
            return VerifyResult.APPROVED
        }
        val count = p.getInt("failedAttempts", 0) + 1
        val edit = p.edit().putInt("failedAttempts", count)
        if (count >= 5) {
            edit.putLong("nextTryAt", System.currentTimeMillis() + 2 * 60 * 1000L)
                .putInt("failedAttempts", 0)
        }
        edit.apply()
        return VerifyResult.WRONG
    }
}
