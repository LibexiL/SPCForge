# Changelog

## 1.5.0

SPCForge is now called **SPC Helper**. Your settings carry over.

- **New name and icon.** The bars are SPC's own risk colours, from thunderstorms at the top down to High.
- **New look:** black and bone, so the risk, watch and warning colours on the maps stand out. Those colours haven't changed.
- **Clearer about what it is:** the app and README now say that SPC Helper is unofficial and not affiliated with NOAA.

## 1.4.1

Fixes outlooks that stopped updating.

- **Days 4–8 outlook:** SPC moved it on December 1, 2026 (NWS Service Change Notice 26-95) and froze the old copy at
  the Dec 2 issuance, so the app kept showing that one. It now reads the new location (`products/outlook/day48otlk.html`
  and `day4prob.png` … `day8prob.png`), including SPC's new afternoon (2130Z) update.
- **Maps refresh by themselves:** downloaded graphics now expire after 5 minutes instead of staying until you tapped ↻.
  This affected every map that keeps the same file name when it's updated (Days 4–8, mesoanalysis, storm reports, WPC
  and NHC outlooks).
- **Out-of-date discussion text is caught:** if a page serves an outlook discussion whose valid period has ended, the
  app fetches the latest copy from the IEM archive instead.

## 1.4.0

4-in-1 outlook maps.

- **Grid view for outlooks:** tap **4-in-1** on the Outlooks tab (or More → Settings → Outlook maps) to see categorical,
  tornado, wind and hail together in a 2×2 grid. Day 3 shows its two maps side by side and Days 4–8 all five. Tap
  **Single** to go back; the app remembers your choice.
- **View them together:** opens all the maps as one full-screen picture you can zoom; tap a map in it to open that one.
- **One by one:** tap any map, then swipe left or right (or tap the labels) to move through them. This full-screen
  viewer also works in single-map mode.

## 1.3.0

Weather Prediction Center added.

- **New WPC tab:**
  - **Flood risk:** the Excessive Rainfall Outlook for Days 1–5 (Marginal / Slight / Moderate / High), your location's
    flood risk, active Mesoscale Precipitation Discussions (WPC's flash-flood discussions) and the excessive rainfall discussion.
  - **Rain totals:** Day 1, 2 and 3 and 5- and 7-day forecast rainfall.
  - **Winter:** heavy snow and freezing rain probabilities and the heavy snow & icing discussion.
  - **Days 3–7:** WPC's hazards outlook and the extended forecast discussion.
  - **Forecast maps:** national forecast charts for 3 days, the current surface analysis and the short range discussion.
  - **Heat:** forecast heat index.
- **Home** shows today's flood risk at your location next to the severe risk, lists active flood MPDs, and puts a banner
  at the top when one covers you.
- **Watches tab:** a third choice, Flood MPDs.

## 1.2.0

National Hurricane Center added.

- **New Tropics tab:** every active storm NHC and CPHC are advising on (Atlantic, eastern and central Pacific), with its
  category, winds, pressure, movement and how far it is from you.
- **Storm pages:** the forecast cone, key messages, current wind field, wind-arrival times, wind-speed probabilities,
  peak storm surge and rainfall graphics (whichever NHC issues for that storm), the advisory summary, and the public advisory,
  forecast discussion, forecast advisory and wind-probability text.
- **Tropical weather outlooks** for each basin: the 7-day and 2-day graphics, the outlook text and the Tropical Weather Discussion.
- **Home** lists active storms and puts a banner at the top when one is within 600 miles of you.
- Choice chips in the middle of a page no longer scroll you back to the top.

## 1.1.0

Smoother motion throughout the app.

- **Tabs and screens slide and cross-fade:** opening a watch, MD or page slides in from the right, Back slides it away,
  and switching tabs eases toward the side of the tab you picked.
- **Bottom bar:** a highlight glides to the selected tab, its icon pops in and the colours fade across.
- **Content eases in** as it arrives from SPC (cards and list rows fade up with a slight stagger), and the page grows
  smoothly instead of jumping when maps and lists load.
- **Choice chips** (Day 1/2/3, Tornado/Wind/Hail, Today/Yesterday…) blend the highlight from the old choice to the new one,
  and scrolling chip rows keep their position.
- Maps fade in when they finish downloading; cards, rows and buttons press in slightly when tapped.
- Full-screen maps zoom open and closed, and double-tap zoom is animated.
- Storm-report totals count up; the refresh button spins; the title and back button fade between screens.
- Turning off animations in Android's settings (Developer options or Accessibility → Remove animations) turns these off too.

## 1.0.0

First release.

- **Home:** your outlook risk for today, Day 2 and Day 3 (with tornado / wind / hail probabilities), alerts when a watch or
  mesoscale discussion covers you, the Day 1 map, active watches and MDs, today's storm-report counts, Days 2–3 at a glance.
- **Outlooks:** Day 1, 2 and 3 categorical and probability maps, the risk-area tables, and the forecast discussion; Days 4–8.
- **Watches & mesoscale discussions:** every active one, with its graphic, text and (for watches) the probability table and PDS flag.
- **Storm reports:** today and yesterday, map plus a filterable list (tornado / wind / hail / significant); tap a report for a map.
- **More:** fire weather outlooks (Day 1, 2, 3–8), thunderstorm outlooks, SPC mesoanalysis (10 sectors, 30 parameters).
- Product text reformatted for phones, or shown exactly as issued; pinch-zoom on every graphic.
- Checks GitHub for new versions about once a day and installs them for you.
