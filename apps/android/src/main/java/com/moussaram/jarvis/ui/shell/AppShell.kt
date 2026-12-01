package com.moussaram.jarvis.ui.shell

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.moussaram.jarvis.ui.menu.MenuButton
import com.moussaram.jarvis.ui.menu.MenuPanel
import com.moussaram.jarvis.ui.menu.MenuRoutes
import com.moussaram.jarvis.ui.menu.MenuItem
import com.moussaram.jarvis.ui.screens.JarvisScreen
import com.moussaram.jarvis.ui.state.RamViewModel
import com.ramia.app.AccountActivity
import com.ramia.app.MainActivity
import com.ramia.app.MoreActivity
import com.ramia.app.SubscriptionActivity
import com.ramia.app.WebAgentActivity

@Composable
fun AppShell(viewModel: RamViewModel) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = menuOpen) { menuOpen = false }

    fun moreIntent(section: String) = Intent(context, MoreActivity::class.java).apply {
        putExtra(MoreActivity.EXTRA_SECTION, section)
    }

    fun navigate(item: MenuItem) {
        menuOpen = false
        if (item.route == MenuRoutes.HOME) return
        val destination = when (item.route) {
            MenuRoutes.TEXT -> Intent(context, MainActivity::class.java)
            MenuRoutes.HISTORY -> moreIntent("Conversations")
            MenuRoutes.WEB -> Intent(context, WebAgentActivity::class.java)
            MenuRoutes.PROFILE -> moreIntent("Profil")
            MenuRoutes.ACCOUNT -> Intent(context, AccountActivity::class.java)
            MenuRoutes.SUBSCRIPTION -> Intent(context, SubscriptionActivity::class.java)
            MenuRoutes.SETTINGS -> moreIntent("Paramètres")
            MenuRoutes.MEMORIES -> moreIntent("Mémoires")
            MenuRoutes.TASKS -> moreIntent("Tâches")
            MenuRoutes.AUTOMATIONS -> moreIntent("Automatisations")
            MenuRoutes.NOTIFICATIONS -> moreIntent("Notifications")
            MenuRoutes.VISION -> moreIntent("Vision")
            else -> null
        } ?: return
        destination.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        context.startActivity(destination)
    }

    Box {
        JarvisScreen(viewModel)
        MenuPanel(visible = menuOpen, onDismiss = { menuOpen = false }, onSelect = ::navigate)
        MenuButton(
            open = menuOpen,
            onClick = { menuOpen = !menuOpen },
            modifier = Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(top = 62.dp, end = 12.dp),
        )
    }
}
