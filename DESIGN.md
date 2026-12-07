# DESIGN.md - Nodus Web UI (LPS Gold & Charcoal Edition)

Dial: ENERGY 1 / RHYTHM 2 / MOTION 1

## Product Identity
- Name: Nodus
- Purpose: Hierarchical technical documentation workspace (Book > Chapter > Page > Markdown Object) served alongside the REST API inside one Spring Boot application.
- Visual Language: Institutional Gold & Charcoal documentation portal preserving the Stitch project `5647225072180101508` (`Nodus Engineering Documentation Portal`) layout architecture while adopting the color system of the official LPS (Lembaga Penjamin Simpanan, `https://lps.go.id/`) website.
- Visual Motif: Two-digit monospace table-of-contents numbers (`01`, `02`, `03`) synced with `position`, framed in clean white header/cards (`#FFFFFF`), ivory canvas (`#FAF9F6`), warm sand-stone containers (`#F4F1EA`), signature LPS gold (`#CC9900` structural/CTA, `#7A5600` readable ink), and a dark charcoal footer (`#222222`).

## Color Palette (WCAG AA Verified via contrast-check.py)
### Light Mode (Default - LPS Institutional Gold & Charcoal)
- Base surface: `#FAF9F6`
- Surface low: `#F7F5EF`
- Secondary container / sidebar: `#F4F1EA`
- Elevated neutral container: `#EBE6DA`
- Card / header / input surface: `#FFFFFF`
- Primary text: `#1C1C1C` (17.04:1 on `#FFFFFF`, 16.19:1 on `#FAF9F6`, 15.11:1 on `#F4F1EA`)
- Muted text: `#525252` (7.81:1 on `#FFFFFF`, 7.42:1 on `#FAF9F6`, 6.93:1 on `#F4F1EA`)
- Accent gold (CTA buttons, solid badges, structural stripes & left bars): `#CC9900` with `#1C1C1C` text (6.59:1); hover `#B88900` with `#1C1C1C` text (5.37:1)
- Accent bronze-gold (links, wordmark, eyebrows, active text): `#7A5600` (6.65:1 on `#FFFFFF`, 6.31:1 on `#FAF9F6`, 5.89:1 on `#F4F1EA`, 5.34:1 on `#EBE6DA`); hover `#664700` (8.51:1 on `#FFFFFF`)
- Neutral chip surface / text: `#EBE6DA` / `#333333` (10.15:1)
- Footer surface / body / link: `#222222` / `#CCCCCC` (9.91:1) / `#F0C445` (9.61:1) with `#CC9900` top accent border
- Info badge surface / text: `#E8F0FE` / `#004172` (9.17:1)
- Error surface / text: `#FEF2F2` / `#991B1B` (7.60:1)
- Success surface / text: `#F0FDF4` / `#166534` (6.81:1)
- Borders: `#7A7568` (controls), `#DFD7C4` (delicate dividers)

### Dark Mode (LPS Dark Charcoal & Gold)
- Base surface: `#141413`
- Surface low / footer: `#1A1917`
- Secondary container / sidebar / header: `#1F1E1C`
- Card / input surface: `#282724`
- Primary text: `#F5F5F4` (16.90:1 on `#141413`, 15.27:1 on `#1F1E1C`, 13.69:1 on `#282724`)
- Muted text: `#B8B5AE` (9.01:1 on `#141413`, 8.14:1 on `#1F1E1C`, 7.30:1 on `#282724`, 8.58:1 on `#1A1917`)
- Accent gold: `#EAB308` (9.61:1 on `#141413`, 8.69:1 on `#1F1E1C`, 7.79:1 on `#282724`, 9.16:1 on `#1A1917`, 9.61:1 with `#141413` CTA label); hover `#CA8A04` with `#141413` label (6.27:1)
- Info badge surface / text: `#1A2A3A` / `#93C5FD` (8.11:1)
- Error surface / text: `#2A1616` / `#FCA5A5` (9.03:1)
- Success surface / text: `#132A1B` / `#86EFAC` (10.88:1)
- Borders: `#78716C` (controls), `#434038` (dividers)

## Typography
- Display / Titles (`h1`-`h3`, wordmark, Book/Chapter/Page titles): "Source Serif 4", Georgia, "Times New Roman", serif.
- UI Controls & Body: "Source Sans 3", system-ui, -apple-system, "Segoe UI", sans-serif.
- Metadata, Slugs, Markdown Editor & Index Numbers: "JetBrains Mono", ui-monospace, "Cascadia Mono", Consolas, monospace.

## Breakpoints (3-Stage Responsive Reflow)
- Desktop (`> 1024px`): Fixed-width sidebar navigator (`276px`) + fluid editorial workspace with 2-column control/content grids where appropriate.
- Tablet (`680px - 1024px`): Narrower sidebar (`236px`) + stacked main columns.
- Mobile (`< 680px`): Single-column layout with slide-over drawer (`Menu Book` toggle, `aria-expanded`, `Escape` key close, 44px minimum tap targets, 0 horizontal overflow).

## One-Line Reasons (R-31)
- Color: LPS official gold (`#CC9900`) paired with bronze-gold ink (`#7A5600`), crisp white cards, warm sand-stone containers (`#F4F1EA`), and a charcoal footer (`#222222`) delivers authoritative institutional clarity while passing WCAG AA on every surface.
- Layout: Sidebar grouping (`Book Saya`, `Book Pengguna Lain`, `Pintasan`) paired with two-column owner controls vs ordered lists matches author and reader workflows directly.
- Typography: Serif titles establish book-like hierarchy while sans-serif controls and monospace indices/slugs keep technical details scannable.
- Motion: Subtle hover/focus transitions only (MOTION 1) respecting `prefers-reduced-motion`, with zero looping pulse animations.
- Spacing: Tight editorial metadata strips paired with generous reading padding on content cards create clear visual rhythm (RHYTHM 2).
- Assets: Self-hosted CSS and minimal inline functional SVGs (no render-blocking CDN compiler scripts, no decorative stock art).
