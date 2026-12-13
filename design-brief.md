# GymFit — Design brief

Handoff for phase 3 (UI) of the UX/UI workflow. Phases 1–2 were skipped at the user's request: this brief is
derived from GymFit v1.0.2 as it exists, and the items marked *(assumption)* need the user's sign-off.

## Product

GymFit is an Android app for people who train in a gym. It lets them pick a training method (Push Pull Legs,
Upper/Lower, single-muscle split, Arnold split, full body or custom), choose the exercises and machines for every
day of it (Push A, Pull B, Legs A…), and see for each exercise how to do it (animated demonstration) and which
muscles it trains (front/back body map). It suggests replacements for any exercise, and an AI coach (the user's
own ChatGPT, Claude, Gemini or Azure key) can build a whole plan or answer training questions. It updates itself
from GitHub Releases; a Google Play version is planned.

**Problem statement:** Gym-goers following a split need a way to build their weekly plan from the right exercises
and perform each one correctly, because exercise lists alone don't show the movement, the target muscles or what
to do when a machine is taken.

## Primary user and context of use

- Gym-goer, beginner to intermediate, training 3–6 days a week on a split (PPL is the most common). *(assumption)*
- Two contexts:
  - **Planning** — at home, relaxed, a few minutes: choosing a method, picking exercises per day, asking the AI.
  - **In the gym** — standing between sets, phone in one hand, sweaty, distracted, often poor signal: looks up
    today's exercises, checks form and target muscles, swaps an exercise when equipment is busy.
- Android phones, portrait, one-handed use; both light and dark environments (dark-first for the gym) *(assumption)*.

## Concept and mental model

"My plan, day by day." A plan is a week of named days; each day is an ordered list of exercises with sets × reps.
Every exercise is a card you can open to see the movement and the muscles. The library and the AI are ways to
fill the days.

## Core jobs and condensed flows

1. **Set up a plan** (key) — Home → *Create plan* → pick a method (cards with its days) → name it, optionally start
   with recommended exercises → plan opens on day 1.
   Alt: *Ask AI* → plan builder (method, goal, level, equipment, time, priorities, injuries) → preview → save.
2. **Fill a day with exercises** (key) — plan → day tab → *Add exercises* → search/filter (fits this day,
   muscle group, equipment) → tap to add/remove → back. Edit sets, reps, rest, note; reorder; remove.
3. **Learn an exercise** (key) — any exercise → detail: looping animation (play/pause, slow, muscles on/off) →
   name, equipment, level → typical sets × reps → body map (primary red, secondary amber) → steps → tips →
   common mistakes → substitutes. *Add to plan* (choose plan and day).
4. **Swap an exercise** (key) — on a plan day, *Replace* → ranked alternatives with a reason ("Same movement ·
   Dumbbell") → tap to swap (sets/reps kept), or browse all.
5. **Explore by muscle** (supporting) — tap a muscle on the body map → exercises that train it (primary, then
   secondary).
6. **Ask the AI coach** (supporting) — chat; choose the model from a chip; *Create plan from this chat*.
7. **Stay updated** (supporting) — banner/notification when a version is available → update screen → install.

Failure paths to design: no plan yet, empty day, no AI key, AI error (key rejected, quota, cut off), no network,
update download failed / needs confirmation.

## Navigation model

Bottom navigation with 5 tabs: **Home · Plans · Exercises · AI Coach · Settings**. Plan editor, exercise picker,
exercise detail, muscle, methods and update screens are pushed on top (back arrow, no bottom bar).

## Screen inventory (journey order)

| Screen | Purpose | Primary action | Content priority | States | Type |
|---|---|---|---|---|---|
| Home | Get to today's training fast | Open current plan / a day | update banner; current plan (days with counts); methods; muscle explorer; AI entry | first launch (no plan) vs returning | Key |
| Methods | Choose how to split the week | Pick a method | method name, tagline, days/week, its days, level, description | — | Key |
| Create plan (dialog) | Name it, recommended exercises on/off | Create | name, toggle, days preview | — | Supporting |
| **Plan day (plan editor)** | See and shape one training day | Add exercises | day tabs; targets; ordered exercise cards (thumbnail, name, sets × reps · rest, muscles, note); per-card swap/edit/reorder/remove; AI notes | empty day (+ use recommended), many exercises | **Key — hero** |
| Exercise picker | Add or replace exercises for a day | Tap to add/remove | search; "fits this day", muscle group, equipment filters; results with added state; info | no results | Key |
| Swap sheet | Replace an exercise | Pick an alternative | ranked alternatives with reason; browse all | — | Key |
| Exercise detail | Learn the movement and muscles | Add to plan | animation + controls; name & tags; typical prescription; body map + muscle pills; steps; tips; mistakes; substitutes | missing animation (fallback) | Key |
| Exercises (library) | Browse all exercises or by muscle | Open an exercise / muscle | tabs By muscle (body map, muscle list with counts) / All (search, category, equipment) | no results | Supporting |
| Muscle | One muscle and its exercises | Open an exercise | name, anatomical name, body map highlight, best exercises, also works it | — | Supporting |
| Plans | Manage plans | Open a plan / New plan | plans with active badge, method, day/exercise counts; set current, duplicate, delete | no plans | Supporting |
| AI Coach | Let AI build a plan or answer | Generate plan / Send | model chip; Plan builder (form → preview → save) / Chat (messages, starters, create plan) | no key, loading, error, cut-off | Key |
| Model picker (sheet) | Choose the AI model | Pick a model | models per provider (Azure: deployments), search, refresh, type a name | loading, none found, error | Supporting |
| Settings | Connect AI, theme, updates | Save & test key | AI providers (key, model, test); theme; updates toggles; about | not connected, testing, error | Supporting |
| Update | Install a new version | Download & install / Install now | installed version; status; release notes; progress | up to date, available, downloading, ready, failed, skipped | Supporting |

## Hero screen

**Plan day (plan editor)** *(recommended — the user can choose Exercise detail instead)*. It is where the core
job happens (deciding what to train each day), it is the screen used in the gym, and it carries the app's
signature elements (exercise visuals, muscles, swaps), so it sets the design language for every other screen.

## UX principles

1. **Today first.** The next thing to train is always one tap from Home.
2. **Show, don't list.** Every exercise appears with its movement and its muscles, not just a name.
3. **Gym-proof.** Readable at arm's length, big tap targets, one-handed, works offline (except AI and updates).
4. **Every exercise has a way out.** Swapping is always one tap away and keeps sets and reps.
5. **You decide, AI assists.** AI suggestions are previews you accept, never silent changes.

Voice and tone: short, direct, encouraging, coach-like; no jargon without explanation; no bro-speak.

## Brand and tone

- Personality: energetic, confident, clear, focused, premium *(assumption)*
- Must never feel: childish or cartoony (the current stick figure was rejected for this reason), cluttered,
  generic template, intimidating
- References: realistic anatomical exercise illustrations (grey 3D body, target muscles in red, white background —
  the pec deck image the user shared). Liked: realism and clear muscle highlighting. Disliked: the current UI.
- Competitors *(assumption)*: Hevy, Strong, Fitbod, JEFIT, MuscleWiki
- Existing assets: orange brand color (#FF6B35) and dumbbell app icon (can change); primary/secondary muscle
  colors red/amber.

## Platform, breakpoints, accessibility

- Android 8+ phones, Jetpack Compose with Material 3 components (custom theme allowed). Portrait first; must not
  break in landscape or on small phones (360 dp wide) and large phones (430 dp+).
- Light and dark themes; dark is the default suggestion for the gym *(assumption)*.
- WCAG AA contrast, 48 dp touch targets, scalable text, content descriptions for animations and body maps,
  muscles never shown by color alone (labels/legend).

## Must-haves (this version)

Everything listed in the screen inventory: methods, plans with named days, exercise picker with filters,
exercise detail with animation + body map + steps/tips/mistakes + substitutes, swap sheet, muscle explorer,
AI coach (builder + chat + model picker), settings (AI keys, theme, updates), self-update flow.

## Won't-haves (this version — the UI must not invent them)

Workout logging (tracking weights/sets done, history, progress charts), timers, accounts/sign-in, cloud sync,
social features, nutrition tracking, paid subscriptions. *(assumption — workout logging is the most likely
next feature; it would need its own requirements first.)*

## Open question

- Exercise demos: the user wants realistic visuals like the shared image instead of the stick figure. The source
  (licensed library, AI-generated videos via Google Flow/Veo, or a redrawn figure) is being decided separately;
  the UI should reserve a large, square-ish media area that works for both a looping video and the current
  animation.
