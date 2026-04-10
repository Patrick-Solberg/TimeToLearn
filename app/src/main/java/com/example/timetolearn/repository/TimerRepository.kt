package com.example.timetolearn.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.timerDataStore by preferencesDataStore(name = "active_timer")

class TimerRepository(private val context: Context) {
    private val runningKey = booleanPreferencesKey("running")
    private val skillIdKey = longPreferencesKey("skill_id")
    private val startKey = longPreferencesKey("start_epoch")

    val activeTimer: Flow<ActiveTimer?> = context.timerDataStore.data.map { prefs ->
        val running = prefs[runningKey] ?: false
        val skillId = prefs[skillIdKey]
        val start = prefs[startKey]
        if (running && skillId != null && start != null) {
            ActiveTimer(skillId = skillId, startEpochMillis = start)
        } else {
            null
        }
    }

    suspend fun getActiveTimerNow(): ActiveTimer? = activeTimer.first()

    suspend fun startTimer(skillId: Long, startEpochMillis: Long) {
        context.timerDataStore.edit { prefs ->
            prefs[runningKey] = true
            prefs[skillIdKey] = skillId
            prefs[startKey] = startEpochMillis
        }
    }

    suspend fun clearTimer() {
        context.timerDataStore.edit { prefs ->
            prefs[runningKey] = false
            prefs.remove(skillIdKey)
            prefs.remove(startKey)
        }
    }

    suspend fun setActiveTimer(timer: ActiveTimer?) {
        context.timerDataStore.edit { prefs ->
            if (timer == null) {
                prefs[runningKey] = false
                prefs.remove(skillIdKey)
                prefs.remove(startKey)
            } else {
                prefs[runningKey] = true
                prefs[skillIdKey] = timer.skillId
                prefs[startKey] = timer.startEpochMillis
            }
        }
    }
}
