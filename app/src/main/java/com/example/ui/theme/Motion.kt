package com.example.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

object AppMotion {
    const val EXPAND_DURATION_MS = 200
    const val STAGGER_STEP_MS = 28L
    const val STAGGER_CAP_INDEX = 8
    const val PRESS_SCALE_DOWN = 0.97f
    const val SPLASH_HOLD_MS = 2500L
}

fun isSystemAnimatorEnabled(context: Context): Boolean {
    return runCatching {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1.0f
        )
        scale > 0f
    }.getOrDefault(true)
}

@Composable
fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var enabled by androidx.compose.runtime.remember(context) {
        androidx.compose.runtime.mutableStateOf(isSystemAnimatorEnabled(context))
    }
    androidx.compose.runtime.DisposableEffect(context, lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                enabled = isSystemAnimatorEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val contentObserver = object : android.database.ContentObserver(
            android.os.Handler(android.os.Looper.getMainLooper())
        ) {
            override fun onChange(selfChange: Boolean) {
                enabled = isSystemAnimatorEnabled(context)
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                contentObserver
            )
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { context.contentResolver.unregisterContentObserver(contentObserver) }
        }
    }
    return enabled
}

fun Modifier.respectfulAnimateContentSize(animationsEnabled: Boolean): Modifier =
    if (animationsEnabled) {
        this.animateContentSize(
            animationSpec = tween(
                durationMillis = AppMotion.EXPAND_DURATION_MS,
                easing = FastOutSlowInEasing
            )
        )
    } else {
        this
    }

fun Modifier.pressableScale(
    interactionSource: MutableInteractionSource,
    animationsEnabled: Boolean
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && animationsEnabled) AppMotion.PRESS_SCALE_DOWN else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun Modifier.staggeredFadeSlideIn(
    index: Int,
    animationsEnabled: Boolean
): Modifier = composed {
    if (!animationsEnabled || index > AppMotion.STAGGER_CAP_INDEX) {
        this
    } else {
        val alphaAnim = remember { Animatable(0f) }
        val offsetYAnim = remember { Animatable(12f) }
        LaunchedEffect(index) {
            delay(index.coerceIn(0, AppMotion.STAGGER_CAP_INDEX) * AppMotion.STAGGER_STEP_MS)
            alphaAnim.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
        }
        LaunchedEffect(index) {
            delay(index.coerceIn(0, AppMotion.STAGGER_CAP_INDEX) * AppMotion.STAGGER_STEP_MS)
            offsetYAnim.animateTo(0f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
        }
        this.graphicsLayer {
            alpha = alphaAnim.value
            translationY = offsetYAnim.value
        }
    }
}
