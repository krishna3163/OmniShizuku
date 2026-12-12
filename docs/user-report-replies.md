# Copyable replies for the supplied OmniShizuku reports

Prepared from the 11 `shizuku-log` files in the user-provided log folder. Repeated reports are grouped together. These are drafts only; they have not been sent. The reports contain device diagnostics and stack traces, so review the attachment before forwarding it publicly.

## Action script blocked by module access policy

Reported on Samsung SM-A525M, Samsung SM-A035M, TECNO KL5, and Motorola Edge 50 Fusion (Android 13–16; four logs).

**Subject:** Re: OmniShizuku report — module action blocked

```text
Hi,

Thanks for sending the report. The log shows that OmniShizuku blocked a module action because that module is not allowed by the current module access policy. This protection is intentional, but the app should show a clear result instead of treating the policy block as an uncaught crash. I’ve updated that error handling for the upcoming development build.

Please only allow modules you trust. If this still happens on the next build, please share the module name, the action you tapped, and a fresh report using the in-app share button.

Crash logs stay on your device until you choose to share them.

Thanks,
OmniShizuku support
```

## Oversized repository avatar bitmap

Reported twice on TECNO BG7 / Android 13. The captured bitmap was about 118 MB.

**Subject:** Re: OmniShizuku report — app closed while drawing an image

```text
Hi,

Thanks for the two reports. The stack trace points to a very large repository image being drawn in the catalog. I’ve added a download size limit and image downsampling so catalog avatars use much less memory in the upcoming development build.

Please try that build when it is available and let me know whether the catalog still closes. If it does, please include which catalog page or repository was open. You can choose whether to share a new diagnostic log; logs are not uploaded automatically.

Thanks,
OmniShizuku support
```

## Duplicate app key in the app list

Reported twice on realme RMX3910 / Android 16. The repeated key was `com.oasisfeng.island`.

**Subject:** Re: OmniShizuku report — duplicate app entry

```text
Hi,

Thanks for reporting this. The crash is caused by the same package appearing more than once in a Compose app list, which can happen when Android exposes app entries from more than one profile. I’ve updated affected app lists to identify entries by package and UID, and the Shizuku-authorized app list now removes duplicate package/UID entries.

Please let me know which screen you were using if the issue continues on the next development build. A fresh in-app report would help confirm the remaining list involved.

Thanks,
OmniShizuku support
```

## Reflective enum `values()` lookup

Reported on Motorola One Fusion (build 508).

**Subject:** Re: OmniShizuku report — reflective enum lookup

```text
Hi,

Thanks for the report. The exception shows a reflective lookup failing to find an enum's generated `values()` method in the release build. I’ve added a keep rule for enum reflection methods so the optimizer preserves them in future builds.

I can’t confirm the fix on your device until a release build passes CI and is available to install. If it still occurs on that build, please send a fresh report and mention what screen or action was open.

Thanks,
OmniShizuku support
```

## Shizuku permission denied

Reported on WALTON NEXG N27 (build 508).

**Subject:** Re: OmniShizuku report — permission denied

```text
Hi,

Thanks for sending the log. It records a permission denial during a remote Shizuku call. Please confirm that Shizuku is running and that the app or feature you used has been authorized in Shizuku's app list. Then retry the same action.

If it is already authorized, please reply with the screen and action that triggered the message, plus a fresh in-app diagnostic report. Please avoid granting Android secure-settings or other sensitive permissions unless the requested feature specifically needs them and you trust the app requesting access.

Thanks,
OmniShizuku support
```

## Android 9 install rejected (`INSTALL_FAILED_OLDER_SDK`)

Reported on Huawei JKM-LX1 / Android 9 (API 28).

**Subject:** Re: OmniShizuku report — Android version compatibility

```text
Hi,

Thanks for the report. Android rejected this APK because it requires Android API 29 or newer, while this device runs API 28 (Android 9). This is an install compatibility limitation, not a crash during app use.

Please use a build that supports API 28 if one is available for your device, or install this version on Android 10 or newer. I’ll make the minimum Android version clearer in the release notes.

Thanks,
OmniShizuku support
```

## Report without a captured exception

Reported on Motorola Edge 50 Fusion / Android 16; no exception was included in the supplied log.

**Subject:** Re: OmniShizuku report — more details needed

```text
Hi,

Thanks for the report. The attached log does not contain a captured exception, so I can’t identify what went wrong yet. Could you reply with the screen you were using, the steps just before the problem, and whether the app closed, froze, or showed an error?

If it happens again, you can choose to share a fresh diagnostic report from the app. The report remains on your device unless you choose a share app and send it.

Thanks,
OmniShizuku support
```
