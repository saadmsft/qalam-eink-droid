/* QALAM E-Ink Studio — Core Shared Engines (Astronomy, Prayer, Hijri, RSS/OPDS,
 * Daily Brief Balancer, Offline Executive Brief, Root-Weave, and 1-Bit Mermaid SVG).
 */

window.QalamEngines = (function () {
  "use strict";

  // ---------- 1. Hijri & Gregorian Formatting ----------

  function formatGregorian(date = new Date()) {
    return date
      .toLocaleDateString("en-US", { weekday: "short", day: "2-digit", month: "short", year: "numeric" })
      .toUpperCase();
  }

  function formatHijri(date = new Date()) {
    try {
      const fmt = new Intl.DateTimeFormat("en-US-u-ca-islamic-umalqura", {
        day: "2-digit",
        month: "long",
        year: "numeric"
      });
      return fmt.format(date).toUpperCase().replace("AH", "").trim() + " AH";
    } catch (_) {
      return "";
    }
  }

  function formatClock24(date = new Date()) {
    return `${String(date.getHours()).padStart(2, "0")}:${String(date.getMinutes()).padStart(2, "0")}`;
  }

  function relativeAge(ts) {
    if (!ts) return "RECENT";
    const diff = Math.max(0, Date.now() - ts);
    const mins = Math.floor(diff / 60000);
    const hrs = Math.floor(mins / 60);
    const days = Math.floor(hrs / 24);
    if (mins < 5) return "NOW";
    if (mins < 60) return `${mins}M AGO`;
    if (hrs < 24) return `${hrs}H AGO`;
    if (days < 14) return `${days}D AGO`;
    return new Date(ts).toLocaleDateString("en-US", { day: "2-digit", month: "short" }).toUpperCase();
  }

  // ---------- 2. Offline Prayer & Celestial Astrolabe Math ----------

  const METHODS = {
    UMM_AL_QURA: { code: "UMM_AL_QURA", label: "Umm al-Qura", fajr: 18.5, ishaAngle: null, ishaOffset: 90 },
    MWL: { code: "MWL", label: "Muslim World League", fajr: 18.0, ishaAngle: 17.0, ishaOffset: null },
    ISNA: { code: "ISNA", label: "ISNA (North America)", fajr: 15.0, ishaAngle: 15.0, ishaOffset: null },
    EGYPT: { code: "EGYPT", label: "Egyptian Authority", fajr: 19.5, ishaAngle: 17.5, ishaOffset: null },
    KARACHI: { code: "KARACHI", label: "Karachi", fajr: 18.0, ishaAngle: 18.0, ishaOffset: null }
  };

  function inferMethod(cc, lat, lon) {
    const code = (cc || "").toUpperCase();
    if (["SA", "AE", "QA", "KW", "BH", "OM", "YE"].includes(code)) return "UMM_AL_QURA";
    if (["US", "CA", "MX"].includes(code)) return "ISNA";
    if (["EG", "SD", "LY", "DZ", "MA", "TN", "SY", "LB", "JO", "IQ", "PS"].includes(code)) return "EGYPT";
    if (["PK", "IN", "BD", "AF"].includes(code)) return "KARACHI";
    if (lat >= 12 && lat <= 32 && lon >= 34 && lon <= 60) return "UMM_AL_QURA";
    if (lat >= 24 && lat <= 60 && lon >= -140 && lon <= -52) return "ISNA";
    return "MWL";
  }

  const d2r = (d) => (d * Math.PI) / 180;
  const r2d = (r) => (r * 180) / Math.PI;
  const fixAngle = (a) => ((a % 360) + 360) % 360;
  const fixHour = (h) => ((h % 24) + 24) % 24;

  function julianDate(y, m, d) {
    if (m <= 2) { y -= 1; m += 12; }
    const a = Math.floor(y / 100);
    const b = 2 - a + Math.floor(a / 4);
    return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + b - 1524.5;
  }

  function sunPosition(jd) {
    const d = jd - 2451545.0;
    const g = fixAngle(357.529 + 0.98560028 * d);
    const q = fixAngle(280.459 + 0.98564736 * d);
    const l = fixAngle(q + 1.915 * Math.sin(d2r(g)) + 0.020 * Math.sin(d2r(2 * g)));
    const e = 23.439 - 0.00000036 * d;
    const ra = r2d(Math.atan2(Math.cos(d2r(e)) * Math.sin(d2r(l)), Math.cos(d2r(l)))) / 15.0;
    const eqTime = q / 15.0 - fixHour(ra);
    const decl = r2d(Math.asin(Math.sin(d2r(e)) * Math.sin(d2r(l))));
    return { decl, eqTime };
  }

  function hourAngle(angle, lat, decl) {
    const num = -Math.sin(d2r(angle)) - Math.sin(d2r(lat)) * Math.sin(d2r(decl));
    const den = Math.cos(d2r(lat)) * Math.cos(d2r(decl));
    return r2d(Math.acos(Math.max(-0.999, Math.min(0.999, num / den)))) / 15.0;
  }

  function calculatePrayers(lat, lon, methodCode = "UMM_AL_QURA", date = new Date()) {
    const m = METHODS[methodCode] || METHODS.UMM_AL_QURA;
    const tzHours = -date.getTimezoneOffset() / 60;
    const jd = julianDate(date.getFullYear(), date.getMonth() + 1, date.getDate()) - lon / 360;
    const { decl, eqTime } = sunPosition(jd + 0.5);
    const dhuhr = fixHour(12 + tzHours - lon / 15 - eqTime);
    const sunrise = fixHour(dhuhr - hourAngle(0.833, lat, decl));
    const sunset = fixHour(dhuhr + hourAngle(0.833, lat, decl));
    const fajr = fixHour(dhuhr - hourAngle(m.fajr, lat, decl));
    const asrAngle = -r2d(Math.atan(1 / (1 + Math.tan(d2r(Math.abs(lat - decl))))));
    const asr = fixHour(dhuhr + hourAngle(asrAngle, lat, decl));
    const isha = m.ishaOffset ? fixHour(sunset + m.ishaOffset / 60) : fixHour(dhuhr + hourAngle(m.ishaAngle || 17, lat, decl));

    const entries = [
      { name: "FAJR", hours: fajr },
      { name: "SUNRISE", hours: sunrise },
      { name: "DHUHR", hours: dhuhr },
      { name: "ASR", hours: asr },
      { name: "MAGHRIB", hours: sunset },
      { name: "ISHA", hours: isha }
    ];

    const nowH = date.getHours() + date.getMinutes() / 60;
    let idx = entries.findIndex((e) => e.hours > nowH);
    let nextName, nextH, prevH;
    if (idx === -1) {
      nextName = "FAJR";
      prevH = isha;
      nextH = fajr + 24;
    } else if (idx === 0) {
      nextName = "FAJR";
      prevH = isha - 24;
      nextH = fajr;
    } else {
      nextName = entries[idx].name;
      prevH = entries[idx - 1].hours;
      nextH = entries[idx].hours;
    }
    const remMin = Math.max(0, Math.round((nextH - nowH) * 60));
    const countdown = remMin >= 60 ? `${Math.floor(remMin / 60)}H ${String(remMin % 60).padStart(2, "0")}M` : `${remMin}M`;
    const progress = Math.max(0, Math.min(1, (nowH - prevH) / Math.max(0.1, nextH - prevH)));

    // Live solar altitude
    const jdNow = julianDate(date.getFullYear(), date.getMonth() + 1, date.getDate()) + (nowH - tzHours) / 24;
    const spNow = sunPosition(jdNow);
    const ha = (nowH + spNow.eqTime + lon / 15 - tzHours - 12) * 15;
    const sinAlt = Math.sin(d2r(lat)) * Math.sin(d2r(spNow.decl)) + Math.cos(d2r(lat)) * Math.cos(d2r(spNow.decl)) * Math.cos(d2r(ha));
    const altitudeDeg = r2d(Math.asin(Math.max(-1, Math.min(1, sinAlt))));

    // Moon phase
    const synodic = 29.53058867;
    const daysSince = (date.getTime() - 947182440000) / 86400000;
    const age = ((daysSince % synodic) + synodic) % synodic;
    const illum = Math.round((1 - Math.cos((2 * Math.PI * age) / synodic)) * 50);
    const moonName = age < 1.8 ? "NEW MOON" : age < 5.5 ? "WAXING CRESCENT" : age < 9.2 ? "FIRST QUARTER"
      : age < 13 ? "WAXING GIBBOUS" : age < 16.6 ? "FULL MOON" : age < 20.3 ? "WANING GIBBOUS"
      : age < 24 ? "LAST QUARTER" : "WANING CRESCENT";

    // Qibla
    const dLam = d2r(39.826206 - lon);
    const qibla = (r2d(Math.atan2(Math.sin(dLam), Math.cos(d2r(lat)) * Math.tan(d2r(21.422487)) - Math.sin(d2r(lat)) * Math.cos(dLam))) + 360) % 360;

    return {
      method: m,
      entries,
      next: { name: nextName, time: formatHours(nextH % 24), countdown, progress },
      solar: { altitudeDeg, isDaylight: nowH >= sunrise && nowH <= sunset, nowH },
      moon: { age, illum, phaseName: moonName },
      qibla
    };
  }

  function formatHours(h) {
    const n = fixHour(h + 0.5 / 60);
    const hh = Math.floor(n);
    const mm = Math.floor((n - hh) * 60);
    return `${String(hh).padStart(2, "0")}:${String(mm).padStart(2, "0")}`;
  }

  function renderAstrolabeSvg(astro) {
    const W = 680, H = 185, horY = 132, leftX = 34, rightX = 646, span = rightX - leftX, amp = 96;
    let pathD = "";
    for (let i = 0; i <= 72; i++) {
      const t = i / 72;
      const x = leftX + span * t;
      const phase = ((t - 0.18) / 0.64) * Math.PI;
      const y = horY - Math.sin(phase) * amp;
      pathD += (i === 0 ? "M" : "L") + `${x.toFixed(1)},${y.toFixed(1)} `;
    }

    const startWin = astro.entries[0].hours - 0.8;
    const endWin = astro.entries[5].hours + 0.8;
    const winSpan = Math.max(12, endWin - startWin);
    const sunrise = astro.entries[1].hours;
    const sunset = astro.entries[4].hours;

    const ptFor = (hr) => {
      const t = Math.max(0.02, Math.min(0.98, (hr - startWin) / winSpan));
      const x = leftX + span * t;
      const p = ((hr - sunrise) / Math.max(4, sunset - sunrise)) * Math.PI;
      const y = Math.max(14, Math.min(H - 14, horY - Math.sin(p) * amp));
      return { x, y };
    };

    const markers = astro.entries.map((e) => {
      const p = ptFor(e.hours);
      return `<circle cx="${p.x.toFixed(1)}" cy="${p.y.toFixed(1)}" r="4.8" fill="var(--paper)" stroke="var(--ink)" stroke-width="2"/>
        <text x="${p.x.toFixed(1)}" y="${(p.y > horY - 12 ? p.y + 15 : p.y - 10).toFixed(1)}" text-anchor="middle" fill="var(--muted)" font-family="monospace" font-size="9">${e.name.slice(0, 4)}</text>`;
    }).join("");

    const livePt = ptFor(astro.solar.nowH);
    return `
      <svg viewBox="0 0 ${W} ${H}" width="100%" style="display:block;">
        <line x1="${W / 2}" y1="6" x2="${W / 2}" y2="${H - 6}" stroke="var(--border-soft)" stroke-width="1" stroke-dasharray="5 5"/>
        <line x1="${leftX}" y1="${horY}" x2="${rightX}" y2="${horY}" stroke="var(--ink)" stroke-width="2"/>
        <path d="${pathD}" fill="none" stroke="var(--ink)" stroke-width="2.6"/>
        ${markers}
        <circle cx="${livePt.x.toFixed(1)}" cy="${livePt.y.toFixed(1)}" r="14" fill="none" stroke="var(--ink)" stroke-width="1.4"/>
        <circle cx="${livePt.x.toFixed(1)}" cy="${livePt.y.toFixed(1)}" r="8.5" fill="var(--ink)"/>
        <circle cx="${livePt.x.toFixed(1)}" cy="${livePt.y.toFixed(1)}" r="3.2" fill="var(--paper)"/>
      </svg>`;
  }

  // ---------- 3. RSS / Atom & OPDS Parsers + Balanced Daily Brief Engine ----------

  function stripHtml(html, maxLen = 0) {
    if (!html) return "";
    const doc = new DOMParser().parseFromString(html, "text/html");
    doc.querySelectorAll("script, style, nav, footer").forEach((e) => e.remove());
    let text = (doc.body.textContent || "").replace(/\s+/g, " ").trim();
    text = text.replace(/The post .* appeared first on .*$/i, "").trim();
    if (maxLen > 0 && text.length > maxLen) return text.slice(0, maxLen - 1).trimEnd() + "…";
    return text;
  }

  function parseRssOrAtom(xmlStr, feed) {
    const doc = new DOMParser().parseFromString(xmlStr, "application/xml");
    const atomEntries = Array.from(doc.querySelectorAll("feed > entry"));
    const items = atomEntries.length > 0 ? atomEntries : Array.from(doc.querySelectorAll("item"));
    const now = Date.now();

    return items.slice(0, 14).map((el, idx) => {
      const title = stripHtml(el.querySelector("title")?.textContent || "");
      if (!title) return null;

      let link = "";
      const linkEl = el.querySelector("link[rel='alternate'], link[href], link");
      if (linkEl) link = (linkEl.getAttribute("href") || linkEl.textContent || "").trim();

      const rawDate = el.querySelector("pubDate, published, updated, date")?.textContent || "";
      const parsedDate = Date.parse(rawDate);
      const publishedAt = isNaN(parsedDate) ? now - idx * 3600000 : parsedDate;

      const contentEl = el.getElementsByTagNameNS("*", "encoded")[0] || el.querySelector("content") || el.querySelector("description, summary");
      const rawHtml = contentEl ? contentEl.textContent || "" : "";
      const bodyText = stripHtml(rawHtml);
      const summary = stripHtml(rawHtml, 230);
      const readTime = Math.max(1, Math.round(bodyText.split(/\s+/).length / 210));

      return {
        id: `${feed.id}_${idx}_${title.slice(0, 20).replace(/\W+/g, "")}`,
        feedId: feed.id,
        feedName: feed.name,
        domain: feed.domain,
        title,
        link: link || feed.website,
        publishedAt,
        summary,
        bodyText: bodyText || summary,
        readTimeMin: readTime,
        highVolume: !!feed.highVolume
      };
    }).filter(Boolean);
  }

  function curateBalancedBrief(articles, targetCount = 14) {
    const quotas = { MS_AZURE: 3, AI_RESEARCH: 3, ARCHITECTURE: 3, ISLAM: 3, SUFISM: 2 };
    const now = Date.now();
    const keywords = ["foundry", "agent", "mcp", "azure", "architecture", "ibn arabi", "rumi", "ghazali", "sufi", "quran", "tafsir", "ihsan"];

    const scored = articles.map((a) => {
      const ageH = Math.max(0, (now - a.publishedAt) / 3600000);
      let s = ageH < 24 ? 45 : ageH < 72 ? 32 : ageH < 168 ? 20 : 8;
      if (a.highVolume) s -= 10;
      const hay = `${a.title} ${a.summary}`.toLowerCase();
      for (const kw of keywords) if (hay.includes(kw)) s += 6;
      return { ...a, score: s };
    }).sort((a, b) => b.score - a.score);

    const picked = [];
    const seenIds = new Set();
    const perFeed = {};
    const buckets = { MS_AZURE: [], AI_RESEARCH: [], ARCHITECTURE: [], ISLAM: [], SUFISM: [], BOOKS: [] };

    const canTake = (a) => {
      if (seenIds.has(a.id)) return false;
      const cap = a.highVolume ? 1 : 2;
      if ((perFeed[a.feedId] || 0) >= cap) return false;
      return true;
    };
    const take = (a) => {
      picked.push(a);
      seenIds.add(a.id);
      perFeed[a.feedId] = (perFeed[a.feedId] || 0) + 1;
      (buckets[a.domain] || buckets.AI_RESEARCH).push(a);
    };

    for (const [dom, q] of Object.entries(quotas)) {
      let c = 0;
      for (const a of scored) {
        if (c >= q || picked.length >= targetCount) break;
        if (a.domain === dom && canTake(a)) { take(a); c++; }
      }
    }
    for (const a of scored) {
      if (picked.length >= targetCount) break;
      if (canTake(a)) take(a);
    }

    // Interleave cleanly
    const interleaved = [];
    const cycle = ["MS_AZURE", "ISLAM", "AI_RESEARCH", "SUFISM", "ARCHITECTURE", "BOOKS"];
    let moved = true;
    while (moved && interleaved.length < picked.length) {
      moved = false;
      for (const p of cycle) {
        if (buckets[p] && buckets[p].length > 0) {
          interleaved.push(buckets[p].shift());
          moved = true;
        }
      }
    }
    return interleaved;
  }

  function executiveSummary(title, bodyText) {
    const clean = (bodyText || "").replace(/\s+/g, " ").trim();
    const words = clean ? clean.split(/\s+/).length : 0;
    const sentences = (bodyText || "")
      .split(/(?<=[.!?؟])\s+|\n{2,}/)
      .map((s) => s.replace(/\s+/g, " ").trim())
      .filter((s) => s.length >= 50 && s.length <= 260 && !/^(\#|•|```|http)/i.test(s) && !/appeared first on/i.test(s));
    const keyPoints = sentences.slice(0, 3);
    const concepts = ["Foundry", "Azure", "Agent", "MCP", "RAG", "LLM", "Kubernetes", "Ibn Arabi", "Rumi", "Ghazali", "Sufi", "Quran", "Tafsir", "Ihsan"]
      .filter((c) => `${title} ${clean}`.toLowerCase().includes(c.toLowerCase()))
      .slice(0, 5);
    return { keyPoints, concepts, words, readMin: Math.max(1, Math.round(words / 210)) };
  }

  // ---------- 4. Arabic Root-Weave Normalizer ----------

  function normalizeArabic(raw) {
    return (raw || "")
      .replace(/[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]/g, "")
      .replace(/[أإآٱ]/g, "ا")
      .replace(/ى/g, "ي")
      .replace(/ة/g, "ه")
      .replace(/[^\u0621-\u064A]/g, "");
  }

  function lookupArabicRoot(word, roots, allRootsBundle) {
    const norm = normalizeArabic(word);
    if (norm.length < 2) return null;

    // 1. O(1) lookup against ALL 1,904 Quranic roots & 14,625 inflected surface forms!
    const bundle = allRootsBundle || window.QALAM_ALL_ROOTS;
    if (bundle && bundle.roots && bundle.wordIndex) {
      const resolveIdx = (key) => {
        const idx = bundle.wordIndex[key];
        return typeof idx === "number" ? bundle.roots[idx] : null;
      };
      let hit = resolveIdx(norm);
      if (!hit) {
        const prefs = ["وال", "بال", "فال", "كال", "لل", "ال"];
        for (const p of prefs) {
          if (norm.startsWith(p) && norm.length > p.length + 1) {
            hit = resolveIdx(norm.slice(p.length));
            if (hit) break;
          }
        }
      }
      if (!hit && "وفبلك".includes(norm[0]) && norm.length > 3) {
        hit = resolveIdx(norm.slice(1));
      }
      if (!hit) hit = resolveIdx("ال" + norm);
      if (hit) {
        return {
          rootArabic: hit.r,
          rootTranslit: hit.t,
          occurrences: hit.c,
          coreMeaning: hit.en || `Qur'anic Arabic Root (${hit.t})`,
          urduMeaning: hit.ur || "",
          derivatives: hit.d || [],
          contemplativeNuance: hit.n || "",
          crossRefs: hit.refs || []
        };
      }
    }

    const cands = [norm];
    for (const pref of ["وال", "بال", "فال", "لل", "ال"]) {
      if (norm.startsWith(pref) && norm.length > pref.length + 2) cands.push(norm.slice(pref.length));
    }
    if ("وفبلك".includes(norm[0]) && norm.length > 3) cands.push(norm.slice(1));

    for (const r of roots || []) {
      for (const stem of r.matchStems || []) {
        const ns = normalizeArabic(stem);
        if (cands.some((c) => c === ns || (ns.length >= 3 && c.includes(ns)))) return r;
      }
    }
    return null;
  }

  // ---------- 5. Native 1-Bit Warm-Ink SVG Mermaid Renderer ----------

  function extractMermaidBlocks(md) {
    const blocks = [];
    const rx = /```mermaid\s*([\s\S]*?)```/gi;
    let m;
    while ((m = rx.exec(md || "")) !== null) {
      if (m[1].trim()) blocks.push(m[1].trim());
    }
    return blocks;
  }

  function renderMermaidSvg(code) {
    const lines = code.split("\n").map((l) => l.trim()).filter((l) => l && !l.startsWith("%%"));
    const header = (lines[0] || "").toLowerCase();
    const esc = (s) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");

    if (header.startsWith("sequencediagram")) {
      const actors = [];
      const msgs = [];
      const rx = /^([A-Za-z0-9_ .-]+?)(-->>|->>|-->|->)([A-Za-z0-9_ .-]+?):(.*)$/;
      for (const line of lines.slice(1)) {
        const m = line.match(rx);
        if (!m) continue;
        const from = m[1].trim(), arrow = m[2], to = m[3].trim(), label = m[4].trim();
        if (!actors.includes(from)) actors.push(from);
        if (!actors.includes(to)) actors.push(to);
        msgs.push({ from, to, label, dashed: arrow.includes("--") });
      }
      const W = 680, H = 90 + msgs.length * 46;
      const colW = W / Math.max(1, actors.length);
      const ax = {};
      const actorSvg = actors.map((a, i) => {
        const cx = colW * i + colW / 2;
        ax[a] = cx;
        return `<rect x="${cx - 58}" y="10" width="116" height="30" fill="var(--paper)" stroke="var(--ink)" stroke-width="2"/>
          <text x="${cx}" y="29" text-anchor="middle" fill="var(--ink)" font-family="monospace" font-size="11" font-weight="bold">${esc(a.slice(0, 14))}</text>
          <line x1="${cx}" y1="40" x2="${cx}" y2="${H - 10}" stroke="var(--border-soft)" stroke-width="1.5" stroke-dasharray="5 5"/>`;
      }).join("");

      const msgSvg = msgs.map((m, idx) => {
        const x1 = ax[m.from] || 60, x2 = ax[m.to] || 200, y = 74 + idx * 44;
        const dir = x2 >= x1 ? 1 : -1;
        return `<line x1="${x1}" y1="${y}" x2="${x2}" y2="${y}" stroke="var(--ink)" stroke-width="2" ${m.dashed ? 'stroke-dasharray="6 5"' : ""}/>
          <polygon points="${x2},${y} ${x2 - dir * 10},${y - 5} ${x2 - dir * 10},${y + 5}" fill="var(--ink)"/>
          <text x="${(x1 + x2) / 2}" y="${y - 7}" text-anchor="middle" fill="var(--ink)" font-family="monospace" font-size="10.5">${esc(m.label.slice(0, 34))}</text>`;
      }).join("");

      return `<svg viewBox="0 0 ${W} ${H}" width="100%" style="display:block;border:1.5px solid var(--border);background:var(--paper);">${actorSvg}${msgSvg}</svg>`;
    }

    // Flowchart
    const nodeMap = new Map();
    const edges = [];
    const edgeRx = /^(.+?)(?:-->|---|==>)(?:\|([^|]+)\|)?\s*(.+)$/;
    const parseTok = (raw) => {
      const t = raw.trim().replace(/;$/, "");
      const idx = t.search(/[\[\(\{]/);
      if (idx > 0) {
        const id = t.slice(0, idx).trim();
        const label = t.slice(idx).replace(/^[\[\(\{"]+|[\]\)\}"]+$/g, "").trim();
        nodeMap.set(id, label || id);
        return id;
      }
      const id = t.replace(/[^A-Za-z0-9_-]/g, "") || t;
      if (!nodeMap.has(id)) nodeMap.set(id, id);
      return id;
    };

    for (const line of lines.slice(1)) {
      const m = line.match(edgeRx);
      if (!m) continue;
      edges.push({ from: parseTok(m[1]), label: (m[2] || "").trim(), to: parseTok(m[3]) });
    }
    const nodes = Array.from(nodeMap.entries());
    const cols = nodes.length <= 3 ? 1 : 2;
    const rows = Math.ceil(nodes.length / cols);
    const W = 680, boxW = cols === 1 ? 340 : 250, boxH = 48, gapY = 44;
    const H = Math.max(160, 26 + rows * (boxH + gapY));
    const centers = {};
    const rects = {};
    nodes.forEach(([id, label], i) => {
      const c = i % cols, r = Math.floor(i / cols);
      const x = cols === 1 ? (W - boxW) / 2 : (c === 0 ? 46 : W - 46 - boxW);
      const y = 18 + r * (boxH + gapY);
      centers[id] = { x: x + boxW / 2, y: y + boxH / 2 };
      rects[id] = { x, y, label };
    });

    const edgeSvg = edges.map((e) => {
      const a = centers[e.from], b = centers[e.to];
      if (!a || !b) return "";
      const mx = a.x + (b.x - a.x) * 0.56, my = a.y + (b.y - a.y) * 0.56;
      const ang = Math.atan2(b.y - a.y, b.x - a.x);
      const p1 = `${(mx - 10 * Math.cos(ang - 0.45)).toFixed(1)},${(my - 10 * Math.sin(ang - 0.45)).toFixed(1)}`;
      const p2 = `${(mx - 10 * Math.cos(ang + 0.45)).toFixed(1)},${(my - 10 * Math.sin(ang + 0.45)).toFixed(1)}`;
      const lbl = e.label ? `<text x="${mx.toFixed(1)}" y="${(my - 7).toFixed(1)}" text-anchor="middle" fill="var(--muted)" font-family="monospace" font-size="9.5">${esc(e.label.slice(0, 22))}</text>` : "";
      return `<line x1="${a.x}" y1="${a.y}" x2="${b.x}" y2="${b.y}" stroke="var(--ink)" stroke-width="2"/>
        <polygon points="${mx.toFixed(1)},${my.toFixed(1)} ${p1} ${p2}" fill="var(--ink)"/>${lbl}`;
    }).join("");

    const nodeSvg = nodes.map(([id]) => {
      const r = rects[id];
      return `<rect x="${r.x}" y="${r.y}" width="${boxW}" height="${boxH}" fill="var(--paper)" stroke="var(--ink)" stroke-width="2.2"/>
        <text x="${r.x + boxW / 2}" y="${r.y + boxH / 2 + 4}" text-anchor="middle" fill="var(--ink)" font-family="monospace" font-size="11.5" font-weight="bold">${esc(r.label.slice(0, 30))}</text>`;
    }).join("");

    return `<svg viewBox="0 0 ${W} ${H}" width="100%" style="display:block;border:1.5px solid var(--border);background:var(--paper);">${edgeSvg}${nodeSvg}</svg>`;
  }

  // ---------- 6. OPDS 1.0 / 2.0 Parser ----------

  function parseOpds(payload, baseUrl) {
    const abs = (href) => {
      try { return new URL((href || "").replace(/&amp;/g, "&"), baseUrl).toString(); }
      catch (_) { return href || ""; }
    };
    const trimmed = (payload || "").trim();
    if (trimmed.startsWith("{")) {
      const root = JSON.parse(trimmed);
      const entries = [];
      (root.navigation || []).forEach((n) => entries.push({ title: n.title, authors: "", summary: "Section", navUrl: abs(n.href), acq: [] }));
      const addPubs = (arr) => (arr || []).forEach((p) => {
        const m = p.metadata || {};
        const authors = Array.isArray(m.author) ? m.author.map((a) => a.name || a).join(", ") : (m.author?.name || m.author || "");
        const acq = (p.links || []).filter((l) => /acquisition|epub|pdf/i.test(`${l.rel} ${l.type}`) && !/html|opds\+json/i.test(l.type || ""))
          .map((l) => ({ href: abs(l.href), label: /pdf/i.test(`${l.type} ${l.href}`) ? "PDF" : "EPUB" }));
        entries.push({ title: m.title || "Untitled", authors, summary: stripHtml(m.description || "", 180), navUrl: "", acq });
      });
      addPubs(root.publications);
      (root.groups || []).forEach((g) => addPubs(g.publications));
      return { title: root.metadata?.title || "OPDS 2.0 Catalog", entries };
    }

    const doc = new DOMParser().parseFromString(trimmed, "application/xml");
    const title = doc.querySelector("feed > title")?.textContent?.trim() || "OPDS Catalog";
    const entries = Array.from(doc.querySelectorAll("feed > entry")).map((e) => {
      const t = stripHtml(e.querySelector("title")?.textContent || "Untitled");
      const authors = Array.from(e.querySelectorAll("author > name")).map((n) => n.textContent.trim()).join(", ");
      const summary = stripHtml(e.querySelector("summary, content")?.textContent || "", 180);
      const acq = [];
      let navUrl = "";
      e.querySelectorAll("link").forEach((l) => {
        const rel = (l.getAttribute("rel") || "").toLowerCase();
        const type = (l.getAttribute("type") || "").toLowerCase();
        const href = abs(l.getAttribute("href") || "");
        if (!href) return;
        if ((rel.includes("acquisition") || type.includes("epub") || type.includes("pdf")) && !type.includes("atom") && !type.includes("html")) {
          acq.push({ href, label: type.includes("pdf") ? "PDF" : "EPUB" });
        } else if (!navUrl && (rel === "subsection" || type.includes("opds-catalog") || type.includes("atom+xml")) && !["self", "up", "start"].includes(rel)) {
          navUrl = href;
        }
      });
      return { title: t, authors, summary, navUrl, acq };
    });
    return { title, entries };
  }

  return {
    METHODS,
    formatGregorian,
    formatHijri,
    formatClock24,
    relativeAge,
    inferMethod,
    calculatePrayers,
    formatHours,
    renderAstrolabeSvg,
    stripHtml,
    parseRssOrAtom,
    curateBalancedBrief,
    executiveSummary,
    normalizeArabic,
    lookupArabicRoot,
    extractMermaidBlocks,
    renderMermaidSvg,
    parseOpds
  };
})();
