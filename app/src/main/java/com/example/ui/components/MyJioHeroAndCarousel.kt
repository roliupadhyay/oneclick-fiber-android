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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val HeroRoyalBlueStart = Color(0xFF0A2885)
private val HeroRoyalBlueEnd = Color(0xFF1D4ED8)
private val HeroGoldPill = Color(0xFFFFB300)
private val HeroGoldLight = Color(0xFFFFE082)
private val HeroCyanGlow = Color(0xFF22D3EE)
private val HeroInkDark = Color(0xFF082064)

/**
 * MyJio-Style Animated "200 Mbps Unlimited Fiber @ ₹400/month*" Hero Card
 * Features:
 * - Rich Royal Blue (#0A2885 -> #1D4ED8) gradient card
 * - Smooth diagonal light shimmer across the card
 * - Glowing gold "BEST VALUE OFFER • SAVE 50%" badge (#FFB300)
 * - Right-side floating router + concentric cyan Wi-Fi pulse rings (±6.dp vertical loop)
 * - Interactive spring-bounce CTA button (0.96f -> 1.0f on press + subtle pulse)
 * NOTE: Intentionally omits total upfront amount and term length on the Home Screen.
 */
@Composable
fun AnimatedFlagshipOfferHeroCard(
  onOfferClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "myjio_hero_motion")

  // Vertical floating router offset (±6.dp)
  val floatOffsetDp by
    infiniteTransition.animateFloat(
      initialValue = -6f,
      targetValue = 6f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "router_float",
    )

  // Concentric Wi-Fi signal ring phase (0f -> 1f)
  val pulseProgress by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2000, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "wifi_pulse",
    )

  // Diagonal shimmer progress (-0.45f -> 1.45f)
  val shimmerShift by
    infiniteTransition.animateFloat(
      initialValue = -0.45f,
      targetValue = 1.45f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "hero_shimmer",
    )

  // Subtle glowing badge & CTA attention pulse
  val glowAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.28f,
      targetValue = 0.72f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "gold_glow",
    )

  val ctaInteraction = remember { MutableInteractionSource() }
  val isCtaPressed by ctaInteraction.collectIsPressedAsState()
  val ctaScale by
    animateFloatAsState(
      targetValue = if (isCtaPressed) 0.96f else 1.0f,
      animationSpec =
        spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMedium,
        ),
      label = "cta_spring_scale",
    )

  val shape = RoundedCornerShape(22.dp)

  Surface(
    shape = shape,
    color = Color.Transparent,
    border = BorderStroke(1.25.dp, HeroCyanGlow.copy(alpha = 0.35f)),
    shadowElevation = 8.dp,
    modifier = modifier.fillMaxWidth().clip(shape).testTag("myjio_animated_hero_card"),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.linearGradient(
              colors =
                listOf(
                  HeroRoyalBlueStart,
                  Color(0xFF1037A8),
                  HeroRoyalBlueEnd,
                )
            )
          )
          .drawWithContent {
            drawContent()
            // Diagonal light shimmer sweep
            val shimmerWidth = size.width * 0.42f
            val startX = size.width * shimmerShift - shimmerWidth * 0.5f
            drawRect(
              brush =
                Brush.linearGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      Color.White.copy(alpha = 0.14f),
                      HeroCyanGlow.copy(alpha = 0.10f),
                      Color.Transparent,
                    ),
                  start = Offset(startX, 0f),
                  end = Offset(startX + shimmerWidth, size.height),
                )
            )
          }
          .padding(16.dp)
    ) {
      // Soft decorative ambient orb behind router
      Canvas(modifier = Modifier.matchParentSize()) {
        drawCircle(
          brush =
            Brush.radialGradient(
              colors =
                listOf(
                  HeroCyanGlow.copy(alpha = 0.24f),
                  Color.Transparent,
                ),
              center = Offset(size.width * 0.86f, size.height * 0.48f),
              radius = size.height * 0.95f,
            ),
          center = Offset(size.width * 0.86f, size.height * 0.48f),
          radius = size.height * 0.95f,
        )
      }

      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Full-width row for the glowing offer badge so it never wraps or clips on compact screens
        Surface(
          shape = RoundedCornerShape(50),
          color = HeroGoldPill,
          border = BorderStroke(1.5.dp, HeroGoldLight.copy(alpha = glowAlpha)),
          shadowElevation = 4.dp,
          modifier = Modifier.testTag("hero_glowing_offer_pill"),
        ) {
          Text(
            text = "🔥 BEST VALUE OFFER • SAVE 50%",
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.35.sp,
                fontSize = 10.5.sp,
              ),
            color = HeroInkDark,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          // Left copy column
          Column(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "200 Mbps Unlimited Fiber",
              style =
                MaterialTheme.typography.titleLarge.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 20.sp,
                  lineHeight = 24.sp,
                ),
              color = Color.White,
              softWrap = true,
              modifier = Modifier.testTag("hero_offer_headline"),
            )

            Text(
              text = "@ ₹400/month*",
              style =
                MaterialTheme.typography.headlineSmall.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 23.sp,
                  lineHeight = 27.sp,
                  letterSpacing = (-0.3).sp,
                ),
              color = Color(0xFFFFD54F),
              softWrap = true,
              modifier = Modifier.testTag("hero_offer_price"),
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
              text = "Unlimited High-Speed FTTH • Free Dual-Band Router • No Extra GST",
              style =
                MaterialTheme.typography.bodySmall.copy(
                  fontWeight = FontWeight.Medium,
                  fontSize = 12.sp,
                  lineHeight = 16.5.sp,
                ),
              color = Color.White.copy(alpha = 0.90f),
              softWrap = true,
              modifier = Modifier.testTag("hero_offer_subtitle"),
            )
          }

          // Right side floating router + concentric Wi-Fi pulse rings
          FloatingRouterGraphic(
            pulseProgress = pulseProgress,
            modifier =
              Modifier.size(width = 96.dp, height = 104.dp)
                .offset(y = floatOffsetDp.dp),
          )
        }

        // Interactive Spring-Bounce White/Gold CTA Button
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = Color.Transparent,
          shadowElevation = 4.dp,
          border = BorderStroke(1.25.dp, HeroGoldLight.copy(alpha = 0.5f + glowAlpha * 0.4f)),
          modifier =
            Modifier.fillMaxWidth()
              .scale(ctaScale)
              .clip(RoundedCornerShape(14.dp))
              .background(
                Brush.horizontalGradient(
                  colors =
                    listOf(
                      Color.White,
                      Color(0xFFFFFBEB),
                      Color(0xFFFFF3C4),
                    )
                )
              )
              .clickable(
                interactionSource = ctaInteraction,
                indication = androidx.compose.material3.ripple(color = HeroRoyalBlueStart),
                onClick = onOfferClick,
              )
              .testTag("hero_flagship_offer_cta"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Text(
              text = "Get 200 Mbps @ ₹400/mo",
              style =
                MaterialTheme.typography.labelLarge.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 14.sp,
                ),
              color = HeroInkDark,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
              contentDescription = null,
              tint = HeroInkDark,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun FloatingRouterGraphic(
  pulseProgress: Float,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val signalCenter = Offset(cx, h * 0.34f)

    // 3 Concentric pulsing cyan Wi-Fi signal rings
    listOf(0f, 0.33f, 0.66f).forEach { phaseOffset ->
      val p = (pulseProgress + phaseOffset) % 1f
      val radius = w * (0.14f + 0.38f * p)
      val ringAlpha = (1f - p).coerceIn(0f, 1f) * 0.72f
      drawCircle(
        color = HeroCyanGlow.copy(alpha = ringAlpha),
        radius = radius,
        center = signalCenter,
        style = Stroke(width = (2.4f - p * 1.1f).dp.toPx()),
      )
    }

    // Center glowing signal emitter dot
    drawCircle(
      color = HeroCyanGlow,
      radius = 4.dp.toPx(),
      center = signalCenter,
    )

    // Two sleek router antennas
    val antennaBaseY = h * 0.65f
    drawLine(
      color = Color.White.copy(alpha = 0.92f),
      start = Offset(cx - w * 0.22f, antennaBaseY),
      end = Offset(cx - w * 0.28f, h * 0.38f),
      strokeWidth = 3.2.dp.toPx(),
      cap = StrokeCap.Round,
    )
    drawLine(
      color = Color.White.copy(alpha = 0.92f),
      start = Offset(cx + w * 0.22f, antennaBaseY),
      end = Offset(cx + w * 0.28f, h * 0.38f),
      strokeWidth = 3.2.dp.toPx(),
      cap = StrokeCap.Round,
    )
    // Gold tips on antennas
    drawCircle(color = HeroGoldPill, radius = 2.6.dp.toPx(), center = Offset(cx - w * 0.28f, h * 0.38f))
    drawCircle(color = HeroGoldPill, radius = 2.6.dp.toPx(), center = Offset(cx + w * 0.28f, h * 0.38f))

    // Router body shadow glow
    val bodyW = w * 0.80f
    val bodyH = h * 0.24f
    val bodyLeft = (w - bodyW) * 0.5f
    val bodyTop = h * 0.63f

    drawRoundRect(
      color = HeroCyanGlow.copy(alpha = 0.28f),
      topLeft = Offset(bodyLeft - 2.dp.toPx(), bodyTop + 4.dp.toPx()),
      size = Size(bodyW + 4.dp.toPx(), bodyH),
      cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
    )

    // Router body metallic white-to-blue-white gradient
    drawRoundRect(
      brush =
        Brush.verticalGradient(
          colors = listOf(Color.White, Color(0xFFDBEAFE)),
          startY = bodyTop,
          endY = bodyTop + bodyH,
        ),
      topLeft = Offset(bodyLeft, bodyTop),
      size = Size(bodyW, bodyH),
      cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx()),
    )

    // Router front dark visor strip
    val visorH = bodyH * 0.42f
    drawRoundRect(
      color = HeroRoyalBlueStart,
      topLeft = Offset(bodyLeft + 6.dp.toPx(), bodyTop + (bodyH - visorH) * 0.5f),
      size = Size(bodyW - 12.dp.toPx(), visorH),
      cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
    )

    // 4 Glowing LED status dots (Power, PON, Wi-Fi, 5G)
    val ledY = bodyTop + bodyH * 0.5f
    val ledColors = listOf(Color(0xFF10B981), Color(0xFF10B981), HeroCyanGlow, HeroGoldPill)
    val spacing = (bodyW - 28.dp.toPx()) / (ledColors.size - 1).coerceAtLeast(1)
    ledColors.forEachIndexed { idx, ledColor ->
      val ledX = bodyLeft + 14.dp.toPx() + idx * spacing
      drawCircle(color = ledColor, radius = 2.4.dp.toPx(), center = Offset(ledX, ledY))
    }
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
