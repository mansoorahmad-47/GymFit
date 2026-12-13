<!-- Source of truth: the "GymFit design system" artifact (https://claude.ai/artifact/AyjtoJFmByYUT51NGGVdus).
     Tokens: design-tokens.json. The Compose theme in app/src/main/java/com/gymfit/app/ui/theme mirrors them. -->

# GymFit design system

Plans, form and muscles, one training day at a time. GymFit is an Android app for gym-goers on a split such as
Push Pull Legs; this system comes from its approved plan day screen ("Up next · Craft") and the states designed
with it. It is dark-first, built for a phone held in one hand between sets.

## Content fundamentals

- **Voice:** a calm coach. Short, direct, encouraging; no jargon without explanation, no bro-speak, no hype.
- **Numbers carry the meaning.** Write prescriptions the same way everywhere: `4 sets · 6–8 reps · 2:30 rest`.
  Use an en dash for ranges (6–8), `m:ss` for rest, and a middle dot ` · ` between facts.
- **Order is explicit:** "Exercise 1 of 6", "Day 1 of 6". Never imply a live workout, timer or logging; the app
  plans and teaches, it does not track sessions.
- **Muscles by name, always.** Colour never carries meaning alone: "Chest · Front delts · Triceps", with the main
  muscle first.
- **Empty and error states say what to do next:** "No exercises on Push B yet" plus the two ways forward;
  "No clip yet · showing animated guide"; "Offline · clip downloads later".
- Sentence case for titles and buttons ("Add exercise", "Use recommended"); overlines are uppercase with
  `overline` tracking ("THEN", "EXERCISE 1 OF 6").

## Visual foundations

- **Dark first.** `bg` is the screen, `surface` the card, `surface-raised` what sits on a card. Depth comes from
  these steps, not shadows; `shadow-lift` exists only for a row being dragged.
- **One orange.** `accent` fills mark the one thing to do (Add exercise, the selected day). Orange *text*
  (`accent-text`) highlights the number that matters (reps) and text buttons. Never orange on orange areas.
- **Muscles:** `muscle-primary` for the main muscle, `muscle-secondary` for helpers; both always beside a name.
- **Type:** `display` family (Space Grotesk) for titles and numbers — day title `display`, exercise names
  `title`/`title-sm`, numbers `stat` with tabular figures. Everything else in `text` (Inter): list names
  `body-strong`, prescriptions `meta`, labels `overline`.
- **Layout:** content sits `space-6` from the screen edge; cards sit `space-4` from it with `radius-xl` corners and
  a `hairline` outline. The primary action lives in a fixed bottom bar (`surface-bar`) so it is always visible.
- **Media:** exercise clips are 16:9 inside the first-exercise card (`radius-lg` minus the card padding), 48 px
  thumbnails (`radius-sm`) in lists. Until a clip exists, show the animated guide in the same frame and label it.
- **Touch:** every control is at least `size-touch` (48 px); primary buttons are `size-button` tall. Every
  focusable control shows a 2 px `focus-ring` outline with a 2 px offset.
- Control outlines use `border-control` (3:1); `hairline` is for decoration only.
- Landscape: cap the clip height and put the clip beside the list; keep the bottom bar.

## Iconography

Outline icons on a 24 px grid, 1.75 px stroke, round caps and joins, drawn in `ink` (active) or `ink-subtle`
(inactive): back chevron, more (three dots), swap (two opposed arrows), edit (pencil), play, plus, drag handle
(two lines), trash. No filled icon sets, no emoji. Icon-only buttons always carry a label for screen readers that
names the exercise ("Swap Incline Dumbbell Press").

## Key patterns (from the approved screens)

| Pattern | Rules |
|---|---|
| Day chips | 48 px tall, `radius-md`; selected = `accent` fill + `on-accent` text with a count badge; others = `border-control` outline |
| First-exercise card | `surface`, `radius-xl`, 8 px inner padding; 16:9 clip with "EXERCISE 1 OF 6" and equipment badges and a "How to do it" pill; name in `title` with Swap and More buttons; SETS / REPS / REST stat row that opens editing |
| Timeline row | numbered `size-node` disc on a 2 px rail, 48 px thumbnail, name `body-strong`, prescription `meta`, Swap and More buttons |
| Bottom bar | `surface-bar`, totals on the left ("6 exercises / 20 working sets"), primary button on the right |
| Exercise menu | bottom sheet, `radius-2xl` top corners, 56 px rows: Swap, Edit sets reps and rest, How to do it, Change order, Remove (in `danger`) |
| Empty state | `surface` panel with icon tile, title, one sentence, primary + secondary full-width buttons |
