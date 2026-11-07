package com.ramia.app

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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.moussaram.jarvis.ui.theme.RamColors
import com.moussaram.jarvis.ui.theme.RamTypography
import com.ramia.data.network.ApiException
import com.ramia.data.network.RamApi
import com.ramia.app.data.TokenVault
import kotlinx.coroutines.launch

class AccountActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { AccountScreen(::finish) } }
}

@Composable
private fun AccountScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val api = remember { RamApi(BuildConfig.RAMIA_API_BASE_URL, TokenVault(context)) }
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf("login") }
    var name by remember { mutableStateOf("") }; var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Les identifiants sont envoyés au backend configuré en HTTPS.") }
    var busy by remember { mutableStateOf(false) }
    MaterialTheme(colorScheme = darkColorScheme(primary = RamColors.TerminalCyan, onSurface = RamColors.TerminalGreen, onBackground = RamColors.TerminalGreen), typography = RamTypography) {
        Column(Modifier.fillMaxSize().background(Color(0xFF070B12)).safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Retour") }
            Text("COMPTE RAM IA", style = MaterialTheme.typography.headlineSmall, color = RamColors.TerminalGreen)
            Text(message, color = RamColors.TerminalGreen.copy(alpha = 0.78f), modifier = Modifier.padding(vertical = 14.dp))
            if (stage == "register") {
                OutlinedTextField(name,{name=it},label={Text("Nom")},modifier=Modifier.fillMaxWidth())
                OutlinedTextField(username,{username=it},label={Text("Nom d’utilisateur")},modifier=Modifier.fillMaxWidth())
            }
            if (stage != "verify") {
                OutlinedTextField(email,{email=it},label={Text("Adresse email")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email),modifier=Modifier.fillMaxWidth())
                OutlinedTextField(password,{password=it},label={Text("Mot de passe (12 caractères minimum)")},visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
            } else {
                OutlinedTextField(code,{code=it},label={Text("Code reçu par email")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(16.dp))
            Button(enabled=!busy,onClick={
                busy=true
                scope.launch {
                    try {
                        when(stage) {
                            "register" -> { api.register(name,username,email,password); stage="verify"; message="Compte créé en attente. Saisissez le code envoyé à votre adresse email." }
                            "verify" -> { api.verify(email,code); stage="login"; message="Email vérifié. Connectez-vous pour continuer." }
                            else -> { api.login(email,password); message="Connexion réussie."; onBack() }
                        }
                    } catch(e:Exception) { message=when(e) { is ApiException -> e.message ?: "Erreur API"; else -> "Backend inaccessible. Vérifiez l’adresse HTTPS du serveur et votre connexion." } }
                    finally { busy=false }
                }
            },modifier=Modifier.align(Alignment.Start)) { Text(if(busy) "Patientez…" else when(stage){"register"->"Créer le compte";"verify"->"Vérifier l’email";else->"Se connecter"}) }
            if(stage=="verify") TextButton(enabled=!busy,onClick={
                busy=true
                scope.launch { try { api.resendVerification(email); message="Si le compte est toujours en attente, un nouveau code a été envoyé." } catch(e:Exception) { message=if(e is ApiException) e.message ?: "Erreur" else "Backend ou serveur email indisponible." }; busy=false }
            }) { Text("Renvoyer le code") }
            TextButton(onClick={
                val wasRegister = stage == "register"
                stage = if (wasRegister) "login" else "register"
                message = if (wasRegister) "Connexion au compte existant." else "Créez un compte. Un code sera envoyé par email."
            }) {
                Text(if(stage=="register") "J’ai déjà un compte" else "Créer un nouveau compte")
            }
        }
    }
}
