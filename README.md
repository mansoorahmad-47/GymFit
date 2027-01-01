# GymFit

An Android gym companion: build Push Pull Legs (or other) training plans, choose the
exercises and machines for every day, watch an animated demo of each movement with the
worked muscles highlighted, find substitutes for any exercise, and let ChatGPT, Claude or
Gemini design a plan for you.

## Features (v1)

- **Training methods:** Push Pull Legs (6-day A/B and 3-day), Upper / Lower, Single muscle
  ("bro split"), Arnold split, Full body, Home: Legs & Abs (no equipment) and Custom.
- **Plan editor:** separate days (Push A, Pull A, Legs A, Push B, …). You can add, remove,
  reorder or swap exercises, edit sets, reps, rest and notes, and add or rename days.
  You can also start from the recommended picks for a method.
- **249 exercises** with step-by-step instructions, tips, common mistakes and typical sets
  and reps: 39 machines (flat, incline and decline chest press machines, pendulum and belt
  squats, kickback and hip thrust machines and more), cables, free weights, and 67
  bodyweight exercises so you can train anywhere with no equipment.
- **No repeats on a day:** swapping, replacing or adding never puts the same exercise on a
  day twice; the choices only show exercises that aren't on that day yet.
- **Plan day:** swipe the card to move to the next exercise; swipe on the video itself to
  switch between the realistic video and the animated figure. All cards are the same
  height. The numbered list highlights the one shown. Tick exercises done, or mark the whole
  workout done on any day of this week. Ticks last from Monday to Sunday, and "Do it again" starts a
  second round in the same week.
- **Next workout on Home:** the card shows the workout you are in the middle of, or the one after
  your last finished workout. A new week starts at the first day.
- **Streak calendar:** a month calendar of workout days and a streak that survives Sundays
  and one rest day a week (train 5 of Monday to Saturday). Tap a date to tick
  the workout you did that day, or mark another workout.
- **Daily tracker** brings cardio, steps and food together in the **Track** tab. Tap any of the three
  daily totals on Home to open that view. Use the gear in the header to open Settings.
- **Cardio** lets you log minutes for 13 activities or name your own. Jump rope can calculate pace
  from your jump count. Active calories use body weight and activity intensity from the
  [2024 Adult Compendium](https://pacompendium.com/). Enter any steps already counted during
  a session to exclude them from extra walking calories. Tap a session to edit or delete it.
- **Food & calories:** photograph, describe or type in your food. Your AI estimates calories, protein,
  carbs, fat, sugar, fibre and salt, and says what is good and what to watch out for. From your body details, goal, steps,
  cardio and workouts, the app works out a daily calorie target and your calorie deficit. The diary stays on the phone, or in your own Google Drive if you sign in.
- **Step counter:** counts in the background with Google Play services' on-device
  [Recording API](https://developer.android.com/health-and-fitness/recording-api); no account needed.
  Stop and start it, reset it, or type in a number yourself, also for past days.
- **Google login (optional):** sign in under **Settings → Your account** to keep plans, workouts, food diary, body
  details, steps, step goal, cardio and coach chats in the hidden app folder of your own Google Drive. It saves when you leave the app, and a
  new phone gets everything back after signing in. There is no GymFit server. AI keys, photos and voice notes stay on the phone.
- **Animated demonstrations.** A procedurally animated figure shows the full rep at a
  realistic tempo, using the equipment for that exercise (barbell, dumbbells, cables,
  machines, bench…). It can play slower, and the primary muscles are shown in red and
  secondary muscles in amber.
- **Muscle maps:** muscular, human-proportioned front and back anatomy views that
  highlight the targeted muscles. You
  can also tap any muscle to see every exercise that trains it. Chest, triceps, biceps, abs, traps and calves
  are divided further (upper, middle, lower chest; long and outer heads of the triceps…), also when adding to a plan.
- **Substitutes:** "can be replaced by" suggestions for every exercise, ranked by
  movement pattern and shared muscles. One tap swaps an exercise in your plan.
- **AI coach.** The plan builder takes your goal, level, equipment, time, priorities and
  injuries, and the AI selects the exercises from the app's catalog. The coach chat is saved,
  can create a plan from the conversation, and can edit your current plan for you (with undo).
  Sign in to OpenRouter for free models, or bring a key for OpenAI, Anthropic, Google Gemini
  or another OpenAI-compatible API.
- **In-app updates (GitHub build).** Each time you open the app it checks GitHub Releases
  and pops up "Update available". **Update now** downloads the new APK, verifies it and
  installs it **over** the existing app, so your plans are kept.
- **Realistic exercise clips.** The chest exercises and a growing set of others have a
  realistic, AI-generated video with the working muscles glowing; the rest show the animated
  figure until they get a clip (see "Exercise clips" below).
- **Step pictures.** On an exercise's page, **Steps** swaps the video for one picture per
  instruction step; swipe or use Previous / Next to walk through them.
- A dark-first design system (light theme too), and offline-first storage (nothing leaves
  the phone except AI requests you make and, if you sign in, the copy in your own Google Drive).

## Google login setup (once)

`data/account` saves one file, `gymfit.json`, to Drive's `appDataFolder` with the `drive.appdata` permission, which reaches
only that folder. Phone and Drive are merged against the last version they had in common (a three-way merge), so deletions
and changes from two phones both count. No key or client ID is in the code: Google knows the app by package name and signing key.

1. In [Google Cloud Console](https://console.cloud.google.com/), open a project that has the **Google Drive API** enabled
   and an OAuth consent screen (External, scope `.../auth/drive.appdata`, published to production). GymFit shares the project
   of Namaz Timings, so the sign-in screen shows that project's app name.
2. Under **Clients**, create an OAuth client of type **Android** with the package name `com.gymfit.app` and the SHA-1 of the
   release signing key: `apksigner verify --print-certs GymFit-<version>.apk`. For debug builds add a second one with
   `com.gymfit.app.debug` and the SHA-1 of the debug key. If Google manages the Play signing key, add one more for
   `com.gymfit.app` with the SHA-1 of the app signing key shown in Play Console under App signing.

Apps in one project also share the hidden folder and the access a user gives, so GymFit never revokes access at Google:
that would sign out the other app too.

## Project layout

```
app/src/main/assets/        exercises.json, animations.json, bodymap.json (all app content)
app/src/main/java/…/anim/   pose solver + Canvas renderer for the exercise animations
app/src/main/java/…/bodymap body-map loading, drawing and tap hit-testing
app/src/main/java/…/ai/     AI client (OpenAI / Anthropic / Gemini / compatible) + coach prompts
app/src/main/java/…/data/   catalog, workout methods, plans (DataStore), settings
app/src/main/java/…/ui/     Jetpack Compose screens
app/src/github/             self-updater (GitHub Releases + PackageInstaller)
app/src/play/               Google Play build: no self-updater
app/src/main/res/font/      Inter and Space Grotesk (SIL OFL 1.1, licences in assets/licenses/)
app/src/main/res/raw/       optional exercise clips: clip_<exercise id>.mp4
app/src/main/res/drawable-nodpi/  step pictures: step_<exercise id>_<step number>.webp
tools/animation-preview.html  browser preview of animations and body map (for editing content)
tools/clip_process.py, tools/step_pictures.py  prepare clips and step pictures (see "Exercise clips")
design-system.md, design-tokens.json  colours, type, spacing and component rules for the UI
```

Stack: Kotlin 2.5, Jetpack Compose (Material 3), Navigation Compose, DataStore,
WorkManager, OkHttp and kotlinx.serialization. There's no Room, no Firebase and no analytics.

## Build

Requirements: JDK 21 and the Android SDK with **platform 37.2** (Compose 1.13 needs it).
Android Studio installs both automatically.

```powershell
./gradlew assembleGithubDebug      # debug APK with the updater (update checks only)
./gradlew assemblePlayDebug        # debug APK of the Play build
./gradlew testGithubDebugUnitTest  # data consistency + version tests
```

There are two **product flavors**:

| Flavor   | Output | Self-update | Use |
|----------|--------|-------------|-----|
| `github` | APK    | yes         | GitHub Releases (sideloaded) |
| `play`   | AAB    | no          | Google Play (Play forbids apps updating themselves) |

Debug builds use the application id suffix `.debug`, so they install next to the release
app. They can check for updates but can't install them.

## Before your first public release (do this once)

1. **Pick the application id** in `gradle.properties` (`gymfit.applicationId`). Use a
   domain you control, for example `io.yourname.gymfit`. Never change it after
   release: Android treats a different id as a different app, and both updates and Play
   Store listings depend on it.
2. **Create the signing key.** Every release must be signed with the *same* key, or
   Android refuses to install the update over the existing app. Use the alias `gymfit`
   and a single password:
   ```powershell
   keytool -genkeypair -v -keystore gymfit-release.jks -storetype PKCS12 -keyalg RSA -keysize 4096 -validity 10000 -alias gymfit
   ```
   Keep the `.jks` file and its password outside the project and back them up, for
   example in a password manager. If you lose them, existing users can't update
   anymore. `*.jks` and `keystore.properties` are git-ignored, so never commit them.
3. **Add 2 repository secrets** (GitHub → Settings → Secrets and variables → Actions →
   **New repository secret**):

   | Name | Secret |
   |------|--------|
   | `KEYSTORE_BASE64` | the keystore file as text (command below) |
   | `KEYSTORE_PASSWORD` | the keystore password |

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("gymfit-release.jks")) | Set-Clipboard
   ```
4. **Make the repository public.** The app reads releases through the public GitHub API
   without a token.
5. (Optional) For signed builds on your own PC, create `keystore.properties` in the
   project root:
   ```properties
   storeFile=D:/path/to/gymfit-release.jks
   storePassword=…
   ```

## Releasing a new version

```powershell
git tag v1.0.0
git push origin v1.0.0
```

The **Release** workflow then:

- sets `versionName` from the tag and computes `versionCode` from it
  (`1.2.3` → `1002003`, so versions must always go up);
- sets the update repository to the GitHub repo it runs in, with no configuration needed;
- builds and signs the GitHub APK and the Play AAB, runs the tests, publishes a GitHub
  Release with `GymFit-<version>.apk` attached, and keeps the AAB as a workflow artifact
  for uploading to Play.

Users install the first APK manually from the Releases page. Android asks them to allow
"install unknown apps" for their browser or file manager.

## How in-app updates work (GitHub build)

1. Every ~12 hours, and each time the app is opened (at most every 15 minutes), it
   reads `GET /repos/<owner>/<repo>/releases/latest`. Drafts, pre-releases and
   releases without an APK are ignored.
2. If the tag is newer than the installed version, the app shows an "Update available"
   popup (**Update now** downloads and installs it straight away; **Later** hides it until
   the app is opened again), and in the background the user gets a notification. If
   "Download & install automatically" is on (the default), the APK downloads in the
   background, on Wi-Fi only unless changed in Settings.
3. The download is verified against the SHA-256 digest GitHub publishes for release
   assets. The package name must match, the version code must be higher, and the
   signing certificate must match the installed app.
4. It installs with Android's `PackageInstaller` as an **update to the same app**, and data
   is kept:
   - On Android 12+, the app can update itself **without a confirmation dialog**. It
     waits until GymFit isn't on screen, so it never closes the app mid-workout.
   - On older versions, or the first time, Android shows its own install confirmation
     and asks to allow "install unknown apps" for GymFit. A notification takes the user
     there.
5. After the update, a notification confirms the new version.

Users can also check manually, skip a version, or turn off automatic download in
**Settings → App updates**.

## Google Play

- Upload the AAB from the `play` flavor (`./gradlew bundlePlayRelease`, or the AAB
  artifact of the Release workflow). The Play build has no self-updater and no
  `REQUEST_INSTALL_PACKAGES` permission, as Play policy requires.
- Play App Signing: you can let Google manage the app signing key, or upload your own
  (`gymfit-release.jks`). If you upload your own, sideloaded GitHub APKs and Play installs
  share the same signature.
- You'll need a privacy policy and the Data safety form. Describe the optional copy in the
  user's own Google Drive (plans, workouts, food diary, body details, steps, step goal, cardio, coach chats) and the optional AI connections,
  including OpenRouter authentication, quota checks and the data sent for coaching (see below).
- Keep `targetSdk` current (Play raises the minimum every year; it's 36 now).

## AI coach

### Free AI Coach

1. Open **AI Coach → Continue with OpenRouter**. If you already have a provider, go to
   **Settings → AI coach** to connect without removing it.
2. Choose Google or another sign-in method on OpenRouter and approve GymFit. Supported
   browsers show a sign-in sheet over GymFit and close it after approval. If the browser
   stays open, tap **Return to GymFit** or close the tab. GymFit saves the connection.
3. Choose **Build a plan** or **Chat**. The counter shows requests left on your OpenRouter
   account across apps. Tap refresh to recheck it. If OpenRouter doesn't report a count,
   GymFit shows that it's unavailable. The daily counter resets at midnight UTC.

GymFit uses [OpenRouter OAuth with PKCE](https://openrouter.ai/docs/guides/overview/auth/oauth).
The browser may show `127.0.0.1` and a port number. This is a temporary address on your own
phone. No GymFit server or developer key is required. If the browser can't return, switch
back to GymFit and choose **Use a one-time code instead**. Approve the new sign-in and
paste the single-use authorization code into GymFit. Restart sign-in if the app closed or
the session expired.

Tap the model name at the top of AI Coach to search, switch, star or refresh the free
chat models from [OpenRouter’s catalog](https://openrouter.ai/api/v1/models). GymFit
prefers **Gemma 4 31B** when eligible, then another model marked **Photos + text**.
If none qualifies, GymFit recommends a text model. **Automatic** chooses from the
eligible chat models on the phone for each request. Models that only select tools
cannot answer coaching questions and are excluded. A photo stays in the draft
until you select a compatible model or remove the attachment.

**Allow data-collecting models** is off by default. The picker and Automatic then
use free providers from [OpenRouter’s privacy list](https://openrouter.ai/api/v1/endpoints/zdr)
that exclude safety retention. Requests restrict the provider list, deny data
collection and enable [OpenRouter’s zero-data-retention setting](https://openrouter.ai/docs/guides/features/zdr).
The catalog refreshes on first use and hourly. If a privacy check fails, GymFit
keeps previously verified routes for models still listed as free. It checks again
on the next use after 30 seconds. You can also refresh manually.

Turn on **Allow data-collecting models** in the picker or **Settings → AI coach**
to include other free providers. They may store or train on recent chat history,
workout details and photos, including earlier attachments. The switch covers
Automatic and backup models. Turning it off, disconnecting or changing the
OpenRouter connection restores private routing.

When a model is unavailable, GymFit can try **one other eligible free model** and
shows which one answered. It keeps your saved choice and avoids the unavailable
model for two minutes when an alternative exists. The extra request may count
toward your daily limit. GymFit never switches to a paid connection, raises the
zero price limits or retries a rate limit or policy block on a different model.
Availability also depends on your OpenRouter settings, quota and the provider’s capacity.
[Account limits](https://openrouter.ai/docs/api_reference/limits)
can change. **Disconnect** removes the local credential. **Manage access** opens OpenRouter
to revoke the key there. To use a different connection, explicitly select it.

### Manual connections

In **Settings → Your API connections**, add a key for one or more providers, pick a model,
then tap **Save and test**. Manually configured models can incur charges.

| Provider | Get a key | Notes |
|----------|-----------|-------|
| ChatGPT (OpenAI) | platform.openai.com/api-keys | Chat Completions API, JSON mode for plans |
| Claude (Anthropic) | console.anthropic.com/settings/keys | Messages API |
| Gemini (Google) | aistudio.google.com/apikey | `generateContent`, JSON output for plans |
| OpenAI-compatible | OpenRouter, Groq, Together, … | set the base URL, e.g. `https://openrouter.ai/api/v1` |

### Data sent to the coach

Keys are encrypted with the Android Keystore and excluded from backups. The phone sends
requests directly to the selected service. With Free AI, OpenRouter forwards the prompt to
a selected model provider. Depending on the feature, requests include the exercise catalog,
current plan, workout preferences and notes, recent chat history and photos. This can include
earlier messages when switching providers in an existing chat. Start a new chat to leave
that history out. Unknown exercises in generated plans are dropped and listed.

**Chat** conversations are saved on the phone (Chat → history to reopen or delete them).
The coach also sees the current plan and can change it when asked ("add face pulls to Pull A",
"replace barbell bench with dumbbells"). It replies with a list of edits that the app applies
(`ai/PlanEdits.kt`: add, remove, replace, update, move, add/rename/remove day, rename plan);
each change is listed under the reply with an **Undo** button.

## Editing content

All exercises, animations and the body map are JSON files in `app/src/main/assets/`.

- `exercises.json` holds name, equipment, primary and secondary muscles, the parts of the primary
  ones it is mainly for (`parts`, ids in `MusclePart`, red on the body map), the parts that help
  (`helping`, yellow), movement
  `pattern` (used for substitutes), `animation` id, typical sets/reps/rest,
  instructions, tips, mistakes and curated `substitutes`.
- `animations.json` holds keyframes for a 2D figure: forward-kinematics angles or
  two-bone IK targets, tempo, props (bench, pads, cable stacks…) and how the equipment is
  held. The format is documented at the top of `app/src/main/java/com/gymfit/app/anim/AnimationModel.kt`.
- `bodymap.json` holds the anatomy polygons for the left half of the body (mirrored at
  runtime) for the front and back views, and the areas of the muscle parts (upper chest, …). It is generated by `tools/bodymap_build.py`; edit
  the shapes there and run `python tools/bodymap_build.py app/src/main/assets/bodymap.json`.

To preview changes in a browser (same math as the app):

```powershell
python -m http.server 8765
```

Then open <http://localhost:8765/tools/animation-preview.html> (`?mode=body` for the body
map without the muscle parts, `?filter=squat|lunge` to filter).

### Exercise clips

Every exercise shows the animated figure unless a clip exists for it. To add a realistic
clip, save it as `app/src/main/res/raw/clip_<exercise id>.mp4` (for example
`clip_barbell_bench_press.mp4`, using the `id` from `exercises.json`) and rebuild. Clips
play muted, on a loop, at 1× or 0.5×. Keep them short (4–8 seconds), 16:9 or 4:3,
around 720p and under about 1.5 MB each, since every clip adds to the APK size. Only use
clips you made yourself or have the rights to.

The chest clips were generated with Muse (Meta's AI assistant) at 1280×720, 8 seconds each,
then prepared with two scripts (Python 3.10+, ffmpeg):

```
python tools/clip_split.py long-video.mp4 raw/ barbell_bench_press push_up ...   # only if you got one joined video
python tools/clip_process.py raw/ --ffmpeg path/to/ffmpeg.exe --sheets sheets/
```

`clip_process.py` cuts each clip at a point where the movement repeats exactly, so it loops
seamlessly at normal speed, shrinks it to 480p without sound (about 100–250 KB), and writes
it to `res/raw`. `--sheets` writes a contact sheet per clip to check the form by eye.

### Exercise thumbnails

Choose a color photo that shows the movement and its equipment clearly at small sizes.
Set `thumbnailStep` in `exercises.json` to the one-based number of the action step.
When the clearest pose falls between steps, omit the field and save that video frame as
`res/drawable-nodpi/thumb_<exercise id>.webp` in 4:3. Keep the instruction sequence intact.
The library, plan editor, picker and coach share the same selection.

### Step pictures

The **Steps** view shows `res/drawable-nodpi/step_<exercise id>_<step number>.webp` for each
instruction step (step numbers start at 1); a step without a picture shows the animated
figure frozen in the position that step describes. The pictures come from two sources, both
made with Muse:

- a storyboard image per exercise: a 3×2 grid of panels, panel N showing step N;
- for exercises without a storyboard, the exercise's raw 8-second video, where each step
  gets the frame that matches it (the start, the far end of the first rep, or halfway back).

```
python tools/step_pictures.py grids/ --videos raw/ --ffmpeg path/to/ffmpeg.exe --sheet check.png
python tools/step_pictures.py grids/ --only push_up,plank --ffmpeg path/to/ffmpeg.exe --sheet check.png
```

Each picture is cropped to 4:3 around the man and his equipment and saved as a small WebP
(about 5–15 KB). `--sheet` tiles every new picture, one exercise per row, to check them by eye.
A storyboard wins over a video when an exercise has both. `tools/step_pictures.json` holds
the fixes made after checking: `panels` picks a different panel for a step, `flip` mirrors a
step's picture, `grid` gives a storyboard drawn in another layout (for example `[2, 3]`),
and for videos `phases` (S start, F far end, M halfway back) or `frames` (seconds) picks
each step's frame.

`./gradlew testGithubDebugUnitTest` checks that every exercise points to a valid
animation, valid muscles and valid substitutes, and that every animation solves to valid
poses.

## Disclaimer

Exercise guidance in the app is general information and not medical advice.
