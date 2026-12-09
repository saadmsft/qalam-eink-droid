/* QALAM E-Ink Studio — Pure-JS Multi-Format E-Book Engine (KITAB)
 * Supports: EPUB (ZIP + DecompressionStream deflate-raw), MOBI/PRC/AZW (PalmDB + PalmDOC LZ77),
 * PDF (Warm E-Ink Viewer), FB2 (FictionBook XML), HTML, Markdown, and Plain Text.
 * Zero external library dependencies — works 100% offline in macOS WKWebView & Web PWA.
 */

window.QalamEbookEngine = (function () {
  "use strict";

  const textDecoderUtf8 = new TextDecoder("utf-8", { fatal: false });
  const textDecoderLatin1 = new TextDecoder("windows-1252", { fatal: false });

  // ---------- 1. Pure-JS ZIP Reader (Store + Deflate via native DecompressionStream) ----------

  async function inflateRaw(compressedBytes) {
    if (typeof DecompressionStream === "undefined") {
      throw new Error("DecompressionStream unavailable in this browser.");
    }
    const ds = new DecompressionStream("deflate-raw");
    const writer = ds.writable.getWriter();
    writer.write(compressedBytes);
    writer.close();
    const out = await new Response(ds.readable).arrayBuffer();
    return new Uint8Array(out);
  }

  async function unzipEntries(arrayBuffer) {
    const view = new DataView(arrayBuffer);
    const bytes = new Uint8Array(arrayBuffer);

    // Find End of Central Directory (0x06054b50) scanning backward up to 65KB
    let eocdOffset = -1;
    const minSearch = Math.max(0, bytes.length - 65557);
    for (let i = bytes.length - 22; i >= minSearch; i--) {
      if (view.getUint32(i, true) === 0x06054b50) {
        eocdOffset = i;
        break;
      }
    }
    if (eocdOffset < 0) throw new Error("Invalid EPUB/ZIP archive (EOCD not found).");

    const cdCount = view.getUint16(eocdOffset + 10, true);
    const cdOffset = view.getUint32(eocdOffset + 16, true);

    const files = new Map();
    let ptr = cdOffset;
    for (let i = 0; i < cdCount && ptr + 46 <= bytes.length; i++) {
      if (view.getUint32(ptr, true) !== 0x02014b50) break;
      const method = view.getUint16(ptr + 10, true);
      const compSize = view.getUint32(ptr + 20, true);
      const nameLen = view.getUint16(ptr + 28, true);
      const extraLen = view.getUint16(ptr + 30, true);
      const commentLen = view.getUint16(ptr + 32, true);
      const localHeaderOffset = view.getUint32(ptr + 42, true);

      const name = textDecoderUtf8.decode(bytes.subarray(ptr + 46, ptr + 46 + nameLen));
      ptr += 46 + nameLen + extraLen + commentLen;

      if (name.endsWith("/")) continue;

      const lhNameLen = view.getUint16(localHeaderOffset + 26, true);
      const lhExtraLen = view.getUint16(localHeaderOffset + 28, true);
      const dataStart = localHeaderOffset + 30 + lhNameLen + lhExtraLen;
      const slice = bytes.subarray(dataStart, dataStart + compSize);

      files.set(name, { method, slice });
    }

    return {
      async readText(path) {
        const clean = path.replace(/^\/+/, "");
        let entry = files.get(clean);
        if (!entry) {
          const decoded = decodeURIComponent(clean);
          entry = files.get(decoded);
        }
        if (!entry) {
          for (const [k, v] of files.entries()) {
            if (k.toLowerCase() === clean.toLowerCase()) {
              entry = v;
              break;
            }
          }
        }
        if (!entry) return "";
        const raw = entry.method === 0 ? entry.slice : await inflateRaw(entry.slice);
        return textDecoderUtf8.decode(raw);
      },
      listNames() {
        return Array.from(files.keys());
      }
    };
  }

  function resolveZipPath(baseDir, href) {
    const cleanHref = href.split("#")[0].trim();
    if (!baseDir) return cleanHref;
    const stack = baseDir.split("/").filter(Boolean);
    for (const part of cleanHref.split("/")) {
      if (!part || part === ".") continue;
      if (part === "..") stack.pop();
      else stack.push(part);
    }
    return stack.join("/");
  }

  function htmlToCleanBlocks(htmlString) {
    const parser = new DOMParser();
    const doc = parser.parseFromString(htmlString, "text/html");
    doc.querySelectorAll("script, style, noscript, nav, svg").forEach((el) => el.remove());

    const blocks = [];
    const walk = (node) => {
      for (const child of node.children || []) {
        const tag = child.tagName.toLowerCase();
        if (["script", "style", "nav", "svg"].includes(tag)) continue;
        if (tag === "h1" || tag === "h2") {
          const t = child.textContent.replace(/\s+/g, " ").trim();
          if (t) blocks.push("## " + t);
        } else if (tag === "h3" || tag === "h4") {
          const t = child.textContent.replace(/\s+/g, " ").trim();
          if (t) blocks.push("### " + t);
        } else if (tag === "blockquote") {
          const t = child.textContent.replace(/\s+/g, " ").trim();
          if (t) blocks.push("> " + t);
        } else if (tag === "pre") {
          const t = child.textContent.trim();
          if (t) blocks.push("```\n" + t.slice(0, 2000) + "\n```");
        } else if (tag === "p" || tag === "li") {
          const t = child.textContent.replace(/\s+/g, " ").trim();
          if (t) blocks.push(tag === "li" ? "• " + t : t);
        } else if (child.children && child.children.length > 0) {
          walk(child);
        } else {
          const t = child.textContent.replace(/\s+/g, " ").trim();
          if (t.length > 25) blocks.push(t);
        }
      }
    };
    walk(doc.body || doc.documentElement);
    if (blocks.length === 0) {
      const fallback = (doc.body ? doc.body.textContent : "").replace(/\s+/g, " ").trim();
      if (fallback) blocks.push(fallback);
    }
    return blocks.join("\n\n");
  }

  // ---------- 2. EPUB Parser ----------

  async function parseEpub(arrayBuffer, fallbackTitle) {
    const zip = await unzipEntries(arrayBuffer);
    const containerXml = await zip.readText("META-INF/container.xml");
    const parser = new DOMParser();
    const containerDoc = parser.parseFromString(containerXml, "application/xml");
    const rootfile = containerDoc.querySelector("rootfile");
    const opfPath = rootfile ? rootfile.getAttribute("full-path") : "";
    if (!opfPath) throw new Error("EPUB missing META-INF/container.xml rootfile.");

    const opfDir = opfPath.includes("/") ? opfPath.slice(0, opfPath.lastIndexOf("/") + 1) : "";
    const opfXml = await zip.readText(opfPath);
    const opfDoc = parser.parseFromString(opfXml, "application/xml");

    const title = (opfDoc.querySelector("title, dc\\:title")?.textContent || fallbackTitle).trim();
    const author = (opfDoc.querySelector("creator, dc\\:creator")?.textContent || "Unknown Author").trim();

    const manifest = new Map();
    opfDoc.querySelectorAll("manifest > item").forEach((item) => {
      const id = item.getAttribute("id");
      const href = item.getAttribute("href");
      if (id && href) manifest.set(id, href);
    });

    const spineIds = [];
    opfDoc.querySelectorAll("spine > itemref").forEach((ref) => {
      const idref = ref.getAttribute("idref");
      if (idref) spineIds.push(idref);
    });

    const chapters = [];
    for (let i = 0; i < spineIds.length; i++) {
      const href = manifest.get(spineIds[i]);
      if (!href) continue;
      const fullPath = resolveZipPath(opfDir, href);
      const html = await zip.readText(fullPath);
      if (!html || html.trim().length < 20) continue;

      const text = htmlToCleanBlocks(html);
      if (text.trim().length < 20) continue;

      const headingMatch = text.match(/^##\s+(.+)$/m) || text.match(/^###\s+(.+)$/m);
      const chTitle = headingMatch
        ? headingMatch[1].trim().slice(0, 68)
        : `Section ${chapters.length + 1}`;
      chapters.push({ title: chTitle, content: text });
    }

    if (chapters.length === 0) {
      throw new Error("EPUB parsed, but no readable text chapters were found (may be image-only or DRM-protected).");
    }

    return {
      format: "EPUB",
      title,
      author,
      chapters
    };
  }

  // ---------- 3. MOBI / PRC / AZW (DRM-free PalmDB + PalmDOC LZ77) Parser ----------

  function palmDocDecompress(src) {
    const out = [];
    let i = 0;
    while (i < src.length) {
      const b = src[i++];
      if (b === 0x00 || (b >= 0x09 && b <= 0x7f)) {
        out.push(b);
      } else if (b >= 0x01 && b <= 0x08) {
        // Copy next b literal bytes
        for (let k = 0; k < b && i < src.length; k++) {
          out.push(src[i++]);
        }
      } else if (b >= 0x80 && b <= 0xbf) {
        // LZ77 distance/length pair across 2 bytes
        if (i >= src.length) break;
        const b2 = src[i++];
        const combined = ((b << 8) | b2) & 0x3fff;
        const distance = combined >> 3;
        const length = (combined & 0x07) + 3;
        if (distance > 0 && distance <= out.length) {
          for (let k = 0; k < length; k++) {
            out.push(out[out.length - distance]);
          }
        }
      } else {
        // 0xC0..0xFF: space + (byte ^ 0x80)
        out.push(0x20);
        out.push(b ^ 0x80);
      }
    }
    return new Uint8Array(out);
  }

  function stripTrailingMobiFlags(recBytes, extraFlags) {
    let end = recBytes.length;
    // Strip variable-length trailing entries for bits 1..15
    for (let bit = 1; bit < 16; bit++) {
      if ((extraFlags & (1 << bit)) !== 0 && end > 0) {
        let size = 0;
        let shift = 0;
        let p = end - 1;
        while (p >= 0 && shift < 28) {
          const v = recBytes[p--];
          size |= (v & 0x7f) << shift;
          shift += 7;
          if ((v & 0x80) !== 0) break;
        }
        if (size > 0 && size <= end) end -= size;
      }
    }
    // Bit 0: multibyte overlap bytes
    if ((extraFlags & 1) !== 0 && end > 0) {
      const overlap = (recBytes[end - 1] & 0x03) + 1;
      if (overlap <= end) end -= overlap;
    }
    return recBytes.subarray(0, end);
  }

  function parseMobi(arrayBuffer, fallbackTitle) {
    const view = new DataView(arrayBuffer);
    const bytes = new Uint8Array(arrayBuffer);
    if (bytes.length < 100) throw new Error("File too small to be a valid MOBI/PRC ebook.");

    const dbName = textDecoderLatin1.decode(bytes.subarray(0, 32)).replace(/\0.*/, "").trim();
    const numRecords = view.getUint16(76, false);
    if (numRecords < 2 || 78 + numRecords * 8 > bytes.length) {
      throw new Error("Invalid PalmDB record table in MOBI file.");
    }

    const offsets = [];
    for (let i = 0; i < numRecords; i++) {
      offsets.push(view.getUint32(78 + i * 8, false));
    }
    offsets.push(bytes.length);

    const rec0Start = offsets[0];
    const rec0End = offsets[1];
    const rec0 = bytes.subarray(rec0Start, rec0End);
    const r0View = new DataView(arrayBuffer, rec0Start, rec0End - rec0Start);

    const compression = r0View.getUint16(0, false);
    const textRecordCount = r0View.getUint16(8, false);
    const encryptionType = r0View.getUint16(12, false);

    if (encryptionType !== 0) {
      throw new Error("This MOBI/AZW file is DRM-encrypted. QALAM KITAB supports DRM-free MOBI/PRC/AZW files.");
    }
    if (compression !== 1 && compression !== 2) {
      throw new Error(`Unsupported MOBI compression type (${compression}). PalmDOC & uncompressed MOBI are supported.`);
    }

    let encoding = 65001; // UTF-8 default
    let fullTitle = dbName || fallbackTitle;
    let extraFlags = 0;

    if (rec0.length >= 132) {
      const magic = textDecoderLatin1.decode(rec0.subarray(16, 20));
      if (magic === "MOBI") {
        const mobiHeaderLen = r0View.getUint32(20, false);
        encoding = r0View.getUint32(28, false);
        const fullNameOff = r0View.getUint32(84, false);
        const fullNameLen = r0View.getUint32(88, false);
        if (fullNameOff > 0 && fullNameLen > 0 && fullNameOff + fullNameLen <= rec0.length) {
          const dec = encoding === 65001 ? textDecoderUtf8 : textDecoderLatin1;
          const candidate = dec.decode(rec0.subarray(fullNameOff, fullNameOff + fullNameLen)).trim();
          if (candidate) fullTitle = candidate;
        }
        if (mobiHeaderLen >= 228 && rec0.length >= 244) {
          extraFlags = r0View.getUint16(242, false);
        }
      }
    }

    const chunks = [];
    const maxRec = Math.min(textRecordCount, numRecords - 1);
    for (let r = 1; r <= maxRec; r++) {
      let recSlice = bytes.subarray(offsets[r], offsets[r + 1]);
      if (extraFlags !== 0) recSlice = stripTrailingMobiFlags(recSlice, extraFlags);
      const decodedBytes = compression === 2 ? palmDocDecompress(recSlice) : recSlice;
      chunks.push(decodedBytes);
    }

    const totalLen = chunks.reduce((acc, c) => acc + c.length, 0);
    const merged = new Uint8Array(totalLen);
    let pos = 0;
    for (const c of chunks) {
      merged.set(c, pos);
      pos += c.length;
    }

    const decoder = encoding === 65001 ? textDecoderUtf8 : textDecoderLatin1;
    const rawHtml = decoder.decode(merged);
    const sections = rawHtml
      .split(/<mbp:pagebreak\s*\/?>/i)
      .map((s) => htmlToCleanBlocks(s))
      .filter((t) => t.trim().length > 20);

    const chapters = sections.length > 0
      ? sections.map((content, idx) => {
          const h = content.match(/^##\s+(.+)$/m) || content.match(/^###\s+(.+)$/m);
          return { title: h ? h[1].trim().slice(0, 64) : `Chapter ${idx + 1}`, content };
        })
      : splitPlainTextIntoChapters(htmlToCleanBlocks(rawHtml));

    return {
      format: "MOBI",
      title: fullTitle,
      author: "MOBI Edition",
      chapters
    };
  }

  // ---------- 4. FB2, HTML, Markdown & Plain Text Parsers ----------

  function parseFb2(text, fallbackTitle) {
    const parser = new DOMParser();
    const doc = parser.parseFromString(text, "application/xml");
    const title = (doc.querySelector("book-title")?.textContent || fallbackTitle).trim();
    const first = doc.querySelector("author > first-name")?.textContent || "";
    const last = doc.querySelector("author > last-name")?.textContent || "";
    const author = `${first} ${last}`.trim() || "FictionBook";

    const sections = Array.from(doc.querySelectorAll("body > section"));
    const chapters = sections.map((sec, idx) => {
      const chTitle = (sec.querySelector(":scope > title")?.textContent || `Chapter ${idx + 1}`)
        .replace(/\s+/g, " ")
        .trim();
      const paras = Array.from(sec.querySelectorAll("p, subtitle, cite"))
        .map((p) => p.textContent.replace(/\s+/g, " ").trim())
        .filter(Boolean);
      return { title: chTitle, content: paras.join("\n\n") };
    }).filter((c) => c.content.length > 10);

    return {
      format: "FB2",
      title,
      author,
      chapters: chapters.length ? chapters : splitPlainTextIntoChapters(doc.documentElement.textContent || "")
    };
  }

  function parseMarkdownOrText(text, fallbackTitle, ext) {
    const clean = text.replace(/\r\n/g, "\n").trim();
    const headingMatch = clean.match(/^#\s+(.+)$/m);
    const title = headingMatch ? headingMatch[1].trim() : fallbackTitle;
    const parts = clean.split(/\n(?=#{1,2}\s+)/);

    if (parts.length > 1) {
      const chapters = parts.map((part, idx) => {
        const h = part.match(/^#{1,2}\s+(.+)$/m);
        return {
          title: h ? h[1].trim().slice(0, 64) : `Section ${idx + 1}`,
          content: part.replace(/^#\s+/m, "## ").trim()
        };
      }).filter((c) => c.content.length > 0);
      return { format: ext.toUpperCase(), title, author: "Local Document", chapters };
    }

    return {
      format: ext.toUpperCase(),
      title,
      author: "Local Document",
      chapters: splitPlainTextIntoChapters(clean)
    };
  }

  function splitPlainTextIntoChapters(text, chunkChars = 9000) {
    const clean = text.trim();
    if (!clean) return [{ title: "Empty Book", content: "No readable text found." }];
    const chapters = [];
    let start = 0;
    while (start < clean.length) {
      let end = Math.min(clean.length, start + chunkChars);
      if (end < clean.length) {
        const brk = clean.lastIndexOf("\n\n", end);
        if (brk > start + 2000) end = brk;
      }
      chapters.push({
        title: `Part ${chapters.length + 1}`,
        content: clean.slice(start, end).trim()
      });
      start = end;
    }
    return chapters;
  }

  // ---------- Unified Entry Point ----------

  async function parseBookFile(fileName, arrayBuffer) {
    const ext = (fileName.split(".").pop() || "txt").toLowerCase();
    const baseTitle = fileName.replace(/\.[^.]+$/, "").replace(/[_-]+/g, " ").trim() || "Untitled Book";

    if (ext === "pdf") {
      const blob = new Blob([arrayBuffer], { type: "application/pdf" });
      return {
        format: "PDF",
        title: baseTitle,
        author: "PDF Document",
        pdfBlobUrl: URL.createObjectURL(blob),
        pdfBytes: new Uint8Array(arrayBuffer),
        chapters: []
      };
    }

    if (ext === "epub") {
      return await parseEpub(arrayBuffer, baseTitle);
    }

    if (ext === "mobi" || ext === "prc" || ext === "azw" || ext === "azw3") {
      return parseMobi(arrayBuffer, baseTitle);
    }

    const decoded = textDecoderUtf8.decode(new Uint8Array(arrayBuffer));
    if (ext === "fb2") {
      return parseFb2(decoded, baseTitle);
    }
    if (ext === "html" || ext === "htm" || ext === "xhtml") {
      return {
        format: "HTML",
        title: baseTitle,
        author: "HTML Document",
        chapters: splitPlainTextIntoChapters(htmlToCleanBlocks(decoded))
      };
    }

    return parseMarkdownOrText(decoded, baseTitle, ext);
  }

  return {
    parseBookFile,
    parseEpub,
    parseMobi,
    parseFb2,
    palmDocDecompress
  };
})();
