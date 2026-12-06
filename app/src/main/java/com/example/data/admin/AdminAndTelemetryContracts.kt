package com.example.data.admin

import com.example.data.storage.PreferenceStorage
import com.example.data.subscription.SubscriptionPlan
import com.example.data.subscription.SubscriptionStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Filtres de période disponibles sur le tableau de bord d'administration (lecture seule).
 */
enum class AdminPeriodFilter(val label: String) {
  TODAY("Aujourd'hui"),
  DAYS_7("7 jours"),
  DAYS_30("30 jours"),
  CUSTOM("Personnalisée")
}

data class CustomPeriodRange(
  val startDateText: String = "",
  val endDateText: String = ""
)

/**
 * Distinction explicite :
 * - Installations (identifiant technique anonyme local/serveur)
 * - Utilisateurs enregistrés (futurs comptes utilisateurs synchronisés)
 * - Utilisateurs actifs (activité synchronisée sur la période)
 * Les compteurs valent null tant que le service de synchronisation serveur n'est pas activé
 * afin de ne jamais afficher de chiffres inventés ou factices.
 */
data class GeneralStats(
  val installationsCount: Int? = null,
  val registeredUsersCount: Int? = null,
  val activeUsersCount: Int? = null,
  val newUsersCount: Int? = null,
  val activeTodayCount: Int? = null,
  val activeWeekCount: Int? = null,
  val activeMonthCount: Int? = null
)

data class SubscriptionStats(
  val proSubscribersCount: Int? = null,
  val proPlusSubscribersCount: Int? = null,
  val activeSubscriptionsCount: Int? = null,
  val expiredSubscriptionsCount: Int? = null,
  val cancelledSubscriptionsCount: Int? = null,
  val freeUsersCount: Int? = null
)

data class SubscriptionTrackingRow(
  val userId: String,
  val plan: SubscriptionPlan,
  val startDate: String,
  val expirationDate: String,
  val status: SubscriptionStatus
)

data class UsageEvolutionPoint(
  val periodLabel: String,
  val activeUsers: Int,
  val newRegistrations: Int,
  val freeUsers: Int,
  val proUsers: Int,
  val proPlusUsers: Int
)

data class AdminDashboardSnapshot(
  val isSyncServiceActive: Boolean,
  val syncStatusMessage: String,
  val localInstallUuid: String,
  val localInstallFirstSeen: String,
  val selectedPeriod: AdminPeriodFilter,
  val generalStats: GeneralStats,
  val subscriptionStats: SubscriptionStats,
  val trackingRows: List<SubscriptionTrackingRow>,
  val evolutionPoints: List<UsageEvolutionPoint>
)

/**
 * Contrat de synchronisation télémétrique anonyme :
 * - Ne collecte et ne transmet JAMAIS de données cliniques, patients, observations ou analyses.
 * - Utilise uniquement un identifiant d'installation aléatoire anonyme.
 */
interface TelemetrySyncRepository {
  val isSyncConfigured: Boolean
  fun getOrCreateAnonymousInstallUuid(): String
  fun getLocalInstallFirstSeen(): String
  suspend fun syncAuthenticatedHeartbeat(appVersion: String = "1.0.0"): Result<Unit> =
    Result.success(Unit)
  suspend fun fetchAdminDashboardSnapshot(
    period: AdminPeriodFilter,
    customRange: CustomPeriodRange? = null
  ): AdminDashboardSnapshot
}

class UnconnectedTelemetrySyncRepository(
  private val preferenceStorage: PreferenceStorage
) : TelemetrySyncRepository {

  companion object {
    const val KEY_INSTALL_UUID = "elvita_anonymous_install_uuid"
    const val KEY_INSTALL_FIRST_SEEN = "elvita_anonymous_install_first_seen"
    const val SYNC_PENDING_MESSAGE =
      "Les statistiques seront disponibles après l'activation du service de synchronisation."
  }

  override val isSyncConfigured: Boolean = false

  override fun getOrCreateAnonymousInstallUuid(): String {
    val existing = preferenceStorage.getString(KEY_INSTALL_UUID, null)
    if (!existing.isNullOrBlank()) return existing
    val generated = UUID.randomUUID().toString()
    preferenceStorage.putString(KEY_INSTALL_UUID, generated)
    if (preferenceStorage.getString(KEY_INSTALL_FIRST_SEEN, null).isNullOrBlank()) {
      val formatted = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date())
      preferenceStorage.putString(KEY_INSTALL_FIRST_SEEN, formatted)
    }
    return generated
  }

  override fun getLocalInstallFirstSeen(): String {
    getOrCreateAnonymousInstallUuid()
    return preferenceStorage.getString(KEY_INSTALL_FIRST_SEEN, "—") ?: "—"
  }

  override suspend fun syncAuthenticatedHeartbeat(appVersion: String): Result<Unit> =
    Result.success(Unit)

  override suspend fun fetchAdminDashboardSnapshot(
    period: AdminPeriodFilter,
    customRange: CustomPeriodRange?
  ): AdminDashboardSnapshot {
    val uuid = getOrCreateAnonymousInstallUuid()
    val firstSeen = getLocalInstallFirstSeen()
    return AdminDashboardSnapshot(
      isSyncServiceActive = false,
      syncStatusMessage = SYNC_PENDING_MESSAGE,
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

/**
 * Résultat d'authentification administrateur :
 * Aucun mot de passe ou code administrateur n'est jamais codé en dur dans l'application.
 */
sealed class AdminAuthVerificationResult {
  data class Authenticated(
    val sessionToken: String,
    val expiresAtMillis: Long
  ) : AdminAuthVerificationResult()

  data class InvalidCredentials(
    val remainingAttempts: Int
  ) : AdminAuthVerificationResult()

  data class LockedOut(
    val remainingSeconds: Long
  ) : AdminAuthVerificationResult()

  data class SetupRequired(
    val message: String
  ) : AdminAuthVerificationResult()

  data class SetupError(
    val message: String
  ) : AdminAuthVerificationResult()
}

/**
 * Contrat de vérification d'accès administrateur côté serveur.
 */
interface AdminAuthBackend {
  val isBackendConfigured: Boolean
  suspend fun verifyAccessCode(accessCode: String): BackendAuthOutcome
}

sealed class BackendAuthOutcome {
  data class Valid(val sessionToken: String) : BackendAuthOutcome()
  data object Invalid : BackendAuthOutcome()
  data object ServiceNotConfigured : BackendAuthOutcome()
}

/**
 * Par défaut, aucun code secret administrateur n'existe côté client et aucun backdoor n'est présent.
 * Lorsque le propriétaire raccordera son endpoint serveur sécurisé d'administration, cette implémentation
 * sera remplacée par l'appel HTTPS authentifié.
 */
class UnconfiguredAdminAuthBackend : AdminAuthBackend {
  override val isBackendConfigured: Boolean = false

  override suspend fun verifyAccessCode(accessCode: String): BackendAuthOutcome {
    return BackendAuthOutcome.ServiceNotConfigured
  }
}

/**
 * Utilitaire cryptographique local (PBKDF2 avec sel aléatoire 16 octets) pour l'initialisation unique
 * du code d'accès du propriétaire lorsque le serveur d'authentification n'est pas encore raccordé.
 * Le code en clair n'est jamais enregistré.
 */
private object LocalAdminPasswordHasher {
  private const val SALT_BYTES = 16
  private const val ITERATIONS = 100_000
  private const val KEY_LENGTH_BITS = 256

  fun generateSaltHex(): String {
    val bytes = ByteArray(SALT_BYTES)
    java.security.SecureRandom().nextBytes(bytes)
    return bytes.toHex()
  }

  fun deriveHashHex(accessCode: String, saltHex: String): String {
    val salt = hexToBytes(saltHex)
    val factory = try {
      javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    } catch (_: Exception) {
      javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
    }
    val spec = javax.crypto.spec.PBEKeySpec(accessCode.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
    return try {
      factory.generateSecret(spec).encoded.toHex()
    } finally {
      spec.clearPassword()
    }
  }

  fun verify(accessCode: String, saltHex: String, expectedHashHex: String): Boolean {
    val computed = hexToBytes(deriveHashHex(accessCode, saltHex))
    val expected = hexToBytes(expectedHashHex)
    return java.security.MessageDigest.isEqual(computed, expected)
  }

  private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

  private fun hexToBytes(hex: String): ByteArray {
    if (hex.length % 2 != 0) return ByteArray(0)
    return ByteArray(hex.length / 2) { idx ->
      hex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
    }
  }
}

/**
 * Garde d'accès administrateur sécurisée :
 * - Aucun code administrateur par défaut codé en dur.
 * - Priorité au serveur d'authentification lorsqu'il est raccordé ([AdminAuthBackend]).
 * - En attente du serveur, initialisation unique par le propriétaire avec hachage PBKDF2 salé
 *   (verrouillée automatiquement dès qu'un code est défini).
 * - Limitation persistée des tentatives infructueuses (verrouillage temporaire 5 min après 5 échecs).
 * - Expiration automatique de session (15 min) + déconnexion explicite.
 */
class SecureAdminAccessGuard(
  private val preferenceStorage: PreferenceStorage,
  private val backend: AdminAuthBackend,
  private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {

  companion object {
    const val MIN_CODE_LENGTH = 8
    const val MAX_FAILED_ATTEMPTS = 5
    const val LOCKOUT_DURATION_MS = 5 * 60 * 1000L // 5 minutes
    const val SESSION_DURATION_MS = 15 * 60 * 1000L // 15 minutes
    private const val KEY_FAILED_ATTEMPTS = "elvita_admin_failed_attempts"
    private const val KEY_LOCKOUT_UNTIL = "elvita_admin_lockout_until_ms"
    private const val KEY_OWNER_SALT = "elvita_admin_owner_salt_hex"
    private const val KEY_OWNER_HASH = "elvita_admin_owner_hash_hex"
  }

  private var activeSessionToken: String? = null
  private var sessionExpiresAtMillis: Long = 0L

  val isBackendAuthConfigured: Boolean
    get() = backend.isBackendConfigured

  fun hasConfiguredOwnerCredential(): Boolean {
    val salt = preferenceStorage.getString(KEY_OWNER_SALT, null)
    val hash = preferenceStorage.getString(KEY_OWNER_HASH, null)
    return !salt.isNullOrBlank() && !hash.isNullOrBlank()
  }

  fun requiresOwnerSetup(): Boolean = !isBackendAuthConfigured && !hasConfiguredOwnerCredential()

  fun getFailedAttempts(): Int =
    preferenceStorage.getString(KEY_FAILED_ATTEMPTS, "0")?.toIntOrNull() ?: 0

  fun getRemainingLockoutSeconds(): Long {
    val until = preferenceStorage.getString(KEY_LOCKOUT_UNTIL, "0")?.toLongOrNull() ?: 0L
    val diff = until - nowProvider()
    if (diff <= 0L) {
      if (until > 0L) {
        preferenceStorage.putString(KEY_LOCKOUT_UNTIL, "0")
        preferenceStorage.putString(KEY_FAILED_ATTEMPTS, "0")
      }
      return 0L
    }
    return (diff + 999L) / 1000L
  }

  fun isSessionAuthenticated(): Boolean {
    val token = activeSessionToken ?: return false
    if (token.isBlank()) return false
    if (nowProvider() >= sessionExpiresAtMillis) {
      terminateSession()
      return false
    }
    return true
  }

  fun terminateSession() {
    activeSessionToken = null
    sessionExpiresAtMillis = 0L
  }

  /**
   * Initialisation unique du code d'accès administrateur du propriétaire (verrouillée une fois définie).
   */
  fun claimInitialAccessCode(
    newCode: String,
    confirmCode: String
  ): AdminAuthVerificationResult {
    if (isBackendAuthConfigured || hasConfiguredOwnerCredential()) {
      return AdminAuthVerificationResult.SetupError(
        "Un code d'accès administrateur est déjà configuré. Utilisez la connexion sécurisée."
      )
    }
    val trimmed = newCode.trim()
    if (trimmed.length < MIN_CODE_LENGTH) {
      return AdminAuthVerificationResult.SetupError(
        "Le code d'accès doit contenir au moins $MIN_CODE_LENGTH caractères."
      )
    }
    if (trimmed != confirmCode.trim()) {
      return AdminAuthVerificationResult.SetupError(
        "La confirmation ne correspond pas au code saisi."
      )
    }

    val salt = LocalAdminPasswordHasher.generateSaltHex()
    val hash = LocalAdminPasswordHasher.deriveHashHex(trimmed, salt)
    preferenceStorage.putString(KEY_OWNER_SALT, salt)
    preferenceStorage.putString(KEY_OWNER_HASH, hash)
    preferenceStorage.putString(KEY_FAILED_ATTEMPTS, "0")
    preferenceStorage.putString(KEY_LOCKOUT_UNTIL, "0")

    val expiresAt = nowProvider() + SESSION_DURATION_MS
    val token = "owner-local-${UUID.randomUUID()}"
    activeSessionToken = token
    sessionExpiresAtMillis = expiresAt
    return AdminAuthVerificationResult.Authenticated(
      sessionToken = token,
      expiresAtMillis = expiresAt
    )
  }

  /**
   * Modification du code d'accès local (uniquement lorsque la session administrateur est authentifiée).
   */
  fun changeLocalAccessCode(
    currentCode: String,
    newCode: String,
    confirmCode: String
  ): AdminAuthVerificationResult {
    if (!isSessionAuthenticated() || isBackendAuthConfigured) {
      return AdminAuthVerificationResult.SetupError(
        "Session non autorisée ou gérée par le serveur."
      )
    }
    val salt = preferenceStorage.getString(KEY_OWNER_SALT, null)
    val hash = preferenceStorage.getString(KEY_OWNER_HASH, null)
    if (salt.isNullOrBlank() || hash.isNullOrBlank() ||
      !LocalAdminPasswordHasher.verify(currentCode.trim(), salt, hash)
    ) {
      return AdminAuthVerificationResult.SetupError("Le code actuel est incorrect.")
    }
    val trimmedNew = newCode.trim()
    if (trimmedNew.length < MIN_CODE_LENGTH) {
      return AdminAuthVerificationResult.SetupError(
        "Le nouveau code doit contenir au moins $MIN_CODE_LENGTH caractères."
      )
    }
    if (trimmedNew != confirmCode.trim()) {
      return AdminAuthVerificationResult.SetupError(
        "La confirmation du nouveau code ne correspond pas."
      )
    }

    val nextSalt = LocalAdminPasswordHasher.generateSaltHex()
    val nextHash = LocalAdminPasswordHasher.deriveHashHex(trimmedNew, nextSalt)
    preferenceStorage.putString(KEY_OWNER_SALT, nextSalt)
    preferenceStorage.putString(KEY_OWNER_HASH, nextHash)
    val expiresAt = nowProvider() + SESSION_DURATION_MS
    sessionExpiresAtMillis = expiresAt
    return AdminAuthVerificationResult.Authenticated(
      sessionToken = activeSessionToken ?: "owner-local-${UUID.randomUUID()}",
      expiresAtMillis = expiresAt
    )
  }

  suspend fun attemptLogin(accessCode: String): AdminAuthVerificationResult {
    val lockedSeconds = getRemainingLockoutSeconds()
    if (lockedSeconds > 0L) {
      terminateSession()
      return AdminAuthVerificationResult.LockedOut(lockedSeconds)
    }

    if (requiresOwnerSetup()) {
      terminateSession()
      return AdminAuthVerificationResult.SetupRequired(
        "Aucun code d'accès n'est encore défini. Veuillez configurer votre code propriétaire."
      )
    }

    if (accessCode.isBlank()) {
      return AdminAuthVerificationResult.InvalidCredentials(
        remainingAttempts = (MAX_FAILED_ATTEMPTS - getFailedAttempts()).coerceAtLeast(0)
      )
    }

    if (isBackendAuthConfigured) {
      return when (val outcome = backend.verifyAccessCode(accessCode)) {
        is BackendAuthOutcome.ServiceNotConfigured -> {
          terminateSession()
          AdminAuthVerificationResult.SetupRequired(
            "Service d'authentification serveur en attente de configuration."
          )
        }
        is BackendAuthOutcome.Valid -> openSession(outcome.sessionToken)
        is BackendAuthOutcome.Invalid -> recordFailedAttempt()
      }
    }

    val salt = preferenceStorage.getString(KEY_OWNER_SALT, null) ?: return AdminAuthVerificationResult.SetupRequired("Configuration requise.")
    val hash = preferenceStorage.getString(KEY_OWNER_HASH, null) ?: return AdminAuthVerificationResult.SetupRequired("Configuration requise.")
    return if (LocalAdminPasswordHasher.verify(accessCode.trim(), salt, hash)) {
      openSession("owner-local-${UUID.randomUUID()}")
    } else {
      recordFailedAttempt()
    }
  }

  private fun openSession(token: String): AdminAuthVerificationResult.Authenticated {
    preferenceStorage.putString(KEY_FAILED_ATTEMPTS, "0")
    preferenceStorage.putString(KEY_LOCKOUT_UNTIL, "0")
    val expiresAt = nowProvider() + SESSION_DURATION_MS
    activeSessionToken = token
    sessionExpiresAtMillis = expiresAt
    return AdminAuthVerificationResult.Authenticated(
      sessionToken = token,
      expiresAtMillis = expiresAt
    )
  }

  private fun recordFailedAttempt(): AdminAuthVerificationResult {
    terminateSession()
    val nextFails = getFailedAttempts() + 1
    return if (nextFails >= MAX_FAILED_ATTEMPTS) {
      val until = nowProvider() + LOCKOUT_DURATION_MS
      preferenceStorage.putString(KEY_FAILED_ATTEMPTS, nextFails.toString())
      preferenceStorage.putString(KEY_LOCKOUT_UNTIL, until.toString())
      AdminAuthVerificationResult.LockedOut(LOCKOUT_DURATION_MS / 1000L)
    } else {
      preferenceStorage.putString(KEY_FAILED_ATTEMPTS, nextFails.toString())
      AdminAuthVerificationResult.InvalidCredentials(
        remainingAttempts = MAX_FAILED_ATTEMPTS - nextFails
      )
    }
  }
}
