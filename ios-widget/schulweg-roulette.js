// Schulweg-Roulette — Scriptable widget (iOS)
// Runs against the live server; to use your own, put its URL into the widget's "Parameter" field.

const API_URL = (args.widgetParameter || "https://schulweg-roulette.onrender.com").trim().replace(/\/+$/, "");

const C = {
  bg: new Color("#141619"),
  card: new Color("#1E2228"),
  red: new Color("#E2001A"),
  amber: new Color("#F2A900"),
  text: new Color("#ECEEF1"),
  muted: new Color("#8A929C"),
};
const HOME_STOPS = [4605, 146]; // U6 Michelbeuern, 40/41 Martinstraße: the stops you walk to
const UBAHN = { U1: "#E3000F", U2: "#A862A4", U3: "#EF7C00", U4: "#00963F", U5: "#008F95", U6: "#9D6830" };

const fm = FileManager.local();
const cachePath = fm.joinPath(fm.documentsDirectory(), "schulweg-roulette-cache.json");

async function fetchSummary() {
  const req = new Request(API_URL + "/api/summary");
  req.timeoutInterval = 20; // free-tier hosts can take a while to wake up
  const data = await req.loadJSON();
  if (!req.response || req.response.statusCode !== 200 || !data.recommendedRoute) {
    throw new Error("HTTP " + (req.response ? req.response.statusCode : "?"));
  }
  fm.writeString(cachePath, JSON.stringify({ savedAt: Date.now(), data }));
  return { data, savedAt: Date.now(), offline: false };
}

function readCache() {
  if (!fm.fileExists(cachePath)) return null;
  try {
    const c = JSON.parse(fm.readString(cachePath));
    return { data: c.data, savedAt: c.savedAt, offline: true };
  } catch (e) {
    return null;
  }
}

function lineColor(line) {
  if (UBAHN[line]) return new Color(UBAHN[line]);
  if (/^N/.test(line)) return new Color("#2B3A67");
  if (/^\d+[AB]$/.test(line)) return new Color("#1D5AA6");
  return new Color("#C4001A");
}

function hhmm(ts) {
  const d = new Date(ts);
  return String(d.getHours()).padStart(2, "0") + ":" + String(d.getMinutes()).padStart(2, "0");
}

function addText(stack, str, font, color, opts = {}) {
  const t = stack.addText(str);
  t.font = font;
  t.textColor = color;
  t.lineLimit = 1;
  if (opts.scale) t.minimumScaleFactor = opts.scale;
  return t;
}

function header(w, right, rightColor) {
  const row = w.addStack();
  row.centerAlignContent();
  const bar = row.addStack();
  bar.backgroundColor = C.red;
  bar.size = new Size(3, 11);
  row.addSpacer(5);
  const title = config.widgetFamily === "small" ? "SCHULWEG" : "SCHULWEG-ROULETTE"; // full name is too wide next to the clock
  addText(row, title, Font.boldSystemFont(10), C.muted);
  row.addSpacer();
  addText(row, right, Font.mediumMonospacedSystemFont(10), rightColor);
}

function departureRow(w, d, minutesPassed) {
  const left = Math.max(0, d.countdown - minutesPassed);
  const row = w.addStack();
  row.centerAlignContent();

  const badge = row.addStack();
  badge.backgroundColor = lineColor(d.line);
  badge.cornerRadius = 3;
  badge.size = new Size(30, 16);
  badge.centerAlignContent();
  addText(badge, d.line, Font.boldSystemFont(11), Color.white(), { scale: 0.7 });

  row.addSpacer(6);
  addText(row, d.towards, Font.mediumSystemFont(12), C.text, { scale: 0.8 });
  row.addSpacer();

  if (d.delayMinutes > 0) {
    addText(row, "+" + d.delayMinutes + "m", Font.semiboldMonospacedSystemFont(11), d.delayMinutes >= 3 ? C.red : C.amber);
    row.addSpacer(6);
  }
  addText(row, left === 0 ? "now" : left + "'", Font.boldMonospacedSystemFont(13), left === 0 ? C.red : C.text);
}

function build(result) {
  const family = config.widgetFamily || "medium";
  const small = family === "small";
  const w = new ListWidget();
  w.backgroundColor = C.bg;
  w.setPadding(12, 14, 12, 14);
  w.url = API_URL;
  w.refreshAfterDate = new Date(Date.now() + 5 * 60 * 1000);

  if (!result) {
    header(w, "offline", C.red);
    w.addSpacer();
    addText(w, "Server not reachable", Font.semiboldSystemFont(14), C.text);
    w.addSpacer(4);
    const hint = w.addText("Free hosts sleep when idle; it should be back on the next refresh.");
    hint.font = Font.systemFont(11);
    hint.textColor = C.muted;
    w.addSpacer();
    w.refreshAfterDate = new Date(Date.now() + 60 * 1000);
    return w;
  }

  const { data, savedAt, offline } = result;
  const minutesPassed = Math.floor((Date.now() - savedAt) / 60000);
  const r = data.recommendedRoute;
  if (offline) header(w, "offline · " + hhmm(savedAt), C.red);
  else if (!data.liveDataAvailable) header(w, "WL feed down", C.amber);
  else header(w, hhmm(savedAt), C.muted);
  w.addSpacer(6);

  // Top: recommended route + both totals
  const best = r.directU6Minutes != null && (r.via4041Minutes == null || r.directU6Minutes <= r.via4041Minutes) ? "A" : "B";
  addText(w, r.recommended.replace(/\s*\(~\d+ min\)$/, ""), Font.boldSystemFont(small ? 13 : 15), C.text, { scale: 0.7 });
  const sub = w.addStack();
  const fmt = v => (v == null ? "–" : v + "'");
  addText(sub, "U6 " + fmt(r.directU6Minutes), Font.mediumMonospacedSystemFont(11), best === "A" ? C.red : C.muted);
  sub.addSpacer(8);
  addText(sub, "40/41 " + fmt(r.via4041Minutes), Font.mediumMonospacedSystemFont(11), best === "B" ? C.red : C.muted);
  if (!small && r.leaveInMinutes != null && !offline) {
    sub.addSpacer();
    addText(sub, (r.leaveInMinutes <= 0 ? "leave now" : "leave in " + r.leaveInMinutes + "'") + (r.arrivalTime ? " · " + r.arrivalTime : ""),
      Font.mediumMonospacedSystemFont(11), C.text);
  }

  // Middle: next departures (dropping ones that left while we were offline)
  w.addSpacer(8);
  const upcoming = data.departures
    .filter(d => HOME_STOPS.includes(d.stopId) && d.countdown - minutesPassed >= 0)
    .slice(0, small ? 2 : 3);
  if (upcoming.length === 0) {
    addText(w, "No departures in the next 25 min", Font.systemFont(12), C.muted);
  }
  upcoming.forEach((d, i) => {
    if (i > 0) w.addSpacer(4);
    departureRow(w, d, minutesPassed);
  });

  // Bottom: worst line this week
  w.addSpacer();
  addText(w, "Worst this week: " + data.worstLineOfWeek, Font.mediumSystemFont(10), C.muted, { scale: 0.8 });
  return w;
}

let result;
try {
  result = await fetchSummary();
} catch (e) {
  console.log("Fetch failed, using cache: " + e);
  result = readCache();
}

const widget = build(result);
if (config.runsInWidget) {
  Script.setWidget(widget);
} else {
  await widget.presentMedium();
}
Script.complete();
