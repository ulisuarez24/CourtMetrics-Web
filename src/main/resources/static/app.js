// Drawing only. Every number, label, ranking and color comes from the Java API
// (/api/live/matchup, built by MatchupService). This file just puts it on screen.
const $ = (id) => document.getElementById(id);
const esc = (v) => String(v ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
const REFRESH_MS = 5 * 60 * 1000;

const state = { a: "LAL", b: "PHI", window: 10, metric: "pointsFor", sortCol: 2, dir: -1, filter: "all", data: null };
let charts = [];

const light = () => document.documentElement.dataset.theme === "light";
const cssVar = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();

// ---------- controls ----------
async function setupPickers() {
  const teams = await (await fetch("/api/live/teams")).json();
  const hash = location.hash.slice(1).toUpperCase().split("-");
  if (hash.length === 2 && hash[0] !== hash[1] && hash.every((c) => teams.some((t) => t.code === c))) [state.a, state.b] = hash;
  [["team-a", "a", "b"], ["team-b", "b", "a"]].forEach(([id, key, other]) => {
    const sel = $(id);
    sel.innerHTML = teams.map((t) => `<option value="${t.code}">${esc(t.name)}</option>`).join("");
    sel.value = state[key];
    sel.addEventListener("change", () => {
      if (sel.value === state[other]) { sel.value = state[key]; return; }
      state[key] = sel.value;
      history.replaceState(null, "", `#${state.a}-${state.b}`);
      load();
    });
  });
}

try { if (localStorage.getItem("cm-theme") === "light") document.documentElement.dataset.theme = "light"; } catch (_) { /* storage blocked */ }
const syncThemeButton = () => { $("theme").textContent = light() ? "Dark mode" : "Light mode"; $("theme").setAttribute("aria-pressed", String(light())); };
syncThemeButton();
$("theme").addEventListener("click", () => {
  document.documentElement.dataset.theme = light() ? "dark" : "light";
  try { localStorage.setItem("cm-theme", light() ? "light" : "dark"); } catch (_) { /* storage blocked */ }
  syncThemeButton();
  load(); // Java picks readable team colors for the new background
});

const segment = (selector, onPick) => document.querySelectorAll(`${selector} button`).forEach((btn) => btn.addEventListener("click", () => {
  document.querySelectorAll(`${selector} button`).forEach((b) => b.setAttribute("aria-pressed", String(b === btn)));
  onPick(btn);
}));
segment(".section-head .seg", (btn) => { state.window = Number(btn.dataset.window); load(); });
segment("#metric", (btn) => { state.metric = btn.dataset.metric; drawTrend(); });
$("refresh").addEventListener("click", load);

document.querySelectorAll("th").forEach((th, col) => {
  const go = () => {
    // column 0 is the player name; the rest map to cells[col - 1]
    state.dir = state.sortCol === col ? -state.dir : (col === 0 ? 1 : -1);
    state.sortCol = col;
    document.querySelectorAll("th").forEach((h) => h.removeAttribute("aria-sort"));
    th.setAttribute("aria-sort", state.dir === 1 ? "ascending" : "descending");
    drawTable();
  };
  th.addEventListener("click", go);
  th.addEventListener("keydown", (e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); go(); } });
});

// ---------- data ----------
async function load() {
  setStatus("", "Loading live data…");
  const query = new URLSearchParams({ a: state.a, b: state.b, window: state.window, theme: light() ? "light" : "dark" });
  try {
    const res = await fetch(`/api/live/matchup?${query}`);
    const body = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(body.detail || body.message || `Server returned ${res.status}`);
    if (body.teams[0].code !== state.a || body.teams[1].code !== state.b) return; // teams changed mid-request
    state.data = body;
    $("notice").hidden = true;
    draw();
  } catch (err) {
    setStatus("down", "Data unavailable");
    $("notice").hidden = false;
    $("notice").textContent = `Could not load team data: ${err.message}`;
  }
}

function setStatus(kind, text) {
  $("status").className = "status " + kind;
  $("status").innerHTML = `<i></i>${esc(text)}`;
}
const when = (iso) => new Date(iso).toLocaleString([], { month: "short", day: "numeric", hour: "numeric", minute: "2-digit" });

// ---------- draw ----------
function draw() {
  const d = state.data;
  const root = document.documentElement.style;
  d.teams.forEach((t, i) => {
    const k = "ab"[i], c = t.colors;
    root.setProperty(`--${k}`, c.mark); root.setProperty(`--${k}-text`, c.text);
    root.setProperty(`--${k}-primary`, c.primary); root.setProperty(`--${k}-secondary`, c.secondary);
    $("sw-" + k).innerHTML = `<i style="background:${c.primary}"></i><i style="background:${c.secondary}"></i>`;
  });
  if (d.source === "live") setStatus("live", `Live · updated ${when(d.updatedAt)}`);
  else setStatus("saved", `Saved copy from ${when(d.updatedAt)} · live feed unreachable`);
  $("footer-time").textContent = `${d.season} regular season · data as of ${when(d.updatedAt)}`;

  Chart.defaults.color = cssVar("--muted");
  Chart.defaults.borderColor = cssVar("--line");
  Chart.defaults.font.family = "'Fira Sans', system-ui, sans-serif";
  Chart.defaults.animation = matchMedia("(prefers-reduced-motion: reduce)").matches ? false : { duration: 400 };
  charts.forEach((c) => c && c.destroy());
  charts = [];

  drawHero(); drawKpis(); drawTrend(); drawDonuts(); drawRadar(); drawLeaders(); drawChips(); drawTable();
}

function drawHero() {
  state.data.teams.forEach((t, i) => {
    $("side-" + "ab"[i]).innerHTML = `
      <div class="team-line">
        ${t.logo ? `<img class="logo" src="${esc(t.logo)}" alt="" loading="lazy">` : ""}
        <div><div class="code">${esc(t.code)}</div><div class="tname">${esc(t.name)}</div></div>
      </div>
      <div class="record">${esc(t.record || "0-0")} <small>· ${esc(t.standing)} · STREAK ${esc(t.streak)}</small></div>
      <div class="form" aria-label="Last ${t.form.length} results">${t.form.map((g) =>
        `<span class="${g.win ? "w" : "l"}" title="${esc(g.label)}">${g.win ? "W" : "L"}</span>`).join("")}</div>`;
  });
}

function drawKpis() {
  $("kpis").innerHTML = state.data.kpis.map((k) => `<div class="kpi"><div class="kpi-label">${esc(k.label)}</div>
    <div class="kpi-row"><span class="kpi-value a">${esc(k.a)}</span><span class="kpi-value b">${esc(k.b)}</span></div>
    <div class="tug" aria-hidden="true"><i style="width:${k.share}%;background:var(--a)"></i><i style="width:${100 - k.share}%;background:var(--b)"></i></div>
    <div class="lead">${esc(k.leader)}</div></div>`).join("");
}

function drawTrend() {
  const { trend, teams, gamesWindow } = state.data;
  $("trend-sub").textContent = `${gamesWindow} · hover a point for the date and opponent`;
  const old = charts.find((c) => c.canvas.id === "trend");
  if (old) { old.destroy(); charts = charts.filter((c) => c !== old); }
  const many = trend.labels.length > 30;
  charts.push(new Chart($("trend"), {
    type: "line",
    data: {
      labels: trend.labels,
      datasets: trend.series.map((s, i) => ({
        label: s.code, data: s[state.metric], borderColor: teams[i].colors.mark, backgroundColor: teams[i].colors.mark,
        borderDash: i ? [6, 4] : [], pointStyle: i ? "rectRot" : "circle", pointRadius: many ? 2 : 4, pointHoverRadius: 7, tension: 0.3
      }))
    },
    options: {
      maintainAspectRatio: false, interaction: { mode: "index", intersect: false },
      plugins: { legend: { labels: { usePointStyle: true } },
        tooltip: { callbacks: { label: (c) => " " + (trend.series[c.datasetIndex].tooltips[c.dataIndex] || "") } } },
      scales: { x: { grid: { display: false } } }
    }
  }));
}

function drawDonuts() {
  const alphas = ["FF", "D9", "B3", "8C", "70", "59", "33"];
  state.data.donuts.forEach((d, i) => {
    const t = state.data.teams[i];
    $("dt-" + "ab"[i]).innerHTML = `<b style="color:${t.colors.text}">${esc(d.code)}</b> · top scorer ${esc(d.topScorer)}`;
    charts.push(new Chart($("donut-" + "ab"[i]), {
      type: "doughnut",
      data: { labels: d.labels, datasets: [{ data: d.percents, backgroundColor: d.labels.map((_, j) => t.colors.mark + alphas[j]), borderColor: cssVar("--card"), borderWidth: 2 }] },
      options: { maintainAspectRatio: false, cutout: "62%", plugins: { legend: { display: false }, tooltip: { callbacks: { label: (c) => ` ${c.label}: ${c.raw}% of points` } } } }
    }));
  });
}

function drawRadar() {
  const { players, teams, radarAxes } = state.data;
  const pickers = [$("pick-a"), $("pick-b")];
  const roster = (i) => players.filter((p) => p.team === i);
  pickers.forEach((el, i) => {
    const keep = el.dataset.team === teams[i].code ? el.value : "";
    el.dataset.team = teams[i].code;
    el.innerHTML = roster(i).map((p) => `<option>${esc(p.name)}</option>`).join("");
    el.setAttribute("aria-label", `${teams[i].name} player`);
    if (keep && roster(i).some((p) => p.name === keep)) el.value = keep;
  });
  const dataset = (i) => {
    const p = roster(i).find((x) => x.name === pickers[i].value);
    const mark = teams[i].colors.mark;
    return p ? { label: p.name, data: p.radar, text: p.radarText, borderColor: mark, backgroundColor: mark + "40", borderDash: i ? [6, 4] : [], pointStyle: i ? "rectRot" : "circle" } : { label: "–", data: [] };
  };
  const chart = new Chart($("radar"), {
    type: "radar",
    data: { labels: radarAxes, datasets: [dataset(0), dataset(1)] },
    options: {
      maintainAspectRatio: false,
      scales: { r: { min: 0, max: 100, ticks: { display: false }, grid: { color: cssVar("--line") }, angleLines: { color: cssVar("--line") }, pointLabels: { font: { size: 12, weight: 600 } } } },
      plugins: { legend: { labels: { usePointStyle: true } }, tooltip: { callbacks: { label: (c) => ` ${c.dataset.label}: ${c.dataset.text[c.dataIndex]}` } } }
    }
  });
  pickers.forEach((el, i) => { el.onchange = () => { chart.data.datasets[i] = dataset(i); chart.update(); }; });
  charts.push(chart);
}

function drawLeaders() {
  const { leaders, teams } = state.data;
  const side = (s, i) => `<div class="ldr ${i ? "right" : ""} ${s.wins ? "wins" : ""}" style="--c:${teams[i].colors.text}">
      <span class="who">${esc(s.name)}</span><span class="val">${esc(s.value)}</span></div>`;
  $("leaders").innerHTML = leaders.map((r) => `<div class="leader"><span class="cat">${esc(r.stat)}</span>${side(r.a, 0)}${side(r.b, 1)}</div>`).join("");
}

function drawChips() {
  const t = state.data.teams;
  const opts = [["all", "Both"], ["0", t[0].code], ["1", t[1].code]];
  $("chips").innerHTML = opts.map(([v, l]) => `<button type="button" class="chip" data-team="${v}" aria-pressed="${state.filter === v}">${esc(l)}</button>`).join("");
  $("chips").querySelectorAll(".chip").forEach((c) => c.addEventListener("click", () => {
    state.filter = c.dataset.team;
    $("chips").querySelectorAll(".chip").forEach((x) => x.setAttribute("aria-pressed", String(x === c)));
    drawTable();
  }));
}

function drawTable() {
  const { players, teams } = state.data;
  const { sortCol, dir } = state;
  const key = (p) => (sortCol === 0 ? p.name : p.cells[sortCol - 1].sort);
  const list = players.filter((p) => state.filter === "all" || String(p.team) === state.filter)
    .sort((x, y) => (key(x) > key(y) ? 1 : key(x) < key(y) ? -1 : 0) * dir);
  $("rows").innerHTML = list.length ? list.map((p) => `<tr>
      <td><div class="pcell">${p.headshot ? `<img src="${esc(p.headshot)}" alt="" loading="lazy" style="border-color:${teams[p.team].colors.mark}" onerror="this.style.visibility='hidden'">` : ""}
        <span>${esc(p.name)} <small>${esc(p.code)} · ${esc(p.position)}</small></span></div></td>
      ${p.cells.map((c) => `<td style="${c.background ? `background:${c.background};` : ""}${c.ink ? `color:${c.ink}` : ""}">${esc(c.text)}</td>`).join("")}</tr>`).join("")
    : `<tr><td colspan="11" class="empty">No player stats yet.</td></tr>`;
}

setupPickers().then(load).catch((err) => { setStatus("down", "Data unavailable"); $("notice").hidden = false; $("notice").textContent = err.message; });
setInterval(() => { if (!document.hidden) load(); }, REFRESH_MS);
