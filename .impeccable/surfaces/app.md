---
version: 1
slug: "app"
primary_target: "app"
related_targets: []
---

# CareLink patient app (whole app redesign)

Scope: every patient-app screen in `app/lib`; first expression is Home. Visitor mode: Operate.
Audience and job: Malaysian patients of any age, often unwell, getting from symptoms to a confirmed visit and managing it afterwards.
Constraints (user-pinned): keep the logo, teal as brand colour, screen structure and flows, the 4-tab navigation, and all current copy word for word. Android / Material 3 conventions. Drafting order: approve an HTML mockup of Home before any Dart changes.
Chosen direction: Klinik Appointment Card (decision round 2026-11-09, IMPECCABLE'S PICK).
Decided 2026-11-10: light theme only (no dark mode); stamps are straight and never animated; no motion beyond Material defaults; fonts bundled as assets; real doctor initials on avatars; mockup-only text is sample copy, the app's real wording stays. Clinic web (`clinic-web/`) uses the same visual language as an Operate surface.

## Direction contract

THESIS: Every visit is a card you can hold, set like the appointment slip from the clinic counter: time large, clinic named, status stamped. It refuses the category default of identical white info cards with a coloured pill.

OWN-WORLD: Clinic Mint ground (#E8F1EE), card-stock surfaces (#FAFBF8) outlined by a 1px rule (#D9E2DE), ink #123A3A with #4A6262 secondary. Deep Care Teal (#00756C) carries card header bands and filled buttons; logo teal #009C8F stays on the logo, icons and accents (never under small white text). Atkinson Hyperlegible for all reading; Overpass Mono for times, dates, references and amounts. Status is a straight rubber stamp (amber dashed): teal for confirmed, amber ink for pending, red for missed/rejected.

STORY: The patient sees their next visit at a glance, trusts its status, and knows the one next step: open it, or start triage when unwell.

FIRST VIEWPORT: Greeting and date top-left with initials avatar top-right. Below, the full-width appointment card: teal band ("Upcoming appointment" plus clinic), 34px mono time, day, doctor and specialty, stamp on the right, perforated tear line with notches, stub carrying "Ref CL-…". Then the triage card, then a 2x2 Quick actions grid; Material bottom navigation bar with a pill indicator.

FORM: Klinik Appointment Card, my #1 of 7 grounded candidates, chosen as IMPECCABLE'S PICK over the assigned #6. seed:d8ebe5c8e790ca7a. No signature motion (dropped by the user); the card-and-stub form repeats on details, booking confirmation and payment receipts.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
