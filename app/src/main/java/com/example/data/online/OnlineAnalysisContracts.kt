package com.example.data.online

import com.example.data.subscription.LocalPlannedSubscriptionProvider
import com.example.data.subscription.PremiumFeatureTier

/**
 * Types de moteurs d'analyse en ligne prévus pour les évolutions futures d'EL VITA.
 * Note : Les moteurs locaux gratuits actuels continuent de fonctionner 100 % hors connexion.
 */
enum class OnlineAnalyzerType(
  val label: String,
  val requiredTier: PremiumFeatureTier?
) {
  NFS_AVANCEE("Analyse NFS avancée (moteur en ligne)", null),
  IMAGERIE_MEDICALE("Imagerie médicale pédagogique", PremiumFeatureTier.PRO),
  ECG_INTELLIGENT("ECG intelligent (photo)", PremiumFeatureTier.PRO_PLUS),
  EEG_INTELLIGENT("EEG intelligent (photo)", PremiumFeatureTier.PRO_PLUS),
  CAS_CLINIQUE_AVANCE("Études de cas cliniques avancées", PremiumFeatureTier.PRO_PLUS)
}

enum class ImagingModality(val label: String) {
  RADIOGRAPHIE("Radiographie"),
  ECHOGRAPHIE("Échographie"),
  SCANNER("Scanner (TDM)"),
  IRM("IRM")
}

data class OnlineAnalysisRequest(
  val analyzerType: OnlineAnalyzerType,
  val imagingModality: ImagingModality? = null,
  val hasValidImageOrPayload: Boolean = false,
  val clinicalContextSummary: String = "",
  val isNetworkAvailable: Boolean = false
)

/**
 * Réponse sécurisée des futurs moteurs d'analyse en ligne.
 * Prévoit explicitement l'indisponibilité réseau/serveur et l'insuffisance de données
 * sans jamais inventer un résultat clinique.
 */
sealed class OnlineAnalysisResponse {
  data class BackendNotConnected(
    val message: String,
    val preAnalysisNotice: String = LocalPlannedSubscriptionProvider.MEDICAL_SAFETY_NOTICE_GENERAL
  ) : OnlineAnalysisResponse()

  data class OfflineUnavailable(
    val message: String = "Connexion Internet requise pour ce module d'analyse en ligne. Les fonctionnalités hors connexion d'EL VITA restent pleinement disponibles."
  ) : OnlineAnalysisResponse()

  data class InsufficientOrLowQualityData(
    val reason: String
  ) : OnlineAnalysisResponse()

  data class EducationalResult(
    val preAnalysisNotice: String = LocalPlannedSubscriptionProvider.MEDICAL_SAFETY_NOTICE_GENERAL,
    val structuredInterpretation: String,
    val pedagogicalConclusion: String,
    val postAnalysisNotice: String = LocalPlannedSubscriptionProvider.MEDICAL_SAFETY_NOTICE_POST_ANALYSIS
  ) : OnlineAnalysisResponse()
}

/**
 * Contrat d'architecture sécurisée côté client :
 * Toute future clé API ou logique IA restera strictement côté serveur backend,
 * jamais exposée dans le code de l'application mobile.
 */
interface SecureOnlineAnalysisService {
  val isBackendServiceConfigured: Boolean
  suspend fun submitForPedagogicalAnalysis(request: OnlineAnalysisRequest): OnlineAnalysisResponse
}

/**
 * Implémentation par défaut tant que les services d'analyse en ligne ne sont pas activés.
 */
class UnconnectedOnlineAnalysisService : SecureOnlineAnalysisService {
  override val isBackendServiceConfigured: Boolean = false

  override suspend fun submitForPedagogicalAnalysis(request: OnlineAnalysisRequest): OnlineAnalysisResponse {
    if (!request.isNetworkAvailable) {
      return OnlineAnalysisResponse.OfflineUnavailable()
    }
    if (!request.hasValidImageOrPayload) {
      return OnlineAnalysisResponse.InsufficientOrLowQualityData(
        "Données insuffisantes ou qualité d'image non vérifiée : aucun résultat ne peut être généré."
      )
    }
    return OnlineAnalysisResponse.BackendNotConnected(
      message = "Le moteur en ligne pour « ${request.analyzerType.label} » est en cours de préparation et n'est pas encore connecté au serveur."
    )
  }
}
