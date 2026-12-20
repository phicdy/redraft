# Redraft

A personal English writing assistant for macOS and Android.

- **Translate**: Japanese input is translated into English, with grammar points and expressions worth learning.
- **Proofread**: English input is corrected, with explanations and more natural alternatives.
- **Report**: Weekly reports summarize recurring mistakes and progress from history.

## Tech stack

Kotlin Multiplatform + Compose Multiplatform (Android and desktop JVM), Ktor, kotlinx.serialization, Koin.
LLM providers are accessed through a provider-independent adapter layer (`shared/llm`).

## Modules

| Module | Role |
| --- | --- |
| `androidApp` | Android entry point |
| `desktopApp` | macOS (desktop JVM) entry point and dmg packaging |
| `shared/model` | Domain types: results, error categories, input mode detection |
| `shared/llm` | `LlmClient` interface, provider adapters, prompts |
| `shared/data` | History storage, API key storage, settings |
| `shared/ui` | Compose screens and ViewModels |

Dependencies point one way: `ui → data / llm → model`.

## Build

```sh
./gradlew desktopTest                # unit tests
./gradlew :androidApp:assembleDebug  # Android
./gradlew :desktopApp:run            # run the desktop app
./gradlew :desktopApp:packageDmg     # macOS dmg (run on macOS)
```

Requires JDK 17 or later.

### Quick access on macOS

Redraft stays in the menu bar when its window is closed. The menu bar icon offers
「クリップボードを英訳・校正」, which brings the window up and runs the clipboard text right away.
Quit from the menu bar icon or with ⌘Q.

The app also handles `redraft://` links (in the packaged app):

| Link | Action |
| --- | --- |
| `redraft://clipboard` | Translate or proofread the clipboard text |
| `redraft://run?text=<URL-encoded text>` | Translate or proofread the given text |
| `redraft://open` | Show the window |

For a system-wide keyboard shortcut, create a shortcut in the Shortcuts app with the single action
"Open URL" `redraft://clipboard`, then assign it a key in the shortcut's details
(Add Keyboard Shortcut). Copy text anywhere, press the key, and Redraft shows the result.

### Running on Linux

The desktop app also runs on Linux, including headless servers with only Xvfb. There is no
keyring there, so pass the OpenAI key through the environment (it is never written to disk):

```sh
REDRAFT_OPENAI_API_KEY=sk-... xvfb-run -a ./gradlew :desktopApp:run
```

`REDRAFT_OPENAI_API_KEY` (and `REDRAFT_ANTHROPIC_API_KEY` for Claude) take precedence over a key
saved in settings on every desktop platform. Choose OpenAI, Claude or the Codex CLI in 設定 → 接続先.

The Codex CLI option (desktop only) runs `codex exec` and uses Codex's own login and
`~/.codex/config.toml`, so authentication configured there (for example a work setup) applies
without a key in Redraft. Run `codex login` first. Codex is started through your login shell, so it
must be on the PATH set in your shell profile.
A key typed into settings on Linux is kept in memory only. Settings live in `~/.config/redraft`
and history in `$XDG_DATA_HOME/redraft` (default `~/.local/share/redraft`). Pass
`-Dredraft.dataDir=<dir>` to keep both in one separate directory.

### End-to-end screenshots

`EndToEndScreenshotTest` drives the whole app (translate → proofread → history → weekly report)
and writes `E2E*.png` to `shared/ui/build/screenshots/`. It needs no display or Xvfb. The LLM is
faked unless you opt in to the real API:

```sh
./gradlew :shared:ui:desktopTest --tests '*EndToEndScreenshotTest'
REDRAFT_E2E_REAL_API=1 REDRAFT_OPENAI_API_KEY=sk-... \
  ./gradlew :shared:ui:desktopTest --tests '*EndToEndScreenshotTest' --rerun
# Claude
REDRAFT_E2E_REAL_API=1 REDRAFT_E2E_PROVIDER=anthropic REDRAFT_ANTHROPIC_API_KEY=sk-ant-... \
  ./gradlew :shared:ui:desktopTest --tests '*EndToEndScreenshotTest' --rerun
```

Settings and history are written to a temporary directory, never your real data.

## Compose previews on pull requests

Previews listed in `shared/ui/src/desktopTest/.../screenshot/PreviewCatalog.kt` are rendered on the desktop (JVM)
target in light and dark theme by `PreviewScreenshotTest`, pushed to the `screenshots` branch, and posted as a
comment on the pull request. When you add a `@Preview`, add it to `PreviewCatalog` as well.

```sh
./gradlew :shared:ui:desktopTest --tests '*PreviewScreenshotTest'  # writes shared/ui/build/screenshots/*.png
```

## Releasing

Push a tag such as `v1.2.0`. The `Release` workflow builds the macOS DMG, the Linux `.deb`, and the
Android APK and AAB, and attaches them to a GitHub release named after the tag. The tag sets the
version (Android versionCode = major × 10000 + minor × 100 + patch).

Signing is optional and happens only when these repository secrets exist; otherwise the artifacts
are unsigned (macOS warns when opening an unsigned app: right-click → Open).

| Secret | Used for |
| --- | --- |
| `MACOS_CERTIFICATE` | base64 of the "Developer ID Application" certificate exported as `.p12` |
| `MACOS_CERTIFICATE_PASSWORD` | password of that `.p12` |
| `MACOS_SIGNING_IDENTITY` | the certificate name after `Developer ID Application: `, e.g. `Taro Yamada (ABCDE12345)` |
| `NOTARIZATION_APPLE_ID` / `NOTARIZATION_PASSWORD` / `NOTARIZATION_TEAM_ID` | Apple ID, app-specific password and team ID for notarization |
| `ANDROID_KEYSTORE` | base64 of the upload keystore (`.jks`) |
| `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_ALIAS` / `ANDROID_KEY_PASSWORD` | keystore credentials |

Pull requests that touch packaging run the same builds unsigned so problems show up before a release.
The app icon's source is `desktopApp/icons/icon.svg`.
