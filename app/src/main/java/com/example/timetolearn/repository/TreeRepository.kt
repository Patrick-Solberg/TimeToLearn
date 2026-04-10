package com.example.timetolearn.repository

import com.example.timetolearn.data.NodeDao
import com.example.timetolearn.data.NodeEntity
import com.example.timetolearn.data.NodeType
import com.example.timetolearn.data.SessionDao
import com.example.timetolearn.data.SessionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class TreeRepository(
    private val nodeDao: NodeDao,
    private val sessionDao: SessionDao
) {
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
                    minutes = computeNodeMinutes(node.id, node.type, childrenByParent, sessionsBySkill),
                    childCount = childrenByParent[node.id]?.size ?: 0
                )
            }
        }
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

    suspend fun deleteNodeCascade(nodeId: Long) {
        val existing = nodeDao.getById(nodeId) ?: return
        nodeDao.delete(existing)
    }

    suspend fun getNode(nodeId: Long): NodeEntity? = nodeDao.getById(nodeId)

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
