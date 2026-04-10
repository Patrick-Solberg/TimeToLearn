package com.example.timetolearn.repository

import com.example.timetolearn.data.NodeEntity
import com.example.timetolearn.data.NodeType
import com.example.timetolearn.data.SessionEntity
import org.json.JSONArray
import org.json.JSONObject

data class ExportPayload(
    val nodes: List<NodeEntity>,
    val sessions: List<SessionEntity>,
    val activeTimer: ActiveTimer?
)

class ImportExportRepository {
    fun toJson(payload: ExportPayload): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("nodes", JSONArray().apply {
            payload.nodes.forEach { node ->
                put(
                    JSONObject().apply {
                        put("id", node.id)
                        put("parentId", node.parentId)
                        put("name", node.name)
                        put("type", node.type.name)
                        put("createdAt", node.createdAt)
                        put("updatedAt", node.updatedAt)
                    }
                )
            }
        })
        root.put("sessions", JSONArray().apply {
            payload.sessions.forEach { session ->
                put(
                    JSONObject().apply {
                        put("id", session.id)
                        put("skillId", session.skillId)
                        put("startEpochMillis", session.startEpochMillis)
                        put("endEpochMillis", session.endEpochMillis)
                    }
                )
            }
        })
        root.put(
            "activeTimer",
            payload.activeTimer?.let { timer ->
                JSONObject().apply {
                    put("skillId", timer.skillId)
                    put("startEpochMillis", timer.startEpochMillis)
                }
            }
        )
        return root.toString(2)
    }

    fun fromJson(text: String): ExportPayload {
        val root = JSONObject(text)
        val nodesArray = root.optJSONArray("nodes") ?: JSONArray()
        val sessionsArray = root.optJSONArray("sessions") ?: JSONArray()

        val nodes = buildList {
            for (i in 0 until nodesArray.length()) {
                val item = nodesArray.getJSONObject(i)
                val id = item.getLong("id")
                val parentId = if (item.isNull("parentId")) null else item.getLong("parentId")
                val name = item.getString("name")
                val type = NodeType.valueOf(item.getString("type"))
                val createdAt = item.optLong("createdAt", System.currentTimeMillis())
                val updatedAt = item.optLong("updatedAt", createdAt)
                add(
                    NodeEntity(
                        id = id,
                        parentId = parentId,
                        name = name,
                        type = type,
                        createdAt = createdAt,
                        updatedAt = updatedAt
                    )
                )
            }
        }

        val sessions = buildList {
            for (i in 0 until sessionsArray.length()) {
                val item = sessionsArray.getJSONObject(i)
                add(
                    SessionEntity(
                        id = item.getLong("id"),
                        skillId = item.getLong("skillId"),
                        startEpochMillis = item.getLong("startEpochMillis"),
                        endEpochMillis = item.getLong("endEpochMillis")
                    )
                )
            }
        }

        val timerObject = root.optJSONObject("activeTimer")
        val activeTimer = if (timerObject == null) {
            null
        } else {
            ActiveTimer(
                skillId = timerObject.getLong("skillId"),
                startEpochMillis = timerObject.getLong("startEpochMillis")
            )
        }

        validate(nodes, sessions, activeTimer)
        return ExportPayload(nodes = nodes, sessions = sessions, activeTimer = activeTimer)
    }

    private fun validate(
        nodes: List<NodeEntity>,
        sessions: List<SessionEntity>,
        activeTimer: ActiveTimer?
    ) {
        val nodeIds = nodes.map { it.id }.toSet()
        if (nodeIds.size != nodes.size) {
            throw IllegalArgumentException("Import failed: duplicate node IDs.")
        }

        nodes.forEach { node ->
            if (node.id <= 0L) throw IllegalArgumentException("Import failed: node IDs must be positive.")
            if (node.parentId != null && !nodeIds.contains(node.parentId)) {
                throw IllegalArgumentException("Import failed: node parent references missing node.")
            }
            if (node.name.isBlank()) throw IllegalArgumentException("Import failed: node names cannot be empty.")
            if (node.createdAt < 0L || node.updatedAt < 0L) {
                throw IllegalArgumentException("Import failed: node timestamps must be non-negative.")
            }
        }

        val sessionIds = sessions.map { it.id }.toSet()
        if (sessionIds.size != sessions.size) {
            throw IllegalArgumentException("Import failed: duplicate session IDs.")
        }

        sessions.forEach { session ->
            if (session.id <= 0L) throw IllegalArgumentException("Import failed: session IDs must be positive.")
            if (!nodeIds.contains(session.skillId)) {
                throw IllegalArgumentException("Import failed: session skill references missing node.")
            }
            if (session.startEpochMillis < 0L || session.endEpochMillis < 0L) {
                throw IllegalArgumentException("Import failed: session timestamps must be non-negative.")
            }
            if (session.endEpochMillis <= session.startEpochMillis) {
                throw IllegalArgumentException("Import failed: session end must be after start.")
            }
        }

        if (activeTimer != null) {
            if (activeTimer.startEpochMillis < 0L) {
                throw IllegalArgumentException("Import failed: timer start must be non-negative.")
            }
            if (!nodeIds.contains(activeTimer.skillId)) {
                throw IllegalArgumentException("Import failed: active timer skill references missing node.")
            }
        }
    }
}
