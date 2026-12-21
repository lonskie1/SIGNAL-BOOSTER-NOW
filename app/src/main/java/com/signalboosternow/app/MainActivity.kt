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
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

@Suppress("DEPRECATION")
class MainActivity : Activity() {

    private lateinit var tm: TelephonyManager
    private lateinit var signal: TextView
    private lateinit var quality: TextView
    private lateinit var network: TextView
    private lateinit var carrier: TextView
    private lateinit var status: TextView
    private lateinit var spotResults: TextView
    private lateinit var spotName: EditText

    private var currentDbm: Int? = null
    private val spotReadings = mutableListOf<Pair<String, Int>>()

    private val listener = object : PhoneStateListener() {
        override fun onSignalStrengthsChanged(s: SignalStrength) {
            super.onSignalStrengthsChanged(s)

            val dbm = s.cellSignalStrengths
                .map { it.dbm }
                .filter { it != Int.MAX_VALUE && it < 0 }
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
            setPadding(24, 28, 24, 28)
            setBackgroundColor(0xFF0B1220.toInt())
        }

        fun label(value: String, size: Float, color: Int) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                gravity = Gravity.CENTER
                setPadding(8, 10, 8, 10)
            }

        fun addButton(value: String, action: () -> Unit) {
            root.addView(Button(this).apply {
                text = value
                setOnClickListener { action() }
            })
        }

        root.addView(label(
            "SIGNAL BOOSTER NOW", 25f, 0xFF55E6C1.toInt()
        ))
        root.addView(label(
            "OPEN NETWORK CELLULAR MONITOR", 13f, 0xFF9FB0C8.toInt()
        ))

        signal = label("-- dBm", 42f, 0xFFFFFFFF.toInt())
        quality = label("Waiting for signal...", 19f, 0xFF55E6C1.toInt())
        network = label("Network: checking...", 15f, 0xFFFFFFFF.toInt())
        status = label("Signal permission required.", 13f, 0xFF9FB0C8.toInt())

        root.addView(signal)
        root.addView(quality)
        root.addView(network)
        carrier = label("SIM: detecting...", 14f, 0xFF55E6C1.toInt())
        root.addView(carrier)
        root.addView(status)

        addButton("REFRESH SIGNAL") {
            checkPermission()
        }

        root.addView(label(
            "BEST SIGNAL SPOT FINDER", 19f, 0xFF55E6C1.toInt()
        ))

        spotName = EditText(this).apply {
            hint = "Enter location (e.g. Window)"
            setHintTextColor(0xFF9FB0C8.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setSingleLine(true)
        }
        root.addView(spotName)

        addButton("SAVE CURRENT SIGNAL SPOT") {
            saveSpot()
        }

        addButton("CLEAR SPOT READINGS") {
            spotReadings.clear()
            updateSpotResults()
            Toast.makeText(this, "Spot readings cleared", Toast.LENGTH_SHORT).show()
        }

        spotResults = label(
            "No saved spots yet.", 14f, 0xFFFFFFFF.toInt()
        )
        root.addView(spotResults)

        root.addView(label(
            "SIGNAL OPTIMIZATION GUIDE", 19f, 0xFF55E6C1.toInt()
        ))

        root.addView(label(
            "1. Subukan ang ibang lugar, gaya ng malapit sa bintana.\n\n" +
            "2. Ihambing ang signal readings sa bawat lugar.\n\n" +
            "3. Iwasan ang makakapal na pader at mga harang kung maaari.\n\n" +
            "4. Panatilihing maayos ang SIM at phone settings.\n\n" +
            "5. Subukan ang normal na Airplane Mode refresh, " +
            "pagkatapos ay ibalik ito sa off.\n\n" +
            "6. Tandaan: ang aktuwal na internet speed ay maaari " +
            "pa ring maapektuhan ng network congestion at coverage.",
            14f, 0xFFCFD9E8.toInt()
        ))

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
            updateCarrierInfo()
            status.text = "Monitoring cellular signal."
        } catch (e: Exception) {
            status.text = "Unable to read signal: ${e.javaClass.simpleName}"
        }
    }

    private fun updateSignal(dbm: Int?) {
        currentDbm = dbm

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
        updateCarrierInfo()
        status.text = "Live Android telephony reading."
    }

    private fun updateCarrierInfo() {
        try {
            val simName = tm.simOperatorName
                .takeIf { it.isNotBlank() } ?: "SIM name unavailable"
            val networkName = tm.networkOperatorName
                .takeIf { it.isNotBlank() } ?: "Network name unavailable"

            carrier.text = "SIM: $simName\nCarrier network: $networkName"
        } catch (e: SecurityException) {
            carrier.text = "SIM/network details restricted by Android"
        } catch (e: Exception) {
            carrier.text = "SIM/network information unavailable"
        }
    }

    private fun saveSpot() {
        val name = spotName.text.toString().trim()
        val dbm = currentDbm

        if (name.isEmpty()) {
            Toast.makeText(this, "Enter a location name first", Toast.LENGTH_SHORT).show()
            return
        }

        if (dbm == null) {
            Toast.makeText(this, "Signal reading not available yet", Toast.LENGTH_SHORT).show()
            return
        }

        spotReadings.removeAll { it.first.equals(name, ignoreCase = true) }
        spotReadings.add(name to dbm)
        updateSpotResults()

        Toast.makeText(this, "Signal spot saved", Toast.LENGTH_SHORT).show()
    }

    private fun updateSpotResults() {
        if (spotReadings.isEmpty()) {
            spotResults.text = "No saved spots yet."
            return
        }

        val sorted = spotReadings.sortedByDescending { it.second }
        val lines = sorted.mapIndexed { index, item ->
            "${index + 1}. ${item.first}: ${item.second} dBm"
        }

        spotResults.text = "BEST RECEPTION FIRST\n\n" + lines.joinToString("\n")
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
        super.onRequestPermissionsResult(requestCode, permissions, results)

        if (requestCode == 100 &&
            results.firstOrNull() == PackageManager.PERMISSION_GRANTED
        ) {
            startMonitoring()
        } else if (requestCode == 100) {
            status.text = "Phone permission denied."
        }
    }
}
