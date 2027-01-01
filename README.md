<div align="center">

<img src="images/logo.png" alt="Eragear Keyboard Copilot logo" width="96" height="96">

# Eragear Keyboard Copilot

### The Android keyboard for people who sell in chat

**Type Vietnamese and English, and insert saved replies, product details, prices and pictures without leaving the conversation. What you type stays on the phone, and nothing is ever sent for you.**

[![Google Play](https://img.shields.io/badge/Google%20Play-install-01875f)](https://play.google.com/store/apps/details?id=com.terasumi.sellerkeyboard)
[![Release](https://img.shields.io/github/v/release/TongDucThanhNam/ekc?label=release&color=555)](https://github.com/TongDucThanhNam/ekc/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#where-it-runs)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](#contributing)
[![Languages](https://img.shields.io/badge/typing-Ti%E1%BA%BFng%20Vi%E1%BB%87t%20%7C%20English-257de0)](#features)
[![License](https://img.shields.io/badge/license-MIT-555)](LICENSE)

[**Get it on Google Play**](https://play.google.com/store/apps/details?id=com.terasumi.sellerkeyboard) · [Why this keyboard](#why-this-keyboard) · [Build it](#quick-start) · [Features](#features) · [Benchmark](#benchmark) · [FAQ](#faq) · [Docs](#documentation)

<img src="images/readme/typing.png" alt="Typing Vietnamese with Telex, with word suggestions above the keys" width="200">
<img src="images/readme/replies.png" alt="Saved replies opened inside the keyboard" width="200">
<img src="images/readme/calculator.png" alt="The seller calculator inside the keyboard" width="200">
<img src="images/readme/home.png" alt="The home screen of the app" width="200">

<sub>Formerly <strong>Seller Keyboard</strong>. Same app, new name: updating keeps your saved replies.</sub>

</div>

## Why this keyboard?

- **Answers are one tap away.** Write a reply once, then insert it from the keyboard or by typing its `/shortcut`. Blanks such as `{{name}}` are filled in before the text reaches the chat, so a half-finished template never goes out.
- **Made for Vietnamese.** Telex works on the whole word, so tone and mark keys may come anywhere after the vowel (`tieengs` and `tiengse` both give `tiếng`). English words mixed into a Vietnamese sentence stay as you typed them.
- **The seller's tools are in the keyboard.** Products and promotions, a calculator with seller formulas, clipboard history, Vietnamese–English translation and voice typing open where the keys are.
- **You press Send, always.** The keyboard only inserts a draft that you can read and change. It does not read incoming messages, use an accessibility service or list your installed apps.
- **Private where it matters.** Suggestions, clipboard, replies, translation and voice turn off in password and one-time-code fields, and in any app you mark as private.

## Works with

| Where you type | What the keyboard does |
| --- | --- |
| Any app with a text field (Zalo, Messenger, Telegram, a browser) | Types and inserts replies, products, results and translations as text |
| An app that accepts pictures from a keyboard | Also inserts the pictures of a reply or product, one at a time |
| An app that takes text only | Says so, and inserts the text or the link instead |
| An app you gave its own settings | Switches language, height, toolbar tools and reply pack by itself |
| Password and one-time-code fields | Keys only: no suggestions, learning, clipboard or seller tools |
| A connected physical keyboard | Types Telex as well, and leaves shortcuts to the app |

## Where it runs

| Feature | Needs |
| --- | --- |
| Typing, replies, products, calculator, clipboard, emoji | Android 8.0 (API 26) or newer |
| Offline translation | Android 11 or newer, and one model download over Wi-Fi |
| Voice typing | A speech recognition service on the phone, and the microphone permission |
| Inline password-manager suggestions | Android 11 or newer, and a password manager that supports them |

## Get the app

**[Install it from Google Play](https://play.google.com/store/apps/details?id=com.terasumi.sellerkeyboard)**, which also keeps it up to date. The [latest release](https://github.com/TongDucThanhNam/ekc/releases/latest) has the same build as an APK, signed by Google Play, for phones without the Play Store.

Open the app once. It walks you through turning the keyboard on, switching to it and writing your first reply.

## Quick start

This part is for building the app yourself.

### Set up with your AI agent

Paste this into Claude Code, Codex, Cursor or any coding agent, in the folder where you want the project:

```text
Set up https://github.com/TongDucThanhNam/ekc for me: clone it with
`git clone -c core.longpaths=true`, read README.md and AGENTS.md, then run
`.\scripts\setup-dev.ps1`. It only checks the machine and writes local.properties.
If it reports a missing JDK or SDK package, tell me what you want to install and ask me first.
When it passes, run it again with -Verify to build the debug app and run the unit tests,
and show me any failure as it is.
```

### Set up by hand

You need Git, JDK 17 and these Android SDK packages: `platform-tools`, `platforms;android-36`, `build-tools;36.0.0` and `ndk;27.0.12077973`. No signing key, Google Services file or backend account is needed for a debug build.

<details open>
<summary><strong>Windows (PowerShell)</strong></summary>

```powershell
git clone -c core.longpaths=true https://github.com/TongDucThanhNam/ekc.git
cd ekc
.\scripts\setup-dev.ps1 -Verify
```

`setup-dev.ps1` checks Java and the SDK packages, writes the ignored `local.properties`, then builds the debug app and runs the unit tests. It installs nothing, accepts no SDK licence and leaves your global Git settings alone. If the SDK is not found, pass `-SdkRoot 'C:\Android\Sdk'`.

</details>

<details>
<summary><strong>Linux and macOS</strong></summary>

Point `ANDROID_HOME` at your Android SDK and `JAVA_HOME` at JDK 17. The setup script and the scripts in `scripts/` are written for Windows; the Gradle build does not need them.

```bash
git clone https://github.com/TongDucThanhNam/ekc.git
cd ekc
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

</details>

<details>
<summary><strong>Android Studio</strong></summary>

Use a version that supports Android Gradle Plugin 9.1. Open the repository root, choose JDK 17 for Gradle, sync, then select the `app` module and the `debug` variant.

</details>

### Turn on the keyboard

Install the debug build on a phone or emulator:

```powershell
adb devices -l
.\scripts\setup-dev.ps1 -Install -Serial <device-id>
adb -s <device-id> shell am start -n com.terasumi.sellerkeyboard/.HomeActivity
```

The app then walks you through the rest: enable the keyboard in Android's settings, switch to it, and write your first snippet. The home screen has a box to try it in: type `tieengs Vieetj` and you get `tiếng Việt`.

## Features

| Feature | What you can do | Notes |
| --- | --- | --- |
| Saved replies | Search by title, tag or `/shortcut`; mark favourites; sort by smart order, recent, A–Z or category | Up to 5 pictures per snippet |
| Reply blanks | Write `{{name}}` in a reply and fill it in when you use it | A reply with an empty blank is not inserted |
| Reply packs | Export replies as text and import them on another phone | You check the content before anything changes |
| Products and promotions | Insert name, price, link, promotion and picture | Warns when the saved data is over 30 days old; pictures need an HTTPS link you may share |
| Calculator | Ordinary sums, plus discount, markup, target margin, platform fee, shipping per item, quantity total and profit | Results are estimates, rounded to a whole đồng ([formulas](docs/seller-calculator-formulas.md)) |
| Clipboard | Paste recent copies, pin them, find replies that match a copied message | 20 unpinned items for up to 30 days; skips one-time codes, card numbers and messages about passwords |
| Translation | Vietnamese ↔ English for a draft or the selected text, with undo | Runs on the phone with ML Kit |
| Voice typing | Speak, read the result, then insert or discard it | Your phone's speech service may use the network; the keyboard says when |
| Suggestions | Vietnamese and English words, spelling corrections, your own words | Your words are stored on the phone only |
| Keyboard per app | Own language, height, tools and reply pack for each app, or private mode | |
| Look and feel | Keys with the size and spacing of Gboard, light or dark theme, three heights, one-handed mode, number row, symbols on the letter keys, key borders, high contrast, sound and vibration | Colors follow the wallpaper on Android 12 and later |

**Not there yet:** glide typing, [handwriting](docs/handwriting-feasibility.md), GIFs and stickers, and languages other than Vietnamese and English. Code for a cloud backup of snippets exists, but it is switched off in the app.

## Benchmark

40 typical seller messages, from greetings and prices to shipping and returns, written in another app by scripted taps on an Android 16 emulator (12 July 2026):

| Keyboard | Correct drafts | Median taps | Median time |
| --- | ---: | ---: | ---: |
| Gboard | 40/40 | 41 | 7.7 s |
| This keyboard, default | 40/40 | 41 | 7.3 s |
| This keyboard, with replies set up | 40/40 | **8** | **5.3 s** |

Read this as a count of steps, not as typing speed: a script tapped at a fixed pace, so no person and no physical phone was measured. The typing core has been rewritten since, and the comparison has not been repeated. Method: [seller workflow benchmark](docs/seller-workflow-benchmark.md).

## FAQ

<details>
<summary><strong>I used Seller Keyboard. Do I lose my replies?</strong></summary>

No. It is the same app on Google Play, so the update keeps your saved replies and their pictures. The exceptions are the APKs of the 2024 GitHub releases and builds you made yourself. They are signed with a different key, so Android makes you remove them first, and their replies go with them. If the app has **Import and export replies** on its home screen, export them before you remove it.

</details>

<details>
<summary><strong>Does it send what I type to a server?</strong></summary>

No. Typing, suggestions, replies, clipboard and your own words are handled on the phone. The network is used only when you ask for something that needs it: downloading the translation model, loading a product picture from its link, or voice typing if your phone's speech service works online. ML Kit also contacts Google for model updates and usage metrics, without your text. Details: [privacy boundaries](docs/privacy-boundaries.md).

</details>

<details>
<summary><strong>Can it reply to customers by itself?</strong></summary>

No, on purpose. It cannot see incoming messages and never presses Send. It puts a draft in the text field and you decide.

</details>

<details>
<summary><strong>Why did only the text arrive, without the picture?</strong></summary>

The app you are typing in decides whether it takes pictures from a keyboard, and in which text fields. When it does not, the keyboard says so and inserts the text or link.

</details>

<details>
<summary><strong>The keyboard is selected, but it does not appear on my emulator.</strong></summary>

The emulator reports a connected physical keyboard, so Android hides the one on the screen. Turn it back on with `adb shell settings put secure show_ime_with_hard_keyboard 1`, then tap the text field again.

</details>

<details>
<summary><strong>English suggestions are wrong in a build I made on Windows.</strong></summary>

The word list was checked out with Windows line endings, which the app cannot read. The repository's `.gitattributes` prevents this for new clones. In an older clone, pull the latest version, delete `app/src/main/assets/english_words.txt`, run `git checkout -- app/src/main/assets/english_words.txt` and build again.

</details>

<details>
<summary><strong>The clone failed on Windows with "Filename too long".</strong></summary>

Clone with `-c core.longpaths=true`, as in the quick start. To finish a clone that already failed, run `git config --local core.longpaths true`, list what is missing with `git ls-files --deleted`, and restore those files with `git restore --source=HEAD --worktree -- '<missing-path>'`. If `.git/index` itself is missing, run `git read-tree HEAD` first. Do not use `git reset --hard` if you have local work.

</details>

<details>
<summary><strong>Do I need the Convex backend?</strong></summary>

No. The Android app builds and runs without it. For work on the optional backup backend, install [Bun](https://bun.sh), run `bun install --frozen-lockfile` and follow the [backend smoke guide](docs/qa/convex_backup_smoke.md). Never commit `.env.local`.

</details>

## Documentation

| Guide | What it covers |
| --- | --- |
| [Keyboard behaviour](docs/keyboard-behavior-spec.md) | Telex, Shift, gestures and how the keyboard talks to the app being typed in |
| [Privacy policy](docs/privacy-policy.md) | What stays on the phone and what can leave it, for users, in English and Vietnamese |
| [Privacy boundaries](docs/privacy-boundaries.md) | What is read, stored or sent, and what turns off in sensitive fields |
| [Clipboard boundaries](docs/clipboard-platform-boundaries.md) | What Android allows, and what the clipboard history leaves out |
| [Calculator formulas](docs/seller-calculator-formulas.md) | Every seller formula and how results are rounded |
| [Seller workflow benchmark](docs/seller-workflow-benchmark.md) | The 40 scenarios and how they are measured |
| [Capability matrix](docs/competitive-keyboard-matrix.md) | What is done, what still needs evidence, what was postponed |
| [Test gates](docs/qa/test_gates.md) and [manual QA](docs/qa/00_manual_qa_matrix.md) | Automated and by-hand checks before a release |
| [Play data safety](docs/play-data-safety-review.md) | Permissions and the data map for Google Play |
| [Dependency decisions](docs/dev-lint-cleanup.md) | Why some libraries are held at an older version |
| [Product plan](docs/eragear-keyboard-copilot-plan.md) | The move from Seller Keyboard to Eragear Keyboard Copilot |

## Contributing

Bug reports are most useful with the app you were typing in, your Android version and the exact keys you pressed: [open an issue](https://github.com/TongDucThanhNam/ekc/issues). Pull requests are welcome; [AGENTS.md](AGENTS.md) has the project layout, code style and commit format.

```powershell
.\gradlew.bat :app:assembleDebug              # debug APK
.\gradlew.bat :app:testDebugUnitTest          # unit tests, no device needed
.\gradlew.bat :app:lintDebug                  # Android lint
.\gradlew.bat :benchmark-host:installBenchmark  # helper app that the device tests type into
.\gradlew.bat :app:connectedDebugAndroidTest  # needs a connected device or emulator
```

Use the committed Gradle wrapper. The project stays on compile SDK 36, so some libraries are held back on purpose, with the reason next to the version in [`app/build.gradle.kts`](app/build.gradle.kts). Release builds are unsigned until you copy `keystore.properties.example` to `keystore.properties`, which Git ignores, and fill in your own key.

Built with Kotlin, [Jetpack Compose](https://developer.android.com/compose), [ML Kit](https://developers.google.com/ml-kit/language/translation) and [Glide](https://github.com/bumptech/glide). It learned from Android's guides on [input methods](https://developer.android.com/develop/ui/views/touch-and-input/creating-input-method) and [image keyboards](https://developer.android.com/develop/ui/views/touch-and-input/image-keyboard), [Compose Keyboard IME](https://github.com/THEAccess/compose-keyboard-ime), [KeyboardApp](https://github.com/IBRUTALI/KeyboardApp), [Google Voice Typing integration](https://github.com/johnjamesmiller/google-voice-typing-integration) and the [Material 3 keyboard design](https://www.figma.com/design/kw9CGigo5HLvBg9EERw9cC/Android-Keyboard-%E2%80%93%C2%A0Material-3-UI-Kit-(Community)?node-id=14-10749&node-type=FRAME&t=SSti3FEp9NBVNxpe-0).

Made by [Tống Đức Thành Nam](https://tongducthanhnam.id.vn): [X](https://twitter.com/tongducthanhnam) · [LinkedIn](https://linkedin.com/in/tong-duc-thanh-nam) · [email](mailto:tongducthanhnam@gmail.com). If this keyboard saves you time, a ⭐ on GitHub helps other sellers find it.

## License

MIT. See [LICENSE](LICENSE). The English word list has its own [sources and notices](app/src/main/assets/licenses/english_words.txt).
