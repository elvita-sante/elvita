package com.example.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.admin.AdminAuthBackend
import com.example.data.admin.AdminAuthVerificationResult
import com.example.data.admin.AdminDashboardSnapshot
import com.example.data.admin.AdminPeriodFilter
import com.example.data.admin.CustomPeriodRange
import com.example.data.admin.SecureAdminAccessGuard
import com.example.data.admin.TelemetrySyncRepository
import com.example.data.admin.UnconfiguredAdminAuthBackend
import com.example.data.admin.UnconnectedTelemetrySyncRepository
import com.example.data.storage.InMemoryPreferenceStorage
import com.example.data.storage.PreferenceStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Détecteur pur de séquence d'appuis rapides consécutifs sur le logo EL VITA (5 appuis).
 * Réinitialise automatiquement le compteur si l'intervalle dépasse [windowMillis].
 */
class LogoTapSequenceDetector(
  private val requiredTaps: Int = 5,
  private val windowMillis: Long = 2500L
) {
  private val timestamps = ArrayList<Long>(requiredTaps)

  fun registerTap(nowMillis: Long = System.currentTimeMillis()): Boolean {
    if (timestamps.isNotEmpty() && nowMillis - timestamps.last() > windowMillis) {
      timestamps.clear()
    }
    timestamps.add(nowMillis)
    if (timestamps.size >= requiredTaps) {
      timestamps.clear()
      return true
    }
    return false
  }

  fun currentTapCount(): Int = timestamps.size

  fun reset() {
    timestamps.clear()
  }
}

data class AdminUiState(
  val isAuthenticated: Boolean = false,
  val isBackendAuthConfigured: Boolean = false,
  val requiresOwnerSetup: Boolean = true,
  val isAuthenticating: Boolean = false,
  val loginErrorMessage: String? = null,
  val lockoutRemainingSeconds: Long = 0L,
  val passwordChangeMessage: String? = null,
  val passwordChangeIsError: Boolean = false,
  val isTelemetryRepoConfigured: Boolean = false,
  val googleUserEmail: String? = null,
  val googleAuthError: String? = null,
  val selectedPeriod: AdminPeriodFilter = AdminPeriodFilter.DAYS_7,
  val customRange: CustomPeriodRange = CustomPeriodRange(),
  val snapshot: AdminDashboardSnapshot? = null
)

class AdminViewModel(
  preferenceStorage: PreferenceStorage = InMemoryPreferenceStorage(),
  authBackend: AdminAuthBackend = UnconfiguredAdminAuthBackend(),
  private val telemetryRepository: TelemetrySyncRepository = UnconnectedTelemetrySyncRepository(preferenceStorage)
) : ViewModel() {

  private val accessGuard = SecureAdminAccessGuard(
    preferenceStorage = preferenceStorage,
    backend = authBackend
  )

  private val _uiState = MutableStateFlow(
    AdminUiState(
      isAuthenticated = accessGuard.isSessionAuthenticated(),
      isBackendAuthConfigured = accessGuard.isBackendAuthConfigured,
      requiresOwnerSetup = accessGuard.requiresOwnerSetup(),
      lockoutRemainingSeconds = accessGuard.getRemainingLockoutSeconds(),
      isTelemetryRepoConfigured = telemetryRepository.isSyncConfigured
    )
  )
  val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

  init {
    telemetryRepository.getOrCreateAnonymousInstallUuid()
  }

  fun onGoogleAuthStateChanged(email: String?) {
    _uiState.value = _uiState.value.copy(
      googleUserEmail = email,
      googleAuthError = null
    )
    if (!email.isNullOrBlank()) {
      syncCurrentUserHeartbeat()
    }
    if (accessGuard.isSessionAuthenticated()) {
      loadDashboardSnapshot()
    }
  }

  fun setGoogleAuthError(message: String?) {
    _uiState.value = _uiState.value.copy(googleAuthError = message)
  }

  fun syncCurrentUserHeartbeat() {
    viewModelScope.launch {
      telemetryRepository.syncAuthenticatedHeartbeat()
      if (accessGuard.isSessionAuthenticated()) {
        loadDashboardSnapshot()
      }
    }
  }

  fun refreshAuthAndSyncStatus() {
    val authOk = accessGuard.isSessionAuthenticated()
    _uiState.value = _uiState.value.copy(
      isAuthenticated = authOk,
      isBackendAuthConfigured = accessGuard.isBackendAuthConfigured,
      requiresOwnerSetup = accessGuard.requiresOwnerSetup(),
      lockoutRemainingSeconds = accessGuard.getRemainingLockoutSeconds(),
      isTelemetryRepoConfigured = telemetryRepository.isSyncConfigured,
      loginErrorMessage = null
    )
    if (authOk) {
      loadDashboardSnapshot()
    }
  }

  fun claimOwnerAccessCode(
    newCode: String,
    confirmCode: String,
    onAuthenticated: () -> Unit
  ) {
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isAuthenticating = true, loginErrorMessage = null)
      when (val result = accessGuard.claimInitialAccessCode(newCode, confirmCode)) {
        is AdminAuthVerificationResult.Authenticated -> {
          _uiState.value = _uiState.value.copy(
            isAuthenticated = true,
            requiresOwnerSetup = false,
            isAuthenticating = false,
            loginErrorMessage = null,
            lockoutRemainingSeconds = 0L
          )
          loadDashboardSnapshot()
          onAuthenticated()
        }
        is AdminAuthVerificationResult.SetupError -> {
          _uiState.value = _uiState.value.copy(
            isAuthenticated = false,
            isAuthenticating = false,
            loginErrorMessage = result.message
          )
        }
        else -> {
          _uiState.value = _uiState.value.copy(isAuthenticating = false)
        }
      }
    }
  }

  fun submitAdminAccessCode(accessCode: String, onAuthenticated: () -> Unit) {
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isAuthenticating = true, loginErrorMessage = null)
      when (val result = accessGuard.attemptLogin(accessCode)) {
        is AdminAuthVerificationResult.Authenticated -> {
          _uiState.value = _uiState.value.copy(
            isAuthenticated = true,
            requiresOwnerSetup = false,
            isAuthenticating = false,
            loginErrorMessage = null,
            lockoutRemainingSeconds = 0L
          )
          loadDashboardSnapshot()
          onAuthenticated()
        }
        is AdminAuthVerificationResult.InvalidCredentials -> {
          _uiState.value = _uiState.value.copy(
            isAuthenticated = false,
            isAuthenticating = false,
            loginErrorMessage = "Code d'accès invalide. Tentatives restantes : ${result.remainingAttempts}."
          )
        }
        is AdminAuthVerificationResult.LockedOut -> {
          _uiState.value = _uiState.value.copy(
            isAuthenticated = false,
            isAuthenticating = false,
            lockoutRemainingSeconds = result.remainingSeconds,
            loginErrorMessage = "Accès temporairement verrouillé par sécurité. Réessayez dans ${result.remainingSeconds} s."
          )
        }
        is AdminAuthVerificationResult.SetupRequired -> {
          _uiState.value = _uiState.value.copy(
            isAuthenticated = false,
            requiresOwnerSetup = true,
            isAuthenticating = false,
            loginErrorMessage = result.message
          )
        }
        is AdminAuthVerificationResult.SetupError -> {
          _uiState.value = _uiState.value.copy(
            isAuthenticated = false,
            isAuthenticating = false,
            loginErrorMessage = result.message
          )
        }
      }
    }
  }

  fun changeLocalAccessCode(
    currentCode: String,
    newCode: String,
    confirmCode: String
  ) {
    val result = accessGuard.changeLocalAccessCode(currentCode, newCode, confirmCode)
    when (result) {
      is AdminAuthVerificationResult.Authenticated -> {
        _uiState.value = _uiState.value.copy(
          passwordChangeMessage = "Code d'accès administrateur mis à jour avec succès.",
          passwordChangeIsError = false
        )
      }
      is AdminAuthVerificationResult.SetupError -> {
        _uiState.value = _uiState.value.copy(
          passwordChangeMessage = result.message,
          passwordChangeIsError = true
        )
      }
      else -> Unit
    }
  }

  fun selectPeriod(period: AdminPeriodFilter) {
    _uiState.value = _uiState.value.copy(selectedPeriod = period)
    if (accessGuard.isSessionAuthenticated()) {
      loadDashboardSnapshot()
    }
  }

  fun updateCustomRange(startDate: String, endDate: String) {
    _uiState.value = _uiState.value.copy(
      customRange = CustomPeriodRange(startDateText = startDate, endDateText = endDate)
    )
  }

  fun applyCustomRange() {
    if (accessGuard.isSessionAuthenticated()) {
      loadDashboardSnapshot()
    }
  }

  fun signOut(onSignedOut: () -> Unit) {
    accessGuard.terminateSession()
    _uiState.value = _uiState.value.copy(
      isAuthenticated = false,
      snapshot = null,
      loginErrorMessage = null,
      passwordChangeMessage = null,
      passwordChangeIsError = false
    )
    onSignedOut()
  }

  private fun loadDashboardSnapshot() {
    viewModelScope.launch {
      val current = _uiState.value
      val snap = telemetryRepository.fetchAdminDashboardSnapshot(
        period = current.selectedPeriod,
        customRange = if (current.selectedPeriod == AdminPeriodFilter.CUSTOM) current.customRange else null
      )
      _uiState.value = _uiState.value.copy(snapshot = snap)
    }
  }
}
