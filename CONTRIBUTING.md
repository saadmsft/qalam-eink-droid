# Contributing to `qalam-eink-droid`

Contributions tailored to E-Ink clarity, Boox/Android e-reader ergonomics, classical Arabic typography, and offline-first workflows are welcome!

## Design Principles
1. **Zero Animations / Zero Ripples:** Always use `QalamEInkTheme` and `NoRippleIndication` from `:core-eink`.
2. **True Pagination Over Kinetic Scrolling:** Use `EInkPaginator` or discrete `EInkPaginationBar` pages hooked into `BooxKeyDispatcher`.
3. **Pure 1-Bit Contrast:** Prefer `#000000` ink on `#FFFFFF` paper (and Obsidian invert) with explicit borders instead of low-contrast pastel grays.
4. **Offline-First & Zero Secrets:** Never commit API keys, tokens, or keystores. Run `./gradlew testDebugUnitTest` before opening a PR.
