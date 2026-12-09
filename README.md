<div align="center">

# ◈ QALAM E-Ink Droid

**A futuristic, zero-animation, stark monochrome Android E-Ink suite crafted for the BOOX Go 7 (300 ppi Carta 1300) and Android 8+ e-readers.**

[![Android Suite CI](https://github.com/saadmsft/qalam-eink-droid/actions/workflows/android-ci.yml/badge.svg)](https://github.com/saadmsft/qalam-eink-droid/actions/workflows/android-ci.yml)
[![Release v1.0.0](https://img.shields.io/github/v/release/saadmsft/qalam-eink-droid?style=flat-square&color=000000)](https://github.com/saadmsft/qalam-eink-droid/releases/tag/v1.0.0)
[![GitHub Pages](https://img.shields.io/badge/showcase-GitHub_Pages-000000?style=flat-square)](https://saadmsft.github.io/qalam-eink-droid/)
[![License: MIT](https://img.shields.io/badge/license-MIT-000000?style=flat-square)](LICENSE)
[![BOOX Go 7](https://img.shields.io/badge/device-BOOX_Go_7_%7C_Carta_1300-000000?style=flat-square)](https://saadmsft.github.io/qalam-eink-droid/)

**[Live Showcase & Direct Boox Downloads →](https://saadmsft.github.io/qalam-eink-droid/)** &nbsp;·&nbsp; **[Release APKs (v1.0.0) →](https://github.com/saadmsft/qalam-eink-droid/releases/tag/v1.0.0)**

</div>

---

## Why QALAM E-Ink Droid?

Most Android apps treat E-Ink tablets like slow phones—full of animations, gray ripple ghosts, kinetic scroll blur, and low-contrast UI chrome. **`qalam-eink-droid`** treats a 7" Carta display as a **calm, high-contrast physical instrument**:

- **Zero animations, zero ripples, pure 1-bit contrast** (`#000000` ink on `#FFFFFF` paper + Obsidian Dark invert)
- **Native BOOX Go 7 physical page-turn buttons** across every app (works in both *Page Turn* and *Volume* button modes)
- **True `TextMeasurer` book pagination** — zero clipped lines across page turns
- **Shared `:core-eink` Jetpack Compose library** so other Android developers can build crisp Boox apps in minutes
- **Unified local Markdown Vault** (`Documents/QalamVault/`) — every margin note, *tadabbur* reflection, and paper critique exports as plain YAML-frontmatter Markdown ready for **Obsidian** or **Git**

## Applications in the Suite

| App | Package ID | Direct APK | Purpose |
|---|---|---|---|
| **◈ QALAM** (`:app-qalam`) | `com.qalam.einkreader` | [v2.0.0 APK](https://github.com/saadmsft/qalam-eink-droid/releases/download/v1.0.0/01-Qalam-v2.0.0-boox.apk) | Daily Intelligence Brief across 58 curated RSS/Atom feeds (Microsoft/Azure AI, AI Research, Systems, Islam & Sufism), offline Executive Briefs, true `TextMeasurer` book pagination, live OPDS 1.0/2.0 catalog browser, Android Share-Sheet clipper, Markdown Vault export, optional BYO Microsoft Foundry/Azure OpenAI digests, and Amiri Arabic typography. |
| **◎ ASTROLB** (`:app-astrolb`) | `com.qalam.astrolb` | [v1.0.0 APK](https://github.com/saadmsft/qalam-eink-droid/releases/download/v1.0.0/02-Astrolb-v1.0.0-boox.apk) | Ambient E-Ink Celestial Desk HUD: live procedural 1-bit solar arc & lunar phase astrolabe, auto-location offline prayer calculations (Umm al-Qura / MWL / ISNA / Egyptian / Karachi), **Ayah of the Day & Hadith of the Day with deeper classical meaning**, GitHub PR/Notification ticker, Azure Service Health feed, Open-Meteo weather, and calm Deep-Work focus timer. |
| **❖ BAYAN** (`:app-bayan`) | `com.qalam.bayan` | [v1.0.0 APK](https://github.com/saadmsft/qalam-eink-droid/releases/download/v1.0.0/03-Bayan-v1.0.0-boox.apk) | Interlinear Qur'an & Classical Sufi Reader: all 114 Surahs cached offline on demand via Quran.com API v4 with selectable Tafsir, **interactive Arabic Triliteral Root-Weave Microscope** (tap Arabic words to inspect roots & semantic families), classical Al-Ghazali / Ibn Arabi / Rumi / Ibn Ata'illah anthology, local `.md`/`.txt` import, and Tadabbur Markdown notes. |
| **▣ WARAQ** (`:app-waraq`) | `com.qalam.waraq` | [v1.0.0 APK](https://github.com/saadmsft/qalam-eink-droid/releases/download/v1.0.0/04-Waraq-v1.0.0-boox.apk) | AI Architect Paper & Spec Reflower: live **Hugging Face Daily Papers** feed & **arXiv** search (`cs.AI`/`cs.CL`/`cs.LG`/`cs.DC`) with single-column HTML reflow AND one-tap PDF download into `Downloads/QalamPapers/` (for Boox NeoReader), GitHub Markdown/RFC/Azure Docs reader, and a **native 1-bit E-Ink vector renderer for Mermaid flowcharts & sequence diagrams**. |
| **△ MIHRAB** (`:app-mihrab`) | `com.qalam.mihrab` | [v1.0.0 APK](https://github.com/saadmsft/qalam-eink-droid/releases/download/v1.0.0/05-Mihrab-v1.0.0-boox.apk) | Minimalist Monochrome Boox Home Launcher (`CATEGORY_HOME` or standalone app): Swiss-grid + Islamic-geometry shell with clock, Hijri date, next prayer countdown, 2×2 QALAM Suite command dock, pinnable Boox apps, paginated A–Z drawer navigable via physical side buttons, and one-tap `[◈ CLEAN INK]` ghosting purge. |

## Screenshots

| QALAM Daily Brief | ASTROLB Celestial HUD | BAYAN Root-Weave |
|---|---|---|
| ![QALAM](docs/screenshots/01-qalam-daily.png) | ![ASTROLB](docs/screenshots/02-astrolb-hud.png) | ![BAYAN](docs/screenshots/03-bayan-quran.png) |

| WARAQ HF Papers | WARAQ 1-Bit Mermaid | MIHRAB Launcher |
|---|---|---|
| ![WARAQ HF](docs/screenshots/04-waraq-hf-papers.png) | ![WARAQ Mermaid](docs/screenshots/04b-waraq-mermaid.png) | ![MIHRAB](docs/screenshots/05-mihrab-launcher.png) |

## Shared `:core-eink` Library

Other E-Ink developers can reuse `:core-eink` directly in their own Jetpack Compose projects:
- `QalamEInkTheme` + `NoRippleIndication` (pure `#FFFFFF`/`#000000` Paper & Obsidian themes with zero gray ripple ghosting)
- Bundled SIL-OFL **Amiri** scholarly Arabic typeface (`AmiriFontFamily`)
- `BooxKeyDispatcher` (intercepts both Boox *Page Turn* and *Volume* side-button modes)
- `EInkPaginator` (exact viewport pagination via Compose `TextMeasurer` with zero clipped lines)
- `PrayerAndAstroEngine` + `HijriCalendar` + Boox-smart `LocationResolver` (Android Location + Wi-Fi IP geolocation fallback)
- `MarkdownVault` (`Documents/QalamVault/`) & optional local-only `FoundryAiClient` (BYO Microsoft Foundry / Azure OpenAI)

## Building from Source

Requires **JDK 17** and **Android SDK 35**.

```bash
# Run unit tests across all 6 modules
./gradlew testDebugUnitTest

# Build debug APKs for all 5 apps
./gradlew assembleDebug

# (Optional) Create a local gitignored release keystore and build signed release APKs
./scripts/generate-keystore.sh
./gradlew assembleRelease
```

## Installing on a BOOX Go 7

### Option 1 — Direct Download on Your Boox (No PC Needed)
Open **[https://saadmsft.github.io/qalam-eink-droid/](https://saadmsft.github.io/qalam-eink-droid/)** directly in **BOOX NeoBrowser** and tap any APK button to install.

### Option 2 — One-Command USB-C / ADB Deploy
1. On your Boox Go 7: **Settings → System Settings → Enable USB Debugging**, connect USB-C, and accept the RSA prompt.
2. Run:
   ```bash
   ./scripts/install-all-boox.sh release
   ```

### Option 3 — BOOXDrop (Wireless)
Open **BOOXDrop** on your Boox Go 7, upload any APK from the [v1.0.0 Release](https://github.com/saadmsft/qalam-eink-droid/releases/tag/v1.0.0), and tap it in Boox **Storage / Downloads** to install.

### Recommended BOOX E-Ink Center Settings
- **Refresh Mode:** `Normal` or `Regal` (zero animations are used in any app)
- **Side Buttons:** Either `Page Turn` or `Volume` (intercepted automatically)

## Privacy & Security
- Zero analytics, zero telemetry, zero trackers.
- Optional API keys (GitHub PAT, Microsoft Foundry / Azure OpenAI key) and OPDS credentials are stored strictly in local device `SharedPreferences` and sent only to the endpoint you explicitly configure.
- Release signing keystores and `keystore.properties` are gitignored and never committed.

## License

MIT License — see [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
