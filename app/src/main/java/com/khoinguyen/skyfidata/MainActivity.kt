package com.khoinguyen.skyfidata

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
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

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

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
            inputLayout.error = "Số không hợp lệ. Ví dụ: 1298765432 hoặc +84 129 876 5432"
            return
        }
        inputLayout.error = null
        Prefs.setMsisdn(this, norm)
        inputPhone.setText(norm)
        refresh(norm)
    }

    private fun refresh(msisdn: String) {
        btnRefresh.isEnabled = false
        tvStatus.text = "Đang kiểm tra…"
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
            btnRefresh.isEnabled = true
            render()
        }
    }

    private fun render() {
        val pkg = Prefs.getPackage(this)
        val err = Prefs.getLastError(this)
        val lastTry = Prefs.getLastTry(this)

        if (pkg == null) {
            tvPackage.text = "Chưa có dữ liệu"
            tvRemain.text = "—"
            tvUsed.text = "Nhập số SkyFi và bấm Kiểm tra"
            tvExpiry.text = "Hạn gói: —"
            tvUpdated.text = ""
            progress.setProgressCompat(0, false)
            tvStatus.text = err?.let { "Lỗi: $it" }.orEmpty()
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.warn))
            return
        }

        tvPackage.text = pkg.packageName.ifBlank { "Gói cước" }
        tvRemain.text = Fmt.formatMb(pkg.remainDataMb)
        val used = (pkg.totalDataMb - pkg.remainDataMb).coerceAtLeast(0)
        tvUsed.text = "Còn ${Fmt.formatMb(pkg.remainDataMb)} / ${Fmt.formatMb(pkg.totalDataMb)} • đã dùng ${Fmt.formatMb(used)}"
        tvExpiry.text = "Hạn gói: ${Fmt.prettyDateTime(pkg.toDate)}"
        tvUpdated.text = "Cập nhật: ${Fmt.prettyTime(pkg.updatedAt)}"

        val permille = if (pkg.totalDataMb > 0) {
            ((pkg.remainDataMb.toDouble() / pkg.totalDataMb) * 1000).toInt().coerceIn(0, 1000)
        } else 0
        progress.setProgressCompat(permille, true)

        val low = pkg.totalDataMb > 0 && pkg.remainDataMb <= Notifier.LOW_DATA_THRESHOLD_MB
        tvRemain.setTextColor(ContextCompat.getColor(this, if (low) R.color.warn else R.color.accent))

        if (err != null) {
            tvStatus.text = "Lần cập nhật gần nhất lỗi: $err (${Fmt.prettyTime(lastTry)})"
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.warn))
        } else {
            tvStatus.text = ""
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
        Toast.makeText(
            this,
            "Giữ màn hình chính → Tiện ích → SkyFi Data để thêm widget",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}