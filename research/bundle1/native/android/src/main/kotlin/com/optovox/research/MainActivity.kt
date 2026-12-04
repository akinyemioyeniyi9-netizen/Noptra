package com.optovox.research

import android.app.Activity
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var report: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padding = (24 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding * 2, padding, padding * 2)
        }
        layout.addView(TextView(this).apply { text = "Optovox — read-only probe"; textSize = 24f })
        layout.addView(TextView(this).apply {
            text = "No light activation, camera capture or projection. Public API capabilities only."
            textSize = 16f
        })
        report = TextView(this).apply { textSize = 16f; setTextIsSelectable(true) }
        layout.addView(report)
        layout.addView(Button(this).apply { text = "Refresh capabilities"; setOnClickListener { refresh() } })
        layout.addView(Button(this).apply {
            text = "Share report"
            setOnClickListener {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, report.text.toString())
                }, "Share capability report"))
            }
        })
        setContentView(ScrollView(this).apply {
            addView(layout, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })
        refresh()
    }
    private fun refresh() {
        val prefix = "Device: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE}\n"
        val values = try {
            val manager = getSystemService(CameraManager::class.java)
            if (manager == null) "Camera service unavailable" else {
                val list = readTorchCapabilities(manager)
                if (list.isEmpty()) "No exposed cameras" else list.joinToString("\n") {
                    "Camera ${it.cameraId}: flash=${it.hasFlash}, max strength=${it.maxStrength ?: "not reported"}"
                }
            }
        } catch (e: Exception) {
            "Capability query unavailable: ${e.javaClass.simpleName}"
        }
        report.text = prefix + values + "\nSpatial controls: not established\nOptical feasibility: not tested"
    }
}
