package com.khoinguyen.skyfidata

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.khoinguyen.skyfidata.data.Prefs
import com.khoinguyen.skyfidata.data.SkyFiApi
import com.khoinguyen.skyfidata.data.SyncScheduler
import com.khoinguyen.skyfidata.data.normalizeMsisdn
import com.khoinguyen.skyfidata.notify.Notifier
import com.khoinguyen.skyfidata.util.Fmt
import com.khoinguyen.skyfidata.widget.SkyFiSmallWidgetProvider
import com.khoinguyen.skyfidata.widget.SkyFiWideWidgetProvider
import com.khoinguyen.skyfidata.widget.SkyFiWidgetProvider
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var inputLayout: TextInputLayout
    private lateinit var inputPhone: TextInputEditText
    private lateinit var btnRefresh: MaterialButton
    private lateinit var btnWidget: MaterialButton
    private lateinit var btnWidgetWideSmall: MaterialButton
    private lateinit var btnWidgetWide: MaterialButton
    private lateinit var tvPackage: TextView
    private lateinit var tvRemain: TextView
    private lateinit var tvUsed: TextView
    private lateinit var tvExpiry: TextView
    private lateinit var tvUpdated: TextView
    private lateinit var tvStatus: TextView
    private lateinit var progress: LinearProgressIndicator
    private var refreshing = false

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // targetSdk 35 ép edge-to-edge: chừa chỗ cho status/nav bar
        val rootScroll = findViewById<View>(R.id.rootScroll)
        ViewCompat.setOnApplyWindowInsetsListener(rootScroll) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        inputLayout = findViewById(R.id.inputLayout)
        inputPhone = findViewById(R.id.inputPhone)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnWidget = findViewById(R.id.btnWidget)
        btnWidgetWideSmall = findViewById(R.id.btnWidget2x1)
        btnWidgetWide = findViewById(R.id.btnWidgetWide)
        tvPackage = findViewById(R.id.tvPackage)
        tvRemain = findViewById(R.id.tvRemain)
        tvUsed = findViewById(R.id.tvUsed)
        tvExpiry = findViewById(R.id.tvExpiry)
        tvUpdated = findViewById(R.id.tvUpdated)
        tvStatus = findViewById(R.id.tvStatus)
        progress = findViewById(R.id.progress)
        progress.max = 1000

        btnRefresh.setOnClickListener { saveAndRefresh() }
        inputPhone.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveAndRefresh()
                true
            } else false
        }
        btnWidget.setOnClickListener { pinWidget(SkyFiSmallWidgetProvider::class.java) }
        btnWidgetWideSmall.setOnClickListener { pinWidget(SkyFiWideWidgetProvider::class.java) }
        btnWidgetWide.setOnClickListener { pinWidget(SkyFiWidgetProvider::class.java) }

        val saved = Prefs.getMsisdn(this)
        if (saved != null) inputPhone.setText(saved)
        render()

        askNotificationPermission()
        Notifier.ensureChannel(this)

        if (saved != null && shouldAutoRefresh()) refresh(saved)
    }

    private fun saveAndRefresh() {
        val norm = normalizeMsisdn(inputPhone.text?.toString().orEmpty())
        if (norm == null) {
            inputLayout.error = getString(R.string.invalid_number)
            return
        }
        inputLayout.error = null
        Prefs.setMsisdn(this, norm)
        inputPhone.setText(norm)
        refresh(norm)
    }

    private fun refresh(msisdn: String) {
        if (refreshing) return
        refreshing = true
        btnRefresh.isEnabled = false
        btnRefresh.setText(R.string.checking)
        setProgressIndeterminate(true)
        tvStatus.text = getString(R.string.checking)
        tvStatus.visibility = View.VISIBLE
        tvStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))

        lifecycleScope.launch {
            val result = SkyFiApi.fetchPackage(msisdn)
            result.onSuccess { pkg ->
                Prefs.savePackage(this@MainActivity, pkg)
                Prefs.setLastError(this@MainActivity, null)
                Prefs.setLastTry(this@MainActivity, System.currentTimeMillis())
                Notifier.maybeNotifyLowData(this@MainActivity, pkg)
            }.onFailure { e ->
                Prefs.setLastError(this@MainActivity, e.message ?: "Lỗi không xác định")
                Prefs.setLastTry(this@MainActivity, System.currentTimeMillis())
            }
            SkyFiWidgetProvider.updateAll(this@MainActivity)
            SyncScheduler.ensurePeriodic(this@MainActivity)
            refreshing = false
            btnRefresh.isEnabled = true
            btnRefresh.setText(R.string.check_now)
            setProgressIndeterminate(false)
            render()
            if (result.isSuccess) {
                tvStatus.announceForAccessibility(getString(R.string.updated_announce))
            }
        }
    }

    private fun setProgressIndeterminate(indeterminate: Boolean) {
        // Material yêu cầu ẩn indicator trước khi đổi chế độ determinate/indeterminate
        progress.visibility = View.INVISIBLE
        progress.isIndeterminate = indeterminate
        progress.visibility = View.VISIBLE
    }

    private fun render() {
        val pkg = Prefs.getPackage(this)
        val err = Prefs.getLastError(this)
        val lastTry = Prefs.getLastTry(this)

        if (pkg == null) {
            tvPackage.setText(R.string.no_data)
            tvRemain.setText(R.string.dash)
            tvUsed.setText(R.string.enter_number_hint)
            tvExpiry.setText(R.string.expiry_empty)
            tvUpdated.visibility = View.GONE
            tvRemain.setTextColor(ContextCompat.getColor(this, R.color.accent))
            progress.setProgressCompat(0, false)
            progress.contentDescription = getString(R.string.progress_desc_empty)
            // Không phơi lỗi kỹ thuật (HTTP xxx...) ra UI
            tvStatus.text = if (err != null) getString(R.string.error_retry) else ""
            tvStatus.visibility = if (err != null) View.VISIBLE else View.GONE
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.warn))
            return
        }

        tvPackage.text = pkg.packageName.ifBlank { getString(R.string.package_fallback) }
        tvRemain.text = Fmt.formatMb(pkg.remainDataMb)
        val used = (pkg.totalDataMb - pkg.remainDataMb).coerceAtLeast(0)
        tvUsed.text = getString(
            R.string.total_used_format,
            Fmt.formatMb(pkg.totalDataMb), Fmt.formatMb(used)
        )
        tvExpiry.text = getString(R.string.expiry_format, Fmt.prettyDateTime(pkg.toDate))
        tvUpdated.text = getString(R.string.updated_format, Fmt.prettyTime(pkg.updatedAt))
        tvUpdated.visibility = View.VISIBLE

        val permille = if (pkg.totalDataMb > 0) {
            ((pkg.remainDataMb.toDouble() / pkg.totalDataMb) * 1000).toInt().coerceIn(0, 1000)
        } else 0
        progress.setProgressCompat(permille, true)
        progress.contentDescription = getString(
            R.string.progress_desc_format, permille / 10,
            Fmt.formatMb(pkg.remainDataMb), Fmt.formatMb(pkg.totalDataMb)
        )

        val low = Fmt.isLowData(pkg.remainDataMb, pkg.totalDataMb)
        tvRemain.setTextColor(ContextCompat.getColor(this, if (low) R.color.warn else R.color.accent))

        when {
            err != null -> {
                tvStatus.text = getString(
                    R.string.last_error_retry, Fmt.prettyTime(lastTry)
                )
                tvStatus.setTextColor(ContextCompat.getColor(this, R.color.warn))
                tvStatus.visibility = View.VISIBLE
            }
            low -> {
                // Cảnh báo bằng chữ, không chỉ bằng màu
                tvStatus.text = getString(
                    R.string.low_data_format, Fmt.formatMb(pkg.remainDataMb)
                )
                tvStatus.setTextColor(ContextCompat.getColor(this, R.color.warn))
                tvStatus.visibility = View.VISIBLE
            }
            else -> {
                tvStatus.text = ""
                tvStatus.visibility = View.GONE
            }
        }
    }

    private fun shouldAutoRefresh(): Boolean {
        val last = Prefs.getLastTry(this)
        return System.currentTimeMillis() - last > 5 * 60 * 1000L
    }

    private fun pinWidget(provider: Class<*>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(AppWidgetManager::class.java)
            if (mgr != null && mgr.isRequestPinAppWidgetSupported) {
                mgr.requestPinAppWidget(ComponentName(this, provider), null, null)
                return
            }
        }
        Toast.makeText(this, R.string.pin_widget_hint, Toast.LENGTH_LONG).show()
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}