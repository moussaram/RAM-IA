package com.ramia.agent

import com.ramia.core.domain.AgentPlan
import com.ramia.core.domain.AgentStep
import com.ramia.core.domain.RiskLevel

/** Narrow offline intents for public Android actions; unknown requests are not guessed. */
object LocalIntentPlanner {
    private val phoneNumber = Regex("(?<!\\w)(?:\\+?[0-9][0-9(). -]{5,24}[0-9])")
    fun plan(text: String): AgentPlan? {
        val request=text.trim()
        val normalized=request.lowercase()
        if (("wifi" in normalized || "wi-fi" in normalized || "wi fi" in normalized) && listOf("active","activer","allume","ouvre","ouvrir","paramètre").any { it in normalized }) {
            return AgentPlan(
                intent="open_wifi_settings",
                risk=RiskLevel.LOW,
                steps=listOf(AgentStep(action="phone.settings.open_wifi")),
                fallback="navigate_to_wifi_settings",
            )
        }
        if (listOf("appelle","appeler","compose le numéro","passer un appel").any { it in normalized }) {
            val number=phoneNumber.find(request)?.value?.trim() ?: return null
            return AgentPlan(
                intent="prepare_phone_call",
                risk=RiskLevel.HIGH,
                steps=listOf(AgentStep(
                    action="phone.call.prepare",
                    parameters=mapOf("number" to number),
                    requiresConfirmation=true,
                )),
                fallback="open_dialer_for_manual_confirmation",
            )
        }
        return null
    }
}
