package com.example.mocklocation

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    // ---- colors (iOS) ----
    private val bg = Color.parseColor("#F2F2F7")
    private val ink = Color.parseColor("#1C1C1E")
    private val sub = Color.parseColor("#8E8E93")
    private val sep = Color.parseColor("#E5E5EA")
    private val green = Color.parseColor("#34C759")
    private val blue = Color.parseColor("#007AFF")
    private val orange = Color.parseColor("#FF9500")

    private lateinit var devSwitch: IosSwitch
    private lateinit var mockSwitch: IosSwitch
    private lateinit var startSwitch: IosSwitch
    private lateinit var devSub: TextView
    private lateinit var mockSub: TextView
    private lateinit var statusText: TextView
    private lateinit var helperCard: LinearLayout
    private lateinit var latInput: EditText
    private lateinit var lngInput: EditText

    private val running get() = MockService.running

    private val serviceListener: () -> Unit = {
        MockService.lastError?.let { toast(it); MockService.lastError = null }
        startSwitch.setChecked(MockService.running)
        refreshState()
    }

    private val liveUpdate = object : android.text.TextWatcher {
        override fun afterTextChanged(e: android.text.Editable?) {
            if (running) parseInputs()?.let { (a, b) -> MockService.start(this@MainActivity, a, b) }
        }
        override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
        override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
    }

    // ------------------------------------------------------------------ UI

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(32))
        }
        root.addView(text("Fake Location", 34f, ink, bold = true))
        root.addView(text("Developer mode, mock app aur location - sab ek jagah", 14f, sub).apply {
            setPadding(0, dp(2), 0, dp(6))
        })

        // ---- Setup card ----
        root.addView(sectionLabel("SETUP"))
        val setup = card()
        devSwitch = IosSwitch(this)
        mockSwitch = IosSwitch(this)
        val (devRow, devSubView) = row("Developer Mode", "...", devSwitch)
        val (mockRow, mockSubView) = row("Mock Location App", "...", mockSwitch)
        devSub = devSubView
        mockSub = mockSubView
        setup.addView(devRow)
        setup.addView(divider())
        setup.addView(mockRow)
        root.addView(setup)

        // ---- One-time setup helper (sirf jab permission na ho) ----
        helperCard = card().apply {
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(text("Ek dafa ka setup", 15f, orange, bold = true))
            addView(text(
                "Android kisi app ko khud se Developer Mode on karne nahi deta, jab tak ek dafa " +
                    "permission na di jaye. Phone ko USB se PC se jorein (USB debugging on) aur yeh " +
                    "command chalayein. Uske baad dono switch sirf tap se kaam karenge.",
                13f, sub
            ).apply { setPadding(0, dp(6), 0, dp(10)) })
            addView(pill("ADB command copy karein") {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("adb", DevSetup.adbCommand(packageName)))
                toast("Copy ho gaya")
            })
            addView(pill("Settings seedha kholein (manual)") { DevSetup.openDevOptions(this@MainActivity) }
                .apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(8) })
        }
        root.addView(helperCard)

        // ---- Location card ----
        root.addView(sectionLabel("LOCATION"))
        val loc = card().apply { setPadding(dp(16), dp(14), dp(16), dp(14)) }
        latInput = input("Latitude (e.g. 24.8607)")
        lngInput = input("Longitude (e.g. 67.0011)")
        loc.addView(latInput)
        loc.addView(lngInput.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(10) })
        root.addView(loc)

        // ---- Start card ----
        root.addView(sectionLabel("MOCK"))
        val start = card()
        startSwitch = IosSwitch(this)
        val (startRow, _) = row("Start Mock Location", "ON karte hi location push hoti rahegi", startSwitch)
        start.addView(startRow)
        root.addView(start)

        statusText = text("Band hai", 15f, sub).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        }
        root.addView(statusText)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
            addView(root)
        })

        wireSwitches()
        latInput.addTextChangedListener(liveUpdate)
        lngInput.addTextChangedListener(liveUpdate)
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        refreshState(animate = false)
    }

    private fun wireSwitches() {
        // Developer Mode on/off (7 tap ki jagah)
        devSwitch.onToggle = { want ->
            if (DevSetup.canWriteSecure(this)) {
                if (!want) MockService.stop(this)
                val ok = DevSetup.setDev(this, want)
                if (!ok) toast("Developer Mode change nahi ho saka")
                refreshState()
                ok
            } else if (!want) {
                // permission nahi: Developer options screen kholein, wahan upar wale switch se band karein
                toast("Upar ke On/Off switch se Developer options band karein")
                DevSetup.openDevOptions(this)
                false
            } else {
                // pehle root try karein, warna one-time setup dikhayein
                Thread {
                    val ok = DevSetup.rootGrantAll(packageName)
                    runOnUiThread {
                        if (ok && DevSetup.canWriteSecure(this)) DevSetup.setDev(this, want)
                        else toast("Permission nahi mili - neeche 'Ek dafa ka setup' dekhein")
                        refreshState()
                    }
                }.start()
                false
            }
        }

        // "Select mock location app" me is app ko chunna
        mockSwitch.onToggle = { want ->
            if (!DevSetup.isDevEnabled(this)) {
                toast("Pehle Developer Mode on karein")
                false
            } else {
                Thread {
                    val ok = DevSetup.rootMockApp(packageName, want)
                    runOnUiThread {
                        if (!ok) {
                            toast("Developer options me 'Select mock location app' me Fake Location chunein")
                            DevSetup.openDevOptions(this)
                        }
                        refreshState()
                    }
                }.start()
                false // switch refreshState() se animate hoga
            }
        }

        // Start / Stop
        startSwitch.onToggle = { want -> if (want) startMock() else { MockService.stop(this); true } }
    }

    override fun onResume() {
        super.onResume()
        MockService.listener = serviceListener
        startSwitch.setChecked(MockService.running, false)
        if (MockService.running) {
            latInput.setText(MockService.lat.toString()); lngInput.setText(MockService.lng.toString())
        }
        refreshState()
    }

    override fun onPause() {
        MockService.listener = null
        super.onPause()
    }

    /** Teeno switch ko asal system state ke mutabiq animate karta hai. */
    private fun refreshState(animate: Boolean = true) {
        if (!::devSwitch.isInitialized) return
        val dev = DevSetup.isDevEnabled(this)
        val mock = dev && DevSetup.isMockApp(this)

        devSwitch.setChecked(dev, animate)
        mockSwitch.setChecked(mock, animate)
        devSub.text = if (dev) "On hai" else "Off hai"
        mockSub.text = when {
            mock -> "Fake Location select hai"
            dev -> "Abhi select nahi"
            else -> "Pehle Developer Mode on karein"
        }
        helperCard.visibility =
            if (!DevSetup.canWriteSecure(this) || (dev && !mock)) View.VISIBLE else View.GONE

        if (running && !(dev && mock)) {
            MockService.stop(this)
            startSwitch.setChecked(false, animate)
        }
        updateStatus()
    }

    private fun updateStatus() {
        if (running) {
            statusText.text = "Chal raha hai: ${MockService.lat}, ${MockService.lng}"
            statusText.setTextColor(green)
        } else {
            statusText.text = "Band hai"
            statusText.setTextColor(sub)
        }
    }

    // ------------------------------------------------------------ mock logic

    private fun parseInputs(): Pair<Double, Double>? {
        val a = latInput.text.toString().trim().toDoubleOrNull()
        val b = lngInput.text.toString().trim().toDoubleOrNull()
        if (a == null || b == null || a !in -90.0..90.0 || b !in -180.0..180.0) return null
        return a to b
    }

    private fun startMock(): Boolean {
        val (a, b) = parseInputs() ?: run {
            toast("Sahi latitude/longitude likhein")
            return false
        }
        if (!DevSetup.isDevEnabled(this) || !DevSetup.isMockApp(this)) {
            toast("Pehle upar Developer Mode aur Mock Location App on karein")
            return false
        }
        MockService.start(this, a, b)
        return true
    }

    // ---------------------------------------------------------- view helpers

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radiusDp).toFloat()
    }

    private fun text(s: String, sp: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun sectionLabel(s: String) = text(s, 12f, sub).apply {
        setPadding(dp(16), dp(22), 0, dp(6))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(Color.WHITE, 18)
        setPadding(dp(16), dp(4), dp(16), dp(4))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) }
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(sep)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
    }

    private fun row(title: String, subtitle: String, sw: IosSwitch): Pair<LinearLayout, TextView> {
        val subView = text(subtitle, 13f, sub)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(title, 17f, ink))
            addView(subView)
        }
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(12))
            addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(sw)
        }
        return r to subView
    }

    private fun input(hint: String) = EditText(this).apply {
        this.hint = hint
        setHintTextColor(sub)
        setTextColor(ink)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        inputType = InputType.TYPE_CLASS_NUMBER or
            InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
        background = rounded(bg, 12)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun pill(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(blue)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(Color.parseColor("#E8F1FF"), 12)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        setOnClickListener { onClick() }
    }
}
