/* QALAM E-Ink Studio — Unified Companion Web App & Native macOS App Controller
 * Tabs: TODAY (Daily Brief), ASTROLB (Desk HUD + Ayah/Hadith), BAYAN (Qur'an + Root-Weave),
 * WARAQ (HF Daily Papers + arXiv + 1-Bit Mermaid), KITAB (EPUB/MOBI/PDF/FB2 E-Book Reader),
 * VAULT (Saved, OPDS 1.0/2.0 -> KITAB, 69 Portals & Settings).
 */

(function () {
  "use strict";

  const DATA = window.QALAM_DATA;
  const ENG = window.QalamEngines;
  const EBOOK = window.QalamEbookEngine;

  const isMacNative = () => !!(window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.qalamMac);

  // ---------- Native macOS Swift Bridge (CORS-Free URLSession + ~/Documents/QalamVault) ----------

  const macPending = new Map();
  let macSeq = 1;

  window.__qalamMacCallback = function (id, ok, payload) {
    const entry = macPending.get(id);
    if (!entry) return;
    macPending.delete(id);
    if (ok) entry.resolve(payload);
    else entry.reject(new Error(String(payload || "Native macOS bridge error")));
  };

  function callMacBridge(action, params = {}) {
    return new Promise((resolve, reject) => {
      const id = String(macSeq++);
      macPending.set(id, { resolve, reject });
      window.webkit.messageHandlers.qalamMac.postMessage({ id, action, ...params });
      setTimeout(() => {
        if (macPending.has(id)) {
          macPending.delete(id);
          reject(new Error("Native macOS request timed out"));
        }
      }, 30000);
    });
  }

  async function smartFetchText(url, opts = {}) {
    if (isMacNative()) {
      return await callMacBridge("fetchText", { url, accept: opts.accept || "*/*", headers: opts.headers || {} });
    }
    // Web mode: try direct fetch first, then CORS proxy fallback for RSS/OPDS/HTML
    try {
      const r = await fetch(url, { headers: opts.headers || {} });
      if (r.ok) return await r.text();
    } catch (_) {}

    const proxies = [
      (u) => `https://api.allorigins.win/raw?url=${encodeURIComponent(u)}`,
      (u) => `https://corsproxy.io/?${encodeURIComponent(u)}`
    ];
    for (const mk of proxies) {
      try {
        const r = await fetch(mk(url));
        if (r.ok) {
          const txt = await r.text();
          if (txt && txt.length > 20) return txt;
        }
      } catch (_) {}
    }
    throw new Error("CORS blocked in browser — use QALAM macOS .dmg for unrestricted live feeds");
  }

  async function smartFetchArrayBuffer(url) {
    if (isMacNative()) {
      const b64 = await callMacBridge("fetchBase64", { url });
      const bin = atob(b64);
      const bytes = new Uint8Array(bin.length);
      for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
      return bytes.buffer;
    }
    try {
      const r = await fetch(url);
      if (r.ok) return await r.arrayBuffer();
    } catch (_) {}
    const r2 = await fetch(`https://api.allorigins.win/raw?url=${encodeURIComponent(url)}`);
    if (!r2.ok) throw new Error("Unable to fetch binary file in browser");
    return await r2.arrayBuffer();
  }

  async function saveMarkdownToVault(subFolder, slug, title, tags, sourceUrl, body) {
    const dateKey = new Date().toISOString().slice(0, 10);
    const safeSlug = (slug || title || "note").toLowerCase().replace(/[^a-z0-9\u0600-\u06FF_-]+/g, "-").replace(/^-|-$/g, "").slice(0, 48) || "note";
    const fileName = `${dateKey}_${safeSlug}.md`;
    const md = [
      "---",
      `title: "${(title || "").replace(/"/g, "'")}"`,
      `date: ${dateKey}`,
      `hijri: "${ENG.formatHijri()}"`,
      sourceUrl ? `source: "${sourceUrl}"` : null,
      `tags: [${(tags || []).join(", ")}]`,
      "suite: qalam-eink-droid",
      "---",
      "",
      `# ${title}`,
      "",
      (body || "").trim(),
      ""
    ].filter((x) => x !== null).join("\n");

    if (isMacNative()) {
      const savedPath = await callMacBridge("saveVaultNote", { subFolder, fileName, content: md });
      showBanner(`SAVED TO MAC VAULT: ${savedPath}`);
      return savedPath;
    }
    // Web mode: trigger clean .md file download
    const blob = new Blob([md], { type: "text/markdown;charset=utf-8" });
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = fileName;
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 1500);
    showBanner(`DOWNLOADED MARKDOWN NOTE: ${fileName}`);
    return fileName;
  }

  // ---------- IndexedDB Local Bookshelf for KITAB E-Book Reader ----------

  const KITAB_DB = "qalam_kitab_shelf_v1";

  function openKitabDb() {
    return new Promise((resolve, reject) => {
      const req = indexedDB.open(KITAB_DB, 1);
      req.onupgradeneeded = () => {
        const db = req.result;
        if (!db.objectStoreNames.contains("books")) {
          db.createObjectStore("books", { keyPath: "id" });
        }
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error);
    });
  }

  async function saveBookToShelf(bookRecord) {
    try {
      const db = await openKitabDb();
      return await new Promise((resolve, reject) => {
        const tx = db.transaction("books", "readwrite");
        tx.objectStore("books").put(bookRecord);
        tx.oncomplete = () => resolve();
        tx.onerror = () => reject(tx.error);
      });
    } catch (_) {}
  }

  async function loadBooksFromShelf() {
    try {
      const db = await openKitabDb();
      return await new Promise((resolve, reject) => {
        const tx = db.transaction("books", "readonly");
        const req = tx.objectStore("books").getAll();
        req.onsuccess = () => resolve(req.result || []);
        req.onerror = () => reject(req.error);
      });
    } catch (_) {
      return [];
    }
  }

  async function deleteBookFromShelf(bookId) {
    try {
      const db = await openKitabDb();
      return await new Promise((resolve, reject) => {
        const tx = db.transaction("books", "readwrite");
        tx.objectStore("books").delete(bookId);
        tx.oncomplete = () => resolve();
        tx.onerror = () => reject(tx.error);
      });
    } catch (_) {}
  }

  // ---------- Starter Sample Book for KITAB ----------

  const BUILTIN_SAMPLE_BOOK = {
    id: "kitab_sample_welcome",
    format: "EPUB",
    title: "The Alchemy of Clear Systems & Contemplative Reading",
    author: "QALAM Studio Monograph",
    addedAt: Date.now(),
    chapterIdx: 0,
    pageIdx: 0,
    chapters: [
      {
        title: "I. Why Warm E-Ink Paper Matters",
        content: [
          "## Reading Without Glare",
          "Warm yellowish-amber frontlight reduces harsh blue spectrum fatigue during Fajr study, late-night architecture reviews, and extended primary-source reading. QALAM Studio replicates the matte Carta paper grain and warm amber glow right on your Mac or web browser.",
          "> \"Knowledge without action is madness, and action without knowledge is void.\" — Imam Abu Hamid al-Ghazali",
          "Use your Left/Right arrow keys, J/K, or Spacebar to flip pages like physical Boox Go 7 side buttons. Toggle 2-COL mode on a wide Mac display for an open-book spread, or drag any EPUB, MOBI, PDF, FB2, HTML, Markdown, or TXT book directly onto the KITAB shelf."
        ].join("\n\n")
      },
      {
        title: "II. Supported E-Book Formats",
        content: [
          "## Multi-Format Offline Engine",
          "• EPUB (.epub) — Native ZIP & OPF spine parser with chapter Table of Contents.",
          "• MOBI / PRC / AZW (.mobi, .prc, .azw) — Built-in PalmDB + PalmDOC LZ77 binary decompressor for DRM-free ebooks.",
          "• PDF (.pdf) — Warm amber E-Ink tinted PDF stage with Obsidian Night inversion.",
          "• FB2 (.fb2), HTML, Markdown (.md), Plain Text (.txt) — Clean structured pagination.",
          "• OPDS Integration — Open Project Gutenberg or Open Library inside VAULT and tap [READ IN KITAB] to load any EPUB straight onto your warm E-Ink desk."
        ].join("\n\n")
      }
    ]
  };

  // ---------- Starter Blueprint Spec for WARAQ ----------

  const WARAQ_BLUEPRINT_SPEC = {
    id: "waraq_blueprint",
    origin: "SPEC·MD",
    title: "Enterprise AI Agent Reference Architecture (Offline Blueprint)",
    authors: "QALAM Architecture Blueprint",
    publishedLabel: "OFFLINE SPEC",
    summary: "Reference pattern for Microsoft Foundry hosted agents, MCP tool boundaries, identity isolation, evaluation loops, and native 1-bit Mermaid diagrams.",
    sourceUrl: "https://learn.microsoft.com/en-us/azure/architecture/",
    bodyMarkdown: `## 1. Architectural Context

Modern enterprise AI deployments fail less from raw model capability and more from blurred trust boundaries, unmonitored tool latency, and missing evaluation gates. Separating the reasoning plane from deterministic enterprise data connectors keeps blast radius bounded and audits verifiable.

\`\`\`mermaid
flowchart TD
  User[Boox / Mac Client] -->|Entra ID Token| Gateway[Azure API Gateway]
  Gateway -->|Rate Limit + Safety| Agent[Foundry Hosted Agent]
  Agent -->|MCP Protocol| ToolBus[Curated MCP Tool Registry]
  ToolBus -->|Managed Identity| Search[Azure AI Search RAG]
  ToolBus -->|Scoped RBAC| Data[Enterprise Data Plane]
  Agent -->|Telemetry| Evals[Continuous Eval & Tracing]
\`\`\`

## 2. Execution Sequence

\`\`\`mermaid
sequenceDiagram
  Client->>Gateway: Signed Request
  Gateway->>Agent: Scoped Session Context
  Agent->>MCPTool: Structured Tool Call
  MCPTool-->>Agent: Grounded Evidence JSON
  Agent-->>Client: Verified Citation Response
\`\`\`

## 3. Core Trade-offs

• Latency vs Verification: Synchronous guardrail checks add 80–200ms while preventing irreversible side-effects.
• Hybrid Retrieval vs Context Dumping: Hybrid lexical + vector retrieval via Azure AI Search beats stuffing uncurated context.
• Durable State: Persist checkpoints externally so retries stay idempotent across transient 429 limits.`
  };

  // ---------- Application State ----------

  const LS_KEY = "qalam_studio_state_v1";
  const savedPrefs = (() => {
    try { return JSON.parse(localStorage.getItem(LS_KEY) || "{}"); } catch (_) { return {}; }
  })();

  const state = {
    activeTab: "today",
    shade: savedPrefs.shade || "warm",
    warmth: typeof savedPrefs.warmth === "number" ? savedPrefs.warmth : 42,
    readerFont: savedPrefs.readerFont || "serif",
    readerSize: savedPrefs.readerSize || 20,
    readerSpread: !!savedPrefs.readerSpread,
    // Today Brief
    articles: savedPrefs.articles || [],
    dailyBrief: savedPrefs.dailyBrief || [],
    readIds: new Set(savedPrefs.readIds || []),
    savedIds: new Set(savedPrefs.savedIds || []),
    notesMap: savedPrefs.notesMap || {},
    disabledFeeds: new Set(savedPrefs.disabledFeeds || []),
    todayFilter: "ALL",
    syncing: false,
    syncLabel: "",
    // Astrolb
    location: savedPrefs.location || { city: "Riyadh", cc: "SA", lat: 24.7136, lon: 46.6753, method: "UMM_AL_QURA", source: "DEFAULT" },
    weather: null,
    wisdomOffset: 0,
    focusMin: 25,
    focusRemSec: 25 * 60,
    focusRunning: false,
    // Bayan
    bayanSub: "quran", // quran | classics | roots
    bayanSearch: "",
    bayanSurahNum: null,
    bayanVersesCache: savedPrefs.bayanVersesCache || { ...DATA.seedVerses },
    bayanUrduId: savedPrefs.bayanUrduId || 234,
    bayanTafsirId: savedPrefs.bayanTafsirId || 160,
    bayanShowUrdu: true,
    bayanShowEn: true,
    bayanRootsLimit: 48,
    inspectedWord: "",
    inspectedRoot: null,
    // Waraq
    waraqSub: "hf", // hf | arxiv | specs
    hfPapers: [],
    arxivPapers: [],
    arxivCat: "cs.AI",
    specs: [
      WARAQ_BLUEPRINT_SPEC,
      {
        id: "spec_mcp",
        origin: "SPEC·MD",
        title: "Model Context Protocol (MCP) — Specification README",
        authors: "modelcontextprotocol",
        publishedLabel: "GITHUB SPEC",
        summary: "Open protocol standardizing how LLM applications connect securely to external tools, prompts, and data resources.",
        sourceUrl: "https://raw.githubusercontent.com/modelcontextprotocol/modelcontextprotocol/main/README.md"
      },
      {
        id: "spec_sk",
        origin: "SPEC·MD",
        title: "Microsoft Semantic Kernel — Architecture & SDK",
        authors: "microsoft/semantic-kernel",
        publishedLabel: "GITHUB SPEC",
        summary: "Enterprise SDK for integrating LLMs, plugins, and multi-agent orchestration pipelines.",
        sourceUrl: "https://raw.githubusercontent.com/microsoft/semantic-kernel/main/README.md"
      }
    ],
    // Kitab E-Book Library
    books: [],
    dismissedSampleBook: !!savedPrefs.dismissedSampleBook,
    // Vault / OPDS
    vaultSub: "opds", // saved | opds | portals | settings
    portalFilter: "",
    opdsCatalog: null,
    opdsStack: [],
    opdsLoading: false,
    byoAi: savedPrefs.byoAi || { enabled: false, endpoint: "", model: "", apiKey: "" },
    githubPat: savedPrefs.githubPat || "",
    // Active Reader Session
    reader: null // { kind, id, tag, title, meta, chapters, chapterIdx, pages, pageIdx, sourceUrl, pdfBlobUrl, isBook, rawArticle }
  };

  function persistState() {
    try {
      localStorage.setItem(LS_KEY, JSON.stringify({
        shade: state.shade,
        warmth: state.warmth,
        readerFont: state.readerFont,
        readerSize: state.readerSize,
        readerSpread: state.readerSpread,
        articles: state.articles.slice(0, 120),
        dailyBrief: state.dailyBrief.slice(0, 24),
        readIds: Array.from(state.readIds),
        savedIds: Array.from(state.savedIds),
        notesMap: state.notesMap,
        disabledFeeds: Array.from(state.disabledFeeds),
        location: state.location,
        bayanVersesCache: state.bayanVersesCache,
        dismissedSampleBook: state.dismissedSampleBook,
        byoAi: state.byoAi,
        githubPat: state.githubPat
      }));
    } catch (_) {}
  }

  // ---------- UI Helpers ----------

  const esc = (s) => String(s || "").replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");

  let bannerTimer = null;
  function showBanner(msg) {
    const el = document.getElementById("hudBanner");
    const txt = document.getElementById("hudBannerText");
    txt.textContent = "▸ " + msg;
    el.classList.add("visible");
    clearTimeout(bannerTimer);
    bannerTimer = setTimeout(() => el.classList.remove("visible"), 5000);
  }

  function applyShadeAndWarmth() {
    document.documentElement.setAttribute("data-shade", state.shade);
    document.getElementById("shadeSelect").value = state.shade;
    document.getElementById("warmthSlider").value = String(state.warmth);
    const extra = state.shade === "obsidian" ? 0 : (state.warmth / 100) * 0.14;
    document.documentElement.style.setProperty("--amber-extra", extra.toFixed(3));
    if (isMacNative()) {
      callMacBridge("setWindowShade", { shade: state.shade }).catch(() => {});
    }
    persistState();
  }

  function triggerCleanInk() {
    const flash = document.getElementById("cleanInkFlash");
    flash.className = "clean-ink-flash phase-1";
    setTimeout(() => { flash.className = "clean-ink-flash phase-2"; }, 115);
    setTimeout(() => { flash.className = "clean-ink-flash"; }, 195);
  }

  function segBarHtml(fraction, segs = 20) {
    const filled = Math.round(Math.max(0, Math.min(1, fraction)) * segs);
    let html = `<div class="seg-bar" style="grid-template-columns:repeat(${segs},1fr);">`;
    for (let i = 0; i < segs; i++) html += `<div class="seg-cell ${i < filled ? "filled" : ""}"></div>`;
    return html + "</div>";
  }

  function updateHeaderClock() {
    const modeTag = isMacNative() ? "MACOS NATIVE" : "WEB PWA";
    document.getElementById("headerDateLine").textContent =
      `${ENG.formatGregorian()} · ${ENG.formatHijri()} · ${modeTag}`;
  }

  // ---------- Live Feed Sync ----------

  async function syncFeeds() {
    if (state.syncing) return;
    state.syncing = true;
    const enabled = DATA.rssFeeds.filter((f) => !state.disabledFeeds.has(f.id));
    // In Web mode without native Swift URLSession, prioritize a diverse 16-feed sample across all 5 pillars so it finishes quickly; on macOS native sync ALL enabled feeds!
    const targets = isMacNative()
      ? enabled
      : ["MS_AZURE", "AI_RESEARCH", "ARCHITECTURE", "ISLAM", "SUFISM"].flatMap((dom) =>
          enabled.filter((f) => f.domain === dom && !f.highVolume).slice(0, 3)
        );

    state.syncLabel = `SYNCING 0 / ${targets.length} FEEDS...`;
    render();

    let done = 0;
    let okFeeds = 0;
    const fetchedAll = [];
    const batchSize = isMacNative() ? 8 : 4;

    for (let i = 0; i < targets.length; i += batchSize) {
      const batch = targets.slice(i, i + batchSize);
      await Promise.all(batch.map(async (feed) => {
        try {
          const xml = await smartFetchText(feed.feedUrl, { accept: "application/rss+xml, application/atom+xml, application/xml, */*" });
          const parsed = ENG.parseRssOrAtom(xml, feed);
          if (parsed.length > 0) {
            fetchedAll.push(...parsed);
            okFeeds++;
          }
        } catch (_) {}
        done++;
        state.syncLabel = `SYNCING ${done} / ${targets.length} · ${feed.name.toUpperCase()}`;
        if (state.activeTab === "today") {
          const el = document.getElementById("syncStatusLabel");
          if (el) el.textContent = state.syncLabel;
        }
      }));
    }

    if (fetchedAll.length > 0) {
      const map = new Map();
      [...fetchedAll, ...state.articles].forEach((a) => {
        if (!map.has(a.id)) map.set(a.id, a);
      });
      state.articles = Array.from(map.values()).sort((a, b) => b.publishedAt - a.publishedAt).slice(0, 260);
      state.dailyBrief = ENG.curateBalancedBrief(state.articles, 14);
      persistState();
      showBanner(`SYNCED ${okFeeds}/${targets.length} FEEDS · ${state.dailyBrief.length} DAILY READS READY`);
    } else {
      showBanner("SYNC FINISHED — CHECK NETWORK OR USE MACOS .DMG FOR FULL CORS-FREE SYNC");
    }

    state.syncing = false;
    state.syncLabel = "";
    render();
  }

  // ---------- Auto Location & Weather (ASTROLB) ----------

  async function detectLocationAndWeather(force = false) {
    if (!force && state.location && state.location.source !== "DEFAULT") {
      fetchWeather();
      return;
    }
    try {
      const raw = await smartFetchText("https://get.geojs.io/v1/ip/geo.json", { accept: "application/json" });
      const geo = JSON.parse(raw);
      const lat = parseFloat(geo.latitude);
      const lon = parseFloat(geo.longitude);
      if (!isNaN(lat) && !isNaN(lon)) {
        const cc = geo.country_code || "";
        state.location = {
          city: geo.city || geo.region || geo.country || "Located",
          cc,
          lat,
          lon,
          method: ENG.inferMethod(cc, lat, lon),
          source: "AUTO_IP"
        };
        persistState();
        if (force) showBanner(`LOCATED: ${state.location.city.toUpperCase()} (${state.location.method})`);
      }
    } catch (_) {}
    await fetchWeather();
    if (state.activeTab === "astrolb") render();
  }

  async function fetchWeather() {
    try {
      const { lat, lon } = state.location;
      const raw = await smartFetchText(
        `https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m,wind_speed_10m,weather_code`,
        { accept: "application/json" }
      );
      const cur = JSON.parse(raw).current;
      const code = cur.weather_code || 0;
      const cond = code === 0 ? "CLEAR" : code <= 2 ? "PARTLY CLOUDY" : code === 3 ? "OVERCAST" : code >= 61 ? "RAIN" : "HAZE";
      state.weather = { tempC: Math.round(cur.temperature_2m), wind: Math.round(cur.wind_speed_10m), cond };
      if (state.activeTab === "astrolb") render();
    } catch (_) {}
  }

  // ---------- WARAQ: Hugging Face Daily Papers + arXiv ----------

  async function loadHfPapers() {
    try {
      const raw = await smartFetchText("https://huggingface.co/api/daily_papers?limit=24", { accept: "application/json" });
      const arr = JSON.parse(raw);
      state.hfPapers = arr.map((item, idx) => {
        const p = item.paper || item;
        const arxivId = (p.id || "").trim();
        return {
          id: `hf_${arxivId || idx}`,
          origin: "HF·PAPER",
          title: (item.title || p.title || "").replace(/\s+/g, " ").trim(),
          authors: (p.authors || []).slice(0, 4).map((a) => a.name).filter(Boolean).join(", "),
          publishedLabel: (item.publishedAt || p.publishedAt || "TODAY").slice(0, 10),
          summary: (p.ai_summary || item.summary || p.summary || "").replace(/\s+/g, " ").trim(),
          arxivId,
          upvotes: p.upvotes || item.upvotes || 0,
          pdfUrl: arxivId ? `https://arxiv.org/pdf/${arxivId}.pdf` : "",
          sourceUrl: arxivId ? `https://huggingface.co/papers/${arxivId}` : "https://huggingface.co/papers"
        };
      }).filter((x) => x.title).sort((a, b) => b.upvotes - a.upvotes);
      if (state.activeTab === "waraq") render();
    } catch (e) {
      showBanner("HF PAPERS: " + e.message);
    }
  }

  async function loadArxiv(cat, query = "") {
    state.arxivCat = cat;
    const expr = query ? `all:${encodeURIComponent(query)}` : `cat:${cat}`;
    try {
      const xml = await smartFetchText(
        `https://export.arxiv.org/api/query?search_query=${expr}&sortBy=submittedDate&sortOrder=descending&max_results=16`,
        { accept: "application/atom+xml, */*" }
      );
      const doc = new DOMParser().parseFromString(xml, "application/xml");
      state.arxivPapers = Array.from(doc.querySelectorAll("feed > entry")).map((e, i) => {
        const rawId = e.querySelector("id")?.textContent?.trim() || "";
        const arxivId = rawId.split("/abs/")[1]?.split("v")[0] || "";
        return {
          id: `arxiv_${arxivId || i}`,
          origin: "ARXIV",
          title: (e.querySelector("title")?.textContent || "").replace(/\s+/g, " ").trim(),
          authors: Array.from(e.querySelectorAll("author > name")).slice(0, 4).map((n) => n.textContent.trim()).join(", "),
          publishedLabel: (e.querySelector("published")?.textContent || "").slice(0, 10),
          summary: (e.querySelector("summary")?.textContent || "").replace(/\s+/g, " ").trim(),
          arxivId,
          pdfUrl: arxivId ? `https://arxiv.org/pdf/${arxivId}.pdf` : "",
          sourceUrl: arxivId ? `https://arxiv.org/abs/${arxivId}` : rawId
        };
      }).filter((x) => x.title);
      if (state.activeTab === "waraq") render();
    } catch (e) {
      showBanner("ARXIV: " + e.message);
    }
  }

  async function openArxivOrHfPaper(paper, openAsPdf = false) {
    if (openAsPdf && paper.pdfUrl) {
      showBanner(`DOWNLOADING PDF ${paper.arxivId} FOR WARM E-INK VIEWER...`);
      try {
        const buf = await smartFetchArrayBuffer(paper.pdfUrl);
        const parsed = await EBOOK.parseBookFile(`${paper.arxivId || "paper"}.pdf`, buf);
        parsed.title = paper.title;
        parsed.author = paper.authors;
        openBookInReader({ ...parsed, id: `pdf_${paper.id}`, chapterIdx: 0, pageIdx: 0 });
      } catch (_) {
        window.open(paper.pdfUrl, "_blank");
      }
      return;
    }

    // Try HTML reflow from arxiv.org/html -> ar5iv -> fallback to abstract
    let body = `## Abstract & Summary\n\n${paper.summary}`;
    if (paper.arxivId) {
      showBanner(`REFLOWING ARXIV ${paper.arxivId} FOR WARM E-INK...`);
      for (const url of [`https://arxiv.org/html/${paper.arxivId}`, `https://ar5iv.labs.arxiv.org/html/${paper.arxivId}`]) {
        try {
          const html = await smartFetchText(url, { accept: "text/html,*/*" });
          if (html.length > 2000) {
            const d = new DOMParser().parseFromString(html, "text/html");
            d.querySelectorAll("script,style,nav,header,footer,.ltx_bibliography").forEach((el) => el.remove());
            const root = d.querySelector("article.ltx_document, article, main") || d.body;
            const blocks = [];
            root.querySelectorAll("h1,h2,h3,p,blockquote").forEach((el) => {
              const t = el.textContent.replace(/\s+/g, " ").trim();
              if (t.length < 18 && !el.tagName.startsWith("H")) return;
              const tag = el.tagName.toLowerCase();
              blocks.push(tag === "h1" || tag === "h2" ? `## ${t}` : tag === "h3" ? `### ${t}` : tag === "blockquote" ? `> ${t}` : t);
            });
            if (blocks.length > 5) {
              body = blocks.slice(0, 140).join("\n\n");
              break;
            }
          }
        } catch (_) {}
      }
    }
    openMonographReader({
      id: paper.id,
      tag: paper.origin,
      title: paper.title,
      meta: `${paper.authors} · ${paper.publishedLabel}`,
      body,
      sourceUrl: paper.sourceUrl,
      summary: paper.summary
    });
  }

  // ---------- KITAB E-Book Importer & Reader ----------

  async function importBookFiles(fileList) {
    for (const file of Array.from(fileList)) {
      try {
        showBanner(`IMPORTING ${file.name.toUpperCase()}...`);
        const buf = await file.arrayBuffer();
        const parsed = await EBOOK.parseBookFile(file.name, buf);
        const bookRec = {
          id: `book_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
          fileName: file.name,
          format: parsed.format,
          title: parsed.title,
          author: parsed.author,
          chapters: parsed.chapters,
          pdfBytes: parsed.pdfBytes || null,
          addedAt: Date.now(),
          chapterIdx: 0,
          pageIdx: 0
        };
        await saveBookToShelf(bookRec);
        state.books = [bookRec, ...state.books.filter((b) => b.id !== bookRec.id)];
        showBanner(`ADDED TO KITAB SHELF: ${bookRec.title.toUpperCase()} (${bookRec.format})`);
        render();
        openBookInReader(bookRec);
      } catch (err) {
        showBanner(`KITAB ERROR (${file.name}): ${err.message}`);
      }
    }
  }

  async function openRemoteEpubInKitab(title, url) {
    showBanner(`DOWNLOADING EPUB FOR KITAB: ${title.slice(0, 32).toUpperCase()}...`);
    try {
      const buf = await smartFetchArrayBuffer(url);
      const parsed = await EBOOK.parseBookFile(`${title}.epub`, buf);
      const bookRec = {
        id: `opds_${Date.now()}`,
        fileName: `${title}.epub`,
        format: parsed.format,
        title: parsed.title || title,
        author: parsed.author,
        chapters: parsed.chapters,
        addedAt: Date.now(),
        chapterIdx: 0,
        pageIdx: 0
      };
      await saveBookToShelf(bookRec);
      state.books = [bookRec, ...state.books];
      openBookInReader(bookRec);
    } catch (err) {
      showBanner(`EPUB OPEN FAILED: ${err.message}`);
    }
  }

  // ---------- Unified Warm E-Ink Book & Monograph Paginated Reader ----------

  function splitTextIntoPages(text, charsPerPage) {
    const blocks = (text || "").split(/\n\n+/).map((b) => b.trim()).filter(Boolean);
    if (blocks.length === 0) return [""];
    const pages = [];
    let current = [];
    let len = 0;
    for (const blk of blocks) {
      if (len > 0 && len + blk.length > charsPerPage) {
        pages.push(current.join("\n\n"));
        current = [blk];
        len = blk.length;
      } else {
        current.push(blk);
        len += blk.length + 2;
      }
    }
    if (current.length > 0) pages.push(current.join("\n\n"));
    return pages;
  }

  function renderRichMarkdownHtml(text) {
    const blocks = (text || "").split(/\n\n+/);
    return blocks.map((raw) => {
      const b = raw.trim();
      if (!b) return "";
      const isAr = /[\u0600-\u06FF]/.test(b);
      const cls = isAr ? ' class="arabic"' : "";
      if (b.startsWith("## ")) return `<h2${cls}>${esc(b.slice(3))}</h2>`;
      if (b.startsWith("### ")) return `<h3${cls}>${esc(b.slice(4))}</h3>`;
      if (b.startsWith("> ")) return `<blockquote${cls}>${esc(b.slice(2))}</blockquote>`;
      if (b.startsWith("```mermaid")) {
        const code = b.replace(/^```mermaid/i, "").replace(/```$/, "").trim();
        return `<div style="margin:14px 0;">${ENG.renderMermaidSvg(code)}</div>`;
      }
      if (b.startsWith("```")) {
        const code = b.replace(/^```[a-z]*/i, "").replace(/```$/, "").trim();
        return `<pre>${esc(code)}</pre>`;
      }
      return `<p${cls}>${esc(b).replace(/\n/g, "<br/>")}</p>`;
    }).join("");
  }

  function openMonographReader({ id, tag, title, meta, body, sourceUrl, summary, rawArticle }) {
    const exec = ENG.executiveSummary(title, body);
    const chars = state.readerSpread ? 2500 : 1550;
    const coverHtml = `
      <div class="hud-card" style="margin-bottom:18px;">
        <div class="hud-head"><span>EXECUTIVE BRIEF // OFFLINE SYNTHESIS</span><span>${exec.words} WORDS · ${exec.readMin} MIN</span></div>
        <div class="hud-body">
          ${exec.concepts.length ? `<div class="chip-row" style="margin-bottom:10px;">${exec.concepts.map((c) => `<span class="tag">${esc(c)}</span>`).join("")}</div>` : ""}
          ${exec.keyPoints.length ? exec.keyPoints.map((p, i) => `<p style="font-size:0.88em;margin-bottom:8px;"><strong class="mono">0${i + 1}▸</strong> ${esc(p)}</p>`).join("") : `<p style="font-size:0.9em;">${esc(summary || "")}</p>`}
        </div>
      </div>`;
    const bodyPages = splitTextIntoPages(body, chars);
    state.reader = {
      kind: "monograph",
      id,
      tag,
      title,
      meta,
      sourceUrl: sourceUrl || "",
      chapters: [{ title, content: body }],
      chapterIdx: 0,
      pages: [{ isCover: true, coverHtml, title, meta }, ...bodyPages.map((txt) => ({ isCover: false, text: txt }))],
      pageIdx: 0,
      isBook: false,
      rawArticle: rawArticle || null
    };
    if (rawArticle) {
      state.readIds.add(rawArticle.id);
      persistState();
    }
    renderReaderOverlay();
  }

  function openBookInReader(book) {
    let pdfBlobUrl = book.pdfBlobUrl || "";
    if (book.format === "PDF" && !pdfBlobUrl && book.pdfBytes) {
      pdfBlobUrl = URL.createObjectURL(new Blob([book.pdfBytes], { type: "application/pdf" }));
    }
    const chIdx = Math.min(book.chapterIdx || 0, Math.max(0, (book.chapters || []).length - 1));
    const chars = state.readerSpread ? 2600 : 1650;
    const pages = book.format === "PDF"
      ? []
      : splitTextIntoPages((book.chapters[chIdx] || { content: "" }).content, chars).map((txt) => ({ isCover: false, text: txt }));

    state.reader = {
      kind: book.format === "PDF" ? "pdf" : "book",
      id: book.id,
      tag: book.format,
      title: book.title,
      meta: `${book.author} · ${book.format}`,
      sourceUrl: "",
      chapters: book.chapters || [],
      chapterIdx: chIdx,
      pages,
      pageIdx: Math.min(book.pageIdx || 0, Math.max(0, pages.length - 1)),
      pdfBlobUrl,
      isBook: true,
      bookRecord: book
    };
    renderReaderOverlay();
  }

  function closeReaderOverlay() {
    if (state.reader && state.reader.isBook && state.reader.bookRecord) {
      state.reader.bookRecord.chapterIdx = state.reader.chapterIdx;
      state.reader.bookRecord.pageIdx = state.reader.pageIdx;
      saveBookToShelf(state.reader.bookRecord);
    }
    state.reader = null;
    document.getElementById("readerOverlay").classList.remove("open");
    document.getElementById("readerNotePanel").style.display = "none";
    render();
  }

  function renderReaderOverlay() {
    const r = state.reader;
    const overlay = document.getElementById("readerOverlay");
    if (!r) { overlay.classList.remove("open"); return; }
    overlay.classList.add("open");

    document.getElementById("readerTag").textContent = r.tag;
    document.getElementById("readerMeta").textContent = r.title;
    document.getElementById("readerTocBtn").style.display = r.chapters.length > 1 ? "inline-flex" : "none";
    document.getElementById("readerFullBtn").style.display = r.rawArticle && r.sourceUrl ? "inline-flex" : "none";
    document.getElementById("readerDeleteBookBtn").style.display = r.isBook ? "inline-flex" : "none";
    document.getElementById("readerSpreadBtn").className = `btn btn-sm ${state.readerSpread ? "btn-inv" : ""}`;
    document.getElementById("readerFontCycle").textContent = state.readerFont.toUpperCase();

    // Populate TOC sidebar
    const tocEl = document.getElementById("readerToc");
    if (r.chapters.length > 1) {
      tocEl.innerHTML = `<div class="mono" style="font-size:10px;font-weight:700;margin-bottom:8px;">TABLE OF CONTENTS (${r.chapters.length})</div>` +
        r.chapters.map((ch, i) => `<button class="toc-item ${i === r.chapterIdx ? "active" : ""}" data-ch="${i}">${String(i + 1).padStart(2, "0")}. ${esc(ch.title)}</button>`).join("");
      tocEl.querySelectorAll("[data-ch]").forEach((btn) => {
        btn.onclick = () => {
          r.chapterIdx = Number(btn.dataset.ch);
          const chars = state.readerSpread ? 2600 : 1650;
          r.pages = splitTextIntoPages(r.chapters[r.chapterIdx].content, chars).map((txt) => ({ isCover: false, text: txt }));
          r.pageIdx = 0;
          renderReaderOverlay();
        };
      });
    } else {
      tocEl.classList.remove("open");
    }

    const stage = document.getElementById("readerPageStage");
    const footer = document.getElementById("readerFooter");

    if (r.kind === "pdf") {
      footer.style.display = "none";
      stage.style.padding = "0";
      stage.innerHTML = `
        <div class="pdf-warm-stage">
          <div class="row-between mono" style="padding:6px 14px;background:var(--surface);border-bottom:1px solid var(--border);font-size:10px;">
            <span>WARM AMBER E-INK PDF STAGE · ADJUST WARMTH OR SHADE IN TOP BAR</span>
            <a class="btn btn-sm" href="${r.pdfBlobUrl}" download="${esc(r.title)}.pdf">↓ SAVE PDF</a>
          </div>
          <iframe class="pdf-warm-iframe" src="${r.pdfBlobUrl}" title="${esc(r.title)}"></iframe>
        </div>`;
      return;
    }

    footer.style.display = "flex";
    stage.style.padding = "26px 32px";
    const fontCss = state.readerFont === "sans"
      ? '-apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif'
      : state.readerFont === "mono"
      ? 'ui-monospace, "SF Mono", Menlo, monospace'
      : state.readerFont === "amiri"
      ? '"AmiriQalam", Georgia, serif'
      : '"Iowan Old Style", "Palatino Linotype", Georgia, serif';

    const page = r.pages[r.pageIdx] || { isCover: false, text: "" };
    const existingNote = state.notesMap[r.id] || "";
    const noteBox = existingNote
      ? `<div style="border:1.5px solid var(--border);background:var(--surface);padding:10px;margin-top:14px;font-size:0.85em;"><strong class="mono" style="font-size:10px;">YOUR MARGIN NOTE</strong><p style="font-style:italic;margin:4px 0 0;">${esc(existingNote)}</p></div>`
      : "";

    let innerHtml = "";
    if (page.isCover) {
      innerHtml = `
        <h1 style="font-size:1.55em;line-height:1.22;margin-bottom:8px;">${esc(r.title)}</h1>
        <div class="mono" style="font-size:11px;color:var(--muted);margin-bottom:14px;">${esc(r.meta)}</div>
        ${page.coverHtml}
        ${noteBox}
        <div style="display:flex;gap:8px;margin-top:14px;">
          <button class="btn btn-inv" id="coverBeginBtn" type="button">BEGIN READING ▸</button>
          ${r.sourceUrl ? `<a class="btn" href="${esc(r.sourceUrl)}" target="_blank" rel="noopener">OPEN SOURCE ↗</a>` : ""}
        </div>`;
    } else {
      const chBanner = r.isBook && r.chapters[r.chapterIdx]
        ? `<div class="mono" style="font-size:10px;color:var(--muted);letter-spacing:0.8px;margin-bottom:10px;border-bottom:1px solid var(--border-soft);padding-bottom:4px;">${esc(r.chapters[r.chapterIdx].title.toUpperCase())}</div>`
        : "";
      innerHtml = chBanner + renderRichMarkdownHtml(page.text) + (r.pageIdx === r.pages.length - 1 ? noteBox : "");
    }

    stage.innerHTML = `<article class="reader-page-sheet ${state.readerSpread && !page.isCover ? "two-col" : ""}" style="font-family:${fontCss};--reader-size:${state.readerSize}px;">${innerHtml}</article>`;
    stage.scrollTop = 0;

    const beginBtn = document.getElementById("coverBeginBtn");
    if (beginBtn) beginBtn.onclick = () => turnReaderPage(+1);

    const total = Math.max(1, r.pages.length);
    const chLabel = r.chapters.length > 1 ? `CH ${r.chapterIdx + 1}/${r.chapters.length} · ` : "";
    document.getElementById("readerPageIndicator").textContent =
      `${chLabel}PAGE ${String(r.pageIdx + 1).padStart(2, "0")} / ${String(total).padStart(2, "0")} · ← / → KEYS`;
    document.getElementById("readerPrevBtn").disabled = r.pageIdx === 0 && r.chapterIdx === 0;
    document.getElementById("readerNextBtn").disabled = r.pageIdx >= total - 1 && r.chapterIdx >= r.chapters.length - 1;
    document.getElementById("readerProgressBar").innerHTML = segBarHtml((r.pageIdx + 1) / total, 20).replace(/^<div[^>]*>|<\/div>$/g, "");
  }

  function turnReaderPage(delta) {
    const r = state.reader;
    if (!r || r.kind === "pdf") return;
    const nextIdx = r.pageIdx + delta;
    if (nextIdx >= 0 && nextIdx < r.pages.length) {
      r.pageIdx = nextIdx;
      renderReaderOverlay();
    } else if (delta > 0 && r.chapterIdx < r.chapters.length - 1) {
      r.chapterIdx++;
      const chars = state.readerSpread ? 2600 : 1650;
      r.pages = splitTextIntoPages(r.chapters[r.chapterIdx].content, chars).map((txt) => ({ isCover: false, text: txt }));
      r.pageIdx = 0;
      renderReaderOverlay();
    } else if (delta < 0 && r.chapterIdx > 0) {
      r.chapterIdx--;
      const chars = state.readerSpread ? 2600 : 1650;
      r.pages = splitTextIntoPages(r.chapters[r.chapterIdx].content, chars).map((txt) => ({ isCover: false, text: txt }));
      r.pageIdx = Math.max(0, r.pages.length - 1);
      renderReaderOverlay();
    }
  }

  // ---------- Tab Renderers ----------

  function renderTodayTab() {
    const brief = state.dailyBrief;
    const filtered = state.todayFilter === "ALL" ? brief : brief.filter((a) => a.domain === state.todayFilter);
    const doneCnt = brief.filter((a) => state.readIds.has(a.id)).length;
    const frac = brief.length ? doneCnt / brief.length : 0;

    return `
      <div class="hud-card">
        <div class="hud-head">
          <span>DAILY INTELLIGENCE EDITION // ${DATA.rssFeeds.length} CURATED FEEDS</span>
          <span>READ ${String(doneCnt).padStart(2, "0")} / ${String(brief.length).padStart(2, "0")}</span>
        </div>
        <div class="hud-body" style="display:flex;flex-direction:column;gap:10px;">
          <div class="row-between mono" style="font-size:11px;">
            <span id="syncStatusLabel">${state.syncing ? esc(state.syncLabel) : (brief.length ? "BALANCED ACROSS MS/AZURE AI · AI RESEARCH · ARCHITECTURE · ISLAM · SUFISM" : "TAP SYNC TO PULL TODAY'S BALANCED EDITION")}</span>
            <div style="display:flex;gap:6px;">
              <button class="btn btn-sm" id="todayRecurateBtn" type="button">⟳ RE-CURATE</button>
              <button class="btn btn-sm btn-inv" id="todaySyncBtn" type="button" ${state.syncing ? "disabled" : ""}>${state.syncing ? "SYNCING..." : "↻ SYNC FEEDS"}</button>
            </div>
          </div>
          ${segBarHtml(frac, 20)}
        </div>
      </div>

      <div class="chip-row">
        ${["ALL", "MS_AZURE", "AI_RESEARCH", "ARCHITECTURE", "ISLAM", "SUFISM"].map((k) => {
          const labels = { ALL: "ALL", MS_AZURE: "MS·AI", AI_RESEARCH: "AI·RES", ARCHITECTURE: "ARCH", ISLAM: "ISLAM", SUFISM: "SUFISM" };
          const cnt = k === "ALL" ? brief.length : brief.filter((a) => a.domain === k).length;
          return `<button class="chip ${state.todayFilter === k ? "active" : ""}" data-tfilter="${k}">${labels[k]} (${cnt})</button>`;
        }).join("")}
      </div>

      <div class="grid-2">
        ${filtered.length === 0
          ? `<div class="hud-card" style="grid-column:1/-1;"><div class="hud-body" style="text-align:center;padding:24px;">
              <div class="mono" style="font-weight:700;margin-bottom:8px;">${state.syncing ? "ASSEMBLING YOUR WARM E-INK BRIEF..." : "NO ARTICLES IN THIS VIEW YET"}</div>
              <p class="sans" style="font-size:14px;color:var(--ink-2);margin-bottom:12px;">Click SYNC FEEDS to pull fresh technical, Islamic, and Sufi reading directly onto your warm E-Ink desk.</p>
              <button class="btn btn-inv" id="emptySyncBtn" type="button">↻ FETCH DAILY READS NOW</button>
            </div></div>`
          : filtered.map((a, idx) => {
              const isRead = state.readIds.has(a.id);
              const isSaved = state.savedIds.has(a.id);
              return `
                <article class="entry-card ${isRead ? "is-read" : ""}" data-open-art="${esc(a.id)}">
                  <div class="row-between mono" style="font-size:10px;">
                    <div style="display:flex;gap:6px;align-items:center;">
                      <strong>${String(idx + 1).padStart(2, "0")}</strong>
                      <span class="tag ${isRead ? "" : "tag-inv"}">${esc(a.domain.replace("_", "·"))}</span>
                      <span style="color:var(--muted);">${esc(a.feedName.toUpperCase())}</span>
                    </div>
                    <span style="color:var(--muted);">${ENG.relativeAge(a.publishedAt)} · ${a.readTimeMin}M</span>
                  </div>
                  <h3 class="entry-title">${esc(a.title)}</h3>
                  <p class="entry-summary sans">${esc(a.summary)}</p>
                  <div class="row-between" style="margin-top:auto;padding-top:4px;">
                    <span class="mono" style="font-size:10px;color:var(--muted);">${state.notesMap[a.id] ? "✎ NOTE" : "TAP TO READ"}</span>
                    <div style="display:flex;gap:6px;">
                      <button class="btn btn-sm ${isSaved ? "btn-inv" : ""}" data-save-art="${esc(a.id)}" type="button">${isSaved ? "★ SAVED" : "☆ SAVE"}</button>
                      <button class="btn btn-sm" data-read-art="${esc(a.id)}" type="button">${isRead ? "✓ READ" : "DONE"}</button>
                    </div>
                  </div>
                </article>`;
            }).join("")}
      </div>`;
  }

  function renderAstrolbTab() {
    const astro = ENG.calculatePrayers(state.location.lat, state.location.lon, state.location.method);
    const doy = Math.floor((Date.now() - new Date(new Date().getFullYear(), 0, 0)) / 86400000);
    const ayah = DATA.ayahs[(((doy + state.wisdomOffset) % DATA.ayahs.length) + DATA.ayahs.length) % DATA.ayahs.length];
    const hadith = DATA.hadiths[(((doy + state.wisdomOffset) % DATA.hadiths.length) + DATA.hadiths.length) % DATA.hadiths.length];

    const fMins = Math.floor(state.focusRemSec / 60);
    const fSecs = state.focusRemSec % 60;
    const fFrac = 1 - state.focusRemSec / Math.max(1, state.focusMin * 60);

    const wisdomBox = (item, key) => `
      <div class="hud-card">
        <div class="hud-head">
          <span>${esc(item.kind === "AYAH" ? "AYAH OF THE DAY" : "HADITH OF THE DAY")}</span>
          <span>${esc(item.reference.toUpperCase())}</span>
        </div>
        <div class="hud-body" style="display:flex;flex-direction:column;gap:8px;">
          <div class="arabic" style="font-size:24px;line-height:1.8;text-align:right;font-weight:700;">${esc(item.arabic)}</div>
          <p style="font-size:16px;font-weight:700;">“${esc(item.translation)}”</p>
          <p class="sans" style="font-size:13.5px;color:var(--ink-2);"><strong>Deeper Meaning:</strong> ${esc(item.deeperMeaning)}</p>
          <p class="sans" style="font-size:13px;color:var(--ink-2);"><strong>Contemplative Lens:</strong> ${esc(item.contemplativeLens)}</p>
          <div style="border-top:1px solid var(--border-soft);padding-top:8px;" class="row-between">
            <span class="mono" style="font-size:10px;color:var(--muted);">PRACTICE: ${esc(item.dailyPractice.slice(0, 72))}</span>
            <div style="display:flex;gap:5px;">
              <button class="btn btn-sm" data-wshift="-1" type="button">◂</button>
              <button class="btn btn-sm" data-wshift="1" type="button">▸</button>
              <button class="btn btn-sm btn-inv" data-wvault="${key}" type="button">↓ VAULT</button>
            </div>
          </div>
        </div>
      </div>`;

    return `
      <div class="grid-2">
        <div class="hud-card">
          <div class="hud-head">
            <span>CELESTIAL CLOCK // ${esc(state.location.city.toUpperCase())}</span>
            <span>${esc(astro.method.label.toUpperCase())}</span>
          </div>
          <div class="hud-body">
            <div class="row-between">
              <div>
                <div class="mono" style="font-size:46px;font-weight:800;line-height:1.05;letter-spacing:2px;">${ENG.formatClock24()}</div>
                <div class="mono" style="font-size:10.5px;color:var(--muted);margin-top:4px;">
                  ${state.weather ? `${state.weather.tempC}°C · ${state.weather.cond} · WIND ${state.weather.wind}KM/H` : `LAT ${state.location.lat.toFixed(2)} · LON ${state.location.lon.toFixed(2)}`}
                </div>
              </div>
              <div style="text-align:right;">
                <span class="tag tag-inv">NEXT: ${astro.next.name}</span>
                <div class="mono" style="font-size:24px;font-weight:800;margin-top:4px;">${astro.next.time}</div>
                <div class="mono" style="font-size:11px;color:var(--muted);">IN ${astro.next.countdown}</div>
              </div>
            </div>
            <div style="margin-top:10px;">${segBarHtml(astro.next.progress, 20)}</div>
            <div style="display:flex;gap:6px;margin-top:10px;flex-wrap:wrap;">
              <button class="btn btn-sm btn-inv" id="astrolbLocateBtn" type="button">◎ AUTO-LOCATE</button>
              <select id="astrolbMethodSelect" class="eink-select" style="padding:3px 6px;font-size:10px;">
                ${Object.values(ENG.METHODS).map((m) => `<option value="${m.code}" ${m.code === state.location.method ? "selected" : ""}>${m.label}</option>`).join("")}
              </select>
            </div>
          </div>
        </div>

        <div class="hud-card">
          <div class="hud-head">
            <span>DEEP WORK / MURAQABAH FOCUS</span>
            <span>${state.focusRunning ? "RUNNING" : "STANDBY"}</span>
          </div>
          <div class="hud-body" style="display:flex;flex-direction:column;gap:10px;">
            <div class="row-between">
              <div class="mono" style="font-size:38px;font-weight:800;">${String(fMins).padStart(2, "0")}:${String(fSecs).padStart(2, "0")}</div>
              <div class="chip-row">
                ${[25, 50, 90].map((m) => `<button class="chip ${state.focusMin === m ? "active" : ""}" data-fpreset="${m}">${m}M</button>`).join("")}
              </div>
            </div>
            ${segBarHtml(fFrac, 20)}
            <div style="display:flex;gap:8px;">
              <button class="btn btn-sm ${state.focusRunning ? "" : "btn-inv"}" id="focusToggleBtn" type="button">${state.focusRunning ? "❚❚ PAUSE" : "▸ START BLOCK"}</button>
              <button class="btn btn-sm" id="focusResetBtn" type="button">↺ RESET</button>
            </div>
          </div>
        </div>
      </div>

      <div class="hud-card">
        <div class="hud-head">
          <span>SOLAR ALT ${astro.solar.altitudeDeg >= 0 ? "+" : ""}${astro.solar.altitudeDeg.toFixed(1)}° · ${astro.solar.isDaylight ? "DAY ARC" : "NIGHT VAULT"}</span>
          <span>QIBLA ${Math.round(astro.qibla)}° · ${astro.moon.phaseName} (${astro.moon.illum}%)</span>
        </div>
        <div class="hud-body" style="padding:10px;">
          ${ENG.renderAstrolabeSvg(astro)}
        </div>
      </div>

      <div class="prayer-grid mono">
        ${astro.entries.map((e) => `
          <div class="prayer-cell ${e.name === astro.next.name ? "next" : ""}">
            <div style="font-size:10px;opacity:0.75;">${e.name}</div>
            <div style="font-size:14px;font-weight:800;">${ENG.formatHours(e.hours)}</div>
          </div>`).join("")}
      </div>

      <div class="grid-2">
        ${wisdomBox(ayah, "ayah")}
        ${wisdomBox(hadith, "hadith")}
      </div>`;
  }

  function renderBayanTab() {
    const allRoots = (window.QALAM_ALL_ROOTS && window.QALAM_ALL_ROOTS.roots) || [];
    const totalRoots = allRoots.length || DATA.roots.length;

    const rootBanner = state.inspectedWord ? `
      <div class="hud-card">
        <div class="hud-head">
          <span>ROOT-WEAVE MICROSCOPE // <span class="arabic" style="font-size:17px;">${esc(state.inspectedWord)}</span></span>
          <div style="display:flex;gap:6px;align-items:center;">
            ${state.inspectedRoot?.occurrences ? `<span class="tag tag-inv">${state.inspectedRoot.occurrences}× IN QUR'AN</span>` : ""}
            <button class="btn btn-sm" id="clearRootBtn" type="button">✕ CLOSE</button>
          </div>
        </div>
        <div class="hud-body" style="display:flex;flex-direction:column;gap:6px;">
          ${state.inspectedRoot
            ? `<div class="row-between">
                <strong style="font-size:15px;">${esc(state.inspectedRoot.rootTranslit.toUpperCase())} — ${esc(state.inspectedRoot.coreMeaning)}</strong>
                <span class="arabic" style="font-size:24px;font-weight:700;">${esc(state.inspectedRoot.rootArabic)}</span>
              </div>
              ${state.inspectedRoot.urduMeaning ? `<div class="urdu" style="font-size:17px;">${esc(state.inspectedRoot.urduMeaning)}</div>` : ""}
              ${(state.inspectedRoot.derivatives || []).length ? `<p class="arabic" style="font-size:17px;text-align:right;">${esc(state.inspectedRoot.derivatives.join(" · "))}</p>` : ""}
              ${state.inspectedRoot.contemplativeNuance ? `<p class="sans" style="font-size:13px;color:var(--ink-2);">${esc(state.inspectedRoot.contemplativeNuance)}</p>` : ""}
              ${(state.inspectedRoot.crossRefs || []).length ? `<div class="chip-row">${state.inspectedRoot.crossRefs.slice(0, 6).map((ref) => `<button class="btn btn-sm" data-jump-ref="${esc(ref)}" type="button">↗ ${esc(ref)}</button>`).join("")}</div>` : ""}`
            : `<p class="mono" style="font-size:11px;color:var(--muted);">Particle / stem: ${esc(ENG.normalizeArabic(state.inspectedWord))} (no triliteral root assigned).</p>`}
        </div>
      </div>` : "";

    if (state.bayanSurahNum) {
      const meta = DATA.surahs.find((s) => s.number === state.bayanSurahNum);
      const verses = state.bayanVersesCache[String(state.bayanSurahNum)] || [];
      return `
        <div class="row-between">
          <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;">
            <button class="btn btn-sm" id="bayanBackSurah" type="button">◂ ALL 114 SURAHS</button>
            <strong class="mono">${meta.number}. ${meta.englishName.toUpperCase()} (${meta.meaning.toUpperCase()})</strong>
          </div>
          <div class="chip-row">
            <button class="chip ${state.bayanShowUrdu ? "active" : ""}" id="toggleBayanUrdu">اردو</button>
            <button class="chip ${state.bayanShowEn ? "active" : ""}" id="toggleBayanEn">EN</button>
            ${[{ id: 234, label: "JALANDHARI" }, { id: 158, label: "DR. ISRAR" }, { id: 97, label: "MAUDUDI" }].map((u) =>
              `<button class="chip ${state.bayanUrduId === u.id ? "active" : ""}" data-urdu-ed="${u.id}">${u.label}</button>`
            ).join("")}
          </div>
        </div>
        <div class="chip-row">
          ${[
            { id: 160, label: "ابنِ کثیر (اردو)" },
            { id: 159, label: "بیان القرآن (اردو)" },
            { id: 818, label: "تذکیر القرآن (اردو)" },
            { id: 169, label: "IBN KATHIR (EN)" },
            { id: 168, label: "MA'ARIF (EN)" }
          ].map((t) => `<button class="chip ${state.bayanTafsirId === t.id ? "active" : ""}" data-tafsir="${t.id}">${t.label}</button>`).join("")}
        </div>
        ${rootBanner}
        <div class="mono" style="font-size:10px;color:var(--muted);">TAP ANY ARABIC WORD TO INSPECT ITS ROOT FROM ALL ${totalRoots} QUR'ANIC ROOTS</div>
        ${verses.length === 0
          ? `<div class="hud-card"><div class="hud-body mono">FETCHING SURAH ${esc(meta.englishName.toUpperCase())} (URDU + ENGLISH + TAFSIR)...</div></div>`
          : verses.map((v) => {
              const tokens = (v.arabicUthmani || "").split(/\s+/).filter(Boolean);
              const wordsHtml = tokens.map((w) => {
                const hasRoot = !!ENG.lookupArabicRoot(w, DATA.roots);
                return `<span class="arabic-word ${hasRoot ? "has-root" : ""}" data-arword="${esc(w)}">${esc(w)}</span>`;
              }).join(" ");
              const isUrduTafsir = [160, 159, 818, 157].includes(state.bayanTafsirId) || /[\u0600-\u06FF]/.test(v.tafsirText || "");
              return `
                <div class="hud-card">
                  <div class="hud-head">
                    <span>AYAH ${esc(v.verseKey)}</span>
                    <button class="btn btn-sm" data-tadabbur="${esc(v.verseKey)}" type="button">✎ TADABBUR TO VAULT</button>
                  </div>
                  <div class="hud-body" style="display:flex;flex-direction:column;gap:8px;">
                    <div class="arabic-verse-flow">${wordsHtml}</div>
                    ${state.bayanShowUrdu && v.urduTranslation ? `<div class="urdu" style="font-size:18px;border-top:1px solid var(--border-soft);padding-top:8px;">${esc(v.urduTranslation)}</div>` : ""}
                    ${state.bayanShowEn && v.englishTranslation ? `<p style="font-size:15.5px;border-top:1px solid var(--border-soft);padding-top:8px;">${esc(v.englishTranslation)}</p>` : ""}
                    ${v.tafsirText ? `<div class="${isUrduTafsir ? "urdu" : "sans"}" style="font-size:${isUrduTafsir ? "15.5px" : "13px"};background:var(--surface);padding:9px;color:var(--ink-2);">${isUrduTafsir ? "" : "<strong>Tafsir:</strong> "}${esc(v.tafsirText.slice(0, 720))}</div>` : ""}
                  </div>
                </div>`;
            }).join("")}`;
    }

    const q = state.bayanSearch.trim().toLowerCase();
    const rawQ = state.bayanSearch.trim();
    const normQ = ENG.normalizeArabic(rawQ);
    const surahs = DATA.surahs.filter((s) => !q || s.englishName.toLowerCase().includes(q) || s.meaning.toLowerCase().includes(q) || String(s.number) === q);
    const matchedRoots = allRoots.filter((r) =>
      !q ||
      (r.t || "").toLowerCase().includes(q) ||
      (r.en || "").toLowerCase().includes(q) ||
      (r.ur || "").includes(rawQ) ||
      (r.k || "").includes(rawQ) ||
      (normQ.length >= 2 && (ENG.normalizeArabic(r.k).includes(normQ) || (r.d || []).some((d) => ENG.normalizeArabic(d).includes(normQ))))
    );

    return `
      <div class="row-between">
        <div class="chip-row">
          <button class="chip ${state.bayanSub === "quran" ? "active" : ""}" data-bsub="quran">QUR'AN · اردو (114)</button>
          <button class="chip ${state.bayanSub === "classics" ? "active" : ""}" data-bsub="classics">SUFI CLASSICS (${DATA.classicalWorks.length})</button>
          <button class="chip ${state.bayanSub === "roots" ? "active" : ""}" data-bsub="roots">ALL ROOTS (${totalRoots})</button>
        </div>
        <input id="bayanSearchInput" class="eink-input" style="min-width:260px;" value="${esc(state.bayanSearch)}" placeholder="SEARCH SURAHS OR ALL ${totalRoots} ROOTS (رحم, اردو, QALB)..." />
      </div>
      ${rootBanner}
      ${state.bayanSub === "quran" ? `
        <div class="grid-3">
          ${surahs.map((s) => {
            const cached = !!state.bayanVersesCache[String(s.number)];
            return `
              <div class="entry-card" data-open-surah="${s.number}">
                <div class="row-between">
                  <span class="tag ${cached ? "tag-inv" : ""}">${String(s.number).padStart(3, "0")}</span>
                  <span class="arabic" style="font-size:21px;font-weight:700;">${esc(s.arabicName)}</span>
                </div>
                <div class="entry-title">${esc(s.englishName)}</div>
                <div class="mono" style="font-size:10px;color:var(--muted);">${esc(s.meaning)} · ${s.verseCount} AYAT · ${cached ? "OFFLINE" : "UR+EN"}</div>
              </div>`;
          }).join("")}
        </div>` : state.bayanSub === "classics" ? `
        <div class="grid-2">
          ${DATA.classicalWorks.map((w) => {
            const wordsHtml = w.arabicExcerpt.split(/\s+/).map((tok) => {
              const hasR = !!ENG.lookupArabicRoot(tok, DATA.roots);
              return `<span class="arabic-word ${hasR ? "has-root" : ""}" data-arword="${esc(tok)}">${esc(tok)}</span>`;
            }).join(" ");
            return `
              <div class="hud-card">
                <div class="hud-head"><span>${esc(w.author)}</span><span>${esc(w.era)}</span></div>
                <div class="hud-body" style="display:flex;flex-direction:column;gap:8px;">
                  <h3 class="entry-title">${esc(w.title)}</h3>
                  <div class="arabic-verse-flow" style="font-size:22px;">${wordsHtml}</div>
                  <p style="font-size:15px;">${esc(w.englishTranslation)}</p>
                  <p class="sans" style="font-size:12.5px;color:var(--muted);">${esc(w.commentary)}</p>
                </div>
              </div>`;
          }).join("")}
        </div>` : `
        <div class="mono" style="font-size:10.5px;color:var(--muted);">SHOWING ${Math.min(state.bayanRootsLimit, matchedRoots.length)} OF ${matchedRoots.length} MATCHING QUR'ANIC ROOTS (CLICK ANY VERSE REF TO OPEN SURAH)</div>
        <div class="grid-2">
          ${matchedRoots.slice(0, state.bayanRootsLimit).map((r) => `
            <div class="hud-card">
              <div class="hud-head"><span>${esc(r.t.toUpperCase())} · ${r.c}×</span><span>${esc((r.refs || []).slice(0, 3).join(", "))}</span></div>
              <div class="hud-body" style="display:flex;flex-direction:column;gap:5px;">
                <div class="row-between">
                  <strong>${esc(r.en || `Qur'anic Root (${r.t})`)}</strong>
                  <span class="arabic" style="font-size:23px;font-weight:700;">${esc(r.r)}</span>
                </div>
                ${r.ur ? `<div class="urdu" style="font-size:16px;">${esc(r.ur)}</div>` : ""}
                <p class="arabic" style="font-size:16px;text-align:right;">${esc((r.d || []).join(" · "))}</p>
                ${r.n ? `<p class="sans" style="font-size:12px;color:var(--ink-2);">${esc(r.n)}</p>` : ""}
                <div class="chip-row">${(r.refs || []).slice(0, 4).map((ref) => `<button class="btn btn-sm" data-jump-ref="${esc(ref)}" type="button">↗ ${esc(ref)}</button>`).join("")}</div>
              </div>
            </div>`).join("")}
        </div>
        ${matchedRoots.length > state.bayanRootsLimit ? `<button class="btn btn-inv" id="loadMoreRootsBtn" type="button">LOAD MORE ROOTS (${matchedRoots.length - state.bayanRootsLimit} REMAINING)</button>` : ""}`}`;
  }

  function renderWaraqTab() {
    const paperCard = (p, idx) => `
      <div class="entry-card">
        <div class="row-between mono" style="font-size:10px;">
          <div style="display:flex;gap:5px;">
            <span class="tag tag-inv">${esc(p.origin)}</span>
            ${p.upvotes ? `<span class="tag">▲ ${p.upvotes}</span>` : ""}
            ${p.arxivId ? `<span class="tag">${esc(p.arxivId)}</span>` : ""}
          </div>
          <span style="color:var(--muted);">${esc(p.publishedLabel)}</span>
        </div>
        <h3 class="entry-title">${esc(p.title)}</h3>
        <div class="mono" style="font-size:10px;color:var(--muted);">${esc(p.authors)}</div>
        <p class="entry-summary sans">${esc(p.summary)}</p>
        <div style="display:flex;gap:6px;margin-top:auto;">
          <button class="btn btn-sm btn-inv" data-wpaper-reflow="${state.waraqSub}:${idx}" type="button">READ REFLOW ▸</button>
          ${p.pdfUrl ? `<button class="btn btn-sm" data-wpaper-pdf="${state.waraqSub}:${idx}" type="button">📖 WARM PDF</button>` : ""}
        </div>
      </div>`;

    return `
      <div class="row-between">
        <div class="chip-row">
          <button class="chip ${state.waraqSub === "hf" ? "active" : ""}" data-wsub="hf">HF DAILY PAPERS (${state.hfPapers.length})</button>
          <button class="chip ${state.waraqSub === "arxiv" ? "active" : ""}" data-wsub="arxiv">ARXIV (${state.arxivPapers.length})</button>
          <button class="chip ${state.waraqSub === "specs" ? "active" : ""}" data-wsub="specs">GITHUB SPECS &amp; MERMAID (${state.specs.length})</button>
        </div>
        ${state.waraqSub === "hf" ? `<button class="btn btn-sm btn-inv" id="refreshHfBtn" type="button">↻ REFRESH HF</button>` : ""}
      </div>

      ${state.waraqSub === "arxiv" ? `
        <div class="row-between">
          <div class="chip-row">
            ${["cs.AI", "cs.CL", "cs.LG", "cs.DC", "cs.SE"].map((c) => `<button class="chip ${state.arxivCat === c ? "active" : ""}" data-acat="${c}">${c.toUpperCase()}</button>`).join("")}
          </div>
          <div style="display:flex;gap:6px;">
            <input id="arxivQueryInput" class="eink-input" placeholder="SEARCH ARXIV (MCP, AGENTS)..." />
            <button class="btn btn-sm btn-inv" id="arxivSearchBtn" type="button">GO</button>
          </div>
        </div>` : ""}

      ${state.waraqSub === "specs" ? `
        <div class="hud-card">
          <div class="hud-head"><span>LOAD ANY GITHUB MARKDOWN / RFC / AZURE DOC</span><span>1-BIT MERMAID READY</span></div>
          <div class="hud-body" style="display:flex;gap:8px;flex-wrap:wrap;">
            <input id="customSpecUrl" class="eink-input" style="flex:1;min-width:260px;" placeholder="https://github.com/owner/repo/blob/main/README.md" />
            <button class="btn btn-inv" id="loadCustomSpecBtn" type="button">FETCH &amp; READ ▸</button>
          </div>
        </div>` : ""}

      <div class="grid-2">
        ${state.waraqSub === "hf"
          ? (state.hfPapers.length ? state.hfPapers.map((p, i) => paperCard(p, i)).join("") : `<div class="hud-card" style="grid-column:1/-1;"><div class="hud-body mono">LOADING HUGGING FACE DAILY PAPERS...</div></div>`)
          : state.waraqSub === "arxiv"
          ? (state.arxivPapers.length ? state.arxivPapers.map((p, i) => paperCard(p, i)).join("") : `<div class="hud-card" style="grid-column:1/-1;"><div class="hud-body mono">LOADING ARXIV ${state.arxivCat.toUpperCase()}...</div></div>`)
          : state.specs.map((s, i) => paperCard(s, i)).join("")}
      </div>`;
  }

  function renderKitabTab() {
    const shelf = state.books.length > 0
      ? state.books
      : (state.dismissedSampleBook ? [] : [BUILTIN_SAMPLE_BOOK]);
    return `
      <div class="dropzone" id="kitabDropzone">
        <div class="mono" style="font-size:13px;font-weight:800;letter-spacing:0.8px;margin-bottom:6px;">
          📖 DROP E-BOOKS HERE OR CLICK TO OPEN — EPUB · PDF · MOBI · PRC · AZW · FB2 · HTML · MD · TXT
        </div>
        <p class="sans" style="font-size:13px;color:var(--ink-2);margin-bottom:10px;">
          100% local &amp; offline warm yellowish E-Ink reader with chapter TOC, 2-column book spread, keyboard page turns (← / →), and Markdown Vault notes.
        </p>
        <button class="btn btn-inv" id="kitabBrowseBtn" type="button">+ ADD BOOKS FROM COMPUTER</button>
      </div>

      <div class="row-between mono" style="font-size:11px;font-weight:700;">
        <span>YOUR WARM E-INK BOOKSHELF (${shelf.length})</span>
        <span style="color:var(--muted);">PERSISTED LOCALLY ON THIS DEVICE</span>
      </div>

      <div class="grid-3">
        ${shelf.length === 0
          ? `<div class="hud-card" style="grid-column:1/-1;"><div class="hud-body" style="text-align:center;padding:20px;">
              <div class="mono" style="font-weight:700;margin-bottom:6px;">BOOKSHELF IS EMPTY</div>
              <p class="sans" style="font-size:13.5px;color:var(--ink-2);margin-bottom:10px;">Drop any EPUB, PDF, MOBI, PRC, AZW, FB2, HTML, Markdown, or TXT file above—or open Project Gutenberg in VAULT.</p>
              <button class="btn btn-sm" id="restoreSampleBookBtn" type="button">+ RESTORE SAMPLE GUIDE</button>
            </div></div>`
          : shelf.map((b) => {
              const chCnt = b.format === "PDF" ? "WARM PDF VIEWER" : `${(b.chapters || []).length} CHAPTERS`;
              return `
                <div class="hud-card">
                  <div class="hud-head">
                    <span>${esc(b.format)}</span>
                    <span>${chCnt}</span>
                  </div>
                  <div class="hud-body" style="display:flex;flex-direction:column;gap:8px;">
                    <h3 class="entry-title">${esc(b.title)}</h3>
                    <div class="mono" style="font-size:10px;color:var(--muted);">${esc(b.author || "Local E-Book")}</div>
                    <div class="row-between" style="margin-top:6px;">
                      <button class="btn btn-sm btn-inv" data-open-book="${esc(b.id)}" type="button">READ BOOK ▸</button>
                      <button class="btn btn-sm" data-del-book="${esc(b.id)}" type="button">⌫ DELETE</button>
                    </div>
                  </div>
                </div>`;
            }).join("")}
      </div>`;
  }

  function renderVaultTab() {
    const savedArts = state.articles.filter((a) => state.savedIds.has(a.id) || state.notesMap[a.id]);
    const filteredPortals = DATA.webPortals.filter((p) => {
      const q = state.portalFilter.trim().toLowerCase();
      return !q || p.name.toLowerCase().includes(q) || p.notes.toLowerCase().includes(q) || p.categoryLabel.toLowerCase().includes(q);
    });

    return `
      <div class="row-between">
        <div class="chip-row">
          <button class="chip ${state.vaultSub === "opds" ? "active" : ""}" data-vsub="opds">OPDS CATALOGS (${DATA.opdsCatalogs.length})</button>
          <button class="chip ${state.vaultSub === "saved" ? "active" : ""}" data-vsub="saved">SAVED (${savedArts.length})</button>
          <button class="chip ${state.vaultSub === "portals" ? "active" : ""}" data-vsub="portals">69 PORTALS</button>
          <button class="chip ${state.vaultSub === "settings" ? "active" : ""}" data-vsub="settings">VAULT &amp; SETTINGS</button>
        </div>
        ${isMacNative() ? `<button class="btn btn-sm btn-inv" id="openMacVaultBtn" type="button">OPEN ~/Documents/QalamVault ↗</button>` : ""}
      </div>

      ${state.vaultSub === "opds" ? renderOpdsSection() : ""}

      ${state.vaultSub === "saved" ? `
        <div class="grid-2">
          ${savedArts.length === 0
            ? `<div class="hud-card" style="grid-column:1/-1;"><div class="hud-body mono">NO SAVED ARTICLES YET — STAR ANY ARTICLE IN TODAY BRIEF TO PIN IT HERE.</div></div>`
            : savedArts.map((a) => `
                <div class="entry-card" data-open-art="${esc(a.id)}">
                  <span class="tag tag-inv">${esc(a.domain)}</span>
                  <h3 class="entry-title">${esc(a.title)}</h3>
                  <p class="entry-summary sans">${esc(state.notesMap[a.id] ? "✎ " + state.notesMap[a.id] : a.summary)}</p>
                </div>`).join("")}
        </div>` : ""}

      ${state.vaultSub === "portals" ? `
        <input id="portalFilterInput" class="eink-input" value="${esc(state.portalFilter)}" placeholder="FILTER 69 CURATED PORTALS (AZURE, QURAN, GHAZALI, OPENITI, IBN ARABI)..." />
        <div class="grid-3">
          ${filteredPortals.map((p) => `
            <div class="hud-card">
              <div class="hud-head"><span>${esc(p.domain)}</span><span>PORTAL</span></div>
              <div class="hud-body" style="display:flex;flex-direction:column;gap:6px;">
                <strong style="font-size:15px;">${esc(p.name)}</strong>
                <p class="sans" style="font-size:12.5px;color:var(--ink-2);">${esc(p.notes)}</p>
                <a class="btn btn-sm" href="${esc(p.url)}" target="_blank" rel="noopener">OPEN ↗</a>
              </div>
            </div>`).join("")}
        </div>` : ""}

      ${state.vaultSub === "settings" ? `
        <div class="grid-2">
          <div class="hud-card">
            <div class="hud-head"><span>BYO MICROSOFT FOUNDRY / AZURE AI (OPTIONAL)</span><span>LOCAL ONLY</span></div>
            <div class="hud-body" style="display:flex;flex-direction:column;gap:8px;">
              <input id="aiEndpointIn" class="eink-input" value="${esc(state.byoAi.endpoint)}" placeholder="https://<project>.services.ai.azure.com" />
              <input id="aiModelIn" class="eink-input" value="${esc(state.byoAi.model)}" placeholder="Model or deployment (e.g. gpt-5)" />
              <input id="aiKeyIn" class="eink-input" type="password" value="${esc(state.byoAi.apiKey)}" placeholder="API Key (stored strictly on this device)" />
              <button class="btn btn-inv" id="saveSettingsBtn" type="button">SAVE SETTINGS</button>
            </div>
          </div>
          <div class="hud-card">
            <div class="hud-head"><span>MARKDOWN VAULT &amp; KEYBOARD SHORTCUTS</span><span>OBSIDIAN READY</span></div>
            <div class="hud-body sans" style="font-size:13.5px;display:flex;flex-direction:column;gap:8px;">
              <p><strong>Vault Path:</strong> ${isMacNative() ? "<code>~/Documents/QalamVault/</code> (writes natively on Mac!)" : "Downloads clean YAML-frontmatter <code>.md</code> files."}</p>
              <p><strong>Keyboard Page Turns:</strong> <code>←</code> / <code>→</code>, <code>J</code> / <code>K</code>, or <code>Space</code> in Reader · <code>Esc</code> to close.</p>
              <button class="btn" id="exportOpmlBtn" type="button">↓ EXPORT ALL 58 FEEDS AS OPML</button>
            </div>
          </div>
        </div>` : ""}`;
  }

  function renderOpdsSection() {
    if (!state.opdsCatalog) {
      return `
        <div class="grid-3">
          ${DATA.opdsCatalogs.map((cat) => `
            <div class="hud-card">
              <div class="hud-head"><span>${esc(cat.protocol)}</span><span>${cat.requiresAuth ? "PATRON/AUTH" : "OPEN"}</span></div>
              <div class="hud-body" style="display:flex;flex-direction:column;gap:7px;">
                <h3 class="entry-title">${esc(cat.name)}</h3>
                <p class="sans" style="font-size:12.5px;color:var(--ink-2);">${esc(cat.notes)}</p>
                <button class="btn btn-sm btn-inv" data-open-opds="${esc(cat.id)}" type="button">BROWSE CATALOG ▸</button>
              </div>
            </div>`).join("")}
        </div>`;
    }
    const page = state.opdsStack[state.opdsStack.length - 1];
    return `
      <div class="row-between">
        <div style="display:flex;gap:8px;align-items:center;">
          <button class="btn btn-sm" id="opdsBackBtn" type="button">◂ BACK</button>
          <strong class="mono">${esc(page ? page.title : state.opdsCatalog.name)}</strong>
        </div>
        <button class="btn btn-sm" id="opdsCloseBtn" type="button">ALL CATALOGS</button>
      </div>
      ${state.opdsLoading ? `<div class="hud-card"><div class="hud-body mono">LOADING OPDS CATALOG...</div></div>` : `
        <div class="grid-2">
          ${(page?.entries || []).slice(0, 24).map((e, i) => `
            <div class="hud-card">
              <div class="hud-body" style="display:flex;flex-direction:column;gap:6px;">
                <h3 class="entry-title">${esc(e.title)}</h3>
                ${e.authors ? `<div class="mono" style="font-size:10px;color:var(--muted);">${esc(e.authors)}</div>` : ""}
                ${e.summary ? `<p class="entry-summary sans">${esc(e.summary)}</p>` : ""}
                <div style="display:flex;gap:6px;flex-wrap:wrap;margin-top:4px;">
                  ${(e.acq || []).slice(0, 2).map((a) =>
                    a.label === "EPUB"
                      ? `<button class="btn btn-sm btn-inv" data-opds-kitab="${esc(e.title)}|${esc(a.href)}" type="button">📖 READ EPUB IN KITAB</button>`
                      : `<a class="btn btn-sm btn-inv" href="${esc(a.href)}" target="_blank" rel="noopener">↓ ${esc(a.label)}</a>`
                  ).join("")}
                  ${e.navUrl ? `<button class="btn btn-sm" data-opds-nav="${esc(e.navUrl)}" type="button">OPEN SECTION ▸</button>` : ""}
                </div>
              </div>
            </div>`).join("")}
        </div>`}`;
  }

  // ---------- Main Render + Event Binding ----------

  function render() {
    updateHeaderClock();
    document.querySelectorAll(".nav-tab").forEach((t) => {
      t.classList.toggle("active", t.dataset.tab === state.activeTab);
    });

    const host = document.getElementById("workspaceInner");
    switch (state.activeTab) {
      case "today": host.innerHTML = renderTodayTab(); break;
      case "astrolb": host.innerHTML = renderAstrolbTab(); break;
      case "bayan": host.innerHTML = renderBayanTab(); break;
      case "waraq": host.innerHTML = renderWaraqTab(); break;
      case "kitab": host.innerHTML = renderKitabTab(); break;
      case "vault": host.innerHTML = renderVaultTab(); break;
    }
    bindDynamicEvents();
  }

  function bindDynamicEvents() {
    const host = document.getElementById("workspaceInner");

    // Today Brief actions
    const syncBtn = document.getElementById("todaySyncBtn") || document.getElementById("emptySyncBtn");
    if (syncBtn) syncBtn.onclick = () => syncFeeds();
    const recBtn = document.getElementById("todayRecurateBtn");
    if (recBtn) recBtn.onclick = () => {
      state.dailyBrief = ENG.curateBalancedBrief([...state.articles].sort(() => Math.random() - 0.5), 14);
      persistState();
      render();
      showBanner("FRESH BALANCED DAILY EDITION CURATED");
    };
    host.querySelectorAll("[data-tfilter]").forEach((b) => {
      b.onclick = () => { state.todayFilter = b.dataset.tfilter; render(); };
    });
    host.querySelectorAll("[data-open-art]").forEach((card) => {
      card.onclick = (e) => {
        if (e.target.closest("button")) return;
        const a = state.articles.find((x) => x.id === card.dataset.openArt) || state.dailyBrief.find((x) => x.id === card.dataset.openArt);
        if (a) openMonographReader({ id: a.id, tag: a.domain.replace("_", "·"), title: a.title, meta: `${a.feedName} · ${ENG.relativeAge(a.publishedAt)}`, body: a.bodyText, sourceUrl: a.link, summary: a.summary, rawArticle: a });
      };
    });
    host.querySelectorAll("[data-save-art]").forEach((btn) => {
      btn.onclick = (e) => {
        e.stopPropagation();
        const id = btn.dataset.saveArt;
        if (state.savedIds.has(id)) state.savedIds.delete(id); else state.savedIds.add(id);
        persistState(); render();
      };
    });
    host.querySelectorAll("[data-read-art]").forEach((btn) => {
      btn.onclick = (e) => {
        e.stopPropagation();
        const id = btn.dataset.readArt;
        if (state.readIds.has(id)) state.readIds.delete(id); else state.readIds.add(id);
        persistState(); render();
      };
    });

    // Astrolb actions
    const locBtn = document.getElementById("astrolbLocateBtn");
    if (locBtn) locBtn.onclick = () => detectLocationAndWeather(true);
    const mSel = document.getElementById("astrolbMethodSelect");
    if (mSel) mSel.onchange = () => { state.location.method = mSel.value; persistState(); render(); };
    host.querySelectorAll("[data-wshift]").forEach((b) => {
      b.onclick = () => { state.wisdomOffset += Number(b.dataset.wshift); render(); };
    });
    host.querySelectorAll("[data-wvault]").forEach((b) => {
      b.onclick = () => {
        const doy = Math.floor((Date.now() - new Date(new Date().getFullYear(), 0, 0)) / 86400000);
        const list = b.dataset.wvault === "ayah" ? DATA.ayahs : DATA.hadiths;
        const item = list[(((doy + state.wisdomOffset) % list.length) + list.length) % list.length];
        saveMarkdownToVault("tadabbur", item.reference, `${item.kind}: ${item.reference}`, ["astrolb", item.kind.toLowerCase()], "", `## Arabic\n${item.arabic}\n\n## Translation\n${item.translation}\n\n## Deeper Meaning\n${item.deeperMeaning}\n\n## Contemplative Lens\n${item.contemplativeLens}\n\n## Practice\n${item.dailyPractice}`);
      };
    });
    host.querySelectorAll("[data-fpreset]").forEach((b) => {
      b.onclick = () => { state.focusMin = Number(b.dataset.fpreset); state.focusRemSec = state.focusMin * 60; state.focusRunning = false; render(); };
    });
    const ftBtn = document.getElementById("focusToggleBtn");
    if (ftBtn) ftBtn.onclick = () => { state.focusRunning = !state.focusRunning; render(); };
    const frBtn = document.getElementById("focusResetBtn");
    if (frBtn) frBtn.onclick = () => { state.focusRunning = false; state.focusRemSec = state.focusMin * 60; render(); };

    // Bayan actions
    host.querySelectorAll("[data-bsub]").forEach((b) => {
      b.onclick = () => { state.bayanSub = b.dataset.bsub; state.inspectedWord = ""; render(); };
    });
    const bSearch = document.getElementById("bayanSearchInput");
    if (bSearch) bSearch.oninput = () => { state.bayanSearch = bSearch.value; render(); document.getElementById("bayanSearchInput")?.focus(); };
    const clrRoot = document.getElementById("clearRootBtn");
    if (clrRoot) clrRoot.onclick = () => { state.inspectedWord = ""; state.inspectedRoot = null; render(); };
    const backS = document.getElementById("bayanBackSurah");
    if (backS) backS.onclick = () => { state.bayanSurahNum = null; state.inspectedWord = ""; render(); };
    host.querySelectorAll("[data-arword]").forEach((el) => {
      el.onclick = () => {
        state.inspectedWord = el.dataset.arword;
        state.inspectedRoot = ENG.lookupArabicRoot(el.dataset.arword, DATA.roots);
        render();
      };
    });
    host.querySelectorAll("[data-open-surah]").forEach((el) => {
      el.onclick = async () => {
        const num = Number(el.dataset.openSurah);
        state.bayanSurahNum = num;
        render();
        const existing = state.bayanVersesCache[String(num)];
        if (!existing || !existing.some((v) => v.urduTranslation)) {
          await fetchSurahFromQuranCom(num, state.bayanUrduId, state.bayanTafsirId);
        }
      };
    });
    const tUr = document.getElementById("toggleBayanUrdu");
    if (tUr) tUr.onclick = () => { state.bayanShowUrdu = !state.bayanShowUrdu; render(); };
    const tEn = document.getElementById("toggleBayanEn");
    if (tEn) tEn.onclick = () => { state.bayanShowEn = !state.bayanShowEn; render(); };
    host.querySelectorAll("[data-urdu-ed]").forEach((b) => {
      b.onclick = async () => {
        state.bayanUrduId = Number(b.dataset.urduEd);
        if (state.bayanSurahNum) await fetchSurahFromQuranCom(state.bayanSurahNum, state.bayanUrduId, state.bayanTafsirId);
      };
    });
    host.querySelectorAll("[data-tafsir]").forEach((b) => {
      b.onclick = async () => {
        state.bayanTafsirId = Number(b.dataset.tafsir);
        if (state.bayanSurahNum) await fetchSurahFromQuranCom(state.bayanSurahNum, state.bayanUrduId, state.bayanTafsirId);
      };
    });
    host.querySelectorAll("[data-jump-ref]").forEach((b) => {
      b.onclick = async () => {
        const surahNum = Number((b.dataset.jumpRef || "").split(":")[0]);
        if (!surahNum) return;
        state.bayanSurahNum = surahNum;
        render();
        const existing = state.bayanVersesCache[String(surahNum)];
        if (!existing || !existing.some((v) => v.urduTranslation)) {
          await fetchSurahFromQuranCom(surahNum, state.bayanUrduId, state.bayanTafsirId);
        }
      };
    });
    const moreRoots = document.getElementById("loadMoreRootsBtn");
    if (moreRoots) moreRoots.onclick = () => { state.bayanRootsLimit += 60; render(); };
    host.querySelectorAll("[data-tadabbur]").forEach((b) => {
      b.onclick = () => {
        const vk = b.dataset.tadabbur;
        const verses = state.bayanVersesCache[String(state.bayanSurahNum)] || [];
        const v = verses.find((x) => x.verseKey === vk);
        const note = prompt(`Tadabbur reflection for Ayah ${vk}:`);
        if (note && v) {
          saveMarkdownToVault("tadabbur", `surah-${vk.replace(":", "-")}`, `Tadabbur ${vk}`, ["bayan", "quran"], "", `## Arabic\n${v.arabicUthmani}\n\n## Translation\n${v.englishTranslation}\n\n## Reflection\n${note}`);
        }
      };
    });

    // Waraq actions
    host.querySelectorAll("[data-wsub]").forEach((b) => {
      b.onclick = () => {
        state.waraqSub = b.dataset.wsub;
        render();
        if (state.waraqSub === "hf" && state.hfPapers.length === 0) loadHfPapers();
        if (state.waraqSub === "arxiv" && state.arxivPapers.length === 0) loadArxiv(state.arxivCat);
      };
    });
    const refHf = document.getElementById("refreshHfBtn");
    if (refHf) refHf.onclick = () => loadHfPapers();
    host.querySelectorAll("[data-acat]").forEach((b) => {
      b.onclick = () => loadArxiv(b.dataset.acat);
    });
    const axBtn = document.getElementById("arxivSearchBtn");
    if (axBtn) axBtn.onclick = () => loadArxiv(state.arxivCat, document.getElementById("arxivQueryInput")?.value || "");
    const spBtn = document.getElementById("loadCustomSpecBtn");
    if (spBtn) spBtn.onclick = async () => {
      const rawUrl = (document.getElementById("customSpecUrl")?.value || "").trim();
      if (!rawUrl) return;
      const resolved = rawUrl.startsWith("https://github.com/") && rawUrl.includes("/blob/")
        ? rawUrl.replace("https://github.com/", "https://raw.githubusercontent.com/").replace("/blob/", "/")
        : rawUrl;
      try {
        showBanner("LOADING MARKDOWN SPEC...");
        const md = await smartFetchText(resolved);
        const spec = { id: `spec_${Date.now()}`, origin: "SPEC·MD", title: (md.match(/^#\s+(.+)$/m)?.[1] || resolved.split("/").pop()), authors: "GitHub Spec", publishedLabel: "MARKDOWN", summary: md.slice(0, 220), bodyMarkdown: md, sourceUrl: rawUrl };
        state.specs = [spec, ...state.specs];
        openMonographReader({ id: spec.id, tag: "SPEC·MD", title: spec.title, meta: spec.authors, body: md, sourceUrl: rawUrl, summary: spec.summary });
      } catch (err) { showBanner("SPEC ERROR: " + err.message); }
    };
    host.querySelectorAll("[data-wpaper-reflow]").forEach((b) => {
      b.onclick = async () => {
        const [src, idx] = b.dataset.wpaperReflow.split(":");
        const list = src === "hf" ? state.hfPapers : src === "arxiv" ? state.arxivPapers : state.specs;
        const item = list[Number(idx)];
        if (!item) return;
        if (src === "specs") {
          if (item.bodyMarkdown) {
            openMonographReader({ id: item.id, tag: "SPEC·MD", title: item.title, meta: item.authors, body: item.bodyMarkdown, sourceUrl: item.sourceUrl, summary: item.summary });
          } else {
            try {
              showBanner(`FETCHING ${item.title.toUpperCase()}...`);
              const md = await smartFetchText(item.sourceUrl);
              item.bodyMarkdown = md;
              openMonographReader({ id: item.id, tag: "SPEC·MD", title: item.title, meta: item.authors, body: md, sourceUrl: item.sourceUrl, summary: item.summary });
            } catch (e) { showBanner("SPEC FETCH ERROR: " + e.message); }
          }
        } else {
          openArxivOrHfPaper(item, false);
        }
      };
    });
    host.querySelectorAll("[data-wpaper-pdf]").forEach((b) => {
      b.onclick = () => {
        const [src, idx] = b.dataset.wpaperPdf.split(":");
        const list = src === "hf" ? state.hfPapers : state.arxivPapers;
        const item = list[Number(idx)];
        if (item) openArxivOrHfPaper(item, true);
      };
    });

    // KITAB E-Book Shelf actions
    const dz = document.getElementById("kitabDropzone");
    const browseBtn = document.getElementById("kitabBrowseBtn");
    const fileInput = document.getElementById("kitabFileInput");
    if (browseBtn) browseBtn.onclick = (e) => { e.stopPropagation(); fileInput.click(); };
    if (dz) {
      dz.onclick = () => fileInput.click();
      dz.ondragover = (e) => { e.preventDefault(); dz.classList.add("dragover"); };
      dz.ondragleave = () => dz.classList.remove("dragover");
      dz.ondrop = (e) => {
        e.preventDefault();
        dz.classList.remove("dragover");
        if (e.dataTransfer?.files?.length) importBookFiles(e.dataTransfer.files);
      };
    }
    host.querySelectorAll("[data-open-book]").forEach((b) => {
      b.onclick = () => {
        const id = b.dataset.openBook;
        const found = state.books.find((x) => x.id === id) || (id === BUILTIN_SAMPLE_BOOK.id ? BUILTIN_SAMPLE_BOOK : null);
        if (found) openBookInReader(found);
      };
    });
    host.querySelectorAll("[data-del-book]").forEach((b) => {
      b.onclick = async (e) => {
        e.stopPropagation();
        await removeBookById(b.dataset.delBook);
      };
    });
    const restoreBtn = document.getElementById("restoreSampleBookBtn");
    if (restoreBtn) {
      restoreBtn.onclick = () => {
        state.dismissedSampleBook = false;
        persistState();
        render();
      };
    }

    // Vault & OPDS actions
    host.querySelectorAll("[data-vsub]").forEach((b) => {
      b.onclick = () => { state.vaultSub = b.dataset.vsub; render(); };
    });
    const openVaultBtn = document.getElementById("openMacVaultBtn");
    if (openVaultBtn) openVaultBtn.onclick = () => callMacBridge("openVaultFolder").catch(() => {});
    const pFilter = document.getElementById("portalFilterInput");
    if (pFilter) pFilter.oninput = () => { state.portalFilter = pFilter.value; render(); document.getElementById("portalFilterInput")?.focus(); };

    host.querySelectorAll("[data-open-opds]").forEach((b) => {
      b.onclick = async () => {
        const cat = DATA.opdsCatalogs.find((x) => x.id === b.dataset.openOpds);
        if (!cat) return;
        state.opdsCatalog = cat;
        state.opdsStack = [];
        state.opdsLoading = true;
        render();
        await navigateOpds(cat.url);
      };
    });
    const opdsBack = document.getElementById("opdsBackBtn");
    if (opdsBack) opdsBack.onclick = () => {
      if (state.opdsStack.length <= 1) { state.opdsCatalog = null; state.opdsStack = []; }
      else state.opdsStack.pop();
      render();
    };
    const opdsClose = document.getElementById("opdsCloseBtn");
    if (opdsClose) opdsClose.onclick = () => { state.opdsCatalog = null; state.opdsStack = []; render(); };
    host.querySelectorAll("[data-opds-nav]").forEach((b) => {
      b.onclick = () => navigateOpds(b.dataset.opdsNav);
    });
    host.querySelectorAll("[data-opds-kitab]").forEach((b) => {
      b.onclick = () => {
        const [title, href] = b.dataset.opdsKitab.split("|");
        openRemoteEpubInKitab(title, href);
      };
    });

    const saveSetBtn = document.getElementById("saveSettingsBtn");
    if (saveSetBtn) saveSetBtn.onclick = () => {
      state.byoAi = {
        enabled: !!(document.getElementById("aiEndpointIn").value && document.getElementById("aiKeyIn").value),
        endpoint: document.getElementById("aiEndpointIn").value.trim(),
        model: document.getElementById("aiModelIn").value.trim(),
        apiKey: document.getElementById("aiKeyIn").value.trim()
      };
      persistState();
      showBanner("LOCAL SETTINGS SAVED");
    };
    const expOpml = document.getElementById("exportOpmlBtn");
    if (expOpml) expOpml.onclick = () => {
      const xml = `<?xml version="1.0" encoding="UTF-8"?><opml version="2.0"><head><title>QALAM Feeds</title></head><body>` +
        DATA.rssFeeds.map((f) => `<outline type="rss" text="${esc(f.name)}" xmlUrl="${esc(f.feedUrl)}" htmlUrl="${esc(f.website)}"/>`).join("") +
        `</body></opml>`;
      const blob = new Blob([xml], { type: "text/xml" });
      const a = document.createElement("a");
      a.href = URL.createObjectURL(blob);
      a.download = "qalam-feeds.opml";
      a.click();
    };
  }

  async function removeBookById(bookId) {
    const target = state.books.find((x) => x.id === bookId) || (bookId === BUILTIN_SAMPLE_BOOK.id ? BUILTIN_SAMPLE_BOOK : null);
    const label = target ? target.title : "this e-book";
    if (!confirm(`Delete "${label}" from your KITAB bookshelf?`)) return;

    if (bookId === BUILTIN_SAMPLE_BOOK.id) {
      state.dismissedSampleBook = true;
      persistState();
    } else {
      await deleteBookFromShelf(bookId);
      state.books = state.books.filter((x) => x.id !== bookId);
    }

    if (state.reader && state.reader.id === bookId) {
      state.reader = null;
      document.getElementById("readerOverlay").classList.remove("open");
      document.getElementById("readerNotePanel").style.display = "none";
    }
    showBanner(`DELETED FROM KITAB: ${label.toUpperCase()}`);
    render();
  }

  async function fetchSurahFromQuranCom(num, urduId = 234, tafsirId = 160) {
    try {
      const rawV = await smartFetchText(`https://api.quran.com/api/v4/verses/by_chapter/${num}?language=ur&words=false&translations=85,${urduId}&fields=text_uthmani&per_page=300`, { accept: "application/json" });
      const vData = JSON.parse(rawV);
      const tMap = {};
      try {
        const rawT = await smartFetchText(`https://api.quran.com/api/v4/tafsirs/${tafsirId}/by_chapter/${num}?per_page=300`, { accept: "application/json" });
        (JSON.parse(rawT).tafsirs || []).forEach((t) => { tMap[t.verse_key] = ENG.stripHtml(t.text || ""); });
      } catch (_) {}
      state.bayanVersesCache[String(num)] = (vData.verses || []).map((v) => {
        const trs = v.translations || [];
        const enObj = trs.find((t) => t.resource_id === 85);
        const urObj = trs.find((t) => t.resource_id === urduId);
        return {
          surahNumber: num,
          ayahNumber: v.verse_number,
          verseKey: v.verse_key,
          arabicUthmani: v.text_uthmani,
          englishTranslation: ENG.stripHtml(enObj?.text || ""),
          urduTranslation: ENG.stripHtml(urObj?.text || ""),
          tafsirText: tMap[v.verse_key] || ""
        };
      });
      persistState();
      render();
    } catch (e) {
      showBanner("QURAN.COM FETCH FAILED: " + e.message);
    }
  }

  async function navigateOpds(url) {
    state.opdsLoading = true;
    render();
    try {
      const payload = await smartFetchText(url, { accept: "application/atom+xml, application/opds+json, */*" });
      const page = ENG.parseOpds(payload, url);
      state.opdsStack.push(page);
    } catch (e) {
      showBanner("OPDS ERROR: " + e.message);
    }
    state.opdsLoading = false;
    render();
  }

  // ---------- Wire Static Shell & Keyboard Controls ----------

  function init() {
    if (isMacNative()) {
      document.body.classList.add("is-mac-app");
      // Enable native macOS window dragging from any non-interactive area of the topbar & reader bar
      document.querySelectorAll(".topbar, .reader-topbar").forEach((bar) => {
        bar.addEventListener("mousedown", (e) => {
          if (e.button !== 0) return;
          if (e.target.closest("button, input, select, a, label")) return;
          callMacBridge("startWindowDrag").catch(() => {});
        });
      });
    }

    applyShadeAndWarmth();

    document.getElementById("shadeSelect").onchange = (e) => {
      state.shade = e.target.value;
      applyShadeAndWarmth();
    };
    document.getElementById("warmthSlider").oninput = (e) => {
      state.warmth = Number(e.target.value);
      applyShadeAndWarmth();
    };
    document.getElementById("cleanInkBtn").onclick = triggerCleanInk;
    document.getElementById("syncFeedsBtn").onclick = () => syncFeeds();
    document.getElementById("hudBannerClose").onclick = () => document.getElementById("hudBanner").classList.remove("visible");

    document.querySelectorAll(".nav-tab").forEach((tab) => {
      tab.onclick = () => {
        state.activeTab = tab.dataset.tab;
        render();
        if (state.activeTab === "waraq" && state.hfPapers.length === 0) loadHfPapers();
      };
    });

    // Global file input for KITAB
    document.getElementById("kitabFileInput").onchange = (e) => {
      if (e.target.files?.length) importBookFiles(e.target.files);
      e.target.value = "";
    };

    // Reader Overlay Controls
    document.getElementById("readerCloseBtn").onclick = closeReaderOverlay;
    document.getElementById("readerPrevBtn").onclick = () => turnReaderPage(-1);
    document.getElementById("readerNextBtn").onclick = () => turnReaderPage(+1);
    document.getElementById("readerCleanBtn").onclick = triggerCleanInk;
    document.getElementById("readerTocBtn").onclick = () => document.getElementById("readerToc").classList.toggle("open");
    document.getElementById("readerSpreadBtn").onclick = () => {
      state.readerSpread = !state.readerSpread;
      persistState();
      if (state.reader && state.reader.kind !== "pdf") {
        const r = state.reader;
        const chars = state.readerSpread ? 2600 : 1650;
        const content = r.chapters[r.chapterIdx].content;
        const bodyPages = splitTextIntoPages(content, chars).map((txt) => ({ isCover: false, text: txt }));
        r.pages = r.kind === "monograph" ? [r.pages[0], ...bodyPages] : bodyPages;
        r.pageIdx = Math.min(r.pageIdx, Math.max(0, r.pages.length - 1));
      }
      renderReaderOverlay();
    };
    document.getElementById("readerFontMinus").onclick = () => { state.readerSize = Math.max(14, state.readerSize - 2); persistState(); renderReaderOverlay(); };
    document.getElementById("readerFontPlus").onclick = () => { state.readerSize = Math.min(30, state.readerSize + 2); persistState(); renderReaderOverlay(); };
    document.getElementById("readerFontCycle").onclick = () => {
      const order = ["serif", "sans", "mono", "amiri"];
      state.readerFont = order[(order.indexOf(state.readerFont) + 1) % order.length];
      persistState();
      renderReaderOverlay();
    };
    document.getElementById("readerFullBtn").onclick = async () => {
      const r = state.reader;
      if (!r || !r.sourceUrl) return;
      showBanner("FETCHING FULL READABLE ARTICLE...");
      try {
        const html = await smartFetchText(r.sourceUrl, { accept: "text/html,*/*" });
        const d = new DOMParser().parseFromString(html, "text/html");
        d.querySelectorAll("script,style,nav,footer,header,aside,form").forEach((el) => el.remove());
        const main = d.querySelector("article, main, [role='main'], .entry-content") || d.body;
        const text = Array.from(main.querySelectorAll("h1,h2,h3,p,blockquote,pre")).map((el) => {
          const t = el.textContent.replace(/\s+/g, " ").trim();
          if (t.length < 15 && !el.tagName.startsWith("H")) return "";
          return el.tagName === "H2" || el.tagName === "H1" ? `## ${t}` : el.tagName === "H3" ? `### ${t}` : el.tagName === "BLOCKQUOTE" ? `> ${t}` : t;
        }).filter(Boolean).join("\n\n");
        if (text.length > 200) {
          r.chapters = [{ title: r.title, content: text }];
          const chars = state.readerSpread ? 2600 : 1650;
          r.pages = [r.pages[0], ...splitTextIntoPages(text, chars).map((txt) => ({ isCover: false, text: txt }))];
          r.pageIdx = 1;
          renderReaderOverlay();
          showBanner("FULL ARTICLE LOADED");
        }
      } catch (err) { showBanner("FULL FETCH: " + err.message); }
    };
    document.getElementById("readerNoteBtn").onclick = () => {
      const panel = document.getElementById("readerNotePanel");
      const open = panel.style.display === "none";
      panel.style.display = open ? "block" : "none";
      if (open && state.reader) {
        document.getElementById("readerNoteInput").value = state.notesMap[state.reader.id] || "";
        document.getElementById("readerNoteInput").focus();
      }
    };
    document.getElementById("readerNoteCloseBtn").onclick = () => { document.getElementById("readerNotePanel").style.display = "none"; };
    document.getElementById("readerNoteSaveBtn").onclick = () => {
      if (!state.reader) return;
      const val = document.getElementById("readerNoteInput").value.trim();
      state.notesMap[state.reader.id] = val;
      persistState();
      document.getElementById("readerNotePanel").style.display = "none";
      saveMarkdownToVault(state.reader.isBook ? "books" : "daily-brief", state.reader.title, state.reader.title, ["qalam", state.reader.tag.toLowerCase()], state.reader.sourceUrl, `## Margin Note\n${val}\n\n## Excerpt\n${(state.reader.chapters[state.reader.chapterIdx]?.content || "").slice(0, 2000)}`);
      renderReaderOverlay();
    };
    document.getElementById("readerVaultBtn").onclick = () => {
      if (!state.reader) return;
      const note = state.notesMap[state.reader.id] || "";
      const body = (note ? `## Margin Note\n${note}\n\n` : "") + (state.reader.chapters[state.reader.chapterIdx]?.content || "");
      saveMarkdownToVault(state.reader.isBook ? "books" : "daily-brief", state.reader.title, state.reader.title, ["qalam", state.reader.tag.toLowerCase()], state.reader.sourceUrl, body);
    };
    document.getElementById("readerDeleteBookBtn").onclick = () => {
      if (state.reader && state.reader.isBook) removeBookById(state.reader.id);
    };

    // Keyboard Paging (mirrors Boox Go 7 physical page-turn buttons!)
    window.addEventListener("keydown", (e) => {
      if (e.target && ["INPUT", "TEXTAREA", "SELECT"].includes(e.target.tagName)) return;
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "r") {
        e.preventDefault();
        triggerCleanInk();
        return;
      }
      if (state.reader) {
        if (e.key === "Escape") closeReaderOverlay();
        else if (e.key === "ArrowRight" || e.key === "PageDown" || e.key === "j" || e.key === " ") { e.preventDefault(); turnReaderPage(+1); }
        else if (e.key === "ArrowLeft" || e.key === "PageUp" || e.key === "k") { e.preventDefault(); turnReaderPage(-1); }
      }
    });

    // macOS Native Menu Hooks
    window.__qalamMenuCommand = function (cmd, arg) {
      if (cmd === "shade") { state.shade = arg; applyShadeAndWarmth(); }
      else if (cmd === "cleanInk") triggerCleanInk();
      else if (cmd === "sync") syncFeeds();
      else if (cmd === "openBook") { state.activeTab = "kitab"; render(); document.getElementById("kitabFileInput").click(); }
      else if (cmd === "tab") { state.activeTab = arg; render(); }
    };

    // Load persisted KITAB books, start calm clock & focus ticks, and auto-sync if empty
    loadBooksFromShelf().then((saved) => {
      state.books = saved.sort((a, b) => (b.addedAt || 0) - (a.addedAt || 0));
      render();
    });

    detectLocationAndWeather(false);
    if (state.dailyBrief.length === 0) syncFeeds();

    setInterval(() => {
      updateHeaderClock();
      if (state.focusRunning && state.focusRemSec > 0) {
        state.focusRemSec = Math.max(0, state.focusRemSec - 1);
        if (state.focusRemSec === 0) {
          state.focusRunning = false;
          triggerCleanInk();
          showBanner("FOCUS BLOCK COMPLETE — ALHAMDULILLAH");
        }
        if (state.activeTab === "astrolb") render();
      }
    }, 1000);

    // Register Service Worker on Web (skip file:// inside macOS bundle)
    if (!isMacNative() && "serviceWorker" in navigator && location.protocol.startsWith("http")) {
      navigator.serviceWorker.register("./sw.js").catch(() => {});
    }

    render();
  }

  init();
})();
