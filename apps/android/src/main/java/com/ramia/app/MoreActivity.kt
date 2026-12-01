package com.ramia.app

import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.moussaram.jarvis.ui.theme.RamColors
import com.moussaram.jarvis.ui.theme.RamTypography
import com.ramia.data.network.ApiException
import com.ramia.data.network.RamApi
import com.ramia.app.data.TokenVault
import com.ramia.core.domain.CapabilityRegistry
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import android.util.Base64
import java.io.ByteArrayOutputStream

private val AppNight = Color(0xFF070B12)
private val AppCyan = RamColors.TerminalCyan

class MoreActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MoreScreen(::finish, intent.getStringExtra(EXTRA_SECTION) ?: "menu") } }

    companion object { const val EXTRA_SECTION = "ramia_section" }
}

@Composable
private fun MoreScreen(onBack: () -> Unit, initialSection: String) {
    val context= LocalContext.current
    val api= remember { RamApi(BuildConfig.RAMIA_API_BASE_URL, TokenVault(context)) }
    val scope= rememberCoroutineScope()
    var section by remember { mutableStateOf(initialSection) }
    var status by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf(emptyList<JSONObject>()) }
    var draft by remember { mutableStateOf("") }
    var automationName by remember { mutableStateOf("Mon rappel") }
    var automationText by remember { mutableStateOf("") }
    var automationTime by remember { mutableStateOf("09:00") }
    var automationFrequency by remember { mutableStateOf("DAILY") }
    var automationDate by remember { mutableStateOf(java.time.LocalDate.now().plusDays(1).toString()) }
    var automationDelay by remember { mutableStateOf("30") }
    var automationWeekday by remember { mutableStateOf("1") }
    var automationMonthDay by remember { mutableStateOf("1") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var showVisionConsent by remember { mutableStateOf(false) }
    val notificationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted) { NotificationInboxWorker.enqueueNow(context); status="Notifications Android activées." }
        else status="Autorisation refusée. Les rappels restent consultables dans la boîte RAM IA."
    }
    val imagePicker= rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if(uri!=null) scope.launch {
            loading=true; status="Préparation de l’image sans l’enregistrer…"
            try {
                val pair=withContext(Dispatchers.IO) {
                    val mime=context.contentResolver.getType(uri) ?: throw IllegalArgumentException("Type d’image inconnu")
                    if(mime !in setOf("image/jpeg","image/png","image/webp")) throw IllegalArgumentException("Choisissez une image JPEG, PNG ou WebP.")
                    val input=context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Image inaccessible")
                    val output=ByteArrayOutputStream()
                    input.use { stream ->
                        val buffer=ByteArray(8192); var total=0
                        while(true) { val count=stream.read(buffer); if(count<0) break; total+=count; if(total>8*1024*1024) throw IllegalArgumentException("Image supérieure à 8 Mo") ; output.write(buffer,0,count) }
                    }
                    mime to Base64.encodeToString(output.toByteArray(),Base64.NO_WRAP)
                }
                val result=api.analyzeVision(pair.second,pair.first,"Analyse cette capture et explique quoi faire.")
                status="Analyse reçue : ${result}"
            } catch(e:Exception) { status=if(e is ApiException) e.message ?: "Erreur API" else e.message ?: "Analyse impossible" }
            finally { loading=false }
        }
    }
    fun load(target:String) {
        section=target; loading=true; status="Chargement depuis le backend…"
        scope.launch {
            try {
                val response=when(target) { "Mémoires"->api.memories(); "Tâches"->api.tasks(); "Conversations"->api.conversations(); "Notifications"->api.notifications(); "Automatisations"->{ api.automationAccess(); api.automations() }; else->JSONObject() }
                val array=response.optJSONArray("items") ?: JSONArray()
                rows=(0 until array.length()).map { array.getJSONObject(it) }
                status=if(rows.isEmpty()) "Aucun élément enregistré." else "${rows.size} élément(s)."
            } catch(e:Exception) { status=if(e is ApiException) e.message ?: "Erreur API" else "Backend inaccessible ou session expirée." }
            finally { loading=false }
        }
    }
    LaunchedEffect(initialSection) {
        when (initialSection) {
            "Conversations", "Tâches", "Mémoires", "Notifications", "Automatisations" -> load(initialSection)
            "Profil" -> {
                loading = true
                status = try { val p=api.profile(); "${p.optString("name")} · @${p.optString("username")} · ${p.optString("email")}" }
                    catch(e:Exception) { if(e is ApiException) e.message ?: "Erreur" else "Connectez-vous au backend." }
                loading = false
            }
        }
    }
    LaunchedEffect(section) {
        if(section=="Notifications") {
            while(true) {
                kotlinx.coroutines.delay(30_000)
                if(!loading) load("Notifications")
            }
        }
    }
    MaterialTheme(colorScheme=darkColorScheme(primary=RamColors.TerminalCyan, onSurface=RamColors.TerminalGreen, onBackground=RamColors.TerminalGreen), typography=RamTypography) {
        Column(Modifier.fillMaxSize().background(AppNight).safeDrawingPadding().padding(18.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick={ if(section=="menu") onBack() else { section="menu"; status="" } }) { Icon(Icons.Rounded.ArrowBack,"Retour") }
                Text(if(section=="menu") "ESPACE RAM IA" else section.uppercase(), color=RamColors.TerminalGreen, style=MaterialTheme.typography.titleLarge)
            }
            if(section=="menu") {
                Text("Compte, mémoire et historique", color=RamColors.TerminalGreen.copy(alpha = 0.78f), modifier=Modifier.padding(vertical=12.dp))
                listOf("Profil","Conversations","Tâches","Automatisations","Mémoires","Notifications","Vision","Paramètres","Abonnement Pro").forEach { label ->
                    Card(Modifier.fillMaxWidth().padding(vertical=5.dp).clickable {
                        when(label) {
                            "Profil" -> { section=label; loading=true; scope.launch { status=try { val p=api.profile(); "${p.optString("name")} · @${p.optString("username")} · ${p.optString("email")}" } catch(e:Exception) { if(e is ApiException) e.message ?: "Erreur" else "Connectez-vous au backend." }; loading=false } }
                            "Conversations","Tâches","Mémoires","Notifications","Automatisations" -> load(label)
                            "Abonnement Pro" -> context.startActivity(Intent(context,SubscriptionActivity::class.java))
                            else -> section=label
                        }
                    }, colors=CardDefaults.cardColors(containerColor=Color(0xFF101925))) {
                        Text(label, color=RamColors.TerminalGreen, modifier=Modifier.padding(18.dp))
                    }
                }
            } else when(section) {
                "Automatisations" -> {
                    Text("Rappels planifiés par le serveur. Cette fonction nécessite Ultra ou Agent et un worker backend actif.",color=RamColors.TerminalGreen.copy(alpha=0.78f),style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(vertical=8.dp))
                    OutlinedTextField(automationName,{automationName=it},modifier=Modifier.fillMaxWidth(),label={Text("Nom du rappel")},singleLine=true)
                    OutlinedTextField(automationText,{automationText=it},modifier=Modifier.fillMaxWidth(),label={Text("Texte à rappeler")},singleLine=false)
                    Row(modifier=Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        listOf("ONCE" to "Une fois","DELAY" to "Délai","DAILY" to "Quotidien","WEEKLY" to "Hebdo","MONTHLY" to "Mensuel").forEach { (value,label) ->
                            FilterChip(selected=automationFrequency==value,onClick={automationFrequency=value},label={Text(label)})
                        }
                    }
                    if(automationFrequency=="ONCE") OutlinedTextField(automationDate,{automationDate=it},modifier=Modifier.fillMaxWidth(),label={Text("Date (AAAA-MM-JJ)")},singleLine=true)
                    if(automationFrequency!="DELAY") OutlinedTextField(automationTime,{automationTime=it},modifier=Modifier.fillMaxWidth(),label={Text("Heure locale (HH:mm)")},singleLine=true)
                    if(automationFrequency=="DELAY") OutlinedTextField(automationDelay,{automationDelay=it},modifier=Modifier.fillMaxWidth(),label={Text("Délai en minutes")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
                    if(automationFrequency=="WEEKLY") OutlinedTextField(automationWeekday,{automationWeekday=it},modifier=Modifier.fillMaxWidth(),label={Text("Jour ISO (1 lundi – 7 dimanche)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
                    if(automationFrequency=="MONTHLY") OutlinedTextField(automationMonthDay,{automationMonthDay=it},modifier=Modifier.fillMaxWidth(),label={Text("Jour du mois (1–31)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
                    Button(enabled=!loading && automationName.isNotBlank() && automationText.isNotBlank(),onClick={
                        loading=true
                        scope.launch {
                            try {
                                val trigger=JSONObject().put("type","SCHEDULE").put("frequency",automationFrequency).put("time_zone",java.time.ZoneId.systemDefault().id)
                                when(automationFrequency) {
                                    "ONCE" -> {
                                        val local=java.time.ZonedDateTime.of(java.time.LocalDate.parse(automationDate.trim()),java.time.LocalTime.parse(automationTime.trim()),java.time.ZoneId.systemDefault())
                                        val epoch=local.toInstant().toEpochMilli()
                                        if(epoch<=System.currentTimeMillis()) throw IllegalArgumentException("La date doit être dans le futur.")
                                        trigger.put("at_epoch_millis",epoch)
                                    }
                                    "DELAY" -> {
                                        val minutes=automationDelay.trim().toLong()
                                        if(minutes !in 1..525600) throw IllegalArgumentException("Le délai doit être compris entre 1 et 525600 minutes.")
                                        trigger.put("delay_minutes",minutes)
                                    }
                                    else -> {
                                        val time=java.time.LocalTime.parse(automationTime.trim())
                                        trigger.put("hour",time.hour).put("minute",time.minute)
                                        if(automationFrequency=="WEEKLY") { val day=automationWeekday.trim().toInt(); if(day !in 1..7) throw IllegalArgumentException("Le jour doit être compris entre 1 et 7."); trigger.put("day_of_week",day) }
                                        if(automationFrequency=="MONTHLY") { val day=automationMonthDay.trim().toInt(); if(day !in 1..31) throw IllegalArgumentException("Le jour doit être compris entre 1 et 31."); trigger.put("day_of_month",day) }
                                    }
                                }
                                val action=JSONObject().put("tool","notification.remind").put("arguments",JSONObject().put("text",automationText.trim())).put("requires_confirmation",false)
                                val payload=JSONObject().put("name",automationName.trim()).put("trigger",trigger).put("conditions",JSONArray()).put("actions",JSONArray().put(action)).put("requires_confirmation",false).put("failure_policy","STOP")
                                api.createAutomation(payload);status="Rappel créé."
                                if(Build.VERSION.SDK_INT>=33 && androidx.core.content.ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else NotificationInboxWorker.enqueueNow(context)
                                load("Automatisations")
                            } catch(e:Exception) { status=if(e is ApiException) e.message ?: "Erreur API" else e.message ?: "Paramètres de rappel invalides.";loading=false }
                        }
                    }) { Text(if(loading) "Création…" else "Créer le rappel") }
                    LazyColumn(Modifier.weight(1f)) {
                        items(rows,key={it.optString("id")}) { row ->
                            Column(Modifier.fillMaxWidth().padding(vertical=5.dp).background(Color(0xFF101925),RoundedCornerShape(12.dp)).padding(14.dp)) {
                                Text(row.optString("name"),color=RamColors.TerminalGreen)
                                Text("${row.optString("status")} · prochaine exécution : ${row.optString("next_run")}",color=RamColors.TerminalGreen.copy(alpha=0.78f),style=MaterialTheme.typography.labelSmall)
                                Row {
                                    TextButton(onClick={scope.launch { try { api.setAutomationStatus(row.optString("id"),if(row.optString("status")=="ACTIVE") "PAUSED" else "ACTIVE"); load("Automatisations") } catch(e:Exception) { status=e.message ?: "Erreur" } }}) { Text(if(row.optString("status")=="ACTIVE") "Pause" else "Reprendre") }
                                    TextButton(onClick={scope.launch { try { api.deleteAutomation(row.optString("id")); load("Automatisations") } catch(e:Exception) { status=e.message ?: "Erreur" } }}) { Text("Supprimer") }
                                }
                            }
                        }
                    }
                }
                "Mémoires" -> {
                    Text("Ajoutez uniquement les informations que vous choisissez de conserver. L’ajout et la modification demandent Pro.", color=RamColors.TerminalGreen.copy(alpha = 0.78f), style=MaterialTheme.typography.bodySmall, modifier=Modifier.padding(vertical=8.dp))
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        OutlinedTextField(draft,{draft=it},modifier=Modifier.weight(1f),label={Text("Nouvelle mémoire")})
                    TextButton(enabled=!loading && draft.isNotBlank(),onClick={
                            loading=true; scope.launch { try {
                                val id=editingId
                                if(id==null) api.addMemory(draft.trim()) else api.updateMemory(id,draft.trim())
                                draft=""; editingId=null; status="Mémoire enregistrée."; load("Mémoires")
                            } catch(e:Exception) { status=if(e is ApiException) e.message ?: "Erreur API" else "Backend inaccessible."; loading=false } }
                        }) { Text(if(editingId==null) "Ajouter" else "Enregistrer") }
                    }
                }
                "Paramètres" -> {
                    Text("Capacités Android déclarées", color=AppCyan, modifier=Modifier.padding(vertical=10.dp))
                    CapabilityRegistry.androidMvp().all().forEach { capability ->
                        Text("${if(capability.available) "DISPONIBLE" else "INDISPONIBLE"} · ${capability.action}\n${capability.limitation}", color=RamColors.TerminalGreen.copy(alpha = 0.78f), style=MaterialTheme.typography.bodySmall, modifier=Modifier.padding(vertical=7.dp))
                    }
                    Button(onClick={context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))}) { Text("Permissions Android") }
                }
                "Vision" -> {
                    Text("L’analyse nécessite un consentement ponctuel, un abonnement Pro et un fournisseur de vision configuré. L’image reste uniquement en mémoire vive pendant la requête et n’est pas conservée par RAM IA.",color=RamColors.TerminalGreen.copy(alpha = 0.78f),modifier=Modifier.padding(vertical=12.dp))
                    Button(enabled=!loading,onClick={showVisionConsent=true}) { Text(if(loading) "Analyse en cours…" else "Choisir une capture") }
                }
                "Profil" -> {
                    Text(if(loading) "Chargement…" else status, color=RamColors.TerminalGreen.copy(alpha = 0.78f), modifier=Modifier.padding(vertical=12.dp))
                    Button(onClick={context.startActivity(Intent(context,AccountActivity::class.java))}) { Text("Se connecter / gérer le compte") }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick={scope.launch { api.logout(); TokenVault(context).clear(); status="Session fermée." }}) { Text("Se déconnecter") }
                }
                else -> {
                    Text(status, color=RamColors.TerminalGreen.copy(alpha = 0.78f), modifier=Modifier.padding(vertical=8.dp))
                    if(section=="Notifications") Button(onClick={
                        if(Build.VERSION.SDK_INT>=33 && androidx.core.content.ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else { NotificationInboxWorker.enqueueNow(context); status="Synchronisation des notifications demandée." }
                    }) { Text("Activer les alertes sur cet appareil") }
                    LazyColumn(Modifier.weight(1f)) {
                        items(rows, key={it.optString("id")}) { row ->
                            val title=when(section) { "Conversations"->row.optString("title"); "Tâches"->row.optString("intent"); "Notifications"->row.optString("title"); "Automatisations"->row.optString("name"); else->row.optString("content") }
                            Column(Modifier.fillMaxWidth().padding(vertical=5.dp).background(Color(0xFF101925),RoundedCornerShape(12.dp)).padding(14.dp)) {
                                Text(title,color=RamColors.TerminalGreen)
                                val subtitle=when(section) { "Tâches"->"${row.optString("status")} · risque ${row.optString("risk_level")}"; "Conversations"->row.optString("updated_at"); "Notifications"->row.optString("created_at"); "Automatisations"->"${row.optString("status")} · prochaine exécution : ${row.optString("next_run")}"; else->row.optString("category") }
                                Text(subtitle,color=RamColors.TerminalGreen.copy(alpha = 0.78f),style=MaterialTheme.typography.labelSmall)
                                if(section=="Automatisations") Row {
                                    TextButton(onClick={scope.launch { try { api.setAutomationStatus(row.optString("id"),if(row.optString("status")=="ACTIVE") "PAUSED" else "ACTIVE"); load("Automatisations") } catch(e:Exception) { status=e.message ?: "Erreur" } }}) { Text(if(row.optString("status")=="ACTIVE") "Pause" else "Reprendre") }
                                    TextButton(onClick={scope.launch { try { api.deleteAutomation(row.optString("id")); load("Automatisations") } catch(e:Exception) { status=e.message ?: "Erreur" } }}) { Text("Supprimer") }
                                }
                                if(section=="Notifications") {
                                    Text(row.optString("body"),color=RamColors.TerminalGreen.copy(alpha=0.78f),style=MaterialTheme.typography.bodySmall)
                                    TextButton(onClick={scope.launch { try { api.acknowledgeNotification(row.optString("id")); load("Notifications") } catch(e:Exception) { status=e.message ?: "Erreur" } }}) { Text("Marquer comme lue") }
                                }
                                if(section=="Mémoires") Row {
                                    TextButton(onClick={editingId=row.optString("id"); draft=row.optString("content")}) { Text("Modifier") }
                                    TextButton(onClick={scope.launch { try { api.deleteMemory(row.optString("id")); load("Mémoires") } catch(e:Exception) { status=e.message ?: "Erreur" } }}) { Text("Supprimer") }
                                }
                            }
                        }
                    }
                }
            }
            if(status.isNotBlank() && section!="Profil") Text(status,color=RamColors.TerminalGreen.copy(alpha = 0.78f),style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(top=8.dp))
            if(section=="Mémoires" && editingId!=null) Text("Modification en cours — appuyez sur Enregistrer.",color=AppCyan,style=MaterialTheme.typography.labelSmall)
            if(showVisionConsent) AlertDialog(
                onDismissRequest={showVisionConsent=false},
                title={Text("Envoyer cette image pour analyse ?")},
                text={Text("Après votre sélection, l’image sera transmise au backend RAM IA et à son fournisseur d’analyse lorsqu’il sera configuré. Elle ne sera pas sauvegardée par l’application. Confirmez uniquement pour cette demande." )},
                confirmButton={TextButton(onClick={showVisionConsent=false; imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))}) { Text("Continuer") }},
                dismissButton={TextButton(onClick={showVisionConsent=false}) { Text("Annuler") }}
            )
        }
    }
}
