package com.moussaram.jarvis.ui.menu

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WorkspacePremium

/** Ordered routes to screens that already exist in the app. */
object MenuRegistry {
    val items = listOf(
        MenuItem("home", "Accueil", MenuRoutes.HOME, Icons.Outlined.Home, MenuGroup.ASSISTANT),
        MenuItem("text", "Mode texte", MenuRoutes.TEXT, Icons.Outlined.ChatBubbleOutline, MenuGroup.ASSISTANT),
        MenuItem("history", "Historique", MenuRoutes.HISTORY, Icons.Outlined.History, MenuGroup.ASSISTANT),
        MenuItem("web", "Web", MenuRoutes.WEB, Icons.Outlined.Language, MenuGroup.ASSISTANT),
        MenuItem("profile", "Profil", MenuRoutes.PROFILE, Icons.Outlined.PersonOutline, MenuGroup.ACCOUNT),
        MenuItem("account", "Connexion", MenuRoutes.ACCOUNT, Icons.Outlined.AccountCircle, MenuGroup.ACCOUNT),
        MenuItem("subscription", "Abonnement", MenuRoutes.SUBSCRIPTION, Icons.Outlined.WorkspacePremium, MenuGroup.ACCOUNT),
        MenuItem("settings", "Paramètres", MenuRoutes.SETTINGS, Icons.Outlined.Settings, MenuGroup.SYSTEM),
        MenuItem("memories", "Mémoires", MenuRoutes.MEMORIES, Icons.Outlined.Memory, MenuGroup.OTHER),
        MenuItem("tasks", "Tâches", MenuRoutes.TASKS, Icons.Outlined.TaskAlt, MenuGroup.OTHER),
        MenuItem("automations", "Automatisations", MenuRoutes.AUTOMATIONS, Icons.Outlined.TaskAlt, MenuGroup.OTHER),
        MenuItem("notifications", "Notifications", MenuRoutes.NOTIFICATIONS, Icons.Outlined.Notifications, MenuGroup.OTHER),
        MenuItem("vision", "Vision", MenuRoutes.VISION, Icons.Outlined.Visibility, MenuGroup.OTHER),
    )
}
