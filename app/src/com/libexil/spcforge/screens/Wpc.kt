package com.libexil.spcforge.screens

import android.widget.LinearLayout
import com.libexil.spcforge.MainActivity
import com.libexil.spcforge.core.Repo
import com.libexil.spcforge.core.Spc
import com.libexil.spcforge.core.Time
import com.libexil.spcforge.core.Wpc
import com.libexil.spcforge.ui.C
import com.libexil.spcforge.ui.Icon
import com.libexil.spcforge.ui.W
import com.libexil.spcforge.ui.dp
import com.libexil.spcforge.ui.dpi
import com.libexil.spcforge.ui.onColor
import com.libexil.spcforge.ui.rounded

object WpcData {
    fun eroPage(force: Boolean) = Repo.get("wpc-ero-page", 5 * 60_000L, force) { Wpc.eroPage() }
    fun eroAt(day: Int, lat: Double, lon: Double, force: Boolean): String? = Repo.get(String.format(java.util.Locale.US, "wpc-ero-%d-%.3f,%.3f", day, lat, lon), 5 * 60_000L, force) {
        Wpc.eroAt(day, lat, lon, Wpc.eroGeoLinks(eroPage(force))).getOrThrow()
    }
    fun eroText(force: Boolean) = Repo.get("wpc-qpferd", 10 * 60_000L, force) { Wpc.loadDiscussion("qpferd", "QPFERD", "Excessive Rainfall") }
    fun mpds(force: Boolean) = Repo.get("wpc-mpds", 2 * 60_000L, force) { Wpc.loadMpds() }
    fun mpdsHere(lat: Double, lon: Double, force: Boolean) =
        Repo.get(String.format(java.util.Locale.US, "wpc-mpd-at-%.3f,%.3f", lat, lon), 2 * 60_000L, force) { Wpc.mpdsAt(lat, lon, System.currentTimeMillis()) }
    fun section(s: Wpc.Section, force: Boolean) = Repo.get("wpc-${s.key}", 10 * 60_000L, force) { Wpc.loadSection(s) }

    fun mpdRow(a: MainActivity, m: Wpc.Mpd) = W.listRow(a, "Flood MPD #${m.number}",
        listOfNotNull(m.concerning.ifBlank { null }, if (m.untilMs > 0) "Until ${Time.friendly(m.untilMs)}" else null).joinToString(" · "),
        bar = m.color, icon = Icon.DROP) { a.push(MpdScreen(a, m)) }

    /** "Flood risk" pill row used on Home and in the WPC tab. */
    fun eroBanner(a: MainActivity, cat: String?, prefix: String): LinearLayout {
        val color = cat?.let { Wpc.ERO_COLOR[it] } ?: Spc.NONE_COLOR
        val c = W.row(a).apply { background = rounded(color, a.dp(10f)); setPadding(a.dpi(12f), a.dpi(8f), a.dpi(12f), a.dpi(8f)) }
        val col = W.col(a)
        col.addView(W.text(a, prefix + Wpc.eroLabel(cat), 14.5f, onColor(color), true))
        cat?.let { col.addView(W.text(a, "${Wpc.ERO_PCT[it]} chance of flash-flooding rain within 25 miles", 13f, onColor(color))) }
        c.addView(col)
        return c
    }
}

/** Weather Prediction Center: flood risk (EROs + MPDs), rain totals, winter, days 3–7 hazards, forecast maps, heat. */
class WpcScreen(a: MainActivity) : Screen(a) {
    override val title = "Weather Prediction Center"
    private var section = 0
    private var eroDay = 1
    private val labels = listOf("Flood risk") + Wpc.SECTIONS.map { it.label }
    override val webUrl: String get() = if (section == 0) Wpc.ERO_PAGE else Wpc.SECTIONS[section - 1].page

    override fun render(force: Boolean) {
        body.addView(W.chips(a, labels, section, scroll = true) { section = it; reload(false); a.updateBar() })
        if (section == 0) flood(force) else other(Wpc.SECTIONS[section - 1], force)
    }

    private fun flood(force: Boolean) {
        body.addView(W.gap(a, 10f))
        body.addView(W.chips(a, (1..5).map { "Day $it" }, eroDay - 1) { eroDay = it + 1; reload(false) })
        val day = eroDay
        val here = slot(top = 10f)
        if (a.prefs.hasLocation) async({ WpcData.eroAt(day, a.prefs.lat, a.prefs.lon, force) }) { r ->
            if (r.isSuccess) here.addView(WpcData.eroBanner(a, r.getOrNull(), (a.prefs.placeName.ifBlank { "Your location" }) + ": "))
        }
        val img = slot(top = 10f)
        loading(img)
        async({ WpcData.eroPage(force) }) { r ->
            img.removeAllViews()
            image(img, Wpc.eroImage(day, r.getOrNull() ?: ""))
        }
        body.addView(W.note(a, "Chance that rain will be heavy enough to cause flash flooding within 25 miles of a point: " +
            "Marginal 5%+, Slight 15%+, Moderate 40%+, High 70%+. Tap the map to zoom.").apply { setPadding(a.dpi(4f), a.dpi(6f), 0, 0) })

        body.addView(W.section(a, "Flood discussions (MPDs)"))
        val list = slot()
        loading(list)
        async({ WpcData.mpds(force) }) { r ->
            list.removeAllViews()
            val ms = r.getOrNull() ?: run { failed(list, "flood discussions", r.exceptionOrNull()); return@async }
            if (ms.isEmpty()) list.addView(W.card(a).apply { addView(W.note(a, "No mesoscale precipitation discussions are in effect.")) })
            for (m in ms) list.addView(WpcData.mpdRow(a, m), W.lp(bottom = a.dpi(6f)))
        }

        body.addView(W.section(a, "Excessive rainfall discussion"))
        val text = slot()
        loading(text)
        async({ WpcData.eroText(force) }) { r ->
            text.removeAllViews()
            val t = r.getOrNull()
            if (t == null) text.addView(W.note(a, "The discussion isn't available right now.")) else productText(text, t)
        }
    }

    private fun other(s: Wpc.Section, force: Boolean) {
        if (s.note.isNotEmpty()) body.addView(W.note(a, s.note).apply { setPadding(a.dpi(4f), a.dpi(10f), a.dpi(4f), 0) })
        val content = slot(top = 6f)
        loading(content)
        async({ WpcData.section(s, force) }) { r ->
            content.removeAllViews()
            val p = r.getOrNull() ?: run { failed(content, s.label.lowercase(), r.exceptionOrNull()); return@async }
            p.images.forEachIndexed { i, img -> image(content, img, top = if (i == 0) 4f else 12f, hideIfMissing = true, caption = true) }
            p.texts.firstOrNull()?.let { content.addView(W.section(a, s.textLabel)); productText(content, it) }
            if (p.images.isEmpty() && p.texts.isEmpty()) content.addView(W.note(a, "Nothing could be loaded – tap ↗ to open the page on WPC's site."))
        }
    }
}

class MpdScreen(a: MainActivity, private val m: Wpc.Mpd) : Screen(a) {
    override val title = "Flood MPD #${m.number}"
    override val webUrl: String get() = Wpc.mpdPage(m)

    override fun render(force: Boolean) {
        val c = W.card(a)
        val row = W.row(a)
        row.addView(W.pill(a, if (m.likely) "FLASH FLOODING LIKELY" else "FLASH FLOODING POSSIBLE", m.color))
        c.addView(row)
        c.addView(W.note(a, listOfNotNull(
            if (m.issueMs > 0) "Issued ${Time.friendly(m.issueMs)}" else null,
            if (m.untilMs > 0) "until ${Time.friendly(m.untilMs)}" else null).joinToString(" · ")).apply { setPadding(0, a.dpi(8f), 0, 0) })
        body.addView(c, W.lp(bottom = a.dpi(10f)))
        val content = slot()
        loading(content)
        async({ Repo.get("wpc-mpd-${m.number}", 5 * 60_000L, force) { Wpc.loadMpdDetail(m) } }) { r ->
            content.removeAllViews()
            val p = r.getOrNull() ?: run { failed(content, "this discussion", r.exceptionOrNull()); return@async }
            showProduct(content, p)
        }
    }
}
