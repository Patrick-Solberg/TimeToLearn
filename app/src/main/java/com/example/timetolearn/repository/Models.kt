package com.example.timetolearn.repository

import com.example.timetolearn.data.NodeType

data class NodeItem(
    val id: Long,
    val parentId: Long?,
    val name: String,
    val type: NodeType,
    val isDone: Boolean,
    val minutes: Long,
    val childCount: Int
)

data class SessionItem(
    val id: Long,
    val skillId: Long,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val minutes: Long
)

data class ActiveTimer(
    val skillId: Long,
    val startEpochMillis: Long
)

data class MoveTargetItem(
    val id: Long?,
    val name: String
)
