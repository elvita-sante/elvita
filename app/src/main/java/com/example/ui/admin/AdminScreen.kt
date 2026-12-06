package com.example.ui.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.data.admin.AdminDashboardSnapshot
import com.example.data.admin.AdminPeriodFilter
import com.example.data.admin.GoogleSignInButton
import com.example.data.admin.SubscriptionTrackingRow
import com.example.data.admin.UnconnectedTelemetrySyncRepository
import com.example.data.admin.UsageEvolutionPoint
import com.example.data.admin.isFirebaseInitialized
import com.example.data.admin.signOutGoogle
import com.example.ui.theme.AlertGreen
import com.example.ui.theme.AlertOrange
import com.example.ui.theme.AlertRed
import com.example.ui.theme.MedicalBlue
import com.example.ui.theme.MedicalTeal
import com.example.ui.theme.NavyDark
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun AdminLoginScreen(
  viewModel: AdminViewModel,
  onAuthenticated: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val state by viewModel.uiState.collectAsState()
  var accessCode by remember { mutableStateOf("") }
  var setupCode by remember { mutableStateOf("") }
  var setupConfirmCode by remember { mutableStateOf("") }
  var showCode by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    viewModel.refreshAuthAndSyncStatus()
  }

  BackHandler { onBack() }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .testTag("admin_login_screen"),
    contentPadding = PaddingValues(bottom = 32.dp)
  ) {
    item {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(Brush.verticalGradient(listOf(NavyDark, MaterialTheme.colorScheme.primary)))
          .padding(top = 16.dp, bottom = 22.dp, start = 16.dp, end = 16.dp)
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .testTag("admin_login_back_button")
              .size(48.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.15f))
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Fermer l'accès privé",
              tint = Color.White
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column {
            Text(
              text = "Accès privé propriétaire",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = Color.White
            )
            Text(
              text = "Espace d'administration EL VITA (Lecture seule)",
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.85f)
            )
          }
        }
      }
    }

    item {
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
      ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MedicalBlue.copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                tint = MedicalBlue
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text(
                text = if (state.requiresOwnerSetup) {
                  "Créer votre code d'accès propriétaire"
                } else {
                  "Authentification sécurisée"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = if (state.requiresOwnerSetup) {
                  "Initialisation unique chiffrée (aucun code par défaut)"
                } else {
                  "Vérification sécurisée & protection anti-force brute"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }

          if (state.requiresOwnerSetup) {
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = MedicalBlue.copy(alpha = 0.09f)),
              border = BorderStroke(1.dp, MedicalBlue.copy(alpha = 0.35f)),
              modifier = Modifier.testTag("admin_owner_setup_banner")
            ) {
              Text(
                text = "Aucun code administrateur n'est encore défini. Définissez ci-dessous votre code personnel (8 caractères minimum). Il est haché localement de façon sécurisée (PBKDF2 salé) et ne sera jamais stocké en clair.",
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(12.dp)
              )
            }

            OutlinedTextField(
              value = setupCode,
              onValueChange = { setupCode = it },
              label = { Text("Nouveau code d'accès (8 car. min)") },
              leadingIcon = { Icon(imageVector = Icons.Default.Lock, contentDescription = null) },
              trailingIcon = {
                IconButton(onClick = { showCode = !showCode }) {
                  Icon(
                    imageVector = if (showCode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (showCode) "Masquer le code" else "Afficher le code"
                  )
                }
              },
              visualTransformation = if (showCode) VisualTransformation.None else PasswordVisualTransformation(),
              singleLine = true,
              enabled = !state.isAuthenticating,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_setup_code_input"),
              shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
              value = setupConfirmCode,
              onValueChange = { setupConfirmCode = it },
              label = { Text("Confirmer le code d'accès") },
              leadingIcon = { Icon(imageVector = Icons.Default.Lock, contentDescription = null) },
              visualTransformation = if (showCode) VisualTransformation.None else PasswordVisualTransformation(),
              singleLine = true,
              enabled = !state.isAuthenticating,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_setup_confirm_input"),
              shape = RoundedCornerShape(12.dp)
            )

            if (!state.loginErrorMessage.isNullOrBlank()) {
              Text(
                text = state.loginErrorMessage!!,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = AlertRed,
                modifier = Modifier.testTag("admin_login_error_text")
              )
            }

            Button(
              onClick = { viewModel.claimOwnerAccessCode(setupCode, setupConfirmCode, onAuthenticated) },
              enabled = !state.isAuthenticating,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("admin_setup_submit"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
              Text(
                text = if (state.isAuthenticating) "Enregistrement..." else "Enregistrer mon code et accéder",
                fontWeight = FontWeight.Bold
              )
            }
          } else {
            OutlinedTextField(
              value = accessCode,
              onValueChange = { accessCode = it },
              label = { Text("Code d'accès administrateur") },
              leadingIcon = { Icon(imageVector = Icons.Default.Lock, contentDescription = null) },
              trailingIcon = {
                IconButton(onClick = { showCode = !showCode }) {
                  Icon(
                    imageVector = if (showCode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (showCode) "Masquer le code" else "Afficher le code"
                  )
                }
              },
              visualTransformation = if (showCode) VisualTransformation.None else PasswordVisualTransformation(),
              singleLine = true,
              enabled = !state.isAuthenticating && state.lockoutRemainingSeconds <= 0L,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_code_input"),
              shape = RoundedCornerShape(12.dp)
            )

            if (!state.loginErrorMessage.isNullOrBlank()) {
              Text(
                text = state.loginErrorMessage!!,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = AlertRed,
                modifier = Modifier.testTag("admin_login_error_text")
              )
            }

            Button(
              onClick = { viewModel.submitAdminAccessCode(accessCode, onAuthenticated) },
              enabled = !state.isAuthenticating && state.lockoutRemainingSeconds <= 0L,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("admin_login_submit"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
              Text(
                text = if (state.isAuthenticating) "Vérification..." else "Vérifier et accéder",
                fontWeight = FontWeight.Bold
              )
            }
          }

          OutlinedButton(
            onClick = onBack,
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp),
            shape = RoundedCornerShape(12.dp)
          ) {
            Text("Annuler et retourner à EL VITA")
          }
        }
      }
    }
  }
}

@Composable
fun AdminDashboardScreen(
  viewModel: AdminViewModel,
  onSignedOut: () -> Unit,
  modifier: Modifier = Modifier
) {
  val state by viewModel.uiState.collectAsState()

  BackHandler {
    viewModel.signOut(onSignedOut)
  }

  // Garde stricte : aucune consultation possible sans session authentifiée
  if (!state.isAuthenticated) {
    LaunchedEffect(Unit) {
      onSignedOut()
    }
    return
  }

  val snapshot = state.snapshot

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .testTag("admin_dashboard_screen"),
    contentPadding = PaddingValues(bottom = 32.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // EN-TÊTE ADMIN LECTURE SEULE + DÉCONNEXION
    item {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(Brush.verticalGradient(listOf(NavyDark, MaterialTheme.colorScheme.primary)))
          .padding(top = 16.dp, bottom = 20.dp, start = 16.dp, end = 16.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.Default.AdminPanelSettings,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text(
                text = "Administration EL VITA",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White
              )
              Text(
                text = "Supervision & Statistiques (Consultation uniquement)",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f)
              )
            }
          }

          IconButton(
            onClick = { viewModel.signOut(onSignedOut) },
            modifier = Modifier
              .testTag("admin_logout_button")
              .size(48.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.16f))
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Logout,
              contentDescription = "Déconnexion administrateur",
              tint = Color.White
            )
          }
        }
      }
    }

    // STATUT DU SERVICE DE SYNCHRONISATION
    item {
      val context = LocalContext.current
      val scope = rememberCoroutineScope()
      val credentialManager = remember(context) { CredentialManager.create(context) }
      val syncMessage = snapshot?.syncStatusMessage ?: UnconnectedTelemetrySyncRepository.SYNC_PENDING_MESSAGE
      val syncActive = snapshot?.isSyncServiceActive == true
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .testTag("admin_sync_status_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
          containerColor = if (syncActive) AlertGreen.copy(alpha = 0.1f) else AlertOrange.copy(alpha = 0.1f)
        ),
        border = BorderStroke(
          1.2.dp,
          if (syncActive) AlertGreen.copy(alpha = 0.45f) else AlertOrange.copy(alpha = 0.45f)
        )
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.Top) {
            Icon(
              imageVector = if (syncActive) Icons.Default.CloudDone else Icons.Default.CloudOff,
              contentDescription = null,
              tint = if (syncActive) AlertGreen else AlertOrange,
              modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text(
                text = if (syncActive) "Synchronisation Firebase active" else "Synchronisation Firebase en attente",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (syncActive) AlertGreen else AlertOrange
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = syncMessage,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = MaterialTheme.colorScheme.onSurface
              )
            }
          }

          if (state.isTelemetryRepoConfigured) {
            if (!state.googleUserEmail.isNullOrBlank()) {
              Text(
                text = "Compte Google connecté : ${state.googleUserEmail}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }

            if (!state.googleAuthError.isNullOrBlank()) {
              Text(
                text = state.googleAuthError!!,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = AlertRed
              )
            }

            if (!syncActive) {
              GoogleSignInButton(
                label = if (state.googleUserEmail.isNullOrBlank()) {
                  "Activer avec Google (Compte Propriétaire)"
                } else {
                  "Changer de compte Google"
                },
                onAuthSuccess = {
                  val email = if (isFirebaseInitialized(context)) Firebase.auth.currentUser?.email else null
                  viewModel.onGoogleAuthStateChanged(email)
                },
                onAuthError = { err -> viewModel.setGoogleAuthError(err) },
                tag = "admin_google_signin_button"
              )
            } else {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                OutlinedButton(
                  onClick = { viewModel.refreshAuthAndSyncStatus() },
                  modifier = Modifier.weight(1f).height(48.dp)
                ) {
                  Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Actualiser", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                  onClick = {
                    signOutGoogle(context, credentialManager, scope) {
                      viewModel.onGoogleAuthStateChanged(null)
                    }
                  },
                  modifier = Modifier.weight(1f).height(48.dp)
                ) {
                  Text("Déconnecter Google", fontWeight = FontWeight.SemiBold)
                }
              }
            }
          }
        }
      }
    }

    // DISTINCTION INSTALLATIONS vs UTILISATEURS + IDENTIFIANT ANONYME LOCAL
    item {
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Périmètre & Confidentialité des Données",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = "• Installations : appareils dotés d'un identifiant technique aléatoire anonyme.\n" +
              "• Utilisateurs enregistrés : futurs comptes créés côté serveur.\n" +
              "• Utilisateurs actifs : activité synchronisée sur la période choisie.\n" +
              "• Secret médical : aucune donnée patient, observation ou analyse n'est jamais transmise.",
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
          Text(
            text = "Identifiant technique anonyme de cet appareil : ${snapshot?.localInstallUuid ?: "—"}",
            style = MaterialTheme.typography.labelSmall,
            color = MedicalBlue
          )
          Text(
            text = "Première initialisation locale : ${snapshot?.localInstallFirstSeen ?: "—"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }

    // FILTRES DE PÉRIODE
    item {
      Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Filtre de période",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(AdminPeriodFilter.entries) { period ->
            val selected = state.selectedPeriod == period
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(
                  if (selected) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.surfaceVariant
                )
                .clickable { viewModel.selectPeriod(period) }
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("admin_filter_${period.name.lowercase()}")
            ) {
              Text(
                text = period.label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
              )
            }
          }
        }

        if (state.selectedPeriod == AdminPeriodFilter.CUSTOM) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedTextField(
              value = state.customRange.startDateText,
              onValueChange = { viewModel.updateCustomRange(it, state.customRange.endDateText) },
              label = { Text("Début (JJ/MM/AAAA)") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = state.customRange.endDateText,
              onValueChange = { viewModel.updateCustomRange(state.customRange.startDateText, it) },
              label = { Text("Fin (JJ/MM/AAAA)") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }
          OutlinedButton(
            onClick = { viewModel.applyCustomRange() },
            modifier = Modifier.fillMaxWidth().height(48.dp)
          ) {
            Text("Actualiser la période")
          }
        }
      }
    }

    // STATISTIQUES GÉNÉRALES
    item {
      val gen = snapshot?.generalStats
      Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Statistiques générales",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground
        )
        MetricGridRow(
          leftTitle = "Installations",
          leftValue = formatCount(gen?.installationsCount),
          rightTitle = "Utilisateurs inscrits",
          rightValue = formatCount(gen?.registeredUsersCount)
        )
        MetricGridRow(
          leftTitle = "Utilisateurs actifs",
          leftValue = formatCount(gen?.activeUsersCount),
          rightTitle = "Nouveaux utilisateurs",
          rightValue = formatCount(gen?.newUsersCount)
        )
        MetricGridRow(
          leftTitle = "Actifs aujourd'hui",
          leftValue = formatCount(gen?.activeTodayCount),
          rightTitle = "Actifs semaine / mois",
          rightValue = "${formatCount(gen?.activeWeekCount)} / ${formatCount(gen?.activeMonthCount)}"
        )
      }
    }

    // STATISTIQUES DES ABONNEMENTS
    item {
      val subs = snapshot?.subscriptionStats
      Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Statistiques des abonnements",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground
        )
        MetricGridRow(
          leftTitle = "Abonnés PRO",
          leftValue = formatCount(subs?.proSubscribersCount),
          rightTitle = "Abonnés PRO PLUS",
          rightValue = formatCount(subs?.proPlusSubscribersCount)
        )
        MetricGridRow(
          leftTitle = "Abonnements actifs",
          leftValue = formatCount(subs?.activeSubscriptionsCount),
          rightTitle = "Utilisateurs gratuits",
          rightValue = formatCount(subs?.freeUsersCount)
        )
        MetricGridRow(
          leftTitle = "Abonnements expirés",
          leftValue = formatCount(subs?.expiredSubscriptionsCount),
          rightTitle = "Abonnements annulés",
          rightValue = formatCount(subs?.cancelledSubscriptionsCount)
        )
      }
    }

    // VISUALISATIONS & GRAPHIQUES
    item {
      AdminChartsCard(
        snapshot = snapshot,
        modifier = Modifier.padding(horizontal = 16.dp)
      )
    }

    // TABLEAU DE SUIVI DES ABONNEMENTS (LECTURE SEULE)
    item {
      SubscriptionTrackingTableCard(
        rows = snapshot?.trackingRows.orEmpty(),
        modifier = Modifier.padding(horizontal = 16.dp)
      )
    }

    // GESTION DU CODE D'ACCÈS PROPRIÉTAIRE (SI LOCAL)
    if (!state.isBackendAuthConfigured) {
      item {
        AdminPasswordChangeCard(
          message = state.passwordChangeMessage,
          isError = state.passwordChangeIsError,
          onChangePassword = { currentCode, newCode, confirmCode ->
            viewModel.changeLocalAccessCode(currentCode, newCode, confirmCode)
          },
          modifier = Modifier.padding(horizontal = 16.dp)
        )
      }
    }
  }
}

private fun formatCount(value: Int?): String = value?.toString() ?: "—"

@Composable
private fun MetricGridRow(
  leftTitle: String,
  leftValue: String,
  rightTitle: String,
  rightValue: String
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    AdminMetricTile(title = leftTitle, value = leftValue, modifier = Modifier.weight(1f))
    AdminMetricTile(title = rightTitle, value = rightValue, modifier = Modifier.weight(1f))
  }
}

@Composable
private fun AdminMetricTile(
  title: String,
  value: String,
  modifier: Modifier = Modifier
) {
  Card(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
        color = MaterialTheme.colorScheme.onSurface
      )
    }
  }
}

@Composable
private fun AdminChartsCard(
  snapshot: AdminDashboardSnapshot?,
  modifier: Modifier = Modifier
) {
  val points: List<UsageEvolutionPoint> = snapshot?.evolutionPoints.orEmpty()
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Default.BarChart,
          contentDescription = null,
          tint = MedicalBlue
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Évolution, croissance & répartition",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface
        )
      }

      if (points.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(16.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = "Aucune série statistique synchronisée.\nLes graphiques d'évolution, de croissance et de répartition Gratuit / PRO / PRO PLUS s'afficheront dès la connexion du service serveur.",
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
          )
        }
      } else {
        val maxVal = points.maxOf { maxOf(it.activeUsers, it.freeUsers + it.proUsers + it.proPlusUsers, 1) }
        val barColor = MedicalBlue
        val growthColor = MedicalTeal
        val axisColor = MaterialTheme.colorScheme.outline
        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
        ) {
          val stepW = size.width / points.size.coerceAtLeast(1)
          drawLine(
            color = axisColor,
            start = Offset(0f, size.height - 8f),
            end = Offset(size.width, size.height - 8f),
            strokeWidth = 2f
          )
          points.forEachIndexed { idx, pt ->
            val barW = stepW * 0.32f
            val hActive = (pt.activeUsers.toFloat() / maxVal) * (size.height - 20f)
            val hReg = (pt.newRegistrations.toFloat() / maxVal) * (size.height - 20f)
            val x = idx * stepW + stepW * 0.16f
            drawRect(
              color = barColor,
              topLeft = Offset(x, size.height - 8f - hActive),
              size = Size(barW, hActive)
            )
            drawRect(
              color = growthColor,
              topLeft = Offset(x + barW + 4f, size.height - 8f - hReg),
              size = Size(barW, hReg)
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SubscriptionTrackingTableCard(
  rows: List<SubscriptionTrackingRow>,
  modifier: Modifier = Modifier
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = "Tableau de suivi des abonnements (Lecture seule)",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface
      )

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant)
          .padding(horizontal = 8.dp, vertical = 8.dp)
      ) {
        Text("ID", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
        Text("Formule", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1.1f))
        Text("Début", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.9f))
        Text("Exp.", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.9f))
        Text("Statut", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.9f))
      }

      if (rows.isEmpty()) {
        Text(
          text = "Aucun abonnement synchronisé pour la période sélectionnée.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 8.dp)
        )
      } else {
        rows.forEach { row ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 6.dp)
          ) {
            Text(row.userId, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(row.plan.displayTitle, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.1f))
            Text(row.startDate, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.9f))
            Text(row.expirationDate, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.9f))
            Text(row.status.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.9f))
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        }
      }
    }
  }
}

@Composable
private fun AdminPasswordChangeCard(
  message: String?,
  isError: Boolean,
  onChangePassword: (currentCode: String, newCode: String, confirmCode: String) -> Unit,
  modifier: Modifier = Modifier
) {
  var expanded by remember { mutableStateOf(false) }
  var currentCode by remember { mutableStateOf("") }
  var newCode by remember { mutableStateOf("") }
  var confirmCode by remember { mutableStateOf("") }

  Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { expanded = !expanded },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Sécurité & Code d'accès propriétaire",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = if (expanded) "Modifier votre code personnel d'administration" else "Appuyer pour modifier votre code d'accès",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Icon(
          imageVector = Icons.Default.Lock,
          contentDescription = null,
          tint = MedicalBlue
        )
      }

      if (expanded) {
        OutlinedTextField(
          value = currentCode,
          onValueChange = { currentCode = it },
          label = { Text("Code actuel") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("admin_change_current_input"),
          shape = RoundedCornerShape(12.dp)
        )
        OutlinedTextField(
          value = newCode,
          onValueChange = { newCode = it },
          label = { Text("Nouveau code (8 car. min)") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("admin_change_new_input"),
          shape = RoundedCornerShape(12.dp)
        )
        OutlinedTextField(
          value = confirmCode,
          onValueChange = { confirmCode = it },
          label = { Text("Confirmer le nouveau code") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("admin_change_confirm_input"),
          shape = RoundedCornerShape(12.dp)
        )
        if (!message.isNullOrBlank()) {
          Text(
            text = message,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (isError) AlertRed else AlertGreen
          )
        }
        Button(
          onClick = { onChangePassword(currentCode, newCode, confirmCode) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_change_submit"),
          shape = RoundedCornerShape(12.dp)
        ) {
          Text("Mettre à jour le code", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}
