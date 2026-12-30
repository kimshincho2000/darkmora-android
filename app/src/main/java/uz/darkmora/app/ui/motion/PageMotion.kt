package uz.darkmora.app.ui.motion

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import uz.darkmora.app.data.AppSettings
import uz.darkmora.app.data.MotionStyle
import kotlin.math.abs

/** Page transitions in the style and speed chosen in Settings. */
object PageMotion {
    // Leaves quickly and settles softly.
    private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    val durationMs: Int
        get() = when (AppSettings.motionSpeed) {
            0 -> 220
            2 -> 560
            else -> 360
        }

    private fun <T> spec(part: Float = 1f): FiniteAnimationSpec<T> =
        tween(durationMillis = (durationMs * part).toInt(), easing = Emphasized)

    /** A new page opens. */
    fun enter(): EnterTransition = when (AppSettings.motion) {
        MotionStyle.SLIDE -> slideInHorizontally(spec()) { it } + fadeIn(spec(0.6f), initialAlpha = 0.3f)
        MotionStyle.DEPTH -> scaleIn(spec(), initialScale = 0.84f) + fadeIn(spec(0.7f))
        MotionStyle.CUBE -> slideInVertically(spec()) { it / 3 } +
            scaleIn(spec(), initialScale = 0.92f) + fadeIn(spec(0.7f))
        MotionStyle.FADE -> fadeIn(spec())
        MotionStyle.NONE -> EnterTransition.None
    }

    /** The current page is covered by a new one. */
    fun exit(): ExitTransition = when (AppSettings.motion) {
        MotionStyle.SLIDE -> slideOutHorizontally(spec()) { -it / 4 } + fadeOut(spec(), targetAlpha = 0.4f)
        MotionStyle.DEPTH -> scaleOut(spec(), targetScale = 1.12f) + fadeOut(spec(0.7f))
        MotionStyle.CUBE -> scaleOut(spec(), targetScale = 0.92f) + fadeOut(spec(0.7f))
        MotionStyle.FADE -> fadeOut(spec())
        MotionStyle.NONE -> ExitTransition.None
    }

    /** The previous page comes back. */
    fun popEnter(): EnterTransition = when (AppSettings.motion) {
        MotionStyle.SLIDE -> slideInHorizontally(spec()) { -it / 4 } + fadeIn(spec(), initialAlpha = 0.4f)
        MotionStyle.DEPTH -> scaleIn(spec(), initialScale = 1.12f) + fadeIn(spec(0.7f))
        MotionStyle.CUBE -> scaleIn(spec(), initialScale = 0.92f) + fadeIn(spec(0.7f))
        MotionStyle.FADE -> fadeIn(spec())
        MotionStyle.NONE -> EnterTransition.None
    }

    /** The current page closes. */
    fun popExit(): ExitTransition = when (AppSettings.motion) {
        MotionStyle.SLIDE -> slideOutHorizontally(spec()) { it } + fadeOut(spec(), targetAlpha = 0.3f)
        MotionStyle.DEPTH -> scaleOut(spec(), targetScale = 0.84f) + fadeOut(spec(0.7f))
        MotionStyle.CUBE -> slideOutVertically(spec()) { it / 3 } +
            scaleOut(spec(), targetScale = 0.92f) + fadeOut(spec(0.7f))
        MotionStyle.FADE -> fadeOut(spec())
        MotionStyle.NONE -> ExitTransition.None
    }
}

/** Moves a bottom-tab page with the finger in the chosen style. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tabMotion(pagerState: PagerState, page: Int): Modifier = graphicsLayer {
    // 0 = on screen, 1 = one page to the right, -1 = one page to the left
    val position = ((page - pagerState.currentPage) - pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
    val distance = abs(position)
    when (AppSettings.motion) {
        MotionStyle.SLIDE -> {
            val s = 1f - 0.08f * distance
            scaleX = s
            scaleY = s
            alpha = 1f - 0.45f * distance
        }
        MotionStyle.DEPTH -> if (position > 0f) {
            // The page on the right waits behind and rises as it opens.
            translationX = -size.width * position
            val s = 0.8f + 0.2f * (1f - distance)
            scaleX = s
            scaleY = s
            alpha = 1f - distance
        }
        MotionStyle.CUBE -> {
            cameraDistance = 22f
            transformOrigin = TransformOrigin(if (position < 0f) 1f else 0f, 0.5f)
            rotationY = 70f * position
            alpha = 1f - 0.4f * distance
        }
        MotionStyle.FADE -> {
            translationX = -size.width * position
            alpha = 1f - distance
        }
        MotionStyle.NONE -> Unit
    }
}
