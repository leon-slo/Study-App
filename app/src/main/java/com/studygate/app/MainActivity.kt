package com.studygate.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class MainActivity : Activity() {
    private lateinit var column: LinearLayout
    private val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    override fun onResume() {
        super.onResume()
        FocusAccessibilityService.dismissForStudyGateActivity()
        render()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun note(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun section(text: String) {
        column.addView(TextView(this).apply {
            this.text = text
            textSize = 20f
            setTextColor(Color.rgb(19, 37, 65))
            setPadding(0, dp(22), 0, dp(9))
        })
    }

    private fun info(text: String, size: Float = 15f) {
        column.addView(TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(Color.rgb(54, 68, 85))
            setPadding(0, dp(5), 0, dp(7))
        })
    }

    private fun button(label: String, active: Boolean = true, onClick: () -> Unit): Button {
        val b = Button(this).apply {
            text = label
            isEnabled = active
            setOnClickListener { onClick() }
        }
        column.addView(b, LinearLayout.LayoutParams(-1, -2))
        return b
    }

    private fun input(hint: String, value: String = "", numeric: Boolean = false): EditText =
        EditText(this).apply {
            setSingleLine(true)
            this.hint = hint
            setText(value)
            if (numeric) inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }

    private fun isServiceEnabled(): Boolean {
        val manager = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { service ->
                service.resolveInfo.serviceInfo.packageName == packageName &&
                    service.resolveInfo.serviceInfo.name == FocusAccessibilityService::class.java.name
            }
    }

    private fun render() {
        val locked = StudyState.isLocked(this)
        val sessionActive = StudyState.isSessionActive(this)
        val approved = StudyState.approvedToday(this)
        val pauseMs = StudyState.emergencyPauseRemainingMillis(this)
        val scroll = ScrollView(this)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(35))
        }
        scroll.addView(column, ViewGroup.LayoutParams(-1, -2))
        setContentView(scroll)

        column.addView(TextView(this).apply {
            text = "STUDYGATE"
            textSize = 28f
            setTextColor(Color.rgb(30, 62, 125))
            gravity = Gravity.CENTER_HORIZONTAL
        })
        info(when {
            locked -> "LOCKED · Complete the plan, then ask ChatGPT to review your work."
            pauseMs > 0L -> "EMERGENCY PAUSE · Apps available for ${(pauseMs + 59_999) / 60_000} more minutes."
            approved -> "APPROVED · Free for the rest of today."
            else -> "READY · Your study lock is not currently active."
        }, 16f)
        info("Accessibility blocker: " + if (isServiceEnabled()) "ENABLED" else "NOT ENABLED")
        if (!isServiceEnabled()) info("Without the accessibility service, other apps will not be blocked.")

        button("Enable / check Accessibility service") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        if (locked) {
            button("EMERGENCY: Unlock all apps for 30 minutes") {
                AlertDialog.Builder(this)
                    .setTitle("Emergency unlock")
                    .setMessage("Unlock all apps for 30 minutes, including after a reboot? The study lock will resume automatically when the pause ends. No mentor code is required.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Unlock for 30 minutes") { _, _ ->
                        StudyState.startEmergencyPause(this)
                        FocusAccessibilityService.dismissForStudyGateActivity()
                        render()
                    }
                    .show()
            }
        } else if (pauseMs > 0L) {
            info("Emergency pause is active. The blocker will automatically resume after the pause, including after a device reboot. You can also resume the study lock immediately using the button below.")
        }

        section("Today's study plan")
        val currentTasks = StudyState.tasks(this)
        currentTasks.forEachIndexed { i, task ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(TextView(this).apply {
                text = "${i + 1}. ${task.title} · ${task.minutes} min"
                textSize = 15f
                setTextColor(Color.DKGRAY)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            if (!sessionActive) {
                row.addView(Button(this).apply {
                    text = "Remove"
                    setOnClickListener {
                        StudyState.replaceTasks(this@MainActivity,
                            StudyState.tasks(this@MainActivity).filterIndexed { index, _ -> index != i })
                        render()
                    }
                })
            }
            column.addView(row)
        }
        if (!sessionActive) {
            val taskInput = input("New task (e.g. Circuit theory)")
            val minutesInput = input("Minutes", "45", numeric = true)
            column.addView(taskInput)
            column.addView(minutesInput)
            button("Add study task") {
                val title = taskInput.text.toString().trim()
                val minutes = minutesInput.text.toString().toIntOrNull()
                if (title.isEmpty() || minutes == null || minutes !in 1..360) {
                    note("Enter a task and 1–360 minutes")
                } else {
                    StudyState.replaceTasks(this, StudyState.tasks(this) + StudyTask(title, minutes))
                    render()
                }
            }
        } else info("The plan cannot be edited during an active study session, including an emergency pause.")

        section("Automatic lock after college")
        info("Locks from this time onward on selected days. It only unlocks with a mentor code—there is no automatic end time.")
        val start = input("Start time HH:mm", StudyState.startTime(this).format(DateTimeFormatter.ofPattern("HH:mm")))
        start.isEnabled = !sessionActive
        column.addView(start)
        val selected = StudyState.selectedDays(this)
        val checkboxes = dayLabels.mapIndexed { index, title ->
            CheckBox(this).apply {
                text = title
                isChecked = index + 1 in selected
                isEnabled = !sessionActive
                column.addView(this)
            }
        }
        button("Save schedule", !sessionActive) {
            val time = try { LocalTime.parse(start.text.toString().trim(), DateTimeFormatter.ofPattern("HH:mm")) }
                       catch (_: Exception) { null }
            val days = checkboxes.mapIndexedNotNull { i, item -> if (item.isChecked) i + 1 else null }.toSet()
            if (time == null || days.isEmpty()) note("Set a valid HH:mm time and at least one day")
            else {
                StudyState.schedule(this, time, days)
                note("Schedule saved")
                render()
            }
        }
        info("Automatic activation: " + if (StudyState.autoEnabled(this)) "ON" else "OFF")
        button(if (StudyState.autoEnabled(this)) "Turn automatic activation OFF" else "Turn automatic activation ON", !sessionActive) {
            try {
                StudyState.setAutoEnabled(this, !StudyState.autoEnabled(this))
                render()
            } catch (e: Exception) { note(e.message ?: "Unable to update") }
        }
        button(if (pauseMs > 0L && sessionActive) "END EMERGENCY PAUSE – Resume study lock NOW" else "Start today's study lock NOW", !locked && !approved) {
            try {
                StudyState.startNow(this)
                render()
            } catch (e: Exception) { note(e.message ?: "Unable to start") }
        }

        if (locked) {
            section("Challenge and mentor approval")
            val challenge = StudyState.currentChallenge(this)
            info("Date: ${StudyState.today()}\nDaily challenge: $challenge", 18f)
            button("Copy today's request for ChatGPT") {
                val tasks = StudyState.tasks(this).joinToString("\n") { "- ${it.title}: ${it.minutes} min" }
                val text = "STUDYGATE\nDate: ${StudyState.today()}\nChallenge: $challenge\n" +
                    "My study plan:\n$tasks\n\n" +
                    "Please examine my actual worked solutions / evidence for these tasks BEFORE giving me today's eight-digit StudyGate code."
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("StudyGate request", text))
                note("Copied. Paste it into our ChatGPT conversation with your solutions.")
            }
            button("Open ChatGPT") { openApp("com.openai.chatgpt") }
            button("Open WhatsApp") { openApp("com.whatsapp") }
            val codeInput = input("8-digit mentor code", numeric = true)
            codeInput.filters = arrayOf(android.text.InputFilter.LengthFilter(8))
            column.addView(codeInput)
            button("Submit mentor code") {
                when (StudyState.verify(this, codeInput.text.toString().trim())) {
                    StudyState.VerifyResult.APPROVED -> { note("Approved for today"); render() }
                    StudyState.VerifyResult.WRONG -> note("Invalid code. After 5 failures: 2-minute cooldown.")
                    StudyState.VerifyResult.COOLDOWN -> note("Too many attempts. Try again in 2 minutes.")
                    StudyState.VerifyResult.NO_SESSION -> render()
                }
            }
        }
        section("Important")
        info("WhatsApp, ChatGPT, your phone dialer, home launcher and essential system UI remain accessible. The service only observes foreground app package names; it does not read screen contents. On a regular Android device it can be disabled/uninstalled, so it is an accountability tool, not a tamper-proof restriction.")
    }

    private fun openApp(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) startActivity(intent)
        else note("App not installed: $pkg")
    }
}
