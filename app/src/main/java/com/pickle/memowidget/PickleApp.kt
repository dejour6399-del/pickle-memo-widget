package com.pickle.memowidget

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.pickle.memowidget.data.AccountVault

/** 앱이 화면에서 완전히 사라지면(홈으로 나가기·앱 닫기) 계정 PIN 세션을 자동으로 잠근다. */
class PickleApp : Application() {
    private var started = 0

    override fun onCreate() {
        super.onCreate()
        com.pickle.memowidget.ui.DarkUi.init(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) { started++ }
            override fun onActivityStopped(activity: Activity) {
                started--
                if (started <= 0 && !activity.isChangingConfigurations) AccountVault.lockSession()
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
