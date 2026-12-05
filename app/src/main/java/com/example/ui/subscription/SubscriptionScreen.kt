package com.example.ui.subscription

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.subscription.FeatureAvailabilityStatus
import com.example.data.subscription.PlannedOffer
import com.example.data.subscription.PremiumFeatureTier
import com.example.data.subscription.SubscriptionPlan
import com.example.data.subscription.UpcomingPremiumFeature
import com.example.ui.theme.AlertGreen
import com.example.ui.theme.AlertOrange
import com.example.ui.theme.MedicalBlue
import com.example.ui.theme.MedicalTeal
import com.example.ui.theme.NavyDark

@Composable
fun SubscriptionScreen(
  viewModel: SubscriptionViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val state by viewModel.uiState.collectAsState()

  BackHandler { onBack() }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .testTag("subscription_screen"),
    contentPadding = PaddingValues(bottom = 32.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // EN-TÊTE
    item {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(
            Brush.verticalGradient(listOf(NavyDark, MaterialTheme.colorScheme.primary))
          )
          .padding(top = 16.dp, bottom = 22.dp, start = 16.dp, end = 16.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .testTag("subscription_back_button")
              .size(48.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.15f))
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Retour à l'accueil",
              tint = Color.White
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column {
            Text(
              text = "Mon abonnement",
              style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp
              ),
              color = Color.White
            )
            Text(
              text = "EL VITA PREMIUM — Formules & évolutions prévues",
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
              color = Color.White.copy(alpha = 0.85f)
            )
          }
        }
      }
    }

    // STATUT ACTUEL DE LA VERSION GRATUITE
    item {
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .testTag("subscription_current_status_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = AlertGreen.copy(alpha = 0.08f)),
        border = BorderStroke(1.5.dp, AlertGreen.copy(alpha = 0.45f))
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.Top
        ) {
          Box(
            modifier = Modifier
              .size(38.dp)
              .clip(CircleShape)
              .background(AlertGreen.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Default.VerifiedUser,
              contentDescription = null,
              tint = AlertGreen,
              modifier = Modifier.size(20.dp)
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Formule actuelle : ${state.entitlement.currentPlan.displayTitle}",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = AlertGreen
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Toutes les fonctionnalités actuelles d'EL VITA restent intégralement gratuites, accessibles sans restriction et utilisables hors connexion.",
              style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
              color = MaterialTheme.colorScheme.onSurface
            )
          }
        }
      }
    }

    // TITRE DES 3 FORMULES
    item {
      Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Text(
          text = "Les 3 formules EL VITA",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground
        )
        Text(
          text = "Les formules Pro et Pro Plus présentent les services complémentaires en préparation. Aucun paiement ni abonnement payant n'est actif pour le moment.",
          style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    // CARTES DES 3 FORMULES
    items(state.offers, key = { it.plan.name }) { offer ->
      PlannedOfferCard(
        offer = offer,
        modifier = Modifier.padding(horizontal = 16.dp)
      )
    }

    // SECTION FUTURES FONCTIONNALITÉS PREMIUM
    item {
      Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = null,
            tint = MedicalBlue,
            modifier = Modifier.size(20.dp)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Futures fonctionnalités Premium",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Aperçu transparent des modules médicaux pédagogiques avancés en cours de préparation (connexion Internet et services en ligne requis lors de leur activation).",
          style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    items(state.upcomingFeatures, key = { it.id }) { feature ->
      UpcomingFeatureCard(
        feature = feature,
        modifier = Modifier.padding(horizontal = 16.dp)
      )
    }

    // MENTIONS MÉDICALES ET DE RESPONSABILITÉ PÉDAGOGIQUE
    item {
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .testTag("subscription_medical_disclaimer_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Info,
              contentDescription = null,
              tint = MedicalBlue,
              modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Mentions médicales et responsabilité",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface
            )
          }
          Text(
            text = state.generalMedicalNotice,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
            color = MaterialTheme.colorScheme.onSurface
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
          Text(
            text = "Mention affichée après chaque future analyse : « ${state.postAnalysisMedicalNotice} »",
            style = MaterialTheme.typography.bodySmall.copy(
              fontWeight = FontWeight.SemiBold,
              lineHeight = 18.sp
            ),
            color = MaterialTheme.colorScheme.primary
          )
        }
      }
    }
  }
}

@Composable
private fun PlannedOfferCard(
  offer: PlannedOffer,
  modifier: Modifier = Modifier
) {
  val accentColor = when (offer.plan) {
    SubscriptionPlan.GRATUIT -> AlertGreen
    SubscriptionPlan.PRO -> MedicalBlue
    SubscriptionPlan.PRO_PLUS -> Color(0xFF6366F1)
  }

  Card(
    modifier = modifier
      .fillMaxWidth()
      .testTag("offer_card_${offer.plan.name.lowercase()}"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = if (offer.isCurrentlyActiveFreeTier) 3.dp else 1.dp),
    border = BorderStroke(
      width = if (offer.isCurrentlyActiveFreeTier) 1.6.dp else 1.dp,
      color = accentColor.copy(alpha = if (offer.isCurrentlyActiveFreeTier) 0.7f else 0.35f)
    )
  ) {
    Column(modifier = Modifier.padding(18.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(accentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = if (offer.isCurrentlyActiveFreeTier) Icons.Default.CheckCircle else Icons.Default.WorkspacePremium,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(20.dp)
            )
          }
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = offer.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
            color = MaterialTheme.colorScheme.onSurface
          )
        }

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(accentColor.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
          Text(
            text = offer.badge,
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp
            ),
            color = accentColor
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Text(
        text = offer.priceLabel,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
        color = accentColor
      )
      Text(
        text = offer.priceStatusNote,
        style = MaterialTheme.typography.bodySmall.copy(
          fontWeight = FontWeight.SemiBold,
          lineHeight = 17.sp
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = offer.summary,
        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp),
        color = MaterialTheme.colorScheme.onSurface
      )

      Spacer(modifier = Modifier.height(10.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
      Spacer(modifier = Modifier.height(10.dp))

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        offer.features.forEach { feat ->
          Row(verticalAlignment = Alignment.Top) {
            Icon(
              imageVector = Icons.Default.CheckCircle,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = feat,
              style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
              color = MaterialTheme.colorScheme.onSurface
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
          .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = Icons.Default.CloudQueue,
          contentDescription = null,
          tint = MedicalTeal,
          modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = offer.offlineSupportNote,
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

@Composable
private fun UpcomingFeatureCard(
  feature: UpcomingPremiumFeature,
  modifier: Modifier = Modifier
) {
  val tierColor = when (feature.tier) {
    PremiumFeatureTier.PRO -> MedicalBlue
    PremiumFeatureTier.PRO_PLUS -> Color(0xFF6366F1)
  }
  val statusColor = when (feature.status) {
    FeatureAvailabilityStatus.EN_PREPARATION -> AlertOrange
    FeatureAvailabilityStatus.A_VENIR -> MedicalTeal
  }

  Card(
    modifier = modifier
      .fillMaxWidth()
      .testTag("upcoming_feature_${feature.id}"),
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = feature.name,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(12.dp))
              .background(tierColor.copy(alpha = 0.14f))
              .padding(horizontal = 8.dp, vertical = 3.dp)
          ) {
            Text(
              text = feature.tier.badgeLabel,
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
              ),
              color = tierColor
            )
          }
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(12.dp))
              .background(statusColor.copy(alpha = 0.14f))
              .padding(horizontal = 8.dp, vertical = 3.dp)
          ) {
            Text(
              text = feature.status.badgeLabel,
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
              ),
              color = statusColor
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = feature.shortDescription,
        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}
