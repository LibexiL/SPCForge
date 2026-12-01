package com.libexil.spcforge.core

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Weather Prediction Center: flood (excessive rainfall) risk, MPDs, rain totals, winter, hazards, forecast maps. */
object Wpc {
    const val BASE = "https://www.wpc.ncep.noaa.gov"
    const val ERO_PAGE = "$BASE/qpf/excessive_rainfall_outlook_ero.php"
    const val MPD_PAGE = "$BASE/metwatch/metwatch_mpd.php"

    fun discussionUrl(code: String) = "$BASE/discussions/hpcdiscussions.php?disc=$code"

    /** A WPC text product: WPC's own page first, then the IEM archive (AFOS id). */
    fun loadDiscussion(code: String, pil: String, expect: String): String? {
        try {
            Html.pres(Net.getPage(discussionUrl(code))).let { t -> Spc.mainText(t, expect) }?.let { if (it.length > 120) return it }
        } catch (_: Exception) {}
        return try { Net.getText(Spc.afosUrl(pil)).takeIf { it.isNotBlank() } } catch (_: Exception) { null }
    }

    // ------------------------------------------------------------------ excessive rainfall outlook
    val ERO_CATS = listOf("MRGL", "SLGT", "MDT", "HIGH")
    val ERO_COLOR = mapOf("MRGL" to 0xff7fcf7f.toInt(), "SLGT" to 0xffffe066.toInt(), "MDT" to 0xffff5050.toInt(), "HIGH" to 0xffff66ff.toInt())
    val ERO_NAME = mapOf("MRGL" to "Marginal risk", "SLGT" to "Slight risk", "MDT" to "Moderate risk", "HIGH" to "High risk")
    val ERO_PCT = mapOf("MRGL" to "5%+", "SLGT" to "15%+", "MDT" to "40%+", "HIGH" to "70%+")

    fun eroLabel(cat: String?): String = if (cat == null) "No excessive-rainfall risk" else
        "${ERO_NAME[cat]} (${ERO_CATS.indexOf(cat) + 1} of 4)"

    /** "Marginal (At Least 5%)", "SLGT", "Slight (15-40%)"... → MRGL / SLGT / MDT / HIGH */
    fun eroCat(s: String): String? {
        val t = s.trim().uppercase(Locale.US)
        return when {
            t.startsWith("MRGL") || t.startsWith("MARGINAL") -> "MRGL"
            t.startsWith("SLGT") || t.startsWith("SLIGHT") -> "SLGT"
            t.startsWith("MDT") || t.startsWith("MODERATE") -> "MDT"
            t.startsWith("HIGH") -> "HIGH"
            else -> null
        }
    }

    private val ERO_KEYS = mapOf(1 to listOf("94e"), 2 to listOf("98e"), 3 to listOf("99e"), 4 to listOf("d4", "day4"), 5 to listOf("d5", "day5"))

    fun eroImage(day: Int, pageHtml: String): Img {
        val found = Html.images(pageHtml, ERO_PAGE) { n -> ERO_KEYS[day]!!.any { n.contains(it) } && !n.contains("thumb") }
        val guesses = when (day) {
            1 -> listOf("$BASE/qpf/94ewbg.gif", "$BASE/qpf/94ewbg.png")
            2 -> listOf("$BASE/qpf/98ewbg.gif", "$BASE/qpf/98ewbg.png")
            3 -> listOf("$BASE/qpf/99ewbg.gif", "$BASE/qpf/99ewbg.png")
            else -> listOf("$BASE/qpf/ero_d45/images/d${day}wbg.gif", "$BASE/qpf/ero_d45/images/d${day}wbg.png")
        }
        return Img("Day $day excessive rainfall outlook", (found + guesses).distinct())
    }

    fun eroPage(): String = try { Net.getPage(ERO_PAGE) } catch (_: Exception) { "" }

    /** GeoJSON links on the ERO page, by day (WPC publishes Day 1–5). */
    fun eroGeoLinks(html: String): Map<Int, String> {
        val out = HashMap<Int, String>()
        for (u in Html.matches(html, Regex("""href\s*=\s*["']([^"']+\.geojson)["']""", RegexOption.IGNORE_CASE))) {
            val d = Regex("""(?i)day\s*_?(\d)""").find(u.substringAfterLast('/'))?.groupValues?.get(1)?.toIntOrNull() ?: continue
            out.putIfAbsent(d, Html.resolve(ERO_PAGE, Html.decode(u)))
        }
        return out
    }

    class EroArea(val cat: String, val rings: List<FloatArray>) {
        private val box = Geo.ringsBox(rings)
        fun contains(lat: Double, lon: Double) =
            lat >= box[0] && lat <= box[1] && lon >= box[2] && lon <= box[3] && Geo.ringsContain(rings, lat, lon)
    }

    fun parseEroGeo(json: String): List<EroArea> {
        val out = ArrayList<EroArea>()
        for (f in Json.parse(json).obj()["features"].arr()) {
            val fo = f.obj()
            val props = fo["properties"].obj()
            val cat = props.values.mapNotNull { (it as? String)?.let { s -> eroCat(s) } }.firstOrNull() ?: continue
            val r = Geo.rings(fo["geometry"].obj())
            if (r.isNotEmpty()) out.add(EroArea(cat, r))
        }
        return out
    }

    fun highest(cats: Collection<String>): String? = cats.maxByOrNull { ERO_CATS.indexOf(it) }

    /** IEM's point service: every outlook threshold object that is valid now. */
    fun parseIemPoint(json: String, now: Long): String? {
        val cats = ArrayList<String>()
        fun walk(v: Any?) {
            when (v) {
                is Map<*, *> -> {
                    val th = v["threshold"] as? String
                    if (th != null) {
                        val cat = eroCat(th)
                        val exp = v.entries.firstOrNull { (k, _) -> (k as String).contains("expire") || k == "utc_end" }?.value as? String
                        val iss = v.entries.firstOrNull { (k, _) -> (k as String) == "utc_issue" || k == "issue" || k == "utc_product_issue" }?.value as? String
                        val ok = exp != null && Time.parseIso(exp) > now && (iss == null || Time.parseIso(iss) <= now + 3600_000L)
                        if (cat != null && ok) cats.add(cat)
                    }
                    v.values.forEach { walk(it) }
                }
                is List<*> -> v.forEach { walk(it) }
            }
        }
        walk(Json.parse(json))
        return highest(cats)
    }

    /** Highest ERO category at a point for day 1..5, or null; [geo] are the GeoJSON links from the ERO page. */
    fun eroAt(day: Int, lat: Double, lon: Double, geo: Map<Int, String>): Result<String?> {
        geo[day]?.let { u ->
            try { return Result.success(highest(parseEroGeo(Net.getText(u)).filter { it.contains(lat, lon) }.map { it.cat })) } catch (_: Exception) {}
        }
        return try {
            val u = String.format(Locale.US, "${Spc.IEM}/json/wpcoutlook.py?lat=%.4f&lon=%.4f&day=%d&last=1", lat, lon, day)
            Result.success(parseIemPoint(Net.getText(u), System.currentTimeMillis()))
        } catch (e: Exception) { Result.failure(e) }
    }

    // ------------------------------------------------------------------ mesoscale precipitation discussions
    class Mpd(val number: Int, val issueMs: Long, val untilMs: Long, val concerning: String, val link: String?) {
        val likely: Boolean get() = concerning.contains("likely", true)
        val color: Int get() = if (likely) 0xff2e9bff.toInt() else 0xff35c7c7.toInt()
    }

    /** "27/0002" (day of month / UTC time) → epoch ms, picking the month that puts it nearest [now]. */
    fun dayTime(day: Int, hhmm: String, now: Long): Long {
        val h = hhmm.take(2).toIntOrNull() ?: return 0
        val m = hhmm.drop(2).take(2).toIntOrNull() ?: return 0
        var best = 0L
        for (shift in -1..1) {
            val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = now; set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, shift)
                if (day > getActualMaximum(Calendar.DAY_OF_MONTH)) return@apply
                set(Calendar.DAY_OF_MONTH, day); set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            if (c.get(Calendar.DAY_OF_MONTH) != day) continue
            val t = c.timeInMillis
            if (best == 0L || Math.abs(t - now) < Math.abs(best - now)) best = t
        }
        return best
    }

    fun parseMpdList(html: String, now: Long): List<Mpd> {
        val text = Html.strip(html).replace(' ', ' ')
        if (Regex("""(?i)no\s+(mpds|mesoscale precipitation discussions)\s+are\s+currently\s+in\s+effect""").containsMatchIn(text)) return emptyList()
        val links = HashMap<Int, String>()
        for (m in Regex("""href\s*=\s*["']([^"']*mpd[^"']*?[?&](?:amp;)?md=0*(\d+)[^"']*)["']""", RegexOption.IGNORE_CASE).findAll(html)) {
            val n = m.groupValues[2].toIntOrNull() ?: continue
            links.putIfAbsent(n, Html.resolve(MPD_PAGE, Html.decode(m.groupValues[1])))
        }
        val out = LinkedHashMap<Int, Mpd>()
        val re = Regex("""MPD\s*#\s*(\d{1,4})\s*Issued:\s*(\d{1,2})/(\d{4})\s*UTC\s*Until:\s*(\d{1,2})/(\d{4})\s*UTC\s*Concerning:\s*([^\n|]+)""", RegexOption.IGNORE_CASE)
        for (m in re.findAll(text)) {
            val n = m.groupValues[1].toInt()
            val until = dayTime(m.groupValues[4].toInt(), m.groupValues[5], now)
            if (until in 1 until now) continue
            out.putIfAbsent(n, Mpd(n, dayTime(m.groupValues[2].toInt(), m.groupValues[3], now), until,
                m.groupValues[6].trim().trimEnd('.', ' '), links[n]))
        }
        return out.values.sortedByDescending { it.number }
    }

    fun loadMpds(): List<Mpd> = parseMpdList(Net.getPage(MPD_PAGE), System.currentTimeMillis())

    fun mpdPage(m: Mpd): String {
        val y = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { if (m.issueMs > 0) timeInMillis = m.issueMs }.get(Calendar.YEAR)
        return m.link ?: "$BASE/metwatch/metwatch_mpd_multi.php?md=${m.number}&yr=$y"
    }

    fun loadMpdDetail(m: Mpd): Product {
        val n4 = Spc.pad4(m.number)
        val page = mpdPage(m)
        var html = ""
        try { html = Net.getPage(page) } catch (_: Exception) {}
        val urls = LinkedHashSet<String>(Html.images(html, page) { it.contains(n4) || it.contains("_${m.number}.") })
        urls.add("$BASE/metwatch/images/mcd$n4.gif"); urls.add("$BASE/metwatch/images/mcd$n4.png")
        val text = Spc.mainText(Html.pres(html), "Mesoscale Precipitation Discussion")
        return Product("Mesoscale Precipitation Discussion #$n4", page, listOf(Img("MPD $n4", urls.toList())), listOfNotNull(text))
    }

    /** Numbers of MPDs valid now whose area includes the point (IEM point service). */
    fun mpdsAt(lat: Double, lon: Double, now: Long): Set<Int> {
        val out = HashSet<Int>()
        val json = Net.getText(String.format(Locale.US, "${Spc.IEM}/json/wpcmpd.py?lat=%.4f&lon=%.4f", lat, lon))
        fun walk(v: Any?) {
            when (v) {
                is Map<*, *> -> {
                    val num = (v["product_num"] ?: v["num"] ?: v["number"]).let { (it as? Number)?.toInt() ?: (it as? String)?.toIntOrNull() }
                    val exp = v.entries.firstOrNull { (k, _) -> (k as String).contains("expire") }?.value as? String
                    val iss = v.entries.firstOrNull { (k, _) -> (k as String).contains("issue") }?.value as? String
                    if (num != null && exp != null && Time.parseIso(exp) > now && (iss == null || Time.parseIso(iss) <= now + 600_000L)) out.add(num)
                    v.values.forEach { walk(it) }
                }
                is List<*> -> v.forEach { walk(it) }
            }
        }
        walk(Json.parse(json))
        return out
    }

    // ------------------------------------------------------------------ other WPC pages
    class Section(val key: String, val label: String, val page: String, val keep: (String) -> Boolean,
                  val guesses: List<Img> = emptyList(), val textCode: String? = null, val textPil: String? = null,
                  val textLabel: String = "Discussion", val textExpect: String = "", val note: String = "")

    val RAIN = Section("rain", "Rain totals", "$BASE/qpf/qpf2.shtml",
        keep = { n -> n.contains("qwbg") || n.matches(Regex("""p(24|48|72|120|168)i\.(gif|png)""")) || n.contains("_fill") },
        guesses = listOf(
            Img("Day 1 rainfall", listOf("$BASE/qpf/fill_94qwbg.gif")),
            Img("Day 2 rainfall", listOf("$BASE/qpf/fill_98qwbg.gif")),
            Img("Day 3 rainfall", listOf("$BASE/qpf/fill_99qwbg.gif")),
            Img("5-day total", listOf("$BASE/qpf/p120i.gif")),
            Img("7-day total", listOf("$BASE/qpf/p168i.gif")),
        ),
        note = "WPC's forecast rain (and melted snow) totals, in inches.")

    val WINTER = Section("winter", "Winter", "$BASE/wwd/winter_wx.shtml",
        keep = { n -> (n.contains("snow") || n.contains("ice") || n.contains("zr") || n.contains("prb") || n.contains("wssi") || n.contains("pwpf") ||
            n.contains("lowtrack") || n.contains("key")) && !n.contains("thumb") },
        textCode = "qpfhsd", textPil = "QPFHSD", textLabel = "Heavy snow & icing discussion", textExpect = "Heavy Snow",
        note = "Chances of heavy snow and of significant freezing rain. WPC's winter desk runs mid-September to mid-May.")

    val HAZARDS = Section("hazards", "Days 3–7", "$BASE/threats/threats.php",
        keep = { n -> n.contains("hazard") || n.contains("threat") || n.contains("d3_7") || n.contains("d37") },
        textCode = "pmdepd", textPil = "PMDEPD", textLabel = "Extended forecast discussion", textExpect = "Extended Forecast",
        note = "Hazards WPC expects in 3 to 7 days: heavy rain, heavy snow, high winds, extreme heat or cold.")

    val MAPS = Section("maps", "Forecast maps", "$BASE/NationalForecastChart/staticmaps/",
        keep = { n -> n.contains("noaad") || n.contains("nfc") || n.contains("day") },
        guesses = listOf(
            Img("National forecast – today", listOf("$BASE/NationalForecastChart/staticmaps/noaad1.png", "$BASE/NationalForecastChart/staticmaps/noaad1.gif")),
            Img("National forecast – tomorrow", listOf("$BASE/NationalForecastChart/staticmaps/noaad2.png", "$BASE/NationalForecastChart/staticmaps/noaad2.gif")),
            Img("National forecast – day 3", listOf("$BASE/NationalForecastChart/staticmaps/noaad3.png", "$BASE/NationalForecastChart/staticmaps/noaad3.gif")),
            Img("Current surface analysis", listOf("$BASE/sfc/namussfcwbg.gif", "$BASE/sfc/usfntsfcwbg.gif"), whiteBg = true),
        ),
        textCode = "pmdspd", textPil = "PMDSPD", textLabel = "Short range forecast discussion", textExpect = "Short Range",
        note = "Fronts, highs and lows, and the weather they bring over the next three days.")

    val HEAT = Section("heat", "Heat", "$BASE/heat_index.shtml",
        keep = { n -> n.contains("heat") || n.contains("hi_") || n.contains("_hi") || n.contains("maxt") },
        note = "Forecast heat index. Mostly quiet outside the warm season.")

    val SECTIONS = listOf(RAIN, WINTER, HAZARDS, MAPS, HEAT)

    /** A section's graphics (guessed names first, then what the page itself shows) and its text. */
    fun loadSection(s: Section): Product {
        var html = ""
        try { html = Net.getPage(s.page) } catch (_: Exception) {}
        val found = Html.images(html, s.page, s.keep)
        val known = s.guesses.flatMap { it.urls }.toSet()
        val extra = found.filter { it !in known }.take(10).map { Img(pretty(it), listOf(it)) }
        val text = if (s.textCode != null && s.textPil != null) loadDiscussion(s.textCode, s.textPil, s.textExpect) else null
        return Product(s.label, s.page, s.guesses + extra, listOfNotNull(text))
    }

    private fun pretty(url: String) = url.substringAfterLast('/').substringBeforeLast('.').replace('_', ' ')
}
