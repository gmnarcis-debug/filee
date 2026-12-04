package com.filee.pro.splash

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.filee.pro.R
import com.filee.pro.core.common.config.AppIdentityConfig
import com.filee.pro.core.common.text.PersianNumberFormatter
import com.filee.pro.core.ui.components.BidiLtrText
import com.filee.pro.core.ui.components.FiloBrandMark
import com.filee.pro.core.ui.theme.FileeSlate900
import com.filee.pro.core.ui.theme.FiloIndigo300
import com.filee.pro.core.ui.theme.FiloIndigo700
import com.filee.pro.core.ui.theme.FiloViolet700
import kotlinx.coroutines.delay

object SplashDefaults {
    const val DURATION_MS: Long = 3000L
}

internal fun isReduceMotionEnabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1.0f
        ) == 0f
    }.getOrDefault(false)
}

@Composable
fun AnimatedSplashOverlay(
    appVersionName: String,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    durationMs: Long = SplashDefaults.DURATION_MS,
    reduceMotionOverride: Boolean? = null
) {
    val context = LocalContext.current
    val reduceMotion = remember(context, reduceMotionOverride) {
        reduceMotionOverride ?: isReduceMotionEnabled(context)
    }

    val logoScale = remember { Animatable(if (reduceMotion) 1f else 0.88f) }
    val contentAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(reduceMotion, durationMs) {
        if (!reduceMotion) {
            contentAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            )
        }
        val elapsedSoFar = if (reduceMotion) 0L else 780L
        val remaining = (durationMs - elapsedSoFar).coerceAtLeast(0L)
        delay(remaining)
        onFinished()
    }

    val backdropBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0E1326),
            FileeSlate900,
            Color(0xFF151230)
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropBrush)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
            .testTag("splash_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        FiloIndigo700.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.36f),
                    radius = size.minDimension * 0.65f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.36f),
                radius = size.minDimension * 0.65f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        FiloViolet700.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.8f, size.height * 0.78f),
                    radius = size.minDimension * 0.55f
                ),
                center = Offset(size.width * 0.8f, size.height * 0.78f),
                radius = size.minDimension * 0.55f
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .alpha(contentAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.scale(logoScale.value),
                contentAlignment = Alignment.BottomEnd
            ) {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                ) {
                    Box(
                        modifier = Modifier.padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_filee_brand_logo),
                            contentDescription = stringResource(id = R.string.cd_filee_logo),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(116.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .testTag("splash_logo")
                        )
                    }
                }
                FiloBrandMark(
                    size = 38.dp,
                    modifier = Modifier.padding(4.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = AppIdentityConfig.APP_DISPLAY_NAME_FA,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(4.dp))

            BidiLtrText(
                text = "Filo Pro",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = FiloIndigo300
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(id = R.string.app_tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFCBD5E1)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
                .alpha(contentAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = FiloIndigo300
                    )
                    Text(
                        text = "پردازش ۱۰۰٪ آفلاین روی دستگاه",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFE2E8F0)
                    )
                }
            }

            Text(
                text = stringResource(
                    id = R.string.splash_version_label,
                    PersianNumberFormatter.formatVersion(appVersionName)
                ),
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF94A3B8)
            )
        }
    }
}
