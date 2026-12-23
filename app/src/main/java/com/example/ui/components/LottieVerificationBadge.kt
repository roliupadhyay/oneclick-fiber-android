package com.example.ui.components

import android.util.Log
import androidx.annotation.RawRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.R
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
