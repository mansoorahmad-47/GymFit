# GymFit — UI progress

Phase 3 of the UX/UI workflow (`/uxui-workflow` resumes from here).

- Canvas: [GymFit redesign](https://claude.ai/artifact/VWBrocvcPditPxoAK6QgHF)
- Design system: [GymFit design system](https://claude.ai/artifact/AyjtoJFmByYUT51NGGVdus), installed on the canvas; code copies `design-system.md`, `design-tokens.json`
- Brief: `design-brief.md` (approved 2026-12-13)
- Hero screen: Plan day (Push A)

## Current round

Workflow done. The user approved the screens on 2026-12-13 ("Approve and build"), and the same day all 13 were
built into the app in Jetpack Compose: theme and fonts from the tokens (`ui/theme/Theme.kt`), shared components
(`ui/components/Components.kt`, `Media.kt`), a custom bottom navigation, and every screen and state. Both flavors
build, 23 unit tests pass and lint reports no errors. Not yet checked on a phone, and not committed or released.

Open: realistic exercise clips (Google Flow or the Veo API). The app plays `res/raw/clip_<exercise id>.mp4` when
one exists and falls back to the animated guide otherwise.

Approved set: Home A · Day deck, Methods B · Guided, Plan day C · Craft (+ states), Exercise picker B · By muscle,
Swap sheet B · What's free?, Exercise detail C · Form coach, AI Coach B · Guided builder, and one version each of
Exercises library, Muscle, Plans, Model picker, Settings, Update.

## Picks

- Round 1 · Directions: **C · Up next** (2026-12-13). Built for realistic exercise clips (Google Flow/Veo) and keeps the brand orange; the user preferred it over A · Ledger and B · Anatomy.
- Round 2 · Variations: **C · Craft** (2026-12-13). Most polished version of Up next.
- Round 3 · Critique: all 9 fixes approved and applied.
- Round 4 · System: locked from the fixed Craft screen.
- Home: **A · Day deck** (2026-12-13).
- Methods: **B · Guided** (2026-12-13).
- Exercise picker: **B · By muscle** (2026-12-13).
- Swap sheet: **B · What's free?** (2026-12-13).
- Exercise detail: **C · Form coach** (2026-12-13).
- AI Coach: **B · Guided builder** (2026-12-13).
- Supporting screens: one version each, built in the system.
