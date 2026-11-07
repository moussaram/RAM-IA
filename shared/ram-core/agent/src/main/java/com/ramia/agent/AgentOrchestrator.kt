package com.ramia.agent

import com.ramia.core.domain.ActionExecutor
import com.ramia.core.domain.AgentPlan
import com.ramia.core.domain.StepStatus

/** Keeps confirmations and verified executor outcomes in the center of agent actions. */
class AgentOrchestrator(private val executors: List<ActionExecutor>) {
    suspend fun run(plan: AgentPlan, confirmed: Boolean): AgentPlan {
        var stopped = false
        val steps = plan.steps.map { step ->
            if (stopped) return@map step
            if ((step.requiresConfirmation || plan.risk != com.ramia.core.domain.RiskLevel.LOW) && !confirmed) {
                stopped = true
                return@map step.copy(status = StepStatus.AWAITING_CONFIRMATION)
            }
            val executor = executors.firstOrNull { it.supports(step.action) }
            if (executor == null) {
                stopped = true
                step.copy(status = StepStatus.REDIRECTED, resultMessage = "Capacité indisponible ; guider l’utilisateur.")
            } else {
                executor.execute(step).also { if (it.status != StepStatus.SUCCEEDED) stopped = true }
            }
        }
        return plan.copy(steps = steps)
    }
}
