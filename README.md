# DeX Pointer

DeX Pointer is a native Android mouse for the phone screen and for Samsung DeX. It draws its own cursor, turns the phone into a touchpad, and adds a haptic scroll wheel on either edge. It is an independent app with its own name and artwork.

The pointer defaults to the current DeX-style cursor: a black arrow with a white outline, tip as the hotspot. Over a link or clickable item it changes to an original pointing-hand icon. Size and color stay adjustable in Settings.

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
- Scroll wheel on the left or right edge. The default side is the right. Dragging the wheel scrolls the content under the cursor and ticks with haptic feedback. Tapping the wheel does nothing.
- Settings for cursor size, cursor color, speed, acceleration, wheel side, wheel width, wheel opacity, wheel scroll speed, two-finger scroll speed, haptics, haptic strength, auto-hide, natural scroll, and which display the pointer uses. Both scroll-speed sliders are on the Settings screen. Haptic ticks follow finger travel, so a faster scroll speed does not change the tick spacing.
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

## Install and sideload

1. Copy `app-debug.apk` to the phone, or run `adb install -r app-debug.apk`.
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

The right-side scroll wheel was a touchable overlay drawn above the cursor, and the same strip on the phone trackpad consumed touches that started on the right edge. On the pointer display that overlay sat in the way of the cursor and received injected clicks near the right edge. On the trackpad, a finger that reached the right strip stopped moving the cursor. The wheel on the pointer display is now visual only and does not take touches, the cursor is drawn above it, and the trackpad keeps cursor movement when a stroke starts on the wheel and then moves sideways. A vertical drag that starts on the wheel still scrolls, and a tap on the wheel still does nothing.

### DeX limitations

- If a Bluetooth or USB mouse is connected, DeX also draws the system pointer. The DeX Pointer cursor is a separate overlay.
- Some DeX system surfaces, including parts of the taskbar, may ignore injected accessibility gestures.
- Screen mirroring is not the same as DeX. A mirrored external display may not accept independent gestures.
- Samsung edge rejection can swallow touches that start on the extreme edge. If the wheel misses drags, widen it in Settings or enable the relevant Edge touch option in Good Lock.
- One UI 8 DeX can change resolution and rotation. The pointer follows those display changes, but a rotation in progress can briefly cancel an in-flight drag.

## Android 16 and One UI 8 notes

- `targetSdk` is 36. Edge-to-edge is mandatory, and the setup, trackpad, and settings screens pad themselves for system bars and the display cutout.
- Apps targeting API 36 cannot opt out of edge-to-edge with `windowOptOutEdgeToEdgeEnforcement`.
- On large DeX windows (`sw600dp` and up), Android 16 ignores orientation locks. This app does not lock orientation.
- Android 16 blocks `dispatchGesture` on views marked `accessibilityDataSensitive`, and on views with `filterTouchesWhenObscured`, unless the service is an accessibility tool. Permission dialogs, banking screens, and similar protected controls may ignore clicks.
- Advanced Protection on Android 16 does not by itself revoke this service. Later platform builds can restrict accessibility services that are not accessibility tools while Advanced Protection is on.
- Sideloaded installs still need **Allow restricted settings** before the accessibility switch can be turned on.
- Scroll haptics use `VibrationEffect` composition primitives. The Galaxy S23+ supports `PRIMITIVE_TICK` and `PRIMITIVE_LOW_TICK`. The app checks support first and falls back to a short one-shot vibration. The API 36 SDK used for this build does not include a later `VibrationEffect.Builder` fallback wrapper, so unsupported primitives are avoided by the support check.
- This project was compiled against API 36. The build machine had no emulator or attached S23+, so on-device DeX, haptic, and overlay checks still need to be run on the phone.

## Project layout

- `app/src/main/java/app/dexpointer/logic` — cursor math, scroll-to-haptic mapping, settings codec, display choice, and touchpad gesture recognition.
- `app/src/main/java/app/dexpointer/service` — accessibility service, overlays, and gesture injection.
- `app/src/test` — unit tests for the non-UI logic.
