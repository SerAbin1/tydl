package io.github.serabin1.tydl.guard

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.serabin1.tydl.domain.OverlaySlot
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog
import io.github.serabin1.tydl.ui.theme.TydlTheme

/**
 * The guard's one overlay window.
 *
 * While a prompt session is open the window stays attached and the screen is swapped by
 * recomposition, so the last frame of the old screen remains until the first frame of the new one
 * is drawn. The window is only added on the first screen and removed when the slot empties.
 */
class OverlayHost(
    private val context: Context,
    private val wm: WindowManager,
    private val content: @Composable (OverlayScreen) -> Unit,
) {
    private val screen = mutableStateOf<OverlayScreen?>(null)
    private val slot = OverlaySlot<OverlayScreen> { screen.value = it }
    private var window: Window? = null

    /** Shows [next], replacing the current screen in the same window. */
    fun show(
        next: OverlayScreen,
        onAddView: ((reused: Boolean) -> Unit)? = null,
        onFirstFrame: (() -> Unit)? = null,
    ) {
        slot.show(next)
        val existing = window
        if (existing == null) {
            window = Window(context, wm, screen, content).also { it.show(onAddView, onFirstFrame) }
        } else {
            onAddView?.invoke(true)
            existing.requestFirstFrame(onFirstFrame)
        }
    }

    /** Clears the window only when the current screen is the caller's. */
    fun dismissIf(predicate: (OverlayScreen) -> Boolean) {
        if (!slot.dismissIf(predicate)) return
        window?.remove()
        window = null
    }

    /** Clears whatever is showing; used when the service goes away. */
    fun dismiss() {
        if (!slot.isShowing) return
        slot.dismiss()
        window?.remove()
        window = null
    }

    fun isShowing(predicate: (OverlayScreen) -> Boolean): Boolean = slot.matches(predicate)

    /**
     * One attached ComposeView with its own lifecycle/state owners. Created on attach and thrown
     * away on detach, because a lifecycle cannot come back after DESTROYED.
     */
    private class Window(
        context: Context,
        private val wm: WindowManager,
        private val screen: State<OverlayScreen?>,
        content: @Composable (OverlayScreen) -> Unit,
    ) : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

        private val lifecycleRegistry = LifecycleRegistry(this)
        private val store = ViewModelStore()
        private val savedStateController = SavedStateRegistryController.create(this)
        private val view = ComposeView(context)

        override val lifecycle: Lifecycle get() = lifecycleRegistry
        override val viewModelStore: ViewModelStore get() = store
        override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

        init {
            savedStateController.performRestore(null)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            view.setViewTreeLifecycleOwner(this)
            view.setViewTreeViewModelStoreOwner(this)
            view.setViewTreeSavedStateRegistryOwner(this)
            view.setContent {
                TydlTheme {
                    screen.value?.let { content(it) }
                }
            }
        }

        fun show(
            onAddView: ((reused: Boolean) -> Unit)? = null,
            onFirstFrame: (() -> Unit)? = null,
        ) {
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }
            onAddView?.invoke(false)
            wm.addView(view, params)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            requestFirstFrame(onFirstFrame)
        }

        /** Runs [onFirstFrame] right before the next frame containing this view is drawn. */
        fun requestFirstFrame(onFirstFrame: (() -> Unit)?) {
            if (onFirstFrame == null) return
            view.doOnPreDraw { onFirstFrame() }
            if (view.isAttachedToWindow) view.invalidate()
        }

        fun remove() {
            try {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
                wm.removeView(view)
            } catch (e: Exception) {
                TydlLog.w(LogTag.ERROR, "could not remove overlay", e)
            } finally {
                store.clear()
            }
        }
    }
}
