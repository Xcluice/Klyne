package com.xcluice.sniptext

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.xcluice.sniptext.core.ForceUpdater
import com.xcluice.sniptext.core.GrabHistoryItem
import com.xcluice.sniptext.core.OcrProcessor
import com.xcluice.sniptext.core.SettingsStore
import com.xcluice.sniptext.core.SnipAccessibilityService
import com.xcluice.sniptext.core.SnipSettings
import com.xcluice.sniptext.core.SnipTileService
import com.xcluice.sniptext.ui.ForceUpdateViewBuilder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private lateinit var store: SettingsStore
    private lateinit var rootContainer: LinearLayout
    private lateinit var statusDotView: View
    private lateinit var statusPulseView: View
    private lateinit var statusPillLabel: TextView
    private lateinit var heroTitle: TextView
    private lateinit var heroDesc: TextView
    private lateinit var primaryBtn: TextView
    private lateinit var batteryBtn: TextView
    private lateinit var historyContainer: LinearLayout
    private lateinit var clearAllBtn: TextView
    private var pulseAnim: ValueAnimator? = null
    private var showingUpdate = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SettingsStore(this)
        buildHomeUi()

        ForceUpdater.checkForUpdate { release ->
            if (release != null && !isFinishing && !isDestroyed) {
                showingUpdate = true
                pulseAnim?.cancel()
                setContentView(ForceUpdateViewBuilder.build(this, release))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!showingUpdate) {
            refreshDynamicState()
        }
    }

    override fun onDestroy() {
        pulseAnim?.cancel()
        super.onDestroy()
    }

    private fun buildHomeUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(COLOR_BG)
            isVerticalScrollBarEnabled = false
        }

        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(22))
        }

        val header = buildHeader()
        val heroCard = buildStatusHeroCard()
        val stepsCard = buildHowItWorksCard()
        val settingsCard = buildSettingsCard()
        val historyHeader = buildHistoryHeader()

        historyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val footer = TextView(this).apply {
            text = "SnipText v${BuildConfig.VERSION_NAME} • Offline OCR"
            setTextColor(COLOR_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(14), 0, dp(8))
        }

        val sections = listOf(header, heroCard, stepsCard, settingsCard, historyHeader, historyContainer, footer)
        sections.forEachIndexed { idx, view ->
            rootContainer.addView(view)
            view.alpha = 0f
            view.translationY = dp(12).toFloat()
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(idx * 35L)
                .setDuration(220)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }

        scroll.addView(rootContainer)
        setContentView(scroll)
        refreshDynamicState()
    }

    private fun buildHeader(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }

            val titleCol = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            titleCol.addView(TextView(this@MainActivity).apply {
                text = "SnipText"
                setTextColor(COLOR_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            })
            titleCol.addView(TextView(this@MainActivity).apply {
                text = "Quick Panel screen text grabber"
                setTextColor(COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            })
            addView(titleCol)

            val pill = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = roundedDrawable(COLOR_SURFACE, COLOR_BORDER, 99)
            }

            val dotBox = FrameLayout(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(12), dp(12)).apply { marginEnd = dp(7) }
            }
            statusPulseView = View(this@MainActivity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#E2E8F0"))
                }
                layoutParams = FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER)
            }
            statusDotView = View(this@MainActivity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(COLOR_MUTED)
                }
                layoutParams = FrameLayout.LayoutParams(dp(7), dp(7), Gravity.CENTER)
            }
            dotBox.addView(statusPulseView)
            dotBox.addView(statusDotView)
            pill.addView(dotBox)

            statusPillLabel = TextView(this@MainActivity).apply {
                text = "Off"
                setTextColor(COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
            pill.addView(statusPillLabel)
            addView(pill)
        }
    }

    private fun buildStatusHeroCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = roundedDrawable(COLOR_SURFACE, COLOR_BORDER, 20)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }

            heroTitle = TextView(this@MainActivity).apply {
                setTextColor(COLOR_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            }
            addView(heroTitle)

            heroDesc = TextView(this@MainActivity).apply {
                setTextColor(COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(dp(3).toFloat(), 1f)
                setPadding(0, dp(6), 0, dp(14))
            }
            addView(heroDesc)

            val btnRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            primaryBtn = TextView(this@MainActivity).apply {
                setTextColor(COLOR_BG)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                gravity = Gravity.CENTER
                background = roundedDrawable(COLOR_TEXT, COLOR_TEXT, 12)
                layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
                attachPressSpring(this)
            }
            btnRow.addView(primaryBtn)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val tileBtn = TextView(this@MainActivity).apply {
                    text = "Add Tile"
                    setTextColor(COLOR_ACCENT)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    setPadding(dp(14), 0, dp(14), 0)
                    background = roundedDrawable(COLOR_SURFACE, COLOR_BORDER, 12)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, dp(42)
                    ).apply { marginStart = dp(8) }
                    attachPressSpring(this)
                    setOnClickListener { requestQuickTile() }
                }
                btnRow.addView(tileBtn)
            }

            batteryBtn = TextView(this@MainActivity).apply {
                text = "Keep Alive"
                setTextColor(COLOR_ACCENT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                setPadding(dp(14), 0, dp(14), 0)
                background = roundedDrawable(COLOR_SURFACE, COLOR_BORDER, 12)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(42)
                ).apply { marginStart = dp(8) }
                attachPressSpring(this)
                setOnClickListener {
                    try {
                        startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:$packageName")
                            }
                        )
                    } catch (_: Exception) {
                        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }
            }
            btnRow.addView(batteryBtn)
            addView(btnRow)
        }
    }

    private fun buildHowItWorksCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = roundedDrawable(COLOR_SURFACE, COLOR_BORDER, 18)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }

            addView(TextView(this@MainActivity).apply {
                text = "How to Use"
                setTextColor(COLOR_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(0, 0, 0, dp(8))
            })

            addView(stepRow("1", "Swipe down and tap the Snip Text tile in Quick Settings."))
            addView(stepRow("2", "The panel closes automatically and freezes the screen."))
            addView(stepRow("3", "Drag over any text to edit, share, or copy offline."))
        }
    }

    private fun stepRow(num: String, desc: String): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))

            val badge = TextView(this@MainActivity).apply {
                text = num
                setTextColor(COLOR_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(COLOR_ELEVATED)
                }
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(10) }
            }
            val label = TextView(this@MainActivity).apply {
                text = desc
                setTextColor(COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            }
            addView(badge)
            addView(label)
        }
    }

    private fun buildSettingsCard(): LinearLayout {
        var current = store.loadSettings()
        fun save(next: SnipSettings) {
            current = next
            store.saveSettings(next)
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = roundedDrawable(COLOR_SURFACE, COLOR_BORDER, 18)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }

            addView(TextView(this@MainActivity).apply {
                text = "Preferences"
                setTextColor(COLOR_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(0, 0, 0, dp(8))
            })

            addView(toggleRow(
                "Instant Grab on Release",
                "Run OCR immediately when you lift your finger",
                current.instantGrab
            ) { save(current.copy(instantGrab = it)) })

            addView(toggleRow(
                "Auto-Copy & Dismiss",
                "Copy extracted text directly without preview card",
                current.autoCopy
            ) { save(current.copy(autoCopy = it)) })

            addView(toggleRow(
                "Join Line Breaks",
                "Merge wrapped lines into clean paragraphs",
                current.joinLineBreaks
            ) { save(current.copy(joinLineBreaks = it)) })

            addView(toggleRow(
                "Haptic Pulse",
                "Subtle vibration when triggered and copied",
                current.hapticEnabled
            ) { save(current.copy(hapticEnabled = it)) })
        }
    }

    private fun toggleRow(
        title: String,
        subtitle: String,
        initial: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        val toggle = MinimalSwitchView(this, initial)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))

            val col = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(12)
                }
            }
            col.addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(COLOR_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            })
            col.addView(TextView(this@MainActivity).apply {
                text = subtitle
                setTextColor(COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
            addView(col)

            toggle.layoutParams = LinearLayout.LayoutParams(dp(44), dp(26))
            addView(toggle)

            setOnClickListener {
                val next = !toggle.isChecked
                toggle.setChecked(next, animate = true)
                onToggle(next)
            }
        }
    }

    private fun buildHistoryHeader(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }

            addView(TextView(this@MainActivity).apply {
                text = "Recent Grabs"
                setTextColor(COLOR_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })

            clearAllBtn = TextView(this@MainActivity).apply {
                text = "Clear all"
                setTextColor(COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(dp(8), dp(4), dp(4), dp(4))
                attachPressSpring(this)
                setOnClickListener {
                    store.clearHistory()
                    renderHistory()
                }
            }
            addView(clearAllBtn)
        }
    }

    private fun refreshDynamicState() {
        val enabled = isAccessibilityEnabled(this)
        val ignoringBattery = isIgnoringBatteryOptimizations(this)

        statusPillLabel.text = if (enabled) "Armed" else "Off"
        statusPillLabel.setTextColor(if (enabled) COLOR_TEXT else COLOR_TEXT_SUB)
        (statusDotView.background as? GradientDrawable)?.setColor(
            if (enabled) Color.parseColor("#E2E8F0") else COLOR_MUTED
        )

        pulseAnim?.cancel()
        if (enabled) {
            statusPulseView.visibility = View.VISIBLE
            pulseAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1400L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.RESTART
                addUpdateListener {
                    val f = it.animatedValue as Float
                    val s = 1f + 0.7f * f
                    statusPulseView.scaleX = s
                    statusPulseView.scaleY = s
                    statusPulseView.alpha = 0.5f * (1f - f)
                }
                start()
            }
        } else {
            statusPulseView.visibility = View.GONE
        }

        if (enabled) {
            heroTitle.text = "Quick Panel Ready"
            heroDesc.text = "Tap the Snip Text button in your Quick Settings panel anytime. It collapses the panel and freezes the screen."
            primaryBtn.text = "Test Snip Now"
            primaryBtn.setOnClickListener {
                val svc = SnipAccessibilityService.instance
                if (svc != null) {
                    svc.triggerCapture()
                } else {
                    Toast.makeText(this, "Enable SnipText in Accessibility Settings first", Toast.LENGTH_SHORT).show()
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
        } else {
            heroTitle.text = "Enable Screen Capture"
            heroDesc.text = "Turn on SnipText in Accessibility Settings so the Quick Settings panel button can capture your screen."
            primaryBtn.text = "Enable Service"
            primaryBtn.setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        batteryBtn.visibility = if (ignoringBattery) View.GONE else View.VISIBLE
        renderHistory()
    }

    private fun renderHistory() {
        historyContainer.removeAllViews()
        val items = store.loadHistory()
        clearAllBtn.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE

        if (items.isEmpty()) {
            historyContainer.addView(TextView(this).apply {
                text = "No grabs yet. Pull down Quick Settings and tap Snip Text on any screen."
                setTextColor(COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(dp(3).toFloat(), 1f)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = roundedDrawable(COLOR_SURFACE, COLOR_BORDER, 16)
            })
            return
        }

        val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
        items.forEach { item ->
            historyContainer.addView(buildHistoryCard(item, fmt))
        }
    }

    private fun buildHistoryCard(item: GrabHistoryItem, fmt: SimpleDateFormat): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = roundedDrawable(COLOR_SURFACE, COLOR_BORDER, 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            attachPressSpring(this)
            setOnClickListener {
                OcrProcessor.copyToClipboard(this@MainActivity, item.text)
                Toast.makeText(this@MainActivity, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            }

            addView(TextView(this@MainActivity).apply {
                text = item.text
                setTextColor(COLOR_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setLineSpacing(dp(3).toFloat(), 1f)
                maxLines = 4
                ellipsize = TextUtils.TruncateAt.END
            })

            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, 0)
            }
            row.addView(TextView(this@MainActivity).apply {
                text = fmt.format(Date(item.timestamp))
                setTextColor(COLOR_MUTED)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this@MainActivity).apply {
                text = "Copy"
                setTextColor(COLOR_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(8), dp(2), dp(12), dp(2))
                setOnClickListener {
                    OcrProcessor.copyToClipboard(this@MainActivity, item.text)
                    Toast.makeText(this@MainActivity, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                }
            })
            row.addView(TextView(this@MainActivity).apply {
                text = "Delete"
                setTextColor(COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(dp(4), dp(2), dp(2), dp(2))
                setOnClickListener {
                    store.deleteHistory(item.id)
                    renderHistory()
                }
            })
            addView(row)
        }
    }

    private fun requestQuickTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sbm = getSystemService(StatusBarManager::class.java)
            sbm?.requestAddTileService(
                ComponentName(this, SnipTileService::class.java),
                getString(R.string.tile_label),
                Icon.createWithResource(this, R.drawable.ic_tile_snip),
                mainExecutor
            ) { result ->
                val msg = when (result) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Snip Text tile added to Quick Settings"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Snip Text tile is already in Quick Settings"
                    else -> null
                }
                if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun attachPressSpring(view: View) {
        view.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
    }

    private fun roundedDrawable(fill: Int, stroke: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
            setStroke(dp(1), stroke)
        }
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).roundToInt()

    private fun isAccessibilityEnabled(context: Context): Boolean {
        val expected = ComponentName(context, SnipAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) return true
        }
        return false
    }

    private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    companion object {
        private val COLOR_BG = Color.parseColor("#111214")
        private val COLOR_SURFACE = Color.parseColor("#181A1F")
        private val COLOR_ELEVATED = Color.parseColor("#20232A")
        private val COLOR_BORDER = Color.parseColor("#2B2F38")
        private val COLOR_TEXT = Color.parseColor("#F4F5F7")
        private val COLOR_TEXT_SUB = Color.parseColor("#9AA0A6")
        private val COLOR_ACCENT = Color.parseColor("#CBD5E1")
        private val COLOR_MUTED = Color.parseColor("#64748B")
    }
}

private class MinimalSwitchView(context: Context, checked: Boolean) : View(context) {
    var isChecked: Boolean = checked
        private set
    private var progress: Float = if (checked) 1f else 0f
    private var animator: ObjectAnimator? = null
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.resources.displayMetrics.density
        color = Color.parseColor("#2B2F38")
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackRect = RectF()

    fun setChecked(value: Boolean, animate: Boolean) {
        isChecked = value
        animator?.cancel()
        val target = if (value) 1f else 0f
        if (animate) {
            animator = ObjectAnimator.ofFloat(this, "thumbProgress", progress, target).apply {
                duration = 160L
                interpolator = DecelerateInterpolator()
                start()
            }
        } else {
            progress = target
            invalidate()
        }
    }

    @Suppress("unused")
    fun setThumbProgress(p: Float) {
        progress = p
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h / 2f
        val pad = h * 0.14f
        trackRect.set(1f, 1f, w - 1f, h - 1f)

        trackPaint.color = blendColor(Color.parseColor("#20232A"), Color.parseColor("#F4F5F7"), progress)
        canvas.drawRoundRect(trackRect, r, r, trackPaint)
        if (progress < 0.5f) {
            canvas.drawRoundRect(trackRect, r, r, borderPaint)
        }

        val thumbR = r - pad
        val cx = pad + thumbR + (w - (pad + thumbR) * 2f) * progress
        thumbPaint.color = blendColor(Color.parseColor("#9AA0A6"), Color.parseColor("#111214"), progress)
        canvas.drawCircle(cx, h / 2f, thumbR, thumbPaint)
    }

    private fun blendColor(from: Int, to: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(from) * inv + Color.red(to) * ratio).roundToInt()
        val g = (Color.green(from) * inv + Color.green(to) * ratio).roundToInt()
        val b = (Color.blue(from) * inv + Color.blue(to) * ratio).roundToInt()
        return Color.rgb(r, g, b)
    }
}
