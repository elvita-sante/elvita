package com.example.data.admin

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.storage.PreferenceStorage
import com.example.data.subscription.SubscriptionPlan
import com.example.data.subscription.SubscriptionStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class TelemetryInstallRecord(
  @DocumentId val id: String = "",
  val userId: String = "",
  val installUuid: String = "",
  val platform: String = "ANDROID",
  val plan: String = "FREE",
  val subscriptionStatus: String = "ACTIVE",
  val firstSeenDay: String = "",
  val lastActiveDay: String = "",
  val appVersion: String = "1.0.0",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Implémentation Firebase Firestore réelle de la synchronisation télémétrique anonyme :
 * - Utilise exclusivement l'instance nommée R.string.firestore_database_id.
 * - Aucune donnée clinique, dossier patient, observation ou analyse biologique n'est jamais envoyée.
 * - Toutes les lectures/écritures exigent un utilisateur authentifié via Google Sign-In.
 */
class FirebaseTelemetrySyncRepository(
  private val preferenceStorage: PreferenceStorage,
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth
) : TelemetrySyncRepository {

  constructor(context: Context, preferenceStorage: PreferenceStorage) : this(
    preferenceStorage = preferenceStorage,
    db = FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    ),
    auth = Firebase.auth
  )

  companion object {
    private const val COLLECTION_TELEMETRY = "telemetry_installs"
    private const val ADMIN_QUERY_LIMIT = 1000L
  }

  override val isSyncConfigured: Boolean = true

  override fun getOrCreateAnonymousInstallUuid(): String {
    val existing = preferenceStorage.getString(UnconnectedTelemetrySyncRepository.KEY_INSTALL_UUID, null)
    if (!existing.isNullOrBlank()) return existing
    val generated = UUID.randomUUID().toString()
    preferenceStorage.putString(UnconnectedTelemetrySyncRepository.KEY_INSTALL_UUID, generated)
    if (preferenceStorage.getString(UnconnectedTelemetrySyncRepository.KEY_INSTALL_FIRST_SEEN, null).isNullOrBlank()) {
      val formatted = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date())
      preferenceStorage.putString(UnconnectedTelemetrySyncRepository.KEY_INSTALL_FIRST_SEEN, formatted)
    }
    return generated
  }

  override fun getLocalInstallFirstSeen(): String {
    getOrCreateAnonymousInstallUuid()
    return preferenceStorage.getString(UnconnectedTelemetrySyncRepository.KEY_INSTALL_FIRST_SEEN, "—") ?: "—"
  }

  override suspend fun syncAuthenticatedHeartbeat(appVersion: String): Result<Unit> {
    val uid = auth.currentUser?.uid
      ?: return Result.failure(IllegalStateException("Utilisateur Google non connecté."))
    val docPath = "$COLLECTION_TELEMETRY/$uid"
    return try {
      val installUuid = getOrCreateAnonymousInstallUuid()
      val todayIso = currentIsoDay()
      val safeVersion = appVersion.trim().ifEmpty { "1.0.0" }.take(24)
      val docRef = db.collection(COLLECTION_TELEMETRY).document(uid)
      val existingSnapshot = docRef.get().await()

      if (!existingSnapshot.exists()) {
        val createPayload = mapOf(
          "userId" to uid,
          "installUuid" to installUuid,
          "platform" to "ANDROID",
          "plan" to "FREE",
          "subscriptionStatus" to "ACTIVE",
          "firstSeenDay" to todayIso,
          "lastActiveDay" to todayIso,
          "appVersion" to safeVersion,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(createPayload).await()
      } else {
        val updatePayload = mapOf(
          "platform" to "ANDROID",
          "lastActiveDay" to todayIso,
          "appVersion" to safeVersion,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.update(updatePayload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  fun observeAdminTelemetryRecords(): Flow<List<TelemetryInstallRecord>> = flow {
    val user = auth.currentUser
    if (user == null || user.uid.isBlank()) {
      throw IllegalStateException("Connexion Google administrateur requise.")
    }
    emitAll(
      db.collection(COLLECTION_TELEMETRY)
        .limit(ADMIN_QUERY_LIMIT)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            TelemetryInstallRecord::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
          )
        }
    )
  }

  override suspend fun fetchAdminDashboardSnapshot(
    period: AdminPeriodFilter,
    customRange: CustomPeriodRange?
  ): AdminDashboardSnapshot {
    val uuid = getOrCreateAnonymousInstallUuid()
    val firstSeen = getLocalInstallFirstSeen()
    val currentUser = auth.currentUser

    if (currentUser == null || currentUser.uid.isBlank()) {
      return AdminDashboardSnapshot(
        isSyncServiceActive = false,
        syncStatusMessage = "Connectez votre compte Google administrateur ci-dessous pour activer la synchronisation Firebase en temps réel.",
        localInstallUuid = uuid,
        localInstallFirstSeen = firstSeen,
        selectedPeriod = period,
        generalStats = GeneralStats(),
        subscriptionStats = SubscriptionStats(),
        trackingRows = emptyList(),
        evolutionPoints = emptyList()
      )
    }

    return try {
      // S'assurer que l'appareil courant est également enregistré
      syncAuthenticatedHeartbeat()

      val querySnapshot = db.collection(COLLECTION_TELEMETRY)
        .limit(ADMIN_QUERY_LIMIT)
        .get()
        .await()

      val records = querySnapshot.toObjects(
        TelemetryInstallRecord::class.java,
        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
      )

      buildSnapshotFromRecords(
        records = records,
        uuid = uuid,
        firstSeen = firstSeen,
        period = period,
        customRange = customRange
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: FirebaseFirestoreException) {
      handleFirestoreError(e, OperationType.LIST, COLLECTION_TELEMETRY)
      val message = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        "Synchronisation protégée : connectez le compte Google administrateur autorisé (${currentUser.email ?: "non vérifié"})."
      } else {
        "Synchronisation Firebase temporairement indisponible : ${e.localizedMessage ?: "erreur réseau"}."
      }
      AdminDashboardSnapshot(
        isSyncServiceActive = false,
        syncStatusMessage = message,
        localInstallUuid = uuid,
        localInstallFirstSeen = firstSeen,
        selectedPeriod = period,
        generalStats = GeneralStats(),
        subscriptionStats = SubscriptionStats(),
        trackingRows = emptyList(),
        evolutionPoints = emptyList()
      )
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, COLLECTION_TELEMETRY)
      AdminDashboardSnapshot(
        isSyncServiceActive = false,
        syncStatusMessage = "Synchronisation Firebase hors ligne : ${e.localizedMessage ?: "vérifiez la connexion"}",
        localInstallUuid = uuid,
        localInstallFirstSeen = firstSeen,
        selectedPeriod = period,
        generalStats = GeneralStats(),
        subscriptionStats = SubscriptionStats(),
        trackingRows = emptyList(),
        evolutionPoints = emptyList()
      )
    }
  }

  private fun buildSnapshotFromRecords(
    records: List<TelemetryInstallRecord>,
    uuid: String,
    firstSeen: String,
    period: AdminPeriodFilter,
    customRange: CustomPeriodRange?
  ): AdminDashboardSnapshot {
    val todayIso = currentIsoDay()
    val weekStartIso = shiftIsoDay(-6)
    val monthStartIso = shiftIsoDay(-29)

    val (rangeStart, rangeEnd) = resolvePeriodBounds(period, customRange, todayIso)

    val uniqueInstallCount = records.mapNotNull { it.installUuid.takeIf(String::isNotBlank) }.toSet().size
    val activeToday = records.count { it.lastActiveDay == todayIso }
    val activeWeek = records.count { it.lastActiveDay in weekStartIso..todayIso }
    val activeMonth = records.count { it.lastActiveDay in monthStartIso..todayIso }

    val activeInPeriod = records.count { it.lastActiveDay in rangeStart..rangeEnd }
    val newInPeriod = records.count { it.firstSeenDay in rangeStart..rangeEnd }

    val proCount = records.count { it.plan == "PRO" }
    val proPlusCount = records.count { it.plan == "PRO_PLUS" }
    val freeCount = records.count { it.plan == "FREE" }
    val activeSubs = records.count { it.plan != "FREE" && it.subscriptionStatus == "ACTIVE" }
    val expiredSubs = records.count { it.subscriptionStatus == "EXPIRED" }
    val cancelledSubs = records.count { it.subscriptionStatus == "CANCELLED" }

    val rows = records
      .filter { it.lastActiveDay in rangeStart..rangeEnd || it.firstSeenDay in rangeStart..rangeEnd }
      .sortedByDescending { it.lastActiveDay }
      .take(50)
      .map { rec ->
        val planEnum = when (rec.plan) {
          "PRO" -> SubscriptionPlan.PRO
          "PRO_PLUS" -> SubscriptionPlan.PRO_PLUS
          else -> SubscriptionPlan.GRATUIT
        }
        val statusEnum = when (rec.subscriptionStatus) {
          "EXPIRED" -> SubscriptionStatus.EXPIRE
          "CANCELLED" -> SubscriptionStatus.ANNULE
          else -> SubscriptionStatus.ACTIF
        }
        SubscriptionTrackingRow(
          userId = rec.userId.take(8).ifEmpty { rec.id.take(8) },
          plan = planEnum,
          startDate = formatFrenchShortDay(rec.firstSeenDay),
          expirationDate = if (planEnum == SubscriptionPlan.GRATUIT) "—" else "Serveur",
          status = statusEnum
        )
      }

    val groupedDays = records
      .map { it.lastActiveDay }
      .filter { it in rangeStart..rangeEnd }
      .distinct()
      .sorted()
      .takeLast(7)

    val evolutionPoints = groupedDays.map { day ->
      val dayRecords = records.filter { it.lastActiveDay == day }
      UsageEvolutionPoint(
        periodLabel = formatFrenchShortDay(day),
        activeUsers = dayRecords.size,
        newRegistrations = records.count { it.firstSeenDay == day },
        freeUsers = dayRecords.count { it.plan == "FREE" },
        proUsers = dayRecords.count { it.plan == "PRO" },
        proPlusUsers = dayRecords.count { it.plan == "PRO_PLUS" }
      )
    }

    return AdminDashboardSnapshot(
      isSyncServiceActive = true,
      syncStatusMessage = "Synchronisation Firebase active — ${records.size} enregistrement(s) anonymes synchronisés.",
      localInstallUuid = uuid,
      localInstallFirstSeen = firstSeen,
      selectedPeriod = period,
      generalStats = GeneralStats(
        installationsCount = uniqueInstallCount,
        registeredUsersCount = records.size,
        activeUsersCount = activeInPeriod,
        newUsersCount = newInPeriod,
        activeTodayCount = activeToday,
        activeWeekCount = activeWeek,
        activeMonthCount = activeMonth
      ),
      subscriptionStats = SubscriptionStats(
        proSubscribersCount = proCount,
        proPlusSubscribersCount = proPlusCount,
        activeSubscriptionsCount = activeSubs,
        expiredSubscriptionsCount = expiredSubs,
        cancelledSubscriptionsCount = cancelledSubs,
        freeUsersCount = freeCount
      ),
      trackingRows = rows,
      evolutionPoints = evolutionPoints
    )
  }

  private fun resolvePeriodBounds(
    period: AdminPeriodFilter,
    customRange: CustomPeriodRange?,
    todayIso: String
  ): Pair<String, String> = when (period) {
    AdminPeriodFilter.TODAY -> todayIso to todayIso
    AdminPeriodFilter.DAYS_7 -> shiftIsoDay(-6) to todayIso
    AdminPeriodFilter.DAYS_30 -> shiftIsoDay(-29) to todayIso
    AdminPeriodFilter.CUSTOM -> {
      val start = parseFrenchOrIsoDay(customRange?.startDateText) ?: shiftIsoDay(-29)
      val end = parseFrenchOrIsoDay(customRange?.endDateText) ?: todayIso
      if (start <= end) start to end else end to start
    }
  }

  private fun parseFrenchOrIsoDay(input: String?): String? {
    val trimmed = input?.trim().orEmpty()
    if (trimmed.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) return trimmed
    if (trimmed.matches(Regex("^\\d{2}/\\d{2}/\\d{4}$"))) {
      val parts = trimmed.split("/")
      return "${parts[2]}-${parts[1]}-${parts[0]}"
    }
    return null
  }

  private fun formatFrenchShortDay(isoDay: String): String {
    if (!isoDay.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) return isoDay.ifEmpty { "—" }
    val parts = isoDay.split("-")
    return "${parts[2]}/${parts[1]}"
  }

  private fun currentIsoDay(): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

  private fun shiftIsoDay(daysOffset: Int): String {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, daysOffset)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
  }
}
