package com.ramia.core.domain

import org.junit.Assert.*
import org.junit.Test

class AutomationTest {
    private fun daily(actions: List<AutomationAction> = listOf(AutomationAction("notification.remind", mapOf("text" to "Publier sur TikTok")))) = Automation(
        id = "auto-1", userId = "user-1", name = "Rappel TikTok", status = AutomationStatus.ACTIVE,
        trigger = AutomationTrigger(TriggerType.SCHEDULE, frequency = ScheduleFrequency.DAILY, hour = 8, minute = 0),
        actions = actions, createdAt = 1L, nextRun = 2L,
    )

    @Test fun acceptsValidScheduledReminder() { assertNull(AutomationValidator.validate(daily())) }
    @Test fun rejectsUnknownTool() {
        assertTrue(AutomationValidator.validate(daily(listOf(AutomationAction("shell.exec"))))!!.contains("outil inconnu"))
    }
    @Test fun rejectsInvalidArgumentsAndUnsafeUrl() {
        assertNotNull(ToolRegistry.validate("notification.remind", mapOf("text" to "Rappel", "command" to "delete all")))
        assertNotNull(ToolRegistry.validate("web.read", mapOf("url" to "http://example.org")))
    }
    @Test fun highRiskToolRequiresUserConfirmationAtWorkflowLevel() {
        val action = AutomationAction("message.send", mapOf("recipient" to "A", "text" to "Salut"))
        assertTrue(ToolRegistry.find("message.send")!!.requiresConfirmation)
        assertTrue(AutomationValidator.validate(daily(listOf(action)))!!.contains("Envoi direct"))
        assertTrue(AutomationValidator.JSON_SCHEMA.contains("additionalProperties\":false"))
    }
}
