package com.example.timetolearn.viewmodel

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.room.withTransaction
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.timetolearn.data.AppDatabase
import com.example.timetolearn.data.NodeEntity
import com.example.timetolearn.data.NodeType
import com.example.timetolearn.repository.ActiveTimer
import com.example.timetolearn.repository.ExportPayload
import com.example.timetolearn.repository.ImportExportRepository
import com.example.timetolearn.repository.MoveTargetItem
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(
    app: Application,
    private val treeRepository: TreeRepository,
    private val timerRepository: TimerRepository
) : AndroidViewModel(app) {
    private val appDatabase = AppDatabase.getInstance(app)
    private val importExportRepository = ImportExportRepository()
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

    fun observeSkillDone(skillId: Long): Flow<Boolean> {
        return treeRepository.observeNode(skillId).map { node ->
            node?.isDone ?: false
        }
    }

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

    fun setSkillDone(skillId: Long, isDone: Boolean) {
        viewModelScope.launch {
            treeRepository.setSkillDone(skillId, isDone)
        }
    }

    fun deleteNodeCascade(nodeId: Long) {
        viewModelScope.launch {
            treeRepository.deleteNodeCascade(nodeId)
        }
    }

    fun moveNode(nodeId: Long, newParentId: Long?) {
        viewModelScope.launch {
            when (val result = treeRepository.moveNode(nodeId, newParentId)) {
                TreeRepository.MoveNodeResult.Success -> {
                    _message.value = "Item moved."
                }
                is TreeRepository.MoveNodeResult.Failure -> {
                    _message.value = result.message
                }
            }
        }
    }

    suspend fun getNodeName(nodeId: Long): String {
        return treeRepository.getNode(nodeId)?.name ?: "Unknown"
    }

    suspend fun getNodeType(nodeId: Long): NodeType? = treeRepository.getNode(nodeId)?.type

    suspend fun getNodeParentId(nodeId: Long): Long? = treeRepository.getNode(nodeId)?.parentId

    suspend fun getMoveTargets(nodeId: Long): List<MoveTargetItem> {
        val allNodes = treeRepository.getAllNodes()
        val node = allNodes.firstOrNull { it.id == nodeId } ?: return emptyList()
        val invalidGroupIds = if (node.type == NodeType.GROUP) {
            collectDescendantGroupIds(node.id, allNodes.groupBy { it.parentId }) + node.id
        } else {
            emptySet()
        }

        val groups = allNodes
            .asSequence()
            .filter { it.type == NodeType.GROUP }
            .filterNot { invalidGroupIds.contains(it.id) }
            .sortedBy { it.name.lowercase() }
            .map { MoveTargetItem(id = it.id, name = it.name) }
            .toList()

        return listOf(MoveTargetItem(id = null, name = "Root")) + groups
    }

    private fun collectDescendantGroupIds(
        rootNodeId: Long,
        childrenByParent: Map<Long?, List<NodeEntity>>
    ): Set<Long> {
        val result = mutableSetOf<Long>()
        val queue = ArrayDeque<Long>()
        queue.add(rootNodeId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            childrenByParent[current].orEmpty().forEach { child ->
                if (child.type == NodeType.GROUP && result.add(child.id)) {
                    queue.add(child.id)
                }
            }
        }
        return result
    }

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

    fun exportData(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val payload = ExportPayload(
                    nodes = treeRepository.getAllNodes(),
                    sessions = treeRepository.getAllSessions(),
                    activeTimer = timerRepository.getActiveTimerNow()
                )
                val json = importExportRepository.toJson(payload)
                val resolver = getApplication<Application>().contentResolver
                resolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                    writer.write(json)
                } ?: error("Could not open selected file for writing.")
            }.onSuccess {
                _message.value = "Export completed."
            }.onFailure { throwable ->
                _message.value = throwable.message ?: "Export failed."
            }
        }
    }

    fun importData(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val resolver = getApplication<Application>().contentResolver
                val text = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not open selected file for reading.")
                val payload = importExportRepository.fromJson(text)
                appDatabase.withTransaction {
                    treeRepository.replaceAllData(payload.nodes, payload.sessions)
                }
                timerRepository.setActiveTimer(payload.activeTimer)
            }.onSuccess {
                _message.value = "Import completed."
            }.onFailure { throwable ->
                _message.value = throwable.message ?: "Import failed."
            }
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
