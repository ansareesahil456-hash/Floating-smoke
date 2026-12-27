package com.smokeoverlay.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private var density = 82
    private var heightPct = 52
    private var colorHex = "#a8d4ff"
    private var colorDensity = 58
    private var confettiEnabled = true

    private val presets = listOf(
        "Blue White" to "#a8d4ff",
        "White" to "#ffffff",
        "Cyan" to "#38e8ff",
        "Purple" to "#b47cff",
        "Green" to "#4aff9d",
        "Red" to "#ff5a6e",
        "Gold" to "#ffcb5c",
        "Pink" to "#ff78d4"
    )

    private val swatchViews = mutableListOf<Pair<String, Button>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("smoke_overlay_prefs", Context.MODE_PRIVATE)
        density = prefs.getInt("density", 82)
        heightPct = prefs.getInt("height", 52)
        colorHex = prefs.getString("color", "#a8d4ff") ?: "#a8d4ff"
        colorDensity = prefs.getInt("color_density", 58)
        confettiEnabled = prefs.getBoolean("confetti", true)

        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#07090e"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(28))
        }
        scroll.addView(root)

        root.addView(TextView(this).apply {
            text = "Smoke Overlay"
            textSize = 24f
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })

        root.addView(TextView(this).apply {
            text = "Runs transparently over TikTok & other apps"
            textSize = 13f
            setTextColor(Color.parseColor("#8ea0ba"))
            setPadding(0, dp(2), 0, dp(16))
        })

        fun makeCard(): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#131a28"))
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), Color.parseColor("#243046"))
                }
                setPadding(dp(14), dp(12), dp(14), dp(14))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }
        }

        fun saveAndUpdate() {
            prefs.edit()
                .putInt("density", density)
                .putInt("height", heightPct)
                .putString("color", colorHex)
                .putInt("color_density", colorDensity)
                .putBoolean("confetti", confettiEnabled)
                .apply()

            if (OverlayService.isRunning) {
                val i = Intent(this, OverlayService::class.java).apply {
                    action = OverlayService.ACTION_UPDATE
                    putExtra(OverlayService.EXTRA_DENSITY, density)
                    putExtra(OverlayService.EXTRA_HEIGHT, heightPct)
                    putExtra(OverlayService.EXTRA_COLOR, colorHex)
                    putExtra(OverlayService.EXTRA_COLOR_DENSITY, colorDensity)
                    putExtra(OverlayService.EXTRA_CONFETTI, confettiEnabled)
                }
                startService(i)
            }
        }

        val dCard = makeCard()
        val dLabel = TextView(this).apply {
            text = "Smoke Density: $density"
            textSize = 14f
            setTextColor(Color.WHITE)
        }
        dCard.addView(dLabel)
        dCard.addView(SeekBar(this).apply {
            max = 100
            progress = density
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    density = p
                    dLabel.text = "Smoke Density: $density"
                    saveAndUpdate()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        root.addView(dCard)

        val hCard = makeCard()
        val hLabel = TextView(this).apply {
            text = "Smoke Height: $heightPct%"
            textSize = 14f
            setTextColor(Color.WHITE)
        }
        hCard.addView(hLabel)
        hCard.addView(SeekBar(this).apply {
            max = 90
            progress = (heightPct - 10).coerceIn(0, 90)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    heightPct = p + 10
                    hLabel.text = "Smoke Height: $heightPct%"
                    saveAndUpdate()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        root.addView(hCard)

        val cToggleCard = makeCard().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        cToggleCard.addView(TextView(this).apply {
            text = "Confetti Rain (Top to Bottom)"
            textSize = 14f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        cToggleCard.addView(Switch(this).apply {
            isChecked = confettiEnabled
            setOnCheckedChangeListener { _, checked ->
                confettiEnabled = checked
                saveAndUpdate()
            }
        })
        root.addView(cToggleCard)

        val colorCard = makeCard()
        colorCard.addView(TextView(this).apply {
            text = "Smoke Color"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(8))
        })

        fun refreshSwatches() {
            for ((hex, btn) in swatchViews) {
                val active = hex.equals(colorHex, ignoreCase = true)
                btn.background = GradientDrawable().apply {
                    setColor(Color.parseColor(hex))
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(if (active) 3 else 1), if (active) Color.WHITE else Color.parseColor("#33445e"))
                }
                btn.setTextColor(if (hex == "#ffffff" || hex == "#a8d4ff" || hex == "#ffcb5c" || hex == "#4aff9d") Color.BLACK else Color.WHITE)
            }
        }

        for (rowIdx in 0..1) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }
            for (colIdx in 0..3) {
                val (name, hex) = presets[rowIdx * 4 + colIdx]
                val btn = Button(this).apply {
                    text = name.split(" ").first()
                    textSize = 11f
                    isAllCaps = false
                    layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                        if (colIdx < 3) rightMargin = dp(6)
                    }
                    setOnClickListener {
                        colorHex = hex
                        refreshSwatches()
                        saveAndUpdate()
                    }
                }
                swatchViews.add(hex to btn)
                row.addView(btn)
            }
            colorCard.addView(row)
        }
        refreshSwatches()
        root.addView(colorCard)

        val cdCard = makeCard()
        val cdLabel = TextView(this).apply {
            text = "Color Density: $colorDensity"
            textSize = 14f
            setTextColor(Color.WHITE)
        }
        cdCard.addView(cdLabel)
        cdCard.addView(SeekBar(this).apply {
            max = 100
            progress = colorDensity
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    colorDensity = p
                    cdLabel.text = "Color Density: $colorDensity"
                    saveAndUpdate()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        root.addView(cdCard)

        root.addView(Button(this).apply {
            text = "START OVERLAY"
            textSize = 16f
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2575fc"))
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
            ).apply { bottomMargin = dp(10) }
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Allow 'Display over other apps' first!", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                    return@setOnClickListener
                }
                saveAndUpdate()
                val svc = Intent(this@MainActivity, OverlayService::class.java).apply {
                    action = OverlayService.ACTION_START
                    putExtra(OverlayService.EXTRA_DENSITY, density)
                    putExtra(OverlayService.EXTRA_HEIGHT, heightPct)
                    putExtra(OverlayService.EXTRA_COLOR, colorHex)
                    putExtra(OverlayService.EXTRA_COLOR_DENSITY, colorDensity)
                    putExtra(OverlayService.EXTRA_CONFETTI, confettiEnabled)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc) else startService(svc)
                Toast.makeText(this@MainActivity, "Overlay ON! Ab app minimize karke koi bhi app kholo.", Toast.LENGTH_SHORT).show()
            }
        })

        root.addView(Button(this).apply {
            text = "STOP OVERLAY"
            textSize = 14f
            setTextColor(Color.parseColor("#ff9aa8"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#26141a"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#5c2432"))
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48))
            setOnClickListener {
                startService(Intent(this@MainActivity, OverlayService::class.java).apply { action = OverlayService.ACTION_STOP })
                Toast.makeText(this@MainActivity, "Overlay stopped", Toast.LENGTH_SHORT).show()
            }
        })

        setContentView(scroll)
    }
}
