package moe.huiguang.pixiv.nav

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.PixelCopy
import android.view.WindowInsets
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.lifecycle.lifecycleScope
import com.itgsa.animation.sharedview.ViewAnimationConfig
import com.itgsa.animation.sharedview.ViewAnimationExtras
import com.itgsa.animation.sharedview.ViewAnimationListener
import com.itgsa.animation.sharedview.ViewAnimationManager
import com.itgsa.animation.sharedview.ViewAnimationType
import java.lang.ref.WeakReference
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.huiguang.pixiv.HikariActivity
import moe.huiguang.pixiv.design.components.ArtworkAnchor

internal class ArtworkWindowTransition {
    private var pending = false
    private val main = Handler(Looper.getMainLooper())
    private val returns = ReturnGate(
        schedule = { task, ms -> main.postDelayed(task, ms) },
        remove = main::removeCallbacks,
        interrupt = { key ->
            val cancelled = guarded { ViewAnimationManager.cancelCurrentViewAnimation() } == true
            Log.i(TAG, "Interrupt #$key accepted=$cancelled")
            cancelled
        },
        nextFrame = { task -> android.view.Choreographer.getInstance().postFrameCallback { task() } },
    )

    fun selectTab(select: () -> Unit) {
        val start = SystemClock.uptimeMillis()
        returns.select {
            if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "tabWaitMs=${SystemClock.uptimeMillis() - start}")
            select()
        }
    }

    var source: ArtworkAnchor? = null
    val supported = try {
        val version = ViewAnimationManager.isViewAnimationSupported()
        Log.i(TAG, "protocol=$version returnBitmap=${version > 0 && supportsReturnBitmap}")
        version > 0
    } catch (e: RuntimeException) {
        Log.w("ArtworkMotion", "Protocol unavailable", e)
        false
    } catch (e: LinkageError) {
        Log.w("ArtworkMotion", "Protocol unavailable", e)
        false
    }

    private class Still(val bounds: Rect, val bitmap: Bitmap, val reservation: MotionBudget.Reservation) {
        var result: Boolean? = null
        var onResult: ((Boolean) -> Unit)? = null

        fun copied(ok: Boolean) {
            result = ok
            val notify = onResult
            onResult = null
            notify?.invoke(ok)
        }

        fun discard() {
            // PixelCopy cannot be cancelled. Keep its allocation charged until completion.
            if (result == null) {
                reservation.submitted(SystemClock.uptimeMillis())
                onResult = { reservation.release() }
            } else reservation.release()
        }
    }
    private var still: Pair<ArtworkAnchor, Still>? = null
    private var copyingPress = false
    private var spare: Still? = null
    private val dropSpare = Runnable {
        spare?.reservation?.release()
        spare = null
    }

    private fun allocate(bounds: Rect, allowReuse: Boolean): Still? {
        val width = bounds.width()
        val height = bounds.height()
        val old = spare
        if (old != null) {
            main.removeCallbacks(dropSpare)
            spare = null
            if (allowReuse && old.bitmap.width == width && old.bitmap.height == height) {
                return Still(bounds, old.bitmap, old.reservation)
            }
            old.reservation.release()
        }
        val slot = budget.reserve(width, height, SystemClock.uptimeMillis()) ?: return null
        return try {
            Still(bounds, Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888), slot)
        } catch (_: OutOfMemoryError) {
            slot.release()
            null
        }
    }

    // Request the last presented frame before COUI applies its press tint and scale.
    fun prepare(host: HikariActivity, anchor: ArtworkAnchor): () -> Unit {
        if (!host.motionEnabled || pending || copyingPress || still != null || !host.hasWindowFocus()) return {}
        val bounds = Target(host, anchor).bounds() ?: return {}
        val trace = Log.isLoggable(TAG, Log.DEBUG)
        val started = if (trace) android.os.SystemClock.elapsedRealtimeNanos() else 0L
        val reuse = spare?.bitmap
        val frame = allocate(bounds, allowReuse = true) ?: return {}
        if (trace) Log.d(TAG, "prepare bytes=${frame.bitmap.byteCount} reused=${reuse === frame.bitmap}")
        still = anchor to frame
        copyingPress = true
        try {
            PixelCopy.request(host.window, Rect(bounds), frame.bitmap, { status ->
                copyingPress = false
                if (trace) Log.d(TAG, "copy status=$status us=${(android.os.SystemClock.elapsedRealtimeNanos() - started) / 1000}")
                frame.copied(status == PixelCopy.SUCCESS)
            }, main)
        } catch (_: IllegalArgumentException) {
            copyingPress = false
            frame.result = false
        }
        return { main.post {
            if (still?.second === frame) {
                still = null
                if (trace) Log.d(TAG, "prepare unused")
                // open() detaches claimed frames. Never reuse a ROM-owned or in-flight bitmap.
                if (frame.result == true && frame.bitmap.byteCount <= 1024 * 1024) {
                    frame.bitmap.eraseColor(0)
                    spare = frame
                    main.postDelayed(dropSpare, 2000L)
                } else frame.discard()
            }
        } }
    }

    fun open(
        host: HikariActivity, route: Route, source: ArtworkAnchor?, fallback: () -> Unit,
    ) {
        if (pending) return
        if (!host.hasWindowFocus()) return fallback()
        if (source == null) return fallback()
        val started = SystemClock.uptimeMillis()
        val target = Target(host, source, (route as? Route.Viewer)?.page)
        val bounds = target.bounds() ?: run {
            if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "System transition: no safe bounds")
            return fallback()
        }
        val prepared = still?.takeIf { it.first === source }?.second
        if (prepared != null) still = null
        if (prepared != null && prepared.bounds != bounds) {
            prepared.discard()
            return fallback()
        }
        val color = source.color
        val radius = source.radiusPx
        // The ROM can draw the bitmap at native size from the top-left of the supplied rect.
        val frame = prepared ?: allocate(bounds, allowReuse = false) ?: return fallback()
        val bitmap = frame.bitmap
        pending = true
        var timeout: Runnable? = null
        fun complete(success: Boolean) {
            timeout?.let(main::removeCallbacks)
            pending = false
            if (host.isFinishing || host.isDestroyed || !host.hasWindowFocus()) return frame.discard()
            val waited = SystemClock.uptimeMillis() - started
            if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "waitMs=$waited success=$success bytes=${bitmap.byteCount}")
            if (!host.motionEnabled || !success || waited > COPY_WAIT_MS || target.bounds() != bounds) {
                frame.discard()
                return fallback()
            }
            val key = ++sequence
            val options = guarded {
                val rect = target.protocolBounds() ?: return@guarded null
                val config = ViewAnimationConfig().setColor(color)
                ViewAnimationManager.makeViewAnimationOptions(
                    bitmap, rect, radius, config.toBundle(), Listener(key, WeakReference(this), frame.reservation),
                )?.toBundle()
            } ?: run {
                frame.reservation.release()
                return fallback()
            }
            frame.reservation.submitted(SystemClock.uptimeMillis())
            active[key] = target
            val intent = PageActivity.intent(host, route).putExtra(KEY, key)
            try {
                host.startActivity(intent, options)
                Log.i(TAG, "Opened ${route.javaClass.simpleName} #$key at $bounds prePress=${prepared != null}")
            } catch (e: RuntimeException) {
                frame.reservation.release()
                active.remove(key)
                Log.w(TAG, "Window options rejected", e)
                fallback()
            }
        }
        frame.result?.let { return complete(it) }
        frame.onResult = ::complete
        timeout = Runnable { complete(false) }
        main.postAtTime(timeout, started + COPY_WAIT_MS)
        if (prepared != null) return
        try {
            PixelCopy.request(host.window, Rect(bounds), bitmap, { frame.copied(it == PixelCopy.SUCCESS) }, main)
        } catch (_: IllegalArgumentException) {
            frame.copied(false)
        }
    }

    private class Target(activity: HikariActivity, anchor: ArtworkAnchor, private val openedPage: Int? = null) {
        val opened = CompletableDeferred<Unit>()
        val host = WeakReference(activity)
        private val source = WeakReference(anchor)
        private val cover = WeakReference(anchor.coverContainer)
        private var syncedPage = openedPage
        private var preparing: Job? = null
        var frame: CoverReturnFrame? = null
            private set

        fun clearFrame(submitted: Boolean = false) {
            preparing?.cancel()
            preparing = null
            frame?.slot?.let { if (submitted) it.submitted(SystemClock.uptimeMillis()) else it.release() }
            frame = null
        }

        private fun coverSpec(page: Int): CoverReturnSpec? {
            val container = cover.get() ?: return null
            val image = container.coverImage?.invoke(page)?.takeIf { it.url.isNotBlank() } ?: return null
            val visible = bounds(container, image.opaque565) ?: return null
            val node = container.layout ?: return null
            val pos = node.positionInWindow()
            val x = pos.x.roundToInt()
            val y = pos.y.roundToInt()
            val whole = Rect(x, y, x + node.size.width, y + node.size.height)
            return CoverReturnSpec(page, image, whole, visible)
        }

        fun pageChanged(activity: PageActivity, page: Int) {
            clearFrame()
            if (!syncPage(page) || page == openedPage || !supportsReturnBitmap || !activity.motionEnabled) return
            preparing = activity.lifecycleScope.launch {
                try {
                    delay(80) // Skip intermediate pages during fast thumbnail jumps.
                    val spec = coverSpec(page) ?: return@launch
                    frame = CoverReturnFrame.prepare(activity.applicationContext, spec, budget)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: OutOfMemoryError) {
                    Log.w(TAG, "No memory for cover return")
                } catch (_: RuntimeException) {
                    Log.w(TAG, "Cover return unavailable")
                }
            }
        }

        fun syncPage(page: Int): Boolean {
            if (openedPage == null) return false
            if (syncedPage == page) return true
            val container = cover.get()?.takeIf { it.layout?.isAttached == true } ?: return false
            if (container.showCoverPage?.invoke(page) != true) return false
            syncedPage = page
            return true
        }

        fun returnBounds(activity: Activity): Rect? {
            val page = (activity as? PageActivity)?.visibleViewerPage
            if (openedPage != null && page != null) {
                if (!syncPage(page)) return null
                if (page != openedPage) {
                    val prepared = frame ?: return null
                    if (prepared.spec != coverSpec(page)) return null
                    return toProtocolBounds(Rect(prepared.spec.visible))
                }
                cover.get()?.let { return protocolBounds(it) }
            }
            return protocolBounds()
        }

        fun bounds(candidate: ArtworkAnchor? = source.get(), rgb565: Boolean = false): Rect? {
            val activity = host.get()?.takeUnless { it.isDestroyed } ?: return null
            val root = activity.window.decorView
            if (!root.isAttachedToWindow) return null
            val anchor = candidate?.takeIf { it.ready } ?: return null
            val node = anchor.layout?.takeIf { it.isAttached } ?: return null
            val pos = node.positionInWindow()
            if (!pos.x.isFinite() || !pos.y.isFinite()) return null
            val x = pos.x.roundToInt()
            val y = pos.y.roundToInt()
            val insets = root.rootWindowInsets?.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime(),
            ) ?: return null
            val safe = IntRect(insets.left, maxOf(anchor.top, insets.top),
                root.width - insets.right, root.height - maxOf(anchor.bottom, insets.bottom))
            val visible = node.boundsInWindow().takeIf { it.isFinite } ?: return null
            val bars = activity.motionBars.values.mapNotNull { (top, bar) ->
                if (!bar.isAttached) return@mapNotNull null
                val rect = bar.boundsInWindow()
                if (!rect.isFinite) return null
                top to rect.roundToIntRect()
            }
            val area = motionBounds(
                IntRect(x, y, x + node.size.width, y + node.size.height), visible.roundToIntRect(), safe,
                bars, anchor.allowCrop, (48 * root.resources.displayMetrics.density).roundToInt(), budget.maxPixels(rgb565),
            ) ?: return null
            return Rect(area.left, area.top, area.right, area.bottom)
        }

        fun protocolBounds(candidate: ArtworkAnchor? = source.get()): Rect? = bounds(candidate)?.let(::toProtocolBounds)

        private fun toProtocolBounds(rect: Rect): Rect? {
            val meta = ViewAnimationManager.getViewAnimationExtras()?.get(ViewAnimationExtras.EXTRA_BOUNDS)
            if (meta?.split('|')?.getOrNull(1)?.trim()?.equals("WINDOW", true) != true) {
                val origin = IntArray(2)
                host.get()?.window?.decorView?.getLocationOnScreen(origin) ?: return null
                rect.offset(origin[0], origin[1])
            }
            return rect
        }
    }

    private class Listener(
        val key: Long, val owner: WeakReference<ArtworkWindowTransition>, val slot: MotionBudget.Reservation,
    ) : ViewAnimationListener {
        override fun onAnimationStart(mode: Int) { Log.i(TAG, "start=$mode") }
        override fun onAnimationEnd(mode: Int) = settle(mode, "end")
        override fun onAnimationCancel(mode: Int) = settle(mode, "cancel")

        private fun settle(mode: Int, event: String) {
            Log.i(TAG, "$event=$mode #$key")
            if (mode == ViewAnimationManager.ANIM_MODE_OPEN) {
                Handler(Looper.getMainLooper()).post {
                    slot.release()
                    active[key]?.opened?.complete(Unit)
                }
                return
            }
            if (mode != ViewAnimationManager.ANIM_MODE_BACK) return
            owner.get()?.let { motion ->
                motion.main.post {
                    android.view.Choreographer.getInstance().postFrameCallback { motion.returns.end(key) }
                }
            }
        }
    }

    companion object {
        private const val COPY_WAIT_MS = 48L
        private val budget = MotionBudget(Runtime.getRuntime().maxMemory())
        private const val TAG = "ArtworkMotion"
        private const val KEY = "moe.huiguang.pixiv.ARTWORK_MOTION"
        private var sequence = android.os.SystemClock.elapsedRealtimeNanos()
        private val active = mutableMapOf<Long, Target>()
        private val supportsReturnBitmap by lazy {
            guarded { ViewAnimationManager.getViewAnimationExtras()?.containsKey(ViewAnimationExtras.EXTRA_BITMAP) } == true
        }

        private fun <T> guarded(block: () -> T): T? = try {
            block()
        } catch (e: RuntimeException) {
            Log.w(TAG, "System fallback", e)
            null
        } catch (e: LinkageError) {
            Log.w(TAG, "System fallback", e)
            null
        }

        private fun supports(metadata: String, mode: String): Boolean {
            val choices = metadata.split('|').getOrNull(1) ?: return metadata.trim() == "int"
            return choices.split(',').any { it.trim() == mode }
        }

        fun pendingOpen(activity: Activity): Deferred<Unit>? =
            active[activity.intent.getLongExtra(KEY, 0L)]?.opened?.takeUnless { it.isCompleted }

        fun viewerPageChanged(activity: PageActivity, page: Int) {
            val target = active[activity.intent.getLongExtra(KEY, 0L)] ?: return
            target.pageChanged(activity, page)
        }

        fun release(activity: Activity) {
            active.remove(activity.intent?.getLongExtra(KEY, 0L) ?: return)?.clearFrame()
        }

        fun beforeFinish(activity: Activity) {
            val key = activity.intent?.getLongExtra(KEY, 0L) ?: return
            if (key == 0L) return
            val target = active.remove(key)
            val submitted = guarded {
                val rect = target?.takeIf { (activity as? HikariActivity)?.motionEnabled == true }?.returnBounds(activity)
                val config = ViewAnimationConfig()
                val frame = target?.frame?.takeIf {
                    rect != null && it.spec.page == (activity as? PageActivity)?.visibleViewerPage
                }
                if (rect != null) {
                    config.setBounds(rect)
                } else {
                    val modes = ViewAnimationManager.getViewAnimationExtras()?.get(ViewAnimationExtras.EXTRA_BACK_ANIM_TYPE)
                        ?: return@guarded false
                    if (!supports(modes, "VIEW_ANIM_FOLLOW_SYSTEM")) return@guarded false
                    config.setBackAnimType(ViewAnimationType.VIEW_ANIM_FOLLOW_SYSTEM)
                }
                val bundle = config.toBundle()
                if (frame != null) bundle.putParcelable(ViewAnimationExtras.EXTRA_BITMAP, frame.bitmap)
                ViewAnimationManager.overrideViewAnimationTransition(activity, bundle)
                if (rect != null) target.host.get()?.artworkMotion?.returns?.begin(key)
                Log.i(TAG, "Return #$key target=$rect replaced=${frame != null}")
                frame != null
            }
            target?.clearFrame(submitted == true)
        }
    }
}
