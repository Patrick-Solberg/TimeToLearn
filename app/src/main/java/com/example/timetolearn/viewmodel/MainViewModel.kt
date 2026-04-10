package com.example.timetolearn.viewmodel

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.timetolearn.data.AppDatabase
import com.example.timetolearn.data.NodeType
import com.example.timetolearn.repository.ActiveTimer
import com.example.timetolearn.repository.NodeItem
import com.example.timetolearn.repository.SessionItem
import com.example.timetolearn.repository.TimerRepository
import com.example.timetolearn.repository.TreeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(
    app: Application,
    private val treeRepository: TreeRepository,
    private val timerRepository: TimerRepository
) : AndroidViewModel(app) {
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _activeElapsedMillis = MutableStateFlow(0L)
    val activeElapsedMillis: StateFlow<Long> = _activeElapsedMillis.asStateFlow()

    val activeTimer: StateFlow<ActiveTimer?> = timerRepository.activeTimer.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    init {
        viewModelScope.launch {
            timerRepository.activeTimer.collectLatest { active ->
                if (active == null) {
                    _activeElapsedMillis.value = 0L
                    return@collectLatest
                }

                val elapsedAtAttach = (System.currentTimeMillis() - active.startEpochMillis).coerceAtLeast(0L)
                val startElapsedRealtime = SystemClock.elapsedRealtime() - elapsedAtAttach

                withContext(Dispatchers.Default) {
                    while (isActive) {
                        val nowElapsedRealtime = SystemClock.elapsedRealtime()
                        val elapsedMillis = (nowElapsedRealtime - startElapsedRealtime).coerceAtLeast(0L)
                        _activeElapsedMillis.value = elapsedMillis
                        val nextTick = nowElapsedRealtime + 50L
                        val sleepMs = (nextTick - SystemClock.elapsedRealtime()).coerceAtLeast(1L)
                        delay(sleepMs)
                    }
                }
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    fun observeChildren(parentId: Long?): Flow<List<NodeItem>> = treeRepository.observeChildren(parentId)

    fun observeSessions(skillId: Long): Flow<List<SessionItem>> = treeRepository.observeSessions(skillId)

    fun createGroup(parentId: Long?, name: String) {
        viewModelScope.launch {
            if (name.isBlank()) return@launch
            treeRepository.createGroup(parentId, name.trim())
        }
    }

    fun createSkill(parentId: Long?, name: String) {
        viewModelScope.launch {
            if (name.isBlank()) return@launch
            treeRepository.createSkill(parentId, name.trim())
        }
    }

    fun renameNode(nodeId: Long, name: String) {
        viewModelScope.launch {
            if (name.isBlank()) return@launch
            treeRepository.renameNode(nodeId, name.trim())
        }
    }

    fun deleteNodeCascade(nodeId: Long) {
        viewModelScope.launch {
            treeRepository.deleteNodeCascade(nodeId)
        }
    }

    suspend fun getNodeName(nodeId: Long): String {
        return treeRepository.getNode(nodeId)?.name ?: "Unknown"
    }

    suspend fun getNodeType(nodeId: Long): NodeType? = treeRepository.getNode(nodeId)?.type

    fun createSession(skillId: Long, startMillis: Long, endMillis: Long) {
        viewModelScope.launch {
            if (endMillis <= startMillis) {
                _message.value = "End time must be after start time."
                return@launch
            }
            if (endMillis - startMillis < 60_000L) {
                _message.value = "Session not saved because it is below 1 minute."
                return@launch
            }
            treeRepository.createSession(skillId, startMillis, endMillis)
        }
    }

    fun updateSession(sessionId: Long, startMillis: Long, endMillis: Long) {
        viewModelScope.launch {
            if (endMillis <= startMillis) {
                _message.value = "End time must be after start time."
                return@launch
            }
            if (endMillis - startMillis < 60_000L) {
                _message.value = "Session not saved because it is below 1 minute."
                return@launch
            }
            treeRepository.updateSession(sessionId, startMillis, endMillis)
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            treeRepository.deleteSession(sessionId)
        }
    }

    fun startTimer(skillId: Long) {
        viewModelScope.launch {
            val existing = timerRepository.getActiveTimerNow()
            if (existing != null && existing.skillId != skillId) {
                _message.value = "Only one timer can run at a time."
                return@launch
            }
            timerRepository.startTimer(skillId, System.currentTimeMillis())
        }
    }

    fun stopTimerAndCreateSession() {
        viewModelScope.launch {
            val active = timerRepository.getActiveTimerNow() ?: return@launch
            val now = System.currentTimeMillis()
            if (now - active.startEpochMillis >= 60_000L) {
                treeRepository.createSession(active.skillId, active.startEpochMillis, now)
            } else {
                _message.value = "Session not saved because it is below 1 minute."
            }
            timerRepository.clearTimer()
        }
    }

    fun clearTimerWithoutSession() {
        viewModelScope.launch {
            timerRepository.clearTimer()
        }
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val db = AppDatabase.getInstance(application)
                    val treeRepository = TreeRepository(
                        nodeDao = db.nodeDao(),
                        sessionDao = db.sessionDao()
                    )
                    val timerRepository = TimerRepository(application.applicationContext)
                    return MainViewModel(application, treeRepository, timerRepository) as T
                }
            }
        }
    }
}
