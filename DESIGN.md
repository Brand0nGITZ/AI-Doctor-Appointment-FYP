---
name: CareLink
description: Patient app and clinic web that take people from symptoms to a confirmed clinic visit, drawn as the appointment card from the clinic counter.
colors:
  clinic-mint: "#E8F1EE"
  card-stock: "#FAFBF8"
  rule: "#D9E2DE"
  rule-soft: "#E1EAE6"
  ink: "#123A3A"
  ink-secondary: "#4A6262"
  ink-muted: "#5E7474"
  deep-teal: "#00756C"
  logo-teal: "#009C8F"
  teal-wash: "#E3F1EE"
  teal-indicator: "#CDEBE5"
  amber-ink: "#8A5A00"
  amber-wash: "#FFF1D6"
  red-ink: "#B4232C"
  red-wash: "#FBECEC"
  disabled-fill: "#C9D6D2"
typography:
  display:
    fontFamily: "Atkinson Hyperlegible, sans-serif"
    fontSize: "32px"
    fontWeight: 700
  title:
    fontFamily: "Atkinson Hyperlegible, sans-serif"
    fontSize: "22px"
    fontWeight: 700
  app-bar:
    fontFamily: "Atkinson Hyperlegible, sans-serif"
    fontSize: "20px"
    fontWeight: 700
    lineHeight: 1.3
  body-large:
    fontFamily: "Atkinson Hyperlegible, sans-serif"
    fontSize: "16px"
    fontWeight: 400
  body:
    fontFamily: "Atkinson Hyperlegible, sans-serif"
    fontSize: "15px"
    fontWeight: 400
    lineHeight: 1.33
  nav-label:
    fontFamily: "Atkinson Hyperlegible, sans-serif"
    fontSize: "13px"
    fontWeight: 700
  stamp:
    fontFamily: "Atkinson Hyperlegible, sans-serif"
    fontSize: "15px"
    fontWeight: 700
    letterSpacing: "1.6px"
  mono-hero:
    fontFamily: "Overpass Mono, monospace"
    fontSize: "34px"
    fontWeight: 600
  mono:
    fontFamily: "Overpass Mono, monospace"
    fontSize: "14px"
    fontWeight: 600
rounded:
  stamp: "8px"
  control: "12px"
  card: "16px"
  dialog: "18px"
  pill: "999px"
spacing:
  xs: "4px"
  sm: "8px"
  md: "12px"
  lg: "16px"
  xl: "20px"
components:
  button-primary:
    backgroundColor: "{colors.deep-teal}"
    textColor: "#FFFFFF"
    typography: "{typography.body-large}"
    rounded: "{rounded.control}"
    height: "52px"
  button-secondary:
    backgroundColor: "{colors.card-stock}"
    textColor: "{colors.deep-teal}"
    rounded: "{rounded.control}"
    height: "52px"
  button-destructive:
    backgroundColor: "{colors.red-wash}"
    textColor: "{colors.red-ink}"
    rounded: "{rounded.control}"
    height: "52px"
  text-field:
    backgroundColor: "#FFFFFF"
    textColor: "{colors.ink}"
    rounded: "{rounded.control}"
    padding: "16px"
  card:
    backgroundColor: "{colors.card-stock}"
    rounded: "{rounded.card}"
    padding: "16px"
  ticket-band:
    backgroundColor: "{colors.deep-teal}"
    textColor: "#FFFFFF"
    padding: "12px 16px"
  stamp:
    textColor: "{colors.deep-teal}"
    typography: "{typography.stamp}"
    rounded: "{rounded.stamp}"
    padding: "6px 12px"
  pill:
    backgroundColor: "{colors.card-stock}"
    textColor: "{colors.ink}"
    rounded: "{rounded.pill}"
    padding: "11px 18px"
  pill-selected:
    backgroundColor: "{colors.deep-teal}"
    textColor: "#FFFFFF"
    rounded: "{rounded.pill}"
  action-bar:
    backgroundColor: "{colors.card-stock}"
    padding: "14px 20px"
  bottom-nav:
    backgroundColor: "{colors.card-stock}"
    height: "80px"
  bottom-nav-indicator:
    backgroundColor: "{colors.teal-indicator}"
    textColor: "{colors.ink}"
    rounded: "{rounded.pill}"
    height: "32px"
---

# Design System: CareLink

## Overview

**Creative North Star: "Klinik Appointment Card"**

Every visit is a card you can hold, like the appointment slip handed over at a Malaysian clinic counter: the time printed large, the clinic named, the status stamped. The patient may be unwell, older or worried, so each screen shows one thing clearly and one next step.

The world is card stock on a Clinic Mint ground. Cards are outlined by a thin rule. The most important ones (appointments, invoices, receipts, triage results, records) become **tickets**: a deep teal header band, a body, then a perforated tear line with notches above a stub. Status is never a coloured pill. It is a straight, uppercase **stamp** pressed in a single ink.

Two typefaces do all the work. Atkinson Hyperlegible, designed for low-vision readers, carries every word. Overpass Mono carries every number a patient might compare or read out: times, dates, reference numbers, queue numbers and amounts.

The same language runs on the clinic web (`clinic-web/`), which staff use for a full working day. There it is quieter and denser, but uses the same palette, fonts, stamps and buttons.

**Key characteristics**
- Clinic Mint ground, card-stock surfaces, 1px rule borders.
- Tickets with a teal band and a perforated stub for anything a patient might show or keep.
- Straight uppercase stamps for status: teal, amber (dashed) or red.
- Numbers in Overpass Mono, words in Atkinson Hyperlegible.
- Light theme only. No motion beyond Material's default ripples and page transitions.

## Colors

Deep teal ink on mint and card stock. Teal is the one brand voice; amber and red appear only when there is a real state to report.

### Ground and ink
- **Clinic Mint** (`clinic-mint`): the page background and app bar.
- **Card Stock** (`card-stock`): cards, tickets, the action bar, the bottom navigation, dialogs and sheets. Text fields are pure white so they read as places to write.
- **Rule** (`rule`): every card, field and bar border. **Rule Soft** (`rule-soft`) is for dividers inside a card.
- **Ink** (`ink`): headings and primary text. It replaces black everywhere.
- **Ink Secondary** (`ink-secondary`): body copy, subtitles and stub text.
- **Ink Muted** (`ink-muted`): hints and tertiary meta only (4.8:1 on card stock). Never for information the patient needs.

### Teal
- **Deep Teal** (`deep-teal`): ticket bands, filled buttons, teal text, links, focused fields and the teal stamp. Any teal under white text or used as text must be this one.
- **Logo Teal** (`logo-teal`): the logo, large icons and accents only. It is too light for small white text.
- **Teal Wash** (`teal-wash`): icon tiles and the "in consultation" queue state.
- **Teal Indicator** (`teal-indicator`): the selected pill behind the active bottom-nav item and the active clinic-web sidebar item; also the text selection colour.

### Status inks
- **Amber** (`amber-ink` on `amber-wash`): pending, due now, unpaid, low OCR confidence, urgent triage.
- **Red** (`red-ink` on `red-wash`): missed, rejected, cancelled, errors, destructive actions and emergency triage.

### Named rules
**The One Voice Rule.** Teal is the only brand hue. Amber and red are status inks, never decoration.

**The Readable Teal Rule.** Logo teal never sits behind or forms small text. Use deep teal.

## Typography

**Reading:** Atkinson Hyperlegible (Regular, Italic, Bold), bundled in `app/assets/fonts/` and `clinic-web/public/fonts/`. There is no network font loading, so it works offline and on first launch.
**Numbers:** Overpass Mono (variable, 300–700), bundled in the same places.

In Flutter, use `AppType.text(...)` and `AppType.mono(...)` from `app/lib/core/theme/theme.dart`. On the web, use `var(--font)` and `var(--mono)`.

### Hierarchy
- **Display** (700, 32px): rare. Large headings such as the login welcome.
- **Title** (700, 22px): screen headings and ticket headlines.
- **App bar** (700, 20px): `CareLinkAppBar` titles.
- **Body large** (400, 16px): primary reading text, field input and button labels (at 700).
- **Body** (400, 15px): standard body, stub text and card subtitles. **15px is the smallest body size in the app**; reminder text has a hard 14px floor.
- **Nav label** (700, 13px): bottom-navigation labels.
- **Stamp** (700, 15px uppercase, 1.6px tracking; 13px with 1.1px tracking for small stamps).
- **Mono hero** (600, 34px): the appointment time on the home ticket; similar sizes (40px) are used for balances and paid amounts.
- **Mono** (600, 14–16px): dates, references, invoice numbers and amounts in rows.

### Glyph gaps
Atkinson Hyperlegible has no →, ✓ or › characters. Draw them as icons (`Icons.arrow_forward_rounded`, `Icons.check_rounded`, `Icons.chevron_right_rounded`). Never type them into a string.

### Named rules
**The Two Families Rule.** Atkinson for words, Overpass Mono for numbers. No third family.

**The Unit Rule.** When a number has a unit (lab results such as ×10⁹/L), the value goes in mono and the unit sits on its own line beneath, so it never wraps mid-number.

## Layout

The app is a single phone column, at most 390px wide, centred. Pages use a 20px side gutter. Cards use 16px padding. Gaps are 8px between related items, 12px between cards and 16–20px between groups.

The main decision on a form or flow sits in a **pinned action bar** at the bottom of the screen (`CareLinkActionBar`), not at the end of the scroll. The app bar is 56px tall, left-aligned, with a back chevron and an optional trailing action. The bottom navigation is a full-width Material 3 bar with four destinations: Home, Records, Appointments and Profile.

The clinic web uses a left sidebar with the same indicator pill for the active page, and a 12px minimum text size.

## Elevation and depth

Mostly flat. Depth comes from tone (card stock on mint) and the 1px rule.

- **Card lift** (`0 2px 6px rgba(18,58,58,0.06)`): a faint shadow under `CareLinkCard` and tickets so card stock reads as lying on the ground.
- **Alert lift** (Material elevation 3, shadow `rgba(18,58,58,0.2)`): the in-app foreground alert only, because it floats over content.

Buttons, app bars, the nav bar and the action bar have no elevation.

## Shapes

- **8px:** stamps.
- **12px:** buttons, fields, icon tiles, the clinic-web buttons and sidebar items.
- **16px:** cards and tickets.
- **18px:** dialogs.
- **Pill:** filter and tab pills, the nav indicator, the chat composer field.

Borders are 1px rule, except a focused field (2px deep teal), error fields (red ink) and secondary buttons (1px deep teal).

## Components

All shared widgets live in `app/lib/core/widgets/carelink_ui.dart`.

### Ticket (`CareLinkTicket`)
The signature component. A deep teal band (15px bold white title, optional trailing text such as the clinic name; `bandFontSize` up to 22 for the login welcome), a 16px-padded body, then optionally `CareLinkPerforation` (a dashed tear line with semicircle notches cut into both edges) above a stub in 15px secondary ink. The band turns amber when something is due and red for an emergency triage result.

Used on: home's next appointment, booking confirmation, appointment details, login, register steps, invoices, payment complete, outstanding balance, payment history total, triage results, record review and comparison, and reminder heroes.

### Stamp (`CareLinkStamp`, `CareLinkStatusBadge`)
Uppercase, letter-spaced text inside a 2.5px border (1.8px for small) in one ink, with a thin inner ring at 35% opacity. **Always straight; never rotated or animated.** Tones are teal (confirmed, taken, paid), amber (pending, due now, unpaid; drawn with a **dashed** border so it reads as provisional without relying on colour), red (missed, rejected, cancelled) and muted (upcoming, completed). `CareLinkStatusBadge` keeps the older colour-based API and renders a small stamp.

### Buttons
- **Primary** (`CareLinkPrimaryButton`): full width, 52px, deep teal, 16px bold white label, optional leading 20px icon. While loading it shows a 20px white spinner and disables itself.
- **Secondary** (`CareLinkSecondaryButton`): card stock, 1px deep teal outline, deep teal label.
- **Destructive** (`CareLinkDestructiveButton`): red wash, red outline, red label (e.g. "Sign out securely").
- **Text button:** deep teal 15px bold, 48px minimum target. Used for links such as "Why this result" and "Back to sign in", with a chevron icon when it navigates.

### Pinned action bar (`CareLinkActionBar`)
Card stock with a top rule, SafeArea-aware, 20px/14px padding. Holds the screen's one main button.

### Pill (`CareLinkPill`)
Filter and tab choice. Unselected: card stock, rule border, ink label. Selected: deep teal fill, white label. 15px bold, 11×18px padding. Used for appointment tabs, chat history filters and chat quick replies.

### Cards (`CareLinkCard`, `CareLinkInfoCard`)
Card stock, 1px rule, 16px radius, 16px padding, faint card lift. The whole card is the tap target when `onTap` is set. `CareLinkInfoCard` adds a 44px teal-wash icon tile, a title, subtitle, meta line and optional stamp.

### Inputs (`CareLinkTextField`)
Label above, white fill, 1px rule, 12px radius, 16px padding. Focus: 2px deep teal. Error: red ink border with red helper text below. The chat composer is a pill-shaped field with a 52px filled deep teal send button (arrow icon, tooltip "Send symptoms").

### Navigation
- **App bar** (`CareLinkAppBar`): 56px, back chevron (24px icon in a 40×48 target), 20px bold title, on mint.
- **Bottom navigation** (`CareLinkBottomNavigation`): 80px, card stock, top rule. The active item sits on a 32px teal-indicator pill; labels are 13px.

### Avatars
Initials from `carelinkInitials`, which skips titles, so "Dr. Lim Wei Ling" shows "LW". Real doctor initials are always used; never a generic person icon.

### Foreground alert
A card-stock banner with a 1px rule, a 6px deep teal left band, a bell icon, a 16px bold title, 15px body and a deep teal "View" action.

## Clinic web

`clinic-web/src/styles.css` maps the same system onto CSS tokens in `:root`: `--font`, `--mono`, `--deep`/`--teal` (#00756C), `--logo`, `--mint`, `--indicator`, `--line`, `--ink`, `--muted`, `--faint`, `--ground`, `--card`, `--amber`, `--amber-wash`, `--red`, `--red-wash`.

- Primary buttons are deep teal with a 12px radius and no shadow. Secondary buttons have a teal outline. Danger buttons have a red outline on red wash.
- The active sidebar item sits on the indicator pill.
- `.admin-status` and `.queue-status` are stamps, with a dashed amber border for pending.
- KPIs, insight tiles, slot times, queue numbers, line prices and calendar day numbers are in mono.
- The login brand panel is flat deep teal with a dashed ticket outline.
- Nothing is smaller than 12px. Hovers change colour only and never move.

**Known gap:** the sidebar icons are still letter boxes ("D", "A", "QR", "RM", "C"). The design calls for line icons.

## Do's and Don'ts

### Do
- **Do** use the shared `CareLink*` widgets before styling a one-off.
- **Do** use `AppTheme` colours and `AppType` styles; add a named token rather than a new `Color(0x...)` literal. On the web, use the CSS variables.
- **Do** put anything a patient might show at a counter or keep (an appointment, invoice, receipt or result) on a ticket.
- **Do** put times, dates, references and amounts in Overpass Mono.
- **Do** show status as a stamp with a word, never colour alone.
- **Do** pin the main action of a form or flow in `CareLinkActionBar`.

### Don't
- **Don't** rotate or animate stamps, or add motion of any kind beyond Material defaults.
- **Don't** add a dark theme without a full design pass; the system is light only.
- **Don't** put white text on logo teal or use logo teal for text.
- **Don't** type →, ✓ or › into strings; Atkinson Hyperlegible has no glyph for them.
- **Don't** go below 15px for body text in the app or 12px on the clinic web.
- **Don't** load fonts from the network; they are bundled.
- **Don't** bring back coloured pill badges, navy or slate text, or Poppins/Outfit/Inter.
