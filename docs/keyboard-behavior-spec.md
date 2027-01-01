# Keyboard Behavior Specification

Status: foundation specification, 2026-07-11; updated for the rewritten typing core and key surface, 2026-12-28, and for the editor contract and the feel of the keys, 2026-12-29

This document defines semantic behavior independently from labels and composable layout. Numeric gesture values remain product estimates until measured on the reference device.

## Editor session

Each `onStartInput` creates a new monotonically identified session containing editor class/variation, action, multiline permission, sensitivity, initial caps mode, package name and profile, supported content MIME types, language, active surface, and candidate source. Selection, current caps mode, and composition are not part of the session: they change with every key, and publishing them would redraw the keyboard each time. The text tracker owns them. A service-owned runtime coordinator retains immutable Shift/key-surface state across input-view recreation and resets it at the editor-session boundary. Callbacks and asynchronous results carrying an older session identity are ignored.

`onFinishInput`, service destruction, or a new editor session must finish or cancel composition, stop repeats and gestures, clear inline/completion views, and discard bounded surrounding context.

## Text tracking and Telex

The keyboard keeps its own copy of the text around the cursor and updates it with every edit it makes. It reads from the editor only when a session starts or when the editor reports a selection that none of the keyboard's own edits explains. Reports that arrive late, for an edit the keyboard already moved past, are ignored. Typing therefore stays correct in editors that answer slowly.

Telex works on the whole word before the cursor, not on the last key only:

- Tone and mark keys may come anywhere after the vowel (`tieengs`, `tiengse`), and moving the cursor back to the end of a word continues that word.
- Typing a tone or mark key twice undoes it and leaves the letter.
- A word that cannot be Vietnamese is left as typed. A known loanword that Telex turned into something that is not a Vietnamese word is restored when the word ends (`data`); if the Vietnamese spelling is a word, it stays.
- Tone placement follows the setting: `hòa`, `khỏe`, `thúy` by default, `hoà`, `khoẻ`, `thuý` when modern placement is on.

Telex and automatic capitals stay on in private profiles and in editors that disable writing tools, because neither stores nor offers anything. Password and one-time-code fields turn both off. A field that takes only ASCII (`IME_FLAG_FORCE_ASCII`) turns Telex off.

A connected keyboard types Telex as well. Only letters pass through the keyboard, and Backspace while a word is being composed. Every other key ends the word and reaches the app unchanged, so shortcuts, arrows and Enter keep their meaning.

## Shift state machine

States are `Lowercase`, `OneShotShift`, `HeldShift`, and `CapsLock`. Layout/surface selection is separate from Shift.

| Current state | Event | Next state | Effect |
|---|---|---|---|
| Lowercase | Shift tap | OneShotShift | Render uppercase letters |
| OneShotShift | Shift tap within system double-tap timeout | CapsLock | Render uppercase; expose locked state |
| OneShotShift | Shift tap after timeout | Lowercase | Render lowercase |
| CapsLock | Shift tap | Lowercase | Unlock |
| OneShotShift, Lowercase | A letter goes down while a finger stays on Shift | HeldShift | Uppercase for every letter until that finger lifts, also where a sentence begins and touching Shift had just turned the capitals off |
| HeldShift | The finger on Shift lifts | Lowercase, or OneShotShift where a sentence begins | None |
| OneShotShift | Commit alphabetic code point | Auto caps evaluation | Commit uppercase and recompute cursor caps mode |
| OneShotShift | Space, delete, cursor move, layout switch, tool open | OneShotShift unless editor caps reconciliation supersedes it | Non-letter actions do not consume the state |
| Any | New/restarted editor | Editor-derived state | Seed from `initialCapsMode`, field policy, then cursor caps mode |
| Any | External selection/edit update | Reconciled state | Ignore stale callback; preserve explicit CapsLock unless session changes |

Email, URI, password, SKU/order/tracking-like contexts do not receive automatic capitalization. Manual Shift remains available where the layout permits it.

## Semantic actions

UI keys emit typed actions: insert text/code point, delete backward, delete word or selection, move cursor, set shift mode, perform editor action, switch surface/layout, accept candidate, open seller tool, insert reviewed template, and commit rich content with fallback. Display labels are never used as the protocol.

All multi-step replacements use a balanced batch edit. Input-connection calls stay ordered and on the IME dispatch path; candidate, database, model, image, and network work do not run there.

## Field and action policy

| Editor signal | Key field | Candidate/seller policy | Enter/action behavior |
|---|---|---|---|
| Text, normal | Alphabet | Allowed unless private profile | Declared action; newline if multiline without a declared action, or if the editor sets no-enter-action |
| Email | Email layout with `@` and period | No destructive correction | Declared action |
| URI | URI layout with slash and period | No destructive correction | Go or declared action |
| Password/visible password | Conservative alphabet or number password | No learning, context, clipboard, voice, translation, seller tools, rich content | Declared action only |
| Number | Integer or signed/decimal variant | No language candidates | Declared action |
| Phone | Phone layout | No language candidates | Declared action |
| Date/time | Date/time numeric variant | No language candidates | Declared action |
| Multiline | Alphabet | Allowed unless sensitive | Insert newline when no explicit action consumes Enter |
| `TYPE_NULL`/unusual | Conservative limited layout | No retained context | Key events/fallback only |

Actions `GO`, `SEARCH`, `SEND`, `NEXT`, `PREVIOUS`, and `DONE` call the matching `performEditorAction`. A seller tool only inserts a reviewable draft; it never invokes Send.

## Delete and gestures

Deletion order is: active selection, composing token/cluster, preceding grapheme cluster, preceding Unicode code point as documented fallback. Never split a surrogate pair. ZWJ sequences, variation selectors, regional-indicator flags, skin tones, and combining marks are corpus cases.

Backspace repeat starts after 400 ms and deletes a character every 50 ms; after 18 characters it deletes a word every 140 ms [estimates pending same-device comparison]. It stops on up, cancel, session change, pointer-policy exit, input-view finish, or service destruction.

Sliding left on Backspace selects word by word, one more for every 24 dp, and deletes the selection when the finger lifts. Sliding on Space moves the cursor by one visible character for every 11 dp and never stops inside an emoji. The slide begins after 24 dp on Backspace and 18 dp on Space: a tap that slips less than that is still a tap. The text around the cursor is read once, when the slide begins. At either end of the text the cursor stops, and it comes back as soon as the finger turns around. Velocity never bypasses the distance threshold. A second finger, or a gesture that the system takes away, cancels the slide and puts the cursor back.

Typing keys accept overlapping fingers: when a second finger goes down before the first is up, the first key is committed at once, so letters keep the order in which they were touched. Holding a letter for 300 ms (a setting, from 150 to 600 ms) opens its alternatives; sliding selects one, lifting inserts it, and sliding far below the key leaves without typing. Holding Space for the platform long-press timeout switches the language when the finger lifts; where there is only one language it is a plain Space however long it takes. Holding the emoji key does the same with the list of keyboards, where the device has others; a small globe on the key says so. Whether a touch was a tap or a hold follows from the times of the touch itself: a phone that stalls while a finger lifts must not turn a letter into its symbol.

Shift acts as soon as it is touched, so it applies to the very next key. Keeping a finger on `?123` while another types symbols goes back to the letters when it lifts. A quick tap whose finger lifts before the first symbol is typed stays on the symbols.

Touch areas cover the whole surface. The gap below a key belongs to that key, and so do the 8 dp below the last row, where the navigation bar leaves room for them.

## How keys feel

Feedback is given when the finger lands, not when the letter appears, on a thread of its own.

| What happens | Vibration | Sound, if on |
|---|---|---|
| A key goes down | Click | Key, Space, Delete or Return of the phone |
| A held Backspace deletes again | Light tick each time, none once the text is empty | Delete |
| A key is held long enough for its second job | Click | None |
| A slide reaches the next character, word or alternative | Light tick | None |

The vibration is the best the motor offers: the clicks and ticks made for the phone at the chosen strength (Android 11), else the predefined ones in three strengths, else the motor switched on for at most 20 ms. It is marked as touch feedback, so it follows the phone's own setting for that. Moving the sliders for strength and volume plays a sample.

A pressed key is highlighted and shows its letter above it, one for each finger. After the finger lifts, the highlight fades for 110 ms; the letter stays for 50 ms and fades for 60 ms. The next key never waits for that. All of it happens while drawing, without composing anything again.

## Spaces and punctuation

When the setting is on, a second Space after a word turns the first into a full stop, and an immediate Backspace takes that back.

## Candidate behavior

Context-strip priority is sensitive suppression, inline autofill, editor completion, explicit seller workflow, text candidates, clipboard suggestion, then explicit-source seller-topic suggestion. Provider changes never alter keyboard height.

Suggestions match by letters first and by marks second: `k` can offer `không`, and a word typed with a mark is never answered with a word that contradicts it. Missing letters lower the score. A suggestion replaces typed text only when the user taps it. What it replaces is the word at the cursor at that moment, not the one it was computed for: the strip can be a letter behind fast typing. The same holds for a reply offered for a typed `/shortcut`.

A tapped suggestion brings a space along. Punctuation typed next goes in front of that space (`recommend, `), and a Space typed next is not added to it.

The keyboard never corrects a word by itself, and Space only adds a space.

English words are suggested while Vietnamese typing is on, for people who write Vietnamese but are not sure how an English word is spelt:

- Letters that cannot be Vietnamese (`reccom`, `shi`) are answered with up to three English words, misspelt or not. `reccommend` offers `recommend`.
- Letters that can be Vietnamese keep their Vietnamese suggestions first; from three letters on, the last place is for a likely English word. When Telex has turned an English word into something else (`list` into `lít`), that place offers the word as it was typed.
- Fewer than four letters are completed but not checked for mistakes: they have too many neighbours.
- With Vietnamese typing off, every place is for English.

Telex leaves an English word as it was typed when its keys do not make a Vietnamese syllable: `different` and `coffee` keep both letters. A key that is repeated on purpose still gets a word past Telex: `hiss` gives `his`. An English word whose keys do make a real Vietnamese word becomes that word (`list`, `last`, `cost`, `car`).

The list is `app/src/main/assets/english_words.txt`, made by `scripts/build-english-words.py`. It is read once per process, off the main thread; until then typing works without it.

Text that was just copied is offered as a chip. In a chat, opening replies from that chip ranks them by the topic of the copied customer message, not by what the seller is typing.

Protected tokens (email, URL, phone, money, SKU, order/tracking/discount IDs, product slugs, hashtags, mentions) get no spelling suggestions.

## Template and rich-content behavior

A template can have blanks with any name, written as `{{tên khách}}`. The app inserts the usual ones from a row of chips. A blank is matched with copied text by what it means, so `{{giá}}`, `{{gia}}` and `{{price}}` are the same. The review surface shows the text with its open blanks highlighted, and its one button leads from blank to blank and then inserts. A tapped shortcut such as `/gia` goes straight to that surface, and the reply replaces the shortcut.

A parameterized template is committed only after every required variable is resolved and the user confirms the review surface. The insert is atomic and opens an exact-suffix, session-scoped immediate-Backspace undo window; a changed suffix, cursor move, unrelated action, or session change closes it. The pictures of a reply are shown below its text and inserted one tap at a time, after the text: many chat apps send a picture as soon as they get it. A picture that loads late is dropped, with its replacement text, if another field has been opened meanwhile. Rich content is offered only when MIME negotiation succeeds; rejection or unsupported MIME falls back to reviewed product text and URL without losing data.

## Moving between the letters and the panels

A panel fades in over 130 ms while it rises by a fourteenth of its height, after the page before it has faded out in 60 ms. The keyboard keeps its height throughout, so the app behind it is not laid out again. Android's setting for animation speed applies, and the keyboard appears without a transition when it opens in another field.

The letters stay composed underneath a panel. Going back to them takes keys from the first frame on, also while they still fade in. A key that is held when a panel covers it is let go. A page that fades out takes no touches.

The first place of the toolbar holds the settings on the letters, the way back to them on a panel, and the way back to the suggestions when the tools were opened on top of those. Every other tool keeps its place.

Rotating the phone, attaching a keyboard or changing the theme lays the keyboard out again without starting it anew (Android 12 and later), so a panel stays open while the text field stays the same.

The replies panel opens with the list it showed last, and reads it again in the background.

## Typing inside a panel

The search fields and blanks of the panels are typed with the regular keys at their full size, with Telex. While one is being typed into, the strip shows its text in place of the tools, with a button to go back and one to clear. Nothing of it reaches the app.

## Calculator

The result shows while typing. Unfinished operators at the end are ignored, and an operator typed after another replaces it. Arithmetic is decimal, so `0,1 + 0,2` is `0,3`. A percentage after plus or minus is taken of what stands before it: `350.000 − 10%` is `315.000`; elsewhere it is a hundredth. A division by zero has no result, and inserting it shows an error until the next key.

Insert writes the result as `1.250.000,5` into text fields, and as plain digits into number fields, rounded to a whole number where the field takes no decimals. "Whole calculation" writes `2 × 350.000 = 700.000`. After inserting, an operator continues from the result and a digit starts over.

The seller formulas are in `seller-calculator-formulas.md`. The Next key moves between their fields. After inserting, the first field is selected so that the next price replaces it while the percentage stays.

## Voice review

Voice is an explicit context-strip workflow. Before the Android microphone prompt, the companion activity explains microphone use, possible network processing by the installed recognition provider, and that recognition produces a reviewable draft rather than sending or inserting automatically. The fixed-height strip represents listening, processing, result, and error states. A final transcript remains in memory only for explicit Insert, Discard, Retry, or field/session reset. Completion, cancellation, and discard restore the surface that was active before voice opened.

When the provider reports on-device recognition, the strip says so; otherwise it warns that provider network use may occur. Voice remains absent in sensitive/private sessions.

## Translation privacy boundary

Translation accepts only explicit drafted, selected, or pasted text. On API 30+, a scoped native
log guard silences the process log sink only while ML Kit executes the translation task and restores
the previous threshold on every completion/cancel path. On API 26–29, translation is unavailable:
the platform has no supported process-minimum logging API, and the bundled provider was observed
emitting full source text. Model download and SDK operational-metrics disclosures remain visible;
the translated draft is previewed and never auto-inserted or sent.

Translation entry is local state inside the IME and does not attempt to open the IME recursively.
When the source came from an active selection, Insert collapses that selection at its end, preserves
the source, and appends the translated result on a new line. Replace substitutes the exact selected
source; Restore returns that exact original while the replacement session remains valid. Direction
changes clear stale previews, and no translation action invokes the target app's Send command.

## Stable surfaces

The strip above the keys is always 44 dp tall, and every panel is as tall as the letters, so switching never moves the app behind. It shows one source at a time, and a button at its start opens the tools. They stay open until the next letter is typed; suggestions that arrive late do not close them. The key field switches among alphabet, symbols, numeric, phone, emoji, clipboard, and seller layouts within the configured IME height. Utility/one-handed affordances may narrow the field only while primary targets remain at least 48 dp where available. Compact exceptions require measured device evidence and product approval.

The sizes, gaps and key widths are those of Gboard, so that fingers used to it land right here as well. They were measured on screenshots of Gboard 17.7 (portrait with a number row) and 15.1 (the rest), and `KeyboardGeometryTest` holds the portrait keys to within 1 px. Row heights include the gap below the keys, which also accepts touches:

| Preset | Letters | Number row | Letters without a number row | Bottom row | Landscape |
|---|---|---|---|---|---|
| Low | 41 dp | 39 dp | 53 dp | 46 dp | 39 dp |
| Normal | 46 dp | 43 dp | 59 dp | 51 dp | 43 dp |
| High | 53 dp | 49 dp | 68 dp | 59 dp | 50 dp |

The symbol pages have four rows and are as tall as the letters. Normal letter rows are 2 dp below the 48 dp that Android recommends for touch targets: the product owner chose the size of Gboard on 1 January 2027, and High stays above 48 dp. Landscape heights below 48 dp remain release-conditional until same-device accessibility acceptance.

Colors come from the wallpaper on Android 12 and later, and are fixed before that. Symbols on the letter keys are off until the user turns them on, as on Gboard. While they are off, holding a letter offers its accents only.

The bottom row holds symbols, emoji, comma, Space, period, and Enter. The keyboard adds the height of the navigation bar below its last row. Portrait honors the number-row preference; landscape removes the number row to protect editor visibility. Extract/fullscreen IME mode is always disabled so landscape remains an in-place editor experience.

Language switching supports both platform and in-keyboard paths: Android exposes Vietnamese (`vi-VN`) and English (`en-US`) keyboard subtypes, while long-press Space toggles VI/EN only when the active profile is bilingual. A profile fixed to Vietnamese or English suppresses the in-keyboard toggle.
