package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ReportType(val label: String) {
    LOST("Lost"),
    FOUND("Found");

    companion object {
        fun fromRaw(raw: String): ReportType =
            entries.firstOrNull { it.name == raw } ?: LOST
    }
}

enum class ReportStatus(val label: String) {
    OPEN("Open"),
    MATCHED("Matched"),
    RECOVERED("Recovered");

    companion object {
        fun fromRaw(raw: String): ReportStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class VerificationStatus(val label: String) {
    UNVERIFIED("Needs Verification"),
    PENDING("Pending Verification"),
    VERIFIED("Verified Owner"),
    RECOVERED("Recovered");

    companion object {
        fun fromRaw(raw: String): VerificationStatus =
            entries.firstOrNull { it.name == raw } ?: UNVERIFIED
    }
}

enum class NotificationType(val label: String) {
    POTENTIAL_MATCH("Potential Match"),
    VERIFICATION_UPDATE("Verification Update"),
    RECOVERY_STATUS("Recovery Status");

    companion object {
        fun fromRaw(raw: String): NotificationType =
            entries.firstOrNull { it.name == raw } ?: POTENTIAL_MATCH
    }
}

object ItemCategories {
    val all = listOf(
        "Electronics",
        "Bags",
        "Wallets & IDs",
        "Keys",
        "Accessories",
        "Documents",
        "Other"
    )
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val role: String = "MEMBER",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VerificationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val matchId: String = "",
    val lostReportId: String = "",
    val foundReportId: String = "",
    val status: String = VerificationStatus.UNVERIFIED.name,
    val aiQuestions: List<String> = emptyList(),
    val hiddenAnswerRubric: List<String> = emptyList(),
    val userAnswers: List<String> = emptyList(),
    val aiVerificationNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: VerificationStatus
        get() = VerificationStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class ItemReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val reportType: String = ReportType.LOST.name,
    val itemName: String = "",
    val description: String = "",
    val category: String = "Other",
    val location: String = "",
    val dateTimeText: String = "",
    val imageKey: String = "",
    val detectedColor: String = "",
    val detectedBrandOrMarkings: String = "",
    val visibleFeatures: List<String> = emptyList(),
    val status: String = ReportStatus.OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: ReportType get() = ReportType.fromRaw(reportType)
    val parsedStatus: ReportStatus get() = ReportStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class AiMatch(
    @DocumentId val id: String = "",
    val userId: String = "",
    val lostReportId: String = "",
    val foundReportId: String = "",
    val lostItemName: String = "",
    val foundItemName: String = "",
    val lostImageKey: String = "",
    val foundImageKey: String = "",
    val lostLocation: String = "",
    val foundLocation: String = "",
    val category: String = "Other",
    val matchScore: Int = 0,
    val matchExplanation: String = "",
    val matchedSignals: List<String> = emptyList(),
    val differencesOrUncertainties: List<String> = emptyList(),
    val verificationStatus: String = VerificationStatus.UNVERIFIED.name,
    val aiQuestions: List<String> = emptyList(),
    val hiddenAnswerRubric: List<String> = emptyList(),
    val userAnswers: List<String> = emptyList(),
    val aiVerificationNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedVerificationStatus: VerificationStatus
        get() = VerificationStatus.fromRaw(verificationStatus)
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val notificationType: String = NotificationType.POTENTIAL_MATCH.name,
    val title: String = "",
    val message: String = "",
    val relatedMatchId: String = "",
    val readStatus: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: NotificationType
        get() = NotificationType.fromRaw(notificationType)
}

enum class AgentStepStatus(val label: String) {
    PENDING("Pending"),
    RUNNING("Processing"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    SKIPPED("Skipped");

    companion object {
        fun fromRaw(raw: String): AgentStepStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class WorkflowRunStatus(val label: String) {
    RUNNING("In Progress"),
    COMPLETED("Completed"),
    PARTIAL_FAILURE("Completed with Warnings"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String): WorkflowRunStatus =
            entries.firstOrNull { it.name == raw } ?: RUNNING
    }
}

enum class WorkflowTriggerType(val label: String) {
    NEW_REPORT("New Report Submitted"),
    MATCH_SCAN("Manual Match Scan"),
    VERIFICATION("Ownership Verification"),
    RECOVERY_UPDATE("Recovery Status Update");

    companion object {
        fun fromRaw(raw: String): WorkflowTriggerType =
            entries.firstOrNull { it.name == raw } ?: NEW_REPORT
    }
}

@Keep
@IgnoreExtraProperties
data class AgentStepRecord(
    val stepId: String = "",
    val stageName: String = "",
    val agentName: String = "",
    val currentTask: String = "",
    val status: String = AgentStepStatus.PENDING.name,
    val resultSummary: String = "",
    val errorMessage: String = ""
) {
    val parsedStatus: AgentStepStatus get() = AgentStepStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class AgentWorkflowRun(
    @DocumentId val id: String = "",
    val userId: String = "",
    val triggerType: String = WorkflowTriggerType.NEW_REPORT.name,
    val triggerTitle: String = "",
    val relatedReportId: String = "",
    val relatedMatchId: String = "",
    val overallStatus: String = WorkflowRunStatus.RUNNING.name,
    val currentStage: String = "",
    val recoveryStatusSummary: String = "",
    val steps: List<AgentStepRecord> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedOverallStatus: WorkflowRunStatus get() = WorkflowRunStatus.fromRaw(overallStatus)
    val parsedTriggerType: WorkflowTriggerType get() = WorkflowTriggerType.fromRaw(triggerType)
}
