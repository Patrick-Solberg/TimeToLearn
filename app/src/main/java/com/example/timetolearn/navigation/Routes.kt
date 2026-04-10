package com.example.timetolearn.navigation

object Routes {
    const val ROOT = "root"
    const val GROUP = "group/{groupId}"
    const val SKILL = "skill/{skillId}"
    const val TIMER = "timer"

    fun group(groupId: Long): String = "group/$groupId"
    fun skill(skillId: Long): String = "skill/$skillId"
}
