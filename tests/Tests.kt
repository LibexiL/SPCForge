package com.libexil.spcforge.tests

import com.libexil.spcforge.core.Geo
import com.libexil.spcforge.core.Html
import com.libexil.spcforge.core.Nhc
import com.libexil.spcforge.core.Releases
import com.libexil.spcforge.core.Spc
import com.libexil.spcforge.core.TextFmt
import com.libexil.spcforge.core.Time
import com.libexil.spcforge.core.Wpc
import kotlin.system.exitProcess

private var failures = 0
private fun check(name: String, ok: Boolean, detail: () -> String = { "" }) {
    if (ok) println("ok   $name") else { failures++; println("FAIL $name ${detail()}") }
}

private val OUTLOOK_HTML = """
<html><head><title>Nov 18, 2026 2000 UTC Day 1 Convective Outlook</title></head><body>
<img src="/images/spc_logo.gif"><img src="/new/images/nav_bar.gif">
<a href="javascript:show_tab('otlk_2000')" onmouseover="show_tab('otlk_2000')">Categorical</a>
<a href="javascript:show_tab('probotlk_2000_torn')">Tornado</a>
<a href="javascript:show_tab('probotlk_2000_wind')">Wind</a>
<a href="javascript:show_tab('probotlk_2000_hail')">Hail</a>
<a href="day1otlk_1300.html">1300Z</a>
<img name="otlk_img" src="day1otlk_2000.png" width="815">
<table><tr><td>SLIGHT</td><td>42,104</td><td>1,234,567</td><td>Tulsa, OK...Wichita, KS...</td></tr>
<tr><td>MARGINAL</td><td>88,000</td><td>5,000,000</td><td>Dallas, TX...</td></tr>
<tr><td>Area (sq. mi.)</td><td>x</td><td>y</td></tr></table>
<pre>
   SPC AC 181952

   Day 1 Convective Outlook
   NWS Storm Prediction Center Norman OK
   0152 PM CST Wed Nov 18 2026

   Valid 182000Z - 191200Z

   ...THERE IS A SLIGHT RISK OF SEVERE THUNDERSTORMS ACROSS PARTS OF
   NORTHEAST OKLAHOMA AND SOUTHEAST KANSAS...

   ...SUMMARY...
   Scattered severe thunderstorms capable of large hail and damaging
   winds are expected this evening across parts of northeast Oklahoma
   &amp; southeast Kansas.

   ..Smith.. 11/18/2026

   <a href="/products/outlook/archive/pts.txt">CLICK TO GET WUUS01 PTSDY1 PRODUCT</a>
</pre></body></html>
""".trimIndent()

private val CSV = """
Time,F_Scale,Location,County,State,Lat,Lon,Comments
2215,EF2,3 N Norman,Cleveland,OK,35.27,-97.44,Tornado crossed I-35, damaging homes. (OUN)
Time,Speed,Location,County,State,Lat,Lon,Comments
2300,UNK,Tulsa,Tulsa,OK,36.15,-95.99,Trees down. (TSA)
0130,80,Joplin,Jasper,MO,37.08,-94.51,Measured gust. (SGF)
Time,Size,Location,County,State,Lat,Lon,Comments
2230,175,Moore,Cleveland,OK,35.34,-97.49,Golf ball hail. (OUN)
2245,200,Moore,Cleveland,OK,35.34,-97.49,(OUN)
""".trimIndent()

private val MD_JSON = """
{"type":"FeatureCollection","features":[{"type":"Feature","properties":{"product_id":"202611182100-KWNS-ACUS11-SWOMCD",
"num":2145,"year":2026,"issue":"2026-11-18T21:00:00Z","expire":"2026-11-18T23:00:00Z","concerning":"Severe potential...Watch likely",
"watch_confidence":80},"geometry":{"type":"Polygon","coordinates":[[[-98,35],[-95,35],[-95,37],[-98,37],[-98,35]]]}}]}
""".trimIndent()

private val NWS_JSON = """
{"type":"FeatureCollection","features":[
{"properties":{"event":"Tornado Watch","areaDesc":"Cleveland, OK; McClain, OK; Grady, OK","expires":"2026-11-19T03:00:00-06:00","ends":"2026-11-19T04:00:00Z",
 "parameters":{"VTEC":["/O.NEW.KOUN.TO.A.0612.261118T2200Z-261119T0400Z/"]}}},
{"properties":{"event":"Tornado Watch","areaDesc":"Montgomery, KS","expires":"2026-11-19T03:00:00-06:00","ends":"2026-11-19T04:00:00Z",
 "parameters":{"VTEC":["/O.NEW.KICT.TO.A.0612.261118T2200Z-261119T0400Z/"]}}},
{"properties":{"event":"Severe Thunderstorm Watch","areaDesc":"Jasper, MO","expires":"2026-11-19T02:00:00Z","ends":null,
 "parameters":{"VTEC":["/O.NEW.KSGF.SV.A.0613.261118T2300Z-261119T0500Z/"]}}},
{"properties":{"event":"Flood Watch","areaDesc":"X, MO","parameters":{"VTEC":["/O.NEW.KSGF.FA.A.0003.000000T0000Z-261119T0500Z/"]}}}
]}
""".trimIndent()

private val OUTLOOK_GEO = """
{"type":"FeatureCollection","features":[
{"properties":{"category":"CATEGORICAL","threshold":"MRGL","issue":"2026-11-18T20:00:00Z","expire":"2026-11-19T12:00:00Z"},
 "geometry":{"type":"Polygon","coordinates":[[[-100,33],[-93,33],[-93,39],[-100,39],[-100,33]]]}},
{"properties":{"category":"CATEGORICAL","threshold":"SLGT","issue":"2026-11-18T20:00:00Z","expire":"2026-11-19T12:00:00Z"},
 "geometry":{"type":"MultiPolygon","coordinates":[[[[-98,35],[-95,35],[-95,37],[-98,37],[-98,35]]]]}},
{"properties":{"category":"TORNADO","threshold":"0.02","issue":"2026-11-18T20:00:00Z","expire":"2026-11-19T12:00:00Z"},
 "geometry":{"type":"Polygon","coordinates":[[[-98,35],[-95,35],[-95,37],[-98,37],[-98,35]]]}},
{"properties":{"category":"HAIL","threshold":"0.15","issue":"2026-11-18T20:00:00Z","expire":"2026-11-19T12:00:00Z"},
 "geometry":{"type":"Polygon","coordinates":[[[-98,35],[-95,35],[-95,37],[-98,37],[-98,35]]]}},
{"properties":{"category":"HAIL","threshold":"0.05","issue":"2026-11-18T20:00:00Z","expire":"2026-11-19T12:00:00Z"},
 "geometry":{"type":"Polygon","coordinates":[[[-100,33],[-93,33],[-93,39],[-100,39],[-100,33]]]}},
{"properties":{"category":"HAIL","threshold":"SIGN","issue":"2026-11-18T20:00:00Z","expire":"2026-11-19T12:00:00Z"},
 "geometry":{"type":"Polygon","coordinates":[[[-98,35],[-95,35],[-95,37],[-98,37],[-98,35]]]}}
]}
""".trimIndent()


private val STORMS = """
{"activeStorms":[
{"id":"ep212026","binNumber":"EP1","name":"Raymond","classification":"TS","intensity":"45","pressure":"1000",
 "latitude":"15.2N","longitude":"105.1W","latitudeNumeric":15.2,"longitudeNumeric":-105.1,"movementDir":300,"movementSpeed":9,
 "lastUpdate":"2026-11-19T21:00:00.000Z",
 "publicAdvisory":{"advNum":"005","issuance":"2026-11-19T21:00:00.000Z","url":"https://www.nhc.noaa.gov/text/refresh/MIATCPEP1+shtml/192034.shtml"},
 "forecastGraphics":{"advNum":"005","url":"https://www.nhc.noaa.gov/graphics_ep1.shtml"}},
{"id":"al182026","binNumber":"AT3","name":"Sara","classification":"HU","intensity":"115","pressure":"945",
 "latitude":"18.0N","longitude":"80.5W","movementDir":"5",
 "lastUpdate":"2026-11-19T21:00:00.000Z",
 "publicAdvisory":{"advNum":"012A","url":"http://www.nhc.noaa.gov/text/refresh/MIATCPAT3+shtml/1.shtml"}},
{"id":"al192026","binNumber":"AT4","name":"Nineteen","classification":"TD","intensity":"30","pressure":"1007","latitudeNumeric":12.0,"longitudeNumeric":-45.0}
]}
""".trimIndent()

private val TCP = """
   BULLETIN
   Hurricane Sara Advisory Number  12A

   SUMMARY OF 700 PM EST...0000 UTC...INFORMATION
   ----------------------------------------------
   LOCATION...18.0N 80.5W
   ABOUT 150 MI...240 KM SSW OF GRAND CAYMAN
   MAXIMUM SUSTAINED WINDS...130 MPH...215 KM/H
   PRESENT MOVEMENT...N OR 5 DEGREES AT 6 MPH...9 KM/H
   MINIMUM CENTRAL PRESSURE...945 MB...27.91 INCHES
""".trimIndent()

private val MPD_HTML = """
<html><body><h2>Current Mesoscale Precipitation Discussions (MPDs)</h2>
<a href="metwatch_mpd_multi.php?md=741&amp;yr=2026"><img src="images/mcd0741_thumb.gif">MD0741 Thumbnail Image</a>
<table><tr><td>MPD #0741</td></tr><tr><td>Issued: 30/2302 UTC</td></tr><tr><td>Until: 01/0502 UTC</td></tr>
<tr><td>Concerning: Heavy rainfall...Flash flooding likely</td></tr></table>
<table><tr><td>MPD #0740</td></tr><tr><td>Issued: 30/1700 UTC</td></tr><tr><td>Until: 30/2200 UTC</td></tr>
<tr><td>Concerning: Heavy rainfall...Flash flooding possible</td></tr></table>
</body></html>
""".trimIndent()

private val ERO_GEO = """
{"type":"FeatureCollection","features":[
{"type":"Feature","properties":{"PRODUCT":"Day 1 Excessive Rainfall","OUTLOOK":"Marginal (At Least 5%)"},
 "geometry":{"type":"Polygon","coordinates":[[[-100,30],[-80,30],[-80,40],[-100,40],[-100,30]]]}},
{"type":"Feature","properties":{"PRODUCT":"Day 1 Excessive Rainfall","OUTLOOK":"Slight (At Least 15%)"},
 "geometry":{"type":"Polygon","coordinates":[[[-90,33],[-85,33],[-85,36],[-90,36],[-90,33]]]}}
]}
""".trimIndent()

private val IEM_ERO = """
{"outlooks":[
 {"day":1,"threshold":"SLGT","category":"CATEGORICAL","utc_issue":"2026-11-30T15:00Z","utc_expire":"2026-12-01T12:00Z"},
 {"day":1,"threshold":"MDT","category":"CATEGORICAL","utc_issue":"2026-06-02T15:00Z","utc_expire":"2026-06-03T12:00Z"}
]}
""".trimIndent()

fun main() {
    // ---- outlook page scraping
    check("issuance time", Spc.issuanceTime(OUTLOOK_HTML, 1) == "2000") { Spc.issuanceTime(OUTLOOK_HTML, 1).toString() }
    val imgs = Spc.outlookImages(1, "2000")
    check("categorical image", imgs[0].urls[0] == "https://www.spc.noaa.gov/products/outlook/day1otlk_2000.png") { imgs[0].urls.toString() }
    check("tornado image", imgs[1].urls[0] == "https://www.spc.noaa.gov/products/outlook/day1probotlk_2000_torn.png")
    check("day3 images", Spc.outlookImages(3, "0730").map { it.label } == listOf("Categorical", "Probabilistic"))
    val found = Html.images(OUTLOOK_HTML, Spc.outlookPage(1))
    check("page images skip logos", found == listOf("https://www.spc.noaa.gov/products/outlook/day1otlk_2000.png")) { found.toString() }
    check("title", Html.title(OUTLOOK_HTML) == "Nov 18, 2026 2000 UTC Day 1 Convective Outlook")
    val rt = Spc.riskTable(OUTLOOK_HTML)
    check("risk table", rt.size == 2 && rt[0][0] == "SLIGHT" && rt[1][3] == "Dallas, TX...") { rt.toString() }
    val pre = Html.pres(OUTLOOK_HTML)
    check("pre text", pre.size == 1 && pre[0].contains("&") && !pre[0].contains("<a") && pre[0].contains("CLICK TO GET")) { pre.toString() }
    val flowed = TextFmt.reflow(pre[0])
    println("---- reflowed\n$flowed\n----")
    check("reflow joins wrapped lines", flowed.contains("large hail and damaging winds are expected this evening across parts of northeast Oklahoma & southeast Kansas."))
    check("reflow joins headline", flowed.contains("ACROSS PARTS OF NORTHEAST OKLAHOMA"))
    check("reflow keeps short lines", flowed.contains("SPC AC 181952\n\nDay 1 Convective Outlook\nNWS Storm Prediction Center Norman OK"))
    check("reflow keeps headers", flowed.contains("...SUMMARY...\nScattered"))
    val ll = TextFmt.reflow("   LAT...LON   35100015 36039915 36689802 37169693 37329567 37099469\n               36109512 35279615 35100015\n\n   MOST PROBABLE PEAK TORNADO INTENSITY...UP TO 95 MPH")
    check("reflow keeps coordinate lists", ll.lines().size >= 3 && ll.lines()[1].trim().startsWith("36109512")) { ll }

    // ---- storm reports
    val reps = Spc.parseReports(CSV)
    check("reports parsed", reps.size == 5 && reps.count { it.kind == 'T' } == 1 && reps.count { it.kind == 'W' } == 2 && reps.count { it.kind == 'H' } == 2) { reps.toString() }
    check("report comment keeps commas", reps[0].comments == "Tornado crossed I-35, damaging homes. (OUN)") { reps[0].comments }
    check("report titles", reps[0].title == "Tornado (EF2)" && reps[1].title == "Wind damage" && reps[2].title == "Wind 80 mph" && reps[3].title == "Hail 1.75\"") {
        reps.map { it.title }.toString() }
    check("significant", reps[0].significant && reps[2].significant && !reps[3].significant && reps[4].significant)
    val day = Time.convectiveDayStart(Time.parseIso("2026-11-19T03:00:00Z"))
    check("convective day", day == Time.parseIso("2026-11-18T12:00:00Z"))
    check("report time after midnight", Time.reportTime("0130", day) == Time.parseIso("2026-11-19T01:30:00Z"))
    check("report time evening", Time.reportTime("2215", day) == Time.parseIso("2026-11-18T22:15:00Z"))

    // ---- MDs
    val mds = Spc.parseMds(MD_JSON)
    check("md parse", mds.size == 1 && mds[0].number == 2145 && mds[0].watchChance == 80 && mds[0].contains(36.0, -96.0) && !mds[0].contains(40.0, -96.0))
    check("md times", mds[0].issueMs == Time.parseIso("2026-11-18T21:00:00+00:00") && mds[0].issueMs > 0)

    // ---- watches
    val wmap = LinkedHashMap<Int, Spc.Watch>()
    Spc.parseNwsWatches(NWS_JSON, wmap)
    val w612 = wmap[612]
    check("watch grouping", wmap.size == 2 && w612 != null && w612.type == "TO" && w612.counties == 4 && w612.states == sortedSetOf("KS", "OK")) {
        wmap.values.map { "${it.number} ${it.type} ${it.counties} ${it.states}" }.toString() }
    check("watch names", w612!!.name == "Tornado Watch 612" && wmap[613]!!.name == "Severe Thunderstorm Watch 613")
    check("watch expiry", w612.expiresMs == Time.parseIso("2026-11-19T04:00:00Z")) { Time.zulu(w612.expiresMs) }

    // ---- point risk
    val areas = Spc.parseOutlookGeo(OUTLOOK_GEO)
    val r = Spc.riskAt(1, areas, 36.0, -96.0)
    check("risk category", r.category == "SLGT") { r.category.toString() }
    check("risk probs", r.probLine() == "Tornado 2% · Hail 15% (significant)") { r.probLine() }
    val r2 = Spc.riskAt(1, areas, 34.0, -99.0)
    check("risk marginal", r2.category == "MRGL" && r2.probLine() == "Hail 5%") { r2.probLine() }
    check("risk none", Spc.riskAt(1, areas, 45.0, -80.0).category == null)
    check("highest", Spc.highestCategory(areas) == "SLGT")
    check("geo rings", Geo.ringsContain(areas[0].rings, 36.0, -96.0))
    check("geo urls", Spc.outlookGeoUrls(Time.parseIso("2026-11-18T21:00:00Z"), 1).first().endsWith("valid=2026-11-18&cycle=20"))

    // ---- misc
    check("entities", Html.decode("a &amp; b &#39;c&#x27; &nbsp;") == "a & b 'c'  ")
    check("version compare", Releases.isNewer("1.0.1", "1.0.0") && !Releases.isNewer("1.0.0", "1.0.0"))
    val watchIdx = "<a href=\"ww0612.html\">Tornado Watch 612</a> <a href=\"ww0613.html\">Severe Thunderstorm Watch #613</a>"
    check("watch index numbers", Html.matches(watchIdx, Regex("""ww(\d{4})\.html""")) == listOf("0612", "0613"))


    // ---- NHC
    val storms = Nhc.parseStorms(STORMS)
    check("storms parsed + Atlantic first", storms.map { it.id } == listOf("al182026", "al192026", "ep212026")) { storms.map { it.id }.toString() }
    val sara = storms[0]
    check("hurricane category", sara.category == 4 && sara.kind == "Major Hurricane" && sara.title == "Major Hurricane Sara" && sara.badge == "CAT 4") {
        "${sara.category} ${sara.kind} ${sara.title} ${sara.badge}" }
    check("mph from kt", sara.windMph == 130 && Nhc.mph(45) == 50 && Nhc.mph(30) == 35) { "${sara.windMph}" }
    check("lat/lon from text", sara.lat == 18.0 && sara.lon == -80.5) { "${sara.lat} ${sara.lon}" }
    check("https forced", sara.publicUrl == "https://www.nhc.noaa.gov/text/refresh/MIATCPAT3+shtml/1.shtml")
    check("string movement dir", sara.movementDir == 5 && sara.stats() == "130 mph · 945 mb · moving N") { sara.stats() }
    check("graphics dir", sara.graphicsDir == "https://www.nhc.noaa.gov/storm_graphics/AT03" && storms[2].graphicsDir.endsWith("/EP01"))
    check("cone url", Nhc.stormImages(sara)[0].urls[0] == "https://www.nhc.noaa.gov/storm_graphics/AT03/AL182026_5day_cone_with_line_and_wind.png")
    check("td title", storms[1].title == "Tropical Depression Nineteen" && storms[1].badge == "TD") { storms[1].title }
    check("ts", storms[2].title == "Tropical Storm Raymond" && storms[2].basin == "Eastern Pacific" && storms[2].advisoryNum == "005")
    val sum = Nhc.summary(TCP)
    check("advisory summary", sum.size == 5 && sum[2] == ("Max winds" to "130 MPH · 215 KM/H") && sum[1].second.startsWith("150 MI")) { sum.toString() }
    check("distance", Nhc.fromYou(sara, 25.76, -80.19) == "540 mi S of you") { Nhc.fromYou(sara, 25.76, -80.19).toString() }
    check("compass", Nhc.compass(359.0) == "N" && Nhc.compass(135.0) == "SE" && Nhc.compass(250.0) == "WSW")
    check("outlook image", Nhc.outlookImage(Nhc.BASINS[1], 7).urls[0] == "https://www.nhc.noaa.gov/xgtwo/two_pac_7d0.png")


    // ---- Day 4-8 move and stale text
    val d48 = Spc.day48Images("<img src=\"day4prob.png\"><img src=\"day4prob_2130.png\">")
    check("day4-8 new location", d48[0].urls.first() == "https://www.spc.noaa.gov/products/outlook/day4prob.png" &&
        d48[4].urls.first() == "https://www.spc.noaa.gov/products/outlook/day8prob.png") { d48[0].urls.toString() }
    check("day4-8 page", Spc.DAY48_PAGE == "https://www.spc.noaa.gov/products/outlook/day48otlk.html")
    val nowS = Time.parseIso("2026-12-11T06:08:00Z")
    val old48 = "ACUS48 KWNS 020953\nSPC AC 020953\nDay 4-8 Convective Outlook\nValid 051200Z - 101200Z\n"
    check("expired text detected", Spc.validUntil(old48, nowS) == Time.parseIso("2026-12-10T12:00:00Z")) { Time.zulu(Spc.validUntil(old48, nowS)) }
    check("current text kept", Spc.freshest("Valid 141200Z - 191200Z", "NONE", nowS) == "Valid 141200Z - 191200Z")

    // ---- WPC
    val nowW = Time.parseIso("2026-12-01T00:30:00Z")
    check("mpd day/time across month end", Wpc.dayTime(1, "0502", nowW) == Time.parseIso("2026-12-01T05:02:00Z") &&
        Wpc.dayTime(30, "2302", nowW) == Time.parseIso("2026-11-30T23:02:00Z"))
    val mpds = Wpc.parseMpdList(MPD_HTML, nowW)
    check("mpd list drops expired", mpds.size == 1 && mpds[0].number == 741 && mpds[0].likely) { mpds.map { it.number }.toString() }
    check("mpd concerning + link", mpds[0].concerning == "Heavy rainfall...Flash flooding likely" &&
        mpds[0].link == "https://www.wpc.ncep.noaa.gov/metwatch/metwatch_mpd_multi.php?md=741&yr=2026") { "${mpds[0].concerning} ${mpds[0].link}" }
    check("no mpds", Wpc.parseMpdList("<p>No MPDs are currently in effect.</p><p>MPD #0012 Issued: 30/1700 UTC Until: 30/2200 UTC Concerning: x</p>", nowW).isEmpty())
    val ero = Wpc.parseEroGeo(ERO_GEO)
    check("ero geo parse", ero.map { it.cat } == listOf("MRGL", "SLGT"))
    check("ero at point", Wpc.highest(ero.filter { it.contains(34.5, -87.0) }.map { it.cat }) == "SLGT" &&
        Wpc.highest(ero.filter { it.contains(38.0, -95.0) }.map { it.cat }) == "MRGL" && ero.none { it.contains(45.0, -70.0) })
    check("ero iem point ignores stale", Wpc.parseIemPoint(IEM_ERO, Time.parseIso("2026-11-30T20:00:00Z")) == "SLGT")
    check("ero cat names", Wpc.eroCat("Moderate (At Least 40%)") == "MDT" && Wpc.eroCat("HIGH") == "HIGH" && Wpc.eroCat("Elevated") == null)
    check("ero label", Wpc.eroLabel("SLGT") == "Slight risk (2 of 4)")
    val eroHtml = "<img src=\"94ewbg.gif\"><a href=\"/exper/eromap/geojson/Day1_Latest.geojson\">Day1</a><a href=\"/exper/eromap/geojson/Day3_Latest.geojson\">Day3</a>"
    check("ero image from page", Wpc.eroImage(1, eroHtml).urls.first() == "https://www.wpc.ncep.noaa.gov/qpf/94ewbg.gif")
    val links = Wpc.eroGeoLinks(eroHtml)
    check("ero geojson links", links[1] == "https://www.wpc.ncep.noaa.gov/exper/eromap/geojson/Day1_Latest.geojson" && links[3] != null && links[2] == null) { links.toString() }

    println(if (failures == 0) "ALL OK" else "$failures FAILED")
    if (failures > 0) exitProcess(1)
}
