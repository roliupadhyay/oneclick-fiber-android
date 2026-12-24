package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.PromoBannerConfig
import kotlinx.coroutines.delay

private val HeroRoyalBlueStart = Color(0xFF0A2885)
private val HeroRoyalBlueEnd = Color(0xFF1D4ED8)
private val HeroGoldPill = Color(0xFFFFB300)
private val HeroGoldLight = Color(0xFFFFE082)
private val HeroCyanGlow = Color(0xFF00E5FF)
private val HeroInkDark = Color(0xFF082064)

/**
 * 100% Full-Width, Edge-to-Edge Responsive MyJio-Style Animated Hero Banner (155.dp height, 16.dp corners).
 * - Default: native Compose banner with left-side offer copy (`BEST VALUE`, `200 Mbps Unlimited Fiber`,
 *   `@ ₹400/month*`, `High Speed • Unlimited Data • Stable Connection`, `Book Now →` pill) and right-side
 *   vector Wi-Fi router & smartphone graphic with pulsing cyan (#00E5FF) Wi-Fi waves.
 * - Optional override: when `app_config/promo_banners` is active with a valid URL, renders the
 *   custom operator banner via Coil (`ContentScale.FillBounds`), seamlessly falling back to the
 *   native banner if missing or on load failure.
 */
@Composable
fun AnimatedFlagshipOfferHeroCard(
  onOfferClick: () -> Unit,
  modifier: Modifier = Modifier,
  promoBanner: PromoBannerConfig = PromoBannerConfig(),
) {
  val infiniteTransition = rememberInfiniteTransition(label = "myjio_poster_hero_motion")

  // Continuous diagonal light-shimmer sweep across the full width
  val shimmerShift by
    infiniteTransition.animateFloat(
      initialValue = -0.50f,
      targetValue = 1.50f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2900, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "poster_shimmer_sweep",
    )

  // Pulsing cyan Wi-Fi glow border intensity
  val borderGlowAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.38f,
      targetValue = 0.98f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1550, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "poster_cyan_glow_alpha",
    )

  // Pulsing Wi-Fi wave phase (0f -> 1f)
  val wifiPulse by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2100, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "hero_wifi_wave_pulse",
    )

  // Gentle vertical float (±3.dp) on right-side router/phone cluster
  val floatOffsetDp by
    infiniteTransition.animateFloat(
      initialValue = -3f,
      targetValue = 3f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "hero_device_float",
    )

  // Continuous ambient border light shift
  val borderPhase by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 3400, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "poster_border_phase",
    )

  // Tactile spring-bounce (0.96f -> 1.0f) on tap
  val cardInteraction = remember { MutableInteractionSource() }
  val isCardPressed by cardInteraction.collectIsPressedAsState()
  val cardScale by
    animateFloatAsState(
      targetValue = if (isCardPressed) 0.96f else 1.0f,
      animationSpec =
        spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMedium,
        ),
      label = "poster_card_spring_scale",
    )

  val cardShape = RoundedCornerShape(16.dp)
  val glowingBorderBrush =
    Brush.linearGradient(
      colors =
        listOf(
          HeroCyanGlow.copy(alpha = borderGlowAlpha),
          HeroRoyalBlueEnd.copy(alpha = 0.55f + borderGlowAlpha * 0.3f),
          HeroGoldLight.copy(alpha = 0.35f + borderGlowAlpha * 0.35f),
          HeroCyanGlow.copy(alpha = borderGlowAlpha * 0.85f),
        ),
      start = Offset(x = borderPhase * 520f, y = 0f),
      end = Offset(x = 520f + borderPhase * 520f, y = 320f),
    )

  var remoteLoadFailed by remember(promoBanner.imageUrl) { mutableStateOf(false) }

  Surface(
    shape = cardShape,
    color = HeroRoyalBlueStart,
    border = BorderStroke(width = (1.5f + borderGlowAlpha * 0.8f).dp, brush = glowingBorderBrush),
    shadowElevation = (6f + borderGlowAlpha * 4f).dp,
    modifier =
      modifier
        .fillMaxWidth()
        .height(155.dp)
        .scale(cardScale)
        .shadow(
          elevation = (5f + borderGlowAlpha * 5f).dp,
          shape = cardShape,
          ambientColor = HeroCyanGlow.copy(alpha = borderGlowAlpha * 0.6f),
          spotColor = HeroCyanGlow.copy(alpha = borderGlowAlpha * 0.7f),
        )
        .clip(cardShape)
        .clickable(
          interactionSource = cardInteraction,
          indication = androidx.compose.material3.ripple(color = HeroCyanGlow),
          role = Role.Button,
          onClick = onOfferClick,
        )
        .testTag("myjio_animated_hero_card"),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.linearGradient(
              colors =
                listOf(
                  HeroRoyalBlueStart,
                  Color(0xFF0E38A6),
                  HeroRoyalBlueEnd,
                )
            )
          )
          .drawWithContent {
            drawContent()
            // Continuous diagonal light-shimmer sweep across full width
            val shimmerWidth = size.width * 0.36f
            val startX = size.width * shimmerShift - shimmerWidth * 0.5f
            drawRect(
              brush =
                Brush.linearGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      Color.White.copy(alpha = 0.16f),
                      HeroCyanGlow.copy(alpha = 0.12f),
                      Color.Transparent,
                    ),
                  start = Offset(startX, 0f),
                  end = Offset(startX + shimmerWidth, size.height),
                )
            )
          }
    ) {
      // Native responsive MyJio-style banner content (also serves as graceful fallback)
      NativeFiberHeroContent(
        glowAlpha = borderGlowAlpha,
        wifiPulse = wifiPulse,
        floatOffsetDp = floatOffsetDp,
      )

      // Optional live operator custom banner override from app_config/promo_banners
      if (promoBanner.shouldUseRemotePoster && !remoteLoadFailed) {
        val context = LocalContext.current
        val request =
          remember(promoBanner.imageUrl) {
            ImageRequest.Builder(context)
              .data(promoBanner.imageUrl.trim())
              .crossfade(true)
              .build()
          }
        AsyncImage(
          model = request,
          contentDescription = "OneClick Fiber promotional offer — Tap to open",
          contentScale = ContentScale.FillBounds,
          onError = { remoteLoadFailed = true },
          modifier = Modifier.fillMaxSize().testTag("hero_poster_image"),
        )
      }
    }
  }
}

@Composable
private fun NativeFiberHeroContent(
  glowAlpha: Float,
  wifiPulse: Float,
  floatOffsetDp: Float,
) {
  Box(modifier = Modifier.fillMaxSize()) {
    // Soft ambient radial glow behind the right-side router & smartphone graphic
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                HeroCyanGlow.copy(alpha = 0.28f),
                HeroRoyalBlueEnd.copy(alpha = 0.08f),
                Color.Transparent,
              ),
            center = Offset(size.width * 0.84f, size.height * 0.50f),
            radius = size.height * 0.85f,
          ),
        center = Offset(size.width * 0.84f, size.height * 0.50f),
        radius = size.height * 0.85f,
      )
    }

    Row(
      modifier =
        Modifier.fillMaxSize()
          .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      // Left side: Glowing pill, headline, gold price, subtitle & Book Now button
      Column(
        modifier = Modifier.weight(1f).padding(end = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Surface(
            shape = RoundedCornerShape(50),
            color = HeroGoldPill,
            border = BorderStroke(1.dp, HeroGoldLight.copy(alpha = 0.5f + glowAlpha * 0.5f)),
            shadowElevation = 2.dp,
            modifier = Modifier.testTag("hero_glowing_offer_pill"),
          ) {
            Text(
              text = "🔥 BEST VALUE",
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 9.5.sp,
                  lineHeight = 11.sp,
                  letterSpacing = 0.4.sp,
                ),
              color = HeroInkDark,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp),
            )
          }

          Spacer(modifier = Modifier.height(2.dp))

          Text(
            text = "200 Mbps Unlimited Fiber",
            style =
              MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.5.sp,
                lineHeight = 18.sp,
              ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("hero_offer_headline"),
          )

          Text(
            text = "@ ₹400/month*",
            style =
              MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 19.sp,
                lineHeight = 21.sp,
                letterSpacing = (-0.25).sp,
              ),
            color = Color(0xFFFFD54F),
            maxLines = 1,
            modifier = Modifier.testTag("hero_offer_price"),
          )

          Text(
            text = "High Speed • Unlimited Data • Stable Connection",
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                lineHeight = 12.5.sp,
              ),
            color = Color.White.copy(alpha = 0.90f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("hero_offer_subtitle"),
          )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Crisp Book Now → pill button
        Surface(
          shape = RoundedCornerShape(50),
          color = Color.Transparent,
          shadowElevation = 3.dp,
          border = BorderStroke(1.dp, HeroGoldLight.copy(alpha = 0.55f + glowAlpha * 0.4f)),
          modifier =
            Modifier.clip(RoundedCornerShape(50))
              .background(
                Brush.horizontalGradient(
                  colors = listOf(Color.White, Color(0xFFFFF8E1), Color(0xFFFFE082))
                )
              )
              .testTag("hero_flagship_offer_cta"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 5.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Book Now",
              style =
                MaterialTheme.typography.labelMedium.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 11.5.sp,
                  lineHeight = 13.sp,
                ),
              color = HeroInkDark,
              maxLines = 1,
            )
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
              contentDescription = null,
              tint = HeroInkDark,
              modifier = Modifier.size(13.dp),
            )
          }
        }
      }

      // Right side: Native Compose vector Wi-Fi router & smartphone with pulsing cyan Wi-Fi waves
      RouterAndPhoneVectorGraphic(
        wifiPulse = wifiPulse,
        modifier =
          Modifier.size(width = 104.dp, height = 124.dp)
            .offset(y = floatOffsetDp.dp),
      )
    }
  }
}

@Composable
private fun RouterAndPhoneVectorGraphic(
  wifiPulse: Float,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height

    // 1. Pulsing concentric cyan (#00E5FF) Wi-Fi waves above router & phone
    val waveOrigin = Offset(w * 0.46f, h * 0.42f)
    listOf(0f, 0.34f, 0.68f).forEach { phaseOffset ->
      val p = (wifiPulse + phaseOffset) % 1f
      val arcRadius = w * (0.14f + 0.36f * p)
      val arcAlpha = (1f - p).coerceIn(0f, 1f) * 0.85f
      drawArc(
        color = HeroCyanGlow.copy(alpha = arcAlpha),
        startAngle = 205f,
        sweepAngle = 130f,
        useCenter = false,
        topLeft = Offset(waveOrigin.x - arcRadius, waveOrigin.y - arcRadius),
        size = Size(arcRadius * 2f, arcRadius * 2f),
        style = Stroke(width = (2.3f - p * 0.9f).dp.toPx(), cap = StrokeCap.Round),
      )
    }
    drawCircle(
      color = HeroCyanGlow,
      radius = 3.2.dp.toPx(),
      center = waveOrigin,
    )

    // 2. Modern dual-antenna Wi-Fi router (bottom-left of cluster)
    val routerW = w * 0.62f
    val routerH = h * 0.19f
    val routerLeft = w * 0.02f
    val routerTop = h * 0.72f
    val routerCx = routerLeft + routerW * 0.5f

    // Antennas
    drawLine(
      color = Color.White.copy(alpha = 0.92f),
      start = Offset(routerCx - routerW * 0.28f, routerTop + 2.dp.toPx()),
      end = Offset(routerCx - routerW * 0.36f, h * 0.48f),
      strokeWidth = 2.8.dp.toPx(),
      cap = StrokeCap.Round,
    )
    drawLine(
      color = Color.White.copy(alpha = 0.92f),
      start = Offset(routerCx + routerW * 0.28f, routerTop + 2.dp.toPx()),
      end = Offset(routerCx + routerW * 0.34f, h * 0.48f),
      strokeWidth = 2.8.dp.toPx(),
      cap = StrokeCap.Round,
    )
    drawCircle(color = HeroCyanGlow, radius = 2.3.dp.toPx(), center = Offset(routerCx - routerW * 0.36f, h * 0.48f))
    drawCircle(color = HeroGoldPill, radius = 2.3.dp.toPx(), center = Offset(routerCx + routerW * 0.34f, h * 0.48f))

    // Router cyan underglow
    drawRoundRect(
      color = HeroCyanGlow.copy(alpha = 0.30f),
      topLeft = Offset(routerLeft - 1.dp.toPx(), routerTop + 4.dp.toPx()),
      size = Size(routerW + 2.dp.toPx(), routerH),
      cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
    )
    // Router body
    drawRoundRect(
      brush =
        Brush.verticalGradient(
          colors = listOf(Color.White, Color(0xFFDBEAFE)),
          startY = routerTop,
          endY = routerTop + routerH,
        ),
      topLeft = Offset(routerLeft, routerTop),
      size = Size(routerW, routerH),
      cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
    )
    // Router visor
    val visorH = routerH * 0.42f
    drawRoundRect(
      color = HeroRoyalBlueStart,
      topLeft = Offset(routerLeft + 5.dp.toPx(), routerTop + (routerH - visorH) * 0.5f),
      size = Size(routerW - 10.dp.toPx(), visorH),
      cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
    )
    // 4 Glowing LED dots
    val ledY = routerTop + routerH * 0.5f
    val ledColors = listOf(Color(0xFF10B981), HeroCyanGlow, HeroCyanGlow, HeroGoldPill)
    val ledSpacing = (routerW - 22.dp.toPx()) / (ledColors.size - 1).coerceAtLeast(1)
    ledColors.forEachIndexed { i, led ->
      drawCircle(color = led, radius = 2.dp.toPx(), center = Offset(routerLeft + 11.dp.toPx() + i * ledSpacing, ledY))
    }

    // 3. Sleek modern smartphone (right side of cluster)
    val phoneW = w * 0.36f
    val phoneH = h * 0.56f
    val phoneLeft = w * 0.62f
    val phoneTop = h * 0.34f

    // Phone cyan shadow glow
    drawRoundRect(
      color = HeroCyanGlow.copy(alpha = 0.25f),
      topLeft = Offset(phoneLeft - 2.dp.toPx(), phoneTop + 3.dp.toPx()),
      size = Size(phoneW + 4.dp.toPx(), phoneH),
      cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx()),
    )
    // Phone outer frame
    drawRoundRect(
      color = Color(0xFF0B1F5C),
      topLeft = Offset(phoneLeft, phoneTop),
      size = Size(phoneW, phoneH),
      cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
    )
    // Phone crisp border
    drawRoundRect(
      color = Color.White.copy(alpha = 0.72f),
      topLeft = Offset(phoneLeft, phoneTop),
      size = Size(phoneW, phoneH),
      cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
      style = Stroke(width = 1.4.dp.toPx()),
    )
    // Phone glowing screen
    val pad = 3.dp.toPx()
    drawRoundRect(
      brush =
        Brush.verticalGradient(
          colors = listOf(HeroCyanGlow, Color(0xFF1D4ED8), HeroRoyalBlueStart),
          startY = phoneTop + pad,
          endY = phoneTop + phoneH - pad,
        ),
      topLeft = Offset(phoneLeft + pad, phoneTop + pad),
      size = Size(phoneW - pad * 2f, phoneH - pad * 2f),
      cornerRadius = CornerRadius(5.5.dp.toPx(), 5.5.dp.toPx()),
    )
    // Tiny speed bar & glowing Wi-Fi icon inside phone screen
    val phoneCx = phoneLeft + phoneW * 0.5f
    val miniCenter = Offset(phoneCx, phoneTop + phoneH * 0.44f)
    listOf(6.dp.toPx(), 10.dp.toPx()).forEach { r ->
      drawArc(
        color = Color.White.copy(alpha = 0.92f),
        startAngle = 210f,
        sweepAngle = 120f,
        useCenter = false,
        topLeft = Offset(miniCenter.x - r, miniCenter.y - r),
        size = Size(r * 2f, r * 2f),
        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
      )
    }
    drawCircle(color = HeroGoldPill, radius = 1.9.dp.toPx(), center = miniCenter)
    // Screen UI bars
    drawRoundRect(
      color = Color.White.copy(alpha = 0.88f),
      topLeft = Offset(phoneLeft + 7.dp.toPx(), phoneTop + phoneH * 0.58f),
      size = Size(phoneW - 14.dp.toPx(), 4.dp.toPx()),
      cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
    )
    drawRoundRect(
      color = HeroGoldPill,
      topLeft = Offset(phoneLeft + 9.dp.toPx(), phoneTop + phoneH * 0.70f),
      size = Size(phoneW - 18.dp.toPx(), 5.dp.toPx()),
      cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
    )
    // Home gesture pill
    drawLine(
      color = Color.White.copy(alpha = 0.75f),
      start = Offset(phoneCx - 6.dp.toPx(), phoneTop + phoneH - 6.dp.toPx()),
      end = Offset(phoneCx + 6.dp.toPx(), phoneTop + phoneH - 6.dp.toPx()),
      strokeWidth = 1.5.dp.toPx(),
      cap = StrokeCap.Round,
    )
  }
}

private data class SmartPromoSlide(
  val badge: String,
  val text: String,
  val icon: ImageVector,
  val gradientColors: List<Color>,
  val accentColor: Color,
  val actionLabel: String,
)

/**
 * Auto-sliding MyJio-style HorizontalPager Promo Carousel (every 4 seconds)
 * with animated expanding pill indicator dots.
 */
@Composable
fun SmartPromoCarousel(
  onFlagshipOfferClick: () -> Unit,
  onBookClick: () -> Unit,
  onIptvPlansClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val slides = remember {
    listOf(
      SmartPromoSlide(
        badge = "FLAGSHIP OFFER",
        text = "🚀 200 Mbps Unlimited Fiber @ just ₹400/mo* — Free Installation!",
        icon = Icons.Rounded.RocketLaunch,
        gradientColors = listOf(Color(0xFFEFF6FF), Color(0xFFDBEAFE)),
        accentColor = HeroRoyalBlueStart,
        actionLabel = "Get Offer",
      ),
      SmartPromoSlide(
        badge = "EXPRESS SETUP",
        text = "⚡ Same-Day FTTH Installation across Kalyan East (421306)",
        icon = Icons.Rounded.Bolt,
        gradientColors = listOf(Color(0xFFECFDF5), Color(0xFFD1FAE5)),
        accentColor = Color(0xFF047857),
        actionLabel = "Book Now",
      ),
      SmartPromoSlide(
        badge = "LIVE TV & OTT",
        text = "📺 One IPTV HD & SD Packs Starting @ ₹250/mo",
        icon = Icons.Rounded.Tv,
        gradientColors = listOf(Color(0xFFFFF7ED), Color(0xFFFFEDD5)),
        accentColor = Color(0xFFC2410C),
        actionLabel = "Explore IPTV",
      ),
    )
  }

  val pagerState = rememberPagerState(initialPage = 0, pageCount = { slides.size })

  // Smooth auto-advance every 4 seconds (pauses while user is actively scrolling)
  LaunchedEffect(pagerState.isScrollInProgress) {
    if (!pagerState.isScrollInProgress) {
      while (true) {
        delay(4_000L)
        val next = (pagerState.currentPage + 1) % slides.size
        pagerState.animateScrollToPage(
          page = next,
          animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        )
      }
    }
  }

  Column(
    modifier = modifier.fillMaxWidth().testTag("myjio_promo_carousel"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    HorizontalPager(
      state = pagerState,
      contentPadding = PaddingValues(horizontal = 0.dp),
      pageSpacing = 12.dp,
      modifier = Modifier.fillMaxWidth(),
    ) { page ->
      val slide = slides[page]
      val onTap =
        when (page) {
          0 -> onFlagshipOfferClick
          1 -> onBookClick
          else -> onIptvPlansClick
        }

      Surface(
        onClick = onTap,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, slide.accentColor.copy(alpha = 0.25f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth().testTag("promo_slide_$page"),
      ) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(Brush.horizontalGradient(slide.gradientColors))
              .padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = slide.accentColor.copy(alpha = 0.14f),
            modifier = Modifier.size(42.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = slide.icon,
                contentDescription = null,
                tint = slide.accentColor,
                modifier = Modifier.size(21.dp),
              )
            }
          }

          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Text(
              text = slide.badge,
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.5.sp,
                ),
              color = slide.accentColor,
              maxLines = 1,
            )
            Text(
              text = slide.text,
              style =
                MaterialTheme.typography.bodySmall.copy(
                  fontWeight = FontWeight.Bold,
                  lineHeight = 17.sp,
                ),
              color = Color(0xFF0F172A),
              softWrap = true,
            )
          }

          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = slide.actionLabel,
            tint = slide.accentColor,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    // Animated expanding pill dots
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.testTag("promo_carousel_dots"),
    ) {
      repeat(slides.size) { index ->
        val isSelected = pagerState.currentPage == index
        val dotWidth by
          animateDpAsState(
            targetValue = if (isSelected) 22.dp else 7.dp,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "carousel_dot_width",
          )
        Box(
          modifier =
            Modifier.height(7.dp)
              .width(dotWidth)
              .clip(CircleShape)
              .background(
                if (isSelected) HeroRoyalBlueStart else HeroRoyalBlueStart.copy(alpha = 0.25f)
              )
        )
      }
    }
  }
}
