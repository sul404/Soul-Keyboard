# Soul Keyboard

Android IME in Kotlin and Compose. The release application ID remains `com.example.myapplication.backup` to support updates from 0.39.1 with the same signing certificate.

## Soul Translate in 0.40

Tap the translation icon in the suggestions strip. Soul Translate is the default for new users. The keyboard keeps existing choices, including disabled translation and the on-device ML Kit translator. To switch, open **Suggestions → Sentence translation → Soul Translate**. Pick IQ for Arabic with familiar Iraqi words, AR for standard Arabic, or another target. Enter text and tap Translate for a preview. Tap the result or the check mark to insert it, or go back to edit. Enter requests a preview while editing and inserts the result while previewing. The keyboard never presses Send in this mode.

For requests longer than 150 ms, the translation icon becomes a spinning ring and a highlight moves under the input. Both match your keyboard theme. Disabling animations in Android gives a static indicator. Changing the text or language cancels the pending Soul translation. Closing the panel discards it. A failed request leaves your sentence available for editing or retry.

The bundled dictionary recognizes 402 phrases and multiple input spellings. Bengali (BN) and Indonesian (ID) each include 64 common phrases offline. Both can be used as a source or target with Soul Translate 1.3. For other sentences, issue a device key from the activated [Soul Translate site](https://soul-translate.soulkeyboard.workers.dev) and verify the key in settings. Once linked, the keyboard sends the requested sentence and language settings to the service only after an explicit action. It is disabled in password fields and fields requesting no personalized learning. Recent results stay in panel memory for up to ten minutes. The device key is protected using Android Keystore and excluded from the settings backup. The existing on-device translation option is still available.

## Implemented
- 16 selectable language layouts: English, Arabic, French, German, Spanish, Portuguese, Italian, Turkish, Persian, Urdu, Russian, Ukrainian, Greek, Hebrew, Dutch and Swedish. The globe cycles only enabled languages; English/Arabic remain enabled by default. Basic controls can be deleted individually in the editor. Added layouts include accented letters or language variants on downward swipes.
- Independent multi-pointer touch tracking, including overlapping two-finger typing and key margins. Actions run immediately on release; double swipes and their delay have been removed.
- Each key supports tap/up/down actions. Upper and lower hints are drawn; the uppercase version of the same single letter is hidden.
- Gesture columns: one to four, optionally split into two rows. Right side: swipe left deletes a character; swipe right deletes a whole word, including its suffix after the cursor. Left side: swipe left locks Shift; swipe right selects Shift for one letter. Existing non-default user assignments are preserved. Optional zone colors use shades of one base color and smooth transitions behind keys.
- Eight-column, five-row numbers layout: symbols on the left and 789/456/123/0 on the right, no top operator row, one Enter in the bottom row. Less common symbols are available on upward swipes. Keys are wider than the previous ten-column layout; zero spans two cells. Page changes are deferred until touch dispatch completes.
- Space: swipe up for period, down for a question mark. Globe: tap switches language, swipe up opens settings, swipe down opens the system keyboard picker.
- One custom theme with seven editable colors, key opacity, and a smooth 0–3000 ms highlight fade (default 1500 ms). Portrait/landscape height and portrait width are global; landscape uses the right half of the screen. The candidate strip and bottom-gap measurements no longer change across pages.
- Bottom gap is adjustable from zero to two reference-row heights, using a four-row reference for all pages. Zero removes it. Android system navigation space is separate. Letter, number and downloaded-emoji pages keep the same measured height.
- Grid editor: 4–20 columns, 1–10 rows, 1×1 new keys, fixed one-row height, quarter-cell widths (minimum 0.25), per-row cell count and quarter-cell offset from either physical side. Long-press dragging swaps occupied keys; differing widths slide neighbouring keys if needed, or reject insufficient space without losing keys. Empty-space drops snap to quarter cells. Undo restores exactly one previous edit, including deletion/reset. Old custom layouts are migrated with original JSON retained as layout_legacy_<name>.
- Local suggestions: exact match, frequent prefix completions and one-edit corrections, up to five distinct choices. Font size and bar height are adjustable.
- Dictionary downloads are exposed in the Dictionaries settings tab. A verified dictionary is available for every supported language and selected automatically for the active layout. Downloads are optional; after download, queries run offline.

## Dictionaries and attribution
The app uses the MIT-licensed cdict engine from Jules Aguillon, revision c69e3a1f9f636050e5c06ac7ddaa6dabf6d6bfd4:
https://github.com/Julow/cdict

The native source is included in app/src/main/cpp/cdict and its Java binding in app/src/main/java/juloo/cdict. Local changes to the JNI source add allocation checks and free the dictionary descriptor array. The MIT notice ships in app/src/main/assets/licenses/cdict-MIT.txt and is visible in settings.

Download URLs follow Unexpected Keyboard's v1 convention:
https://raw.githubusercontent.com/Julow/Unexpected-Keyboard-dictionaries/refs/heads/main/v1/en_US.dict
https://raw.githubusercontent.com/Julow/Unexpected-Keyboard-dictionaries/refs/heads/main/v1/ar.dict

The transport uses Accept-Encoding: identity and explicit gzip decompression, just as upstream. SHA-256 checksums of the decompressed files are verified before native parsing and installation. Writes are atomic. Checksums for all 16 dictionaries were read from the upstream v1/dictionaries.xml catalog on 2026-10-05. If upstream changes those files, update verified checksums before accepting new data.

Word lists originate from https://codeberg.org/Helium314/aosp-dictionaries, as documented in https://github.com/Julow/Unexpected-Keyboard-dictionaries. The dictionaries are downloaded from that repository on request and are not bundled in the APK. No GPL application code from Unexpected Keyboard is included.

## Input behavior
Dictionary loading, surrounding-text reads and searches run on a worker. A short coalescing interval applies only to suggestions, never key input. Results are discarded if the editor, cursor, selection or current word changes. Suggestions are disabled for password, numeric and no-suggestion fields. Typed text is neither persisted nor sent to the dictionary server.

## Build
Open this directory in Android Studio. SDK 36, NDK 27.0.12077973 and CMake 3.22.1 are used. Native libraries are built for arm64-v8a, armeabi-v7a, x86 and x86_64 with 16 KB page alignment.

PowerShell:
    $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
    .\gradlew.bat :app:assembleDebug
    .\gradlew.bat :app:testDebugUnitTest :app:lintDebug

APK: app/build/outputs/apk/debug/app-debug.apk

Build an unsigned ARM64 release with `./gradlew :app:assembleRelease -PsoulArm64`.
Before publishing, verify the signed APK with `apksigner verify --print-certs` and inspect
the packaged manifest with `aapt2 dump xmltree --file AndroidManifest.xml APK` to confirm
that `android:testOnly` is absent or false.

Kotlin runs in-process to avoid the Kotlin daemon connection failure observed on this machine.

## Verification
Regression tests cover physical two-pointer MotionEvents, switching numpad back to letters, key-margin hits, immediate swipes, cancellation, editable/persisted layouts, swipe labels, Arabic word boundaries, suggestion ordering/deduplication, stale candidate rejection, password filtering, gzip decoding and checksum validation.

The local tests use JUnit and Robolectric; these do not replace testing the IME in device apps. Device checks for this revision are recorded below.

Manual device checks:
1. Install the updated APK, enable/select Soul Keyboard, and open a text field.
2. Type quickly with two fingers. Switch 123 → ABC repeatedly and type again.
3. Verify Shift, Backspace, Enter/Send/Done, immediate zone swipes and Space up/down.
4. Check top/bottom hints, half-row bottom space, portrait and right-half landscape.
5. Download the selected language dictionaries from settings. Type “keyb” in English and an Arabic word prefix; select a candidate. Repeat offline.
6. Move the cursor while a suggestion is pending, switch fields, and test a password field.
7. Delete a default key in the editor; reopen the keyboard and verify persistence. Restore Default to restore its standard layout.


Verification on 2026-10-05: assembleDebug, testDebugUnitTest and lintDebug succeeded. All 37 local tests passed (36 regression tests plus the template test). Lint reported warnings, no errors. Both upstream dictionary downloads were gzip-decoded and matched their published SHA-256 checksums. Native arm64 LOAD segments use 0x4000 alignment. Physical-device IME behavior and native dictionary queries still require device verification.

## Unicode emoji pack (0.3)
Source: https://www.unicode.org/Public/emoji/latest/emoji-test.txt
The optional pack downloads the official fully-qualified sequences and emoji components, deduplicates forms, and retains Unicode group order. The browser has categories, a scrollable recycled grid, recent emoji, and letters/language/space/delete/enter controls. Skin-tone and family variants are included individually. This downloads Unicode sequences, not a replacement emoji font: rendering depends on Android and the receiving app. No font or image pack is claimed.

Settings provide install, manual update, delete (also clears recent emoji), and automatic updates. When enabled after installation, opening the emoji page checks weekly in a separate background worker; failed attempts are retried after six hours. No update work blocks typing. HTTPS downloads are bounded to 2 MiB, parsed with version/footer/status-count checks and installed atomically. Failed updates preserve the existing pack. A deletion generation prevents an in-flight update from reinstalling a deleted pack. Deletion returns to the editable small emoji layout. Recent emoji are not stored from password/numeric/no-suggestion fields.

Unicode license: app/src/main/assets/licenses/Unicode.txt, also shown in settings. The full Unicode source snapshot in app/src/test/resources is used only by tests and is not packaged in the APK.

## 0.3 validation
Tests additionally cover all language layouts, quarter-grid validation, equal/different-width and cross-row swaps, rejected moves, row offsets, remaining key width, old-layout migration and backup, language cycling, row and bottom-gap persistence, official Unicode parsing, failed updates, deletion during download, and browser insertion/return controls.

Device check on 2026-10-05: installed 0.3 with adb install -r (Success), verified installed versionCode 3/versionName 0.3, launched the grid editor and inspected its screenshot. The complete physical-device IME/emoji interaction checklist remains for hands-on testing; automated browser/typing tests ran in Robolectric. Lint: 0 errors, 41 warnings.

## 0.4–0.5 interaction and settings updates
- Arabic defaults match the supplied image: 11 columns, rows `ضصثقفغعهخحج`, `شسيبلاتنمكط`, `ذءؤرىةوزظد` plus Backspace. All language bottom rows now use Numbers / Globe / Space / Period / Enter; the slash key was removed and its width added to Space. Only Space absorbs differences in language grid width.
- Default top-row letters use upward swipes for capitals and downward swipes for digits. Second-row downward swipes provide symbols; lower rows retain language variants and remaining symbols.
- Tap Shift for one uppercase letter; hold for Caps Lock; tap again to turn it off. The inverted-chevron key stays visually active until the state is consumed or disabled. Hold Backspace or Space to repeat, including in the emoji browser. Cancellation, swiping and release stop repeat without an extra release action.
- Editor keys use one native touch owner, supporting actual drag-and-drop inside the scrollable settings page. Add rows above/below, move rows in row settings, delete rows and their keys, or undo once. Default row offsets are represented explicitly. Create named layouts with an explicit language and select the active layout for that language.
- Settings are English and use a consistent neutral/blue palette, swipeable tabs and a live keyboard preview. Instructions and license/source links are collected in Help & sources. Emoji categories are icon-only and use compact 36 dp cells with automatic column count.
- Layout export/import uses the Android document picker, without broad storage permissions. Export one or all layouts. The UTF-8 `soul-keyboard-layouts` version-1 JSON package includes each layout's language, kind, keys, actions, quarter-cell geometry and row settings. Imports are bounded to 2 MiB / 64 layouts and validated completely before one preference transaction. Unknown language/version, invalid geometry or actions reject the whole package. Letter layouts get new IDs and do not replace or activate existing layouts. The import review explicitly identifies replacement of included shared number/emoji pages. Previous shared-page JSON is backed up in preferences.

## Updating existing installations
User-edited layouts remain unchanged. Use Layouts → select a layout → Reset layout to adopt its new defaults, or export it first. The old default gesture map upgrades to the new map; customized gestures remain intact, and Reset gestures applies the new defaults explicitly.

## 0.5 verification (2026-10-06)
The Android build, local regression suite and lint are run after each implementation phase. Tests include fading, gesture migration, one-letter Shift from Caps Lock, numeric-layout occupancy, exact Arabic reference rows, repeat/cancellation, editor drag persistence, language-aware import/export and rejection of invalid packages. No physical Android device was connected for the 0.5 verification; installation and full device-app checks remain manual.

Final 0.5 checks: assembleDebug, testDebugUnitTest and lintDebug succeeded; all 60 tests passed, including an actual IME view height comparison across letters, numbers and the downloaded emoji browser. Lint reports 0 errors and 46 warnings.


## 0.6 clipboard, appearance and feedback (2026-10-07)
- Direct page menu replaces the sliding pager; the preview is restricted to Appearance. Gesture-zone coloring now lives in Appearance and uses one backdrop behind candidates, all keyboard pages and bottom padding.
- Enter upward swipe opens clipboard history. Older layouts receive this shortcut only when their Enter upward action is empty. Existing custom assignments are preserved. Downloaded emoji Enter has the same shortcut.
- Clipboard rows show a single ellipsized preview but paste the original complete multiline text. Long press opens an inline Delete/Cancel confirmation. History keeps 50 entries (20,000 characters each, 200,000 total), deduplicates, and remembers deletions across restarts. Only plain text is captured while the IME is visible; sensitive clips and password/no-suggestion fields are excluded. Clipboard preferences are excluded from cloud backup and device transfer.
- Language buttons display the current two-letter code. Default Arabic adds چ above ج and گ above ك, plus secondary پ/ڤ. Every language has comma, quote, apostrophe and colon swipe access; Arabic/Persian/Urdu use the Arabic comma. Capitals, digits and existing language variants are preserved when punctuation displaces lesser-used symbols.
- Same Shift gesture toggles its mode off. Numpad _ and = swap locations. Default key opacity is 50%; saved custom settings remain unchanged.
- Appearance includes independently adjustable sound volume and vibration strength (zero disables). Normal characters, space, delete, Enter and other controls use distinct system sound categories. Sounds respect silent/vibrate ringer mode. Hardware determines available sound samples and vibration amplitude support.
- Color selection uses a swatch palette plus optional hex entry. A separate fade-out color supports pressed → second color → normal transitions; both highlight colors initially match.
- Help uses expandable topic cards and a sources card crediting AOSP Dictionaries / Helium314, compiled files by Julow, cdict and Unicode separately.
- No physical Android device was connected for this revision. Local tests cover clipboard persistence, full-text insertion, sensitive/URI filtering, deletion confirmation, clipboard/emoji/letter page height and return, punctuation/default actions, Shift toggle and feedback preference persistence.

Final 0.6 validation: assembleDebug, testDebugUnitTest and lintDebug succeeded. All 66 tests passed; lint reports 0 errors and 50 warnings. APK delivered as SoulKeyboard-0.6-debug.apk.


## 0.7 icons, clipboard retention and editor commands (2026-10-07)
- Bundled Lucide vector icons replace interface emoji in keys, swipe hints, layout editing, clipboard controls and emoji categories. Emoji content stays unchanged. Source revision bd137e4743c43b4f88dcd7fb9e5cdd722977ab7a; ISC/MIT notices are included in assets/licenses/Lucide.txt and Help. The smile asset is upstream face-slightly-smiling; filled star is a local derivative.
- Clipboard has an icon-only back arrow and a star for each single-line entry. Maximum 20 total, including pinned items. Pins sort first and never expire or get evicted; unpin starts a new four-hour retention period. When all 20 are pinned, new copies are left in the system clipboard without displacing a pin. Text size bounds remain 20,000 characters per entry and 200,000 total.
- Unpinned entries expire after four hours. Every read enforces expiry, the visible browser schedules expiry refresh, and an inexact AlarmManager receiver removes expired data in the background and reschedules after reboot. Android may defer background cleanup while idle; expired entries are never shown after a read. No exact-alarm permission is needed. 0.6 string history migrates once to timestamped records, retaining the newest 20.
- Undo/Redo, Select All, Copy and Paste are configurable key/gesture actions. Defaults: Enter down Select All, Period down Copy/up Paste, 123 down Undo, Backspace down Redo. Undo/Redo use the target editor's native history, falling back to Ctrl+Z / Ctrl+Shift+Z if the native action is unsupported; behavior depends on the receiving app. Other editing commands use native actions and their corresponding Ctrl shortcuts.
- Existing saved layouts get these shortcuts only in empty slots once. Custom assignments remain intact, and intentionally clearing a shortcut later remains respected. Import/export carries the new actions. Reset the numbers layout to adopt its new downward arrows and additional symbols; all new downward text symbols are distinct from existing primary/upward text.
- Settings and the Pages popup use the keyboard's current custom theme. The original app logo combines upward/downward swipe arrows and ships as adaptive, monochrome and API-24 vector launcher assets. Editable SVG and rendered preview are in artwork/.

Final verification: assembleDebug, testDebugUnitTest and lintDebug succeeded; 73 tests passed, 0 lint errors and 55 lint warnings. No Android phone was connected; on-device interaction still needs a device check.


## 0.8 startup crash, Pages popup and gesture logo (2026-10-07)
- Confirmed the 0.7 startup crash from the connected TECNO CL8 (Android 15) crash log: ic_smile contained `a6 6 0 01-8.943 0`. SVG permits compact arc flags, but Android's native PathParser sees six parameters instead of seven and throws during keyboard creation.
- Reproduced that exact failure with Robolectric native graphics before changing the asset. Normalized all bundled vector path parameters, including splitting arc flags into separate numbers. New native tests load and draw every bundled icon, the launcher icon, and complete English, Arabic, numeric and emoji layouts; ordinary legacy-graphics tests had missed this resource inflation failure.
- Restored the outlined Pages trigger. Redesigned the popup itself with rounded themed rows, consistent vector icons and a clearly highlighted current page.
- Replaced the geometric arrow logo with three curved, tapered swipe droplets: opposed vertical gestures over one horizontal gesture. Adaptive, monochrome and API-24 launcher resources plus editable SVG were updated. The PNG preview is rendered from the actual Android launcher drawable.
- Installed version 0.8 on the connected phone and selected Soul Keyboard. Confirmed the input view was shown, captured the working keyboard, and checked that the running app process had zero new fatal exceptions. The user continued interacting with the app during verification; no further automated typing or settings changes were attempted.

Final checks: assembleDebug, testDebugUnitTest and lintDebug succeeded; 75 tests passed, 0 lint errors, 54 lint warnings.


## 0.9 fixed settings theme, full rows and stable suggestion status (2026-10-07)
- Settings use a fixed neutral/blue palette independent of every custom keyboard color. The IME and its live preview still use the user's theme. The Appearance preview now follows the Pages selector. The color picker has 104 swatches, a scrollable palette and hex entry.
- Bottom gap defaults to four quarter rows. A one-time migration upgrades the old stock value two to four, preserves other saved values, and allows selecting two again afterward.
- All language defaults have three full letter rows plus the shared bottom row. Urdu's former fourth letter row is redistributed without dropping primary characters. Row widths fill the grid edge to edge; keys retain quarter-cell sizes and normal small visual gutters. Control widths stay fixed. Arabic comma is downward on ظ and is no longer allocated elsewhere.
- Edited and imported layouts are preserved. Reset layout adopts the new full-width defaults; export before resetting if changes should be kept.
- Dictionary availability is checked when refreshing the keyboard, not by looking up a word on every keystroke. Missing dictionaries produce a stable download status and no suggestion job or surrounding-text reads. Dictionary installation/removal refreshes this state. Identical candidate/status content reuses views while callbacks are updated, avoiding repeated removal/recreation.
- The launcher has a subtle keyboard behind four directional arrows forming a square, over a blue/teal/purple gradient. Adaptive/monochrome/API-24 vectors and editable SVG are updated and covered by native drawing tests.

Validation: assembleDebug, testDebugUnitTest and lintDebug succeeded; 79 tests, zero failures, 0 lint errors and 55 warnings. Tests cover full row coverage and character preservation in all 16 languages, missing-dictionary lookup suppression/status stability, callback freshness, gap migration and native drawing.

Version 0.9 installed successfully on the connected phone. The screen was off during attempted visual verification, so the on-device screenshot was not used as UI validation. The current app process had no fatal exceptions; native rendering and the 79-test suite provide the local verification for this revision.


## 0.10 — themes, gestures and one-handed typing

- Appearance offers Full / Left / Right modes. Left and Right use up to 75% of portrait width and 50% in landscape; these three actions can also be assigned to keys or zones.
- Four visible default zones (two columns, two rows) and cards showing both swipe actions. Existing custom assignments are preserved; stock two-zone settings upgrade once.
- Six coordinated presets (three dark, three light), custom named themes, JSON import/export including all eight keyboard colors, zone color, key opacity and independent highlight opacity. Import is bounded to 64 KiB and validated before applying.
- Normal-letter and Space sound effects swapped. Zone colors enabled once on upgrade, then respect subsequent user choices.
- Natural one-cell letter widths and centered offsets on shorter rows; bottom controls still fill the grid. Clipboard is beside Space (up Paste, down Copy); Enter up selects all. Existing stock shortcuts migrate while customized gestures stay unchanged. Imported layouts preserve their exact actions.
- Suggestion toggle moved to Layouts; font and height stay in Appearance. Regular text editors requesting NO_SUGGESTIONS no longer hide the strip; password fields remain excluded. Emoji-only More opens emoji downloads and hides when installed.
- Centered Pages dialog, Hide preview below Pages, six animated Home gesture demonstrations, and detailed cropped keyboard launcher artwork with translucent arrows.
- Validation includes native Android vector rendering, theme round trips, independent transparency, IME hand-mode geometry, messaging input flags, More visibility, layout and clipboard regressions. Physical-device/Instagram validation requires a connected phone.


## 0.11 — custom theme tiles

- Custom themes share the same three-column gradient tile grid as the six presets. The active saved theme has an outline instead of an applied-status label.
- Add custom opens a scrollable draft editor for the name, all keyboard and zone colors, key opacity and highlight opacity. OK saves and applies the tile; Cancel leaves saved colors unchanged. Selected custom tiles expose Edit and Remove; import/export remains available.
- One-handed modes are assigned through zone swipe actions in Gestures. The standalone Appearance control and one-hand choices in the key editor have been removed; existing assignments continue to work.


## 0.12 — translation, theme presets and layout controls

- Nine preset themes, including Pure White, Pure Black and Silver. Legacy custom colors become a saved Personal tile; zone color is edited with the other theme colors.
- Optional offline word translation to English on the Suggestions page, using downloadable English Wiktionary data distributed by Kaikki (https://kaikki.org/dictionary/). Packs cover the 15 supported non-English languages. This is word lookup with English definitions and inflection links, not sentence translation. Typed text stays on the device; downloads vary by language.
- Free decimal key widths replace the quarter-cell restriction. Home can hide Shift and Backspace across letter layouts, reflowing only affected rows and preserving editable originals.
- Upper zones occupy 32% of keyboard height: Undo/Redo on the left and toggle left/right one-handed typing on the right. Gesture assignments are edited directly on a keyboard diagram. The Home guide demonstrates these gestures.
- Rounded keyboard/suggestion panel, two-quarter-row default bottom gap, and launcher background matching Soul's Arabic layout. Appearance keeps sizing; Suggestions groups dictionary and translation controls.
- Existing settings activities now receive explicit page-navigation requests from the IME. Keyboard options refresh after external settings changes.
- Prior to the final navigation/tutorial adjustments, build, 89 unit tests and lint succeeded. Physical testing on TECNO CL8 verified Arabic pack installation, ماء → water candidate replacement, one-handed toggles, theme rendering and hiding letter controls. Further tests were stopped at the user's request; the final APK is assembled without another test run.


## 0.13 — adaptive sizing and Minimal mode (2026-10-10)

- Portrait/landscape defaults are 240/180 dp before suggestions and bottom gap. Available window dimensions cap the total panel height on compact phones, rotation and split-screen. All keyboard pages share the same height, and smaller widths stay centered unless a hand mode is active. Rounded keys use a 12 dp cap. This Android IME supports Android phones/tablets; iPadOS requires a separate keyboard extension.
- Home has one keyboard illustration with ten sequential swipe demonstrations and fading action names. Minimal displays a static version.
- Non-Arabic/non-English letter rows follow AOSP LatinIME families; Turkish Q and Urdu phonetic use FlorisBoard letter order. Soul retains its bottom controls and moves script variants to swipes. Existing customized layouts remain editable and are not replaced; Reset layout adopts the new defaults. Source attributions and licenses are bundled.
- Arabic upward swipes: ض fatha, ص fathatan, ث damma, ق dammatan, ف kasra, غ kasratan, ع sukun, ش shadda, س tatweel and ط superscript alef. Existing Arabic variants and comma remain available.
- Horizontal zone gestures no longer flash the starting key. A brief feathered zone glow follows the theme's zone color, lighter on dark themes and darker on light themes. Custom themes can turn it off.
- Undo/Redo moved to the upper right; upper left controls hand modes. Hand gestures first center an already shifted keyboard; the next gesture moves to the requested side. Undo uses five in-memory Soul edits per editor, covering typing, deletion, paste and suggestions, rather than relying on editor shortcut support. Text must be exposed by the editor as a complete snapshot (up to 32,768 UTF-16 units); password fields are excluded. History is cleared on field changes and never persisted.
- Emoji/Settings upper swipe locations exchanged. Pure Black is the default, legacy Personal tiles removed, and Graphite/Deep Ocean/Ember bring the preset count to twelve. Switching a theme preserves key opacity. Sound and vibration default to 35%/30% on new installations, while existing explicit values are retained.
- All sixteen suggestion dictionaries and the Unicode emoji catalog are bundled for offline use immediately. Disable removes downloaded overrides and disables the bundled copy; Enable restores the built-in data offline. Updated downloads retain checksum verification. Sources and licenses are available in Help.
- Translation has been removed from UI and runtime; its retired downloaded data is cleaned from the app's private translation directory on service startup.
- Independent Black/Silver settings themes cover all pages, dialogs, menus, sliders and the layout grid.
- Minimal is a reversible runtime override: suggestions, full emoji, zone glow, key fade animation and animated Home guide pause; relevant controls/pages disappear. Downloaded files and preferences remain intact. Cached dictionaries and emoji are released; normal mode restores the prior settings. Dictionary caching is bounded to two languages during normal use.
- Validation for this release: APK assembly only. No unit, instrumentation, device or lint tests were run, following the user's instruction to stop tests. Device-wide compatibility and editor-specific undo behavior are not claimed as verified.


## 0.14 — safe landscape bounds, full features and localized settings

- Hide Shift and Backspace moved to Layouts. It filters those controls from the typing view without changing surviving key positions, widths, row grids or empty spaces. Editable source layouts remain intact.
- Removed Minimal mode, conditional settings hiding, the compact emoji page and dictionary/emoji removal controls. Included full emoji and dictionary bundles remain available. Old disabled bundle preferences no longer suppress included content. The complete built-in emoji catalog also serves as fallback if a downloaded override cannot be read.
- Emoji remembers its category plus the first visible item and scroll offset across panel dismissal and service restarts.
- Landscape sizing now uses the measured IME root width, accounts for display-cutout/system-bar insets not already consumed by the parent, and places the panel inside that safe area. Landscape starts centered on upgrade, then retains the hand-mode preference. Portrait ignores it. Opposite-hand gestures still center first, then move on the next swipe.
- Suggestion height migrates to 80% of the saved value and font size to 90% (defaults 35 dp / 16 sp); both remain adjustable. Pages and Choose keyboard use strong surface text and semibold weight.
- Arabic and English settings follow the phone language (English fallback for other locales). Arabic uses RTL navigation while keyboard grids and zone geometry remain LTR. Labels, dialogs, help, errors and tutorial captions share localization. Settings default to system light/dark appearance; Black and Silver remain explicit overrides.
- Tutorial vertical swipe starts moved half a key left/up onto the center of a real key; downward caption is Symbol.
- Silver launcher redrawn from the user's four-arrow sketch, including curved corner shading and a faint Soul keyboard background. Adaptive, legacy and monochrome vectors, editable SVG and rendered PNG updated.
- APK assembly only, per the instruction not to run tests. Landscape cutout behavior and emoji restoration have not been exercised on a physical device in this release.
