package com.example.ui.subscription

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.subscription.LocalPlannedSubscriptionProvider
import com.example.data.subscription.PaymentGatewayContract
import com.example.data.subscription.PlannedOffer
import com.example.data.subscription.SubscriptionEntitlementState
import com.example.data.subscription.SubscriptionRepository
import com.example.data.subscription.UnconnectedPaymentGateway
import com.example.data.subscription.UpcomingPremiumFeature
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SubscriptionUiState(
  val entitlement: SubscriptionEntitlementState = SubscriptionEntitlementState(),
  val offers: List<PlannedOffer> = emptyList(),
  val upcomingFeatures: List<UpcomingPremiumFeature> = emptyList(),
  val generalMedicalNotice: String = LocalPlannedSubscriptionProvider.MEDICAL_SAFETY_NOTICE_GENERAL,
  val postAnalysisMedicalNotice: String = LocalPlannedSubscriptionProvider.MEDICAL_SAFETY_NOTICE_POST_ANALYSIS
)

class SubscriptionViewModel(
  private val subscriptionRepository: SubscriptionRepository = LocalPlannedSubscriptionProvider(),
  private val paymentGateway: PaymentGatewayContract = UnconnectedPaymentGateway()
) : ViewModel() {

  private val _uiState = MutableStateFlow(
    SubscriptionUiState(
      offers = subscriptionRepository.getPlannedOffers(),
      upcomingFeatures = subscriptionRepository.getUpcomingFeatures()
    )
  )
  val uiState: StateFlow<SubscriptionUiState> = _uiState.asStateFlow()

  init {
    refreshEntitlement()
  }

  fun refreshEntitlement() {
    viewModelScope.launch {
      val entitlement = subscriptionRepository.fetchCurrentEntitlement(null)
      _uiState.value = _uiState.value.copy(
        entitlement = entitlement,
        offers = subscriptionRepository.getPlannedOffers(),
        upcomingFeatures = subscriptionRepository.getUpcomingFeatures()
      )
    }
  }

  fun isPaymentGatewayConnected(): Boolean = paymentGateway.isPaymentConfigured
}
