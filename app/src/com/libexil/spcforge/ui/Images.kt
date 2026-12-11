package com.libexil.spcforge.ui

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import android.net.Uri
import android.util.LruCache
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.libexil.spcforge.core.Img
import com.libexil.spcforge.core.Net

/**
 * Downloaded images, kept in memory for a few minutes. Many SPC / WPC / NHC graphics keep the same file
 * name when they're updated, so a cached copy has to expire or the app would keep showing an old map.
 */
object ImageCache {
    private const val FRESH_MS = 5 * 60_000L
    private val mem = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val loadedAt = HashMap<String, Long>()
    /** Which of an image's candidate URLs worked last time. */
    private val winner = HashMap<String, String>()
    /** URLs that answered "not found", and when (retried after a while: files appear when products are issued). */
    private val failed = HashMap<String, Long>()

    fun clear() { mem.evictAll(); synchronized(failed) { failed.clear() }; synchronized(loadedAt) { loadedAt.clear() } }

    private fun fresh(u: String) = synchronized(loadedAt) { loadedAt[u] }?.let { System.currentTimeMillis() - it < FRESH_MS } ?: false

    fun cached(img: Img): Bitmap? = synchronized(winner) { winner[img.urls.first()] }?.let { u -> if (fresh(u)) mem.get(u) else null }

    /** First candidate URL that downloads and decodes; white background for transparent images when asked. */
    fun load(img: Img): Pair<Bitmap, String> {
        val key = img.urls.first()
        synchronized(winner) { winner[key] }?.let { u -> if (fresh(u)) mem.get(u)?.let { return it to u } }
        var last: Exception? = null
        val now = System.currentTimeMillis()
        for (u in img.urls) {
            if (synchronized(failed) { failed[u]?.let { now - it < FRESH_MS } ?: false }) continue
            try {
                val bytes = Net.getBytes(u, attempts = 1)
                var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw Exception("not an image")
                if (img.whiteBg || bmp.hasAlpha()) bmp = flatten(bmp, if (img.whiteBg) Color.WHITE else Color.WHITE)
                mem.put(u, bmp)
                synchronized(loadedAt) { loadedAt[u] = System.currentTimeMillis() }
                synchronized(winner) { winner[key] = u }
                return bmp to u
            } catch (e: Net.HttpError) {
                synchronized(failed) { failed[u] = System.currentTimeMillis() }; last = e
            } catch (e: Exception) { last = e }
        }
        throw last ?: Exception("no image")
    }

    private fun flatten(b: Bitmap, bg: Int): Bitmap {
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(bg); c.drawBitmap(b, 0f, 0f, null)
        return out
    }
}

/**
 * An SPC graphic in a card: loads in the background, keeps the image's shape, opens full screen on
 * tap. Hides itself when [hideIfMissing] and nothing loads (or when it's only a tiny icon).
 */
class AsyncImage(ctx: Context, private val img: Img, private val hideIfMissing: Boolean = false, private val caption: Boolean = false,
                 private val onTap: (() -> Unit)? = null, captionSize: Float = 13f) : LinearLayout(ctx) {
    private val iv = object : ImageView(ctx) {
        override fun onMeasure(wSpec: Int, hSpec: Int) {
            val w = MeasureSpec.getSize(wSpec)
            val d = drawable
            val h = if (d != null && d.intrinsicWidth > 0) (w.toLong() * d.intrinsicHeight / d.intrinsicWidth).toInt() else (w * 0.66f).toInt()
            setMeasuredDimension(w, h)
        }
    }
    private val status = TextView(ctx).apply { textSize = 13f; setTextColor(C.dim); gravity = Gravity.CENTER }
    private var url: String? = null

    init {
        orientation = VERTICAL
        if (caption) addView(W.text(ctx, img.label, captionSize, C.dim, true).apply { setPadding(ctx.dpi(2f), 0, 0, ctx.dpi(6f)); maxLines = 1 })
        val box = FrameLayout(ctx)
        box.background = rounded(0xff0c0d10.toInt(), ctx.dp(10f))
        box.clipToOutline = true
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        iv.adjustViewBounds = true
        box.addView(iv, FrameLayout.LayoutParams(-1, -2))
        box.addView(status, FrameLayout.LayoutParams(-1, -1))
        addView(box, LayoutParams(-1, -2))
        box.setOnClickListener {
            if (onTap != null) onTap.invoke()
            else { val b = ImageCache.cached(img); if (b != null) Viewer.show(ctx, img.label, b, url) }
        }
        Anim.pressable(box, 0.985f)
        val have = ImageCache.cached(img)
        if (have != null) show(have, animate = false) else {
            status.text = "Loading image…"
            Bg.run({ ImageCache.load(img) }) { r ->
                r.onSuccess { (b, u) -> url = u; show(b, animate = true) }
                r.onFailure {
                    if (hideIfMissing) visibility = GONE
                    else status.text = "Image not available right now"
                }
            }
        }
    }

    private fun show(b: Bitmap, animate: Boolean) {
        if (hideIfMissing && (b.width < 160 || b.height < 100)) { visibility = GONE; return }
        if (animate) {
            status.animate().alpha(0f).setDuration(120).withEndAction { status.visibility = GONE }.start()
            iv.alpha = 0f; iv.scaleX = 1.03f; iv.scaleY = 1.03f
            iv.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(Anim.ease).start()
        } else status.visibility = GONE
        iv.setImageBitmap(b)
        if (url == null) url = img.urls.first()
    }
}

/** Pinch-zoom and pan image view (double-tap zooms in / back out). */
class ZoomImageView(ctx: Context, private val bmp: Bitmap) : View(ctx) {
    /** Horizontal fling while not zoomed in: +1 = next (swiped left), -1 = previous. */
    var onSwipe: ((Int) -> Unit)? = null
    /** Single tap, in bitmap pixel coordinates. */
    var onTapImage: ((Float, Float) -> Unit)? = null
    private val m = Matrix()
    private var base = 1f
    private var scale = 1f
    private val tmp = RectF()

    private val scaler = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val f = (scale * d.scaleFactor).coerceIn(1f, 8f) / scale
            scale *= f
            m.postScale(f, f, d.focusX, d.focusY)
            clamp(); invalidate(); return true
        }
    })
    private val gestures = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            m.postTranslate(-dx, -dy); clamp(); invalidate(); return true
        }
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            val cb = onSwipe ?: return false
            if (scale > 1.05f || Math.abs(vx) < 900 || Math.abs(vx) < Math.abs(vy) * 1.3f) return false
            cb(if (vx < 0) 1 else -1); return true
        }
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            val cb = onTapImage ?: return false
            val inv = Matrix(); if (!m.invert(inv)) return false
            val pt = floatArrayOf(e.x, e.y); inv.mapPoints(pt)
            if (pt[0] < 0 || pt[1] < 0 || pt[0] > bmp.width || pt[1] > bmp.height) return false
            cb(pt[0], pt[1]); return true
        }
        override fun onDoubleTap(e: MotionEvent): Boolean {
            animateTo(if (scale > 1.05f) 1f else 2.5f, e.x, e.y); return true
        }
    })

    private var zoomAnim: android.animation.ValueAnimator? = null

    /** Smoothly zooms to [target] (1 = fit) around a point. */
    private fun animateTo(target: Float, fx: Float, fy: Float) {
        zoomAnim?.cancel()
        val from = scale
        zoomAnim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260; interpolator = Anim.ease
            addUpdateListener {
                val want = from + (target - from) * (it.animatedValue as Float)
                val f = want / scale
                scale = want
                m.postScale(f, f, fx, fy)
                clamp(); invalidate()
            }
            start()
        }
    }

    private fun fit() {
        if (width == 0) return
        base = minOf(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
        scale = 1f
        m.reset(); m.postScale(base, base)
        m.postTranslate((width - bmp.width * base) / 2f, (height - bmp.height * base) / 2f)
    }

    private fun clamp() {
        tmp.set(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat()); m.mapRect(tmp)
        var dx = 0f; var dy = 0f
        if (tmp.width() <= width) dx = (width - tmp.width()) / 2f - tmp.left
        else { if (tmp.left > 0) dx = -tmp.left; if (tmp.right < width) dx = width - tmp.right }
        if (tmp.height() <= height) dy = (height - tmp.height()) / 2f - tmp.top
        else { if (tmp.top > 0) dy = -tmp.top; if (tmp.bottom < height) dy = height - tmp.bottom }
        m.postTranslate(dx, dy)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { fit() }
    override fun onDraw(c: Canvas) { c.drawBitmap(bmp, m, null) }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) zoomAnim?.cancel()
        scaler.onTouchEvent(e)
        if (!scaler.isInProgress) gestures.onTouchEvent(e)
        return true
    }
}

/** Full-screen image with a title bar (close, open in browser). */
object Viewer {
    fun show(ctx: Context, title: String, bmp: Bitmap, url: String?) {
        val d = Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = W.col(ctx).apply { setBackgroundColor(Color.BLACK) }
        val bar = W.row(ctx).apply { setPadding(ctx.dpi(4f), ctx.dpi(4f), ctx.dpi(4f), ctx.dpi(4f)) }
        val zoom = ZoomImageView(ctx, bmp)
        var closing = false
        fun close() {
            if (closing) return
            closing = true
            zoom.animate().scaleX(0.94f).scaleY(0.94f).setDuration(160).setInterpolator(Anim.easeInOut).start()
            root.animate().alpha(0f).setDuration(160).withEndAction { try { d.dismiss() } catch (_: Exception) {} }.start()
        }
        d.setOnKeyListener { _, code, ev -> if (code == android.view.KeyEvent.KEYCODE_BACK && ev.action == android.view.KeyEvent.ACTION_UP) { close(); true } else code == android.view.KeyEvent.KEYCODE_BACK }
        bar.addView(IconView(ctx, Icon.CLOSE).apply { isClickable = true; background = ripple(null); setOnClickListener { close() } },
            LinearLayout.LayoutParams(ctx.dpi(48f), ctx.dpi(48f)))
        bar.addView(W.text(ctx, title, 16f, C.text, true).apply { maxLines = 1 }, LinearLayout.LayoutParams(0, -2, 1f))
        if (url != null) bar.addView(IconView(ctx, Icon.OPEN).apply {
            isClickable = true; background = ripple(null)
            setOnClickListener { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {} }
        }, LinearLayout.LayoutParams(ctx.dpi(48f), ctx.dpi(48f)))
        root.addView(bar)
        root.addView(zoom, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(W.note(ctx, "Pinch or double-tap to zoom").apply { gravity = Gravity.CENTER; setPadding(0, ctx.dpi(6f), 0, ctx.dpi(10f)) })
        d.setContentView(root, ViewGroup.LayoutParams(-1, -1))
        d.window?.setWindowAnimations(0)
        d.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        root.alpha = 0f; zoom.scaleX = 0.9f; zoom.scaleY = 0.9f
        d.show()
        root.animate().alpha(1f).setDuration(200).setInterpolator(Anim.ease).start()
        zoom.animate().scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(Anim.ease).start()
    }
}
