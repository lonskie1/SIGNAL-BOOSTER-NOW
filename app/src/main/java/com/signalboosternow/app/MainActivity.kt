package com.signalboosternow.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.telephony.CellInfo
import android.telephony.CellInfoLte
import android.telephony.TelephonyManager
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

@Suppress("DEPRECATION")
class MainActivity : Activity() {

    private lateinit var tm: TelephonyManager
    private lateinit var signalView: TextView
    private lateinit var networkView: TextView
    private lateinit var carrierView: TextView
    private lateinit var metricsView: TextView
    private lateinit var bandView: TextView
    private lateinit var hardwareView: TextView
    private lateinit var statusView: TextView
    private lateinit var spotResults: TextView
    private lateinit var spotName: EditText

    private var currentDbm: Int? = null
    private val spotReadings = mutableListOf<Pair<String, Int>>()
    private val permissionRequest = 100

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tm = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
        buildDashboard()
        checkPermissions()
    }

    private fun buildDashboard() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(22, 24, 22, 24)
            setBackgroundColor(0xFF0B1220.toInt())
        }

        fun label(value: String, size: Float, color: Int, centered: Boolean = true) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                gravity = if (centered) Gravity.CENTER else Gravity.START
                setPadding(8, 9, 8, 9)
            }

        fun addButton(value: String, action: () -> Unit) {
            root.addView(Button(this).apply {
                text = value
                setOnClickListener { action() }
            })
        }

        root.addView(label("SIGNAL BOOSTER NOW", 25f, 0xFF55E6C1.toInt()))
        root.addView(label("CELLULAR SIGNAL INTELLIGENCE", 13f, 0xFF9FB0C8.toInt()))

        signalView = label("-- dBm", 38f, 0xFFFFFFFF.toInt())
        networkView = label("Network: checking...", 16f, 0xFFFFFFFF.toInt())
        carrierView = label("SIM / carrier: checking...", 14f, 0xFF55E6C1.toInt())
        metricsView = label("RSRP: --\nRSRQ: --\nSINR (RSSNR): --", 16f, 0xFFFFFFFF.toInt())
        bandView = label("LTE band: --\nEARFCN: --\nPCI: --", 15f, 0xFFFFFFFF.toInt())
        statusView = label("Waiting for permissions...", 13f, 0xFF9FB0C8.toInt())

        listOf(signalView, networkView, carrierView, metricsView, bandView, statusView)
            .forEach { root.addView(it) }

        addButton("REFRESH CELLULAR DATA") { refreshCellInfo() }

        root.addView(label("BEST RECEPTION SPOT FINDER", 18f, 0xFF55E6C1.toInt()))
        spotName = EditText(this).apply {
            hint = "Location name (e.g. window)"
            setHintTextColor(0xFF9FB0C8.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setSingleLine(true)
        }
        root.addView(spotName)
        addButton("SAVE CURRENT RECEPTION") { saveSpot() }
        addButton("CLEAR SAVED SPOTS") {
            spotReadings.clear()
            updateSpotResults()
            Toast.makeText(this, "Saved readings cleared", Toast.LENGTH_SHORT).show()
        }
        spotResults = label("No saved spots yet.", 14f, 0xFFFFFFFF.toInt())
        root.addView(spotResults)

        root.addView(label("HARDWARE CAPABILITY DIAGNOSTICS", 18f, 0xFF55E6C1.toInt()))
        hardwareView = label(
            "Internal antenna: built into the phone.\n" +
            "Direct antenna gain / RF power control: not exposed through standard Android APIs.\n" +
            "External antenna: no universal USB-C-to-cellular-antenna support. Compatibility requires a manufacturer-supported RF path or certified cellular equipment.\n\n" +
            "This app does not transmit, amplify, or modify cellular radio signals.",
            14f, 0xFFCFD9E8.toInt(), false
        )
        root.addView(hardwareView)

        root.addView(label("HOW TO TEST", 18f, 0xFF55E6C1.toInt()))
        root.addView(label(
            "1. Take readings in several safe locations.\n" +
            "2. Keep the phone still for a short period at each location.\n" +
            "3. Compare RSRP, RSRQ and SINR; do not rely on bars alone.\n" +
            "4. Repeat at different times to identify congestion-related changes.\n" +
            "5. A stronger RSRP does not always mean faster data; quality and tower load also matter.",
            14f, 0xFFCFD9E8.toInt(), false
        ))

        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
    }

    private fun checkPermissions() {
        val needed = arrayOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ACCESS_FINE_LOCATION
        ).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

        if (needed.isNotEmpty()) {
            requestPermissions(needed.toTypedArray(), permissionRequest)
        } else {
            refreshCellInfo()
        }
    }

    private fun refreshCellInfo() {
        val required = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!required) {
            statusView.text = "Grant Phone and precise Location permissions, then refresh."
            return
        }

        try {
            networkView.text = "Data network: ${networkName(tm.dataNetworkType)}"
            carrierView.text =
                "SIM: ${tm.simOperatorName.ifBlank { "Unavailable" }}\n" +
                "Network: ${tm.networkOperatorName.ifBlank { "Unavailable" }}"

            val cells = tm.allCellInfo ?: emptyList()
            val lteCells = cells.filterIsInstance<CellInfoLte>()
            val selected = lteCells.firstOrNull { it.isRegistered } ?: lteCells.firstOrNull()

            if (selected != null) {
                val ss = selected.cellSignalStrength()
                val identity = selected.cellIdentity()
                val rsrp = ss.rsrp.takeIf { it != Int.MAX_VALUE }
                val rsrq = ss.rsrq.takeIf { it != Int.MAX_VALUE }
                val rssnr = ss.rssnr.takeIf { it != Int.MAX_VALUE }
                val dbm = rsrp ?: ss.dbm.takeIf { it != Int.MAX_VALUE }
                currentDbm = dbm

                signalView.text = "${dbm?.let { "$it dBm" } ?: "Unavailable"}"
                metricsView.text =
                    "RSRP: ${rsrp?.let { "$it dBm" } ?: "Unavailable"}\n" +
                    "RSRQ: ${rsrq?.let { "$it dB" } ?: "Unavailable"}\n" +
                    "SINR (Android RSSNR): ${rssnr?.let { "$it dB" } ?: "Unavailable"}"

                val earfcn = identity.earfcn.takeIf { it != Int.MAX_VALUE }
                val pci = identity.pci.takeIf { it != Int.MAX_VALUE }
                val band = if (earfcn != null) lteBandFromEarfcn(earfcn) else "Unknown / unavailable"
                bandView.text =
                    "LTE band: $band\n" +
                    "EARFCN: ${earfcn ?: "Unavailable"}\n" +
                    "PCI: ${pci ?: "Unavailable"}\n" +
                    "Registered cell: ${if (selected.isRegistered) "Yes" else "No"}"

                statusView.text =
                    "LTE cell data received. Values depend on modem and Android/OEM exposure."
            } else {
                val signal = tm.signalStrength
                val fallback = signal?.cellSignalStrengths
                    ?.map { it.dbm }
                    ?.filter { it != Int.MAX_VALUE && it < 0 }
                    ?.maxOrNull()
                currentDbm = fallback
                signalView.text = fallback?.let { "$it dBm" } ?: "Unavailable"
                metricsView.text =
                    "RSRP: Unavailable\nRSRQ: Unavailable\nSINR (RSSNR): Unavailable"
                bandView.text = "LTE band: No LTE cell information\nEARFCN: Unavailable\nPCI: Unavailable"
                statusView.text =
                    "No LTE cell details returned. Check that Location is ON; some Oppo firmware restricts cell details."
            }
        } catch (e: SecurityException) {
            statusView.text = "Android restricted cell information. Check granted permissions."
        } catch (e: Exception) {
            statusView.text = "Cellular read failed: ${e.javaClass.simpleName}"
        }
    }

    // Common LTE EARFCN ranges. This is a convenience mapping, not a guarantee
    // that the carrier deploys that band at the user's location.
    private fun lteBandFromEarfcn(n: Int): String = when (n) {
        in 0..599 -> "B1"
        in 1200..1949 -> "B3"
        in 2400..2649 -> "B5"
        in 3450..3799 -> "B8"
        in 9210..9659 -> "B28"
        in 38650..39649 -> "B40"
        in 39650..41589 -> "B41"
        else -> "Unmapped (EARFCN $n)"
    }

    private fun networkName(type: Int): String = when (type) {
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

    private fun saveSpot() {
        val name = spotName.text.toString().trim()
        val dbm = currentDbm
        if (name.isEmpty()) {
            Toast.makeText(this, "Enter a location name first", Toast.LENGTH_SHORT).show()
            return
        }
        if (dbm == null) {
            Toast.makeText(this, "No valid dBm reading available", Toast.LENGTH_SHORT).show()
            return
        }
        spotReadings.removeAll { it.first.equals(name, ignoreCase = true) }
        spotReadings.add(name to dbm)
        updateSpotResults()
        Toast.makeText(this, "Reception saved", Toast.LENGTH_SHORT).show()
    }

    private fun updateSpotResults() {
        spotResults.text = if (spotReadings.isEmpty()) {
            "No saved spots yet."
        } else {
            "BEST RSRP / dBm READING FIRST\n\n" +
                spotReadings.sortedByDescending { it.second }
                    .mapIndexed { i, item -> "${i + 1}. ${item.first}: ${item.second} dBm" }
                    .joinToString("\n")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == permissionRequest) {
            if (grantResults.isNotEmpty() &&
                grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                refreshCellInfo()
            } else {
                statusView.text = "Phone and precise Location permissions are needed for cell diagnostics."
            }
        }
    }
}
