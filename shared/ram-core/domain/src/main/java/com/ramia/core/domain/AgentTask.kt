package com.ramia.core.domain

enum class RiskLevel { LOW, MEDIUM, HIGH }
enum class StepStatus { PLANNED, AWAITING_CONFIRMATION, RUNNING, SUCCEEDED, FAILED, REDIRECTED }
data class AgentStep(
    val action: String,
    val parameters: Map<String, String> = emptyMap(),
    val requiresConfirmation: Boolean = false,
    val status: StepStatus = StepStatus.PLANNED,
    val resultMessage: String? = null,
)
data class AgentPlan(val intent: String, val risk: RiskLevel, val steps: List<AgentStep>, val fallback: String? = null)
/** An action is successful only when a real executor verifies the result. */
interface ActionExecutor {
    suspend fun supports(action: String): Boolean
    suspend fun execute(step: AgentStep): AgentStep
}
