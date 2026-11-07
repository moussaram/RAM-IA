package com.ramia.app

import android.content.Context
import android.content.Intent
import com.ramia.core.domain.ActionExecutor
import com.ramia.core.domain.AgentStep
import com.ramia.core.domain.StepStatus

/** Starts the app-owned isolated browser; navigation and later page actions remain visible to the user. */
class WebActionExecutor(private val context: Context) : ActionExecutor {
    override suspend fun supports(action: String) = action == "web.open"

    override suspend fun execute(step: AgentStep): AgentStep {
        val target = step.parameters["target"]?.trim()?.takeIf(String::isNotEmpty)
            ?: return step.copy(status = StepStatus.FAILED, resultMessage = "Recherche ou adresse Web absente.")
        return try {
            val intent = Intent(context, WebAgentActivity::class.java)
                .putExtra("initial_target", target)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            step.copy(status = StepStatus.REDIRECTED, resultMessage = "Navigateur RAM IA ouvert. Vérifiez la page et effectuez vous-même les interactions ; RAM ne prétend pas avoir terminé la recherche.")
        } catch (error: Exception) {
            step.copy(status = StepStatus.FAILED, resultMessage = "Android n’a pas ouvert le navigateur RAM IA : ${error.javaClass.simpleName}.")
        }
    }
}
