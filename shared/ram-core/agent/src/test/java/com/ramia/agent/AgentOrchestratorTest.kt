package com.ramia.agent

import com.ramia.core.domain.*
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentOrchestratorTest {
    private fun <T> runSuspend(block: suspend () -> T): T {
        val outcome = AtomicReference<Result<T>>()
        block.startCoroutine(object : Continuation<T> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(result: Result<T>) { outcome.set(result) }
        })
        return outcome.get().getOrThrow()
    }
    private val executor = object : ActionExecutor {
        override suspend fun supports(action: String) = action == "test.action"
        override suspend fun execute(step: AgentStep) = step.copy(status = StepStatus.SUCCEEDED, resultMessage = "verified")
    }
    @Test fun sensitiveActionStopsUntilConfirmed() {
        val plan = AgentPlan("send", RiskLevel.HIGH, listOf(AgentStep("test.action", requiresConfirmation = true)))
        val result = runSuspend { AgentOrchestrator(listOf(executor)).run(plan, confirmed = false) }
        assertEquals(StepStatus.AWAITING_CONFIRMATION, result.steps.single().status)
    }
    @Test fun unsupportedActionIsRedirectedAndNeverSuccessful() {
        val plan = AgentPlan("unknown", RiskLevel.LOW, listOf(AgentStep("missing.action")))
        val result = runSuspend { AgentOrchestrator(emptyList()).run(plan, confirmed = true) }
        assertEquals(StepStatus.REDIRECTED, result.steps.single().status)
    }
    @Test fun executorOutcomeIsPreserved() {
        val plan = AgentPlan("known", RiskLevel.LOW, listOf(AgentStep("test.action")))
        val result = runSuspend { AgentOrchestrator(listOf(executor)).run(plan, confirmed = true) }
        assertEquals(StepStatus.SUCCEEDED, result.steps.single().status)
        assertEquals("verified", result.steps.single().resultMessage)
    }
}

class LocalIntentPlannerTest {
    @Test fun wifiRequestPlansGuidedAndroidSettings() {
        val plan=LocalIntentPlanner.plan("RAM, active le Wi-Fi")!!
        assertEquals("phone.settings.open_wifi",plan.steps.single().action)
        assertEquals(RiskLevel.LOW,plan.risk)
    }
    @Test fun callAlwaysRequiresExplicitConfirmation() {
        val plan=LocalIntentPlanner.plan("appelle le +229 01 96 12 34 56")!!
        assertEquals(RiskLevel.HIGH,plan.risk)
        assertEquals(true,plan.steps.single().requiresConfirmation)
    }
    @Test fun unknownRequestIsNotGuessed() {
        assertEquals(null,LocalIntentPlanner.plan("ouvre quelque chose"))
    }
}

class LocalAutomationPlannerTest {
    private val planner = LocalAutomationPlanner("user-1", java.time.Clock.fixed(java.time.Instant.parse("2026-10-06T10:00:00Z"), java.time.ZoneId.of("Africa/Porto-Novo")))
    @Test fun recurringReminderProducesDisabledPreview() {
        val result = planner.plan("Chaque lundi à 8h, rappelle-moi de publier sur TikTok.") as AutomationPlanningResult.Ready
        assertEquals(AutomationStatus.DISABLED, result.automation.status)
        assertEquals(ScheduleFrequency.WEEKLY, result.automation.trigger.frequency)
        assertEquals(1, result.automation.trigger.dayOfWeek)
        assertEquals("publier sur TikTok", result.automation.actions.single().arguments["text"])
    }
    @Test fun missingTimeAsksOnlyOneClarifyingQuestion() {
        val result = planner.plan("Chaque lundi, rappelle-moi de publier sur TikTok.")
        assertEquals("À quelle heure dois-je déclencher ce rappel ?", (result as AutomationPlanningResult.Clarification).question)
    }
    @Test fun conversationAndImmediateActionStayDistinct() {
        assertEquals(RequestKind.CONVERSATION, AutomationIntentExtractor.extract("Explique-moi l’IA.").kind)
        assertEquals(RequestKind.IMMEDIATE_ACTION, AutomationIntentExtractor.extract("Ouvre TikTok.").kind)
    }
    @Test fun doesNotInventSupportForMultiStepWebMission() {
        val result = planner.plan("Tous les matins à 8h, cherche les actualités IA et résume-les.")
        assertTrue(result is AutomationPlanningResult.Unsupported)
    }
}
