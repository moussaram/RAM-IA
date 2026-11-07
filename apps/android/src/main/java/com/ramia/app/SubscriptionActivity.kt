package com.ramia.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.moussaram.jarvis.ui.theme.RamColors
import com.moussaram.jarvis.ui.theme.RamTypography
import com.ramia.app.data.TokenVault
import com.ramia.data.network.ApiException
import com.ramia.data.network.RamApi
import kotlinx.coroutines.launch

private val SubscriptionNight = Color(0xFF070B12)
private val SubscriptionCyan = RamColors.TerminalCyan

class SubscriptionActivity : ComponentActivity() {
    private var paymentReturn: ((String?) -> Unit)? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SubscriptionScreen(::finish) { paymentReturn = it } }
    }
    override fun onResume() {
        super.onResume()
        paymentReturn?.invoke(intent?.data?.getQueryParameter("payment_id"))
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        paymentReturn?.invoke(intent.data?.getQueryParameter("payment_id"))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubscriptionScreen(onBack: () -> Unit, setPaymentReturn: (((String?) -> Unit) -> Unit)) {
    val context = LocalContext.current
    val api = remember { RamApi(BuildConfig.RAMIA_API_BASE_URL, TokenVault(context)) }
    val scope = rememberCoroutineScope()
    var method by remember { mutableStateOf("momo") }
    var network by remember { mutableStateOf("mtn_bj") }
    var phone by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Vérification de votre abonnement…") }
    var plan by remember { mutableStateOf("FREE") }
    var periodEnd by remember { mutableStateOf("") }
    var paymentId by remember { mutableStateOf((context as? SubscriptionActivity)?.intent?.data?.getQueryParameter("payment_id").orEmpty()) }
    var loading by remember { mutableStateOf(false) }

    fun refresh(checkPaymentId: String? = null) {
        scope.launch {
            try {
                if (!checkPaymentId.isNullOrBlank()) {
                    val payment = api.subscriptionPaymentStatus(checkPaymentId)
                    paymentId = checkPaymentId
                    status = when (payment.optString("status")) {
                        "SUCCESS" -> "Paiement confirmé par SasPay. RAM IA PRO est activé."
                        "FAILED" -> "Paiement refusé. RAM IA PRO n’a pas été activé."
                        "CANCELLED", "EXPIRED" -> "Paiement annulé ou expiré. RAM IA PRO n’a pas été activé."
                        else -> "Paiement en attente de confirmation SasPay."
                    }
                }
                val subscription = api.subscription()
                plan = if (subscription.optString("status") == "ACTIVE") "PRO" else "FREE"
                periodEnd = subscription.optString("current_period_end")
                if (checkPaymentId.isNullOrBlank()) status = if (plan == "PRO") "PRO actif jusqu’au $periodEnd" else "Aucun abonnement PRO actif."
            } catch (error: Exception) {
                status = if (error is ApiException) error.message ?: "Impossible de vérifier l’abonnement." else "Backend RAM IA inaccessible."
            }
        }
    }
    SideEffect { setPaymentReturn { id -> refresh(id ?: paymentId.takeIf { it.isNotBlank() }) } }
    LaunchedEffect(Unit) { refresh(paymentId.takeIf { it.isNotBlank() }) }

    MaterialTheme(colorScheme = darkColorScheme(primary = RamColors.TerminalCyan, onSurface = RamColors.TerminalGreen, onBackground = RamColors.TerminalGreen), typography = RamTypography) {
        Column(Modifier.fillMaxSize().background(SubscriptionNight).safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Retour") }
            Spacer(Modifier.height(12.dp))
            Text("RAM IA PRO", style = MaterialTheme.typography.headlineMedium, color = RamColors.TerminalGreen)
            Text("23 000 FCFA / mois", style = MaterialTheme.typography.headlineSmall, color = SubscriptionCyan, modifier = Modifier.padding(top = 10.dp))
            Text("Tarif local pour paiement Mobile Money au Bénin", color = RamColors.TerminalGreen)
            Text("40 USD / mois par carte bancaire", style = MaterialTheme.typography.titleMedium, color = RamColors.TerminalGreen, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(16.dp))
            Text("Automatisations · agent Web · vision · mémoire avancée · tâches multi-étapes", color = RamColors.TerminalGreen)
            Spacer(Modifier.height(18.dp))
            Text("Votre compte : $plan", color = SubscriptionCyan, style = MaterialTheme.typography.titleMedium)
            if (periodEnd.isNotBlank()) Text("Valable jusqu’au $periodEnd", color = RamColors.TerminalGreen.copy(alpha = 0.78f))
            Text(status, color = RamColors.TerminalGreen.copy(alpha = 0.78f), modifier = Modifier.padding(vertical = 10.dp))
            Text("Choisissez un moyen de paiement", color = RamColors.TerminalGreen)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = method == "momo", onClick = { method = "momo" }, label = { Text("Mobile Money") }, modifier = Modifier.padding(end = 8.dp))
                FilterChip(selected = method == "card", onClick = { method = "card" }, label = { Text("Carte · 40 USD") })
            }
            if (method == "momo") {
                Text("Réseau Mobile Money", color = RamColors.TerminalGreen.copy(alpha = 0.78f), modifier = Modifier.padding(top = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("mtn_bj" to "MTN", "moov_bj" to "Moov", "celtiis_bj" to "Celtiis").forEach { (code, label) ->
                        FilterChip(selected = network == code, onClick = { network = code }, label = { Text(label) })
                    }
                }
            }
            OutlinedTextField(phone, { phone = it }, label = { Text("Téléphone associé au paiement") }, placeholder = { Text("+229…") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Text("SasPay demande ce numéro pour initialiser le paiement. Les clés de paiement restent sur le serveur RAM IA.", color = RamColors.TerminalGreen.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(16.dp))
            Button(enabled = !loading && phone.trim().length >= 8, onClick = {
                loading = true
                scope.launch {
                    try {
                        val result = api.startSubscriptionCheckout(method, phone.trim(), if (method == "momo") network else null)
                        paymentId = result.optString("id")
                        status = "Paiement en attente de confirmation SasPay. Le retour de la page ne suffit pas à activer PRO."
                        val checkoutUrl = result.optString("checkout_url")
                        if (checkoutUrl.isNotBlank()) {
                            val uri = Uri.parse(checkoutUrl)
                            if (uri.scheme != "https" || uri.host != "pay.saspay.me") throw IllegalStateException("URL de paiement SasPay inattendue")
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        }
                    } catch (error: Exception) {
                        status = if (error is ApiException) error.message ?: "Création du paiement impossible." else error.message ?: "Création du paiement impossible."
                    } finally { loading = false }
                }
            }, modifier = Modifier.align(Alignment.Start)) { Text(if (loading) "Connexion à SasPay…" else "Payer avec SasPay") }
            if (paymentId.isNotBlank()) TextButton(enabled = !loading, onClick = { refresh(paymentId) }) { Text("Vérifier le paiement") }
            TextButton(onClick = { refresh(paymentId.takeIf { it.isNotBlank() }) }) { Text("Actualiser l’abonnement") }
            Text("L’abonnement court 30 jours après confirmation serveur. L’API publique SasPay consultée ne documente pas le prélèvement automatique récurrent : le renouvellement nécessite un nouveau paiement. Un paiement échoué ne prolonge pas PRO.", color = RamColors.TerminalGreen.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
        }
    }
}
