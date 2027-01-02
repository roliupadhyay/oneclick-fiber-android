package com.example.ui.screens

import android.net.Uri as AndroidUri
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.CustomerAccountSummary
import com.example.data.LiveTvChannel
import com.example.data.UlkaAppLauncher
import com.example.data.UlkaLaunchOutcome
import com.example.ui.components.OneClickBackButton
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import com.example.ui.theme.VibrantBlue
import com.example.R
import com.example.ui.ulkatv.UlkaTvUiState
import kotlinx.coroutines.launch

/**
 * Prominent Home Screen entry card opening the dedicated ULKA TV & Live Channels Hub.
 */
@Composable
fun UlkaTvHomeEntryCard(
  isUlkaActive: Boolean,
  liveChannelCount: Int,
  onOpenHubClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val statusColor = if (isUlkaActive) VerificationSuccessEmerald else GoldAmber

  Surface(
    modifier = modifier.fillMaxWidth().testTag("home_ulka_tv_entry_card"),
    shape = RoundedCornerShape(22.dp),
    color = Color.Transparent,
    shadowElevation = 4.dp,
    onClick = onOpenHubClick,
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.linearGradient(
              colors = listOf(Color(0xFF07143A), RoyalBluePrimary, VibrantBlue)
            )
          )
          .padding(18.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier.size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.LiveTv,
              contentDescription = "ULKA TV and Live Channels",
              tint = Color.White,
              modifier = Modifier.size(26.dp),
            )
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = "ULKA TV & Live Channels",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Text(
              text =
                if (liveChannelCount > 0) {
                  "350+ Live TV via Ulka Lite • $liveChannelCount FTA channel(s) ready"
                } else {
                  "350+ Live TV via Ulka Lite • 1-Tap Pack Manager & FTA Player"
                },
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.86f),
            )
          }
          Surface(
            shape = RoundedCornerShape(50),
            color = statusColor.copy(alpha = 0.22f),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.7f)),
          ) {
            Text(
              text = if (isUlkaActive) "ACTIVE" else "ADD-ON",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp),
              color = Color.White,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              maxLines = 1,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = if (isUlkaActive) "Open player & launch Ulka Lite" else "Activate free/add-on or watch FTA",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White.copy(alpha = 0.92f),
          )
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "Open Hub",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = RoyalBluePrimary,
              )
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = RoyalBluePrimary,
                modifier = Modifier.size(15.dp),
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UlkaTvHubScreen(
  uiState: UlkaTvUiState,
  activeSession: VerifiedCustomerSession?,
  customerSummary: CustomerAccountSummary,
  onBackClick: () -> Unit,
  onLoginClick: () -> Unit,
  onRequestActivationClick: () -> Unit,
  onClearActivationFeedback: () -> Unit,
  onSelectCategory: (String) -> Unit,
  onSelectChannel: (String) -> Unit,
  onStepChannel: (Int) -> Unit,
  onRefreshInstallStatus: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  val colorScheme = MaterialTheme.colorScheme

  var isMuted by rememberSaveable { mutableStateOf(false) }
  var reloadToken by remember { mutableIntStateOf(0) }
  var isFullScreen by remember { mutableStateOf(false) }

  BackHandler {
    if (isFullScreen) isFullScreen = false else onBackClick()
  }

  LaunchedEffect(Unit) {
    onRefreshInstallStatus()
  }

  LaunchedEffect(uiState.activationError) {
    val err = uiState.activationError ?: return@LaunchedEffect
    snackbarHostState.currentSnackbarData?.dismiss()
    snackbarHostState.showSnackbar(err, duration = SnackbarDuration.Long)
    onClearActivationFeedback()
  }

  LaunchedEffect(uiState.activationSubmittedId) {
    val id = uiState.activationSubmittedId ?: return@LaunchedEffect
    snackbarHostState.currentSnackbarData?.dismiss()
    snackbarHostState.showSnackbar(
      "ULKA TV activation request submitted (#${id.take(8).uppercase()}). Admin will approve shortly.",
      duration = SnackbarDuration.Long,
    )
  }

  val registeredMobile =
    customerSummary.mobile.ifBlank {
      if (activeSession != null && activeSession.channel != OtpChannel.EMAIL) {
        activeSession.identifier
      } else {
        ""
      }
    }.trim()

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("ulka_tv_hub_screen"),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = {
      SnackbarHost(hostState = snackbarHostState) { data ->
        Snackbar(
          snackbarData = data,
          containerColor = colorScheme.inverseSurface,
          contentColor = colorScheme.inverseOnSurface,
          shape = MaterialTheme.shapes.medium,
        )
      }
    },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "ULKA TV & Live Channels",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
              color = colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "OneClick Internet Broadband",
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
        },
        navigationIcon = {
          Box(modifier = Modifier.padding(start = 8.dp, end = 4.dp)) {
            OneClickBackButton(
              onClick = onBackClick,
              modifier = Modifier.testTag("ulka_tv_back_button"),
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = colorScheme.background,
            scrolledContainerColor = colorScheme.surface,
          ),
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.widthIn(max = 640.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // 1. ULKA TV Subscription Card (Synced with Customer Profile)
        UlkaSubscriptionHeroCard(
          isLoggedIn = activeSession != null,
          summary = customerSummary,
          registeredMobile = registeredMobile,
          isSubmitting = uiState.isSubmittingActivation,
          hasPendingRequest = uiState.hasPendingActivationRequest,
          pendingRequestId = uiState.activationSubmittedId ?: uiState.latestActivationStatus?.requestId,
          onLoginClick = onLoginClick,
          onRequestActivationClick = onRequestActivationClick,
        )

        // 2. 1-Tap Smart App Launcher (Ulka Lite & My ULKA TV)
        UlkaSmartAppLauncherCard(
          isUlkaLiteInstalled = uiState.isUlkaLiteInstalled,
          isMyUlkaInstalled = uiState.isMyUlkaInstalled,
          onOpenUlkaLiteClick = {
            when (
              val outcome =
                UlkaAppLauncher.launchAppOrPlayStore(
                  context = context,
                  packageName = UlkaAppLauncher.ULKA_LITE_PACKAGE,
                  playStoreUrl = UlkaAppLauncher.ULKA_LITE_PLAY_STORE_URL,
                )
            ) {
              is UlkaLaunchOutcome.LaunchedApp -> Unit
              is UlkaLaunchOutcome.OpenedPlayStore -> {
                scope.launch {
                  snackbarHostState.showSnackbar("Ulka Lite not installed — opening Play Store.")
                }
              }
              is UlkaLaunchOutcome.Failed -> {
                scope.launch { snackbarHostState.showSnackbar(outcome.message) }
              }
            }
          },
          onOpenMyUlkaClick = {
            when (
              val outcome =
                UlkaAppLauncher.launchAppOrPlayStore(
                  context = context,
                  packageName = UlkaAppLauncher.MY_ULKA_PACKAGE,
                  playStoreUrl = UlkaAppLauncher.MY_ULKA_PLAY_STORE_URL,
                )
            ) {
              is UlkaLaunchOutcome.LaunchedApp -> Unit
              is UlkaLaunchOutcome.OpenedPlayStore -> {
                scope.launch {
                  snackbarHostState.showSnackbar("My ULKA TV not installed — opening Play Store.")
                }
              }
              is UlkaLaunchOutcome.Failed -> {
                scope.launch { snackbarHostState.showSnackbar(outcome.message) }
              }
            }
          },
        )

        // 3. In-App Free-to-Air (FTA) & Local Channels Player (Media3 ExoPlayer)
        UlkaLiveChannelsPlayerSection(
          uiState = uiState,
          isMuted = isMuted,
          reloadToken = reloadToken,
          onToggleMute = { isMuted = !isMuted },
          onReload = { reloadToken++ },
          onFullScreenClick = { isFullScreen = true },
          onSelectCategory = onSelectCategory,
          onSelectChannel = { channel ->
            onSelectChannel(channel.id)
            reloadToken++
          },
        )

        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }

  val activeChannel = uiState.selectedChannel
  if (isFullScreen && activeChannel != null) {
    FullScreenLiveChannelDialog(
      channel = activeChannel,
      isMuted = isMuted,
      reloadToken = reloadToken,
      canStep = uiState.filteredChannels.size > 1,
      onToggleMute = { isMuted = !isMuted },
      onReload = { reloadToken++ },
      onPrevChannel = {
        onStepChannel(-1)
        reloadToken++
      },
      onNextChannel = {
        onStepChannel(1)
        reloadToken++
      },
      onDismiss = { isFullScreen = false },
    )
  }
}

@Composable
private fun UlkaSubscriptionHeroCard(
  isLoggedIn: Boolean,
  summary: CustomerAccountSummary,
  registeredMobile: String,
  isSubmitting: Boolean,
  hasPendingRequest: Boolean,
  pendingRequestId: String?,
  onLoginClick: () -> Unit,
  onRequestActivationClick: () -> Unit,
) {
  val isActive = summary.isUlkaTvActive
  val badgeColor =
    when {
      isActive -> VerificationSuccessEmerald
      hasPendingRequest -> Color(0xFF38BDF8)
      else -> GoldAmber
    }
  val badgeLabel =
    when {
      isActive -> "ACTIVE"
      hasPendingRequest -> "REQUEST PENDING"
      else -> "NOT ACTIVATED"
    }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = Color.Transparent,
    shadowElevation = 5.dp,
    modifier = Modifier.fillMaxWidth().testTag("ulka_subscription_card"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.linearGradient(
              colors = listOf(Color(0xFF07143A), RoyalBluePrimary, Color(0xFF1E3A8A))
            )
          )
          .padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier =
              Modifier.size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Tv,
              contentDescription = "ULKA TV Subscription",
              tint = Color.White,
              modifier = Modifier.size(24.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "ULKA TV Subscription",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
              color = Color.White,
            )
            Text(
              text =
                if (summary.ulkaTvPlanName.isNotBlank()) summary.ulkaTvPlanName
                else "Synced with your OneClick Fiber profile",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.8f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(50),
          color = badgeColor.copy(alpha = 0.22f),
          border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.78f)),
          modifier = Modifier.testTag("ulka_status_badge"),
        ) {
          Text(
            text = badgeLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1,
          )
        }
      }

      // Subscription Metadata Grid
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          SubscriptionMetaRow(
            icon = Icons.Rounded.VerifiedUser,
            label = "ULKA TV Status",
            value = summary.ulkaTvStatusLabel,
            valueColor = if (isActive) Color(0xFF6EE7B7) else Color(0xFFFDE68A),
          )
          HorizontalDivider(color = Color.White.copy(alpha = 0.14f), thickness = 1.dp)
          SubscriptionMetaRow(
            icon = Icons.Rounded.PhoneAndroid,
            label = "Registered Mobile",
            value =
              if (registeredMobile.isNotBlank()) "+91 ${registeredMobile.takeLast(10)}"
              else "Login to view",
            monospace = registeredMobile.isNotBlank(),
          )
          HorizontalDivider(color = Color.White.copy(alpha = 0.14f), thickness = 1.dp)
          SubscriptionMetaRow(
            icon = Icons.Rounded.Router,
            label = "ULKA Subscriber ID / Box MAC",
            value =
              buildString {
                append(summary.ulkaSubscriberId.ifBlank { "Not Assigned" })
                if (summary.ulkaBoxMac.isNotBlank()) {
                  append(" • ")
                  append(summary.ulkaBoxMac)
                }
              },
            monospace = summary.ulkaSubscriberId.isNotBlank() || summary.ulkaBoxMac.isNotBlank(),
          )
        }
      }

      when {
        !isLoggedIn -> {
          Button(
            onClick = onLoginClick,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = RoyalBluePrimary),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ulka_login_to_sync_button"),
          ) {
            Text(
              text = "Login to Sync ULKA TV & Activate",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
          }
        }
        isActive -> {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = VerificationSuccessEmerald.copy(alpha = 0.2f),
            border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = Color(0xFF6EE7B7),
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Your ULKA TV service is active! Launch Ulka Lite below to watch 350+ Live TV channels.",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
              )
            }
          }
        }
        hasPendingRequest -> {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF0284C7).copy(alpha = 0.26f),
            border = BorderStroke(1.dp, Color(0xFF7DD3FC).copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().testTag("ulka_activation_pending_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = Color(0xFF7DD3FC),
                modifier = Modifier.size(18.dp),
              )
              Text(
                text =
                  "Activation request sent${pendingRequestId?.let { " (#${it.take(8).uppercase()})" }.orEmpty()}. OneClick Admin will activate your ULKA TV shortly.",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
              )
            }
          }
        }
        else -> {
          Button(
            onClick = onRequestActivationClick,
            enabled = !isSubmitting,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = GoldAmber, contentColor = Color(0xFF0F172A)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("ulka_request_activation_button"),
          ) {
            if (isSubmitting) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = Color(0xFF0F172A),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Submitting Request…",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              )
            } else {
              Text(
                text = "Request Free / Add-On ULKA TV Activation",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SubscriptionMetaRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  value: String,
  valueColor: Color = Color.White,
  monospace: Boolean = false,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = Color.White.copy(alpha = 0.78f),
      modifier = Modifier.size(18.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.72f),
      )
      Text(
        text = value,
        style =
          MaterialTheme.typography.bodyMedium.copy(
            fontWeight = FontWeight.Bold,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
          ),
        color = valueColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun UlkaSmartAppLauncherCard(
  isUlkaLiteInstalled: Boolean,
  isMyUlkaInstalled: Boolean,
  onOpenUlkaLiteClick: () -> Unit,
  onOpenMyUlkaClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outline),
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth().testTag("ulka_app_launcher_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "1-Tap Smart App Launcher",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
          color = colorScheme.onSurface,
        )
        Text(
          text = "Launches installed ULKA apps directly or opens their official Google Play Store listing.",
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
      }

      Button(
        onClick = onOpenUlkaLiteClick,
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = RoyalBluePrimary,
            contentColor = Color.White,
          ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("launch_ulka_lite_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Open Ulka Lite (350+ Live TV)",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = if (isUlkaLiteInstalled) "Installed • Opens tv.ulka.ulkalite" else "Not installed • Get on Play Store",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Icon(
          imageVector = Icons.Rounded.OpenInNew,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      }

      OutlinedButton(
        onClick = onOpenMyUlkaClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, colorScheme.primary.copy(alpha = 0.55f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalBluePrimary),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("launch_my_ulka_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Settings,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Manage Pack (My ULKA TV)",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = if (isMyUlkaInstalled) "Installed • Opens com.ulkatv.ulka" else "Not installed • Get on Play Store",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Icon(
          imageVector = Icons.Rounded.OpenInNew,
          contentDescription = null,
          tint = RoyalBluePrimary,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun UlkaLiveChannelsPlayerSection(
  uiState: UlkaTvUiState,
  isMuted: Boolean,
  reloadToken: Int,
  onToggleMute: () -> Unit,
  onReload: () -> Unit,
  onFullScreenClick: () -> Unit,
  onSelectCategory: (String) -> Unit,
  onSelectChannel: (LiveTvChannel) -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val selectedChannel = uiState.selectedChannel

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outline),
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth().testTag("ulka_live_player_section"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Free-to-Air (FTA) & Local Channels",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = colorScheme.onSurface,
          )
          Text(
            text = "Built-in Media3 ExoPlayer • Legal admin-curated streams",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
        if (uiState.channels.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(50),
            color = VerificationErrorRed.copy(alpha = 0.14f),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Box(
                modifier = Modifier.size(7.dp).clip(CircleShape).background(VerificationErrorRed)
              )
              Text(
                text = "LIVE",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp),
                color = VerificationErrorRed,
              )
            }
          }
        }
      }

      when {
        uiState.isLoadingChannels -> {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF060910)),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
              Text(
                text = "Loading FTA channels…",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f),
              )
            }
          }
        }
        selectedChannel == null -> {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, colorScheme.outline),
            modifier = Modifier.fillMaxWidth().testTag("ulka_fta_empty_state"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(22.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.LiveTv,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(36.dp),
              )
              Text(
                text = "No In-App FTA Channels Yet",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onSurface,
              )
              Text(
                text =
                  uiState.channelsError
                    ?: "Admin-configured legal FTA & local M3U streams will appear here automatically. Meanwhile, tap \"Open Ulka Lite\" above to watch 350+ Live TV channels.",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
        else -> {
          // Player Window
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF060910))
          ) {
            LiveTvExoPlayer(
              channel = selectedChannel,
              isMuted = isMuted,
              reloadToken = reloadToken,
              modifier = Modifier.fillMaxSize(),
            )

            // Bottom Overlay Controls
            Row(
              modifier =
                Modifier.align(Alignment.BottomCenter)
                  .fillMaxWidth()
                  .background(
                    Brush.verticalGradient(
                      colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                    )
                  )
                  .padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                Text(
                  text = "${selectedChannel.displayNumber} • ${selectedChannel.name}",
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = listOf(selectedChannel.category, selectedChannel.language).filter { it.isNotBlank() }.joinToString(" • "),
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White.copy(alpha = 0.8f),
                  maxLines = 1,
                )
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleMute, modifier = Modifier.testTag("ulka_player_mute_button")) {
                  Icon(
                    imageVector =
                      if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff
                      else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                  )
                }
                IconButton(onClick = onReload, modifier = Modifier.testTag("ulka_player_reload_button")) {
                  Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reload stream",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                  )
                }
                IconButton(onClick = onFullScreenClick, modifier = Modifier.testTag("ulka_player_fullscreen_button")) {
                  Icon(
                    imageVector = Icons.Rounded.Fullscreen,
                    contentDescription = "Full screen",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
            }
          }

          // Category Filter Chips
          if (uiState.categories.size > 2) {
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              contentPadding = PaddingValues(vertical = 2.dp),
            ) {
              items(uiState.categories, key = { it }) { category ->
                val selected = category == uiState.selectedCategory
                FilterChip(
                  selected = selected,
                  onClick = { onSelectCategory(category) },
                  label = { Text(category) },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = RoyalBluePrimary.copy(alpha = 0.14f),
                      selectedLabelColor = RoyalBluePrimary,
                    ),
                )
              }
            }
          }

          // Channel Switcher List
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.filteredChannels.forEach { channel ->
              val isSelected = channel.id == selectedChannel.id
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) RoyalBluePrimary.copy(alpha = 0.10f) else colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) RoyalBluePrimary else colorScheme.outline),
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { onSelectChannel(channel) }
                    .testTag("ulka_channel_row_${channel.id}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) RoyalBluePrimary else colorScheme.surface,
                    modifier = Modifier.size(40.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(
                        text = channel.displayNumber,
                        style = MaterialTheme.typography.labelMedium.copy(
                          fontWeight = FontWeight.ExtraBold,
                          fontFamily = FontFamily.Monospace,
                        ),
                        color = if (isSelected) Color.White else RoyalBluePrimary,
                      )
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = channel.name,
                      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        listOf(channel.category, channel.language)
                          .filter { it.isNotBlank() }
                          .joinToString(" • ")
                          .ifBlank { "FTA Live" },
                      style = MaterialTheme.typography.labelSmall,
                      color = colorScheme.onSurfaceVariant,
                      maxLines = 1,
                    )
                  }
                  if (isSelected) {
                    Text(
                      text = "PLAYING",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp),
                      color = RoyalBluePrimary,
                    )
                  } else {
                    Icon(
                      imageVector = Icons.Rounded.PlayArrow,
                      contentDescription = "Play ${channel.name}",
                      tint = RoyalBluePrimary,
                      modifier = Modifier.size(22.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FullScreenLiveChannelDialog(
  channel: LiveTvChannel,
  isMuted: Boolean,
  reloadToken: Int,
  canStep: Boolean,
  onToggleMute: () -> Unit,
  onReload: () -> Unit,
  onPrevChannel: () -> Unit,
  onNextChannel: () -> Unit,
  onDismiss: () -> Unit,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
      ),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Color.Black)
          .statusBarsPadding()
          .navigationBarsPadding()
          .testTag("ulka_fullscreen_player_dialog"),
    ) {
      LiveTvExoPlayer(
        channel = channel,
        isMuted = isMuted,
        reloadToken = reloadToken,
        modifier = Modifier.fillMaxSize(),
      )

      // Top bar overlay
      Row(
        modifier =
          Modifier.align(Alignment.TopCenter)
            .fillMaxWidth()
            .background(
              Brush.verticalGradient(colors = listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent))
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("ulka_fullscreen_close_button")) {
            Icon(Icons.Rounded.Close, contentDescription = "Exit full screen", tint = Color.White)
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${channel.displayNumber} • ${channel.name}",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = channel.category,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.78f),
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onToggleMute) {
            Icon(
              imageVector =
                if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff
                else Icons.AutoMirrored.Rounded.VolumeUp,
              contentDescription = if (isMuted) "Unmute" else "Mute",
              tint = Color.White,
            )
          }
          IconButton(onClick = onReload) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Reload stream", tint = Color.White)
          }
        }
      }

      // Bottom channel switcher overlay
      if (canStep) {
        Row(
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .padding(bottom = 18.dp)
              .clip(RoundedCornerShape(50))
              .background(Color.Black.copy(alpha = 0.72f))
              .padding(horizontal = 12.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          IconButton(onClick = onPrevChannel, modifier = Modifier.testTag("ulka_fullscreen_prev_button")) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous channel", tint = Color.White)
          }
          Text(
            text = "Switch Channel",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
          )
          IconButton(onClick = onNextChannel, modifier = Modifier.testTag("ulka_fullscreen_next_button")) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Next channel", tint = Color.White)
          }
        }
      }
    }
  }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun LiveTvExoPlayer(
  channel: LiveTvChannel,
  isMuted: Boolean,
  reloadToken: Int,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var isBuffering by remember(channel.streamUrl, reloadToken) { mutableStateOf(true) }
  var streamError by remember(channel.streamUrl, reloadToken) { mutableStateOf<String?>(null) }

  Box(modifier = modifier.background(Color(0xFF060910)), contentAlignment = Alignment.Center) {
    if (!channel.isValidPlayableUrl) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(16.dp),
      ) {
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = VerificationErrorRed)
        Text(
          text = "Unsupported channel stream URL.",
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
          textAlign = TextAlign.Center,
        )
      }
      return@Box
    }

    val exoPlayer = remember(context, channel.streamUrl, reloadToken) {
      val loadControl =
        DefaultLoadControl.Builder()
          .setBufferDurationsMs(1_500, 8_000, 600, 1_200)
          .build()

      ExoPlayer.Builder(context)
        .setLoadControl(loadControl)
        .build()
        .apply {
          volume = if (isMuted) 0f else 1f
          playWhenReady = true
          val mediaItem = MediaItem.fromUri(AndroidUri.parse(channel.streamUrl.trim()))
          val httpFactory =
            DefaultHttpDataSource.Factory()
              .setAllowCrossProtocolRedirects(true)
              .setConnectTimeoutMs(10_000)
              .setReadTimeoutMs(12_000)
          val mediaSource =
            if (channel.isHlsStream) {
              HlsMediaSource.Factory(httpFactory).createMediaSource(mediaItem)
            } else {
              DefaultMediaSourceFactory(httpFactory).createMediaSource(mediaItem)
            }
          setMediaSource(mediaSource)
          prepare()
        }
    }

    LaunchedEffect(exoPlayer, isMuted) {
      exoPlayer.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer) {
      val listener =
        object : Player.Listener {
          override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
              Player.STATE_READY -> {
                isBuffering = false
                streamError = null
              }
              Player.STATE_BUFFERING -> isBuffering = true
              Player.STATE_ENDED -> isBuffering = false
              else -> Unit
            }
          }

          override fun onPlayerError(error: PlaybackException) {
            isBuffering = false
            streamError = "Channel temporarily unavailable. Tap reload or try another channel."
          }
        }
      exoPlayer.addListener(listener)
      onDispose {
        exoPlayer.removeListener(listener)
        runCatching { exoPlayer.release() }
      }
    }

    AndroidView(
      factory = { ctx ->
        val view =
          LayoutInflater.from(ctx)
            .inflate(R.layout.media3_texture_player_view, null, false) as PlayerView
        view.player = exoPlayer
        view
      },
      update = { view ->
        if (view.player != exoPlayer) view.player = exoPlayer
      },
      modifier = Modifier.fillMaxSize(),
    )

    if (isBuffering && streamError == null) {
      CircularProgressIndicator(
        color = Color.White,
        strokeWidth = 2.dp,
        modifier = Modifier.size(28.dp),
      )
    }

    if (streamError != null) {
      Column(
        modifier = Modifier.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.ErrorOutline,
          contentDescription = null,
          tint = VerificationErrorRed,
          modifier = Modifier.size(24.dp),
        )
        Text(
          text = streamError.orEmpty(),
          style = MaterialTheme.typography.labelSmall,
          color = Color.White.copy(alpha = 0.92f),
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}
