package com.pickle.memowidget

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.lifecycle.lifecycleScope
import com.pickle.memowidget.data.MemoRepository
import com.pickle.memowidget.data.NotionClient
import com.pickle.memowidget.ui.DarkUi
import com.pickle.memowidget.ui.NotionActions

class SettingsActivity : AppCompatActivity() {

    private lateinit var repo: MemoRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        DarkUi.applyActivityTheme(this)

        repo = MemoRepository(this)
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        findViewById<ImageView>(R.id.btn_settings_back).apply {
            setColorFilter(DarkUi.ink)
            setOnClickListener { finish() }
        }

        val blueThumb = ColorStateList.valueOf(Color.WHITE)
        val trackStates = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Color.parseColor("#3E91FF"), Color.parseColor("#C7C7CC"))
        )

        fun bindSwitch(id: Int, key: String, defaultVal: Boolean) {
            findViewById<SwitchCompat>(id).apply {
                thumbTintList = blueThumb
                trackTintList = trackStates
                isChecked = prefs.getBoolean(key, defaultVal)
                setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean(key, checked).apply()
                }
            }
        }

        bindSwitch(R.id.sw_notion_sync, "notion_sync", true)
        bindSwitch(R.id.sw_drive_sync, "drive_sync", true)
        bindSwitch(R.id.sw_dismiss_all_devices, "dismiss_all_devices", true)
        bindSwitch(R.id.sw_show_time_default, "show_time_default", true)
        bindSwitch(R.id.sw_remove_condition, "remove_condition", false)
        bindSwitch(R.id.sw_show_in_apps, "show_in_apps", true)
        bindSwitch(R.id.sw_pin_important, "pin_important", true)
        bindSwitch(R.id.sw_auto_delete, "auto_delete_completed", true)
        bindSwitch(R.id.sw_trash_enabled, "trash_enabled", true)

        // 노션 동기화 행 클릭 -> 팝업에서 '지금 동기화' 또는 '노션 연동 설정' (오른쪽 스위치는 그대로 동작)
        findViewById<View>(R.id.row_notion_sync).setOnClickListener {
            if (!NotionClient.ENABLED) {
                Toast.makeText(this, "노션 동기화가 꺼져 있습니다.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            DarkUi.showChoice(this, "노션 동기화", arrayOf("지금 동기화", "노션 연동 설정")) { which ->
                when (which) {
                    0 -> NotionActions.syncNowWithUi(this, repo, lifecycleScope)
                    1 -> NotionActions.showSettingsDialog(this, repo)
                }
            }
        }

        // 드라이브 동기화 행 클릭 -> 지금 동기화 또는 연동 설정
        findViewById<View>(R.id.row_drive_sync).setOnClickListener {
            DarkUi.showChoice(this, "드라이브 동기화", arrayOf("지금 드라이브 동기화", "드라이브 연동 설정")) { which ->
                returnAction(if (which == 0) ACTION_DRIVE_SYNC else ACTION_DRIVE_SETTINGS)
            }
        }

        // 알림 방식 & 알림 배경
        val txtAlertStyle = findViewById<TextView>(R.id.txt_alert_style)
        val txtAlertBgTitle = findViewById<TextView>(R.id.txt_alert_bg_title)
        val txtAlertBgSub = findViewById<TextView>(R.id.txt_alert_bg_sub)
        fun renderAlertStyle() {
            val style = prefs.getString("alert_style", "알림") ?: "알림"
            txtAlertStyle.text = style
            val enabled = style == "전체 화면"
            txtAlertBgTitle.setTextColor(if (enabled) DarkUi.ink else DarkUi.ink3)
            txtAlertBgSub.text = if (enabled) "기본 배경 사용 중" else "이 기능을 사용하려면 알림 방식을 전체 화면으로 변경하세요."
        }
        renderAlertStyle()
        findViewById<View>(R.id.row_alert_style).setOnClickListener {
            val cur = prefs.getString("alert_style", "알림") ?: "알림"
            prefs.edit().putString("alert_style", if (cur == "알림") "전체 화면" else "알림").apply()
            renderAlertStyle()
        }

        // 날짜 지정 리마인더 알림 시간 (48672.jpg 4개 옵션)
        val txtDateAlarmTime = findViewById<TextView>(R.id.txt_date_alarm_time)
        fun renderAlarmTime() {
            val v = prefs.getString("date_alarm_time", "알림 없음") ?: "알림 없음"
            val custom = prefs.getString("custom_alarm_time", "08:30") ?: "08:30"
            txtDateAlarmTime.text = if (v == "알림 직접 설정") "당일 $custom" else v
        }
        renderAlarmTime()
        findViewById<View>(R.id.row_date_alarm_time).setOnClickListener {
            val opts = arrayOf("알림 없음", "리마인더 당일 오전 7:00", "리마인더 당일 오전 9:00", "알림 직접 설정")
            DarkUi.showChoice(this, "날짜 지정 리마인더 알림 시간", opts) { which ->
                val chosen = opts[which]
                prefs.edit().putString("date_alarm_time", chosen).apply()
                if (chosen == "알림 직접 설정") {
                    TimePickerDialog(this, { _, h, m ->
                        val t = String.format("%02d:%02d", h, m)
                        prefs.edit().putString("custom_alarm_time", t).apply()
                        renderAlarmTime()
                    }, 8, 30, true).show()
                } else {
                    renderAlarmTime()
                }
            }
        }

        // 기본 카테고리
        val txtDefaultCat = findViewById<TextView>(R.id.txt_default_category)
        fun renderDefaultCat() {
            val cats = repo.getCategories()
            val cur = prefs.getString("default_category", cats.firstOrNull() ?: "할 일") ?: "할 일"
            txtDefaultCat.text = cur
        }
        renderDefaultCat()
        findViewById<View>(R.id.row_default_category).setOnClickListener {
            val cats = repo.getCategories().toTypedArray()
            if (cats.isNotEmpty()) {
                DarkUi.showChoice(this, "기본 카테고리", cats) { which ->
                    prefs.edit().putString("default_category", cats[which]).apply()
                    renderDefaultCat()
                }
            }
        }

        // 완료된 리마인더 삭제 기간
        val txtAutoDeletePeriod = findViewById<TextView>(R.id.txt_auto_delete_period)
        txtAutoDeletePeriod.text = prefs.getString("auto_delete_period", "1개월 후")
        findViewById<View>(R.id.row_auto_delete).setOnClickListener {
            val periods = arrayOf("1주 후", "1개월 후", "3개월 후", "6개월 후")
            DarkUi.showChoice(this, "완료된 리마인더 삭제", periods) { which ->
                prefs.edit().putString("auto_delete_period", periods[which]).apply()
                txtAutoDeletePeriod.text = periods[which]
            }
        }

        // 휴지통
        val trashCount = repo.countTrashed()
        findViewById<TextView>(R.id.txt_trash_label).text = if (trashCount > 0) "휴지통 ($trashCount)" else "휴지통"
        findViewById<View>(R.id.row_trash).setOnClickListener {
            startActivity(Intent(this, TrashActivity::class.java))
        }

        // 계정 잠금 · 비밀번호 변경
        findViewById<View>(R.id.row_account_pin).setOnClickListener {
            returnAction(ACTION_ACCOUNT_PIN)
        }

        // 데이터 및 백업
        findViewById<View>(R.id.row_bulk_import).setOnClickListener {
            returnAction(ACTION_BULK_IMPORT)
        }
        findViewById<View>(R.id.row_export_backup).setOnClickListener {
            returnAction(ACTION_EXPORT_BACKUP)
        }
        findViewById<View>(R.id.row_restore_backup).setOnClickListener {
            returnAction(ACTION_RESTORE_BACKUP)
        }
    }

    private fun returnAction(action: String) {
        setResult(RESULT_OK, Intent().putExtra(EXTRA_ACTION, action))
        finish()
    }

    companion object {
        const val PREFS_NAME = "pickle_reminder_settings"
        const val EXTRA_ACTION = "extra_settings_action"
        const val ACTION_DRIVE_SYNC = "drive_sync"
        const val ACTION_DRIVE_SETTINGS = "drive_settings"
        const val ACTION_ACCOUNT_PIN = "account_pin"
        const val ACTION_BULK_IMPORT = "bulk_import"
        const val ACTION_EXPORT_BACKUP = "export_backup"
        const val ACTION_RESTORE_BACKUP = "restore_backup"
    }
}
