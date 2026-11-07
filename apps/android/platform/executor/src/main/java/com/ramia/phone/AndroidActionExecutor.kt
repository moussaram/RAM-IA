package com.ramia.phone

import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.ramia.core.domain.ActionExecutor
import com.ramia.core.domain.AgentStep
import com.ramia.core.domain.StepStatus

/** Uses public Android intents and reports redirection because the user completes the setting. */
class AndroidActionExecutor(private val context: Context) : ActionExecutor {
    private val packages = mapOf("whatsapp" to "com.whatsapp", "instagram" to "com.instagram.android",
        "facebook" to "com.facebook.katana", "tiktok" to "com.zhiliaoapp.musically", "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome", "google_maps" to "com.google.android.apps.maps")

    override suspend fun supports(action: String): Boolean = action in setOf("phone.settings.open_wifi", "phone.settings.open",
        "phone.app.open", "phone.call.prepare", "whatsapp.message.prepare", "social.post.prepare", "social.comment.prepare", "web.open", "web.browser.mission", "phone.screen.read")

    override suspend fun execute(step: AgentStep): AgentStep {
      if (!step.requiresConfirmation && step.action in setOf("phone.call.prepare", "whatsapp.message.prepare", "social.post.prepare", "social.comment.prepare", "web.browser.mission"))
          return failed(step, "Confirmation requise avant cette action.")
      return try {
        val intent = when (step.action) {
            "phone.settings.open_wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
            "phone.settings.open" -> settingsIntent(step.parameters["section"])
            "phone.app.open" -> {
                val app = step.parameters["app"] ?: return failed(step, "Application absente.")
                if (app == "settings") Intent(Settings.ACTION_SETTINGS) else {
                    val pkg = packages[app] ?: return failed(step, "Application non prise en charge.")
                    context.packageManager.getLaunchIntentForPackage(pkg) ?: return failed(step, "$app n’est pas installée ou Android ne l’expose pas à RAM.")
                }
            }
            "phone.call.prepare" -> {
                val number = step.parameters["number"]?.takeIf { it.matches(Regex("[+0-9(). -]{3,32}")) }
                    ?: return failed(step, "Numéro absent ou invalide.")
                Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
            }
            "whatsapp.message.prepare" -> {
                val phone = step.parameters["phone"]?.filter(Char::isDigit)?.takeIf { it.length in 7..15 }
                    ?: return failed(step, "Numéro WhatsApp absent ou invalide.")
                val text = step.parameters["text"]?.takeIf { it.isNotBlank() && it.length <= 4000 }
                    ?: return failed(step, "Le texte du message est absent.")
                Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$phone?text=${Uri.encode(text)}")).setPackage("com.whatsapp")
            }
            "social.post.prepare" -> {
                val platform = step.parameters["platform"] ?: return failed(step, "Réseau social absent.")
                val pkg = packages[platform] ?: return failed(step, "Réseau social non pris en charge.")
                val text = step.parameters["text"]?.takeIf { it.isNotBlank() && it.length <= 4000 }
                    ?: return failed(step, "Le texte du brouillon est absent.")
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage(pkg)
            }
            "social.comment.prepare" -> {
                val url = httpsUrl(step.parameters["url"]) ?: return failed(step, "URL HTTPS publique invalide.")
                val text = step.parameters["text"]?.takeIf { it.isNotBlank() && it.length <= 4000 }
                    ?: return failed(step, "Le brouillon de commentaire est absent.")
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Brouillon de commentaire RAM", text))
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
            }
            "web.open" -> {
                val url = httpsUrl(step.parameters["url"]) ?: return failed(step, "URL HTTPS invalide.")
                Intent().setClassName(context, "com.ramia.app.WebAgentActivity").putExtra("initial_target", url)
            }
            "web.browser.mission" -> {
                val mission = step.parameters["mission"]?.takeIf { it.isNotBlank() && it.length <= 6000 }
                    ?: return failed(step, "Mission navigateur absente ou trop longue.")
                Intent().setClassName(context, "com.ramia.app.BrowserAgentActivity").putExtra("browser_mission", mission)
            }
            "phone.screen.read" -> {
                if (!RamAccessibilityService.isEnabledInApp()) return failed(step, "Active d’abord le service de lecture d’écran RAM IA dans Paramètres > Accessibilité, puis réessaie.")
                val content = RamAccessibilityService.readScreenOnce()
                    ?: return failed(step, "Android n’a fourni aucun texte visible pour cet écran.")
                return step.copy(status = StepStatus.SUCCEEDED, resultMessage = "Écran lu à ta demande (${content.length} caractères). Le contenu ne sera pas ajouté au journal de tâches.")
            }
            else -> return failed(step, "Action non supportée.")
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) == null) {
            failed(step, "Aucune application Android compatible n’est disponible.")
        } else {
            context.startActivity(intent)
            val detail = when (step.action) {
                "phone.call.prepare" -> "Composeur ouvert avec le numéro. Aucun appel n’a été lancé ; validez-le dans Android."
                "whatsapp.message.prepare" -> "Conversation WhatsApp et texte préparé. Vérifiez le destinataire puis appuyez sur Envoyer dans WhatsApp. RAM ne l’a pas envoyé."
                "social.post.prepare" -> "Brouillon transmis à l’application sociale. Vérifiez-le puis publiez depuis cette application ; RAM ne l’a pas publié."
                "social.comment.prepare" -> "Page ouverte et brouillon copié dans le presse-papiers. Collez-le et publiez vous-même le commentaire."
                "phone.settings.open_wifi", "phone.settings.open" -> "Écran Android ouvert. Modifiez le réglage vous-même ; RAM ne peut pas en vérifier le changement."
                "phone.app.open" -> "Application ouverte. RAM n’a pas agi à l’intérieur de cette application."
                "web.browser.mission" -> "Mission confiée au navigateur isolé RAM. Les formulaires et actions à impact attendront une confirmation dans RAM."
                else -> "Page ouverte dans le navigateur contrôlé. Les clics et saisies restent sous votre contrôle."
            }
            step.copy(status = StepStatus.REDIRECTED, resultMessage = detail)
        }
      } catch (error: Exception) {
        step.copy(status = StepStatus.FAILED, resultMessage = "Android n’a pas ouvert l’écran : ${error.javaClass.simpleName}.")
      }
    }

    private fun settingsIntent(section: String?): Intent = when (section) {
        "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
        "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        "display" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
        "sound" -> Intent(Settings.ACTION_SOUND_SETTINGS)
        "notifications" -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        "location" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        "main" -> Intent(Settings.ACTION_SETTINGS)
        else -> throw IllegalArgumentException("Paramètre Android non pris en charge.")
    }

    private fun httpsUrl(raw: String?): String? = raw?.takeIf { value -> value.length <= 2048 && runCatching {
        Uri.parse(value).let { it.scheme == "https" && !it.host.isNullOrBlank() && it.userInfo == null }
    }.getOrDefault(false) }

    private fun failed(step: AgentStep, message: String) = step.copy(status = StepStatus.FAILED, resultMessage = message)
}
