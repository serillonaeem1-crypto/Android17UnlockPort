# Android 17 Unlock Port (prototype)

An LSPosed prototype for Samsung One UI 9 / Galaxy A36, inspired by the uploaded reference:
a pale violet crescent sweep that expands and fades during the unlock transition.

## Current implementation
- LSPosed scope: `com.android.systemui`
- Looks for candidate `KeyguardViewMediator` completion callbacks.
- Draws a short, non-interactive crescent overlay.
- Does **not** replace fingerprint authentication or bypass the lockscreen.

## Important compatibility note
This is source code for a first prototype, not a verified working APK. Samsung changes private
SystemUI classes and callback names between firmware builds. The candidate callback may fire
at the wrong point or not at all on A366B / One UI 9. The overlay window type may also be denied
by the firmware. Check LSPosed logs for `A17UnlockPort` before assuming it is active.

## Build
Open this folder in Android Studio and build the `app` module. It uses Xposed API 82 as
`compileOnly`. Install the resulting APK, enable the module in LSPosed, scope it to SystemUI,
then reboot.

## Recovery
Disable the module in LSPosed and reboot. It does not modify system partitions or authentication.

## Next device-specific step
If no animation appears, collect the LSPosed log entries containing `A17UnlockPort` and the
SystemUI crash log (if any). The exact One UI 9 unlock callback must be identified before
making the hook precise.
