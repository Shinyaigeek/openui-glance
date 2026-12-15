# openui-glance

An [OpenUI Lang](https://github.com/thesysdev/openui) renderer whose host is an Android home-screen widget.
A model's answer streams onto the launcher, block by block, and stays there. Buttons, checkboxes, tabs and
forms work without opening an app.

Unofficial. Not affiliated with or endorsed by Thesys. Built for the Burn The Chat buildathon.

| streaming | finished | after a tap on "Month" | text input handoff |
|---|---|---|---|
| ![mid-stream](docs/02-stream-mid.png) | ![end](docs/03-stream-end.png) | ![tap](docs/04-after-tap-month.png) | ![input](docs/09-input-typed.png) |

All screenshots in `docs/` are `adb exec-out screencap` captures of a stock Pixel launcher on an API 34 emulator.

## Why this is not the Compose renderer

The official Kotlin package renders into a Compose UI tree in your own process. A widget is drawn by a
different process (the launcher), from a parcelled description (`RemoteViews`) that the system forwards.
There is no view you can hold, no callback you can pass, no custom view, no text field, and no guarantee
your process is alive when the user taps. So this renderer is a different shape:

- The OpenUI runtime (`OpenUISession`) is headless Kotlin. It owns the parser, `$state`, forms, queries and
  mutations, and publishes immutable frames.
- Jetpack Glance turns a frame into `RemoteViews`. Glance was chosen over hand-written `RemoteViews` because
  it already solves layout selection, lazy lists and sized variants. One `AndroidRemoteViews` escape hatch is
  used for Markdown, which needs a `Spanned` text that Glance's `Text` cannot carry.
- An interaction is data, not a lambda. A tap carries a serialized `Interaction` (node path, prop, value) in
  the action parameters. The receiving process decodes it and dispatches it into the session.
- State lives outside the widget. Source text, `$state`, form fields, tab selection and query results are
  saved to `files/openui-glance/<appWidgetId>.json` after every change (write then rename). A cold process
  rebuilds the session from that file before it handles the tap.
- The parser is the official one, `com.openui:openui-lang:1.3.0` from Maven Central, not a reimplementation.

## Run it

Requirements: JDK 17, Android SDK with platform 36, an emulator or device on API 26 or later for the
sample (the library itself needs 24). No API key.
Point `ANDROID_HOME` at the SDK, or write `sdk.dir=...` into `local.properties`.

```sh
./gradlew assembleDebug
adb install -r sample/build/outputs/apk/debug/sample-debug.apk
adb shell am start -n dev.shinyaigeek.openui.glance.sample/.MainActivity
```

Tap "Add the widget to the home screen" and confirm. Then go to the home screen and replay a stream into it:

```sh
adb shell am broadcast -n dev.shinyaigeek.openui.glance.sample/.StreamReceiver --es replay brief
```

`brief`, `tasks` and `tour` are available. `--ef speed 2` plays twice as fast. Buttons inside the widget
that use `@ToAssistant` start the next replay, so the whole demo can be driven from the launcher.

The replays are **scripted, not recorded from a model**. The machine this was built on has no model key.
The programs in `sample/replays/*.oui` were written by hand and `tools/make-replay.py` cuts them into
token-sized chunks with seeded, model-like pacing. A stream captured from a real endpoint has the same
JSON Lines shape. Live mode against an OpenAI-compatible endpoint is not built.

Tests:

```sh
./gradlew test
```

## Use it

```kotlin
class AnswerWidget : OpenUIGlanceWidget() {
    override val tools = ToolProvider { name -> myTools[name] }           // Query / Mutation
    override suspend fun onAction(context: Context, id: GlanceId, event: ActionEvent) { /* @ToAssistant, @OpenUrl */ }
}

class AnswerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = AnswerWidget()
}

// wherever the model's tokens arrive (a worker, a service)
val stream = AnswerWidget().stream(context, glanceId)
stream.begin()
tokens.collect { stream.append(it) }
stream.finish()
```

`stream.received()` returns what is already saved, so a worker that is restarted can resume by prefix.
`OpenUIGlanceLibrary(specJson, components)` replaces or extends the component set.

### Add it to an app

The module is included from a checkout, not published. In `settings.gradle`:

```groovy
include ':openui-glance'
project(':openui-glance').projectDir = new File('<checkout>/openui-glance')
```

The module applies the Compose compiler plugin by id, so the app's build must provide it at the same
version as its Kotlin plugin. With plugins on the root `buildscript` classpath, as in a Tauri Android
project:

```kotlin
classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:<the Kotlin plugin's version>")
```

Then `implementation(project(":openui-glance"))` in the app. The app itself does not need the Compose
compiler unless it overrides the widget's `Empty()`. Nothing else is required: the module applies the
Kotlin plugin itself when `android.builtInKotlin=false`, emits Java 8 bytecode, and runs on minSdk 24.
Its consumer R8 rules keep the widget subclass and the tap callback.

Kotlin versions. `com.openui:openui-lang:1.3.0` carries Kotlin 2.4 metadata and pulls `kotlin-stdlib`
2.4. With a Kotlin plugin older than 2.3 the module adds `-Xskip-metadata-version-check` to its own
compile, and the app's Kotlin compile needs the same flag. `tools/consumer-build.sh` builds a throwaway
app of that shape (AGP 9.3.1, Kotlin 2.2.10, Gradle 9.6.1, app on JVM 1.8, R8 on release) around this
checkout and checks the minified release APK.

## Conformance

The upstream fixtures (`thesysdev/openui`, `conformance/fixtures/1.0`, commit `d347e54`) are vendored under
`openui-glance/src/test/resources/fixtures` and run through this renderer's session, not through the parser
alone.

| suite | result |
|---|---|
| program fixtures | 58 of 59 pass |
| interaction fixtures | 12 of 12 pass |

The one failure, `actions/011-action-list-is-data`, is in the published parser artifact (1.3.0) itself. A
parser-only call reports `type-mismatch: field "/action" expects object | object | object but got array`.
The test records it as a known deviation and asserts that it still fails, so an upstream fix will be noticed.

The interaction suite is run the hard way. Each interaction is encoded and decoded as it would be in a
widget action, and the session is saved and restored from JSON before every step, as if the process had
died between taps.

## Component coverage

All 54 components of the default library (`openuiLibrary`) are drawn. "Honest" here means the table says
what a widget does instead of what the web does.

| component | on a widget |
|---|---|
| `Stack` | Column or row. `wrap` breaks a row by the widget's width, not by measured children. |
| `Card`, `CardHeader`, `Separator` | Native. |
| `TextContent`, `Label`, `TextCallout`, `Tag`, `TagBlock` | Native text and rounded boxes. |
| `MarkDownRenderer` | One `TextView` with spans. Headings, bold, italic, inline code, lists, links as styled text. No tables, no images, links are not tappable. |
| `CodeBlock` | Monospace text. No syntax colours, no horizontal scroll, long lines wrap. |
| `Callout` | Native. Dismiss works and writes the bound `$state`. |
| `Image`, `ImageBlock`, `ImageGallery` | Bitmaps fetched in the app process (http, https, data URIs), longest side 480 px, counted against the bitmap budget. Gallery is a grid, not a lightbox. URL loading was not verified on device. |
| `Button`, `Buttons` | Native, as action callbacks. Disabled while the answer is still streaming. |
| `Tabs`, `TabItem` | Tap to switch. Selection is view state, saved with the session. |
| `Accordion`, `AccordionItem` | Tap to expand. No animation. |
| `Carousel` | Pages by tap with `‹ 1 / 2 ›`. A widget cannot swipe sideways because the launcher owns that gesture. |
| `Steps`, `StepsItem` | Native. |
| `Table`, `Col` | Shows the columns that fit the width, 20 rows, then "+N more". No sideways scroll, no sorting. |
| `Form`, `FormControl` | Native. Validation rules run on the primary button and errors are drawn under the field. |
| `CheckBoxGroup`, `SwitchGroup`, `RadioGroup` (+ items) | Real compound buttons. The toggle is applied in the action callback. |
| `Slider` | `−` / `+` steps and a bar. A widget cannot track a drag. A range slider is drawn as a single value. |
| `Input`, `TextArea` | **Handoff.** See below. |
| `Select`, `DatePicker` | **Handoff** to a native single-choice dialog or date picker over the home screen. |
| `Modal` | Takes over the widget surface while open, with a close button. A widget has no overlay. |
| `BarChart`, `HorizontalBarChart`, `LineChart`, `AreaChart`, `RadarChart`, `PieChart`, `RadialChart`, `SingleStackedBarChart`, `ScatterChart` (+ `Series`, `Slice`, `ScatterSeries`, `Point`) | Drawn to a bitmap in the app process at half the screen density. Legend for two or more series. No hover, no tooltips, no animation. |

Not carried over from the web library: hover states, tooltips, animations, focus, keyboard navigation,
drag, and any horizontal scroll.

### The text input handoff

`RemoteViews` has no editable text. That is a platform rule, not a Glance gap. So `Input`, `TextArea`,
`Select` and `DatePicker` draw as a field that shows the current value. Tapping it starts
`OpenUIInputActivity`, a translucent activity that shows one native dialog over the launcher. On OK the
value is dispatched into the session as the same `Interaction.SetField` a web input would produce, the
frame is recomputed, and the widget shows the value. The user never sees an app screen.

![select handoff](docs/15-select-handoff.png)

## Streaming, and the limits it was designed inside

Every chunk is appended to the session, which re-parses and publishes a frame. Node identity is the path
from the root (`root/children.2/buttons`), so a re-parse keeps list item ids, tab selection and form values.

Measured on the emulator AVD described below. `sample/src/debug` holds the probes
(`BenchReceiver`), `tools/count-updates.sh` the screen counter.

| what | measured | what limits it |
|---|---|---|
| Bitmap memory per update | 15,552,000 bytes. A 1970 x 1970 ARGB bitmap is accepted, 1980 x 1980 throws `IllegalArgumentException` with the limit in the message. | `screen width x height x 4 x 1.5` in `AppWidgetServiceImpl`. Read from the exception text. |
| Parcel, app to system | 1,025,780 bytes accepted, 1,128,180 fails with `TransactionTooLargeException`. | The 1 MB binder transaction buffer. |
| Parcel, system to launcher | 518,896 bytes delivered, 524,016 dropped. **The app is told nothing.** | That hop is a one-way binder call, which gets half the buffer. `AppWidgetServiceImpl` logs the failure, then forgets the launcher's callback, so every later update is dropped too until the launcher re-registers. |
| Raw `updateAppWidget` rate | No rate limit found. 200 updates 16 ms apart gave 200 launcher frames. 200 updates in 24 ms gave 2 frames, the last one correct. | The 60 Hz display. Updates coalesce, they are not rejected. |
| Updates through this renderer | Median 17.4 visible updates per second (5 runs, range 16.3 to 17.4) when chunks arrive 30 ms apart. 320 of 344 chunks visible at 100 ms apart. | Inferred, not proven: Glance's frame clock, which recomposes at a fixed interactive rate. Parse and evaluate cost 3 to 4 ms per chunk (p50), so the runtime is not the limiter. |
| Frame size | 32 kB for the `brief` answer, about 7.8 kB per card-sized block, per size. Glance sends one `RemoteViews` per launcher size (portrait and landscape), so the parcel is twice that. | Each view is a list of reflection actions in the parcel. |

The silent drop is the limit that shaped the design. An answer of about 60 cards crosses it, and the result
is a widget that is frozen with no error anywhere in the app. So before a large frame is shown, the renderer
composes it off to the side, measures the parcel for every size the launcher asked for, and trims the list
until it is under 480,000 bytes. The widget then ends with a line that says how many blocks were left out.
Small frames skip the measurement. While streaming, it is repeated only when the frame has grown by 20%.

![budget cut](docs/20-budget-cut.png)

Other things that were measured and then designed around:

- A widget's root layout must not change shape between updates. If it does, the launcher rebuilds the list
  and the scroll position jumps to the top. The surface keeps a constant set of top-level views for that
  reason. With that in place a scrolled list stays put across chunks and across the end of the stream.
- `am kill` does not kill a process that hosts a widget provider. The death tests use `kill -9` as root.

### Process death

- Idle kill, then a tap: a new process starts, restores the session from disk and applies the tap. Verified.
- Kill in the middle of a stream (at 509 characters): WorkManager restarted the sample's worker, it resumed
  from the saved prefix and finished at 1,564. `$state` was intact. Verified once, with a 30 s backoff that
  has since been lowered to 10 s. The shorter backoff was not re-measured.

## What was verified, and how

Emulator: API 34 `google_apis` x86_64, 1080 x 2400 at 420 dpi, headless, stock Pixel launcher. The host was
under load from other jobs during the timing runs (load average 5 to 6), so the rate numbers are a floor.

| claim | evidence |
|---|---|
| The widget is pinned and draws | `requestPinAppWidget`, confirmed with a tap, then screenshots. |
| It draws while streaming | `docs/01-stream-early.png`, `docs/02-stream-mid.png`, `docs/03-stream-end.png`, taken during one replay. |
| A tap changes state | `adb shell input tap` on "Month" and "Focus +5". `docs/04-after-tap-month.png`, `docs/05-after-tap-focus.png`, and the saved JSON showed `$range: month` and `$focus` 69 to 74. |
| Query, validation, handoff, Mutation | `docs/06-tasks-query.png` to `docs/10-task-added.png`. Empty submit shows "This field is required". Typed text lands in `$title`. "Add" runs the mutation, re-runs the query and resets the field. |
| Tabs, accordion, carousel, slider, select, switch | `docs/12` to `docs/16`. |
| Modal takeover and date picker | `docs/17-modal-takeover.png`, `docs/18-date-handoff.png`, `docs/19-modal-validation.png`. |
| Survives process death | New pid and intact saved JSON after `kill -9`, then a tap that applied. `docs/21-after-process-kill.png` is the home screen right after a kill in mid-stream: the launcher keeps the last frame until the worker resumes. |
| Scroll survives chunks and the end of the stream | Screenshots one second apart during the `tour` replay. Not committed. |

Not verified:

- No real device. One emulator, one launcher, one API level. Other launchers apply their own limits.
- No live model. See above.
- Images from a URL, `@OpenUrl` from the widget, dark theme, landscape, and resizing were not exercised.
- The chart palette is a published colour-blind-checked set, but its validator script was not run here.
- TalkBack was not tested.

## What is surprising about this surface

- The worst failure is silent. An oversized update does not crash and does not return an error. It
  disconnects the launcher from every widget of the app until the user leaves the home screen and returns.
- You do not own the pixels or the process. The UI is a recipe that someone else cooks, and a tap may arrive
  in a process that was born a moment ago. This forces what OpenUI Lang already wants: UI as data, actions
  as data, state outside the view.
- Streaming works much better than expected. There is no platform throttle on widget updates, so an answer
  can grow on the home screen at 15 to 20 updates per second.
- Text input is impossible, and that turns out to be a clean seam. One translucent dialog is enough.

## An idea for a 60-second demo

Never open an app. Start on an empty home screen. A notification says "Your morning brief is ready" and the
widget begins to write itself: header, three numbers, a chart. Tap "Month" while it is still streaming
below. Scroll. Tick a task. Tap "Tasks", type one in the dialog that floats over the wallpaper, add it.
Then, on camera, run `adb shell kill -9` on the process, tap a checkbox, and it still works. End on the
line "the chat window was the launcher all along".

## Layout

- `openui-glance/` is the library. `runtime/` is the headless session, `components/` the Glance drawings,
  `internal/FrameBudget.kt` the parcel guard.
- `sample/` is the app with the widget, the replays, and the debug-only probes.
- `tools/` has the replay cutter, the adb helpers used for the checks above, and `consumer-build.sh`.

## Licence

MIT, see `LICENSE`. The vendored component spec and conformance fixtures come from `thesysdev/openui`
(MIT). Their licence is kept next to them (`openui-library.spec.LICENSE`, `fixtures/LICENSE`).
