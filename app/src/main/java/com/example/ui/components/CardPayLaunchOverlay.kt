package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NavyDarkCard
import com.example.ui.theme.NavyDarkSurface
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PlusJakartaSans
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CardPayLaunchOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    holdDurationMillis: Long = 1750L
) {
    val letters = remember { listOf("C", "a", "r", "d", "P", "a", "y") }
    val letterProgress = remember { letters.map { Animatable(0f) } }
    val glowProgress = remember { Animatable(0f) }
    val beamProgress = remember { Animatable(0f) }
    val shimmerProgress = remember { Animatable(-0.5f) }
    val taglineAlpha = remember { Animatable(0f) }
    var triggeredFinish by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect

        // 1. Ambient backdrop bloom
        launch {
            glowProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing)
            )
        }

        // 2. Staggered kinetic letter reveal for "CardPay"
        letterProgress.forEachIndexed { index, anim ->
            launch {
                delay(index * 55L)
                anim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
        }

        // 3. Light sweep across the wordmark + glowing hairline underline
        launch {
            delay(360L)
            beamProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
            )
        }
        launch {
            delay(460L)
            shimmerProgress.animateTo(
                targetValue = 1.6f,
                animationSpec = tween(durationMillis = 680, easing = LinearEasing)
            )
        }

        // 4. Tagline fade in
        launch {
            delay(640L)
            taglineAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            )
        }

        // 5. Hold briefly then transition cleanly into the app
        delay(holdDurationMillis)
        if (!triggeredFinish) {
            triggeredFinish = true
            onFinished()
        }
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)) +
            scaleOut(
                targetScale = 1.06f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            NavyDarkSurface,
                            NavyPrimary,
                            NavyDarkCard
                        )
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (!triggeredFinish) {
                        triggeredFinish = true
                        onFinished()
                    }
                }
                .systemBarsPadding()
                .testTag("launch_animation_overlay"),
            contentAlignment = Alignment.Center
        ) {
            // Subtle radial spotlight & diagonal ambient motion behind wordmark (no logo icon)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension * (0.45f + 0.35f * glowProgress.value)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF2563EB).copy(alpha = 0.24f * glowProgress.value),
                            Color(0xFF34D399).copy(alpha = 0.08f * glowProgress.value),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )

                // Moving faint sheen band synced with shimmerProgress
                val sheenX = size.width * shimmerProgress.value
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        start = Offset(sheenX - 180f, 0f),
                        end = Offset(sheenX + 180f, size.height)
                    ),
                    start = Offset(sheenX - 180f, 0f),
                    end = Offset(sheenX + 180f, size.height),
                    strokeWidth = 220f
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                // Kinetic "CardPay" Wordmark (strictly typographic, no logo icon)
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .semantics { contentDescription = "CardPay" }
                        .testTag("launch_brand_wordmark")
                ) {
                    letters.forEachIndexed { index, ch ->
                        val p = letterProgress[index].value
                        val isPaySegment = index >= 4
                        val shimmerPos = shimmerProgress.value
                        val letterCenter = index.toFloat() / letters.lastIndex.coerceAtLeast(1)
                        val highlightBoost = (1f - kotlin.math.abs(shimmerPos - letterCenter) * 2.8f)
                            .coerceIn(0f, 1f)

                        val baseColor = if (isPaySegment) {
                            Color(0xFF34D399)
                        } else {
                            Color.White
                        }
                        val animatedColor = Color(
                            red = (baseColor.red + (1f - baseColor.red) * highlightBoost * 0.6f).coerceIn(0f, 1f),
                            green = (baseColor.green + (1f - baseColor.green) * highlightBoost * 0.6f).coerceIn(0f, 1f),
                            blue = (baseColor.blue + (1f - baseColor.blue) * highlightBoost * 0.6f).coerceIn(0f, 1f),
                            alpha = 1f
                        )

                        Text(
                            text = ch,
                            style = TextStyle(
                                fontFamily = PlusJakartaSans,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 48.sp,
                                letterSpacing = (-0.5).sp,
                                color = animatedColor,
                                shadow = Shadow(
                                    color = if (isPaySegment) {
                                        Color(0xFF34D399).copy(alpha = 0.35f * p)
                                    } else {
                                        Color(0xFF60A5FA).copy(alpha = 0.25f * p)
                                    },
                                    offset = Offset(0f, 6f),
                                    blurRadius = 18f
                                )
                            ),
                            modifier = Modifier.graphicsLayer {
                                alpha = p.coerceIn(0f, 1f)
                                translationY = (1f - p) * 56f
                                val s = 0.80f + 0.20f * p
                                scaleX = s
                                scaleY = s
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Glowing expanding underline sweep
                Box(
                    modifier = Modifier
                        .width((180f * beamProgress.value).dp)
                        .height(2.5.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xFF60A5FA),
                                    Color(0xFF34D399),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "ALL CREDIT CARDS IN ONE PLACE",
                    style = TextStyle(
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = (1.6f + (1f - taglineAlpha.value) * 2.5f).sp,
                        color = Color(0xFFCBD5E1)
                    ),
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = taglineAlpha.value
                            translationY = (1f - taglineAlpha.value) * 14f
                        }
                        .testTag("launch_brand_tagline")
                )
            }
        }
    }
}
