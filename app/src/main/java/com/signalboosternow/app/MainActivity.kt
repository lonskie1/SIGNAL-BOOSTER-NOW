package com.signalboosternow.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telephony.CellInfoLte
import android.telephony.TelephonyManager
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt

@Suppress("DEPRECATION")
class MainActivity : Activity() {

    private lateinit var tm: TelephonyManager
    private lateinit var signalView: TextView
    private lateinit var networkView: TextView
    private lateinit var carrierView: TextView
    private lateinit var metricsView: TextView
    private lateinit var bandView: TextView
    private lateinit var statusView: TextView
    private lateinit var spotResults: TextView
    private lateinit var spotName: EditText
    private lateinit var testView: TextView
    private lateinit var adviceView: TextView
    private lateinit var comparisonView: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val permissionRequest = 100
    private val testReadings = mutableListOf<Reading>()
    private val spotReadings = mutableListOf<Spot>()
    private var currentReading: Reading? = null
    private var testRunning = false
    private var testCount = 0
    private var testName = ""
    private var beforeReading: Reading? = null

    private data class Reading(
        val dbm: Int?,
        val rsrp: Int?,
        val rsrq: Int?,
        val rssnr: Int?,
        val band: String,
        val earfcn: Int?,
        val pci: Int?
    )

    private data class Spot(
        val name: String,
        val reading: Reading
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tm = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
        buildDashboard()
        checkPermissions()
    }

    private fun label(
        value: String,
        size: Float,
        color: Int,
        centered: Boolean = true
    ) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        gravity = if (centered) Gravity.CENTER else Gravity.START
        setPadding(8, 9, 8, 9)
    }

    private fun buildDashboard() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(22, 24, 22, 24)
            setBackgroundColor(0xFF0B1220.toInt())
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

        root.addView(label("SMART SIGNAL QUALITY ANALYZER", 18f, 0xFF55E6C1.toInt()))
        adviceView = label("Waiting for cellular measurements.", 15f, 0xFFCFD9E8.toInt(), false)
        root.addView(adviceView)

        root.addView(label("10-READING RECEPTION TEST", 18f, 0xFF55E6C1.toInt()))
        root.addView(label(
            "Keep the phone in one position during the test. " +
            "Ten readings are collected at approximately 2-second intervals.",
            13f, 0xFFCFD9E8.toInt(), false
        ))
        testView = label("No test running.", 14f, 0xFFFFFFFF.toInt(), false)
        root.addView(testView)

        addButton("START 10-READING TEST") { startReceptionTest() }
        addButton("CANCEL TEST") { cancelReceptionTest() }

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
        spotResults = label("No saved spots yet.", 14f, 0xFFFFFFFF.toInt(), false)
        root.addView(spotResults)

        root.addView(label("BEFORE / AFTER COMPARISON", 18f, 0xFF55E6C1.toInt()))
        comparisonView = label("No baseline saved.", 14f, 0xFFCFD9E8.toInt(), false)
        root.addView(comparisonView)
        addButton("SAVE CURRENT AS BEFORE") {
            val reading = currentReading
            if (reading == null) {
                Toast.makeText(this, "Refresh readings first", Toast.LENGTH_SHORT).show()
            } else {
                beforeReading = reading
                comparisonView.text = "Baseline saved: ${reading.dbm ?: "Unavailable"} dBm\nRefresh after repositioning to compare."
            }
        }
        addButton("COMPARE AFTER REPOSITIONING") { compareReadings() }

        root.addView(label("HARDWARE CAPABILITY DIAGNOSTICS", 18f, 0xFF55E6C1.toInt()))
        root.addView(label(
            "The phone has a built-in cellular antenna and RF hardware.\n" +
            "Standard Android apps cannot directly increase antenna gain or modem transmit power.\n" +
            "External cellular antennas require a manufacturer-supported RF path or compatible certified equipment.\n\n" +
            "This app analyzes reception and helps identify better device placement. It does not amplify or retransmit radio signals.",
            14f, 0xFFCFD9E8.toInt(), false
        ))

        root.addView(label("HOW TO GET USEFUL RESULTS", 18f, 0xFF55E6C1.toInt()))
        root.addView(label(
            "1. Refresh readings at the first location.\n" +
            "2. Start the 10-reading test and keep the device still.\n" +
            "3. Save the location and repeat elsewhere.\n" +
            "4. Compare signal quality, not just signal bars.\n" +
            "5. Repeat at similar times when comparing locations.\n" +
            "6. A stronger RSRP does not always mean faster internet; interference and tower congestion matter.",
            14f, 0xFFCFD9E8.toInt(), false
        ))

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun hasPermissions(): Boolean {
        return checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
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

    private fun readCell(): Reading? {
        if (!hasPermissions()) return null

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
            val earfcn = identity.earfcn.takeIf { it != Int.MAX_VALUE }
            val pci = identity.pci.takeIf { it != Int.MAX_VALUE }

            return Reading(
                dbm, rsrp, rsrq, rssnr,
                earfcn?.let { lteBandFromEarfcn(it) } ?: "Unknown / unavailable",
                earfcn, pci
            )
        }

        val fallback = tm.signalStrength?.cellSignalStrengths
            ?.map { it.dbm }
            ?.filter { it != Int.MAX_VALUE && it < 0 }
            ?.maxOrNull()

        return fallback?.let {
            Reading(it, null, null, null, "No LTE cell information", null, null)
        }
    }

    private fun refreshCellInfo() {
        if (!hasPermissions()) {
            statusView.text = "Grant Phone and precise Location permissions, then refresh."
            return
        }

        try {
            networkView.text = "Data network: ${networkName(tm.dataNetworkType)}"
            carrierView.text =
                "SIM: ${tm.simOperatorName.ifBlank { "Unavailable" }}\n" +
                "Network: ${tm.networkOperatorName.ifBlank { "Unavailable" }}"

            val reading = readCell()
            currentReading = reading

            if (reading != null) {
                signalView.text = "${reading.dbm ?: "Unavailable"} dBm"
                metricsView.text =
                    "RSRP: ${reading.rsrp?.let { "$it dBm" } ?: "Unavailable"}\n" +
                    "RSRQ: ${reading.rsrq?.let { "$it dB" } ?: "Unavailable"}\n" +
                    "SINR (Android RSSNR): ${reading.rssnr?.let { "$it dB" } ?: "Unavailable"}"

                bandView.text =
                    "LTE band: ${reading.band}\n" +
                    "EARFCN: ${reading.earfcn ?: "Unavailable"}\n" +
                    "PCI: ${reading.pci ?: "Unavailable"}"

                statusView.text = "Cellular data received. Values depend on modem and Android/OEM exposure."
                updateAdvice(reading)
            } else {
                signalView.text = "Unavailable"
                metricsView.text = "RSRP: Unavailable\nRSRQ: Unavailable\nSINR (RSSNR): Unavailable"
                bandView.text = "LTE band: Unavailable\nEARFCN: Unavailable\nPCI: Unavailable"
                statusView.text = "No usable cell details returned. Check Location services and permissions."
                adviceView.text = "Insufficient measurements. Try refreshing with Location services enabled."
            }
        } catch (e: SecurityException) {
            statusView.text = "Android restricted cell information. Check permissions."
        } catch (e: Exception) {
            statusView.text = "Cellular read failed: ${e.javaClass.simpleName}"
        }
    }

    private fun updateAdvice(r: Reading) {
        val notes = mutableListOf<String>()

        val rsrp = r.rsrp
        if (rsrp != null) {
            notes.add(
                when {
                    rsrp >= -90 -> "RSRP: Strong reference signal."
                    rsrp >= -100 -> "RSRP: Fair reference signal."
                    rsrp >= -110 -> "RSRP: Weak reference signal."
                    else -> "RSRP: Very weak reference signal."
                }
            )
        }

        val rsrq = r.rsrq
        if (rsrq != null) {
            notes.add(
                when {
                    rsrq >= -10 -> "RSRQ: Good reported signal quality."
                    rsrq >= -15 -> "RSRQ: Moderate quality; interference or load may matter."
                    else -> "RSRQ: Poor quality; compare other locations."
                }
            )
        }

        val snr = r.rssnr
        if (snr != null) {
            notes.add(
                when {
                    snr >= 13 -> "RSSNR: Good reported signal-to-noise quality."
                    snr >= 5 -> "RSSNR: Moderate."
                    else -> "RSSNR: Low; noise or interference may be affecting quality."
                }
            )
        }

        notes.add("Try another safe position and compare repeated readings.")
        adviceView.text = notes.joinToString("\n")
    }

    private fun startReceptionTest() {
        if (testRunning) {
            Toast.makeText(this, "Test already running", Toast.LENGTH_SHORT).show()
            return
        }
        if (!hasPermissions()) {
            checkPermissions()
            return
        }

        testName = spotName.text.toString().trim().ifBlank { "Unnamed location" }
        testReadings.clear()
        testCount = 0
        testRunning = true
        testView.text = "Starting test..."
        collectNextReading()
    }

    private fun collectNextReading() {
        if (!testRunning) return

        val reading = try {
            readCell()
        } catch (_: Exception) {
            null
        }

        if (reading != null) testReadings.add(reading)
        testCount++

        testView.text = "Location: $testName\nReading $testCount of 10\nValid readings: ${testReadings.size}"

        if (testCount >= 10) {
            finishReceptionTest()
        } else {
            handler.postDelayed({ collectNextReading() }, 2000)
        }
    }

    private fun finishReceptionTest() {
        testRunning = false

        if (testReadings.isEmpty()) {
            testView.text = "Test finished, but no valid readings were returned."
            return
        }

        val averageDbm = average(testReadings.mapNotNull { it.dbm })
        val averageRsrp = average(testReadings.mapNotNull { it.rsrp })
        val averageRsrq = average(testReadings.mapNotNull { it.rsrq })
        val averageSnr = average(testReadings.mapNotNull { it.rssnr })

        val lines = mutableListOf(
            "TEST COMPLETE: $testName",
            "Valid readings: ${testReadings.size}/10",
            "Average signal: ${averageDbm?.let { "$it dBm" } ?: "Unavailable"}",
            "Average RSRP: ${averageRsrp?.let { "$it dBm" } ?: "Unavailable"}",
            "Average RSRQ: ${averageRsrq?.let { "$it dB" } ?: "Unavailable"}",
            "Average RSSNR: ${averageSnr?.let { "$it dB" } ?: "Unavailable"}"
        )

        if (averageDbm != null) {
            lines.add("Signal variation: ${signalSpread(testReadings.mapNotNull { it.dbm })} dB")
        }

        testView.text = lines.joinToString("\n")

        val summary = Reading(
            averageDbm, averageRsrp, averageRsrq, averageSnr,
            testReadings.last().band,
            testReadings.last().earfcn,
            testReadings.last().pci
        )
        currentReading = summary
        updateAdvice(summary)

        Toast.makeText(this, "Reception test completed", Toast.LENGTH_SHORT).show()
    }

    private fun cancelReceptionTest() {
        if (!testRunning) return
        testRunning = false
        handler.removeCallbacksAndMessages(null)
        testView.text = "Test cancelled. ${testReadings.size} valid readings collected."
    }

    private fun average(values: List<Int>): Int? =
        if (values.isEmpty()) null else values.average().roundToInt()

    private fun signalSpread(values: List<Int>): Int =
        if (values.isEmpty()) 0 else values.maxOrNull()!! - values.minOrNull()!!

    private fun saveSpot() {
        val name = spotName.text.toString().trim()
        val reading = currentReading

        if (name.isEmpty()) {
            Toast.makeText(this, "Enter a location name first", Toast.LENGTH_SHORT).show()
            return
        }
        if (reading?.dbm == null) {
            Toast.makeText(this, "No valid dBm reading available", Toast.LENGTH_SHORT).show()
            return
        }

        spotReadings.removeAll { it.name.equals(name, ignoreCase = true) }
        spotReadings.add(Spot(name, reading))
        updateSpotResults()
        Toast.makeText(this, "Reception saved", Toast.LENGTH_SHORT).show()
    }

    private fun updateSpotResults() {
        spotResults.text = if (spotReadings.isEmpty()) {
            "No saved spots yet."
        } else {
            "Locations ranked by signal and quality:\n\n" +
                spotReadings.sortedWith(
                    compareByDescending<Spot> { it.reading.rsrp ?: it.reading.dbm ?: -200 }
                        .thenByDescending { it.reading.rsrq ?: -200 }
                        .thenByDescending { it.reading.rssnr ?: -200 }
                ).mapIndexed { i, spot ->
                    "${i + 1}. ${spot.name}\n" +
                    "RSRP / signal: ${spot.reading.rsrp ?: spot.reading.dbm} dBm\n" +
                    "RSRQ: ${spot.reading.rsrq ?: "Unavailable"} dB | " +
                    "RSSNR: ${spot.reading.rssnr ?: "Unavailable"} dB"
                }.joinToString("\n\n")
        }
    }

    private fun compareReadings() {
        val before = beforeReading
        val after = currentReading

        if (before?.dbm == null || after?.dbm == null) {
            comparisonView.text = "Save a baseline and refresh readings after repositioning."
            return
        }

        val delta = after.dbm - before.dbm
        val direction = when {
            delta > 0 -> "Signal improved by $delta dB."
            delta < 0 -> "Signal decreased by ${-delta} dB."
            else -> "Signal level is unchanged."
        }

        comparisonView.text =
            "Before: ${before.dbm} dBm\n" +
            "After: ${after.dbm} dBm\n" +
            direction + "\n" +
            "RSRP before/after: ${before.rsrp ?: "N/A"} / ${after.rsrp ?: "N/A"} dBm\n" +
            "RSRQ before/after: ${before.rsrq ?: "N/A"} / ${after.rsrq ?: "N/A"} dB\n" +
            "RSSNR before/after: ${before.rssnr ?: "N/A"} / ${after.rssnr ?: "N/A"} dB\n\n" +
            "Compare at similar times; tower load and changing network conditions can affect results."
    }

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

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == permissionRequest) {
            if (grantResults.isNotEmpty() && grantResults.all {
                    it == PackageManager.PERMISSION_GRANTED
                }) {
                refreshCellInfo()
            } else {
                statusView.text = "Phone and precise Location permissions are needed for cell diagnostics."
            }
        }
    }

    override fun onDestroy() {
        testRunning = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
