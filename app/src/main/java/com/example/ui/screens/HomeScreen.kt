package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.AppNotice
import com.example.data.AppUpdateConfig
import com.example.data.OneClickLinks
import com.example.ui.theme.DeepNavyGradientStart
import com.example.ui.theme.OneClickFiberTheme
import com.example.ui.theme.VerificationSuccessEmerald
import kotlinx.coroutines.launch

@Composable
fun OneClickHomeScreen(
  versionName: String,
  notices: List<AppNotice> = emptyList(),
  unreadNoticeCount: Int = 0,
  activeSession: VerifiedCustomerSession? = null,
  availableUpdate: AppUpdateConfig? = null,
  onUpdateBannerClick: () -> Unit = {},
  onBellClick: () -> Unit = {},
  onBookNowClick: (() -> Unit)? = null,
  onCustomerLoginClick: (() -> Unit)? = null,
  onOpenDashboardClick: () -> Unit = {},
  onFiberPlansClick: () -> Unit = {},
  onRenewPlanClick: () -> Unit = {},
  onViewReceiptClick: () -> Unit = {},
  onTrackConnectionClick: () -> Unit = {},
  onWifiRadarClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val bookingNotice = stringResource(id = R.string.booking_next_step_notice)
  val loginNotice = stringResource(id = R.string.login_next_step_notice)
  val whatsappError = stringResource(id = R.string.whatsapp_open_error)
  val whatsappGreeting = stringResource(id = R.string.whatsapp_support_prefill, versionName)

  var contentVisible by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { contentVisible = true }

  val colorScheme = MaterialTheme.colorScheme

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = {
      SnackbarHost(hostState = snackbarHostState) { data ->
        Snackbar(
          snackbarData = data,
          containerColor = colorScheme.surfaceVariant,
          contentColor = colorScheme.onSurface,
          shape = MaterialTheme.shapes.medium,
        )
      }
    },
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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        BrandTopHeader(
          versionName = versionName,
          unreadNoticeCount = unreadNoticeCount,
          onBellClick = onBellClick,
        )

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f), thickness = 1.dp)

        AnimatedVisibility(
          visible = contentVisible,
          enter =
            fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
              slideInVertically(
                initialOffsetY = { it / 12 },
                animationSpec =
                  spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                  ),
              ),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (availableUpdate != null) {
              UpdateAvailableBanner(
                versionLabel =
                  availableUpdate.versionLabel.ifBlank { "v${availableUpdate.versionCode}" },
                onClick = onUpdateBannerClick,
              )
            }

            // Only display a live announcement banner when real notices exist in Firestore
            val latestNotice = notices.firstOrNull()
            if (latestNotice != null) {
              LiveAnnouncementBanner(
                notice = latestNotice,
                onClick = onBellClick,
              )
            }

            NewConnectionHeroCard(
              onBookClick = {
                if (onBookNowClick != null) {
                  onBookNowClick()
                } else {
                  scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                      message = bookingNotice,
                      duration = SnackbarDuration.Short,
                    )
                  }
                }
              }
            )

            CustomerLoginCard(
              activeSession = activeSession,
              onLoginClick = {
                if (activeSession != null) {
                  onOpenDashboardClick()
                } else if (onCustomerLoginClick != null) {
                  onCustomerLoginClick()
                } else {
                  scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                      message = loginNotice,
                      duration = SnackbarDuration.Short,
                    )
                  }
                }
              },
            )

            PlansAndQuickActionsCard(
              onFiberPlansClick = onFiberPlansClick,
              onRenewPlanClick = onRenewPlanClick,
              onViewReceiptClick = onViewReceiptClick,
              onTrackConnectionClick = onTrackConnectionClick,
            )

            WifiRadarHomeCard(onClick = onWifiRadarClick)

            WhatsAppSupportCard(
              onWhatsAppClick = {
                val encodedText = Uri.encode(whatsappGreeting)
                val uri =
                  Uri.parse("https://wa.me/${OneClickLinks.SUPPORT_WHATSAPP_NUMBER}?text=$encodedText")
                val intent = Intent(Intent.ACTION_VIEW, uri)
                try {
                  context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                  scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                      message = whatsappError,
                      duration = SnackbarDuration.Short,
                    )
                  }
                }
              }
            )

            CommunityAndSocialCard()
          }
        }

        var selectedPolicy by remember { mutableStateOf<Pair<String, String>?>(null) }
        LegalPolicyFooterSection(
          onOpenPolicy = { title, resKey -> selectedPolicy = title to resKey }
        )

        selectedPolicy?.let { (title, resKey) ->
          val contentText = stringResource(
            id = when (resKey) {
              "policy_refund_content" -> R.string.policy_refund_content
              "policy_privacy_content" -> R.string.policy_privacy_content
              else -> R.string.policy_terms_content
            }
          )
          LegalPolicyDialog(
            title = title,
            content = contentText,
            onDismiss = { selectedPolicy = null },
          )
        }

        Text(
          text =
            stringResource(
              id = R.string.about_version_footer,
              versionName,
              BuildConfig.VERSION_CODE,
            ),
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
          modifier = Modifier.align(Alignment.CenterHorizontally).testTag("home_version_footer"),
        )

        Spacer(modifier = Modifier.height(8.dp))
      }
    }
  }
}

@Composable
private fun BrandTopHeader(
  versionName: String,
  unreadNoticeCount: Int,
  onBellClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Row(
    modifier = modifier.fillMaxWidth().testTag("brand_header"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      modifier = Modifier.weight(1f).padding(end = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier.size(48.dp).testTag("brand_logo"),
      ) {
        val logoBitmap =
          rememberSampledDrawableBitmap(
            resId = R.drawable.oneclick_fiber_icon_1797955260397,
            maxDimensionPx = 256,
          )
        if (logoBitmap != null) {
          Image(
            bitmap = logoBitmap,
            contentDescription = stringResource(id = R.string.brand_logo_description),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)),
          )
        } else {
          Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Bolt,
              contentDescription = stringResource(id = R.string.brand_logo_description),
              tint = colorScheme.primary,
              modifier = Modifier.size(26.dp),
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = stringResource(id = R.string.brand_full_name),
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = colorScheme.onBackground,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("brand_title"),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.LocationOn,
            contentDescription = stringResource(id = R.string.location_icon_description),
            tint = colorScheme.primary,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = stringResource(id = R.string.brand_location_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      // Bell Icon opening Notice Center Sheet (48.dp touch target)
      Box(contentAlignment = Alignment.Center) {
        IconButton(
          onClick = onBellClick,
          modifier = Modifier.testTag("notices_bell_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Notifications,
            contentDescription = stringResource(id = R.string.notices_bell_description),
            tint = if (unreadNoticeCount > 0) colorScheme.secondary else colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
          )
        }
        if (unreadNoticeCount > 0) {
          Box(
            modifier =
              Modifier.align(Alignment.TopEnd)
                .offset(x = (-9).dp, y = 9.dp)
                .size(10.dp)
                .clip(CircleShape)
                .background(colorScheme.secondary)
          )
        }
      }

      // Real compiled BuildConfig.VERSION_NAME badge (zero hardcoded version strings)
      Surface(
        shape = RoundedCornerShape(50),
        color = colorScheme.primaryContainer,
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.testTag("version_badge"),
      ) {
        Text(
          text = versionName,
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.primary,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
      }
    }
  }
}

@Composable
private fun UpdateAvailableBanner(
  versionLabel: String,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick)
        .testTag("home_update_banner"),
    shape = MaterialTheme.shapes.medium,
    color = colorScheme.secondaryContainer,
    border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.65f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.SystemUpdate,
        contentDescription = null,
        tint = colorScheme.secondary,
        modifier = Modifier.size(22.dp),
      )
      Text(
        text = stringResource(id = R.string.update_banner_title, versionLabel),
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        color = colorScheme.onSurface,
        modifier = Modifier.weight(1f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = stringResource(id = R.string.update_banner_action),
        style = MaterialTheme.typography.labelLarge,
        color = colorScheme.secondary,
      )
    }
  }
}

@Composable
private fun LiveAnnouncementBanner(
  notice: AppNotice,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val isHighPriority = notice.priority.equals("high", ignoreCase = true)
  val accentColor = if (isHighPriority) colorScheme.secondary else colorScheme.primary

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick)
        .testTag("live_announcement_banner"),
    shape = MaterialTheme.shapes.medium,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = accentColor.copy(alpha = 0.14f),
        modifier = Modifier.size(38.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.Campaign,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = stringResource(id = R.string.notices_live_eyebrow),
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = accentColor,
        )
        Text(
          text = notice.title,
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Text(
        text = stringResource(id = R.string.notices_view_all),
        style = MaterialTheme.typography.labelMedium,
        color = accentColor,
      )
    }
  }
}

@Composable
private fun NewConnectionHeroCard(
  onBookClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val borderBrush =
    Brush.linearGradient(
      colors =
        listOf(
          colorScheme.secondary.copy(alpha = 0.65f),
          colorScheme.primary.copy(alpha = 0.45f),
          colorScheme.outline,
        )
    )

  Surface(
    modifier = modifier.fillMaxWidth().testTag("booking_hero_card"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.25.dp, borderBrush),
    tonalElevation = 4.dp,
    shadowElevation = 12.dp,
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      val heroBitmap =
        rememberSampledDrawableBitmap(
          resId = R.drawable.img_fiber_hero_bg_1797956522732,
          maxDimensionPx = 960,
        )
      if (heroBitmap != null) {
        Image(
          bitmap = heroBitmap,
          contentDescription = stringResource(id = R.string.hero_bg_description),
          contentScale = ContentScale.Crop,
          alpha = 0.42f,
          modifier = Modifier.matchParentSize(),
        )
      } else {
        Box(
          modifier =
            Modifier.matchParentSize()
              .background(
                Brush.linearGradient(
                  colors =
                    listOf(
                      colorScheme.primaryContainer.copy(alpha = 0.35f),
                      colorScheme.surface,
                    )
                )
              )
        )
      }

      Box(
        modifier =
          Modifier.matchParentSize()
            .background(
              Brush.linearGradient(
                colors =
                  listOf(
                    colorScheme.surface.copy(alpha = 0.94f),
                    DeepNavyGradientStart.copy(alpha = 0.78f),
                    colorScheme.background.copy(alpha = 0.58f),
                  )
              )
            )
      )

      Column(
        modifier = Modifier.fillMaxWidth().padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Bolt,
              contentDescription = null,
              tint = colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = stringResource(id = R.string.booking_offer_eyebrow),
              style = MaterialTheme.typography.labelMedium,
              color = colorScheme.primary,
            )
          }

          Surface(
            shape = RoundedCornerShape(50),
            color = colorScheme.secondary,
            contentColor = colorScheme.onSecondary,
            shadowElevation = 6.dp,
            modifier = Modifier.testTag("booking_price_badge"),
          ) {
            Text(
              text = stringResource(id = R.string.booking_offer_badge),
              style = MaterialTheme.typography.labelLarge,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = stringResource(id = R.string.booking_card_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onBackground,
          )
          Text(
            text = stringResource(id = R.string.booking_card_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = colorScheme.onSurfaceVariant,
          )
        }

        Button(
          onClick = onBookClick,
          modifier = Modifier.fillMaxWidth().height(54.dp).testTag("book_now_button"),
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.secondary,
              contentColor = colorScheme.onSecondary,
            ),
          contentPadding = PaddingValues(horizontal = 20.dp),
          elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
        ) {
          Text(
            text = stringResource(id = R.string.booking_cta_button),
            style = MaterialTheme.typography.labelLarge,
          )
          Spacer(modifier = Modifier.size(8.dp))
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun CustomerLoginCard(
  activeSession: VerifiedCustomerSession?,
  onLoginClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val isLoggedIn = activeSession != null
  val signedInId =
    activeSession?.let {
      if (it.channel == OtpChannel.EMAIL) it.identifier else "+91 ${it.identifier}"
    }.orEmpty()

  Surface(
    modifier = modifier.fillMaxWidth().testTag("customer_login_card"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border =
      BorderStroke(
        1.dp,
        if (isLoggedIn) VerificationSuccessEmerald.copy(alpha = 0.65f) else colorScheme.outline,
      ),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(22.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color =
            if (isLoggedIn) VerificationSuccessEmerald.copy(alpha = 0.16f)
            else colorScheme.primaryContainer,
          border =
            BorderStroke(
              1.dp,
              if (isLoggedIn) VerificationSuccessEmerald.copy(alpha = 0.5f)
              else colorScheme.primary.copy(alpha = 0.35f),
            ),
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector =
                if (isLoggedIn) Icons.Rounded.VerifiedUser else Icons.Rounded.Person,
              contentDescription = null,
              tint = if (isLoggedIn) VerificationSuccessEmerald else colorScheme.primary,
              modifier = Modifier.size(24.dp),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text =
              stringResource(
                id = if (isLoggedIn) R.string.home_welcome_back_title else R.string.login_card_title
              ),
            style = MaterialTheme.typography.titleLarge,
            color = colorScheme.onSurface,
          )
          Text(
            text =
              if (isLoggedIn) stringResource(id = R.string.home_welcome_back_subtitle, signedInId)
              else stringResource(id = R.string.login_card_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }

      OutlinedButton(
        onClick = onLoginClick,
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("customer_login_button"),
        shape = MaterialTheme.shapes.medium,
        border =
          BorderStroke(
            1.25.dp,
            if (isLoggedIn) VerificationSuccessEmerald.copy(alpha = 0.8f)
            else colorScheme.primary.copy(alpha = 0.75f),
          ),
        colors =
          ButtonDefaults.outlinedButtonColors(
            containerColor =
              if (isLoggedIn) VerificationSuccessEmerald.copy(alpha = 0.14f)
              else colorScheme.primaryContainer.copy(alpha = 0.35f),
            contentColor = if (isLoggedIn) VerificationSuccessEmerald else colorScheme.primary,
          ),
        contentPadding = PaddingValues(horizontal = 20.dp),
      ) {
        Text(
          text =
            stringResource(
              id =
                if (isLoggedIn) R.string.home_open_dashboard_button else R.string.login_cta_button
            ),
          style = MaterialTheme.typography.labelLarge,
        )
        Spacer(modifier = Modifier.size(8.dp))
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun PlansAndQuickActionsCard(
  onFiberPlansClick: () -> Unit,
  onRenewPlanClick: () -> Unit,
  onViewReceiptClick: () -> Unit,
  onTrackConnectionClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    modifier = modifier.fillMaxWidth().testTag("home_plans_actions_card"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colorScheme.primaryContainer,
          border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Speed,
              contentDescription = null,
              tint = colorScheme.primary,
              modifier = Modifier.size(24.dp),
            )
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(id = R.string.home_plans_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )
          Text(
            text = stringResource(id = R.string.home_plans_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }

      // Row 1 of clean 2x2 Quick Actions Grid: Renew Plan & Fiber Plans
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onRenewPlanClick,
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.secondary,
              contentColor = colorScheme.onSecondary,
            ),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.weight(1f).height(50.dp).testTag("home_renew_plan_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Bolt,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(6.dp))
          Text(
            text = stringResource(id = R.string.home_renew_button),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = onFiberPlansClick,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.75f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = colorScheme.primaryContainer.copy(alpha = 0.25f),
              contentColor = colorScheme.primary,
            ),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.weight(1f).height(50.dp).testTag("home_fiber_plans_button"),
        ) {
          Text(
            text = stringResource(id = R.string.home_plans_button),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      // Row 2 of clean 2x2 Quick Actions Grid: Track Booking & View Bill
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onTrackConnectionClick,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, colorScheme.outline),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
          contentPadding = PaddingValues(horizontal = 10.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("home_track_connection_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.TrackChanges,
            contentDescription = null,
            modifier = Modifier.size(17.dp),
          )
          Spacer(modifier = Modifier.size(6.dp))
          Text(
            text = stringResource(id = R.string.home_track_connection_button),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = onViewReceiptClick,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, colorScheme.outline),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
          contentPadding = PaddingValues(horizontal = 10.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("home_view_receipt_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.ReceiptLong,
            contentDescription = null,
            modifier = Modifier.size(17.dp),
          )
          Spacer(modifier = Modifier.size(6.dp))
          Text(
            text = stringResource(id = R.string.receipt_print_button),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun WifiRadarHomeCard(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.large)
        .clickable(onClick = onClick)
        .testTag("home_wifi_radar_card"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colorScheme.primaryContainer,
          border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Wifi,
              contentDescription = null,
              tint = colorScheme.primary,
              modifier = Modifier.size(24.dp),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(
            text = stringResource(id = R.string.home_wifi_radar_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )
          Text(
            text = stringResource(id = R.string.home_wifi_radar_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }

      OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("home_wifi_radar_button"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.75f)),
        colors =
          ButtonDefaults.outlinedButtonColors(
            containerColor = colorScheme.primaryContainer.copy(alpha = 0.25f),
            contentColor = colorScheme.primary,
          ),
      ) {
        Icon(
          imageVector = Icons.Rounded.Wifi,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
          text = stringResource(id = R.string.home_wifi_radar_button),
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

@Composable
private fun WhatsAppSupportCard(
  onWhatsAppClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    modifier = modifier.fillMaxWidth().testTag("whatsapp_support_card"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.45f)),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = VerificationSuccessEmerald.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.4f)),
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Chat,
              contentDescription = null,
              tint = VerificationSuccessEmerald,
              modifier = Modifier.size(24.dp),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(
            text = stringResource(id = R.string.whatsapp_support_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )
          Text(
            text = stringResource(id = R.string.whatsapp_support_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }

      OutlinedButton(
        onClick = onWhatsAppClick,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("whatsapp_support_button"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.25.dp, VerificationSuccessEmerald.copy(alpha = 0.75f)),
        colors =
          ButtonDefaults.outlinedButtonColors(
            containerColor = VerificationSuccessEmerald.copy(alpha = 0.12f),
            contentColor = VerificationSuccessEmerald,
          ),
        contentPadding = PaddingValues(horizontal = 16.dp),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Chat,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
          text = stringResource(id = R.string.whatsapp_support_button),
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun CommunityAndSocialCard(
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    modifier = modifier.fillMaxWidth().testTag("community_social_card"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colorScheme.primaryContainer,
          border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Star,
              contentDescription = null,
              tint = colorScheme.primary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(id = R.string.home_community_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )
          Text(
            text = stringResource(id = R.string.home_community_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = {
            runCatching {
              val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://share.google/aIKSZfDkHM8kPh8c7"))
              context.startActivity(intent)
            }
          },
          shape = MaterialTheme.shapes.medium,
          colors = ButtonDefaults.buttonColors(
            containerColor = colorScheme.secondary,
            contentColor = colorScheme.onSecondary,
          ),
          contentPadding = PaddingValues(horizontal = 8.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("rate_google_button"),
        ) {
          Text(
            text = stringResource(id = R.string.home_rate_google_button),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = {
            runCatching {
              val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/oneclickinternetbroadband/"))
              context.startActivity(intent)
            }
          },
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.75f)),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colorScheme.primaryContainer.copy(alpha = 0.25f),
            contentColor = colorScheme.primary,
          ),
          contentPadding = PaddingValues(horizontal = 8.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("follow_insta_button"),
        ) {
          Text(
            text = stringResource(id = R.string.home_follow_insta_button),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun LegalPolicyFooterSection(
  onOpenPolicy: (String, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(id = R.string.footer_terms_link),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = colorScheme.primary,
        modifier = Modifier
          .clickable { onOpenPolicy("Terms & Conditions", "policy_terms_content") }
          .padding(horizontal = 6.dp, vertical = 4.dp)
          .testTag("footer_terms_link"),
      )
      Text(text = " • ", color = colorScheme.onSurfaceVariant)
      Text(
        text = stringResource(id = R.string.footer_refund_link),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = colorScheme.primary,
        modifier = Modifier
          .clickable { onOpenPolicy("Strict No Refund Policy", "policy_refund_content") }
          .padding(horizontal = 6.dp, vertical = 4.dp)
          .testTag("footer_refund_link"),
      )
      Text(text = " • ", color = colorScheme.onSurfaceVariant)
      Text(
        text = stringResource(id = R.string.footer_privacy_link),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = colorScheme.primary,
        modifier = Modifier
          .clickable { onOpenPolicy("Privacy Policy", "policy_privacy_content") }
          .padding(horizontal = 6.dp, vertical = 4.dp)
          .testTag("footer_privacy_link"),
      )
    }

    Text(
      text = stringResource(id = R.string.footer_registered_address),
      style = MaterialTheme.typography.labelSmall,
      color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
      textAlign = TextAlign.Center,
      modifier = Modifier.testTag("footer_address"),
    )
  }
}

@Composable
private fun LegalPolicyDialog(
  title: String,
  content: String,
  onDismiss: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  androidx.compose.material3.AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = colorScheme.onSurface,
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = content,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
      ) {
        Text(stringResource(id = R.string.policy_dialog_close))
      }
    },
    containerColor = colorScheme.surface,
    shape = MaterialTheme.shapes.large,
    modifier = Modifier.testTag("legal_policy_dialog"),
  )
}

@Composable
private fun rememberSampledDrawableBitmap(
  @DrawableRes resId: Int,
  maxDimensionPx: Int,
): ImageBitmap? {
  val context = LocalContext.current
  return remember(resId, maxDimensionPx) {
    runCatching {
      val boundsOpts =
        BitmapFactory.Options().apply {
          inJustDecodeBounds = true
          inScaled = false
        }
      BitmapFactory.decodeResource(context.resources, resId, boundsOpts)
      var sampleSize = 1
      val rawMax = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
      while (rawMax > 0 && rawMax / sampleSize > maxDimensionPx) {
        sampleSize *= 2
      }
      val decodeOpts =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inScaled = false
        }
      BitmapFactory.decodeResource(context.resources, resId, decodeOpts)?.asImageBitmap()
    }.getOrNull()
  }
}

@Preview(showBackground = true, backgroundColor = 0xFF090D16)
@Composable
private fun OneClickHomeScreenPreview() {
  OneClickFiberTheme {
    OneClickHomeScreen(versionName = BuildConfig.VERSION_NAME)
  }
}
