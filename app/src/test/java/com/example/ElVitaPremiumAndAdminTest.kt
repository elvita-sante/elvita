package com.example

import com.example.data.admin.AdminAuthBackend
import com.example.data.admin.AdminAuthVerificationResult
import com.example.data.admin.AdminPeriodFilter
import com.example.data.admin.BackendAuthOutcome
import com.example.data.admin.SecureAdminAccessGuard
import com.example.data.admin.UnconfiguredAdminAuthBackend
import com.example.data.admin.UnconnectedTelemetrySyncRepository
import com.example.data.online.OnlineAnalysisRequest
import com.example.data.online.OnlineAnalysisResponse
import com.example.data.online.OnlineAnalyzerType
import com.example.data.online.UnconnectedOnlineAnalysisService
import com.example.data.storage.InMemoryPreferenceStorage
import com.example.data.subscription.LocalPlannedSubscriptionProvider
import com.example.data.subscription.PaymentInitResult
import com.example.data.subscription.PremiumFeatureTier
import com.example.data.subscription.SubscriptionPlan
import com.example.data.subscription.UnconnectedPaymentGateway
import com.example.ui.about.FACEBOOK_PAGE_URL
import com.example.ui.about.OFFICIAL_EMAIL
import com.example.ui.about.WHATSAPP_COMMUNITY_URL
import com.example.ui.admin.LogoTapSequenceDetector
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElVitaPremiumAndAdminTest {

  @Test
  fun testOfficialContactAndCommunityLinks() {
    assertEquals("elvita.sante@gmail.com", OFFICIAL_EMAIL)
    assertEquals(
      "https://chat.whatsapp.com/DRrmb4H0OfvEUhUCYO0j0N?s=cl&p=a&iam=2",
      WHATSAPP_COMMUNITY_URL
    )
    assertEquals(
      "https://www.facebook.com/profile.php?id=61596435045024",
      FACEBOOK_PAGE_URL
    )
  }

  @Test
  fun testFreeVersionPreservedAndPlannedOffersAccurate() = runBlocking {
    val provider = LocalPlannedSubscriptionProvider()
    val entitlement = provider.fetchCurrentEntitlement(null)

    assertEquals(SubscriptionPlan.GRATUIT, entitlement.currentPlan)
    assertTrue(entitlement.hasFreeCoreAccess())
    assertFalse(entitlement.hasPremiumAccess(PremiumFeatureTier.PRO))
    assertFalse(entitlement.hasPremiumAccess(PremiumFeatureTier.PRO_PLUS))
    assertFalse(entitlement.backendPaymentConnected)

    val offers = provider.getPlannedOffers()
    assertEquals(3, offers.size)
    assertTrue(offers.any { it.plan == SubscriptionPlan.GRATUIT && it.isCurrentlyActiveFreeTier })
    assertTrue(offers.any { it.plan == SubscriptionPlan.PRO && it.priceLabel.contains("2 500 FCFA") })
    assertTrue(offers.any { it.plan == SubscriptionPlan.PRO_PLUS && it.priceLabel.contains("5 500 FCFA") })

    val upcoming = provider.getUpcomingFeatures()
    assertEquals(5, upcoming.size)
    assertEquals(PremiumFeatureTier.PRO, upcoming.first { it.id == "imaging_pedagogique" }.tier)
    assertEquals(PremiumFeatureTier.PRO_PLUS, upcoming.first { it.id == "ecg_intelligent" }.tier)
    assertEquals(PremiumFeatureTier.PRO_PLUS, upcoming.first { it.id == "eeg_intelligent" }.tier)
    assertEquals(PremiumFeatureTier.PRO_PLUS, upcoming.first { it.id == "cas_cliniques_complets" }.tier)
    assertEquals(PremiumFeatureTier.PRO_PLUS, upcoming.first { it.id == "story_time_medical" }.tier)

    assertTrue(LocalPlannedSubscriptionProvider.MEDICAL_SAFETY_NOTICE_GENERAL.contains("ne pose pas de diagnostic"))
    assertEquals(
      "Interprétation à confronter au contexte clinique. Données à vérifier.",
      LocalPlannedSubscriptionProvider.MEDICAL_SAFETY_NOTICE_POST_ANALYSIS
    )

    val gateway = UnconnectedPaymentGateway()
    assertFalse(gateway.isPaymentConfigured)
    val checkoutResult = gateway.initiateSubscriptionCheckout("u1", SubscriptionPlan.PRO)
    assertTrue(checkoutResult is PaymentInitResult.NotConfigured)
  }

  @Test
  fun testOnlineAnalysisContractsSafeStates() = runBlocking {
    val service = UnconnectedOnlineAnalysisService()
    assertFalse(service.isBackendServiceConfigured)

    val offlineResp = service.submitForPedagogicalAnalysis(
      OnlineAnalysisRequest(
        analyzerType = OnlineAnalyzerType.IMAGERIE_MEDICALE,
        hasValidImageOrPayload = true,
        isNetworkAvailable = false
      )
    )
    assertTrue(offlineResp is OnlineAnalysisResponse.OfflineUnavailable)

    val lowQualityResp = service.submitForPedagogicalAnalysis(
      OnlineAnalysisRequest(
        analyzerType = OnlineAnalyzerType.ECG_INTELLIGENT,
        hasValidImageOrPayload = false,
        isNetworkAvailable = true
      )
    )
    assertTrue(lowQualityResp is OnlineAnalysisResponse.InsufficientOrLowQualityData)

    val unconnectedResp = service.submitForPedagogicalAnalysis(
      OnlineAnalysisRequest(
        analyzerType = OnlineAnalyzerType.EEG_INTELLIGENT,
        hasValidImageOrPayload = true,
        isNetworkAvailable = true
      )
    )
    assertTrue(unconnectedResp is OnlineAnalysisResponse.BackendNotConnected)
  }

  @Test
  fun testLogoFiveTapSequenceDetector() {
    val detector = LogoTapSequenceDetector(requiredTaps = 5, windowMillis = 2500L)

    assertFalse(detector.registerTap(1000L))
    assertFalse(detector.registerTap(1400L))
    assertFalse(detector.registerTap(1800L))
    assertFalse(detector.registerTap(2200L))
    assertTrue(detector.registerTap(2500L))

    // Après déclenchement, le compteur repart à zéro
    assertEquals(0, detector.currentTapCount())

    // Une pause > 2500 ms réinitialise la séquence
    assertFalse(detector.registerTap(5000L))
    assertFalse(detector.registerTap(5300L))
    assertFalse(detector.registerTap(9000L))
    assertEquals(1, detector.currentTapCount())
  }

  @Test
  fun testAdminAccessGuardSecurityRateLimitAndNoDefaultPasscode() = runBlocking {
    val storage = InMemoryPreferenceStorage()
    var nowMs = 1_000_000L
    val localGuard = SecureAdminAccessGuard(storage, UnconfiguredAdminAuthBackend(), nowProvider = { nowMs })

    // 1. Aucun code par défaut accepté tant que l'initialisation n'est pas faite
    assertTrue(localGuard.requiresOwnerSetup())
    assertFalse(localGuard.hasConfiguredOwnerCredential())
    val uninitializedAttempt = localGuard.attemptLogin("12345678")
    assertTrue(uninitializedAttempt is AdminAuthVerificationResult.SetupRequired)
    assertFalse(localGuard.isSessionAuthenticated())

    // 2. Validation des règles lors de l'initialisation (longueur min + confirmation)
    val shortClaim = localGuard.claimInitialAccessCode("1234", "1234")
    assertTrue(shortClaim is AdminAuthVerificationResult.SetupError)
    val mismatchClaim = localGuard.claimInitialAccessCode("ElVitaOwner2026", "DifferentCode2026")
    assertTrue(mismatchClaim is AdminAuthVerificationResult.SetupError)

    // 3. Enregistrement initial : hachage PBKDF2 salé (jamais en clair) + session ouverte + verrouillage du setup
    val claimOk = localGuard.claimInitialAccessCode("ElVitaOwner2026!", "ElVitaOwner2026!")
    assertTrue(claimOk is AdminAuthVerificationResult.Authenticated)
    assertFalse(localGuard.requiresOwnerSetup())
    assertTrue(localGuard.hasConfiguredOwnerCredential())
    assertTrue(localGuard.isSessionAuthenticated())
    assertFalse(
      "Plaintext passcode must never be stored in preferences",
      storage.getString("elvita_admin_owner_hash_hex", "") == "ElVitaOwner2026!"
    )

    // Impossible de ré-écraser via claimInitialAccessCode une fois configuré
    val hijackAttempt = localGuard.claimInitialAccessCode("AttackerCode999", "AttackerCode999")
    assertTrue(hijackAttempt is AdminAuthVerificationResult.SetupError)

    // 4. Changement de code authentifié puis déconnexion
    val badRotate = localGuard.changeLocalAccessCode("WrongOldCode", "NewOwnerCode99!", "NewOwnerCode99!")
    assertTrue(badRotate is AdminAuthVerificationResult.SetupError)
    val goodRotate = localGuard.changeLocalAccessCode("ElVitaOwner2026!", "NewOwnerCode99!", "NewOwnerCode99!")
    assertTrue(goodRotate is AdminAuthVerificationResult.Authenticated)

    localGuard.terminateSession()
    assertFalse(localGuard.isSessionAuthenticated())

    // 5. Limitation à 5 échecs -> verrouillage temporaire 5 min, puis succès avec le nouveau code
    repeat(4) { attempt ->
      val res = localGuard.attemptLogin("wrong-$attempt")
      assertTrue(res is AdminAuthVerificationResult.InvalidCredentials)
    }
    val fifth = localGuard.attemptLogin("wrong-5")
    assertTrue(fifth is AdminAuthVerificationResult.LockedOut)
    assertTrue(localGuard.getRemainingLockoutSeconds() > 0L)

    // Pendant le verrouillage, même le bon code est refusé
    val lockedAttempt = localGuard.attemptLogin("NewOwnerCode99!")
    assertTrue(lockedAttempt is AdminAuthVerificationResult.LockedOut)

    // Après expiration du verrouillage -> connexion autorisée puis expiration de session
    nowMs += SecureAdminAccessGuard.LOCKOUT_DURATION_MS + 1000L
    val successLocal = localGuard.attemptLogin("NewOwnerCode99!")
    assertTrue(successLocal is AdminAuthVerificationResult.Authenticated)
    assertTrue(localGuard.isSessionAuthenticated())

    nowMs += SecureAdminAccessGuard.SESSION_DURATION_MS + 1000L
    assertFalse(localGuard.isSessionAuthenticated())

    // 6. Priorité stricte à la vérification côté serveur dès que le backend est raccordé
    val testBackend = object : AdminAuthBackend {
      override val isBackendConfigured: Boolean = true
      override suspend fun verifyAccessCode(accessCode: String): BackendAuthOutcome {
        return if (accessCode == "server-verified-token") {
          BackendAuthOutcome.Valid("jwt-session-xyz")
        } else {
          BackendAuthOutcome.Invalid
        }
      }
    }
    val remoteGuard = SecureAdminAccessGuard(storage, testBackend, nowProvider = { nowMs })
    assertFalse(remoteGuard.requiresOwnerSetup())
    val remoteFail = remoteGuard.attemptLogin("NewOwnerCode99!")
    assertTrue(remoteFail is AdminAuthVerificationResult.InvalidCredentials)
    val remoteOk = remoteGuard.attemptLogin("server-verified-token")
    assertTrue(remoteOk is AdminAuthVerificationResult.Authenticated)
  }

  @Test
  fun testTelemetrySyncRepositoryHasNoFakeStatsAndPersistsAnonymousUuid() = runBlocking {
    val storage = InMemoryPreferenceStorage()
    val repo = UnconnectedTelemetrySyncRepository(storage)

    val uuid1 = repo.getOrCreateAnonymousInstallUuid()
    val uuid2 = repo.getOrCreateAnonymousInstallUuid()
    assertTrue(uuid1.isNotBlank())
    assertEquals(uuid1, uuid2)

    val snapshot = repo.fetchAdminDashboardSnapshot(AdminPeriodFilter.DAYS_7)
    assertFalse(snapshot.isSyncServiceActive)
    assertEquals(
      "Les statistiques seront disponibles après l'activation du service de synchronisation.",
      snapshot.syncStatusMessage
    )
    assertNull(snapshot.generalStats.installationsCount)
    assertNull(snapshot.generalStats.registeredUsersCount)
    assertNull(snapshot.subscriptionStats.proSubscribersCount)
    assertNull(snapshot.subscriptionStats.proPlusSubscribersCount)
    assertTrue(snapshot.trackingRows.isEmpty())
    assertTrue(snapshot.evolutionPoints.isEmpty())
    assertNotNull(snapshot.localInstallUuid)
  }
}
