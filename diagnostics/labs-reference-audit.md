# OmniShizuku Labs — Reference Audit (`android-toolbox-main`)

- **Reference Archive:** `android-toolbox-main.zip` (`adrielGGmotion/android-toolbox`)
- **License:** GNU GPL v3 — **Do not copy source, assets, icons, fonts, or text.** All OmniShizuku Labs implementations must remain independent Jetpack Compose / Material 3 Expressive implementations.
- **Verified Registry Count:** **134 tools** in `Toolbox.kt` (0 missing page method locations).

## Category Breakdown

| Category | Count |
|---|---:|
| `APPS` | 22 |
| `LOOK` | 14 |
| `NETWORK` | 13 |
| `POWER` | 11 |
| `SCREEN` | 33 |
| `SOUND` | 12 |
| `TINKER` | 11 |
| `TRICKS` | 18 |

## Required Capability Breakdown

| Capability (`Need`) | Count |
|---|---:|
| `DRAW` | 7 |
| `NOTHING` | 36 |
| `SECURE` | 18 |
| `SHIZUKU` | 62 |
| `SHIZUKU_OR_DRAW` | 8 |
| `SYSTEM` | 3 |

## Exact Page-Entry File Distribution

| Source File | Tools Registered |
|---|---:|
| `Acts.kt` | 1 |
| `Care.kt` | 3 |
| `ColorSets.kt` | 1 |
| `Finger.kt` | 1 |
| `Float.kt` | 2 |
| `Held.kt` | 1 |
| `Lock.kt` | 1 |
| `PagesApps.kt` | 10 |
| `PagesApps2.kt` | 13 |
| `PagesFilters.kt` | 9 |
| `PagesLook.kt` | 10 |
| `PagesLook2.kt` | 5 |
| `PagesMore.kt` | 16 |
| `PagesNet.kt` | 7 |
| `PagesPower.kt` | 6 |
| `PagesScreen.kt` | 17 |
| `PagesSound.kt` | 6 |
| `PagesTricks.kt` | 5 |
| `PagesTricks2.kt` | 17 |
| `Record.kt` | 1 |
| `Report.kt` | 1 |
| `Rules.kt` | 1 |

## Complete 134-Tool Reference Registry (Resolved `file:line`)

| # | ID | Category | Tool Name | Page Method | Capability | Exact Entry File:Line |
|---:|---|---|---|---|---|---|
| 1 | `red` | `SCREEN` | Red lamp | `redLamp` | `SHIZUKU_OR_DRAW` | `PagesScreen.kt:19` |
| 2 | `dots` | `SCREEN` | Pixel dots | `pixelDots` | `SHIZUKU_OR_DRAW` | `PagesScreen.kt:41` |
| 3 | `hz` | `SCREEN` | Refresh rate | `refreshRate` | `SHIZUKU` | `PagesScreen.kt:132` |
| 4 | `dim` | `SCREEN` | Extra dim | `extraDim` | `SHIZUKU_OR_DRAW` | `PagesScreen.kt:183` |
| 5 | `tint` | `SCREEN` | Color lens | `colorLens` | `SHIZUKU_OR_DRAW` | `PagesScreen.kt:206` |
| 6 | `color` | `SCREEN` | Color strength | `colorStrength` | `SHIZUKU` | `PagesScreen.kt:239` |
| 7 | `smart` | `SCREEN` | Smart invert | `smartInvert` | `SHIZUKU` | `Held.kt:778, PagesScreen.kt:256` |
| 8 | `mono` | `SCREEN` | Pure black and white | `pureMono` | `SHIZUKU` | `PagesFilters.kt:52` |
| 9 | `looks` | `SCREEN` | Color looks | `colorLooks` | `SHIZUKU` | `PagesFilters.kt:72` |
| 10 | `mix` | `SCREEN` | Color mixer | `colorMixer` | `SHIZUKU` | `PagesFilters.kt:11` |
| 11 | `texture` | `SCREEN` | Textures | `textures` | `SHIZUKU_OR_DRAW` | `PagesFilters.kt:136` |
| 12 | `cover` | `SCREEN` | Cover up | `covers` | `SHIZUKU_OR_DRAW` | `PagesFilters.kt:159` |
| 13 | `grid` | `SCREEN` | Grid lines | `gridLines` | `SHIZUKU_OR_DRAW` | `PagesFilters.kt:189` |
| 14 | `cross` | `SCREEN` | Crosshair | `crosshair` | `SHIZUKU_OR_DRAW` | `PagesFilters.kt:223` |
| 15 | `guide` | `SCREEN` | Reading line | `readingLine` | `DRAW` | `PagesTricks2.kt:1380` |
| 16 | `hdr` | `SCREEN` | No HDR | `hdrOff` | `SHIZUKU` | `PagesLook2.kt:7` |
| 17 | `vision` | `SCREEN` | Color vision | `colorVision` | `SECURE` | `PagesScreen.kt:315` |
| 18 | `shrink` | `SCREEN` | Shrink and mirror | `shrink` | `SHIZUKU` | `PagesScreen.kt:335` |
| 19 | `size` | `SCREEN` | Resolution | `resolution` | `SHIZUKU` | `PagesScreen.kt:384` |
| 20 | `density` | `SCREEN` | Display size | `displaySize` | `SHIZUKU` | `PagesScreen.kt:417` |
| 21 | `font` | `SCREEN` | Text size | `textSize` | `SYSTEM` | `PagesScreen.kt:452` |
| 22 | `timeout` | `SCREEN` | Screen timeout | `screenTimeout` | `SYSTEM` | `PagesScreen.kt:482` |
| 23 | `light` | `SCREEN` | Exact brightness | `exactBrightness` | `SYSTEM` | `PagesLook2.kt:18` |
| 24 | `easy` | `SCREEN` | Easy reading | `easyReading` | `SECURE` | `PagesLook2.kt:43` |
| 25 | `breaks` | `SCREEN` | Eye breaks | `eyeBreaks` | `DRAW` | `Care.kt:518` |
| 26 | `neck` | `SCREEN` | Neck check | `neckCheck` | `DRAW` | `Care.kt:778` |
| 27 | `awake` | `SCREEN` | Keep awake | `keepAwake` | `NOTHING` | `PagesScreen.kt:496` |
| 28 | `rotate` | `SCREEN` | Force rotation | `forceRotation` | `DRAW` | `PagesScreen.kt:517` |
| 29 | `shield` | `SCREEN` | Palm guard | `palmGuard` | `DRAW` | `PagesScreen.kt:545` |
| 30 | `lab` | `TRICKS` | Screen lab | `screenLab` | `NOTHING` | `PagesScreen.kt:566` |
| 31 | `clock` | `SCREEN` | Night clock | `nightClock` | `NOTHING` | `PagesFilters.kt:257` |
| 32 | `eye` | `TRICKS` | Color picker | `colorPicker` | `SHIZUKU` | `PagesTricks2.kt:1522` |
| 33 | `ruler` | `TRICKS` | Ruler | `ruler` | `NOTHING` | `PagesFilters.kt:286` |
| 34 | `shot` | `SCREEN` | Clean screenshot | `cleanShot` | `SHIZUKU` | `PagesScreen.kt:86` |
| 35 | `finger` | `SCREEN` | Fingerprint spot | `fingerSpot` | `SHIZUKU` | `Finger.kt:330` |
| 36 | `filters` | `SCREEN` | Filter check | `filterCheck` | `NOTHING` | `Report.kt:124` |
| 37 | `palette` | `LOOK` | Color palette | `colorPalette` | `SECURE` | `PagesLook.kt:27` |
| 38 | `sets` | `LOOK` | Color check | `colorCheck` | `NOTHING` | `ColorSets.kt:663` |
| 39 | `anim` | `LOOK` | Animation speed | `animationSpeed` | `SECURE` | `PagesLook.kt:76` |
| 40 | `dark` | `LOOK` | Dark theme | `darkTheme` | `SHIZUKU` | `PagesLook.kt:125` |
| 41 | `forcedark` | `LOOK` | Dark for every app | `forceDark` | `SHIZUKU` | `PagesLook.kt:130` |
| 42 | `bar` | `LOOK` | Status bar icons | `statusBar` | `SECURE` | `PagesLook.kt:144` |
| 43 | `demo` | `LOOK` | Clean status bar | `cleanBar` | `SHIZUKU` | `PagesLook.kt:191` |
| 44 | `strip` | `LOOK` | Hide bar parts | `barParts` | `SHIZUKU` | `PagesLook2.kt:56` |
| 45 | `clicks` | `LOOK` | Silent phone | `clicks` | `SECURE` | `PagesSound.kt:544` |
| 46 | `dream` | `LOOK` | Screensaver | `screensaver` | `SECURE` | `PagesLook2.kt:90` |
| 47 | `back` | `LOOK` | Back gesture | `backGesture` | `SECURE` | `PagesLook.kt:242` |
| 48 | `touch` | `LOOK` | Long press | `longPress` | `SECURE` | `PagesLook.kt:265` |
| 49 | `blur` | `LOOK` | No blur | `noBlur` | `SECURE` | `PagesLook.kt:307` |
| 50 | `peek` | `LOOK` | No popups | `noPopups` | `SECURE` | `PagesLook.kt:320` |
| 51 | `freeze` | `APPS` | Freezer | `freezer` | `SHIZUKU` | `PagesApps.kt:17` |
| 52 | `rest` | `APPS` | Background limits | `backgroundLimits` | `SHIZUKU` | `PagesApps.kt:83` |
| 53 | `hogs` | `APPS` | What's eating my phone | `hogs` | `SHIZUKU` | `PagesApps.kt:195` |
| 54 | `sweep` | `APPS` | Sweep | `sweep` | `SHIZUKU` | `PagesApps.kt:362` |
| 55 | `kill` | `APPS` | Close this app | `closeFront` | `SHIZUKU` | `PagesApps2.kt:604` |
| 56 | `pin` | `APPS` | Stay in this app | `pinApp` | `SHIZUKU` | `PagesApps2.kt:671` |
| 57 | `remover` | `APPS` | App remover | `appRemover` | `SHIZUKU` | `PagesApps2.kt:28` |
| 58 | `installer` | `APPS` | APK installer | `apkInstaller` | `SHIZUKU` | `PagesApps2.kt:127` |
| 59 | `xray` | `APPS` | App X-ray | `appXray` | `NOTHING` | `PagesApps2.kt:378` |
| 60 | `links` | `APPS` | Link openers | `linkOpeners` | `SHIZUKU` | `PagesApps2.kt:696` |
| 61 | `ime` | `APPS` | Keyboard switch | `keyboardSwitch` | `SECURE` | `PagesApps2.kt:768` |
| 62 | `time` | `APPS` | App time | `appTime` | `NOTHING` | `PagesApps2.kt:840` |
| 63 | `sizes` | `APPS` | App sizes | `appSizes` | `NOTHING` | `PagesApps2.kt:978` |
| 64 | `starters` | `APPS` | Who starts with the phone | `whoStarts` | `NOTHING` | `PagesApps2.kt:1046` |
| 65 | `notelog` | `APPS` | Notification history | `notificationLog` | `SECURE` | `PagesApps2.kt:1079` |
| 66 | `compile` | `APPS` | App tune-up | `tuneUp` | `SHIZUKU` | `PagesApps.kt:389` |
| 67 | `lang` | `APPS` | App language | `appLanguage` | `SHIZUKU` | `PagesApps.kt:465` |
| 68 | `game` | `APPS` | Game tuning | `gameTuning` | `SHIZUKU` | `PagesApps.kt:550` |
| 69 | `windows` | `APPS` | Floating windows | `floatingWindows` | `SHIZUKU` | `PagesApps.kt:631` |
| 70 | `apk` | `APPS` | APK grabber | `apkGrabber` | `NOTHING` | `PagesApps.kt:663` |
| 71 | `doors` | `APPS` | Secret screens | `secretScreens` | `NOTHING` | `PagesApps.kt:731` |
| 72 | `battery` | `POWER` | Battery facts | `batteryFacts` | `NOTHING` | `PagesMore.kt:20` |
| 73 | `bell` | `POWER` | Charge bell | `chargeBell` | `NOTHING` | `PagesPower.kt:95` |
| 74 | `eaters` | `POWER` | Battery eaters | `batteryEaters` | `SHIZUKU` | `PagesPower.kt:129` |
| 75 | `wakers` | `POWER` | Who is awake | `whoIsAwake` | `SHIZUKU` | `PagesPower.kt:210` |
| 76 | `cpu` | `POWER` | Processor | `processor` | `SHIZUKU` | `PagesPower.kt:310` |
| 77 | `bench` | `POWER` | Little benchmark | `benchmark` | `NOTHING` | `PagesPower.kt:401` |
| 78 | `perf` | `POWER` | Steady speed | `fullSpeed` | `SHIZUKU` | `PagesPower.kt:387` |
| 79 | `meter` | `POWER` | Little meter | `littleMeter` | `DRAW` | `PagesMore.kt:169` |
| 80 | `doze` | `POWER` | Deep sleep now | `deepSleep` | `SHIZUKU` | `PagesMore.kt:201` |
| 81 | `saver` | `POWER` | Battery saver | `batterySaver` | `SHIZUKU` | `PagesMore.kt:216` |
| 82 | `fakebat` | `POWER` | Fake battery | `fakeBattery` | `SHIZUKU` | `PagesMore.kt:221` |
| 83 | `dns` | `NETWORK` | Private DNS | `privateDns` | `SECURE` | `PagesMore.kt:258` |
| 84 | `check` | `NETWORK` | Internet check | `internetCheck` | `SECURE` | `PagesMore.kt:304` |
| 85 | `fire` | `NETWORK` | App firewall | `firewall` | `SHIZUKU` | `PagesNet.kt:59` |
| 86 | `live` | `NETWORK` | Live connections | `liveConnections` | `SHIZUKU` | `PagesNet.kt:117` |
| 87 | `eaten` | `NETWORK` | Data eaters | `dataEaters` | `NOTHING` | `PagesApps2.kt:907` |
| 88 | `wifis` | `NETWORK` | Saved Wi-Fi | `savedWifi` | `SHIZUKU` | `PagesNet.kt:285, ShellService.kt:156` |
| 89 | `net` | `NETWORK` | Connection | `connection` | `NOTHING` | `PagesNet.kt:173` |
| 90 | `race` | `NETWORK` | Server race | `serverRace` | `SHIZUKU` | `PagesNet.kt:391` |
| 91 | `scan` | `NETWORK` | No hidden scanning | `hiddenScanning` | `SECURE` | `PagesNet.kt:527` |
| 92 | `radios` | `NETWORK` | Radio desk | `radioDesk` | `SHIZUKU` | `PagesMore.kt:327` |
| 93 | `plane` | `NETWORK` | Gentle airplane | `gentleAirplane` | `SECURE` | `PagesMore.kt:439` |
| 94 | `data` | `NETWORK` | Data saver | `dataSaver` | `SHIZUKU` | `PagesMore.kt:448` |
| 95 | `wifiadb` | `NETWORK` | Wireless debugging | `wirelessDebugging` | `SECURE` | `PagesMore.kt:455` |
| 96 | `volume` | `SOUND` | Volume desk | `volumeDesk` | `NOTHING` | `PagesMore.kt:472` |
| 97 | `ears` | `SOUND` | Mono and balance | `ears` | `SHIZUKU` | `PagesMore.kt:502` |
| 98 | `quiet` | `SOUND` | Quiet levels | `quiet` | `SHIZUKU` | `PagesSound.kt:526` |
| 99 | `eq` | `SOUND` | Equalizer | `equalizer` | `NOTHING` | `PagesSound.kt:494` |
| 100 | `tone` | `SOUND` | Tone maker | `toneMaker` | `NOTHING` | `PagesSound.kt:96` |
| 101 | `metro` | `SOUND` | Metronome | `metronome` | `NOTHING` | `PagesSound.kt:242` |
| 102 | `morse` | `SOUND` | Morse | `morse` | `NOTHING` | `PagesSound.kt:354` |
| 103 | `sleep` | `SOUND` | Sleep timer | `sleepTimer` | `NOTHING` | `Float.kt:326` |
| 104 | `noise` | `SOUND` | Noise | `noise` | `NOTHING` | `PagesMore.kt:515` |
| 105 | `torch` | `SOUND` | Flashlight | `flashlight` | `NOTHING` | `PagesMore.kt:631` |
| 106 | `lamp` | `SOUND` | Screen lamp | `screenLamp` | `NOTHING` | `PagesMore.kt:666` |
| 107 | `buzz` | `SOUND` | Buzz | `buzz` | `NOTHING` | `Care.kt:269, PagesMore.kt:688, PagesScreen.kt:709, Rescue.kt:161` |
| 108 | `rules` | `TRICKS` | Rules | `rules` | `NOTHING` | `Rules.kt:471` |
| 109 | `raw` | `TINKER` | Raw settings | `rawSettings` | `SHIZUKU` | `PagesTricks.kt:26` |
| 110 | `diff` | `TINKER` | What changed? | `whatChanged` | `SHIZUKU` | `PagesTricks.kt:135` |
| 111 | `shell` | `TINKER` | Command line | `commandLine` | `SHIZUKU` | `PagesTricks.kt:223` |
| 112 | `lock` | `APPS` | App lock | `appLock` | `SHIZUKU` | `Lock.kt:623` |
| 113 | `float` | `TRICKS` | Floating button | `floatButton` | `DRAW` | `Float.kt:231` |
| 114 | `keys` | `TRICKS` | Volume tricks | `keyTricks` | `SHIZUKU` | `Acts.kt:246` |
| 115 | `buttons` | `TRICKS` | Buttons | `phoneButtons` | `SHIZUKU` | `PagesTricks.kt:307` |
| 116 | `hidden` | `TINKER` | Hidden switches | `hiddenSwitches` | `SHIZUKU` | `PagesTricks2.kt:1157` |
| 117 | `place` | `TRICKS` | Fake place | `fakePlace` | `SHIZUKU` | `PagesTricks2.kt:128` |
| 118 | `zone` | `TRICKS` | Time zone | `timeZone` | `SHIZUKU` | `PagesTricks2.kt:155` |
| 119 | `type` | `TRICKS` | Type for me | `typeForMe` | `SHIZUKU` | `PagesTricks2.kt:203` |
| 120 | `tapper` | `TRICKS` | Auto tapper | `autoTapper` | `SHIZUKU` | `PagesTricks2.kt:430` |
| 121 | `record` | `TRICKS` | Screen recorder | `screenRecorder` | `SHIZUKU` | `Record.kt:627` |
| 122 | `note` | `TRICKS` | Pinned note | `pinnedNote` | `NOTHING` | `PagesTricks2.kt:931` |
| 123 | `qr` | `TRICKS` | QR maker | `qrMaker` | `NOTHING` | `PagesNet.kt:362` |
| 124 | `sensors` | `TRICKS` | Sensors | `sensors` | `NOTHING` | `PagesTricks2.kt:792` |
| 125 | `level` | `TRICKS` | Level | `bubbleLevel` | `NOTHING` | `PagesTricks2.kt:864` |
| 126 | `metal` | `TRICKS` | Metal finder | `metalFinder` | `NOTHING` | `PagesTricks2.kt:871` |
| 127 | `facts` | `TINKER` | Phone facts | `phoneFacts` | `NOTHING` | `PagesTricks2.kt:548` |
| 128 | `codecs` | `TINKER` | Video formats | `codecs` | `NOTHING` | `PagesTricks2.kt:679` |
| 129 | `logs` | `TINKER` | Logs | `logs` | `SHIZUKU` | `PagesTricks2.kt:456` |
| 130 | `where` | `TINKER` | Screen names | `whatScreen` | `SHIZUKU` | `PagesApps2.kt:627` |
| 131 | `overlays` | `TINKER` | Overlay switches | `overlays` | `SHIZUKU` | `PagesTricks2.kt:1214` |
| 132 | `restart` | `TINKER` | Restart menu | `restartMenu` | `SHIZUKU` | `PagesTricks2.kt:967` |
| 133 | `setup` | `TRICKS` | Save my setup | `saveSetup` | `NOTHING` | `PagesTricks2.kt:1468` |
| 134 | `dev` | `TINKER` | Developer switches | `devSwitches` | `SHIZUKU` | `PagesTricks.kt:372` |
