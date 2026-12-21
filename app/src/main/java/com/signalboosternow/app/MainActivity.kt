package com.signalboosternow.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.telephony.PhoneStateListener
import android.telephony.SignalStrength
import android.telephony.TelephonyManager
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

@Suppress("DEPRECATION")
class MainActivity : Activity() {

    private lateinit var tm: TelephonyManager
    private lateinit var signal: TextView
    private lateinit var quality: TextView
    private lateinit var network: TextView
    private lateinit var status: TextView

    private val listener = object : PhoneStateListener() {
        override fun onSignalStrengthsChanged(s: SignalStrength) {
            super.onSignalStrengthsChanged(s)

            val dbm = s.cellSignalStrengths
                .map { it.dbm }
                .filter { it != Int.MAX_VALUE }
                .maxOrNull()

            runOnUiThread { updateSignal(dbm) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tm = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
        dashboard()
        checkPermission()
    }

    private fun dashboard() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 40, 28, 28)
            setBackgroundColor(0xFF0B1220.toInt())
        }

        fun label(value: String, size: Float, color: Int) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                gravity = Gravity.CENTER
                setPadding(8, 12, 8, 12)
            }

        root.addView(label(
            "SIGNAL BOOSTER NOW", 25f, 0xFF55E6C1.toInt()
        ))

        root.addView(label(
            "DITO MOBILE NETWORK MONITOR", 13f,
            0xFF9FB0C8.toInt()
        ))

        signal = label("-- dBm", 42f, 0xFFFFFFFF.toInt())
        quality = label("Waiting for signal...", 19f, 0xFF55E6C1.toInt())
        network = label("Network: checking...", 15f, 0xFFFFFFFF.toInt())
        status = label("Signal permission required.", 13f, 0xFF9FB0C8.toInt())

        root.addView(signal)
        root.addView(quality)
        root.addView(network)
        root.addView(status)

        root.addView(Button(this).apply {
            text = "REFRESH SIGNAL"
            setOnClickListener { checkPermission() }
        })

        root.addView(label(
            "Measures cellular reception; does not amplify radio signals.",
            12f, 0xFF9FB0C8.toInt()
        ))

        setContentView(root)
    }

    private fun checkPermission() {
        if (checkSelfPermission(
                Manifest.permission.READ_PHONE_STATE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.READ_PHONE_STATE), 100
            )
            status.text = "Please allow Phone permission."
        } else {
            startMonitoring()
        }
    }

    private fun startMonitoring() {
        try {
            tm.listen(
                listener,
                PhoneStateListener.LISTEN_SIGNAL_STRENGTHS
            )
            network.text = "Network: ${networkName(tm.dataNetworkType)}"
            status.text = "Monitoring cellular signal."
        } catch (e: Exception) {
            status.text = "Unable to read signal: ${e.javaClass.simpleName}"
        }
    }

    private fun updateSignal(dbm: Int?) {
        if (dbm == null) {
            signal.text = "Unavailable"
            quality.text = "No signal reading supplied"
            return
        }

        signal.text = "$dbm dBm"

        quality.text = when {
            dbm >= -85 -> "Excellent signal"
            dbm >= -100 -> "Good signal"
            dbm >= -110 -> "Fair signal"
            else -> "Weak signal"
        }

        network.text = "Network: ${networkName(tm.dataNetworkType)}"
        status.text = "Live Android telephony reading."
    }

    private fun networkName(type: Int): String =
        when (type) {
            TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
            TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
            TelephonyManager.NETWORK_TYPE_GPRS,
            TelephonyManager.NETWORK_TYPE_EDGE -> "2G"
            TelephonyManager.NETWORK_TYPE_UNKNOWN -> "Unknown"
            else -> "Other ($type)"
        }

    override fun onDestroy() {
        if (::tm.isInitialized) {
            tm.listen(listener, PhoneStateListener.LISTEN_NONE)
        }
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        results: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, results
        )

        if (requestCode == 100 &&
            results.firstOrNull() == PackageManager.PERMISSION_GRANTED
        ) {
            startMonitoring()
        } else if (requestCode == 100) {
            status.text = "Phone permission denied."
        }
    }
}
