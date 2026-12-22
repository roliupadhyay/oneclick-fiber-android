package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.ui.theme.VerificationSuccessEmerald

@Composable
fun CustomerDashboardScreen(
  session: VerifiedCustomerSession,
  firestoreDatabaseId: String,
  onBookNewConnectionClick: () -> Unit,
  onFiberPlansClick: () -> Unit = {},
  onRenewPlanClick: () -> Unit = {},
  onViewReceiptClick: () -> Unit = {},
  onProfileClick: () -> Unit = {},
  onLogoutClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onLogoutClick() }
  val colorScheme = MaterialTheme.colorScheme

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors =
                listOf(
                  colorScheme.primary.copy(alpha = 0.08f),
                  colorScheme.background,
                  colorScheme.background,
                )
            )
          )
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = VerificationSuccessEmerald.copy(alpha = 0.16f),
          border = BorderStroke(1.5.dp, VerificationSuccessEmerald),
          modifier = Modifier.size(68.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.VerifiedUser,
              contentDescription = null,
              tint = VerificationSuccessEmerald,
              modifier = Modifier.size(34.dp),
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = stringResource(id = R.string.dashboard_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("dashboard_title"),
          )
          Text(
            text = stringResource(id = R.string.dashboard_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        Surface(
          shape = MaterialTheme.shapes.large,
          color = colorScheme.surface,
          border = BorderStroke(1.dp, colorScheme.outline),
          modifier = Modifier.fillMaxWidth().testTag("dashboard_session_card"),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
            DashboardRow(
              label = stringResource(id = R.string.dashboard_verified_via),
              value = session.channel.label,
              valueColor = VerificationSuccessEmerald,
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 10.dp),
              color = colorScheme.outline,
            )
            DashboardRow(
              label =
                stringResource(
                  id =
                    if (session.channel == OtpChannel.EMAIL) R.string.dashboard_email
                    else R.string.dashboard_mobile
                ),
              value =
                if (session.channel == OtpChannel.EMAIL) session.identifier
                else "+91 ${session.identifier}",
              monospace = true,
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 10.dp),
              color = colorScheme.outline,
            )
            DashboardRow(
              label = stringResource(id = R.string.dashboard_database_label),
              value = firestoreDatabaseId,
              monospace = true,
            )
          }
        }

        Button(
          onClick = onRenewPlanClick,
          modifier = Modifier.fillMaxWidth().height(54.dp).testTag("dashboard_renew_button"),
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.secondary,
              contentColor = colorScheme.onSecondary,
            ),
        ) {
          Icon(
            imageVector = Icons.Rounded.Bolt,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.home_renew_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onFiberPlansClick,
            modifier = Modifier.weight(1f).height(50.dp).testTag("dashboard_plans_button"),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.7f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
          ) {
            Icon(
              imageVector = Icons.Rounded.Speed,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
              text = stringResource(id = R.string.home_plans_button),
              style = MaterialTheme.typography.labelMedium,
            )
          }

          OutlinedButton(
            onClick = onViewReceiptClick,
            modifier = Modifier.weight(1f).height(50.dp).testTag("dashboard_receipt_button"),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
          ) {
            Icon(
              imageVector = Icons.Rounded.ReceiptLong,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
              text = stringResource(id = R.string.receipt_print_button),
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }

        OutlinedButton(
          onClick = onBookNewConnectionClick,
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("dashboard_book_button"),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.6f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.secondary),
        ) {
          Icon(
            imageVector = Icons.Rounded.AddCircleOutline,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.booking_cta_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        OutlinedButton(
          onClick = onProfileClick,
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("dashboard_profile_button"),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.7f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
        ) {
          Icon(
            imageVector = Icons.Rounded.ManageAccounts,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.dashboard_profile_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        OutlinedButton(
          onClick = onLogoutClick,
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("dashboard_logout_button"),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.25.dp, colorScheme.outline),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurfaceVariant),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Logout,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.dashboard_logout_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

@Composable
private fun DashboardRow(
  label: String,
  value: String,
  valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
  monospace: Boolean = false,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(0.36f),
    )
    Text(
      text = value,
      style =
        if (monospace) {
          MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace)
        } else {
          MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
        },
      color = valueColor,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(0.64f),
    )
  }
}
