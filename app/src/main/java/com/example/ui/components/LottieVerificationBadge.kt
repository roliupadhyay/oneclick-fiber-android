package com.example.ui.components

import android.util.Log
import androidx.annotation.RawRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SentimentDissatisfied
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.R
import com.example.ui.theme.EmblemElectricCyan
import com.example.ui.theme.EmblemEmeraldGreen
import com.example.ui.theme.EmblemRoseRed
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import kotlin.math.roundToInt

enum class VerificationBadgeState {
  IDLE,
  SCANNING,
  ERROR,
  SUCCESS,
}

/**
 * Compact 32.dp native Lottie 3-step verification status badge with safe native Icon/Progress
 * fallbacks whenever a raw Lottie animation is still loading or fails to parse:
 * - SCANNING: loops R.raw.scan_animation (fallback: Material3 CircularProgressIndicator)
 * - ERROR: plays R.raw.error_animation inside a #EF4444 red-bordered badge with horizontal shake
 * - SUCCESS: plays R.raw.smile_animation inside a glowing #10B981 emerald-green badge
 */
@Composable
fun LottieVerificationBadge(
  state: VerificationBadgeState,
  modifier: Modifier = Modifier,
  testTag: String = "lottie_verification_badge",
) {
  if (state == VerificationBadgeState.IDLE) return

  val rawResId =
    when (state) {
      VerificationBadgeState.SCANNING -> R.raw.scan_animation
      VerificationBadgeState.ERROR -> R.raw.error_animation
      VerificationBadgeState.SUCCESS -> R.raw.smile_animation
      VerificationBadgeState.IDLE -> R.raw.scan_animation
    }

  val activeComposition = rememberSafeLottieComposition(resId = rawResId)
  val shakeOffsetX = remember { Animatable(0f) }

  LaunchedEffect(state) {
    if (state == VerificationBadgeState.ERROR) {
      shakeOffsetX.snapTo(0f)
      val offsets = listOf(-10f, 10f, -8f, 8f, -5f, 5f, 0f)
      for (target in offsets) {
        shakeOffsetX.animateTo(target, animationSpec = tween(durationMillis = 48))
      }
    } else {
      shakeOffsetX.snapTo(0f)
    }
  }

  val targetBorderColor =
    when (state) {
      VerificationBadgeState.SCANNING -> MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
      VerificationBadgeState.ERROR -> VerificationErrorRed
      VerificationBadgeState.SUCCESS -> VerificationSuccessEmerald
      VerificationBadgeState.IDLE -> Color.Transparent
    }
  val borderColor by animateColorAsState(targetValue = targetBorderColor, label = "badge_border")

  val containerColor =
    when (state) {
      VerificationBadgeState.SCANNING -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
      VerificationBadgeState.ERROR -> VerificationErrorRed.copy(alpha = 0.16f)
      VerificationBadgeState.SUCCESS -> VerificationSuccessEmerald.copy(alpha = 0.18f)
      VerificationBadgeState.IDLE -> Color.Transparent
    }

  val statusDescription =
    when (state) {
      VerificationBadgeState.SCANNING -> "Scanning input"
      VerificationBadgeState.ERROR -> "Verification failed"
      VerificationBadgeState.SUCCESS -> "Verified"
      VerificationBadgeState.IDLE -> ""
    }

  val glowModifier =
    if (state == VerificationBadgeState.SUCCESS) {
      Modifier.shadow(
        elevation = 10.dp,
        shape = CircleShape,
        ambientColor = VerificationSuccessEmerald,
        spotColor = VerificationSuccessEmerald,
      )
    } else {
      Modifier
    }

  Box(
    modifier =
      modifier
        .offset { IntOffset(shakeOffsetX.value.roundToInt(), 0) }
        .then(glowModifier)
        .size(32.dp)
        .clip(CircleShape)
        .background(containerColor)
        .border(BorderStroke(1.5.dp, borderColor), CircleShape)
        .padding(3.dp)
        .semantics { contentDescription = statusDescription }
        .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    if (activeComposition != null) {
      LottieAnimation(
        composition = activeComposition,
        iterations = LottieConstants.IterateForever,
        contentScale = ContentScale.Fit,
        modifier = Modifier.size(26.dp),
      )
    } else {
      VerificationFallbackIcon(state = state)
    }
  }
}

@Composable
internal fun rememberSafeLottieComposition(@RawRes resId: Int): LottieComposition? {
  val compositionResult =
    rememberLottieComposition(
      spec = LottieCompositionSpec.RawRes(resId),
      onRetry = { _, throwable ->
        Log.w("OneClickLottie", "Failed to load Lottie raw resource $resId: ${throwable.message}")
        false
      },
    )
  return compositionResult.value?.takeIf {
    !compositionResult.isFailure && compositionResult.error == null
  }
}

@Composable
internal fun VerificationFallbackIcon(state: VerificationBadgeState) {
  when (state) {
    VerificationBadgeState.SCANNING -> {
      CircularProgressIndicator(
        modifier = Modifier.size(18.dp),
        strokeWidth = 2.dp,
        color = MaterialTheme.colorScheme.primary,
      )
    }

    VerificationBadgeState.ERROR -> {
      Icon(
        imageVector = Icons.Rounded.ErrorOutline,
        contentDescription = null,
        tint = VerificationErrorRed,
        modifier = Modifier.size(20.dp),
      )
    }

    VerificationBadgeState.SUCCESS -> {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = null,
        tint = VerificationSuccessEmerald,
        modifier = Modifier.size(20.dp),
      )
    }

    VerificationBadgeState.IDLE -> Unit
  }
}

/**
 * Centered 92.dp × 92.dp animated Lock & Face verification emblem used above Customer OTP Login
 * and Account Verification forms:
 * - IDLE / SCANNING: Royal Blue & Electric Cyan rotating radar sweep
 * - Verifying (10..1s): active cyan security scan ring + live countdown pill
 * - ERROR: Rose Red with sad face Lottie/fallback and gentle horizontal shake
 * - SUCCESS: Emerald Green with happy smile Lottie/fallback and unlocked badge
 */
@Composable
fun AnimatedVerificationEmblem(
  state: VerificationBadgeState,
  modifier: Modifier = Modifier,
  verifyingSecondsLeft: Int? = null,
  idleSubtitle: String = "Ready to scan & verify",
  scanningSubtitle: String = "Scanning account details...",
  successSubtitle: String = "Account Verified • Unlocked",
  errorSubtitle: String = "Verification failed • Please retry",
  testTag: String = "animated_verification_emblem",
) {
  val isCountdownActive = verifyingSecondsLeft != null && verifyingSecondsLeft > 0
  val effectiveState = if (isCountdownActive) VerificationBadgeState.SCANNING else state

  val rawResId =
    when (effectiveState) {
      VerificationBadgeState.ERROR -> R.raw.error_animation
      VerificationBadgeState.SUCCESS -> R.raw.smile_animation
      VerificationBadgeState.IDLE,
      VerificationBadgeState.SCANNING -> R.raw.scan_animation
    }
  val activeComposition = rememberSafeLottieComposition(resId = rawResId)

  val shakeOffsetX = remember { Animatable(0f) }
  val popScale = remember { Animatable(1f) }

  LaunchedEffect(effectiveState) {
    when (effectiveState) {
      VerificationBadgeState.ERROR -> {
        popScale.snapTo(1f)
        shakeOffsetX.snapTo(0f)
        val offsets = listOf(-12f, 12f, -10f, 10f, -7f, 7f, -4f, 4f, 0f)
        for (target in offsets) {
          shakeOffsetX.animateTo(target, animationSpec = tween(durationMillis = 48))
        }
      }

      VerificationBadgeState.SUCCESS -> {
        shakeOffsetX.snapTo(0f)
        popScale.snapTo(0.88f)
        popScale.animateTo(
          targetValue = 1.06f,
          animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        )
        popScale.animateTo(
          targetValue = 1f,
          animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        )
      }

      VerificationBadgeState.IDLE,
      VerificationBadgeState.SCANNING -> {
        shakeOffsetX.snapTo(0f)
        popScale.snapTo(1f)
      }
    }
  }

  val infiniteTransition = rememberInfiniteTransition(label = "emblem_radar")
  val sweepAngle by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation =
            tween(
              durationMillis = if (isCountdownActive) 1_400 else 2_800,
              easing = LinearEasing,
            ),
          repeatMode = RepeatMode.Restart,
        ),
      label = "radar_sweep_angle",
    )
  val pulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.20f,
      targetValue = 0.50f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1_200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "halo_pulse_alpha",
    )

  val targetAccentColor =
    when (effectiveState) {
      VerificationBadgeState.ERROR -> EmblemRoseRed
      VerificationBadgeState.SUCCESS -> EmblemEmeraldGreen
      VerificationBadgeState.SCANNING ->
        if (isCountdownActive) EmblemElectricCyan else RoyalBluePrimary
      VerificationBadgeState.IDLE -> RoyalBluePrimary
    }
  val accentColor by
    animateColorAsState(
      targetValue = targetAccentColor,
      animationSpec = tween(durationMillis = 280),
      label = "emblem_accent_color",
    )

  val targetContainerColor =
    when (effectiveState) {
      VerificationBadgeState.ERROR -> EmblemRoseRed.copy(alpha = 0.12f)
      VerificationBadgeState.SUCCESS -> EmblemEmeraldGreen.copy(alpha = 0.14f)
      VerificationBadgeState.SCANNING ->
        if (isCountdownActive) EmblemElectricCyan.copy(alpha = 0.14f)
        else RoyalBluePrimary.copy(alpha = 0.10f)
      VerificationBadgeState.IDLE -> RoyalBluePrimary.copy(alpha = 0.08f)
    }
  val containerColor by
    animateColorAsState(
      targetValue = targetContainerColor,
      animationSpec = tween(durationMillis = 280),
      label = "emblem_container_color",
    )

  val statusLabel =
    when {
      isCountdownActive -> "🔍 Verifying Account... ${verifyingSecondsLeft}s"
      effectiveState == VerificationBadgeState.ERROR -> errorSubtitle
      effectiveState == VerificationBadgeState.SUCCESS -> successSubtitle
      effectiveState == VerificationBadgeState.SCANNING -> scanningSubtitle
      else -> idleSubtitle
    }

  val pillTextColor =
    when (effectiveState) {
      VerificationBadgeState.ERROR -> EmblemRoseRed
      VerificationBadgeState.SUCCESS -> EmblemEmeraldGreen
      VerificationBadgeState.SCANNING,
      VerificationBadgeState.IDLE -> RoyalBluePrimary
    }

  val pillBgColor =
    when (effectiveState) {
      VerificationBadgeState.ERROR -> EmblemRoseRed.copy(alpha = 0.10f)
      VerificationBadgeState.SUCCESS -> EmblemEmeraldGreen.copy(alpha = 0.12f)
      VerificationBadgeState.SCANNING ->
        if (isCountdownActive) EmblemElectricCyan.copy(alpha = 0.18f)
        else RoyalBluePrimary.copy(alpha = 0.09f)
      VerificationBadgeState.IDLE -> RoyalBluePrimary.copy(alpha = 0.07f)
    }

  val pillBorderColor =
    when (effectiveState) {
      VerificationBadgeState.ERROR -> EmblemRoseRed.copy(alpha = 0.45f)
      VerificationBadgeState.SUCCESS -> EmblemEmeraldGreen.copy(alpha = 0.50f)
      VerificationBadgeState.SCANNING ->
        if (isCountdownActive) EmblemElectricCyan.copy(alpha = 0.65f)
        else RoyalBluePrimary.copy(alpha = 0.28f)
      VerificationBadgeState.IDLE -> RoyalBluePrimary.copy(alpha = 0.22f)
    }

  val surfaceColor = MaterialTheme.colorScheme.surface
  val isScanMode =
    effectiveState == VerificationBadgeState.IDLE || effectiveState == VerificationBadgeState.SCANNING
  val lockBadgeColor =
    when (effectiveState) {
      VerificationBadgeState.SUCCESS -> EmblemEmeraldGreen
      VerificationBadgeState.ERROR -> EmblemRoseRed
      VerificationBadgeState.IDLE,
      VerificationBadgeState.SCANNING -> RoyalBluePrimary
    }
  val lockIconTint =
    when (effectiveState) {
      VerificationBadgeState.SUCCESS,
      VerificationBadgeState.ERROR -> Color.White
      VerificationBadgeState.IDLE,
      VerificationBadgeState.SCANNING -> EmblemElectricCyan
    }

  Column(
    modifier = modifier.widthIn(max = 320.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(
      modifier =
        Modifier.offset { IntOffset(shakeOffsetX.value.roundToInt(), 0) }
          .scale(popScale.value)
          .size(92.dp)
          .semantics { contentDescription = statusLabel }
          .testTag(testTag),
      contentAlignment = Alignment.Center,
    ) {
      // Radar sweep & countdown progress ring strictly bounded to 92.dp × 92.dp
      Canvas(modifier = Modifier.size(92.dp)) {
        val strokePx = 3.dp.toPx()
        val inset = strokePx + 2.dp.toPx()
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val arcTopLeft = Offset(inset, inset)

        if (isScanMode) {
          drawCircle(
            color = EmblemElectricCyan.copy(alpha = if (isCountdownActive) pulseAlpha else 0.14f),
            radius = size.minDimension / 2f,
          )
          drawCircle(
            color = RoyalBluePrimary.copy(alpha = 0.22f),
            radius = (size.minDimension - inset * 2f) / 2f,
            style = Stroke(width = 1.5.dp.toPx()),
          )
          rotate(degrees = sweepAngle) {
            drawArc(
              brush =
                Brush.sweepGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      RoyalBluePrimary.copy(alpha = 0.35f),
                      EmblemElectricCyan.copy(alpha = if (isCountdownActive) 1f else 0.8f),
                      Color.Transparent,
                    )
                ),
              startAngle = 0f,
              sweepAngle = if (isCountdownActive) 210f else 150f,
              useCenter = false,
              topLeft = arcTopLeft,
              size = arcSize,
              style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
          }
          if (isCountdownActive && verifyingSecondsLeft != null) {
            val remainingFraction = (verifyingSecondsLeft.coerceIn(0, 10) / 10f)
            drawArc(
              color = RoyalBluePrimary.copy(alpha = 0.85f),
              startAngle = -90f,
              sweepAngle = remainingFraction * 360f,
              useCenter = false,
              topLeft = arcTopLeft,
              size = arcSize,
              style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )
          }
        } else {
          drawCircle(
            color = accentColor.copy(alpha = pulseAlpha * 0.45f),
            radius = size.minDimension / 2f,
          )
          drawArc(
            color = accentColor.copy(alpha = 0.85f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = strokePx),
          )
        }
      }

      // Inner circular Lottie face/scan container
      Box(
        modifier =
          Modifier.size(72.dp)
            .shadow(
              elevation = if (effectiveState == VerificationBadgeState.SUCCESS) 8.dp else 2.dp,
              shape = CircleShape,
              ambientColor = accentColor,
              spotColor = accentColor,
            )
            .clip(CircleShape)
            .background(surfaceColor)
            .background(containerColor)
            .border(BorderStroke(2.dp, accentColor), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        if (activeComposition != null) {
          LottieAnimation(
            composition = activeComposition,
            iterations = LottieConstants.IterateForever,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(56.dp),
          )
        } else {
          EmblemFallbackIcon(state = effectiveState, accentColor = accentColor)
        }
      }

      // Lock / Unlock corner badge
      Box(
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .padding(end = 3.dp, bottom = 3.dp)
            .size(26.dp)
            .clip(CircleShape)
            .background(lockBadgeColor)
            .border(BorderStroke(2.dp, surfaceColor), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector =
            if (effectiveState == VerificationBadgeState.SUCCESS) Icons.Rounded.LockOpen
            else Icons.Rounded.Lock,
          contentDescription = null,
          tint = lockIconTint,
          modifier = Modifier.size(14.dp),
        )
      }
    }

    // Status pill with zero clipping / safe wrapping
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = pillBgColor,
      border = BorderStroke(1.dp, pillBorderColor),
    ) {
      Text(
        text = statusLabel,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = pillTextColor,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
      )
    }
  }
}

@Composable
private fun EmblemFallbackIcon(
  state: VerificationBadgeState,
  accentColor: Color,
) {
  when (state) {
    VerificationBadgeState.ERROR -> {
      Icon(
        imageVector = Icons.Rounded.SentimentDissatisfied,
        contentDescription = null,
        tint = accentColor,
        modifier = Modifier.size(38.dp),
      )
    }

    VerificationBadgeState.SUCCESS -> {
      Icon(
        imageVector = Icons.Rounded.SentimentSatisfiedAlt,
        contentDescription = null,
        tint = accentColor,
        modifier = Modifier.size(38.dp),
      )
    }

    VerificationBadgeState.IDLE,
    VerificationBadgeState.SCANNING -> {
      Icon(
        imageVector = Icons.Rounded.QrCodeScanner,
        contentDescription = null,
        tint = RoyalBluePrimary,
        modifier = Modifier.size(34.dp),
      )
    }
  }
}
