package com.example.timetolearn.repository

import com.example.timetolearn.data.NodeDao
import com.example.timetolearn.data.NodeEntity
import com.example.timetolearn.data.NodeType
import com.example.timetolearn.data.SessionDao
import com.example.timetolearn.data.SessionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class TreeRepository(
    private val nodeDao: NodeDao,
    private val sessionDao: SessionDao
) {
    sealed interface MoveNodeResult {
        data object Success : MoveNodeResult
        data class Failure(val message: String) : MoveNodeResult
    }

    fun observeChildren(parentId: Long?): Flow<List<NodeItem>> {
        return combine(
            nodeDao.observeChildren(parentId),
            nodeDao.observeAll(),
            sessionDao.observeAll()
        ) { children, allNodes, allSessions ->
            val childrenByParent = allNodes.groupBy { it.parentId }
            val sessionsBySkill = allSessions.groupBy { it.skillId }
            children.map { node ->
                NodeItem(
                    id = node.id,
                    parentId = node.parentId,
                    name = node.name,
                    type = node.type,
                    isDone = computeNodeDone(node, childrenByParent),
                    minutes = computeNodeMinutes(node.id, node.type, childrenByParent, sessionsBySkill),
                    childCount = childrenByParent[node.id]?.size ?: 0
                )
            }.sortedWith(
                compareBy<NodeItem> { it.isDone }
                    .thenByDescending { it.type == NodeType.GROUP }
                    .thenBy { it.name.lowercase() }
            )
        }
    }

    private fun computeNodeDone(
        node: NodeEntity,
        childrenByParent: Map<Long?, List<NodeEntity>>
    ): Boolean {
        if (node.type == NodeType.SKILL) return node.isDone
        val descendantSkillIds = collectDescendantSkillIds(node.id, childrenByParent)
        if (descendantSkillIds.isEmpty()) return false
        val skillById = childrenByParent
            .values
            .flatten()
            .filter { it.type == NodeType.SKILL }
            .associateBy { it.id }
        return descendantSkillIds.all { skillById[it]?.isDone == true }
    }

    private fun computeNodeMinutes(
        nodeId: Long,
        nodeType: NodeType,
        childrenByParent: Map<Long?, List<NodeEntity>>,
        sessionsBySkill: Map<Long, List<SessionEntity>>
    ): Long {
        return if (nodeType == NodeType.SKILL) {
            sessionsMinutesForSkill(nodeId, sessionsBySkill)
        } else {
            val skillIds = collectDescendantSkillIds(nodeId, childrenByParent)
            skillIds.sumOf { sessionsMinutesForSkill(it, sessionsBySkill) }
        }
    }

    private fun sessionsMinutesForSkill(
        skillId: Long,
        sessionsBySkill: Map<Long, List<SessionEntity>>
    ): Long {
        return sessionsBySkill[skillId].orEmpty()
            .sumOf { ((it.endEpochMillis - it.startEpochMillis) / 60_000L).coerceAtLeast(0) }
    }

    private fun collectDescendantSkillIds(
        rootNodeId: Long,
        childrenByParent: Map<Long?, List<NodeEntity>>
    ): List<Long> {
        val result = mutableListOf<Long>()
        val queue = ArrayDeque<Long>()
        queue.add(rootNodeId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            childrenByParent[current].orEmpty().forEach { child ->
                if (child.type == NodeType.SKILL) {
                    result += child.id
                } else {
                    queue.add(child.id)
                }
            }
        }
        return result
    }

    private fun collectDescendantNodeIds(
        rootNodeId: Long,
        childrenByParent: Map<Long?, List<NodeEntity>>
    ): Set<Long> {
        val result = mutableSetOf<Long>()
        val queue = ArrayDeque<Long>()
        queue.add(rootNodeId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            childrenByParent[current].orEmpty().forEach { child ->
                if (result.add(child.id) && child.type == NodeType.GROUP) {
                    queue.add(child.id)
                }
            }
        }
        return result
    }

    suspend fun createGroup(parentId: Long?, name: String): Long {
        return nodeDao.insert(NodeEntity(parentId = parentId, name = name, type = NodeType.GROUP))
    }

    suspend fun createSkill(parentId: Long?, name: String): Long {
        return nodeDao.insert(NodeEntity(parentId = parentId, name = name, type = NodeType.SKILL))
    }

    suspend fun renameNode(nodeId: Long, name: String) {
        val existing = nodeDao.getById(nodeId) ?: return
        nodeDao.update(existing.copy(name = name, updatedAt = System.currentTimeMillis()))
    }

    suspend fun setSkillDone(skillId: Long, isDone: Boolean) {
        val existing = nodeDao.getById(skillId) ?: return
        if (existing.type != NodeType.SKILL) return
        nodeDao.update(existing.copy(isDone = isDone, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteNodeCascade(nodeId: Long) {
        val existing = nodeDao.getById(nodeId) ?: return
        nodeDao.delete(existing)
    }

    suspend fun moveNode(nodeId: Long, newParentId: Long?): MoveNodeResult {
        val node = nodeDao.getById(nodeId) ?: return MoveNodeResult.Failure("Item no longer exists.")
        if (node.parentId == newParentId) {
            return MoveNodeResult.Failure("Item is already in that group.")
        }

        val destination = if (newParentId == null) {
            null
        } else {
            nodeDao.getById(newParentId) ?: return MoveNodeResult.Failure("Target group no longer exists.")
        }

        if (destination != null && destination.type != NodeType.GROUP) {
            return MoveNodeResult.Failure("Items can only be moved into groups.")
        }

        if (node.type == NodeType.GROUP && newParentId != null) {
            val descendants = collectDescendantNodeIds(
                rootNodeId = node.id,
                childrenByParent = nodeDao.getAll().groupBy { it.parentId }
            )
            if (newParentId == node.id || descendants.contains(newParentId)) {
                return MoveNodeResult.Failure("Cannot move a group into itself or one of its children.")
            }
        }

        nodeDao.update(node.copy(parentId = newParentId, updatedAt = System.currentTimeMillis()))
        return MoveNodeResult.Success
    }

    suspend fun getAllNodes(): List<NodeEntity> = nodeDao.getAll()

    suspend fun getAllSessions(): List<SessionEntity> = sessionDao.getAll()

    suspend fun replaceAllData(nodes: List<NodeEntity>, sessions: List<SessionEntity>) {
        sessionDao.deleteAll()
        nodeDao.deleteAll()
        if (nodes.isNotEmpty()) {
            nodeDao.insertAll(nodes)
        }
        if (sessions.isNotEmpty()) {
            sessionDao.insertAll(sessions)
        }
    }

    suspend fun getNode(nodeId: Long): NodeEntity? = nodeDao.getById(nodeId)

    fun observeNode(nodeId: Long): Flow<NodeEntity?> {
        return nodeDao.observeAll().map { nodes -> nodes.firstOrNull { it.id == nodeId } }
    }

    fun observeSessions(skillId: Long): Flow<List<SessionItem>> {
        return sessionDao.observeBySkill(skillId).combine(nodeDao.observeAll()) { sessions, _ ->
            sessions.map { session ->
                SessionItem(
                    id = session.id,
                    skillId = session.skillId,
                    startEpochMillis = session.startEpochMillis,
                    endEpochMillis = session.endEpochMillis,
                    minutes = ((session.endEpochMillis - session.startEpochMillis) / 60_000L).coerceAtLeast(0)
                )
            }
        }
    }

    suspend fun createSession(skillId: Long, startEpochMillis: Long, endEpochMillis: Long): Long {
        return sessionDao.insert(
            SessionEntity(
                skillId = skillId,
                startEpochMillis = startEpochMillis,
                endEpochMillis = endEpochMillis
            )
        )
    }

    suspend fun updateSession(sessionId: Long, startEpochMillis: Long, endEpochMillis: Long) {
        val existing = sessionDao.getById(sessionId) ?: return
        sessionDao.update(existing.copy(startEpochMillis = startEpochMillis, endEpochMillis = endEpochMillis))
    }

    suspend fun deleteSession(sessionId: Long) {
        val existing = sessionDao.getById(sessionId) ?: return
        sessionDao.delete(existing)
    }
}
