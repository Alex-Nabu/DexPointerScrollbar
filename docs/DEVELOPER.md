# DeX Pointer developer reference

This file is the developer reference for future agents. The public README is intentionally minimal.

# DeX Pointer

☕ Tip the dev (BTC): `1FcVzYjQbWcaxhhY8g8txG4EoUpxm8wYuu`

DeX Pointer is a native Android mouse for the phone screen and for Samsung DeX. It draws its own cursor, turns the phone into a touchpad, and adds a haptic scroll wheel on either edge. It is an independent app with its own name and artwork.

The pointer defaults to a thick DeX-style arrow head with no stem: black, with a white outline, and the tip as the hotspot. Settings can switch that to a dot cursor, a circle with a soft shadow. Over a link or clickable item the arrow changes to an original pointing-hand icon, and the dot grows a second ring. Size and color stay adjustable in Settings. An optional motion trail can be turned on in Settings.

## Features

- Accessibility service that draws a `TYPE_ACCESSIBILITY_OVERLAY` cursor and injects taps, long-presses, drags, scrolls, and pinches with `dispatchGesture`.
- Phone touchpad with relative movement, adjustable speed, and acceleration.
- DeX-style touchpad gestures:
  - One-finger move moves the cursor.
  - Tap is a left click at the cursor.
  - Double tap is a double click.
  - Press and hold, without moving, is a right click.
  - Hold, then drag, presses at the cursor, moves, and releases, so you can drag windows, select text, or move items.
  - Two-finger tap also right-clicks.
  - Two-finger drag scrolls.
  - Two-finger pinch zooms.
  - Three-finger tap goes Back.
  - Three-finger swipe up opens Recents, down goes Home, and left or right switches apps.
  - Four-finger tap opens the Apps screen on Android 12 and later.
- Scroll wheel on the phone trackpad, on the left or right edge. The default side is the right. The wheel is not drawn on the DeX or external display. Press the wheel, then drag up or down to keep scrolling, including after a pause. The wheel ticks with haptic feedback. Tapping the wheel does nothing.
- Hold timing: the first vibration means drag mode is ready, and moving then click-and-drags. Holding still longer right-clicks and gives two vibrations. Both hold times are adjustable in Settings, and the right-click hold stays longer than the drag hold.
- Settings for pointer style, cursor size, cursor color, speed, acceleration, motion trail, phone keyboard, drag hold, right-click hold, wheel side, wheel width, wheel opacity, wheel scroll speed, two-finger scroll speed, haptics, haptic strength, auto-hide, natural scroll, inverted scroll, and which display the pointer uses. Inverted scroll is on by default and reverses both the side wheel and two-finger scrolling. Existing installs move to that default. Auto-hide defaults to 5 seconds. Existing installs that still had the old default, off, move to 5 seconds. The Settings slider can turn auto-hide off again. Trackpad action buttons play a click haptic that follows the haptics switch and strength. Both scroll-speed sliders are on the Settings screen. Haptic ticks follow finger travel, so a faster scroll speed does not change the tick spacing.
- The cursor is drawn on a Choreographer frame loop only while it is moving. The overlay window stays put, and the cursor view moves with translation. The frame loop stops when the cursor settles or hides. The overlay asks the display for its highest refresh rate at the current resolution.
- After 5 seconds with no trackpad movement, click, drag, scroll, or action button, the cursor fades out and the overlay view becomes invisible. The next trackpad touch, move, scroll, click, or action shows it again and restarts the idle timer. A held drag does not hide the cursor.
- Material 3 screens with dynamic color on Android 12 and later, and a light or dark fallback theme.
- Onboarding that opens Accessibility settings and explains restricted settings for sideloaded installs.
- Persistent notification and Quick Settings tile to show or hide the pointer.
- When a DeX or other external display is connected, Automatic display mode puts the cursor and wheel on that display and leaves the phone as the touchpad.

## Requirements

- Android 8.0 (API 26) or newer.
- Built and targeted for Android 16 (API 36), matching a Galaxy S23+ on Android 16 / One UI 8.
- The accessibility service must be enabled by the user. The app cannot turn it on itself.

## Build

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub releases

Pushing a tag such as `v1.0.0` runs `.github/workflows/release.yml`. The workflow runs the unit tests, builds an APK, and publishes a GitHub Release with `DeX-Pointer-<version>.apk` attached. For `v1.0.0` the file is `DeX-Pointer-1.0.0.apk`.

If the repository has no signing secrets, the workflow attaches the debug-signed APK so it can be installed without a store. To sign later release builds with your own key, add these repository secrets under **Settings → Secrets and variables → Actions**. Do not commit the keystore or the passwords.

- `KEYSTORE_BASE64`: the keystore file encoded as base64, for example `base64 -w 0 release.keystore`
- `KEYSTORE_PASSWORD`: the keystore password
- `KEY_ALIAS`: the key alias
- `KEY_PASSWORD`: the key password

When all four secrets are present, the workflow builds `assembleRelease` and signs that APK. The version in the file name comes from the tag with the leading `v` removed.

## Install and sideload

1. Download `DeX-Pointer-<version>.apk` from the GitHub Releases page, or copy a local `app-debug.apk` to the phone, or run `adb install -r app-debug.apk`.
2. Open the APK and allow installs from that source if Android asks.
3. On Android 13 and later, a sideloaded accessibility app is often blocked by restricted settings. Open **App info** for DeX Pointer, tap the overflow menu, choose **Allow restricted settings**, then enable the service.
4. Open DeX Pointer and follow the setup screen.

Play Protect may warn about a sideloaded app that uses accessibility. That warning is expected for an APK installed outside a store.

## Enable the accessibility service

1. Open DeX Pointer.
2. Tap **Open accessibility settings**.
3. Open **DeX Pointer** and turn the service on.
4. Confirm the system prompt. The cursor appears, and a notification stays available to hide or show it.
5. Tap **Trackpad** and use the phone as the mouse.

Add the **DeX Pointer** Quick Settings tile to hide or show the pointer without opening the app.

The service reads window content only to deliver a right click on the item under the cursor. It does not send data off the device. It is not declared as an accessibility tool.

## Pocket XR source and license

There is no separate public app named PocketXR Mouse. The closest public project is Pocket XR, at https://github.com/pocket-xr/pocket-xr. Its source is public, including the phone trackpad scroll strip and the accessibility pointer add-on. The repository license is the GNU General Public License v3.0. That license allows reuse only if the combined app is also released under GPL-3.0, with the license text, copyright notices, and source. The Pocket XR name and icon are not covered by that license.

F-Droid has no listing for Pocket XR or a Pocket XR add-on. DeX Pointer does not include Pocket XR source, assets, or branding. The scroll wheel and pointer here are original code that follows the same kind of phone-side behavior: a strip on the trackpad that scrolls, and a cursor on the display.

## Right click

A normal app cannot inject a mouse secondary-button event. DeX Pointer uses the closest public equivalents, in this order:

1. `AccessibilityNodeInfo.ACTION_LONG_CLICK` on the view under the cursor.
2. If that view does not handle a long click, a long-press gesture at the cursor.

On Samsung DeX, a right click is commonly delivered as that kind of long-press or context action. Some desktop menus therefore open from a hold rather than from a hardware right-click event.

## Samsung DeX and multiple displays

- Overlays are created with `createDisplayContext` for the display the cursor is on. The phone `WindowManager` alone would draw on the phone, not on the DeX monitor.
- Gestures use `GestureDescription.Builder.setDisplayId` on Android 11 and later, which covers the Galaxy S23+ on Android 16.
- Display add, remove, rotation, and density changes rebind the overlays and rescale the cursor. Starting or stopping DeX should move the pointer without restarting the app.
- Freeform DeX windows are targeted by display coordinates, so a click lands on whichever window is under the cursor, including a title bar or resize edge.
- Automatic mode prefers a live presentation display, which is how wired and wireless DeX usually appear.
- Cursor bounds use the external display's own size. A DeX display is not clamped to the phone panel. On a Galaxy S23+ the phone is 1080 px wide in portrait, while XREAL One Pro glasses are typically 1920×1080, so using the phone size would stop the cursor before the right edge of the glasses.

### Right-edge blocking

The earlier right-edge stop came from a wheel overlay on the pointer display and from display size being read as the phone panel. The cursor now uses the external display's own size. The scroll wheel is only on the phone trackpad, so the DeX display has no wheel overlay. Press the phone wheel, pause if you want, then drag up or down to keep scrolling.

### Maximized-window caption and taskbar

On One UI 8 DeX, a fullscreen or maximized window can hide its caption. A real mouse brings that bar back by hovering the top edge. The caption is not exposed to `getWindowsOnAllDisplays()`, the overlay cursor does not generate `SOURCE_MOUSE` hover, and a normal app cannot call `InputManager.injectInputEvent`. A mouse-source move to the top edge and `KEYCODE_ESCAPE` did nothing on the test device.

The device tests used a Galaxy S23+ on One UI 8 with an app in DeX immersive fullscreen on XREAL glasses (display id 159, 1920×1080). Round 11 tried an exit chain: caption clicks, a maximize-menu long-click, top-edge swipes, and a Back fallback. The caption never appeared in the accessibility tree, the chain clicked unrelated nodes, and the top-edge swipes scrolled the page. Round 12 removed that attempt.

Round 13 saw one adb swipe reveal the bar: `input touchscreen -d 159 swipe 960 0 960 250 150`. Round 14 retested one gesture at a time. That fast swipe did not reveal the bar reliably. This slower, longer stroke did reveal it:

```bash
adb shell input touchscreen -d 159 swipe 960 0 960 600 600
```

That is one touch stroke from the top center, starting at y = 0, down to y = 600, over 600 ms. The same path sent with `dispatchGesture` did not reveal the bar. On display 159 the app logged `(960,0)->(960,600)`, `displayId=159`, `completed`, and the caption stayed hidden. The adb swipe still revealed it.

Accessibility gestures and `adb shell input` are not the same input. `dispatchGesture` is turned into touch events by `MotionEventInjector`. Those events use `SOURCE_TOUCHSCREEN`, but the tool type is `TOOL_TYPE_UNKNOWN`, not `TOOL_TYPE_FINGER`. `adb input touchscreen` uses `TOOL_TYPE_FINGER`. The injector also marks the events untrusted and sets `FLAG_INJECTED_FROM_ACCESSIBILITY`, which becomes `MotionEvent.FLAG_IS_ACCESSIBILITY_EVENT`. A public accessibility service cannot change the source, the tool type, or that flag. DeX ignores those accessibility gestures for the immersive reveal.

Stock AOSP `SystemGesturesPointerEventListener` reveals transient system bars on a swipe from the top when the pointer starts within 24 dp of the edge, travels more than 24 dp, and finishes within 500 ms. The 600 ms adb stroke that works on this device is already longer than that timeout, so One UI DeX is not using the unmodified AOSP detector. There is no public accessibility action on a task or window that shows the caption or leaves immersive mode. `WindowInsetsController` only affects the caller's own window.

Round 15 tried seven accessibility variants. None of A through G revealed the bar:

- A: `(w/2, 0)` to `(w/2, round(600*h/1080))` over 600 ms.
- B: hold at `(w/2, 0)` for 400 ms, then a continued stroke to that 600 px depth over 600 ms.
- C: start at y = 1 and drag to `round(700*h/1080)` over 1000 ms.
- D: same as A, at the cursor x.
- E: a 1500 ms drag from y = 0 to the 600 px depth, as continued strokes of about 16 ms.
- F: a swipe from y = 0 to `round(160*h/1080)` over 320 ms.
- G: a search of the accessibility windows for a Restore or exit-immersive control.

Round 16 removes the window-bar feature. There is no Show window bar button, no Window bar method picker, and no `DexPointerWin` logging. A saved button slot that still names `SHOW_WINDOW_BAR` returns to that slot's default action. Saved `show_window_bar_at_top_edge` and `window_bar_method` values are dropped.

On the Galaxy S23+ DeX display, `dumpsys accessibility` shows the DeX taskbar to `getWindowsOnAllDisplays()`: a `TYPE_SYSTEM` window from `com.sec.android.app.launcher`, bounds `(0, 1024 - 1920, 1080)`, 56 px tall at the bottom of the 1920×1080 display. The active app window is `TYPE_APPLICATION`, focused and active, with a title such as YouTube and a root package name. When immersive fullscreen has hidden the taskbar, one click on the revealed icon leaves fullscreen.

When the cursor stays still at `y <= 2` on the DeX display for 1 second, with no cursor movement, click, drag, or scroll, DeX Pointer checks the taskbar. Any movement, including a slide along the top edge, restarts that wait. The trigger re-arms only after the cursor moves below `y > 60`, and a 2 second cooldown keeps it from repeating. If `DexTaskbarWindow` is already visible, the dwell does nothing: no click and no haptic pulse. In immersive fullscreen the taskbar window is hidden, so `getWindowsOnAllDisplays()` does not return it. In that case the app uses the same bottom-right swipe as the bottom-edge reveal, from `(width - 24, height - 1)` to that same x at `height - 36`, over about 90 ms, and polls for the taskbar every 35 ms for up to 600 ms. The window can appear while it is still sliding in, for example `bounds=(0, 1078 - 1920, 1134)` on a 1080 px display. The click waits until the taskbar is on-screen (`bounds.bottom <= displayHeight + 2` and `bounds.top < displayHeight - 20`) and then about 100 ms more. If the bounds stay mid-slide, it waits 350 ms after the window first appears. Then it finds the node whose text or content description matches the window title, launcher label, or package name. If no name matches, it uses a selected node or an active state description. The click prefers `ACTION_CLICK` and stops after that one click. The visible cursor stays at the top. The phone gives a short haptic pulse when the fullscreen exit starts. Each attempt logs under `DexPointerTop`: the active title and package, whether the taskbar was already visible, how long the taskbar took to appear, the total wait and settled bounds before the click, the taskbar node descriptions, which node was clicked, and the click timestamp and outcome. Read it with `adb logcat -s DexPointerTop`.

When the cursor reaches the bottom edge of the DeX display (`y >= displayHeight - 2`), DeX Pointer checks `getWindowsOnAllDisplays()`. If `DexTaskbarWindow` is already visible, it does nothing. If the taskbar is hidden in immersive fullscreen, it swipes up in the far bottom-right corner, from `(width - 24, height - 1)` to that same x at `height - 36`, over about 90 ms. That corner stays away from Firefox's bottom-left tabs swipe and from the center of a fullscreen video. The trigger re-arms only after the cursor moves above `y < displayHeight - 80`, and a 1.5 second cooldown keeps it from looping. The top-edge dwell and the bottom-edge reveal stay off while a drag or press-hold is active. The attempt logs under `DexPointerBottom`. The Recents button can still swipe up from the bottom when that display's Recents control is missing.

Before 1.3.4, the bottom edge first tried a mouse hover at the cursor. Only if that hover injection failed did it swipe upward at the cursor's own x, from `height - 2` to `height - 84` over about 140 ms. That swipe was not pinned to the bottom-left. 1.3.5 always swiped at `x = min(120, width * 0.1)`, from `height - 1` to `height - 52` over about 120 ms, which sits in Firefox's bottom-left tabs area.

### Keyboard on DeX

The trackpad activity uses `FLAG_NOT_FOCUSABLE` and does not take input-method focus. Touching the phone trackpad therefore leaves the DeX app focused, so the on-screen keyboard on the glasses stays up and the cursor can click its keys. The cursor overlay is also not focusable and not touchable. Cursor movement is never locked over the keyboard. Touch down and move immediately moves the cursor, and touch down and lift quickly is one click, the same as everywhere else. `isPointInImeWindow` matches only a visible `TYPE_INPUT_METHOD` window on the DeX display. An empty window is ignored, and a window that covers the whole display is not treated as the key area; if that window is fullscreen, the visible content bounds are used when they are smaller than the display. While the cursor is on that visible keyboard, a press that holds past the drag-arm timeout stays in pointer mode: lifting without moving is one click, and moving away moves the cursor with no drag and no second click.

Settings has **Show phone keyboard when a text field is focused**, off by default. When it is on, the service watches accessibility focus events. If an editable field is focused, the trackpad shows a phone text field, the trackpad window may take keyboard focus, and typing is written into the DeX field with `ACTION_SET_TEXT`. The default remains clicking the DeX keyboard.

### Trackpad buttons on DeX

Back, Home, and Recents use `performGlobalAction` only while the cursor is on the phone. That API has no display id and otherwise acts on the phone. While the cursor is on a DeX display:

- Back first clicks that display's Back control in the accessibility tree. If that control is missing, it sends a left-edge back swipe on the same display with `GestureDescription.setDisplayId`.
- Recents first clicks the Recents control. If it is missing, it swipes up from the bottom to reveal the taskbar, tries the Recents control again, and then sends a longer swipe up from the bottom of that display.
- Home clicks the Home control, or launches the Home intent on that display.
- Close clicks the close button on the focused or top window's caption, and uses `ACTION_DISMISS` when that is what the window offers.

The trackpad buttons default, left to right, to Close, Home, Back, and Recents. Settings can assign each slot another action: browser zoom in or out as a pinch at the cursor, Notifications, Screenshot of the cursor display, Scroll to top, Middle-click, Copy, Paste, Select all, Lock screen, or Toggle phone keyboard. Middle-click uses mouse injection when the platform allows it, and otherwise long-presses the item under the cursor. A failed action shows a short toast and does not stop the service.

The Cmd + Left and Cmd + Down actions from 1.3.2 did not move or restore a DeX window on the phone. Those assignable actions, `flagInputMethodEditor`, the `AccessibilityInputConnection.sendKeyEvent` helper, and `DexPointerKey` logging are removed. A saved slot that still names `CMD_LEFT` or `CMD_DOWN` returns to that slot's default action.

Hold-and-drag uses the same path in every app, including Firefox. Each continued stroke lasts about 16 ms. Android starts a continued stroke at the previous stroke's scheduled end, so sending every finger move queues those strokes and the content falls behind. While one segment is in flight, later moves replace a single pending point. When that segment finishes, only the latest point is sent.

The overlay cursor changes shape from the accessibility tree. Near the edge or corner of a freeform window it shows a resize cursor. Over an editable text field it shows an I-beam. Over a clickable item it shows the hand. A maximized window that fills the display does not get resize cursors on the screen edge.

A held drag stays down until the finger lifts, including a drag that lasts many seconds. Round 5 treated a cancelled continued stroke as the end of the drag, and the next move then had no stroke to continue. A cancelled segment now restarts the pointer-down instead of ending the drag. Each continued stroke is snapped to the integer pixel Android injects. When a 16 ms segment finishes with no new point, the stroke stays held and no same-pixel continuation is sent. Android injects no motion event for a continued stroke that does not move, then reports that empty gesture as cancelled; the following restart sends `ACTION_CANCEL`, which ends a Firefox pan. The next real move continues from the same rounded pixel. A new `dispatchGesture` is not sent while the previous continued stroke is still in flight. Drag lifecycle logs use the tag `DexPointerDrag`: drag start coordinates, `onCancelled` with token and stroke state, a vertical direction reversal with coordinates, segment duration, and whether a stroke was in flight, and drag end with the segment count and cancel count. Read them with `adb logcat -s DexPointerDrag`. The click-recovery timeout and the display recheck do not reset dispatch while a drag is held. After the finger lifts, a gesture that never reports back is still timed out so a stuck click cannot block later taps. A watchdog rebuilds the overlay if the display or overlay is gone or gestures keep getting rejected.

### DeX limitations

- If a Bluetooth or USB mouse is connected, DeX also draws the system pointer. The DeX Pointer cursor is a separate overlay.
- Some DeX system surfaces, including parts of the taskbar, may ignore injected accessibility gestures.
- Screen mirroring is not the same as DeX. A mirrored external display may not accept independent gestures.
- Samsung edge rejection can swallow touches that start on the extreme edge. If the wheel misses drags, widen it in Settings or enable the relevant Edge touch option in Good Lock.
- One UI 8 DeX can change resolution and rotation. The pointer follows those display changes, but a rotation in progress can briefly cancel an in-flight drag.

## Known issues

Opening DeX Pointer on the phone can ANR with `Input dispatching timed out` and `Application does not have a focused window`. `TrackpadActivity` sets `FLAG_NOT_FOCUSABLE` so the DeX app can keep the on-screen keyboard. A non-focusable foreground window cannot receive key events, and the input dispatcher then times out. A later change kept the trackpad focusable and used `FLAG_ALT_FOCUSABLE_IM`. That fix was reverted at the user's request so the app matches the round 9 build. The ANR can still happen on this build.

## Android 16 and One UI 8 notes

- `targetSdk` is 36. Edge-to-edge is mandatory, and the setup, trackpad, and settings screens pad themselves for system bars and the display cutout.
- Apps targeting API 36 cannot opt out of edge-to-edge with `windowOptOutEdgeToEdgeEnforcement`.
- On large DeX windows (`sw600dp` and up), Android 16 ignores orientation locks. This app does not lock orientation.
- Android 16 blocks `dispatchGesture` on views marked `accessibilityDataSensitive`, and on views with `filterTouchesWhenObscured`, unless the service is an accessibility tool. Permission dialogs, banking screens, and similar protected controls may ignore clicks.
- Advanced Protection on Android 16 does not by itself revoke this service. Later platform builds can restrict accessibility services that are not accessibility tools while Advanced Protection is on.
- Sideloaded installs still need **Allow restricted settings** before the accessibility switch can be turned on.
- Scroll haptics use `VibrationEffect` composition primitives. The Galaxy S23+ supports `PRIMITIVE_TICK` and `PRIMITIVE_LOW_TICK`. The app checks support first and falls back to a short one-shot vibration. The API 36 SDK used for this build does not include a later `VibrationEffect.Builder` fallback wrapper, so unsupported primitives are avoided by the support check.
- This project was compiled against API 36. The build machine had no emulator or attached S23+, so on-device DeX, haptic, and overlay checks still need to be run on the phone.

## License

DeX Pointer is released under the MIT License. If you use, modify, or redistribute it, please credit the original developer by linking to https://github.com/Alex-Nabu.

## Project layout

- `app/src/main/java/app/dexpointer/logic` — cursor math, cursor smoothing, top-edge dwell, bottom-edge taskbar reveal, taskbar slide-in settle, taskbar icon matching, DeX action labels, scroll-to-haptic mapping, settings codec, display choice, and touchpad gesture recognition.
- `app/src/main/java/app/dexpointer/service` — accessibility service, overlays, gesture injection, DeX display actions, taskbar fullscreen exit, and bottom-edge taskbar reveal.
- `app/src/test` — unit tests for the non-UI logic.

☕ Tip the dev (BTC): `1FcVzYjQbWcaxhhY8g8txG4EoUpxm8wYuu`
