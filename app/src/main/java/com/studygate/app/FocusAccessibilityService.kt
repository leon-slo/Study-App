package com.studygate.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Watches only foreground app package names. Does NOT request screen-content access.
 * Android is always in control: disabling Accessibility or uninstalling the app wins.
 */
class FocusAccessibilityService : AccessibilityService() {
    companion object {
        private var activeService: FocusAccessibilityService? = null
        fun dismissForStudyGateActivity() {
            activeService?.apply {
                lastForegroundPackage = packageName
                hideOverlay()
            }
        }
    }
    private var overlay: ScrollView? = null
    private lateinit var wm: WindowManager
    private var lastForegroundPackage: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private val periodicCheck = object : Runnable {
        override fun run() {
            refreshBlockingState()
            handler.postDelayed(this, 30_000L)
        }
    }
    private val neutralPackages = setOf(
        "android", "com.android.systemui", "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.google.android.inputmethod.latin", "com.samsung.android.honeyboard",
        "com.touchtype.swiftkey", "com.android.inputmethod.latin"
    )
    private val essentialPackages = setOf(
        "com.android.dialer", "com.google.android.dialer",
        "com.samsung.android.dialer", "com.android.incallui",
        "com.android.phone", "com.android.emergency",
        "com.google.android.emergency", "com.google.android.contacts",
        "com.samsung.android.contacts", "com.android.contacts",
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher", "com.android.launcher3"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        activeService = this
        handler.post(periodicCheck)
    }

    private fun refreshBlockingState() {
        if (!StudyState.isLocked(this)) {
            hideOverlay()
            return
        }
        val pkg = lastForegroundPackage ?: return
        if (pkg !in neutralPackages && pkg != packageName) {
            if (isAllowed(pkg)) hideOverlay() else showOverlay()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in neutralPackages) return
        // Our own accessibility overlay can generate a window event. Do not
        // mistake that for the user opening the normal StudyGate activity.
        if (pkg == packageName && overlay != null) return
        lastForegroundPackage = pkg
        refreshBlockingState()
    }

    private fun isAllowed(pkg: String): Boolean {
        if (pkg == packageName || pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b" ||
            pkg == "com.openai.chatgpt" || pkg in essentialPackages) return true
        val telecom = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        if (pkg == telecom.defaultDialerPackage) return true
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launcherPackage = packageManager.resolveActivity(home, 0)?.activityInfo?.packageName
        return pkg == launcherPackage
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showOverlay() {
        if (overlay != null || !StudyState.isLocked(this)) return
        val challenge = StudyState.currentChallenge(this)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(12, 18, 31))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(48), dp(28), dp(30))
        }
        scroll.addView(content)

        fun line(label: String, size: Float, color: Int, gap: Int = 12) {
            content.addView(TextView(this).apply {
                text = label
                textSize = size
                setTextColor(color)
                setPadding(0, 0, 0, dp(gap))
            })
        }
        fun button(label: String, action: () -> Unit) {
            content.addView(Button(this).apply {
                text = label
                setOnClickListener { action() }
            })
        }
        line("STUDY MODE", 30f, Color.WHITE)
        line("Distraction blocked. Finish today's plan, then ask ChatGPT to check your work.",
            17f, Color.rgb(205, 218, 239), 20)
        val tasks = StudyState.tasks(this).joinToString("\n") { "• ${it.title} — ${it.minutes} min" }
        line(tasks, 16f, Color.WHITE, 22)
        line("DATE: ${StudyState.today()}\nCHALLENGE: $challenge", 19f, Color.rgb(129, 181, 255), 22)
        button("Open ChatGPT") { openApp("com.openai.chatgpt") }
        button("Open WhatsApp") { openApp("com.whatsapp") }
        button("Study plan and copy challenge") {
            startActivity(Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
        // Two-stage confirmation avoids accidentally breaking focus mode.
        val emergencyConfirm = Button(this).apply {
            text = "CONFIRM: Unlock all apps for 30 minutes"
            visibility = android.view.View.GONE
            setOnClickListener {
                try {
                    StudyState.startEmergencyPause(this@FocusAccessibilityService)
                    hideOverlay()
                    Toast.makeText(this@FocusAccessibilityService,
                        "Emergency pause active for 30 minutes", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(this@FocusAccessibilityService,
                        e.message ?: "Unable to unlock", Toast.LENGTH_LONG).show()
                }
            }
        }
        button("EMERGENCY – Unlock for 30 minutes") {
            emergencyConfirm.visibility =
                if (emergencyConfirm.visibility == android.view.View.VISIBLE)
                    android.view.View.GONE else android.view.View.VISIBLE
        }
        content.addView(emergencyConfirm)
        line("Use this if something goes wrong. No mentor code required. The lock resumes automatically after 30 minutes, even if the phone restarts.", 13f, Color.rgb(179, 186, 204), 16)
        line("8-digit mentor approval code", 15f, Color.WHITE)
        val code = EditText(this).apply {
            setSingleLine(true)
            hint = "00000000"
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(android.text.InputFilter.LengthFilter(8))
        }
        content.addView(code)
        val result = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.rgb(255, 165, 135))
        }
        button("Unlock after mentor approval") {
            when (StudyState.verify(this, code.text.toString().trim())) {
                StudyState.VerifyResult.APPROVED -> {
                    hideOverlay()
                    Toast.makeText(this, "Approved for today", Toast.LENGTH_LONG).show()
                }
                StudyState.VerifyResult.WRONG -> result.text = "Incorrect code (5 failures cause 2-minute cooldown)."
                StudyState.VerifyResult.COOLDOWN -> result.text = "Too many attempts; retry in 2 minutes."
                StudyState.VerifyResult.NO_SESSION -> hideOverlay()
            }
        }
        content.addView(result)
        line("Emergency calling and essential system controls remain available.",
            13f, Color.rgb(179, 186, 204), 0)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP }
        try {
            wm.addView(scroll, params)
            overlay = scroll
        } catch (_: Exception) {
            overlay = null
        }
    }

    private fun openApp(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) {
            Toast.makeText(this, "Not installed: $pkg", Toast.LENGTH_LONG).show()
        } else {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun hideOverlay() {
        val view = overlay ?: return
        overlay = null
        try { wm.removeView(view) } catch (_: Exception) { }
    }

    override fun onInterrupt() { hideOverlay() }
    override fun onDestroy() {
        handler.removeCallbacks(periodicCheck)
        hideOverlay()
        if (activeService === this) activeService = null
        super.onDestroy()
    }
}
