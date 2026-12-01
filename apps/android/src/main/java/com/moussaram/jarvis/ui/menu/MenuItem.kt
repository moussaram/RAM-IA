package com.moussaram.jarvis.ui.menu

import androidx.compose.ui.graphics.vector.ImageVector

data class MenuItem(
    val id: String,
    val title: String,
    val route: String,
    val icon: ImageVector,
    val group: MenuGroup,
)

enum class MenuGroup(val label: String) {
    ASSISTANT("ASSISTANT"),
    ACCOUNT("COMPTE"),
    SYSTEM("SYSTÈME"),
    OTHER("AUTRES"),
}

object MenuRoutes {
    const val HOME = "home"
    const val TEXT = "text"
    const val HISTORY = "history"
    const val WEB = "web"
    const val PROFILE = "profile"
    const val ACCOUNT = "account"
    const val SUBSCRIPTION = "subscription"
    const val SETTINGS = "settings"
    const val MEMORIES = "memories"
    const val TASKS = "tasks"
    const val AUTOMATIONS = "automations"
    const val NOTIFICATIONS = "notifications"
    const val VISION = "vision"
}
