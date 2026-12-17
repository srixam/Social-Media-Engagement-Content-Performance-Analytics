let ALL_POSTS = [];
let REPORTS = {};

const VIEW_TITLES = {
  overview: "Executive Overview & KPIs",
  platforms: "Platform & Content Format Performance",
  audience: "Posting Timing & Audience Segments",
  stats: "Statistical Hypothesis Tests & Forecasting",
  modeling: "Predictive Modelling & Engagement Estimator",
  gallery: "Generated Java Charts Gallery",
  explorer: "Interactive Post Data Explorer",
};

const PALETTE = ["#2D69A5", "#27AE60", "#E67E22", "#8E44AD", "#E74C3C", "#16A085"];

async function bootstrap() {
  setupNavigation();
  setupLightbox();

  const [postsResp, reportsResp] = await Promise.all([
    fetch("/api/data"),
    fetch("/api/reports"),
  ]);
  ALL_POSTS = await postsResp.json();
  REPORTS = await reportsResp.json();

  initFilters();
  initPredictorForm();
  renderStaticTables();
  renderGallery(REPORTS.charts || []);
  updateDashboard();
}

function setupNavigation() {
  const buttons = document.querySelectorAll(".nav-btn");
  buttons.forEach((btn) => {
    btn.addEventListener("click", () => {
      buttons.forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      const view = btn.dataset.view;
      document.querySelectorAll(".view").forEach((v) => v.classList.remove("active"));
      document.getElementById(`view-${view}`).classList.add("active");
      document.getElementById("viewTitle").textContent = VIEW_TITLES[view] || "Analytics";
      updateDashboard();
    });
  });
}

function initFilters() {
  const platforms = [...new Set(ALL_POSTS.map((r) => r.platform))].sort();
  const types = [...new Set(ALL_POSTS.map((r) => r.postType))].sort();
  const sentiments = [...new Set(ALL_POSTS.map((r) => r.sentiment))].sort();
  const tiers = ["Low", "Medium", "High", "Very High"];

  fillSelect("fPlatform", platforms);
  fillSelect("fType", types);
  fillSelect("fSentiment", sentiments);
  fillSelect("fTier", tiers);

  ["fPlatform", "fType", "fSentiment", "fTier"].forEach((id) => {
    document.getElementById(id).addEventListener("change", updateDashboard);
  });
  document.getElementById("searchBox").addEventListener("input", updateDashboard);
  document.getElementById("btnResetFilters").addEventListener("click", () => {
    ["fPlatform", "fType", "fSentiment", "fTier"].forEach((id) => {
      document.getElementById(id).value = "ALL";
    });
    document.getElementById("searchBox").value = "";
    updateDashboard();
  });
}

function fillSelect(id, values, includeAll = true) {
  const sel = document.getElementById(id);
  if (!includeAll) sel.innerHTML = "";
  values.forEach((v) => {
    const opt = document.createElement("option");
    opt.value = v;
    opt.textContent = v;
    sel.appendChild(opt);
  });
}

function getFilteredPosts() {
  const fp = document.getElementById("fPlatform").value;
  const ft = document.getElementById("fType").value;
  const fs = document.getElementById("fSentiment").value;
  const fr = document.getElementById("fTier").value;

  return ALL_POSTS.filter(
    (r) =>
      (fp === "ALL" || r.platform === fp) &&
      (ft === "ALL" || r.postType === ft) &&
      (fs === "ALL" || r.sentiment === fs) &&
      (fr === "ALL" || r.tier === fr)
  );
}

function updateDashboard() {
  const rows = getFilteredPosts();
  const n = rows.length;
  const totalEng = rows.reduce((s, r) => s + r.eng, 0);
  const avgEng = n ? totalEng / n : 0;
  const avgRate = n ? rows.reduce((s, r) => s + r.rate, 0) / n : 0;
  const avgReach = n ? rows.reduce((s, r) => s + r.reach, 0) / n : 0;
  const avgImp = n ? rows.reduce((s, r) => s + r.imp, 0) / n : 0;
  const sortedEng = rows.map((r) => r.eng).sort((a, b) => a - b);
  const median = n ? sortedEng[Math.floor(n / 2)] : 0;

  document.getElementById("kPosts").textContent = n.toLocaleString();
  document.getElementById("kShare").textContent =
    ALL_POSTS.length ? `${((n / ALL_POSTS.length) * 100).toFixed(1)}% of dataset` : "-";
  document.getElementById("kTotal").textContent = Math.round(totalEng).toLocaleString();
  document.getElementById("kAvg").textContent = avgEng.toFixed(2);
  document.getElementById("kMed").textContent = `Median: ${median.toFixed(1)}`;
  document.getElementById("kRate").textContent = `${avgRate.toFixed(2)}%`;
  document.getElementById("kReach").textContent = Math.round(avgReach).toLocaleString();
  document.getElementById("kImp").textContent = `Avg Impressions: ${Math.round(avgImp).toLocaleString()}`;

  // Charts
  drawBarChart("cOverviewPlatform", groupAverage(rows, "platform"));
  drawBarChart("cOverviewType", groupAverage(rows, "postType"));
  drawLineChart("cOverviewMonthly", groupMonthlySum(rows), false);

  const avgLikes = n ? rows.reduce((s, r) => s + r.likes, 0) / n : 0;
  const avgComments = n ? rows.reduce((s, r) => s + r.comments, 0) / n : 0;
  const avgShares = n ? rows.reduce((s, r) => s + r.shares, 0) / n : 0;
  drawBarChart("cComponents", [
    ["Likes", avgLikes],
    ["Comments", avgComments],
    ["Shares", avgShares],
  ]);
  drawBarChart("cSentiment", groupAverage(rows, "sentiment"));

  drawLineChart("cHour", groupAverageNumeric(rows, "hour"), true);

  const dayNames = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
  const dayData = dayNames.map((lbl, idx) => {
    const grp = rows.filter((r) => r.weekday === idx);
    const val = grp.length ? grp.reduce((s, r) => s + r.eng, 0) / grp.length : 0;
    return [lbl, val];
  });
  drawBarChart("cWeekday", dayData);

  const ageOrder = ["Under 18", "18-25", "26-35", "36-45", "46-55", "Above 55"];
  const ageData = ageOrder
    .map((ag) => {
      const grp = rows.filter((r) => r.ageGroup === ag);
      return grp.length ? [ag, grp.reduce((s, r) => s + r.eng, 0) / grp.length] : null;
    })
    .filter(Boolean);
  drawBarChart("cAgeGroup", ageData);
  drawBarChart("cGender", groupAverage(rows, "gender"));

  renderExplorerTable(rows);
}

function renderStaticTables() {
  renderTable("tModels", REPORTS.models);
  renderTable("tStats", REPORTS.stats);
  renderTable("tCI", REPORTS.ci);
  renderTable("tDecisionSupport", REPORTS.decisionSupport);
  renderTable("tForecastComp", REPORTS.forecastComparison);
  renderTable("tForecastRows", REPORTS.forecast);
  renderTable("tLimitations", REPORTS.limitations);

  // Insights cards
  const container = document.getElementById("insightsList");
  const insights = REPORTS.insights || [];
  container.innerHTML = insights
    .slice(1)
    .map(
      (r) => `
      <div class="insight-item">
        <strong>${escapeHtml(r[0])}</strong>
        <p>${escapeHtml(r[1])}</p>
        <span>${escapeHtml(r[2])}</span>
      </div>`
    )
    .join("");

  // Forecast comparison chart
  const fc = REPORTS.forecast || [];
  if (fc.length > 1) {
    drawMultiLineChart("cForecast", fc.slice(1));
  }
}

function renderTable(id, rows) {
  const el = document.getElementById(id);
  if (!el || !rows || !rows.length) return;
  el.innerHTML =
    "<thead><tr>" +
    rows[0].map((h) => `<th>${escapeHtml(h)}</th>`).join("") +
    "</tr></thead><tbody>" +
    rows
      .slice(1)
      .map((r) => "<tr>" + r.map((c) => `<td>${escapeHtml(c)}</td>`).join("") + "</tr>")
      .join("") +
    "</tbody>";
}

function renderExplorerTable(rows) {
  const q = document.getElementById("searchBox").value.trim().toLowerCase();
  const matched = q
    ? rows.filter(
        (r) =>
          r.platform.toLowerCase().includes(q) ||
          r.postType.toLowerCase().includes(q) ||
          r.sentiment.toLowerCase().includes(q) ||
          r.tier.toLowerCase().includes(q) ||
          r.ym.toLowerCase().includes(q)
      )
    : rows;

  const slice = matched.slice(0, 100);
  const tblRows = [
    ["Month", "Platform", "Post Type", "Likes", "Comments", "Shares", "Total Eng", "Rate (%)", "Sentiment", "Tier"],
    ...slice.map((r) => [
      r.ym,
      r.platform,
      r.postType,
      r.likes,
      r.comments,
      r.shares,
      r.eng,
      r.rate.toFixed(2),
      r.sentiment,
      r.tier,
    ]),
  ];
  renderTable("tExplorer", tblRows);
}

function initPredictorForm() {
  const platforms = [...new Set(ALL_POSTS.map((r) => r.platform))].sort();
  const types = [...new Set(ALL_POSTS.map((r) => r.postType))].sort();
  const genders = [...new Set(ALL_POSTS.map((r) => r.gender))].sort();
  fillSelect("pPlatform", platforms, false);
  fillSelect("pType", types, false);
  fillSelect("pGender", genders, false);

  document.getElementById("predictForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const payload = {
      platform: document.getElementById("pPlatform").value,
      postType: document.getElementById("pType").value,
      postHour: Number(document.getElementById("pHour").value),
      postWeekday: Number(document.getElementById("pWeekday").value),
      audienceAge: Number(document.getElementById("pAge").value),
      audienceGender: document.getElementById("pGender").value,
    };

    const resp = await fetch("/api/predict", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    const res = await resp.json();
    const box = document.getElementById("predictResult");
    box.classList.remove("hidden");
    box.innerHTML = `
      <strong>Estimated Total Engagement:</strong> ${res.predictedEngagement.toFixed(1)} interactions
      (Expected Tier: <strong>${escapeHtml(res.expectedTier)}</strong>)<br/>
      <small>Based on ${res.matchingSamples.toLocaleString()} historical ${escapeHtml(payload.platform)} + ${escapeHtml(payload.postType)} posts (Segment Mean: ${res.segmentMean.toFixed(1)}, Overall Mean: ${res.globalMean.toFixed(1)}).</small>
    `;
  });
}

function renderGallery(charts) {
  const grid = document.getElementById("galleryGrid");
  grid.innerHTML = charts
    .map((c) => {
      const title = c.replace(".png", "").replace(/_/g, " ");
      return `
        <div class="gallery-item" data-src="/charts/${c}" data-title="${escapeHtml(title)}">
          <h4>${escapeHtml(title)}</h4>
          <img src="/charts/${c}" alt="${escapeHtml(title)}" loading="lazy" />
        </div>`;
    })
    .join("");

  grid.querySelectorAll(".gallery-item").forEach((card) => {
    card.addEventListener("click", () => {
      document.getElementById("lightboxTitle").textContent = card.dataset.title;
      document.getElementById("lightboxImg").src = card.dataset.src;
      document.getElementById("lightbox").classList.remove("hidden");
    });
  });
}

function setupLightbox() {
  const lb = document.getElementById("lightbox");
  document.getElementById("closeLightbox").addEventListener("click", () => lb.classList.add("hidden"));
  lb.addEventListener("click", (e) => {
    if (e.target === lb) lb.classList.add("hidden");
  });
}

function groupAverage(rows, key) {
  const map = {};
  rows.forEach((r) => {
    if (!map[r[key]]) map[r[key]] = [0, 0];
    map[r[key]][0] += r.eng;
    map[r[key]][1] += 1;
  });
  return Object.entries(map)
    .map(([k, [sum, cnt]]) => [k, sum / cnt])
    .sort((a, b) => b[1] - a[1]);
}

function groupAverageNumeric(rows, key) {
  const map = {};
  rows.forEach((r) => {
    if (!map[r[key]]) map[r[key]] = [0, 0];
    map[r[key]][0] += r.eng;
    map[r[key]][1] += 1;
  });
  return Object.entries(map)
    .map(([k, [sum, cnt]]) => [Number(k), sum / cnt])
    .sort((a, b) => a[0] - b[0]);
}

function groupMonthlySum(rows) {
  const map = {};
  rows.forEach((r) => {
    if (r.ym) map[r.ym] = (map[r.ym] || 0) + r.eng;
  });
  return Object.entries(map).sort((a, b) => a[0].localeCompare(b[0]));
}

function drawBarChart(canvasId, pairs) {
  const canvas = document.getElementById(canvasId);
  if (!canvas || !canvas.clientWidth) return;
  const ctx = canvas.getContext("2d");
  const w = canvas.clientWidth;
  const h = 270;
  canvas.width = w * 2;
  canvas.height = h * 2;
  ctx.scale(2, 2);
  ctx.clearRect(0, 0, w, h);
  if (!pairs.length) return;

  const padL = 48, padR = 20, padT = 24, padB = 38;
  const pw = w - padL - padR;
  const ph = h - padT - padB;
  const maxVal = Math.max(...pairs.map((p) => p[1])) * 1.15 || 1;

  ctx.strokeStyle = "#e2e8f0";
  ctx.lineWidth = 1;
  for (let i = 0; i <= 4; i++) {
    const y = padT + ph - (ph * i) / 4;
    ctx.beginPath();
    ctx.moveTo(padL, y);
    ctx.lineTo(padL + pw, y);
    ctx.stroke();
    ctx.fillStyle = "#64748b";
    ctx.font = "11px sans-serif";
    ctx.textAlign = "right";
    ctx.fillText(Math.round((maxVal * i) / 4).toLocaleString(), padL - 6, y + 4);
  }

  const slot = pw / pairs.length;
  const bw = Math.min(58, slot * 0.58);
  pairs.forEach(([label, val], idx) => {
    const bh = (val / maxVal) * ph;
    const x = padL + idx * slot + (slot - bw) / 2;
    const y = padT + ph - bh;
    ctx.fillStyle = PALETTE[idx % PALETTE.length];
    ctx.fillRect(x, y, bw, bh);

    ctx.fillStyle = "#192D4B";
    ctx.font = "bold 11px sans-serif";
    ctx.textAlign = "center";
    ctx.fillText(val.toFixed(1), x + bw / 2, y - 5);

    ctx.fillStyle = "#475569";
    ctx.font = "11.5px sans-serif";
    ctx.fillText(String(label).slice(0, 12), x + bw / 2, padT + ph + 18);
  });
}

function drawLineChart(canvasId, pairs, numericX) {
  const canvas = document.getElementById(canvasId);
  if (!canvas || !canvas.clientWidth) return;
  const ctx = canvas.getContext("2d");
  const w = canvas.clientWidth;
  const h = 270;
  canvas.width = w * 2;
  canvas.height = h * 2;
  ctx.scale(2, 2);
  ctx.clearRect(0, 0, w, h);
  if (!pairs.length) return;

  const padL = 58, padR = 20, padT = 22, padB = 38;
  const pw = w - padL - padR;
  const ph = h - padT - padB;
  const vals = pairs.map((p) => p[1]);
  const minV = Math.min(...vals) * 0.95;
  const maxV = Math.max(...vals) * 1.05 || 1;

  ctx.strokeStyle = "#e2e8f0";
  for (let i = 0; i <= 4; i++) {
    const y = padT + ph - (ph * i) / 4;
    ctx.beginPath();
    ctx.moveTo(padL, y);
    ctx.lineTo(padL + pw, y);
    ctx.stroke();
    ctx.fillStyle = "#64748b";
    ctx.font = "11px sans-serif";
    ctx.textAlign = "right";
    const v = minV + ((maxV - minV) * i) / 4;
    ctx.fillText(Math.round(v).toLocaleString(), padL - 6, y + 4);
  }

  ctx.strokeStyle = "#2D69A5";
  ctx.lineWidth = 2.2;
  ctx.beginPath();
  pairs.forEach(([, val], idx) => {
    const x = padL + (idx / Math.max(1, pairs.length - 1)) * pw;
    const y = padT + ph - ((val - minV) / (maxV - minV || 1)) * ph;
    if (idx === 0) ctx.moveTo(x, y);
    else ctx.lineTo(x, y);
  });
  ctx.stroke();

  const step = Math.max(1, Math.floor(pairs.length / 8));
  pairs.forEach(([lbl, val], idx) => {
    const x = padL + (idx / Math.max(1, pairs.length - 1)) * pw;
    const y = padT + ph - ((val - minV) / (maxV - minV || 1)) * ph;
    ctx.fillStyle = "#192D4B";
    ctx.beginPath();
    ctx.arc(x, y, 3, 0, Math.PI * 2);
    ctx.fill();
    if (idx % step === 0 || idx === pairs.length - 1) {
      ctx.fillStyle = "#475569";
      ctx.font = "11px sans-serif";
      ctx.textAlign = "center";
      ctx.fillText(numericX ? `${lbl}h` : String(lbl).slice(0, 7), x, padT + ph + 18);
    }
  });
}

function drawMultiLineChart(canvasId, rows) {
  const canvas = document.getElementById(canvasId);
  if (!canvas || !canvas.clientWidth) return;
  const ctx = canvas.getContext("2d");
  const w = canvas.clientWidth;
  const h = 270;
  canvas.width = w * 2;
  canvas.height = h * 2;
  ctx.scale(2, 2);
  ctx.clearRect(0, 0, w, h);

  const actual = rows.map((r) => Number(r[1]));
  const naive = rows.map((r) => Number(r[2]));
  const seasonal = rows[0].length > 3 ? rows.map((r) => Number(r[3])) : [];
  const all = [...actual, ...naive, ...seasonal];
  const minV = Math.min(...all) * 0.9;
  const maxV = Math.max(...all) * 1.08 || 1;

  const padL = 65, padR = 20, padT = 30, padB = 38;
  const pw = w - padL - padR;
  const ph = h - padT - padB;

  const series = [
    { name: "Actual", data: actual, color: "#2D69A5" },
    { name: "Naive", data: naive, color: "#E67E22" },
  ];
  if (seasonal.length) series.push({ name: "Seasonal Naive", data: seasonal, color: "#27AE60" });

  series.forEach((s, si) => {
    ctx.strokeStyle = s.color;
    ctx.lineWidth = 2.2;
    ctx.beginPath();
    s.data.forEach((val, idx) => {
      const x = padL + (idx / Math.max(1, s.data.length - 1)) * pw;
      const y = padT + ph - ((val - minV) / (maxV - minV || 1)) * ph;
      if (idx === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    });
    ctx.stroke();

    ctx.fillStyle = s.color;
    ctx.fillRect(padL + si * 130, 8, 12, 4);
    ctx.fillStyle = "#192D4B";
    ctx.font = "bold 11px sans-serif";
    ctx.textAlign = "left";
    ctx.fillText(s.name, padL + si * 130 + 16, 14);
  });

  rows.forEach((r, idx) => {
    const x = padL + (idx / Math.max(1, rows.length - 1)) * pw;
    ctx.fillStyle = "#475569";
    ctx.font = "10.5px sans-serif";
    ctx.textAlign = "center";
    ctx.fillText(r[0].slice(0, 7), x, padT + ph + 18);
  });
}

function escapeHtml(s) {
  return String(s ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;");
}

window.addEventListener("resize", () => updateDashboard());
bootstrap();
