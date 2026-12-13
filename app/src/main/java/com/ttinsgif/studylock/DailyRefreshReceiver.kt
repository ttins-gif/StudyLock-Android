package com.ttinsgif.studylock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class DailyRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val repo = ScheduleRepository(context)
        val state = repo.loadCached()
        LockScreenNotifier.showOrUpdate(context, state)
        LockScreenNotifier.scheduleMidnightRefresh(context)
    }
}
