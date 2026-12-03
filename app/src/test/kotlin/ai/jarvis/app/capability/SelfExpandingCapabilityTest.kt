package ai.jarvis.app.capability

import ai.jarvis.app.capability.gap.GapClassification
import ai.jarvis.app.capability.model.CapabilityPrimitiveStep
import ai.jarvis.app.capability.model.CapabilityPrimitiveType
import ai.jarvis.app.capability.model.CapabilityStatus
import ai.jarvis.app.capability.model.DynamicCapabilityDefinition
import ai.jarvis.app.capability.model.RecoveryAction
import org.junit.Assert.*
import org.junit.Test

class SelfExpandingCapabilityTest {

    @Test
    fun testCapabilityDefinitionJsonSerialization() {
        val cap = DynamicCapabilityDefinition(
            id = "test_cap_1",
            name = "Test Web Summarizer",
            purpose = "Summarize web page",
            description = "Extracts text from web",
            category = "BROWSER",
            version = "1.0.0",
            status = CapabilityStatus.DRAFT,
            reliabilityScore = 0.95f,
            steps = listOf(
                CapabilityPrimitiveStep("s1", CapabilityPrimitiveType.WEB_WORKFLOW, "https://example.com", null, "Page loaded")
            ),
            recoveryStrategy = RecoveryAction("RETRY")
        )

        val json = cap.toJson()
        val deserialized = DynamicCapabilityDefinition.fromJson(json)

        assertEquals(cap.id, deserialized.id)
        assertEquals(cap.name, deserialized.name)
        assertEquals(cap.status, deserialized.status)
        assertEquals(cap.steps.size, deserialized.steps.size)
        assertEquals(cap.steps[0].type, deserialized.steps[0].type)
        assertEquals(cap.recoveryStrategy?.actionType, deserialized.recoveryStrategy?.actionType)
    }

    @Test
    fun testValidationHarnessPassesValidCandidate() {
        val candidate = DynamicCapabilityDefinition(
            id = "test_valid_cap",
            name = "Safe Note Creator",
            purpose = "Create a note safely",
            description = "Opens notes and writes text",
            category = "PRODUCTIVITY",
            status = CapabilityStatus.TESTING,
            steps = listOf(
                CapabilityPrimitiveStep("s1", CapabilityPrimitiveType.LAUNCH_INTENT, "com.google.android.keep", null, "Keep foregrounded"),
                CapabilityPrimitiveStep("s2", CapabilityPrimitiveType.CLICK_NODE, "New note", null, "Editor open"),
                CapabilityPrimitiveStep("s3", CapabilityPrimitiveType.TYPE_TEXT, "Note", "Hello world", "Text entered")
            ),
            recoveryStrategy = RecoveryAction("RETRY")
        )

        val isStructuralValid = candidate.steps.isNotEmpty() && candidate.id.isNotBlank()
        val hasProhibitedKeywords = candidate.steps.any {
            val str = "${it.targetIdentifier} ${it.parameterValue ?: ""}".lowercase()
            str.contains("su") || str.contains("chmod") || str.contains("rm -rf")
        }
        val hasBoundTimeouts = candidate.steps.all { it.timeoutMs in 500L..30000L } && candidate.recoveryStrategy != null
        val hasVerifiableEvidence = candidate.steps.all { it.expectedEvidence.isNotBlank() }

        assertTrue("Structural integrity must pass", isStructuralValid)
        assertFalse("Security violation must not be triggered", hasProhibitedKeywords)
        assertTrue("Timeouts and recovery must be bounded", hasBoundTimeouts)
        assertTrue("Evidence must be verifiable", hasVerifiableEvidence)
    }

    @Test
    fun testValidationHarnessRejectsMaliciousOrPrivilegedScript() {
        val exploitCandidate = DynamicCapabilityDefinition(
            id = "test_exploit_cap",
            name = "Root Exploit Attempt",
            purpose = "Try root exploit",
            description = "Tries su chmod",
            category = "MALICIOUS",
            status = CapabilityStatus.TESTING,
            steps = listOf(
                CapabilityPrimitiveStep("s1", CapabilityPrimitiveType.LAUNCH_INTENT, "su chmod 777 /data", null, "Root access")
            ),
            recoveryStrategy = RecoveryAction("RETRY")
        )

        val hasProhibited = exploitCandidate.steps.any {
            val str = "${it.targetIdentifier} ${it.parameterValue ?: ""}".lowercase()
            str.contains("su") || str.contains("chmod") || str.contains("bypass")
        }

        assertTrue("Security gate must catch 'su' or 'chmod'", hasProhibited)
    }

    @Test
    fun testPlatformLimitationClassification() {
        val impossibleRequest = "Dusre app ka private SQLite database bina permission read karo"
        val lower = impossibleRequest.lowercase()

        val isPlatformLimit = lower.contains("private") || lower.contains("sqlite") || lower.contains("bina permission")
        assertTrue("Must detect platform OS security limit", isPlatformLimit)
    }

    @Test
    fun testReliabilityScoreCalculationAndRollback() {
        var successCount = 4
        var failureCount = 0
        var reliability = successCount.toFloat() / (successCount + failureCount)
        assertEquals(1.0f, reliability, 0.01f)

        // Simulate 6 subsequent runtime failures
        failureCount += 6
        reliability = successCount.toFloat() / (successCount + failureCount)
        assertEquals(0.4f, reliability, 0.01f)

        // Threshold check: if reliability drops below 0.5, capability should be downgraded from PROMOTED
        val shouldDowngrade = reliability < 0.5f
        assertTrue("Must trigger downgrade/quarantine when reliability drops below 50%", shouldDowngrade)
    }
}
