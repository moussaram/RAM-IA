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
import org.json.JSONObject

private val SubscriptionNight = Color(0xFF070B12)
private val SubscriptionCyan = RamColors.TerminalCyan
private data class PaymentCountry(val code:String,val name:String,val operators:List<Pair<String,String>>)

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
    var countryCode by remember { mutableStateOf("BJ") }
    var network by remember { mutableStateOf("mtn_bj") }
    var phone by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Vérification de votre abonnement…") }
    var plan by remember { mutableStateOf("FREE") }
    var periodEnd by remember { mutableStateOf("") }
    var paymentId by remember { mutableStateOf((context as? SubscriptionActivity)?.intent?.data?.getQueryParameter("payment_id").orEmpty()) }
    var retryRequired by remember { mutableStateOf(false) }
    var needsSupport by remember { mutableStateOf(false) }
    var checkoutUrl by remember { mutableStateOf("") }
    var countries by remember { mutableStateOf(emptyList<PaymentCountry>()) }
    var countryMenu by remember { mutableStateOf(false) }
    var networkMenu by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    val selectedCountry = countries.firstOrNull { it.code == countryCode }
    val networkOptions = selectedCountry?.operators ?: emptyList()

    fun paymentMessage(payment: JSONObject) {
        val state=payment.optString("status","PENDING")
        paymentId=payment.optString("id",paymentId)
        val storedMethod=payment.optString("method")
        if(storedMethod=="momo"||storedMethod=="card") method=storedMethod
        val storedCountry=payment.optString("country_code")
        val storedNetwork=payment.optString("network")
        if(storedCountry.isNotBlank()) {
            countryCode=storedCountry
            if(countries.none { it.code==storedCountry } && storedNetwork.isNotBlank())
                countries=countries+PaymentCountry(storedCountry,storedCountry,listOf(storedNetwork to storedNetwork))
            else if(storedNetwork.isNotBlank())
                countries=countries.map { if(it.code==storedCountry && it.operators.none { op -> op.first==storedNetwork }) it.copy(operators=it.operators+(storedNetwork to storedNetwork)) else it }
        }
        if(storedNetwork.isNotBlank()&&storedNetwork!="card") network=storedNetwork
        retryRequired=payment.optBoolean("retry_required",false)
        needsSupport=payment.optBoolean("needs_support",false)
        checkoutUrl=payment.optString("checkout_url","")
        status=when(state) {
            "SUCCESS" -> "Paiement confirmé par SasPay. RAM IA PRO est activé."
            "FAILED" -> "Paiement refusé. RAM IA PRO n’a pas été activé."
            "CANCELLED","EXPIRED" -> "Paiement annulé ou expiré. RAM IA PRO n’a pas été activé."
            else -> if(retryRequired) "La création n’a pas été confirmée. Saisis à nouveau les mêmes informations puis relance." else if(needsSupport) "Cette ancienne demande ne peut pas être relancée automatiquement. Vérifie son statut ou contacte le support." else "Paiement en attente de confirmation SasPay."
        }
        if(state in listOf("SUCCESS","FAILED","CANCELLED","EXPIRED")) {
            paymentId=""
            retryRequired=false
            needsSupport=false
            checkoutUrl=""
        }
    }

    fun refresh(checkPaymentId: String? = null) {
        scope.launch {
            loading=true
            try {
                var targetId=checkPaymentId?.takeIf { it.isNotBlank() }
                if(targetId==null) {
                    val pending=api.pendingSubscriptionPayment()
                    targetId=pending.optString("id").takeIf { it.isNotBlank() }
                }
                if(targetId!=null) {
                    val payment=api.subscriptionPaymentStatus(targetId)
                    paymentMessage(payment)
                } else {
                    paymentId=""
                    retryRequired=false
                    needsSupport=false
                    checkoutUrl=""
                }
                val subscription=api.subscription()
                plan=if(subscription.optString("status")=="ACTIVE") "PRO" else "FREE"
                periodEnd=subscription.optString("current_period_end")
                if(targetId==null) status=if(plan=="PRO") "PRO actif jusqu’au $periodEnd" else "Aucun abonnement PRO actif."
            } catch(error:Exception) {
                status=if(error is ApiException) error.message ?: "Impossible de vérifier l’abonnement." else "Backend RAM IA inaccessible."
            } finally { loading=false }
        }
    }

    fun loadPaymentOptions() {
        scope.launch {
            try {
                val options=api.subscriptionPaymentOptions()
                val array=options.optJSONArray("countries")
                val parsed=buildList {
                    if(array!=null) for(i in 0 until array.length()) {
                        val item=array.optJSONObject(i) ?: continue
                        val operators=item.optJSONArray("operators")
                        val entries=buildList {
                            if(operators!=null) for(j in 0 until operators.length()) {
                                val op=operators.optJSONObject(j) ?: continue
                                add(op.optString("code") to op.optString("name"))
                            }
                        }
                        add(PaymentCountry(item.optString("code"),item.optString("name"),entries))
                    }
                }
                val preferredCountry=countryCode
                val preferredNetwork=network
                countries=parsed.map { item ->
                    if(item.code==preferredCountry && preferredNetwork.isNotBlank() && item.operators.none { it.first==preferredNetwork })
                        item.copy(operators=item.operators+(preferredNetwork to preferredNetwork))
                    else item
                }
                if(parsed.isNotEmpty() && parsed.none { it.code==countryCode }) countryCode=parsed.first().code
                val availableNetworks=countries.firstOrNull { it.code==countryCode }?.operators.orEmpty()
                if(availableNetworks.none { it.first==network }) network=availableNetworks.firstOrNull()?.first.orEmpty()
            } catch(error:Exception) {
                status="Catalogue Mobile Money indisponible. Le paiement par carte reste possible."
            }
        }
    }

    fun openSasPay(url:String) {
        val uri=Uri.parse(url)
        val host=uri.host?.lowercase().orEmpty()
        if(uri.scheme!="https" || !(host=="saspay.me" || host.endsWith(".saspay.me"))) {
            status="URL SasPay refusée : domaine HTTPS inattendu."
            return
        }
        context.startActivity(Intent(Intent.ACTION_VIEW,uri))
    }

    SideEffect { setPaymentReturn { id -> refresh(id ?: paymentId.takeIf { it.isNotBlank() }) } }
    LaunchedEffect(Unit) { loadPaymentOptions(); refresh(paymentId.takeIf { it.isNotBlank() }) }

    MaterialTheme(colorScheme = darkColorScheme(primary = RamColors.TerminalCyan, onSurface = RamColors.TerminalGreen, onBackground = RamColors.TerminalGreen), typography = RamTypography) {
        Column(Modifier.fillMaxSize().background(SubscriptionNight).safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Retour") }
            Spacer(Modifier.height(12.dp))
            Text("RAM IA PRO", style = MaterialTheme.typography.headlineMedium, color = RamColors.TerminalGreen)
            Text("23 000 FCFA / mois", style = MaterialTheme.typography.headlineSmall, color = SubscriptionCyan, modifier = Modifier.padding(top = 10.dp))
            Text("Tarif Mobile Money en XOF", color = RamColors.TerminalGreen)
            Text("40 USD / mois par carte bancaire", style = MaterialTheme.typography.titleMedium, color = RamColors.TerminalGreen, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(16.dp))
            Text("Automatisations · agent Web · vision · mémoire avancée · tâches multi-étapes", color = RamColors.TerminalGreen)
            Spacer(Modifier.height(18.dp))
            Text("Votre compte : $plan", color = SubscriptionCyan, style = MaterialTheme.typography.titleMedium)
            if (periodEnd.isNotBlank()) Text("Valable jusqu’au $periodEnd", color = RamColors.TerminalGreen.copy(alpha = 0.78f))
            Text(status, color = RamColors.TerminalGreen.copy(alpha = 0.78f), modifier = Modifier.padding(vertical = 10.dp))
            Text("Choisissez un moyen de paiement", color = RamColors.TerminalGreen)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = method == "momo", enabled=paymentId.isBlank(), onClick = { method = "momo" }, label = { Text("Mobile Money") }, modifier = Modifier.padding(end = 8.dp))
                FilterChip(selected = method == "card", enabled=paymentId.isBlank(), onClick = { method = "card" }, label = { Text("Carte · 40 USD") })
            }
            if (method == "momo") {
                Text("Pays", color = RamColors.TerminalGreen.copy(alpha = 0.78f), modifier = Modifier.padding(top = 8.dp))
                Box {
                    OutlinedButton(onClick={countryMenu=true},modifier=Modifier.fillMaxWidth(),enabled=paymentId.isBlank() && countries.isNotEmpty()) { Text(selectedCountry?.let { "${it.name} (${it.code})" } ?: "Choisir un pays") }
                    DropdownMenu(expanded=countryMenu,onDismissRequest={countryMenu=false}) {
                        countries.forEach { item -> DropdownMenuItem(text={Text("${item.name} (${item.code})")},onClick={countryMenu=false;countryCode=item.code;network=item.operators.firstOrNull()?.first.orEmpty()}) }
                    }
                }
                Text("Opérateur", color = RamColors.TerminalGreen.copy(alpha = 0.78f), modifier = Modifier.padding(top = 6.dp))
                Box {
                    OutlinedButton(onClick={networkMenu=true},modifier=Modifier.fillMaxWidth(),enabled=paymentId.isBlank() && networkOptions.isNotEmpty()) { Text(networkOptions.firstOrNull { it.first==network }?.second ?: "Choisir un opérateur") }
                    DropdownMenu(expanded=networkMenu,onDismissRequest={networkMenu=false}) {
                        networkOptions.forEach { item -> DropdownMenuItem(text={Text(item.second)},onClick={networkMenu=false;network=item.first}) }
                    }
                }
            }
            OutlinedTextField(phone,{phone=it},label={Text("Téléphone associé au paiement")},placeholder={Text("+229…")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone),singleLine=true,modifier=Modifier.fillMaxWidth().padding(top=8.dp))
            Text("SasPay demande ce numéro pour initialiser le paiement. Les clés de paiement restent sur le serveur RAM IA.",color=RamColors.TerminalGreen.copy(alpha=0.78f),style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(top=6.dp))
            Spacer(Modifier.height(16.dp))
            Button(enabled=!loading && phone.trim().length>=8 && (paymentId.isBlank() || retryRequired) && (method=="card" || (selectedCountry!=null && networkOptions.any { it.first==network })),onClick={
                loading=true
                scope.launch {
                    try {
                        val result=if(paymentId.isNotBlank() && retryRequired)
                            api.retrySubscriptionCheckout(paymentId,method,phone.trim(),if(method=="momo") countryCode else null,if(method=="momo") network else null)
                        else api.startSubscriptionCheckout(method,phone.trim(),if(method=="momo") countryCode else null,if(method=="momo") network else null)
                        paymentMessage(result)
                        if(checkoutUrl.isNotBlank()) openSasPay(checkoutUrl)
                        if(result.optString("status")=="SUCCESS") refresh()
                    } catch(error:Exception) {
                        status=if(error is ApiException) error.message ?: "Création du paiement impossible." else error.message ?: "Création du paiement impossible."
                    } finally { loading=false }
                }
            },modifier=Modifier.align(Alignment.Start)) { Text(if(loading) "Connexion à SasPay…" else if(retryRequired) "Relancer le paiement" else "Payer avec SasPay") }
            if(paymentId.isNotBlank()) {
                TextButton(enabled=!loading,onClick={refresh(paymentId)}) { Text("Vérifier le paiement") }
                if(checkoutUrl.isNotBlank()) TextButton(enabled=!loading,onClick={openSasPay(checkoutUrl)}) { Text("Ouvrir la page sécurisée SasPay") }
            }
            TextButton(enabled=!loading,onClick={refresh(paymentId.takeIf { it.isNotBlank() })}) { Text("Actualiser l’abonnement") }
            Text("L’abonnement court 30 jours après confirmation serveur. Le renouvellement nécessite un nouveau paiement. Un paiement échoué ne prolonge pas PRO.",color=RamColors.TerminalGreen.copy(alpha=0.78f),style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(top=12.dp))
        }
    }
}
