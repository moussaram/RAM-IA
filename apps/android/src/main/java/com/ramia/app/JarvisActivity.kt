package com.ramia.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.moussaram.jarvis.backend.RamBackendImpl
import com.moussaram.jarvis.ui.shell.AppShell
import com.moussaram.jarvis.ui.theme.RamTheme
import com.moussaram.jarvis.ui.state.RamViewModel
import com.ramia.app.data.TokenVault
import com.ramia.data.network.RamApi

class JarvisActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationInboxWorker.schedule(applicationContext)
        val api = RamApi(BuildConfig.RAMIA_API_BASE_URL, TokenVault(this))
        val backend = ViewModelProvider(this, viewModelFactory {
            initializer { RamBackendImpl(applicationContext, api) }
        })[RamBackendImpl::class.java]
        val model = ViewModelProvider(this, RamViewModel.factory(backend))[RamViewModel::class.java]
        setContent { RamTheme { AppShell(model) } }
    }
}
