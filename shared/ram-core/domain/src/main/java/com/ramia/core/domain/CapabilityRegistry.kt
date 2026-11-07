package com.ramia.core.domain

enum class CapabilityMechanism { ANDROID_API, INTENT, APP_FUNCTION, ACCESSIBILITY, GUIDED_SCREEN }

data class Capability(
    val action: String,
    val mechanism: CapabilityMechanism,
    val available: Boolean,
    val requiresConfirmation: Boolean = false,
    val limitation: String,
)

/** Explicit inventory: unavailable features stay visible as unavailable instead of being guessed. */
class CapabilityRegistry(capabilities: List<Capability>) {
    private val entries = capabilities.associateBy(Capability::action)
    fun find(action: String): Capability? = entries[action]
    fun all(): List<Capability> = entries.values.toList()

    companion object {
        fun androidMvp() = CapabilityRegistry(listOf(
            Capability("phone.settings.open_wifi", CapabilityMechanism.INTENT, true,
                limitation = "Ouvre l’écran système ; l’utilisateur modifie le réglage et RAM ne prétend pas en vérifier le changement."),
            Capability("phone.settings.open", CapabilityMechanism.INTENT, true,
                limitation = "Wi-Fi, Bluetooth, affichage, son, notifications, localisation et Accessibilité ; l’utilisateur effectue les changements dans Android."),
            Capability("phone.app.open", CapabilityMechanism.INTENT, true,
                limitation = "Applications intégrées à la liste RAM et installées sur l’appareil ; aucune action interne automatisée."),
            Capability("phone.call.prepare", CapabilityMechanism.INTENT, true, requiresConfirmation = true,
                limitation = "Prépare le composeur Android ; l’utilisateur valide l’appel."),
            Capability("whatsapp.message.prepare", CapabilityMechanism.INTENT, true, requiresConfirmation = true,
                limitation = "Préremplit une conversation à partir d’un numéro ; l’utilisateur vérifie le destinataire et appuie sur Envoyer."),
            Capability("social.post.prepare", CapabilityMechanism.INTENT, true, requiresConfirmation = true,
                limitation = "Transmet un brouillon à l’application sociale ; la publication doit être finalisée dans cette application."),
            Capability("social.comment.prepare", CapabilityMechanism.INTENT, true, requiresConfirmation = true,
                limitation = "Ouvre la page et copie le brouillon ; l’utilisateur colle et publie le commentaire lui-même."),
            Capability("phone.screen.read", CapabilityMechanism.ACCESSIBILITY, true, requiresConfirmation = true,
                limitation = "Lecture ponctuelle et en lecture seule après activation manuelle du service Android ; le texte visible part à OpenAI après confirmation."),
            Capability("social.publish", CapabilityMechanism.APP_FUNCTION, false, requiresConfirmation = true,
                limitation = "Pas d’API officielle/OAuth configuré ; RAM ne peut pas prétendre publier directement."),
            Capability("phone.settings.toggle_wifi", CapabilityMechanism.ANDROID_API, false,
                limitation = "Android ne permet pas ce changement direct pour une application ordinaire sur les versions récentes."),
            Capability("phone.app_function", CapabilityMechanism.APP_FUNCTION, false,
                limitation = "Disponibilité à déterminer sur les appareils ciblés."),
            Capability("web.controlled_browser", CapabilityMechanism.GUIDED_SCREEN, true,
                limitation = "Chromium Playwright isolé par compte, piloté par Responses computer avec observation de captures ; formulaires et contrôles à risque demandent confirmation, identifiants bloqués."),
        ))
    }
}
