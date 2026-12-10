package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Firestore repository backed by dedicated, owner-scoped collections:
 * 1. users
 * 2. lostItems
 * 3. foundItems
 * 4. matches
 * 5. notifications
 * 6. verification
 * 7. workflows (multi-agent coordinator audit log)
 */
class FindMateRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun usersCollection() = db.collection("users")
    private fun lostItemsCollection() = db.collection("lostItems")
    private fun foundItemsCollection() = db.collection("foundItems")
    private fun matchesCollection() = db.collection("matches")
    private fun notificationsCollection() = db.collection("notifications")
    private fun verificationCollection() = db.collection("verification")
    private fun workflowsCollection() = db.collection("workflows")

    private fun reportCollectionFor(type: ReportType) =
        if (type == ReportType.LOST) lostItemsCollection() else foundItemsCollection()

    private fun sortNewestReports(items: List<ItemReport>): List<ItemReport> =
        items.sortedWith(
            compareByDescending<ItemReport> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                .thenByDescending { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
                .thenByDescending { it.id }
        )

    fun observeLostItems(): Flow<List<ItemReport>> = flow {
        val uid = requireUserId()
        val path = "lostItems"
        emitAll(
            lostItemsCollection()
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    val items = snap.toObjects(
                        ItemReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    sortNewestReports(items)
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, uid, path)
                    throw error
                }
        )
    }

    fun observeFoundItems(): Flow<List<ItemReport>> = flow {
        val uid = requireUserId()
        val path = "foundItems"
        emitAll(
            foundItemsCollection()
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    val items = snap.toObjects(
                        ItemReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    sortNewestReports(items)
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, uid, path)
                    throw error
                }
        )
    }

    fun observeReports(): Flow<List<ItemReport>> =
        combine(observeLostItems(), observeFoundItems()) { lost, found ->
            sortNewestReports(lost + found)
        }

    fun observeMatches(): Flow<List<AiMatch>> = flow {
        val uid = requireUserId()
        val path = "matches"
        emitAll(
            matchesCollection()
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AiMatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<AiMatch> { it.matchScore }
                                .thenByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                        )
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, uid, path)
                    throw error
                }
        )
    }

    fun observeVerifications(): Flow<List<VerificationRecord>> = flow {
        val uid = requireUserId()
        val path = "verification"
        emitAll(
            verificationCollection()
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        VerificationRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, uid, path)
                    throw error
                }
        )
    }

    fun observeNotifications(): Flow<List<AppNotification>> = flow {
        val uid = requireUserId()
        val path = "notifications"
        emitAll(
            notificationsCollection()
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        AppNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<AppNotification> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                            .thenByDescending { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
                    )
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, uid, path)
                    throw error
                }
        )
    }

    fun observeWorkflowRuns(): Flow<List<AgentWorkflowRun>> = flow {
        val uid = requireUserId()
        val path = "workflows"
        emitAll(
            workflowsCollection()
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        AgentWorkflowRun::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<AgentWorkflowRun> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                            .thenByDescending { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
                    ).take(20)
                }
                .catch { error ->
                    logFlowErrorIfSignedIn(error, uid, path)
                    throw error
                }
        )
    }

    private fun logFlowErrorIfSignedIn(error: Throwable, uid: String, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
    }

    /**
     * Creates or refreshes the authenticated owner's private profile in the `users` collection.
     * Deliberately excludes private PII (email/phone/address) from Firestore documents.
     */
    suspend fun ensureUserProfile(displayName: String): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().ifBlank { "FindMate Member" }.take(80)
            val userRef = usersCollection().document(uid)
            docPath = userRef.path
            val existing = userRef.get().await()
            if (!existing.exists()) {
                userRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "role" to "MEMBER",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else if (existing.getString("displayName") != safeName) {
                userRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Explicitly retrieves stored lostItems and foundItems from Firestore for AI matching.
     */
    suspend fun fetchReportsForMatching(): Result<Pair<List<ItemReport>, List<ItemReport>>> {
        val path = "lostItems+foundItems"
        return try {
            val uid = requireUserId()
            val lostSnap = lostItemsCollection().whereEqualTo("userId", uid).get().await()
            val foundSnap = foundItemsCollection().whereEqualTo("userId", uid).get().await()
            val lost = sortNewestReports(
                lostSnap.toObjects(ItemReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
            val found = sortNewestReports(
                foundSnap.toObjects(ItemReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
            Result.success(lost to found)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    /**
     * Forces a fresh cloud sync from Firestore across all collections so users can refresh
     * and verify durable persistence at any time.
     */
    suspend fun refreshFromCloud(): Result<Int> {
        val path = "refresh"
        return try {
            val uid = requireUserId()
            val lost = lostItemsCollection().whereEqualTo("userId", uid).get(Source.SERVER).await()
            val found = foundItemsCollection().whereEqualTo("userId", uid).get(Source.SERVER).await()
            matchesCollection().whereEqualTo("userId", uid).get(Source.SERVER).await()
            verificationCollection().whereEqualTo("userId", uid).get(Source.SERVER).await()
            notificationsCollection().whereEqualTo("userId", uid).get(Source.SERVER).await()
            workflowsCollection().whereEqualTo("userId", uid).get(Source.SERVER).await()
            Result.success(lost.size() + found.size())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun seedInitialSampleDataIfEmpty(displayName: String = "FindMate Member"): Result<Boolean> {
        var path = "lostItems"
        return try {
            val uid = requireUserId()
            ensureUserProfile(displayName)

            val existingLost = lostItemsCollection().whereEqualTo("userId", uid).limit(1).get().await()
            val existingFound = foundItemsCollection().whereEqualTo("userId", uid).limit(1).get().await()
            if (!existingLost.isEmpty || !existingFound.isEmpty) {
                return Result.success(false)
            }

            // Deterministic per-user IDs ensure clean isolation across multi-user accounts
            val prefix = uid.take(16)
            val batch = db.batch()
            val lostBackpackRef = lostItemsCollection().document("${prefix}_lost_backpack")
            val foundBackpackRef = foundItemsCollection().document("${prefix}_found_backpack")
            val lostHeadphonesRef = lostItemsCollection().document("${prefix}_lost_headphones")
            val foundHeadphonesRef = foundItemsCollection().document("${prefix}_found_headphones")
            val lostWalletRef = lostItemsCollection().document("${prefix}_lost_wallet")
            val foundWalletRef = foundItemsCollection().document("${prefix}_found_wallet")
            val lostKeysRef = lostItemsCollection().document("${prefix}_lost_keys")

            batch.set(
                lostBackpackRef,
                reportMap(
                    uid = uid,
                    reportType = ReportType.LOST,
                    itemName = "Navy Commuter Laptop Backpack",
                    description = "Dark navy minimalist commuter backpack with matte silver zippers, padded 15-inch laptop sleeve, and a woven City Commuter luggage tag clipped near the top handle.",
                    category = "Bags",
                    location = "Blue Bottle Cafe, 3rd St",
                    dateTimeText = "Dec 9, 2026 • 2:15 PM",
                    imageKey = ImageStorageHelper.SAMPLE_BACKPACK,
                    detectedColor = "Dark Navy",
                    detectedBrandOrMarkings = "City Commuter tag",
                    visibleFeatures = listOf("Matte silver zippers", "Woven luggage tag", "15-inch padded sleeve"),
                    status = ReportStatus.MATCHED
                )
            )
            batch.set(
                foundBackpackRef,
                reportMap(
                    uid = uid,
                    reportType = ReportType.FOUND,
                    itemName = "Dark Blue Backpack with Silver Zippers",
                    description = "Left on a wooden bench by the window on 3rd Street. Contains a notebook and charger cables inside the front zip pocket, with a blue woven strap tag attached.",
                    category = "Bags",
                    location = "3rd St Coffee Shop Bench",
                    dateTimeText = "Dec 9, 2026 • 3:05 PM",
                    imageKey = ImageStorageHelper.SAMPLE_BACKPACK,
                    detectedColor = "Dark Blue",
                    visibleFeatures = listOf("Silver zippers", "Blue woven strap tag"),
                    status = ReportStatus.MATCHED
                )
            )
            batch.set(
                lostHeadphonesRef,
                reportMap(
                    uid = uid,
                    reportType = ReportType.LOST,
                    itemName = "Apex Wireless ANC Headphones",
                    description = "Matte black over-ear wireless noise-canceling headphones with subtle blue LED indicator and charcoal hard-shell fabric carrying case.",
                    category = "Electronics",
                    location = "Central Library, 2nd Floor Quiet Wing",
                    dateTimeText = "Dec 8, 2026 • 5:40 PM",
                    imageKey = ImageStorageHelper.SAMPLE_HEADPHONES,
                    detectedColor = "Matte Black",
                    detectedBrandOrMarkings = "Apex",
                    visibleFeatures = listOf("Over-ear wireless", "Blue status LED", "Charcoal fabric case"),
                    status = ReportStatus.MATCHED
                )
            )
            batch.set(
                foundHeadphonesRef,
                reportMap(
                    uid = uid,
                    reportType = ReportType.FOUND,
                    itemName = "Black Over-Ear Headphones + Charcoal Case",
                    description = "Turned into the 2nd floor reference desk near the oak study tables. Matte black wireless headphones with matching zippered fabric case.",
                    category = "Electronics",
                    location = "Central Library Reference Desk",
                    dateTimeText = "Dec 8, 2026 • 6:20 PM",
                    imageKey = ImageStorageHelper.SAMPLE_HEADPHONES,
                    detectedColor = "Matte Black",
                    visibleFeatures = listOf("Over-ear cups", "Zippered charcoal case"),
                    status = ReportStatus.MATCHED
                )
            )
            batch.set(
                lostWalletRef,
                reportMap(
                    uid = uid,
                    reportType = ReportType.LOST,
                    itemName = "Navy Leather Bifold Wallet",
                    description = "Slim dark navy full-grain leather bifold wallet with cream contrast stitching and transit card tucked in the quick-access slot.",
                    category = "Wallets & IDs",
                    location = "Civic Center Metro Concourse",
                    dateTimeText = "Dec 7, 2026 • 8:50 AM",
                    imageKey = ImageStorageHelper.SAMPLE_WALLET,
                    detectedColor = "Dark Navy",
                    visibleFeatures = listOf("Full-grain leather", "Cream contrast stitching"),
                    status = ReportStatus.RECOVERED
                )
            )
            batch.set(
                foundWalletRef,
                reportMap(
                    uid = uid,
                    reportType = ReportType.FOUND,
                    itemName = "Dark Blue Stitched Leather Wallet",
                    description = "Found near the north ticket kiosk. Slim dark navy leather wallet with light stitching.",
                    category = "Wallets & IDs",
                    location = "Civic Center Station Lost & Found",
                    dateTimeText = "Dec 7, 2026 • 9:15 AM",
                    imageKey = ImageStorageHelper.SAMPLE_WALLET,
                    detectedColor = "Dark Blue",
                    visibleFeatures = listOf("Leather bifold", "Light outer stitching"),
                    status = ReportStatus.RECOVERED
                )
            )
            batch.set(
                lostKeysRef,
                reportMap(
                    uid = uid,
                    reportType = ReportType.LOST,
                    itemName = "Car Key Fob & Lavender Tracker Tag",
                    description = "Key ring holding two silver Yale house keys, a black 3-button car key fob, and a soft lavender circular smart tracker tag.",
                    category = "Keys",
                    location = "Union Square Park North Bench",
                    dateTimeText = "Dec 9, 2026 • 11:30 AM",
                    imageKey = ImageStorageHelper.SAMPLE_KEYS,
                    detectedColor = "Black & Lavender",
                    detectedBrandOrMarkings = "Yale keys",
                    visibleFeatures = listOf("3-button car fob", "Circular lavender tracker tag", "Two silver house keys"),
                    status = ReportStatus.OPEN
                )
            )

            val matchBackpackRef = matchesCollection().document("${prefix}_match_backpack")
            val matchHeadphonesRef = matchesCollection().document("${prefix}_match_headphones")
            val matchWalletRef = matchesCollection().document("${prefix}_match_wallet")

            val backpackQuestions = listOf(
                "What exact text or symbol is printed on the woven blue tag clipped to the backpack?",
                "Which two items were stored inside the front vertical zippered pocket?",
                "What brand or screen size laptop sleeve is inside the main compartment?"
            )
            val backpackRubric = listOf(
                "City Commuter woven luggage tag",
                "Notebook and charger cables",
                "15-inch padded laptop sleeve"
            )

            batch.set(
                matchBackpackRef,
                matchMap(
                    uid = uid,
                    lostReportId = lostBackpackRef.id,
                    foundReportId = foundBackpackRef.id,
                    lostItemName = "Navy Commuter Laptop Backpack",
                    foundItemName = "Dark Blue Backpack with Silver Zippers",
                    lostImageKey = ImageStorageHelper.SAMPLE_BACKPACK,
                    foundImageKey = ImageStorageHelper.SAMPLE_BACKPACK,
                    lostLocation = "Blue Bottle Cafe, 3rd St",
                    foundLocation = "3rd St Coffee Shop Bench",
                    category = "Bags",
                    matchScore = 92,
                    matchExplanation = "Strong potential match: both reports describe a dark navy commuter backpack with matte silver zippers and a woven strap tag, reported within 50 minutes on 3rd Street. Ownership verification is required to confirm identity.",
                    matchedSignals = listOf("Navy minimalist silhouette", "Silver zippers & woven tag", "50 min & same street"),
                    differencesOrUncertainties = listOf(
                        "Found report does not confirm whether a 15-inch laptop sleeve is inside",
                        "Exact wording on the woven strap tag is not specified on the found report"
                    ),
                    verificationStatus = VerificationStatus.UNVERIFIED,
                    aiQuestions = backpackQuestions,
                    hiddenAnswerRubric = backpackRubric,
                    userAnswers = emptyList(),
                    aiVerificationNote = ""
                )
            )
            batch.set(
                verificationCollection().document(matchBackpackRef.id),
                verificationMap(
                    uid = uid,
                    matchId = matchBackpackRef.id,
                    lostReportId = lostBackpackRef.id,
                    foundReportId = foundBackpackRef.id,
                    status = VerificationStatus.UNVERIFIED,
                    aiQuestions = backpackQuestions,
                    hiddenAnswerRubric = backpackRubric,
                    userAnswers = emptyList(),
                    aiVerificationNote = ""
                )
            )

            val headphonesQuestions = listOf(
                "What brand name is embossed near the headband hinge and case zipper?",
                "What color is the small status LED light on the right earcup?",
                "What accessory cable is tucked inside the mesh pocket of the charcoal case?"
            )
            val headphonesAnswers = listOf(
                "Apex logo embossed near the hinge and on the case",
                "Subtle blue indicator light",
                "Short black USB-C charging cable"
            )
            val headphonesNote = "Ownership responses submitted and currently pending finder confirmation."

            batch.set(
                matchHeadphonesRef,
                matchMap(
                    uid = uid,
                    lostReportId = lostHeadphonesRef.id,
                    foundReportId = foundHeadphonesRef.id,
                    lostItemName = "Apex Wireless ANC Headphones",
                    foundItemName = "Black Over-Ear Headphones + Charcoal Case",
                    lostImageKey = ImageStorageHelper.SAMPLE_HEADPHONES,
                    foundImageKey = ImageStorageHelper.SAMPLE_HEADPHONES,
                    lostLocation = "Central Library, 2nd Floor Quiet Wing",
                    foundLocation = "Central Library Reference Desk",
                    category = "Electronics",
                    matchScore = 88,
                    matchExplanation = "Potential match: both records describe matte black over-ear wireless headphones paired with a charcoal fabric hard case at Central Library's 2nd floor within 40 minutes.",
                    matchedSignals = listOf("Matte black over-ear design", "Charcoal zippered case", "Central Library 2nd Floor"),
                    differencesOrUncertainties = listOf(
                        "Found report does not confirm the 'Apex' brand marking or blue status LED",
                        "Matte black over-ear headphones are a common style; verify hinge branding"
                    ),
                    verificationStatus = VerificationStatus.PENDING,
                    aiQuestions = headphonesQuestions,
                    userAnswers = headphonesAnswers,
                    aiVerificationNote = headphonesNote
                )
            )
            batch.set(
                verificationCollection().document(matchHeadphonesRef.id),
                verificationMap(
                    uid = uid,
                    matchId = matchHeadphonesRef.id,
                    lostReportId = lostHeadphonesRef.id,
                    foundReportId = foundHeadphonesRef.id,
                    status = VerificationStatus.PENDING,
                    aiQuestions = headphonesQuestions,
                    hiddenAnswerRubric = listOf("Apex branding", "Blue LED", "USB-C cable"),
                    userAnswers = headphonesAnswers,
                    aiVerificationNote = headphonesNote
                )
            )

            val walletQuestions = listOf(
                "Which transit card was placed in the quick-access slot?",
                "What color stitching runs along the outer edge of the wallet?",
                "What material and style is the wallet?"
            )
            val walletAnswers = listOf(
                "Clipper Metro Card",
                "Cream contrast thread",
                "Slim dark navy full-grain leather bifold"
            )
            val walletNote = "Ownership verified and wallet returned safely at Civic Center Lost & Found."

            batch.set(
                matchWalletRef,
                matchMap(
                    uid = uid,
                    lostReportId = lostWalletRef.id,
                    foundReportId = foundWalletRef.id,
                    lostItemName = "Navy Leather Bifold Wallet",
                    foundItemName = "Dark Blue Stitched Leather Wallet",
                    lostImageKey = ImageStorageHelper.SAMPLE_WALLET,
                    foundImageKey = ImageStorageHelper.SAMPLE_WALLET,
                    lostLocation = "Civic Center Metro Concourse",
                    foundLocation = "Civic Center Station Lost & Found",
                    category = "Wallets & IDs",
                    matchScore = 94,
                    matchExplanation = "Potential match based on dark navy leather material, light contrast stitching, and Civic Center station timing within 25 minutes.",
                    matchedSignals = listOf("Dark navy leather", "Cream contrast stitching", "Civic Center Station"),
                    differencesOrUncertainties = listOf(
                        "Found report does not list cards inside the quick-access slot",
                        "Verify exact transit card or ID details before assuming identity"
                    ),
                    verificationStatus = VerificationStatus.RECOVERED,
                    aiQuestions = walletQuestions,
                    userAnswers = walletAnswers,
                    aiVerificationNote = walletNote
                )
            )
            batch.set(
                verificationCollection().document(matchWalletRef.id),
                verificationMap(
                    uid = uid,
                    matchId = matchWalletRef.id,
                    lostReportId = lostWalletRef.id,
                    foundReportId = foundWalletRef.id,
                    status = VerificationStatus.RECOVERED,
                    aiQuestions = walletQuestions,
                    hiddenAnswerRubric = listOf("Transit card", "Cream contrast stitching", "Navy leather bifold"),
                    userAnswers = walletAnswers,
                    aiVerificationNote = walletNote
                )
            )

            batch.set(
                notificationsCollection().document("${prefix}_notif_match"),
                notificationMap(
                    uid = uid,
                    type = NotificationType.POTENTIAL_MATCH,
                    title = "92% AI Match Found for Your Backpack",
                    message = "FindMate AI matched your Navy Commuter Laptop Backpack with a found report on 3rd St. Complete ownership verification to claim it.",
                    relatedMatchId = matchBackpackRef.id,
                    readStatus = false
                )
            )
            batch.set(
                notificationsCollection().document("${prefix}_notif_verify"),
                notificationMap(
                    uid = uid,
                    type = NotificationType.VERIFICATION_UPDATE,
                    title = "Verification Pending — Apex Headphones",
                    message = "Your ownership answers for Apex Wireless ANC Headphones are under review by Central Library Reference Desk.",
                    relatedMatchId = matchHeadphonesRef.id,
                    readStatus = false
                )
            )
            batch.set(
                notificationsCollection().document("${prefix}_notif_recovery"),
                notificationMap(
                    uid = uid,
                    type = NotificationType.RECOVERY_STATUS,
                    title = "Item Recovered — Navy Leather Wallet",
                    message = "Confirmed recovered! Your Navy Leather Bifold Wallet handoff was completed at Civic Center Station.",
                    relatedMatchId = matchWalletRef.id,
                    readStatus = true
                )
            )

            batch.set(
                workflowsCollection().document("${prefix}_workflow_backpack"),
                workflowMap(
                    uid = uid,
                    triggerType = WorkflowTriggerType.NEW_REPORT,
                    triggerTitle = "Lost: Navy Commuter Laptop Backpack",
                    relatedReportId = lostBackpackRef.id,
                    relatedMatchId = matchBackpackRef.id,
                    overallStatus = WorkflowRunStatus.COMPLETED,
                    currentStage = "Recovery Status Update",
                    recoveryStatusSummary = "Matched (92%) — 3 ownership verification questions ready; awaiting claimant answers.",
                    steps = listOf(
                        AgentStepRecord(
                            stepId = "image_analysis",
                            stageName = "Image Analysis",
                            agentName = "Image Analysis Agent",
                            currentTask = "Extract category, colour, markings & visible features",
                            status = AgentStepStatus.COMPLETED.name,
                            resultSummary = "Category: Bags • Colour: Dark Navy • 3 visible features (silver zippers, woven strap tag, padded sleeve)."
                        ),
                        AgentStepRecord(
                            stepId = "search_reports",
                            stageName = "Search Existing Reports",
                            agentName = "Matching Agent",
                            currentTask = "Search opposite-type reports in foundItems collection",
                            status = AgentStepStatus.COMPLETED.name,
                            resultSummary = "Found 3 existing found reports (1 in Bags category)."
                        ),
                        AgentStepRecord(
                            stepId = "match_ranking",
                            stageName = "Match Ranking",
                            agentName = "Matching Agent",
                            currentTask = "Compare image traits, category, colour, location & time to rank top 3 matches",
                            status = AgentStepStatus.COMPLETED.name,
                            resultSummary = "Ranked 1 potential match (92% score on 3rd Street within 50 minutes)."
                        ),
                        AgentStepRecord(
                            stepId = "ownership_verification",
                            stageName = "Ownership Verification",
                            agentName = "Verification Agent",
                            currentTask = "Generate 3 distinctive ownership questions (sealing hidden answers)",
                            status = AgentStepStatus.COMPLETED.name,
                            resultSummary = "Generated 3 distinctive ownership questions (hidden reference answers sealed)."
                        ),
                        AgentStepRecord(
                            stepId = "notification_recovery",
                            stageName = "Notification & Recovery Status",
                            agentName = "Notification Agent",
                            currentTask = "Dispatch match notifications & record recovery status",
                            status = AgentStepStatus.COMPLETED.name,
                            resultSummary = "Dispatched 1 potential match alert to user inbox."
                        )
                    )
                )
            )

            path = "seed_batch"
            batch.commit().await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createReport(
        reportType: ReportType,
        itemName: String,
        description: String,
        category: String,
        location: String,
        dateTimeText: String,
        imageKey: String,
        detectedColor: String = "",
        detectedBrandOrMarkings: String = "",
        visibleFeatures: List<String> = emptyList()
    ): Result<ItemReport> {
        var docPath = if (reportType == ReportType.LOST) "lostItems" else "foundItems"
        return try {
            val uid = requireUserId()
            val cleanName = itemName.trim().take(120)
            val cleanDesc = description.trim().take(1000)
            val cleanLoc = location.trim().take(200)
            val cleanDateTime = dateTimeText.trim().take(80)
            val validCategory = if (category in ItemCategories.all) category else "Other"
            val cleanImage = imageKey.trim().take(500)
            val cleanColor = detectedColor.trim().take(60)
            val cleanBrand = detectedBrandOrMarkings.trim().take(80)
            val cleanFeatures = visibleFeatures.map { it.trim().take(60) }.filter { it.isNotEmpty() }.take(6)

            require(cleanName.isNotEmpty()) { "Item name is required." }
            require(cleanDesc.isNotEmpty()) { "Description is required." }
            require(cleanLoc.isNotEmpty()) { "Location is required." }
            require(cleanDateTime.isNotEmpty()) { "Date and time is required." }

            val docRef = reportCollectionFor(reportType).document()
            docPath = docRef.path

            val payload = reportMap(
                uid = uid,
                reportType = reportType,
                itemName = cleanName,
                description = cleanDesc,
                category = validCategory,
                location = cleanLoc,
                dateTimeText = cleanDateTime,
                imageKey = cleanImage,
                detectedColor = cleanColor,
                detectedBrandOrMarkings = cleanBrand,
                visibleFeatures = cleanFeatures,
                status = ReportStatus.OPEN
            )
            docRef.set(payload).await()

            Result.success(
                ItemReport(
                    id = docRef.id,
                    userId = uid,
                    reportType = reportType.name,
                    itemName = cleanName,
                    description = cleanDesc,
                    category = validCategory,
                    location = cleanLoc,
                    dateTimeText = cleanDateTime,
                    imageKey = cleanImage,
                    detectedColor = cleanColor,
                    detectedBrandOrMarkings = cleanBrand,
                    visibleFeatures = cleanFeatures,
                    status = ReportStatus.OPEN.name
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateReportVisualFeatures(
        reportId: String,
        reportType: ReportType,
        detectedColor: String,
        detectedBrandOrMarkings: String,
        visibleFeatures: List<String>
    ): Result<Unit> {
        var docPath = "${if (reportType == ReportType.LOST) "lostItems" else "foundItems"}/$reportId"
        return try {
            requireUserId()
            require(reportId.isNotBlank())
            val docRef = reportCollectionFor(reportType).document(reportId)
            docPath = docRef.path
            val updates = buildMap<String, Any> {
                val cleanColor = detectedColor.trim().take(60)
                val cleanBrand = detectedBrandOrMarkings.trim().take(80)
                val cleanFeatures = visibleFeatures.map { it.trim().take(60) }.filter { it.isNotEmpty() }.take(6)
                if (cleanColor.isNotBlank()) put("detectedColor", cleanColor)
                if (cleanBrand.isNotBlank()) put("detectedBrandOrMarkings", cleanBrand)
                if (cleanFeatures.isNotEmpty()) put("visibleFeatures", cleanFeatures)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (updates.size > 1) {
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertAiMatch(
        lostReport: ItemReport,
        foundReport: ItemReport,
        matchScore: Int,
        matchExplanation: String,
        matchedSignals: List<String>,
        differencesOrUncertainties: List<String> = emptyList(),
        existingMatchId: String? = null,
        createNotification: Boolean = true
    ): Result<String> {
        var docPath = "matches"
        return try {
            val uid = requireUserId()
            val boundedScore = matchScore.coerceIn(0, 100)
            val cleanExplanation = matchExplanation.trim().ifBlank {
                "Potential match based on category, visual characteristics, description, and nearby location/time."
            }.take(1200)
            val cleanSignals = matchedSignals.map { it.trim().take(120) }.filter { it.isNotEmpty() }.take(6)
            val cleanDifferences = differencesOrUncertainties
                .map { it.trim().take(160) }
                .filter { it.isNotEmpty() }
                .take(6)

            if (!existingMatchId.isNullOrBlank()) {
                val docRef = matchesCollection().document(existingMatchId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "matchScore" to boundedScore,
                        "matchExplanation" to cleanExplanation,
                        "matchedSignals" to cleanSignals,
                        "differencesOrUncertainties" to cleanDifferences,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(existingMatchId)
            }

            val docRef = matchesCollection().document()
            docPath = docRef.path
            val batch = db.batch()
            batch.set(
                docRef,
                matchMap(
                    uid = uid,
                    lostReportId = lostReport.id,
                    foundReportId = foundReport.id,
                    lostItemName = lostReport.itemName.take(120),
                    foundItemName = foundReport.itemName.take(120),
                    lostImageKey = lostReport.imageKey.take(500),
                    foundImageKey = foundReport.imageKey.take(500),
                    lostLocation = lostReport.location.take(200),
                    foundLocation = foundReport.location.take(200),
                    category = lostReport.category.take(60),
                    matchScore = boundedScore,
                    matchExplanation = cleanExplanation,
                    matchedSignals = cleanSignals,
                    differencesOrUncertainties = cleanDifferences,
                    verificationStatus = VerificationStatus.UNVERIFIED,
                    aiQuestions = emptyList(),
                    userAnswers = emptyList(),
                    aiVerificationNote = ""
                )
            )
            // Create companion document in dedicated `verification` collection atomically
            batch.set(
                verificationCollection().document(docRef.id),
                verificationMap(
                    uid = uid,
                    matchId = docRef.id,
                    lostReportId = lostReport.id,
                    foundReportId = foundReport.id,
                    status = VerificationStatus.UNVERIFIED,
                    aiQuestions = emptyList(),
                    hiddenAnswerRubric = emptyList(),
                    userAnswers = emptyList(),
                    aiVerificationNote = ""
                )
            )
            if (lostReport.parsedStatus == ReportStatus.OPEN) {
                batch.update(
                    lostItemsCollection().document(lostReport.id),
                    mapOf("status" to ReportStatus.MATCHED.name, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            if (foundReport.parsedStatus == ReportStatus.OPEN) {
                batch.update(
                    foundItemsCollection().document(foundReport.id),
                    mapOf("status" to ReportStatus.MATCHED.name, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            if (createNotification) {
                val notifRef = notificationsCollection().document()
                batch.set(
                    notifRef,
                    notificationMap(
                        uid = uid,
                        type = NotificationType.POTENTIAL_MATCH,
                        title = "${boundedScore}% AI Match Found: ${lostReport.itemName}".take(140),
                        message = "Matched with \"${foundReport.itemName}\" near ${foundReport.location}. Tap to view details and verify ownership.".take(600),
                        relatedMatchId = docRef.id,
                        readStatus = false
                    )
                )
            }
            batch.commit().await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveAiVerificationQuestions(
        match: AiMatch,
        questions: List<String>,
        hiddenAnswerRubric: List<String> = emptyList()
    ): Result<Unit> {
        var docPath = "verification/${match.id}"
        return try {
            val uid = requireUserId()
            require(match.id.isNotBlank()) { "Match ID is required." }
            val cleanQuestions = questions.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(5)
            val cleanRubric = hiddenAnswerRubric.map { it.trim().take(200) }.filter { it.isNotEmpty() }.take(5)

            val matchRef = matchesCollection().document(match.id)
            val verifRef = verificationCollection().document(match.id)
            val verifExists = verifRef.get().await().exists()

            val updates = buildMap<String, Any> {
                put("aiQuestions", cleanQuestions)
                if (cleanRubric.isNotEmpty()) {
                    put("hiddenAnswerRubric", cleanRubric)
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }

            val batch = db.batch()
            batch.update(matchRef, updates)
            if (verifExists) {
                batch.update(verifRef, updates)
            } else {
                batch.set(
                    verifRef,
                    verificationMap(
                        uid = uid,
                        matchId = match.id,
                        lostReportId = match.lostReportId,
                        foundReportId = match.foundReportId,
                        status = match.parsedVerificationStatus,
                        aiQuestions = cleanQuestions,
                        hiddenAnswerRubric = cleanRubric,
                        userAnswers = match.userAnswers,
                        aiVerificationNote = match.aiVerificationNote
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitVerificationAnswers(
        match: AiMatch,
        answers: List<String>,
        note: String
    ): Result<Unit> {
        var docPath = "verification/${match.id}"
        return try {
            val uid = requireUserId()
            require(match.id.isNotBlank()) { "Match ID is required." }
            val cleanAnswers = answers.map { it.trim().take(300) }.take(5)
            val cleanNote = note.trim().take(1000)

            val matchRef = matchesCollection().document(match.id)
            val verifRef = verificationCollection().document(match.id)
            val verifExists = verifRef.get().await().exists()
            val notifRef = notificationsCollection().document()

            val batch = db.batch()
            batch.update(
                matchRef,
                mapOf(
                    "userAnswers" to cleanAnswers,
                    "verificationStatus" to VerificationStatus.PENDING.name,
                    "aiVerificationNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (verifExists) {
                batch.update(
                    verifRef,
                    mapOf(
                        "userAnswers" to cleanAnswers,
                        "status" to VerificationStatus.PENDING.name,
                        "aiVerificationNote" to cleanNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    verifRef,
                    verificationMap(
                        uid = uid,
                        matchId = match.id,
                        lostReportId = match.lostReportId,
                        foundReportId = match.foundReportId,
                        status = VerificationStatus.PENDING,
                        aiQuestions = match.aiQuestions,
                        hiddenAnswerRubric = match.hiddenAnswerRubric,
                        userAnswers = cleanAnswers,
                        aiVerificationNote = cleanNote
                    )
                )
            }
            batch.set(
                notifRef,
                notificationMap(
                    uid = uid,
                    type = NotificationType.VERIFICATION_UPDATE,
                    title = "Verification Pending: ${match.lostItemName}".take(140),
                    message = "Your ownership answers have been submitted and are now pending verification review.".take(600),
                    relatedMatchId = match.id,
                    readStatus = false
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateVerificationStatus(
        match: AiMatch,
        newStatus: VerificationStatus,
        note: String,
        createNotification: Boolean = true
    ): Result<Unit> {
        var docPath = "verification/${match.id}"
        return try {
            val uid = requireUserId()
            require(match.id.isNotBlank()) { "Match ID is required." }
            val cleanNote = note.trim().take(1000)

            val matchRef = matchesCollection().document(match.id)
            val verifRef = verificationCollection().document(match.id)
            val verifExists = verifRef.get().await().exists()
            val batch = db.batch()

            batch.update(
                matchRef,
                mapOf(
                    "verificationStatus" to newStatus.name,
                    "aiVerificationNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (verifExists) {
                batch.update(
                    verifRef,
                    mapOf(
                        "status" to newStatus.name,
                        "aiVerificationNote" to cleanNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    verifRef,
                    verificationMap(
                        uid = uid,
                        matchId = match.id,
                        lostReportId = match.lostReportId,
                        foundReportId = match.foundReportId,
                        status = newStatus,
                        aiQuestions = match.aiQuestions,
                        hiddenAnswerRubric = match.hiddenAnswerRubric,
                        userAnswers = match.userAnswers,
                        aiVerificationNote = cleanNote
                    )
                )
            }

            if (newStatus == VerificationStatus.RECOVERED) {
                batch.update(
                    lostItemsCollection().document(match.lostReportId),
                    mapOf("status" to ReportStatus.RECOVERED.name, "updatedAt" to FieldValue.serverTimestamp())
                )
                batch.update(
                    foundItemsCollection().document(match.foundReportId),
                    mapOf("status" to ReportStatus.RECOVERED.name, "updatedAt" to FieldValue.serverTimestamp())
                )
                if (createNotification) {
                    val notifRef = notificationsCollection().document()
                    batch.set(
                        notifRef,
                        notificationMap(
                            uid = uid,
                            type = NotificationType.RECOVERY_STATUS,
                            title = "Recovered: ${match.lostItemName}".take(140),
                            message = "Great news! Ownership verified and \"${match.lostItemName}\" is now marked as successfully recovered.".take(600),
                            relatedMatchId = match.id,
                            readStatus = false
                        )
                    )
                }
            } else if (createNotification) {
                val notifRef = notificationsCollection().document()
                batch.set(
                    notifRef,
                    notificationMap(
                        uid = uid,
                        type = NotificationType.VERIFICATION_UPDATE,
                        title = "${newStatus.label}: ${match.lostItemName}".take(140),
                        message = cleanNote.ifBlank { "Verification status updated to ${newStatus.label}." }.take(600),
                        relatedMatchId = match.id,
                        readStatus = false
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createNotification(
        type: NotificationType,
        title: String,
        message: String,
        relatedMatchId: String
    ): Result<String> {
        var docPath = "notifications"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(140)
            val cleanMessage = message.trim().take(600)
            require(cleanTitle.isNotEmpty() && cleanMessage.isNotEmpty())
            val docRef = notificationsCollection().document()
            docPath = docRef.path
            docRef.set(
                notificationMap(
                    uid = uid,
                    type = type,
                    title = cleanTitle,
                    message = cleanMessage,
                    relatedMatchId = relatedMatchId.trim().take(128),
                    readStatus = false
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createWorkflowRun(
        triggerType: WorkflowTriggerType,
        triggerTitle: String,
        relatedReportId: String,
        relatedMatchId: String,
        overallStatus: WorkflowRunStatus,
        currentStage: String,
        recoveryStatusSummary: String,
        steps: List<AgentStepRecord>
    ): Result<String> {
        var docPath = "workflows"
        return try {
            val uid = requireUserId()
            val docRef = workflowsCollection().document()
            docPath = docRef.path
            docRef.set(
                workflowMap(
                    uid = uid,
                    triggerType = triggerType,
                    triggerTitle = triggerTitle.trim().ifBlank { triggerType.label }.take(160),
                    relatedReportId = relatedReportId.trim().take(128),
                    relatedMatchId = relatedMatchId.trim().take(128),
                    overallStatus = overallStatus,
                    currentStage = currentStage.trim().take(120),
                    recoveryStatusSummary = recoveryStatusSummary.trim().take(300),
                    steps = steps.take(8)
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateWorkflowRun(
        workflowId: String,
        overallStatus: WorkflowRunStatus,
        currentStage: String,
        recoveryStatusSummary: String,
        relatedMatchId: String,
        steps: List<AgentStepRecord>
    ): Result<Unit> {
        var docPath = "workflows/$workflowId"
        return try {
            requireUserId()
            require(workflowId.isNotBlank())
            val docRef = workflowsCollection().document(workflowId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "overallStatus" to overallStatus.name,
                    "currentStage" to currentStage.trim().take(120),
                    "recoveryStatusSummary" to recoveryStatusSummary.trim().take(300),
                    "relatedMatchId" to relatedMatchId.trim().take(128),
                    "steps" to steps.take(8).map { stepToMap(it) },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        var docPath = "notifications/$notificationId"
        return try {
            requireUserId()
            require(notificationId.isNotBlank())
            val docRef = notificationsCollection().document(notificationId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "readStatus" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(unreadIds: List<String>): Result<Unit> {
        val docPath = "notifications"
        return try {
            requireUserId()
            if (unreadIds.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            unreadIds.forEach { id ->
                batch.update(
                    notificationsCollection().document(id),
                    mapOf("readStatus" to true, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private fun reportMap(
        uid: String,
        reportType: ReportType,
        itemName: String,
        description: String,
        category: String,
        location: String,
        dateTimeText: String,
        imageKey: String,
        status: ReportStatus,
        detectedColor: String = "",
        detectedBrandOrMarkings: String = "",
        visibleFeatures: List<String> = emptyList()
    ): Map<String, Any> = buildMap {
        put("userId", uid)
        put("reportType", reportType.name)
        put("itemName", itemName)
        put("description", description)
        put("category", category)
        put("location", location)
        put("dateTimeText", dateTimeText)
        put("imageKey", imageKey)
        if (detectedColor.isNotBlank()) put("detectedColor", detectedColor)
        if (detectedBrandOrMarkings.isNotBlank()) put("detectedBrandOrMarkings", detectedBrandOrMarkings)
        if (visibleFeatures.isNotEmpty()) put("visibleFeatures", visibleFeatures)
        put("status", status.name)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    private fun matchMap(
        uid: String,
        lostReportId: String,
        foundReportId: String,
        lostItemName: String,
        foundItemName: String,
        lostImageKey: String,
        foundImageKey: String,
        lostLocation: String,
        foundLocation: String,
        category: String,
        matchScore: Int,
        matchExplanation: String,
        matchedSignals: List<String>,
        differencesOrUncertainties: List<String> = emptyList(),
        verificationStatus: VerificationStatus,
        aiQuestions: List<String>,
        hiddenAnswerRubric: List<String> = emptyList(),
        userAnswers: List<String>,
        aiVerificationNote: String
    ): Map<String, Any> = buildMap {
        put("userId", uid)
        put("lostReportId", lostReportId)
        put("foundReportId", foundReportId)
        put("lostItemName", lostItemName)
        put("foundItemName", foundItemName)
        put("lostImageKey", lostImageKey)
        put("foundImageKey", foundImageKey)
        put("lostLocation", lostLocation)
        put("foundLocation", foundLocation)
        put("category", category)
        put("matchScore", matchScore)
        put("matchExplanation", matchExplanation)
        put("matchedSignals", matchedSignals)
        if (differencesOrUncertainties.isNotEmpty()) {
            put("differencesOrUncertainties", differencesOrUncertainties)
        }
        put("verificationStatus", verificationStatus.name)
        put("aiQuestions", aiQuestions)
        if (hiddenAnswerRubric.isNotEmpty()) {
            put("hiddenAnswerRubric", hiddenAnswerRubric)
        }
        put("userAnswers", userAnswers)
        put("aiVerificationNote", aiVerificationNote)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    private fun verificationMap(
        uid: String,
        matchId: String,
        lostReportId: String,
        foundReportId: String,
        status: VerificationStatus,
        aiQuestions: List<String>,
        hiddenAnswerRubric: List<String>,
        userAnswers: List<String>,
        aiVerificationNote: String
    ): Map<String, Any> = buildMap {
        put("userId", uid)
        put("matchId", matchId)
        put("lostReportId", lostReportId)
        put("foundReportId", foundReportId)
        put("status", status.name)
        put("aiQuestions", aiQuestions)
        if (hiddenAnswerRubric.isNotEmpty()) {
            put("hiddenAnswerRubric", hiddenAnswerRubric)
        }
        put("userAnswers", userAnswers)
        put("aiVerificationNote", aiVerificationNote)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    private fun notificationMap(
        uid: String,
        type: NotificationType,
        title: String,
        message: String,
        relatedMatchId: String,
        readStatus: Boolean
    ): Map<String, Any> = mapOf(
        "userId" to uid,
        "notificationType" to type.name,
        "title" to title,
        "message" to message,
        "relatedMatchId" to relatedMatchId,
        "readStatus" to readStatus,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun stepToMap(step: AgentStepRecord): Map<String, Any> = mapOf(
        "stepId" to step.stepId.take(60),
        "stageName" to step.stageName.take(80),
        "agentName" to step.agentName.take(80),
        "currentTask" to step.currentTask.take(220),
        "status" to step.status,
        "resultSummary" to step.resultSummary.take(300),
        "errorMessage" to step.errorMessage.take(300)
    )

    private fun workflowMap(
        uid: String,
        triggerType: WorkflowTriggerType,
        triggerTitle: String,
        relatedReportId: String,
        relatedMatchId: String,
        overallStatus: WorkflowRunStatus,
        currentStage: String,
        recoveryStatusSummary: String,
        steps: List<AgentStepRecord>
    ): Map<String, Any> = mapOf(
        "userId" to uid,
        "triggerType" to triggerType.name,
        "triggerTitle" to triggerTitle,
        "relatedReportId" to relatedReportId,
        "relatedMatchId" to relatedMatchId,
        "overallStatus" to overallStatus.name,
        "currentStage" to currentStage,
        "recoveryStatusSummary" to recoveryStatusSummary,
        "steps" to steps.map { stepToMap(it) },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
