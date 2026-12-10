package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.agents.AgentWorkflowCoordinator
import com.example.agents.ImageAnalysisAgent
import com.example.agents.MatchingAgent
import com.example.agents.NotificationAgent
import com.example.agents.VerificationAgent
import com.example.data.AgentWorkflowRun
import com.example.data.AiMatch
import com.example.data.AppNotification
import com.example.data.FindMateAiService
import com.example.data.FindMateRepository
import com.example.data.ImageStorageHelper
import com.example.data.ItemReport
import com.example.data.ItemVisionAnalysis
import com.example.data.ReportType
import com.example.data.VerificationRecord
import com.example.data.VerificationStatus
import com.example.data.WorkflowTriggerType
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val VM_TAG = "FindMateViewModel"

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface VisionUiState {
    data object Idle : VisionUiState
    data object Analyzing : VisionUiState
    data class Success(val analysis: ItemVisionAnalysis) : VisionUiState
    data class Error(val message: String) : VisionUiState
}

data class FindMateDashboardData(
    val reports: List<ItemReport> = emptyList(),
    val matches: List<AiMatch> = emptyList(),
    val verifications: List<VerificationRecord> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val workflowRuns: List<AgentWorkflowRun> = emptyList()
) {
    val totalLost: Int get() = reports.count { it.parsedType == ReportType.LOST }
    val totalFound: Int get() = reports.count { it.parsedType == ReportType.FOUND }
    val successfulMatches: Int get() = matches.count {
        it.parsedVerificationStatus == VerificationStatus.VERIFIED ||
            it.parsedVerificationStatus == VerificationStatus.RECOVERED ||
            it.matchScore >= 80
    }
    val unreadNotifications: Int get() = notifications.count { !it.readStatus }
    val pendingVerifications: Int get() = matches.count {
        it.parsedVerificationStatus == VerificationStatus.PENDING
    }
}

data class OperationFeedback(
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
)

class FindMateViewModel(
    private val appContext: Context,
    private val repository: FindMateRepository,
    private val userDisplayName: String = "FindMate Member",
    private val aiService: FindMateAiService = FindMateAiService()
) : ViewModel() {

    private val imageAnalysisAgent = ImageAnalysisAgent(appContext, aiService)
    private val matchingAgent = MatchingAgent(appContext, aiService, repository)
    private val verificationAgent = VerificationAgent(aiService, repository)
    private val notificationAgent = NotificationAgent(repository)

    private val coordinator = AgentWorkflowCoordinator(
        imageAnalysisAgent = imageAnalysisAgent,
        matchingAgent = matchingAgent,
        verificationAgent = verificationAgent,
        notificationAgent = notificationAgent,
        repository = repository
    )

    val activeWorkflowRun: StateFlow<AgentWorkflowRun?> = coordinator.activeRun

    private val _feedback = MutableStateFlow(OperationFeedback())
    val feedback: StateFlow<OperationFeedback> = _feedback.asStateFlow()

    private val _visionState = MutableStateFlow<VisionUiState>(VisionUiState.Idle)
    val visionState: StateFlow<VisionUiState> = _visionState.asStateFlow()

    private val _aiMatchError = MutableStateFlow<String?>(null)
    val aiMatchError: StateFlow<String?> = _aiMatchError.asStateFlow()

    private val _aiVerificationError = MutableStateFlow<String?>(null)
    val aiVerificationError: StateFlow<String?> = _aiVerificationError.asStateFlow()

    private val _aiActionBusyMatchId = MutableStateFlow<String?>(null)
    val aiActionBusyMatchId: StateFlow<String?> = _aiActionBusyMatchId.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val dashboardState: StateFlow<DataUiState<FindMateDashboardData>> =
        combine(
            repository.observeReports(),
            repository.observeMatches(),
            repository.observeVerifications(),
            repository.observeNotifications(),
            repository.observeWorkflowRuns()
        ) { reports, matches, verifications, notifications, workflowRuns ->
            val verificationByMatchId = verifications.associateBy { it.matchId }
            val syncedMatches = matches.map { match ->
                val record = verificationByMatchId[match.id]
                if (record != null) {
                    match.copy(
                        verificationStatus = record.status.ifBlank { match.verificationStatus },
                        aiQuestions = record.aiQuestions.ifEmpty { match.aiQuestions },
                        hiddenAnswerRubric = record.hiddenAnswerRubric.ifEmpty { match.hiddenAnswerRubric },
                        userAnswers = record.userAnswers.ifEmpty { match.userAnswers },
                        aiVerificationNote = record.aiVerificationNote.ifBlank { match.aiVerificationNote }
                    )
                } else {
                    match
                }
            }
            DataUiState.Success(
                FindMateDashboardData(
                    reports = reports,
                    matches = syncedMatches,
                    verifications = verifications,
                    notifications = notifications,
                    workflowRuns = workflowRuns
                )
            ) as DataUiState<FindMateDashboardData>
        }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(DataUiState.Error(rootError.message ?: "Failed to sync FindMate data."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataUiState.Loading
            )

    init {
        viewModelScope.launch {
            repository.seedInitialSampleDataIfEmpty(userDisplayName)
        }
    }

    /**
     * Forces a fresh server read across all Firestore collections to confirm latest synced state.
     */
    fun refreshWorkspace() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                val res = repository.refreshFromCloud()
                res.onSuccess { totalReports ->
                    _feedback.update {
                        it.copy(snackbarMessage = "Synced $totalReports saved reports from Firestore.")
                    }
                }.onFailure { err ->
                    _feedback.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Unable to refresh from Firestore.")
                    }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun clearSnackbar() {
        _feedback.update { it.copy(snackbarMessage = null, errorMessage = null) }
    }

    fun clearVisionState() {
        _visionState.value = VisionUiState.Idle
    }

    fun dismissMatchError() {
        _aiMatchError.value = null
    }

    fun dismissVerificationError() {
        _aiVerificationError.value = null
    }

    private fun geminiUnavailableFallbackMessage(error: Throwable, feature: String): String {
        val raw = error.localizedMessage.orEmpty().lowercase()
        val reason = when {
            error is TimeoutCancellationException -> "the AI service timed out"
            "network" in raw || "unable to resolve" in raw || "offline" in raw || "connect" in raw ->
                "there is no active internet connection"
            "quota" in raw || "429" in raw || "rate" in raw ->
                "the AI service is temporarily busy"
            "503" in raw || "unavailable" in raw || "overloaded" in raw ->
                "Gemini is temporarily overloaded"
            else -> "the Gemini service could not be reached"
        }
        return when (feature) {
            "vision" ->
                "Image Analysis Agent could not reach Gemini ($reason). Fallback mode: enter the item category, colour, brand, and description manually below, or tap Retry."
            "matching" ->
                "Matching Agent could not reach Gemini ($reason). Your reports are safely saved—review recent reports manually or tap Retry when Gemini is available."
            else ->
                "Verification Agent could not reach Gemini ($reason). Please tap Retry in a moment."
        }
    }

    /**
     * Delegates draft photo inspection to ImageAnalysisAgent before report submission.
     */
    fun analyzeUploadedPhoto(photoUri: Uri, reportType: ReportType) {
        viewModelScope.launch {
            _visionState.value = VisionUiState.Analyzing
            val result = imageAnalysisAgent.analyzeDraftPhoto(photoUri, reportType)
            result.onSuccess { analysis ->
                _visionState.value = VisionUiState.Success(analysis)
            }.onFailure { err ->
                if (err is CancellationException && err !is TimeoutCancellationException) throw err
                val msg = if (err is IllegalStateException && err.message?.contains("Unable to read") == true) {
                    err.message!!
                } else {
                    geminiUnavailableFallbackMessage(err, "vision")
                }
                _visionState.value = VisionUiState.Error(msg)
            }
        }
    }

    /**
     * Saves a new report and launches the sequential AgentWorkflowCoordinator:
     * New report submitted -> Image analysis -> Search existing reports
     * -> Match ranking -> Ownership verification -> Notification & Recovery status update.
     */
    fun submitReport(
        reportType: ReportType,
        itemName: String,
        description: String,
        category: String,
        location: String,
        dateTimeText: String,
        pickedPhotoUri: Uri?,
        detectedColor: String = "",
        detectedBrandOrMarkings: String = "",
        visibleFeatures: List<String> = emptyList(),
        onSubmitted: (newReportId: String) -> Unit
    ) {
        viewModelScope.launch {
            _feedback.update {
                it.copy(
                    isBusy = true,
                    busyMessage = "Saving ${reportType.label.lowercase()} report & starting agent workflow...",
                    errorMessage = null
                )
            }
            _aiMatchError.value = null
            _aiVerificationError.value = null
            try {
                val imageKey = if (pickedPhotoUri != null) {
                    ImageStorageHelper.persistPickedPhoto(appContext, pickedPhotoUri)
                        ?: ImageStorageHelper.defaultSampleKeyForCategory(category)
                } else {
                    ImageStorageHelper.defaultSampleKeyForCategory(category)
                }

                val createResult = repository.createReport(
                    reportType = reportType,
                    itemName = itemName,
                    description = description,
                    category = category,
                    location = location,
                    dateTimeText = dateTimeText,
                    imageKey = imageKey,
                    detectedColor = detectedColor,
                    detectedBrandOrMarkings = detectedBrandOrMarkings,
                    visibleFeatures = visibleFeatures
                )

                val createdReport = createResult.getOrElse { err ->
                    _feedback.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = null,
                            errorMessage = err.localizedMessage ?: "Failed to save report."
                        )
                    }
                    return@launch
                }

                _visionState.value = VisionUiState.Idle

                val currentData = (dashboardState.value as? DataUiState.Success)?.data
                val summary = coordinator.executeNewReportWorkflow(
                    createdReport = createdReport,
                    hasUserUploadedPhoto = pickedPhotoUri != null,
                    existingReports = currentData?.reports.orEmpty(),
                    existingMatches = currentData?.matches.orEmpty(),
                    onBusyMessage = { msg ->
                        _feedback.update { it.copy(busyMessage = msg) }
                    }
                )

                if (summary.matchingError != null) {
                    _aiMatchError.value = summary.matchingError
                }
                if (summary.verificationError != null) {
                    _aiVerificationError.value = summary.verificationError
                }

                _feedback.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = summary.userMessage
                    )
                }
                onSubmitted(createdReport.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Unexpected error while submitting report", e)
                _feedback.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        errorMessage = e.localizedMessage ?: "Could not submit report."
                    )
                }
            }
        }
    }

    /**
     * Runs the Coordinator's workspace match scan workflow across all reports.
     */
    fun runAiMatchScan() {
        val currentData = (dashboardState.value as? DataUiState.Success)?.data ?: return
        val lostReports = currentData.reports.filter { it.parsedType == ReportType.LOST }
        val foundReports = currentData.reports.filter { it.parsedType == ReportType.FOUND }
        if (lostReports.isEmpty() || foundReports.isEmpty()) {
            _feedback.update {
                it.copy(snackbarMessage = "Add at least one lost and one found item to run the agent workflow.")
            }
            return
        }

        viewModelScope.launch {
            _feedback.update {
                it.copy(
                    isBusy = true,
                    busyMessage = "Workflow Coordinator: launching Matching, Verification & Notification agents...",
                    errorMessage = null
                )
            }
            _aiMatchError.value = null
            try {
                val freshReports = repository.fetchReportsForMatching()
                    .map { (lost, found) -> lost + found }
                    .getOrElse { currentData.reports }
                val reportsForScan = freshReports.ifEmpty { currentData.reports }

                val summary = coordinator.executeMatchScanWorkflow(
                    allReports = reportsForScan,
                    existingMatches = currentData.matches,
                    onBusyMessage = { msg ->
                        _feedback.update { it.copy(busyMessage = msg) }
                    }
                )
                if (summary.matchingError != null) {
                    _aiMatchError.value = summary.matchingError
                    _feedback.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = null,
                            errorMessage = summary.matchingError
                        )
                    }
                } else {
                    _feedback.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = null,
                            snackbarMessage = summary.userMessage
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Match scan workflow failed", e)
                val msg = geminiUnavailableFallbackMessage(e, "matching")
                _aiMatchError.value = msg
                _feedback.update { it.copy(isBusy = false, busyMessage = null, errorMessage = msg) }
            }
        }
    }

    /**
     * Retries a failed or partial-failure workflow run directly from the Agent Activity panel.
     */
    fun retryWorkflowRun(run: AgentWorkflowRun) {
        val currentData = (dashboardState.value as? DataUiState.Success)?.data ?: return
        when (run.parsedTriggerType) {
            WorkflowTriggerType.NEW_REPORT -> {
                val report = currentData.reports.firstOrNull { it.id == run.relatedReportId }
                if (report != null) {
                    viewModelScope.launch {
                        _feedback.update {
                            it.copy(
                                isBusy = true,
                                busyMessage = "Retrying agent workflow for \"${report.itemName}\"...",
                                errorMessage = null
                            )
                        }
                        val summary = coordinator.executeNewReportWorkflow(
                            createdReport = report,
                            hasUserUploadedPhoto = report.imageKey.startsWith("file://") || report.imageKey.startsWith("/"),
                            existingReports = currentData.reports,
                            existingMatches = currentData.matches,
                            onBusyMessage = { msg -> _feedback.update { it.copy(busyMessage = msg) } }
                        )
                        _feedback.update {
                            it.copy(isBusy = false, busyMessage = null, snackbarMessage = summary.userMessage)
                        }
                    }
                } else {
                    runAiMatchScan()
                }
            }
            WorkflowTriggerType.MATCH_SCAN -> runAiMatchScan()
            WorkflowTriggerType.VERIFICATION -> {
                val match = currentData.matches.firstOrNull { it.id == run.relatedMatchId }
                if (match != null) {
                    if (match.parsedVerificationStatus == VerificationStatus.PENDING) {
                        runAiVerificationReview(match)
                    } else {
                        generateQuestionsForMatch(match)
                    }
                } else {
                    runAiMatchScan()
                }
            }
            WorkflowTriggerType.RECOVERY_UPDATE -> {
                val match = currentData.matches.firstOrNull { it.id == run.relatedMatchId }
                if (match != null && match.parsedVerificationStatus != VerificationStatus.RECOVERED) {
                    markMatchRecovered(match)
                }
            }
        }
    }

    fun generateQuestionsForMatch(match: AiMatch) {
        if (_aiActionBusyMatchId.value != null) return
        val currentData = (dashboardState.value as? DataUiState.Success)?.data
        val lostReport = currentData?.reports?.firstOrNull { it.id == match.lostReportId }
        val foundReport = currentData?.reports?.firstOrNull { it.id == match.foundReportId }

        viewModelScope.launch {
            _aiActionBusyMatchId.value = match.id
            _aiVerificationError.value = null
            try {
                val summary = coordinator.executeQuestionGenerationWorkflow(
                    match = match,
                    lostReport = lostReport,
                    foundReport = foundReport
                )
                if (summary.verificationError != null) {
                    _aiVerificationError.value = summary.verificationError
                    _feedback.update { it.copy(errorMessage = summary.verificationError) }
                } else {
                    _feedback.update { it.copy(snackbarMessage = summary.userMessage) }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _aiActionBusyMatchId.value = null
            }
        }
    }

    fun submitOwnershipAnswers(match: AiMatch, answers: List<String>) {
        if (answers.any { it.isBlank() }) {
            _feedback.update { it.copy(errorMessage = "Please answer all ownership questions before submitting.") }
            return
        }
        viewModelScope.launch {
            _aiActionBusyMatchId.value = match.id
            _aiVerificationError.value = null
            try {
                val res = repository.submitVerificationAnswers(
                    match = match,
                    answers = answers,
                    note = "Answers submitted and queued for Verification Agent review (hidden answers remain sealed)."
                )
                res.onSuccess {
                    _feedback.update {
                        it.copy(snackbarMessage = "Verification answers submitted — status is now Pending Verification.")
                    }
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Could not submit answers."
                    _aiVerificationError.value = msg
                    _feedback.update { it.copy(errorMessage = msg) }
                }
            } finally {
                _aiActionBusyMatchId.value = null
            }
        }
    }

    fun runAiVerificationReview(match: AiMatch) {
        if (_aiActionBusyMatchId.value != null) return
        val currentData = (dashboardState.value as? DataUiState.Success)?.data
        val foundReport = currentData?.reports?.firstOrNull { it.id == match.foundReportId }

        viewModelScope.launch {
            _aiActionBusyMatchId.value = match.id
            _aiVerificationError.value = null
            try {
                val summary = coordinator.executeVerificationReviewWorkflow(
                    match = match,
                    foundReport = foundReport
                )
                if (summary.verificationError != null) {
                    _aiVerificationError.value = summary.verificationError
                    _feedback.update { it.copy(errorMessage = summary.verificationError) }
                } else {
                    _feedback.update { it.copy(snackbarMessage = summary.userMessage) }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _aiActionBusyMatchId.value = null
            }
        }
    }

    fun markMatchRecovered(match: AiMatch) {
        viewModelScope.launch {
            _aiActionBusyMatchId.value = match.id
            try {
                val summary = coordinator.executeRecoveryStatusWorkflow(match)
                if (summary.verificationError != null) {
                    _feedback.update { it.copy(errorMessage = summary.verificationError) }
                } else {
                    _feedback.update { it.copy(snackbarMessage = summary.userMessage) }
                }
            } finally {
                _aiActionBusyMatchId.value = null
            }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun markAllNotificationsRead() {
        val currentData = (dashboardState.value as? DataUiState.Success)?.data ?: return
        val unreadIds = currentData.notifications.filter { !it.readStatus }.map { it.id }
        if (unreadIds.isEmpty()) return
        viewModelScope.launch {
            repository.markAllNotificationsRead(unreadIds)
            _feedback.update { it.copy(snackbarMessage = "All notifications marked as read.") }
        }
    }
}
