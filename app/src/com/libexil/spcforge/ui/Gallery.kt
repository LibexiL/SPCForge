package com.libexil.spcforge.ui

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.libexil.spcforge.core.Img

/**
 * Full-screen viewer for a set of maps (e.g. categorical / tornado / wind / hail):
 * "All" shows them together in a grid you can zoom (tap a map in it to open that one),
 * or one at a time – swipe left/right or tap the labels to move between them.
 */
object Gallery {
    /** [start] = index of the map to open, or -1 for all of them together. */
    fun show(ctx: Context, items: List<Img>, start: Int) {
        if (items.isEmpty()) return
        val hasAll = items.size > 1
        val positions = (if (hasAll) listOf(-1) else emptyList()) + items.indices.toList()
        val bitmaps = arrayOfNulls<Bitmap>(items.size)
        val failed = BooleanArray(items.size)
        val urls = arrayOfNulls<String>(items.size)
        var composite: Bitmap? = null
        var pos = positions.indexOf(if (start < 0 && !hasAll) 0 else start).coerceAtLeast(0)

        val d = Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = W.col(ctx).apply { setBackgroundColor(Color.BLACK) }

        // top bar
        val bar = W.row(ctx).apply { setPadding(ctx.dpi(4f), ctx.dpi(4f), ctx.dpi(4f), ctx.dpi(4f)) }
        val title = W.text(ctx, "", 16f, C.text, true).apply { maxLines = 1 }
        val counter = W.text(ctx, "", 13f, C.dim).apply { setPadding(ctx.dpi(8f), 0, ctx.dpi(4f), 0) }
        var closing = false
        val stage = FrameLayout(ctx).apply { clipChildren = true }
        fun close() {
            if (closing) return
            closing = true
            stage.animate().scaleX(0.94f).scaleY(0.94f).setDuration(160).setInterpolator(Anim.easeInOut).start()
            root.animate().alpha(0f).setDuration(160).withEndAction { try { d.dismiss() } catch (_: Exception) {} }.start()
        }
        bar.addView(IconView(ctx, Icon.CLOSE).apply { isClickable = true; background = ripple(null); setOnClickListener { close() } },
            LinearLayout.LayoutParams(ctx.dpi(48f), ctx.dpi(48f)))
        bar.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(counter)
        val open = IconView(ctx, Icon.OPEN).apply { isClickable = true; background = ripple(null) }
        bar.addView(open, LinearLayout.LayoutParams(ctx.dpi(48f), ctx.dpi(48f)))
        root.addView(bar)
        root.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))

        // label strip: All · Categorical · Tornado · Wind · Hail
        val strip = W.row(ctx).apply { setPadding(ctx.dpi(10f), ctx.dpi(8f), ctx.dpi(10f), ctx.dpi(4f)) }
        val labels = ArrayList<Pair<TextView, android.graphics.drawable.GradientDrawable>>()
        val hint = W.note(ctx, "").apply { gravity = Gravity.CENTER; setPadding(0, ctx.dpi(2f), 0, ctx.dpi(12f)) }

        var current: View? = null
        var go: (Int, Int) -> Unit = { _, _ -> }

        fun styleLabels(animateFrom: Int) {
            labels.forEachIndexed { i, (tv, bg) ->
                val on = i == pos; val was = i == animateFrom
                if (animateFrom >= 0 && (on || was) && animateFrom != pos) {
                    Anim.color(bg, if (on) C.cardAlt else C.accent, if (on) C.accent else C.cardAlt)
                    Anim.textColor(tv, if (on) C.text else Color.WHITE, if (on) Color.WHITE else C.text)
                } else { bg.setColor(if (on) C.accent else C.cardAlt); tv.setTextColor(if (on) Color.WHITE else C.text) }
            }
            (strip.parent as? HorizontalScrollView)?.let { sv ->
                val v = labels.getOrNull(pos)?.first ?: return@let
                sv.post { sv.smoothScrollTo((v.left - (sv.width - v.width) / 2).coerceAtLeast(0), 0) }
            }
        }

        fun buildComposite(): Bitmap? {
            if (bitmaps.indices.any { bitmaps[it] == null && !failed[it] }) return null
            composite?.let { return it }
            val cols = if (items.size == 1) 1 else 2
            val rows = (items.size + cols - 1) / cols
            val cw = bitmaps.filterNotNull().maxOfOrNull { it.width } ?: 800
            val ch = bitmaps.filterNotNull().maxOfOrNull { it.height } ?: 560
            val gap = 8
            val out = Bitmap.createBitmap(cols * cw + (cols - 1) * gap, rows * ch + (rows - 1) * gap, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.drawColor(0xff0c0d10.toInt())
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.dim; textSize = ch / 14f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
            for (i in items.indices) {
                val x = (i % cols) * (cw + gap); val y = (i / cols) * (ch + gap)
                val b = bitmaps[i]
                if (b == null) { c.drawText("${items[i].label}: not available", x + cw / 2f, y + ch / 2f, txt); continue }
                val s = minOf(cw.toFloat() / b.width, ch.toFloat() / b.height)
                val w = b.width * s; val h = b.height * s
                val l = x + (cw - w) / 2f; val t = y + (ch - h) / 2f
                c.drawBitmap(b, Rect(0, 0, b.width, b.height), RectF(l, t, l + w, t + h), paint)
            }
            composite = out
            return out
        }

        fun cellAt(bx: Float, by: Float): Int {
            val cmp = composite ?: return -1
            val cols = if (items.size == 1) 1 else 2
            val rows = (items.size + cols - 1) / cols
            val col = (bx / (cmp.width / cols.toFloat())).toInt().coerceIn(0, cols - 1)
            val row = (by / (cmp.height / rows.toFloat())).toInt().coerceIn(0, rows - 1)
            return (row * cols + col).takeIf { it < items.size } ?: -1
        }

        /** The view for the map at position [p] (or a loading / missing message). */
        fun viewFor(p: Int): View {
            val idx = positions[p]
            val bmp = if (idx < 0) buildComposite() else bitmaps[idx]
            if (bmp == null) {
                val msg = if (idx >= 0 && failed[idx]) "${items[idx].label} isn't available right now" else "Loading maps…"
                return W.text(ctx, msg, 15f, C.dim).apply { gravity = Gravity.CENTER }
            }
            return ZoomImageView(ctx, bmp).apply {
                onSwipe = { dir -> go(pos + dir, dir) }
                if (idx < 0) onTapImage = { bx, by -> cellAt(bx, by).takeIf { it >= 0 }?.let { go(positions.indexOf(it), 1) } }
            }
        }

        fun refreshBar() {
            val idx = positions[pos]
            title.text = if (idx < 0) "All ${items.size} maps" else items[idx].label
            counter.text = if (idx < 0) "" else "${idx + 1} of ${items.size}"
            hint.text = when {
                idx < 0 -> "Tap a map to open it · swipe for one at a time · pinch to zoom"
                items.size > 1 -> "Swipe for the next map · pinch or double-tap to zoom"
                else -> "Pinch or double-tap to zoom"
            }
            val u = if (idx < 0) null else urls[idx] ?: items[idx].urls.firstOrNull()
            open.visibility = if (u != null) View.VISIBLE else View.INVISIBLE
            open.setOnClickListener { u?.let { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } catch (_: Exception) {} } }
        }

        /** Moves to position [p], sliding in from the side of [dir] (+1 = from the right). */
        go = { p, dir ->
            if (p in positions.indices) {
                val from = pos
                pos = p
                val next = viewFor(p)
                val old = current
                stage.addView(next, FrameLayout.LayoutParams(-1, -1))
                current = next
                val w = stage.width.toFloat().takeIf { it > 0 } ?: 1000f
                if (old != null && dir != 0) {
                    next.translationX = dir * w * 0.35f; next.alpha = 0f
                    next.animate().translationX(0f).alpha(1f).setDuration(Anim.SCREEN_MS).setInterpolator(Anim.ease).start()
                    old.animate().translationX(-dir * w * 0.25f).alpha(0f).setDuration(Anim.SCREEN_MS * 3 / 4).setInterpolator(Anim.ease)
                        .withEndAction { stage.removeView(old) }.start()
                } else old?.let { stage.removeView(it) }
                refreshBar()
                styleLabels(from)
            } else current?.let { v ->   // nothing further: a little bounce
                v.animate().translationX(-dir * 30f).setDuration(90).withEndAction { v.animate().translationX(0f).setDuration(160).start() }.start()
            }
        }

        if (positions.size > 1) {
            positions.forEachIndexed { i, idx ->
                val bg = rounded(C.cardAlt, ctx.dp(18f))
                val tv = W.text(ctx, if (idx < 0) "All" else items[idx].label, 14f, C.text, true).apply {
                    background = ripple(bg); gravity = Gravity.CENTER
                    val v = ctx.dpi(7f); val h = ctx.dpi(14f); setPadding(h, v, h, v)
                    isClickable = true; setOnClickListener { if (i != pos) go(i, if (i > pos) 1 else -1) }
                }
                strip.addView(tv, LinearLayout.LayoutParams(-2, -2).apply { if (i > 0) leftMargin = ctx.dpi(6f) })
                labels.add(tv to bg)
            }
            root.addView(HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(strip) })
        }
        root.addView(hint)

        d.setOnKeyListener { _, code, ev ->
            if (code == KeyEvent.KEYCODE_BACK && ev.action == KeyEvent.ACTION_UP) { close(); true } else code == KeyEvent.KEYCODE_BACK
        }
        d.setContentView(root, ViewGroup.LayoutParams(-1, -1))
        d.window?.setWindowAnimations(0)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        // load every map (most are already cached from the grid)
        items.forEachIndexed { i, img ->
            val have = ImageCache.cached(img)
            if (have != null) { bitmaps[i] = have; return@forEachIndexed }
            Bg.run({ ImageCache.load(img) }) { r ->
                r.onSuccess { (b, u) -> bitmaps[i] = b; urls[i] = u }
                r.onFailure { failed[i] = true }
                // replace a "loading" placeholder once its map (or all maps, for "All") is ready
                val idx = positions[pos]
                if ((idx == i || idx < 0) && current !is ZoomImageView) {
                    val next = viewFor(pos)
                    if (next is ZoomImageView || (idx >= 0 && failed[idx])) {
                        current?.let { stage.removeView(it) }
                        stage.addView(next, FrameLayout.LayoutParams(-1, -1)); current = next
                        Anim.reveal(next, dyPx = 0f)
                    }
                }
            }
        }

        current = viewFor(pos)
        stage.addView(current, FrameLayout.LayoutParams(-1, -1))
        refreshBar()
        styleLabels(-1)

        root.alpha = 0f; stage.scaleX = 0.92f; stage.scaleY = 0.92f
        d.show()
        root.animate().alpha(1f).setDuration(200).setInterpolator(Anim.ease).start()
        stage.animate().scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(Anim.ease).start()
    }
}
