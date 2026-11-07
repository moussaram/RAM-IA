package com.ramia.core.domain

/** A saved mission is distinct from a chat turn and from an immediate AgentPlan. */
enum class AutomationStatus { ACTIVE, PAUSED, DISABLED, ERROR }
enum class TriggerType { SCHEDULE, EVENT }
enum class ScheduleFrequency { ONCE, DAILY, WEEKLY, MONTHLY, DELAY }
enum class AutomationRisk { LOW, MEDIUM, HIGH }
enum class FailurePolicy { STOP, CONTINUE }

data class AutomationTrigger(
    val type: TriggerType,
    val event: String? = null,
    val frequency: ScheduleFrequency? = null,
    val atEpochMillis: Long? = null,
    val hour: Int? = null,
    val minute: Int? = null,
    val dayOfWeek: Int? = null,
    val dayOfMonth: Int? = null,
    val delayMinutes: Int? = null,
    val timeZone: String? = null,
)

data class AutomationCondition(val type: String, val arguments: Map<String, String> = emptyMap())
data class AutomationAction(
    val tool: String,
    val arguments: Map<String, String> = emptyMap(),
    val requiresConfirmation: Boolean = false,
)

data class Automation(
    val id: String,
    val userId: String,
    val name: String,
    val status: AutomationStatus,
    val trigger: AutomationTrigger,
    val conditions: List<AutomationCondition> = emptyList(),
    val actions: List<AutomationAction>,
    val requiresConfirmation: Boolean = false,
    val failurePolicy: FailurePolicy = FailurePolicy.STOP,
    val createdAt: Long,
    val lastRun: Long? = null,
    val nextRun: Long? = null,
    val lastResult: String? = null,
    val runCount: Int = 0,
)

enum class AutomationRunStatus { RUNNING, SUCCEEDED, FAILED, AWAITING_CONFIRMATION, CANCELLED }
data class AutomationStepLog(val index: Int, val tool: String, val status: String, val message: String? = null)
data class AutomationRun(
    val id: String,
    val automationId: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val status: AutomationRunStatus,
    val steps: List<AutomationStepLog> = emptyList(),
    val error: String? = null,
    val resultSummary: String? = null,
)

enum class ArgumentType { STRING, INTEGER, BOOLEAN, URL }
data class ToolArgument(val type: ArgumentType, val required: Boolean = true, val maxLength: Int = 2_000)
data class RegisteredTool(
    val name: String,
    val arguments: Map<String, ToolArgument>,
    val permissions: Set<String>,
    val risk: RiskLevel,
    val minimumPlan: String = "ULTRA",
    val supported: Boolean = true,
    val limitation: String? = null,
) {
    val requiresConfirmation: Boolean get() = risk == RiskLevel.HIGH
    /** Machine-readable JSON Schema exposed to the planner; additional properties are forbidden. */
    fun jsonSchema(): String {
        val props = arguments.entries.joinToString(",") { (key, spec) ->
            val type = when (spec.type) { ArgumentType.STRING, ArgumentType.URL -> "string"; ArgumentType.INTEGER -> "integer"; ArgumentType.BOOLEAN -> "boolean" }
            "\"$key\":{\"type\":\"$type\",\"maxLength\":${spec.maxLength}}"
        }
        val required = arguments.filterValues { it.required }.keys.joinToString(",") { "\"$it\"" }
        return "{\"type\":\"object\",\"properties\":{$props},\"required\":[$required],\"additionalProperties\":false}"
    }

    fun validate(values: Map<String, String>): String? {
        val unknown = values.keys - arguments.keys
        if (unknown.isNotEmpty()) return "Arguments inconnus : ${unknown.sorted().joinToString()}"
        val missing = arguments.filterValues { it.required }.keys - values.keys
        if (missing.isNotEmpty()) return "Arguments requis absents : ${missing.sorted().joinToString()}"
        for ((key, value) in values) {
            val spec = arguments.getValue(key)
            if (value.length > spec.maxLength) return "Argument '$key' trop long"
            val valid = when (spec.type) {
                ArgumentType.STRING -> value.isNotBlank()
                ArgumentType.INTEGER -> value.toLongOrNull() != null
                ArgumentType.BOOLEAN -> value == "true" || value == "false"
                ArgumentType.URL -> runCatching { java.net.URI(value).let { it.scheme == "https" && it.host != null } }.getOrDefault(false)
            }
            if (!valid) return "Argument '$key' invalide"
        }
        return null
    }
}

/** Allow-list of executable automation capabilities. Unsupported integrations stay explicitly unavailable. */
object ToolRegistry {
    private val s = ArgumentType.STRING
    private val i = ArgumentType.INTEGER
    val tools: List<RegisteredTool> = listOf(
        RegisteredTool("notification.remind", mapOf("text" to ToolArgument(s, maxLength = 500)), emptySet(), RiskLevel.LOW),
        RegisteredTool("web.search", mapOf("query" to ToolArgument(s, maxLength = 500)), emptySet(), RiskLevel.LOW),
        RegisteredTool("web.read", mapOf("url" to ToolArgument(ArgumentType.URL)), emptySet(), RiskLevel.LOW),
        RegisteredTool("llm.summarize", mapOf("text" to ToolArgument(s, maxLength = 20_000)), emptySet(), RiskLevel.LOW),
        RegisteredTool("message.prepare", mapOf("recipient" to ToolArgument(s, maxLength = 200), "text" to ToolArgument(s, maxLength = 4_000)), emptySet(), RiskLevel.MEDIUM),
        RegisteredTool("android.app.open", mapOf("package" to ToolArgument(s, maxLength = 200)), emptySet(), RiskLevel.MEDIUM),
        RegisteredTool("phone.screen.read", emptyMap(), setOf("android.permission.BIND_ACCESSIBILITY_SERVICE"), RiskLevel.MEDIUM,
            limitation = "Lecture ponctuelle après activation manuelle du service ; aucun clic automatisé.", supported = false),
        RegisteredTool("message.send", mapOf("recipient" to ToolArgument(s, maxLength = 200), "text" to ToolArgument(s, maxLength = 4_000)), emptySet(), RiskLevel.HIGH,
            limitation = "Envoi direct non configuré ; toute action externe doit rester en attente de confirmation.", supported = false),
        RegisteredTool("social.publish", mapOf("platform" to ToolArgument(s, maxLength = 80), "text" to ToolArgument(s, maxLength = 4_000)), emptySet(), RiskLevel.HIGH,
            limitation = "API officielle/OAuth non configurée.", supported = false),
    )
    private val byName = tools.associateBy(RegisteredTool::name)
    fun find(name: String): RegisteredTool? = byName[name]
    fun validate(name: String, arguments: Map<String, String>): String? {
        val tool = byName[name] ?: return "Outil non autorisé : $name"
        if (!tool.supported) return tool.limitation ?: "Outil indisponible"
        val invalid = tool.validate(arguments)
        return invalid
    }
}

object AutomationValidator {
    val JSON_SCHEMA: String = """
        {"type":"object","additionalProperties":false,"required":["name","trigger","actions"],
         "properties":{"name":{"type":"string","minLength":1,"maxLength":120},
         "trigger":{"type":"object","required":["type"],"properties":{"type":{"enum":["SCHEDULE","EVENT"]},
         "frequency":{"enum":["ONCE","DAILY","WEEKLY","MONTHLY","DELAY"]},"hour":{"type":"integer","minimum":0,"maximum":23},
         "minute":{"type":"integer","minimum":0,"maximum":59},"dayOfWeek":{"type":"integer","minimum":1,"maximum":7},
         "dayOfMonth":{"type":"integer","minimum":1,"maximum":31},"delayMinutes":{"type":"integer","minimum":1,"maximum":525600},"event":{"type":"string"}},"additionalProperties":false},
         "conditions":{"type":"array","maxItems":20},"actions":{"type":"array","minItems":1,"maxItems":20,
         "items":{"type":"object","additionalProperties":false,"required":["tool","arguments"],"properties":{"tool":{"type":"string"},"arguments":{"type":"object"}}}},
         "requiresConfirmation":{"type":"boolean"},"failurePolicy":{"enum":["STOP","CONTINUE"]}}}
    """.trimIndent()

    fun validate(automation: Automation): String? {
        if (automation.id.isBlank() || automation.userId.isBlank()) return "Identifiant de compte ou d’automatisation absent."
        if (automation.name.isBlank() || automation.name.length > 120) return "Le nom doit contenir de 1 à 120 caractères."
        if (automation.actions.isEmpty() || automation.actions.size > 20) return "Une automatisation doit contenir de 1 à 20 actions."
        val trigger = automation.trigger
        when (trigger.type) {
            TriggerType.SCHEDULE -> when (trigger.frequency) {
                ScheduleFrequency.ONCE -> if (trigger.atEpochMillis == null || trigger.atEpochMillis <= 0) return "Date d’exécution ponctuelle invalide."
                ScheduleFrequency.DAILY -> if (trigger.hour !in 0..23 || trigger.minute !in 0..59) return "Heure quotidienne invalide."
                ScheduleFrequency.WEEKLY -> if (trigger.dayOfWeek !in 1..7 || trigger.hour !in 0..23 || trigger.minute !in 0..59) return "Jour ou heure hebdomadaire invalide."
                ScheduleFrequency.MONTHLY -> if (trigger.dayOfMonth !in 1..31 || trigger.hour !in 0..23 || trigger.minute !in 0..59) return "Jour ou heure mensuelle invalide."
                ScheduleFrequency.DELAY -> if (trigger.delayMinutes !in 1..525_600) return "Délai invalide."
                null -> return "Fréquence de déclenchement manquante."
            }
            TriggerType.EVENT -> if (trigger.event.isNullOrBlank()) return "Événement déclencheur manquant."
        }
        automation.actions.forEachIndexed { index, action ->
            val tool = ToolRegistry.find(action.tool) ?: return "Étape ${index + 1} : outil inconnu."
            if (!tool.supported) return "Étape ${index + 1} : ${tool.limitation ?: "outil indisponible"}"
            val error = tool.validate(action.arguments)
            if (error != null) return "Étape ${index + 1} : $error"
            if (tool.requiresConfirmation && !action.requiresConfirmation && !automation.requiresConfirmation) {
                return "Étape ${index + 1} : une confirmation est obligatoire pour cet outil."
            }
        }
        if (automation.nextRun != null && automation.nextRun <= 0) return "Prochaine exécution invalide."
        return null
    }
}
