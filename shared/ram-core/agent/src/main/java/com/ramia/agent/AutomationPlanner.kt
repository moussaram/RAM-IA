package com.ramia.agent

import com.ramia.core.domain.*
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

enum class RequestKind { CONVERSATION, IMMEDIATE_ACTION, AUTOMATION }
data class ExtractedIntent(val kind: RequestKind, val normalizedText: String)
sealed interface AutomationPlanningResult {
    data class Ready(val automation: Automation) : AutomationPlanningResult
    data class Clarification(val question: String) : AutomationPlanningResult
    data class Unsupported(val explanation: String) : AutomationPlanningResult
}

/** Detects mission requests separately from answers and immediate commands. */
object AutomationIntentExtractor {
    private val recurring = Regex("\\b(chaque|tous les|toutes les|tous les jours|quand je reçois)\\b", RegexOption.IGNORE_CASE)
    private val delay = Regex("\\bdans\\s+\\d+\\s*(minutes?|heures?|jours?)\\b", RegexOption.IGNORE_CASE)
    private val automationVerbs = Regex("\\b(rappelle[- ]moi|préviens[- ]moi|notifie[- ]moi|automatise|cherche.*résume|publie|envoie)\\b", RegexOption.IGNORE_CASE)
    private val immediateVerbs = Regex("\\b(ouvre|appelle|envoie|cherche|résume|rappelle[- ]moi)\\b", RegexOption.IGNORE_CASE)

    fun extract(text: String): ExtractedIntent {
        val normalized = text.trim().replace(Regex("\\s+"), " ")
        val kind = when {
            recurring.containsMatchIn(normalized) || delay.containsMatchIn(normalized) -> RequestKind.AUTOMATION
            automationVerbs.containsMatchIn(normalized) && Regex("\\b(chaque|tous|toutes|quand|dans)\\b", RegexOption.IGNORE_CASE).containsMatchIn(normalized) -> RequestKind.AUTOMATION
            immediateVerbs.containsMatchIn(normalized) -> RequestKind.IMMEDIATE_ACTION
            else -> RequestKind.CONVERSATION
        }
        return ExtractedIntent(kind, normalized)
    }
}

/** Conservative first planner: constructs only reminder workflows from clear French schedules. */
class LocalAutomationPlanner(
    private val userId: String,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    private val timePattern = Regex("\\b(?:à\\s*)?(\\d{1,2})\\s*h(?:\\s*(\\d{1,2}))?\\b", RegexOption.IGNORE_CASE)
    private val delayPattern = Regex("\\bdans\\s+(\\d+)\\s*(minutes?|heures?|jours?)\\b", RegexOption.IGNORE_CASE)
    private val reminderPattern = Regex("(?:rappelle[- ]moi|préviens[- ]moi|notifie[- ]moi)\\s+(?:de\\s+)?(.+?)[.!?]*$", RegexOption.IGNORE_CASE)
    private val dayNames = mapOf(
        "lundi" to 1, "mardi" to 2, "mercredi" to 3, "jeudi" to 4,
        "vendredi" to 5, "samedi" to 6, "dimanche" to 7,
    )

    fun plan(text: String): AutomationPlanningResult {
        val intent = AutomationIntentExtractor.extract(text)
        if (intent.kind != RequestKind.AUTOMATION) return AutomationPlanningResult.Unsupported(
            if (intent.kind == RequestKind.CONVERSATION) "Cette demande est une conversation, pas une automatisation."
            else "Cette demande ressemble à une action ponctuelle."
        )
        val normalized = intent.normalizedText.lowercase(java.util.Locale.FRENCH)
        val reminder = reminderPattern.find(intent.normalizedText)?.groupValues?.get(1)?.trim()?.trimEnd('.', '!', '?')
        if (reminder.isNullOrBlank()) return AutomationPlanningResult.Unsupported(
            "La première version prend en charge les rappels programmés. Les autres outils doivent être ajoutés et validés avant activation."
        )
        val now = clock.millis()
        val delayMatch = delayPattern.find(normalized)
        val trigger: AutomationTrigger
        val nextRun: Long
        if (delayMatch != null) {
            val amount = delayMatch.groupValues[1].toLongOrNull() ?: return AutomationPlanningResult.Clarification("Combien de temps dois-je attendre ?")
            val multiplier = when { delayMatch.groupValues[2].startsWith("minute") -> 1L; delayMatch.groupValues[2].startsWith("heure") -> 60L; else -> 1_440L }
            val delayMinutes = amount * multiplier
            if (delayMinutes !in 1..525_600) return AutomationPlanningResult.Clarification("Le délai doit être compris entre une minute et un an. Combien de temps ?")
            trigger = AutomationTrigger(TriggerType.SCHEDULE, frequency = ScheduleFrequency.DELAY, delayMinutes = delayMinutes.toInt(), timeZone = clock.zone.id)
            nextRun = now + delayMinutes * 60_000L
        } else {
            val timeMatch = timePattern.find(normalized)
            if (timeMatch == null) return AutomationPlanningResult.Clarification("À quelle heure dois-je déclencher ce rappel ?")
            val hour = timeMatch.groupValues[1].toIntOrNull()
                ?: return AutomationPlanningResult.Clarification("Quelle heure exacte dois-je utiliser ?")
            val minute = timeMatch.groupValues.getOrNull(2)?.takeIf(String::isNotBlank)?.toIntOrNull() ?: 0
            if (hour !in 0..23 || minute !in 0..59) return AutomationPlanningResult.Clarification("Quelle heure exacte dois-je utiliser ?")
            val weekday = dayNames.entries.firstOrNull { Regex("\\b${it.key}\\b").containsMatchIn(normalized) }?.value
            val daily = listOf("tous les jours", "tous les matins", "tous les soirs", "chaque jour", "chaque matin", "chaque soir")
                .any(normalized::contains)
            if (weekday == null && !daily) return AutomationPlanningResult.Unsupported(
                "Je n’ai pas reconnu la fréquence. Précise un jour de la semaine ou indique « chaque jour »."
            )
            trigger = if (weekday != null) AutomationTrigger(
                type = TriggerType.SCHEDULE, frequency = ScheduleFrequency.WEEKLY, hour = hour, minute = minute,
                dayOfWeek = weekday, timeZone = clock.zone.id,
            ) else AutomationTrigger(
                type = TriggerType.SCHEDULE, frequency = ScheduleFrequency.DAILY, hour = hour, minute = minute,
                timeZone = clock.zone.id,
            )
            val localNow = java.time.LocalDateTime.now(clock)
            var nextDate = LocalDate.now(clock.zone)
            val targetDay = weekday ?: localNow.dayOfWeek.value
            var dayOffset = (targetDay - localNow.dayOfWeek.value + 7) % 7
            val targetToday = localNow.toLocalDate().atTime(hour, minute)
            if (dayOffset == 0 && !targetToday.isAfter(localNow)) dayOffset = if (weekday == null) 1 else 7
            nextDate = nextDate.plusDays(dayOffset.toLong())
            nextRun = nextDate.atTime(hour, minute).atZone(clock.zone).toInstant().toEpochMilli()
        }
        val name = reminder.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.FRENCH) else it.toString() }.take(120)
        val automation = Automation(
            id = UUID.randomUUID().toString(), userId = userId, name = name,
            status = AutomationStatus.DISABLED, trigger = trigger,
            actions = listOf(AutomationAction("notification.remind", mapOf("text" to reminder))),
            requiresConfirmation = false, createdAt = now, nextRun = nextRun,
        )
        val validation = AutomationValidator.validate(automation)
        if (validation != null) return AutomationPlanningResult.Unsupported("Le plan n’est pas valide : $validation")
        return AutomationPlanningResult.Ready(automation)
    }
}
