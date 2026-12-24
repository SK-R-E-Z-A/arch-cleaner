# Arch Cleaner

Clears the cache of every app on the device in one tap, and is honest about
what that means.

Framework-only Android app — no AndroidX, no Gradle, one source file. 20.5 KB.
Package `dev.skrez.cacheclear`.

## How it actually works

Almost every "cleaner" app on the store is lying to you, so here is the real
mechanism.

The permission that lets an app wipe other apps' caches directly,
`android.permission.CLEAR_APP_CACHE`, is protection level
`signature|privileged`. No app installed from a store or a GitHub release can
ever hold it. An app claiming to silently clear all caches is either doing
nothing, or driving the Settings UI through an accessibility service.

The one legitimate public route is `StorageManager.ACTION_CLEAR_APP_CACHE`
(API 30+). It asks the system to clear app cache directories device-wide. The
system shows **its own confirmation dialog**, naming the app that asked. That
dialog is deliberate and cannot be bypassed. It returns `RESULT_OK`,
`OsConstants.EIO` on failure, or `RESULT_CANCELED`.

So: one tap, plus one system confirmation. That is as close to one click as
Android permits, and this app does not pretend otherwise.

It also reports the real number. Free space is measured before and after; if
the partition did not grow, it says so instead of inventing a figure.

## Requirements

| | |
|---|---|
| Android | 11 or newer (API 30). `ACTION_CLEAR_APP_CACHE` does not exist below this, so there is no version of this app that can work on Android 10. |
| All files access | Required by the system API. The app detects whether it has it and disables the clear button until it does. |
| The system screen | `ACTION_CLEAR_APP_CACHE` is handled by a system app — MediaProvider on stock Android. A build is free not to include it. The app resolves the intent at startup and, if it is absent, disables itself and tells you so rather than failing at the tap. |

Tested on a Samsung Galaxy A03s (One UI Core 5.1, Android 13), where the
intent resolves to
`com.android.providers.media.CacheClearingActivity`. Other devices and
Android versions are supported by API level, not by my having tried them.

## Clearing cache is not a speed-up

The app says this on its own screen, and it belongs in the README too.

Clearing caches frees **storage**. It does not free RAM and does not make a
phone faster. Apps rebuild their caches afterwards, which costs CPU, battery
and sometimes mobile data. It is worth doing when you need the space. It is
not routine maintenance, and any app that tells you otherwise is selling
something.

## A thing worth knowing about `isExternalStorageManager()`

`Environment.isExternalStorageManager()` is the documented way to check for
All-files access. It reads the **app op**, which is scoped to the Linux UID,
not to your package, and not to the permission grant. The two can disagree:

```
install permissions:
  android.permission.MANAGE_EXTERNAL_STORAGE: granted=false
appops:
  Uid mode: MANAGE_EXTERNAL_STORAGE: allow
```

On the test device this app was found holding `allow` at the UID level while
the permission itself read `granted=false`, twice, on two different UIDs, with
no grant that could be traced to a deliberate action. The cause was never
established — `appops.xml` is unreadable without root — so no theory is
offered here. What is reproducible is the shape of the problem.

The lesson for anyone writing something similar: **`isExternalStorageManager()`
tells you the app has a capability. It does not tell you a user chose to give
it.** Do not treat it as evidence of consent. If you want to reset it:

```
adb shell appops set --uid <uid> MANAGE_EXTERNAL_STORAGE default
```

This is also an argument for the system dialog that cannot be removed. Even
with the op silently set to `allow`, nothing is deleted until a human accepts
that dialog.

## Google Play

`MANAGE_EXTERNAL_STORAGE` is heavily restricted on Play, and a cache cleaner
is not on Google's list of permitted uses. A Play release would most likely
have to ship without the clear function, which is the whole app. Distributing
the APK here is unaffected.

## Install

Grab the APK from [Releases](../../releases), then:

```
adb install arch-cleaner-1.0.apk
```

Or copy it to the phone and open it. Play Protect may warn, as it does for any
sideloaded APK.

On first run, tap **Grant All files access**, turn Arch Cleaner on, come back,
then tap **Clear all app caches** and accept the system dialog.

## Build

```
powershell -ExecutionPolicy Bypass -File build.ps1
```

Needs JDK 17 and the Android SDK command-line tools. The script finds the SDK
via `ANDROID_HOME`, then `ANDROID_SDK_ROOT`, then the default install path, and
picks your newest installed build-tools and platform. No pinned versions, no
downloads, no Gradle. It runs aapt2 → javac → d8 → zipalign → apksigner.

Windows only as written — it is one PowerShell file, and porting it to sh is
an afternoon of nobody's time well spent until somebody asks.

### Signing

If `~/.android/arch-release.jks` exists, with its password in
`~/.android/arch-release.pass.txt`, the script signs with that key. Neither
file is in this repo and neither should ever be. Without them it falls back to
the SDK debug key, which installs fine but proves nothing about who built it.

## Uninstall

```
adb uninstall dev.skrez.cacheclear
```

Nothing is left behind. The app stores no data and runs no service.

## What it does not do

No scheduling, no background service, no notifications, no per-app selection,
no "junk file" scanning, no RAM boosting, no storage analyser, no ads, no
analytics, no network access of any kind. It has one button.
