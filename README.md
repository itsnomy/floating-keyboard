# Floating Keyboard

A compact Android floating keyboard that types into other apps. It stays on top of whatever app you are using, so you can enter numbers, letters, or symbols and move through fields without switching keyboards.

## Why this exists

Some Android apps make data entry slow: forms with many fields, apps that need repeated numeric or alphabet entry, or workflows where the normal keyboard gets in the way. This keyboard was built to handle that.

- **Cross-app data entry:** enter numerics or alphabets into text fields in other apps from a small floating panel.
- **Form / table navigation:** move quickly between fields, cells, and rows using Tab and arrow keys.
- **Excel sheets and similar grids:** useful for fast scrolling and moving across cells/rows while entering values.
- **Compact, always-available controls:** keep only the keys you need visible (numbers, a few letters/symbols, or just navigation).

## Features

### Floating overlay
- Runs as a floating window over other apps (`SYSTEM_ALERT_WINDOW`).
- Drag the top bar to move it anywhere on screen; the position is saved.
- Swipe on the top bar to move focus (left / right / up / down).
- Lock the position with `🔒/🔓` on the top bar or the Settings checkbox — when locked, dragging and swiping are disabled and the keyboard stays where you placed it.
- `—` minimizes the keyboard to a small floating `⌨` ball.
- Tap the ball to restore the keyboard.
- Drag the ball to the bottom edge of the screen to close it completely (ball turns red in the close zone).
- `⚙` opens Settings.

### Typing into other apps
- Uses an Accessibility service to inject text and navigation into the currently focused field of other apps.
- Types into the focused field (not into an in-app pad).
- Supports text entry, backspace, selection/cursor updates, Enter/action, Tab/focus move, and arrow navigation.
- No data is collected or sent; the accessibility service acts only on explicit key presses.

### Configurable keys
- **Row 1:** choose which numbers/symbols to show (default `1234567890`).
- **Row 2:** add letters, numbers, or special characters (examples: `ABCDE`, `12@#.`). Can be randomized, cleared, or hidden. More than 6 keys auto-wrap into new rows.
- **Layout modes:**
  - Row 1 + Row 2 + navigation (full)
  - Row 1 + navigation (hide row 2)
  - Navigation only (arrows / Tab / Enter)

### Navigation layout
- `↑` sits on the right side of row 1.
- `↓` sits on the right side of row 2 (or beside `↑` when row 2 is hidden).
- Bottom row: `Tab  ←  →  Space  ⌫  ↵`.
- Arrows/Tab move between fields/cells; left/right can also move the cursor inside a text field.

### Show / hide buttons
- Toggle visibility for: `Tab`, `↑`, `↓`, `←`, `→`, `Space`, `Backspace (⌫)`, `Enter (↵)`.
- “Show all buttons” resets visibility.

### Size & appearance
- **Overall scale:** 60%–160%.
- **Width:** 40%–100% of screen width.
- **Key height:** 50%–160%.
- Size changes apply live to the running keyboard.
- **Themes:** Dark, Light, Blue, Teal, Purple, Orange.

#### Offline voice assistant
- Tap `🎤` on the keyboard bar to speak (tap `⏹` to stop).
- Uses Android's on-device `SpeechRecognizer` with `EXTRA_PREFER_OFFLINE`, so speech stays on the device when the offline voice pack is installed (no audio leaves the phone in that mode).
- Voice commands can type numbers, words, and navigate in one utterance across rows and columns:
  - `"one two three down four five down"` → types `123`, moves down, types `45`, moves down.
  - `"up"`, `"down"`, `"left"`, `"right"`, `"next row"`, `"previous row"`, `"tab"`, `"enter"`, `"backspace"`, `"space"`.
  - `"type hello world"` or any other phrase → dictates into the focused field.
  - `"stop listening"` ends continuous mode.
- Continuous voice mode (Settings checkbox) keeps listening hands-free after each command.
- Setup: grant microphone permission via **Enable microphone (offline voice)** and install your language's offline speech pack via **Open offline voice pack settings**.
- **Voice error 12** (`ERROR_LANGUAGE_UNAVAILABLE`) means the offline speech model for your device language is not installed. Fix it by downloading that language pack in Voice input settings, or enable **Allow online voice fallback** in Settings (uses the network only when the offline pack is missing).
- When speech recognition finishes, the recognizer UI releases focus; the accessibility service caches the last focused field, restores focus to it, and staggers injection so voice text/navigation lands in the cell you selected.

## Setup flow
- Settings screen shows permission/service status.
- Buttons to open:
  - “Display over other apps” (overlay permission)
  - Accessibility settings (enable “Floating Keyboard”)
- Start / Refresh button launches the floating keyboard.
- Close button stops the floating keyboard service.

## Permissions

| Permission / service | Why it is needed |
|---|---|
| Display over other apps (`SYSTEM_ALERT_WINDOW`) | Draw the floating keyboard on top of other apps. |
| Accessibility service (`TypeAccessibilityService`) | Read the focused input node and inject text/focus/navigation actions into other apps. |
| Microphone (`RECORD_AUDIO`) | Offline voice commands and dictation. |

## Install

1. Install `FloatingKeyboard-1.2.apk`.
2. Open **Floating Keyboard**.
3. Tap **Enable overlay (draw over apps)** and allow it.
4. Tap **Enable accessibility (typing + arrows)** and turn on **Floating Keyboard**.
5. Tap **Start / Refresh floating keyboard**.
6. Open any app, tap a text field, and use the floating keys.

## Usage

- **Type:** tap number/letter/symbol keys.
- **Move in forms:** use `Tab` or arrows.
- **Move in text:** use `←` / `→`.
- **Move/scroll between rows or fields:** use `↑` / `↓`.
- **Enter / submit:** use `↵`.
- **Delete:** use `⌫`.
- **Move keyboard:** drag the top bar.
- **Gesture navigation:** swipe the top bar.
- **Minimize:** tap `—`.
- **Restore:** tap the floating `⌨` ball.
- **Close completely:** drag the ball to the bottom of the screen and release.

## Notes

- Some apps use custom input views; focus movement may behave differently depending on how the target app exposes accessibility nodes.
- For best results, enable both overlay and accessibility permissions.
