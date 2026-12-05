package com.example.data.subscription

/**
 * Formules d'abonnement EL VITA.
 * Note : Toutes les fonctionnalités actuelles gratuites demeurent intégralement gratuites et hors connexion.
 */
enum class SubscriptionPlan(val displayTitle: String) {
  GRATUIT("EL VITA GRATUIT"),
  PRO("EL VITA PRO"),
  PRO_PLUS("EL VITA PRO PLUS")
}

enum class SubscriptionStatus(val label: String) {
  ACTIF("Actif"),
  EXPIRE("Expiré"),
  ANNULE("Annulé"),
  AUCUN("Gratuit / Sans abonnement payant")
}

enum class PremiumFeatureTier(val badgeLabel: String) {
  PRO("PRO"),
  PRO_PLUS("PRO PLUS")
}

enum class FeatureAvailabilityStatus(val badgeLabel: String) {
  EN_PREPARATION("En préparation"),
  A_VENIR("À venir")
}

/**
 * Référence extensible vers un futur compte utilisateur authentifié.
 */
data class UserAccountRef(
  val userId: String,
  val displayName: String? = null,
  val email: String? = null
)

/**
 * Modèle de suivi d'un abonnement utilisateur (prêt pour synchronisation backend).
 */
data class SubscriptionRecord(
  val subscriberId: String,
  val userId: String,
  val plan: SubscriptionPlan,
  val startDate: String?,
  val expirationDate: String?,
  val status: SubscriptionStatus,
  val autoRenew: Boolean = false
)

/**
 * Description d'une formule affichée dans la page "Mon abonnement".
 */
data class PlannedOffer(
  val plan: SubscriptionPlan,
  val title: String,
  val badge: String,
  val priceLabel: String,
  val priceStatusNote: String,
  val summary: String,
  val features: List<String>,
  val offlineSupportNote: String,
  val isCurrentlyActiveFreeTier: Boolean = false
)

/**
 * Carte de présentation d'une future fonctionnalité Premium (sans moteur actif factice).
 */
data class UpcomingPremiumFeature(
  val id: String,
  val name: String,
  val shortDescription: String,
  val tier: PremiumFeatureTier,
  val status: FeatureAvailabilityStatus,
  val requiresInternet: Boolean = true
)

/**
 * État des droits d'accès de l'utilisateur courant.
 */
data class SubscriptionEntitlementState(
  val currentPlan: SubscriptionPlan = SubscriptionPlan.GRATUIT,
  val currentStatus: SubscriptionStatus = SubscriptionStatus.ACTIF,
  val subscriberRecord: SubscriptionRecord? = null,
  val activeFreeCoreEnabled: Boolean = true,
  val backendPaymentConnected: Boolean = false
) {
  /**
   * Les modules de base existants restent toujours accessibles gratuitement sans restriction.
   */
  fun hasFreeCoreAccess(): Boolean = activeFreeCoreEnabled

  /**
   * Vérifie l'accès à une future fonctionnalité Premium selon le niveau requis.
   * Tant qu'aucun abonnement payant actif vérifié par le serveur n'existe, retourne false.
   */
  fun hasPremiumAccess(requiredTier: PremiumFeatureTier): Boolean {
    if (subscriberRecord?.status != SubscriptionStatus.ACTIF) return false
    return when (requiredTier) {
      PremiumFeatureTier.PRO ->
        currentPlan == SubscriptionPlan.PRO || currentPlan == SubscriptionPlan.PRO_PLUS
      PremiumFeatureTier.PRO_PLUS ->
        currentPlan == SubscriptionPlan.PRO_PLUS
    }
  }
}

/**
 * Contrat d'architecture extensible pour la gestion future des abonnements (côté serveur).
 */
interface SubscriptionRepository {
  suspend fun fetchCurrentEntitlement(user: UserAccountRef?): SubscriptionEntitlementState
  fun getPlannedOffers(): List<PlannedOffer>
  fun getUpcomingFeatures(): List<UpcomingPremiumFeature>
}

/**
 * Contrat d'architecture pour la future passerelle de paiement et le renouvellement.
 * Aucune implémentation de paiement actif ou simulé n'est fournie dans cette phase.
 */
interface PaymentGatewayContract {
  val isPaymentConfigured: Boolean
  suspend fun initiateSubscriptionCheckout(userId: String, plan: SubscriptionPlan): PaymentInitResult
  suspend fun verifySubscriptionRenewal(subscriberId: String): SubscriptionRecord?
}

sealed class PaymentInitResult {
  data class NotConfigured(val reason: String) : PaymentInitResult()
  data class ReadyForCheckout(val checkoutReference: String) : PaymentInitResult()
  data class Failed(val errorMessage: String) : PaymentInitResult()
}

/**
 * Fournisseur local officiel des formules prévues, fonctionnalités en préparation
 * et mentions médicales de sécurité. Ne simule aucun abonnement payant ni paiement.
 */
class LocalPlannedSubscriptionProvider : SubscriptionRepository {

  companion object {
    const val MEDICAL_SAFETY_NOTICE_GENERAL =
      "EL VITA est un outil pédagogique d'aide à l'apprentissage. Il ne pose pas de diagnostic et ne remplace pas le jugement du médecin, ni le raisonnement clinique de l'étudiant. L'étudiant doit relire et vérifier chaque information avant de l'utiliser."

    const val MEDICAL_SAFETY_NOTICE_POST_ANALYSIS =
      "Interprétation à confronter au contexte clinique. Données à vérifier."
  }

  override suspend fun fetchCurrentEntitlement(user: UserAccountRef?): SubscriptionEntitlementState {
    // Aucun abonnement payant n'est actif ni simulé dans cette phase :
    // l'utilisateur bénéficie de la formule gratuite complète et utilisable hors connexion.
    return SubscriptionEntitlementState(
      currentPlan = SubscriptionPlan.GRATUIT,
      currentStatus = SubscriptionStatus.ACTIF,
      subscriberRecord = null,
      activeFreeCoreEnabled = true,
      backendPaymentConnected = false
    )
  }

  override fun getPlannedOffers(): List<PlannedOffer> = listOf(
    PlannedOffer(
      plan = SubscriptionPlan.GRATUIT,
      title = "EL VITA GRATUIT",
      badge = "ACTUELLEMENT ACTIF",
      priceLabel = "0 FCFA — Gratuit",
      priceStatusNote = "Profitez gratuitement de toutes les fonctionnalités actuelles d'EL VITA.",
      summary = "Version complète d'accompagnement au lit du malade et de révision médicale.",
      features = listOf(
        "Accès à toutes les fonctionnalités actuellement disponibles (Accueil, Clinique, Observation, Mise à jour, Mesures & Glasgow, Évolution, Traitement, CAT, Conclusion, Analyses actuelles, Sémiologie, Pratique clinique et Dossiers patients)",
        "Utilisation des modules existants sans restriction liée à un abonnement",
        "Conservation intégrale des fonctionnalités hors connexion actuellement prises en charge"
      ),
      offlineSupportNote = "100 % fonctionnel hors connexion",
      isCurrentlyActiveFreeTier = true
    ),
    PlannedOffer(
      plan = SubscriptionPlan.PRO,
      title = "EL VITA PRO",
      badge = "OFFRE PRÉVUE",
      priceLabel = "2 500 FCFA / mois",
      priceStatusNote = "Tarif envisagé — Abonnement non encore activé",
      summary = "Accès aux futures fonctionnalités d'imagerie médicale pédagogique assistée en ligne.",
      features = listOf(
        "Module d'imagerie médicale pédagogique",
        "Analyse assistée de photographies d'examens : Radiographie, Échographie, Scanner et IRM",
        "Interprétation pédagogique structurée des clichés",
        "Conclusion générale pédagogique avec rappel de vérification clinique"
      ),
      offlineSupportNote = "Connexion Internet et moteur d'analyse en ligne requis",
      isCurrentlyActiveFreeTier = false
    ),
    PlannedOffer(
      plan = SubscriptionPlan.PRO_PLUS,
      title = "EL VITA PRO PLUS",
      badge = "OFFRE PRÉVUE",
      priceLabel = "5 500 FCFA / an",
      priceStatusNote = "Tarif envisagé — Abonnement non encore activé",
      summary = "L'ensemble des outils Pro enrichi des modules avancés d'électrophysiologie et cas cliniques.",
      features = listOf(
        "Toutes les futures fonctionnalités de la formule EL VITA PRO",
        "Module ECG intelligent : analyse et explication pédagogique à partir d'une photo de tracé ECG",
        "Module EEG intelligent : analyse et explication pédagogique à partir d'une photo de tracé EEG",
        "Études de cas cliniques complètes (interrogatoire, examen physique, examens complémentaires, hypothèses, CAT et traitement)",
        "Story Time médical complet (histoires cliniques immersives pour l'apprentissage du raisonnement)"
      ),
      offlineSupportNote = "Connexion Internet et services en ligne requis pour les moteurs avancés",
      isCurrentlyActiveFreeTier = false
    )
  )

  override fun getUpcomingFeatures(): List<UpcomingPremiumFeature> = listOf(
    UpcomingPremiumFeature(
      id = "imaging_pedagogique",
      name = "Imagerie médicale pédagogique",
      shortDescription = "Analyse assistée de photos de radiographie, échographie, scanner et IRM avec interprétation et conclusion pédagogique structurées.",
      tier = PremiumFeatureTier.PRO,
      status = FeatureAvailabilityStatus.EN_PREPARATION
    ),
    UpcomingPremiumFeature(
      id = "ecg_intelligent",
      name = "ECG intelligent",
      shortDescription = "Lecture pédagogique assistée de tracés ECG photographiés : rythme, axe, intervalles, repolarisation et repères de vigilance.",
      tier = PremiumFeatureTier.PRO_PLUS,
      status = FeatureAvailabilityStatus.EN_PREPARATION
    ),
    UpcomingPremiumFeature(
      id = "eeg_intelligent",
      name = "EEG intelligent",
      shortDescription = "Analyse et explication pédagogique de tracés EEG photographiés pour aider l'étudiant à repérer les anomalies clés.",
      tier = PremiumFeatureTier.PRO_PLUS,
      status = FeatureAvailabilityStatus.A_VENIR
    ),
    UpcomingPremiumFeature(
      id = "cas_cliniques_complets",
      name = "Études de cas cliniques complètes",
      shortDescription = "Parcours immersifs complets de l'interrogatoire au traitement, incluant examen physique, bilan, hypothèses et conduite à tenir.",
      tier = PremiumFeatureTier.PRO_PLUS,
      status = FeatureAvailabilityStatus.EN_PREPARATION
    ),
    UpcomingPremiumFeature(
      id = "story_time_medical",
      name = "Story Time médical",
      shortDescription = "Récits cliniques immersifs et guidés pas à pas pour ancrer durablement le raisonnement médical.",
      tier = PremiumFeatureTier.PRO_PLUS,
      status = FeatureAvailabilityStatus.A_VENIR
    )
  )
}

/**
 * Implémentation inactive par défaut de la passerelle de paiement :
 * aucun paiement factice n'est jamais simulé.
 */
class UnconnectedPaymentGateway : PaymentGatewayContract {
  override val isPaymentConfigured: Boolean = false

  override suspend fun initiateSubscriptionCheckout(userId: String, plan: SubscriptionPlan): PaymentInitResult {
    return PaymentInitResult.NotConfigured(
      "Le service de paiement et d'activation des abonnements n'est pas encore connecté. Toutes les fonctionnalités actuelles restent gratuitement accessibles."
    )
  }

  override suspend fun verifySubscriptionRenewal(subscriberId: String): SubscriptionRecord? = null
}
