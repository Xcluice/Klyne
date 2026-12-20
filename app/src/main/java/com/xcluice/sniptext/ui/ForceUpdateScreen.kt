package com.xcluice.sniptext.ui

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.xcluice.sniptext.BuildConfig
import com.xcluice.sniptext.core.ForceUpdater
import com.xcluice.sniptext.core.ReleaseInfo
import kotlin.math.roundToInt

object ForceUpdateViewBuilder {
    fun build(context: Context, release: ReleaseInfo): View {
        fun dp(v: Int): Int = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics
        ).roundToInt()

        fun cardBg(fill: String, stroke: String, radius: Int = 18) = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radius).toFloat()
            setColor(Color.parseColor(fill))
            setStroke(dp(1), Color.parseColor(stroke))
        }

        fun attachSpring(v: View) {
            v.setOnTouchListener { view, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }
                false
            }
        }

        val scroll = ScrollView(context).apply {
            setBackgroundColor(Color.parseColor("#111214"))
            isFillViewport = true
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }

        val title = TextView(context).apply {
            text = "Update Required"
            setTextColor(Color.parseColor("#F4F5F7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        container.addView(title)

        val subtitle = TextView(context).apply {
            text = "Version ${release.versionName} is available (installed: ${BuildConfig.VERSION_NAME})."
            setTextColor(Color.parseColor("#9AA0A6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(6), 0, dp(18))
        }
        container.addView(subtitle)

        val whatsNewCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = cardBg("#181A1F", "#2B2F38")
        }

        whatsNewCard.addView(TextView(context).apply {
            text = "What's new"
            setTextColor(Color.parseColor("#F4F5F7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(0, 0, 0, dp(10))
        })

        release.whatsNew.forEach { bullet ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
                setPadding(0, dp(3), 0, dp(3))
            }
            val dot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#CBD5E1"))
                }
                layoutParams = LinearLayout.LayoutParams(dp(5), dp(5)).apply {
                    topMargin = dp(7)
                    marginEnd = dp(10)
                }
            }
            val label = TextView(context).apply {
                text = bullet
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setLineSpacing(dp(3).toFloat(), 1f)
            }
            row.addView(dot)
            row.addView(label)
            whatsNewCard.addView(row)
        }
        container.addView(whatsNewCard)

        val progressWrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(16), 0, 0)
        }
        val progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(Color.parseColor("#F4F5F7"))
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#20232A"))
        }
        val progressLabel = TextView(context).apply {
            text = "Downloading update..."
            setTextColor(Color.parseColor("#9AA0A6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dp(6), 0, 0)
        }
        progressWrap.addView(progressBar)
        progressWrap.addView(progressLabel)
        container.addView(progressWrap)

        val errorText = TextView(context).apply {
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            visibility = View.GONE
            setPadding(0, dp(12), 0, 0)
        }
        container.addView(errorText)

        var downloading = false
        val downloadBtn = TextView(context).apply {
            text = "Download & Install v${release.versionName}"
            setTextColor(Color.parseColor("#111214"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            background = cardBg("#F4F5F7", "#F4F5F7", 14)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50)
            ).apply { topMargin = dp(20) }
            attachSpring(this)
        }

        downloadBtn.setOnClickListener {
            if (downloading) return@setOnClickListener
            downloading = true
            downloadBtn.text = "Downloading..."
            downloadBtn.alpha = 0.7f
            errorText.visibility = View.GONE
            progressWrap.visibility = View.VISIBLE
            progressBar.isIndeterminate = false
            progressBar.progress = 0

            ForceUpdater.downloadAndInstall(
                context = context,
                apkUrl = release.apkUrl,
                onProgress = { pct ->
                    if (pct < 0) {
                        progressBar.isIndeterminate = true
                        progressLabel.text = "Downloading update..."
                    } else {
                        progressBar.isIndeterminate = false
                        progressBar.progress = pct
                        progressLabel.text = "Downloading update... $pct%"
                    }
                },
                onDone = { err ->
                    downloading = false
                    downloadBtn.text = "Download & Install v${release.versionName}"
                    downloadBtn.alpha = 1f
                    if (err != null) {
                        progressWrap.visibility = View.GONE
                        errorText.text = err
                        errorText.visibility = View.VISIBLE
                    }
                }
            )
        }
        container.addView(downloadBtn)

        val releaseBtn = TextView(context).apply {
            text = "Open GitHub Release"
            setTextColor(Color.parseColor("#9AA0A6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            gravity = Gravity.CENTER
            background = cardBg("#111214", "#2B2F38", 14)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46)
            ).apply { topMargin = dp(10) }
            attachSpring(this)
            setOnClickListener {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.releasePageUrl)))
            }
        }
        container.addView(releaseBtn)

        container.alpha = 0f
        container.translationY = dp(18).toFloat()
        container.animate().alpha(1f).translationY(0f).setDuration(260)
            .setInterpolator(DecelerateInterpolator()).start()

        scroll.addView(container)
        return scroll
    }
}
