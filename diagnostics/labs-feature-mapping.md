# OmniShizuku Labs — 134-Tool Feature Mapping

- **Target Registry:** `ToolboxThemeAndModels.kt` contains **181 unique `ToolboxTool` entries**.
- **Detail Screen Routes:** `ToolboxToolDetailScreen.kt` contains **121 unique route keys**.
- **Mapping Summary:** **131/134** auto-matched by exact normalized name/ID (111 in `ToolboxToolDetailScreen.kt` + 20 dedicated screens/handlers), **2** mapped by semantic alias (`logs` → `logcat_viewer`, `raw` → `settings_assistant`), **1** unmapped new proposal (`overlays` — RRO overlay switches).

| # | Ref ID | Ref Group | Ref Name | Ref Method | Ref Entry | Target ID | Target Name | Routing | Status |
|---:|---|---|---|---|---|---|---|---|---|
| 1 | `red` | `SCREEN` | Red lamp | `redLamp` | `PagesScreen.kt:19` | `red_lamp` | Red lamp | `ToolboxToolDetailScreen.kt` | `mapped` |
| 2 | `dots` | `SCREEN` | Pixel dots | `pixelDots` | `PagesScreen.kt:41` | `pixel_dots` | Pixel dots | `ToolboxToolDetailScreen.kt` | `mapped` |
| 3 | `hz` | `SCREEN` | Refresh rate | `refreshRate` | `PagesScreen.kt:132` | `refresh_rate` | Refresh rate | `ToolboxToolDetailScreen.kt` | `mapped` |
| 4 | `dim` | `SCREEN` | Extra dim | `extraDim` | `PagesScreen.kt:183` | `extra_dim` | Extra dim | `ToolboxToolDetailScreen.kt` | `mapped` |
| 5 | `tint` | `SCREEN` | Color lens | `colorLens` | `PagesScreen.kt:206` | `color_lens` | Color lens | `ToolboxToolDetailScreen.kt` | `mapped` |
| 6 | `color` | `SCREEN` | Color strength | `colorStrength` | `PagesScreen.kt:239` | `color_strength` | Color strength | `ToolboxToolDetailScreen.kt` | `mapped` |
| 7 | `smart` | `SCREEN` | Smart invert | `smartInvert` | `Held.kt:778, PagesScreen.kt:256` | `smart_invert` | Smart invert | `ToolboxToolDetailScreen.kt` | `mapped` |
| 8 | `mono` | `SCREEN` | Pure black and white | `pureMono` | `PagesFilters.kt:52` | `pure_bw` | Pure black and white | `ToolboxToolDetailScreen.kt` | `mapped` |
| 9 | `looks` | `SCREEN` | Color looks | `colorLooks` | `PagesFilters.kt:72` | `color_looks` | Color looks | `ToolboxToolDetailScreen.kt` | `mapped` |
| 10 | `mix` | `SCREEN` | Color mixer | `colorMixer` | `PagesFilters.kt:11` | `color_mixer` | Color mixer | `ToolboxToolDetailScreen.kt` | `mapped` |
| 11 | `texture` | `SCREEN` | Textures | `textures` | `PagesFilters.kt:136` | `textures` | Textures | `ToolboxToolDetailScreen.kt` | `mapped` |
| 12 | `cover` | `SCREEN` | Cover up | `covers` | `PagesFilters.kt:159` | `cover_up` | Cover up | `ToolboxToolDetailScreen.kt` | `mapped` |
| 13 | `grid` | `SCREEN` | Grid lines | `gridLines` | `PagesFilters.kt:189` | `grid_lines` | Grid lines | `ToolboxToolDetailScreen.kt` | `mapped` |
| 14 | `cross` | `SCREEN` | Crosshair | `crosshair` | `PagesFilters.kt:223` | `crosshair` | Crosshair | `ToolboxToolDetailScreen.kt` | `mapped` |
| 15 | `guide` | `SCREEN` | Reading line | `readingLine` | `PagesTricks2.kt:1380` | `reading_line` | Reading line | `ToolboxToolDetailScreen.kt` | `mapped` |
| 16 | `hdr` | `SCREEN` | No HDR | `hdrOff` | `PagesLook2.kt:7` | `no_hdr` | No HDR | `ToolboxToolDetailScreen.kt` | `mapped` |
| 17 | `vision` | `SCREEN` | Color vision | `colorVision` | `PagesScreen.kt:315` | `color_vision` | Color vision | `ToolboxToolDetailScreen.kt` | `mapped` |
| 18 | `shrink` | `SCREEN` | Shrink and mirror | `shrink` | `PagesScreen.kt:335` | `shrink_mirror` | Shrink and mirror | `ToolboxToolDetailScreen.kt` | `mapped` |
| 19 | `size` | `SCREEN` | Resolution | `resolution` | `PagesScreen.kt:384` | `resolution` | Resolution | `ToolboxToolDetailScreen.kt` | `mapped` |
| 20 | `density` | `SCREEN` | Display size | `displaySize` | `PagesScreen.kt:417` | `display_size` | Display size | `ToolboxToolDetailScreen.kt` | `mapped` |
| 21 | `font` | `SCREEN` | Text size | `textSize` | `PagesScreen.kt:452` | `text_size` | Text size | `ToolboxToolDetailScreen.kt` | `mapped` |
| 22 | `timeout` | `SCREEN` | Screen timeout | `screenTimeout` | `PagesScreen.kt:482` | `screen_timeout` | Screen timeout | `ToolboxToolDetailScreen.kt` | `mapped` |
| 23 | `light` | `SCREEN` | Exact brightness | `exactBrightness` | `PagesLook2.kt:18` | `exact_brightness` | Exact brightness | `ToolboxToolDetailScreen.kt` | `mapped` |
| 24 | `easy` | `SCREEN` | Easy reading | `easyReading` | `PagesLook2.kt:43` | `easy_reading` | Easy reading | `ToolboxToolDetailScreen.kt` | `mapped` |
| 25 | `breaks` | `SCREEN` | Eye breaks | `eyeBreaks` | `Care.kt:518` | `eye_breaks` | Eye breaks | `ToolboxToolDetailScreen.kt` | `mapped` |
| 26 | `neck` | `SCREEN` | Neck check | `neckCheck` | `Care.kt:778` | `neck_check` | Neck check | `ToolboxToolDetailScreen.kt` | `mapped` |
| 27 | `awake` | `SCREEN` | Keep awake | `keepAwake` | `PagesScreen.kt:496` | `keep_awake` | Keep awake | `ToolboxToolDetailScreen.kt` | `mapped` |
| 28 | `rotate` | `SCREEN` | Force rotation | `forceRotation` | `PagesScreen.kt:517` | `force_rotation` | Force rotation | `ToolboxToolDetailScreen.kt` | `mapped` |
| 29 | `shield` | `SCREEN` | Palm guard | `palmGuard` | `PagesScreen.kt:545` | `palm_guard` | Palm guard | `ToolboxToolDetailScreen.kt` | `mapped` |
| 30 | `lab` | `TRICKS` | Screen lab | `screenLab` | `PagesScreen.kt:566` | `screen_lab` | Screen lab | `ToolboxToolDetailScreen.kt` | `mapped` |
| 31 | `clock` | `SCREEN` | Night clock | `nightClock` | `PagesFilters.kt:257` | `night_clock` | Night clock | `ToolboxToolDetailScreen.kt` | `mapped` |
| 32 | `eye` | `TRICKS` | Color picker | `colorPicker` | `PagesTricks2.kt:1522` | `color_picker` | Color picker | `ToolboxToolDetailScreen.kt` | `mapped` |
| 33 | `ruler` | `TRICKS` | Ruler | `ruler` | `PagesFilters.kt:286` | `ruler` | Ruler | `ToolboxToolDetailScreen.kt` | `mapped` |
| 34 | `shot` | `SCREEN` | Clean screenshot | `cleanShot` | `PagesScreen.kt:86` | `clean_screenshot` | Clean screenshot | `ToolboxToolDetailScreen.kt` | `mapped` |
| 35 | `finger` | `SCREEN` | Fingerprint spot | `fingerSpot` | `Finger.kt:330` | `fingerprint_spot` | Fingerprint spot | `ToolboxToolDetailScreen.kt` | `mapped` |
| 36 | `filters` | `SCREEN` | Filter check | `filterCheck` | `Report.kt:124` | `filter_check` | Filter check | `ToolboxToolDetailScreen.kt` | `mapped` |
| 37 | `palette` | `LOOK` | Color palette | `colorPalette` | `PagesLook.kt:27` | `color_palette` | Color palette | Dedicated screen / external handler | `mapped` |
| 38 | `sets` | `LOOK` | Color check | `colorCheck` | `ColorSets.kt:663` | `color_check` | Color check | `ToolboxToolDetailScreen.kt` | `mapped` |
| 39 | `anim` | `LOOK` | Animation speed | `animationSpeed` | `PagesLook.kt:76` | `animation_speed` | Animation speed | `ToolboxToolDetailScreen.kt` | `mapped` |
| 40 | `dark` | `LOOK` | Dark theme | `darkTheme` | `PagesLook.kt:125` | `dark_theme` | Dark theme | `ToolboxToolDetailScreen.kt` | `mapped` |
| 41 | `forcedark` | `LOOK` | Dark for every app | `forceDark` | `PagesLook.kt:130` | `dark_every_app` | Dark for every app | `ToolboxToolDetailScreen.kt` | `mapped` |
| 42 | `bar` | `LOOK` | Status bar icons | `statusBar` | `PagesLook.kt:144` | `status_bar_icons` | Status bar icons | Dedicated screen / external handler | `mapped` |
| 43 | `demo` | `LOOK` | Clean status bar | `cleanBar` | `PagesLook.kt:191` | `clean_status_bar` | Clean status bar | `ToolboxToolDetailScreen.kt` | `mapped` |
| 44 | `strip` | `LOOK` | Hide bar parts | `barParts` | `PagesLook2.kt:56` | `hide_bar_parts` | Hide bar parts | `ToolboxToolDetailScreen.kt` | `mapped` |
| 45 | `clicks` | `LOOK` | Silent phone | `clicks` | `PagesSound.kt:544` | `silent_phone` | Silent phone | Dedicated screen / external handler | `mapped` |
| 46 | `dream` | `LOOK` | Screensaver | `screensaver` | `PagesLook2.kt:90` | `screensaver` | Screensaver | `ToolboxToolDetailScreen.kt` | `mapped` |
| 47 | `back` | `LOOK` | Back gesture | `backGesture` | `PagesLook.kt:242` | `back_gesture` | Back gesture | `ToolboxToolDetailScreen.kt` | `mapped` |
| 48 | `touch` | `LOOK` | Long press | `longPress` | `PagesLook.kt:265` | `long_press` | Long press | `ToolboxToolDetailScreen.kt` | `mapped` |
| 49 | `blur` | `LOOK` | No blur | `noBlur` | `PagesLook.kt:307` | `no_blur` | No blur | `ToolboxToolDetailScreen.kt` | `mapped` |
| 50 | `peek` | `LOOK` | No popups | `noPopups` | `PagesLook.kt:320` | `no_popups` | No popups | `ToolboxToolDetailScreen.kt` | `mapped` |
| 51 | `freeze` | `APPS` | Freezer | `freezer` | `PagesApps.kt:17` | `freezer` | Freezer | Dedicated screen / external handler | `mapped` |
| 52 | `rest` | `APPS` | Background limits | `backgroundLimits` | `PagesApps.kt:83` | `background_limits` | Background limits | Dedicated screen / external handler | `mapped` |
| 53 | `hogs` | `APPS` | What's eating my phone | `hogs` | `PagesApps.kt:195` | `eating_phone` | What's eating my phone | Dedicated screen / external handler | `mapped` |
| 54 | `sweep` | `APPS` | Sweep | `sweep` | `PagesApps.kt:362` | `sweep` | Sweep | `ToolboxToolDetailScreen.kt` | `mapped` |
| 55 | `kill` | `APPS` | Close this app | `closeFront` | `PagesApps2.kt:604` | `close_this_app` | Close this app | `ToolboxToolDetailScreen.kt` | `mapped` |
| 56 | `pin` | `APPS` | Stay in this app | `pinApp` | `PagesApps2.kt:671` | `stay_in_app` | Stay in this app | `ToolboxToolDetailScreen.kt` | `mapped` |
| 57 | `remover` | `APPS` | App remover | `appRemover` | `PagesApps2.kt:28` | `app_remover` | App remover | Dedicated screen / external handler | `mapped` |
| 58 | `installer` | `APPS` | APK installer | `apkInstaller` | `PagesApps2.kt:127` | `apk_installer` | APK installer | Dedicated screen / external handler | `mapped` |
| 59 | `xray` | `APPS` | App X-ray | `appXray` | `PagesApps2.kt:378` | `app_xray` | App X-ray | `ToolboxToolDetailScreen.kt` | `mapped` |
| 60 | `links` | `APPS` | Link openers | `linkOpeners` | `PagesApps2.kt:696` | `link_openers` | Link openers | `ToolboxToolDetailScreen.kt` | `mapped` |
| 61 | `ime` | `APPS` | Keyboard switch | `keyboardSwitch` | `PagesApps2.kt:768` | `keyboard_switch` | Keyboard switch | `ToolboxToolDetailScreen.kt` | `mapped` |
| 62 | `time` | `APPS` | App time | `appTime` | `PagesApps2.kt:840` | `app_time` | App time | `ToolboxToolDetailScreen.kt` | `mapped` |
| 63 | `sizes` | `APPS` | App sizes | `appSizes` | `PagesApps2.kt:978` | `app_sizes` | App sizes | `ToolboxToolDetailScreen.kt` | `mapped` |
| 64 | `starters` | `APPS` | Who starts with the phone | `whoStarts` | `PagesApps2.kt:1046` | `who_starts` | Who starts with the phone | `ToolboxToolDetailScreen.kt` | `mapped` |
| 65 | `notelog` | `APPS` | Notification history | `notificationLog` | `PagesApps2.kt:1079` | `notification_history` | Notification history | `ToolboxToolDetailScreen.kt` | `mapped` |
| 66 | `compile` | `APPS` | App tune-up | `tuneUp` | `PagesApps.kt:389` | `app_tune_up` | App tune-up | `ToolboxToolDetailScreen.kt` | `mapped` |
| 67 | `lang` | `APPS` | App language | `appLanguage` | `PagesApps.kt:465` | `app_language` | App language | `ToolboxToolDetailScreen.kt` | `mapped` |
| 68 | `game` | `APPS` | Game tuning | `gameTuning` | `PagesApps.kt:550` | `game_tuning` | Game tuning | Dedicated screen / external handler | `mapped` |
| 69 | `windows` | `APPS` | Floating windows | `floatingWindows` | `PagesApps.kt:631` | `floating_windows` | Floating windows | `ToolboxToolDetailScreen.kt` | `mapped` |
| 70 | `apk` | `APPS` | APK grabber | `apkGrabber` | `PagesApps.kt:663` | `apk_grabber` | APK grabber | `ToolboxToolDetailScreen.kt` | `mapped` |
| 71 | `doors` | `APPS` | Secret screens | `secretScreens` | `PagesApps.kt:731` | `secret_screens` | Secret screens | Dedicated screen / external handler | `mapped` |
| 72 | `battery` | `POWER` | Battery facts | `batteryFacts` | `PagesMore.kt:20` | `battery_facts` | Battery facts | Dedicated screen / external handler | `mapped` |
| 73 | `bell` | `POWER` | Charge bell | `chargeBell` | `PagesPower.kt:95` | `charge_bell` | Charge bell | `ToolboxToolDetailScreen.kt` | `mapped` |
| 74 | `eaters` | `POWER` | Battery eaters | `batteryEaters` | `PagesPower.kt:129` | `battery_eaters` | Battery eaters | `ToolboxToolDetailScreen.kt` | `mapped` |
| 75 | `wakers` | `POWER` | Who is awake | `whoIsAwake` | `PagesPower.kt:210` | `who_is_awake` | Who is awake | `ToolboxToolDetailScreen.kt` | `mapped` |
| 76 | `cpu` | `POWER` | Processor | `processor` | `PagesPower.kt:310` | `processor` | Processor | `ToolboxToolDetailScreen.kt` | `mapped` |
| 77 | `bench` | `POWER` | Little benchmark | `benchmark` | `PagesPower.kt:401` | `little_benchmark` | Little benchmark | `ToolboxToolDetailScreen.kt` | `mapped` |
| 78 | `perf` | `POWER` | Steady speed | `fullSpeed` | `PagesPower.kt:387` | `steady_speed` | Steady speed | `ToolboxToolDetailScreen.kt` | `mapped` |
| 79 | `meter` | `POWER` | Little meter | `littleMeter` | `PagesMore.kt:169` | `little_meter` | Little meter | `ToolboxToolDetailScreen.kt` | `mapped` |
| 80 | `doze` | `POWER` | Deep sleep now | `deepSleep` | `PagesMore.kt:201` | `deep_sleep_now` | Deep sleep now | `ToolboxToolDetailScreen.kt` | `mapped` |
| 81 | `saver` | `POWER` | Battery saver | `batterySaver` | `PagesMore.kt:216` | `battery_saver` | Battery saver | `ToolboxToolDetailScreen.kt` | `mapped` |
| 82 | `fakebat` | `POWER` | Fake battery | `fakeBattery` | `PagesMore.kt:221` | `fake_battery` | Fake battery | `ToolboxToolDetailScreen.kt` | `mapped` |
| 83 | `dns` | `NETWORK` | Private DNS | `privateDns` | `PagesMore.kt:258` | `private_dns` | Private DNS | `ToolboxToolDetailScreen.kt` | `mapped` |
| 84 | `check` | `NETWORK` | Internet check | `internetCheck` | `PagesMore.kt:304` | `internet_check` | Internet check | `ToolboxToolDetailScreen.kt` | `mapped` |
| 85 | `fire` | `NETWORK` | App firewall | `firewall` | `PagesNet.kt:59` | `app_firewall` | App firewall | Dedicated screen / external handler | `mapped` |
| 86 | `live` | `NETWORK` | Live connections | `liveConnections` | `PagesNet.kt:117` | `live_connections` | Live connections | `ToolboxToolDetailScreen.kt` | `mapped` |
| 87 | `eaten` | `NETWORK` | Data eaters | `dataEaters` | `PagesApps2.kt:907` | `data_eaters` | Data eaters | `ToolboxToolDetailScreen.kt` | `mapped` |
| 88 | `wifis` | `NETWORK` | Saved Wi-Fi | `savedWifi` | `PagesNet.kt:285, ShellService.kt:156` | `saved_wifi` | Saved Wi-Fi | Dedicated screen / external handler | `mapped` |
| 89 | `net` | `NETWORK` | Connection | `connection` | `PagesNet.kt:173` | `connection` | Connection | `ToolboxToolDetailScreen.kt` | `mapped` |
| 90 | `race` | `NETWORK` | Server race | `serverRace` | `PagesNet.kt:391` | `server_race` | Server race | `ToolboxToolDetailScreen.kt` | `mapped` |
| 91 | `scan` | `NETWORK` | No hidden scanning | `hiddenScanning` | `PagesNet.kt:527` | `no_hidden_scanning` | No hidden scanning | `ToolboxToolDetailScreen.kt` | `mapped` |
| 92 | `radios` | `NETWORK` | Radio desk | `radioDesk` | `PagesMore.kt:327` | `radio_desk` | Radio desk | `ToolboxToolDetailScreen.kt` | `mapped` |
| 93 | `plane` | `NETWORK` | Gentle airplane | `gentleAirplane` | `PagesMore.kt:439` | `gentle_airplane` | Gentle airplane | `ToolboxToolDetailScreen.kt` | `mapped` |
| 94 | `data` | `NETWORK` | Data saver | `dataSaver` | `PagesMore.kt:448` | `data_saver` | Data saver | `ToolboxToolDetailScreen.kt` | `mapped` |
| 95 | `wifiadb` | `NETWORK` | Wireless debugging | `wirelessDebugging` | `PagesMore.kt:455` | `wireless_debugging` | Wireless debugging | `ToolboxToolDetailScreen.kt` | `mapped` |
| 96 | `volume` | `SOUND` | Volume desk | `volumeDesk` | `PagesMore.kt:472` | `volume_desk` | Volume desk | `ToolboxToolDetailScreen.kt` | `mapped` |
| 97 | `ears` | `SOUND` | Mono and balance | `ears` | `PagesMore.kt:502` | `mono_balance` | Mono and balance | `ToolboxToolDetailScreen.kt` | `mapped` |
| 98 | `quiet` | `SOUND` | Quiet levels | `quiet` | `PagesSound.kt:526` | `quiet_levels` | Quiet levels | Dedicated screen / external handler | `mapped` |
| 99 | `eq` | `SOUND` | Equalizer | `equalizer` | `PagesSound.kt:494` | `equalizer` | Equalizer | Dedicated screen / external handler | `mapped` |
| 100 | `tone` | `SOUND` | Tone maker | `toneMaker` | `PagesSound.kt:96` | `tone_maker` | Tone maker | `ToolboxToolDetailScreen.kt` | `mapped` |
| 101 | `metro` | `SOUND` | Metronome | `metronome` | `PagesSound.kt:242` | `metronome` | Metronome | `ToolboxToolDetailScreen.kt` | `mapped` |
| 102 | `morse` | `SOUND` | Morse | `morse` | `PagesSound.kt:354` | `morse` | Morse | `ToolboxToolDetailScreen.kt` | `mapped` |
| 103 | `sleep` | `SOUND` | Sleep timer | `sleepTimer` | `Float.kt:326` | `sleep_timer` | Sleep timer | `ToolboxToolDetailScreen.kt` | `mapped` |
| 104 | `noise` | `SOUND` | Noise | `noise` | `PagesMore.kt:515` | `noise` | Noise | `ToolboxToolDetailScreen.kt` | `mapped` |
| 105 | `torch` | `SOUND` | Flashlight | `flashlight` | `PagesMore.kt:631` | `flashlight` | Flashlight | `ToolboxToolDetailScreen.kt` | `mapped` |
| 106 | `lamp` | `SOUND` | Screen lamp | `screenLamp` | `PagesMore.kt:666` | `screen_lamp` | Screen lamp | `ToolboxToolDetailScreen.kt` | `mapped` |
| 107 | `buzz` | `SOUND` | Buzz | `buzz` | `Care.kt:269, PagesMore.kt:688, PagesScreen.kt:709, Rescue.kt:161` | `buzz` | Buzz | Dedicated screen / external handler | `mapped` |
| 108 | `rules` | `TRICKS` | Rules | `rules` | `Rules.kt:471` | `rules` | Rules | `ToolboxToolDetailScreen.kt` | `mapped` |
| 109 | `raw` | `TINKER` | Raw settings | `rawSettings` | `PagesTricks.kt:26` | `settings_assistant` | Settings Assistant | Partial — candidate for dedicated Raw Settings editor | `partial` |
| 110 | `diff` | `TINKER` | What changed? | `whatChanged` | `PagesTricks.kt:135` | `what_changed` | What changed? | `ToolboxToolDetailScreen.kt` | `mapped` |
| 111 | `shell` | `TINKER` | Command line | `commandLine` | `PagesTricks.kt:223` | `command_line` | Command line | Dedicated screen / external handler | `mapped` |
| 112 | `lock` | `APPS` | App lock | `appLock` | `Lock.kt:623` | `app_lock` | App lock | Dedicated screen / external handler | `mapped` |
| 113 | `float` | `TRICKS` | Floating button | `floatButton` | `Float.kt:231` | `floating_button` | Floating button | `ToolboxToolDetailScreen.kt` | `mapped` |
| 114 | `keys` | `TRICKS` | Volume tricks | `keyTricks` | `Acts.kt:246` | `volume_tricks` | Volume tricks | `ToolboxToolDetailScreen.kt` | `mapped` |
| 115 | `buttons` | `TRICKS` | Buttons | `phoneButtons` | `PagesTricks.kt:307` | `buttons` | Buttons | `ToolboxToolDetailScreen.kt` | `mapped` |
| 116 | `hidden` | `TINKER` | Hidden switches | `hiddenSwitches` | `PagesTricks2.kt:1157` | `hidden_switches` | Hidden switches | `ToolboxToolDetailScreen.kt` | `mapped` |
| 117 | `place` | `TRICKS` | Fake place | `fakePlace` | `PagesTricks2.kt:128` | `fake_place` | Fake place | Dedicated screen / external handler | `mapped` |
| 118 | `zone` | `TRICKS` | Time zone | `timeZone` | `PagesTricks2.kt:155` | `time_zone` | Time zone | `ToolboxToolDetailScreen.kt` | `mapped` |
| 119 | `type` | `TRICKS` | Type for me | `typeForMe` | `PagesTricks2.kt:203` | `type_for_me` | Type for me | `ToolboxToolDetailScreen.kt` | `mapped` |
| 120 | `tapper` | `TRICKS` | Auto tapper | `autoTapper` | `PagesTricks2.kt:430` | `auto_tapper` | Auto tapper | `ToolboxToolDetailScreen.kt` | `mapped` |
| 121 | `record` | `TRICKS` | Screen recorder | `screenRecorder` | `Record.kt:627` | `screen_recorder` | Screen recorder | `ToolboxToolDetailScreen.kt` | `mapped` |
| 122 | `note` | `TRICKS` | Pinned note | `pinnedNote` | `PagesTricks2.kt:931` | `pinned_note` | Pinned note | `ToolboxToolDetailScreen.kt` | `mapped` |
| 123 | `qr` | `TRICKS` | QR maker | `qrMaker` | `PagesNet.kt:362` | `qr_maker` | QR maker | `ToolboxToolDetailScreen.kt` | `mapped` |
| 124 | `sensors` | `TRICKS` | Sensors | `sensors` | `PagesTricks2.kt:792` | `sensors` | Sensors | `ToolboxToolDetailScreen.kt` | `mapped` |
| 125 | `level` | `TRICKS` | Level | `bubbleLevel` | `PagesTricks2.kt:864` | `level` | Level | `ToolboxToolDetailScreen.kt` | `mapped` |
| 126 | `metal` | `TRICKS` | Metal finder | `metalFinder` | `PagesTricks2.kt:871` | `metal_finder` | Metal finder | `ToolboxToolDetailScreen.kt` | `mapped` |
| 127 | `facts` | `TINKER` | Phone facts | `phoneFacts` | `PagesTricks2.kt:548` | `phone_facts` | Phone facts | `ToolboxToolDetailScreen.kt` | `mapped` |
| 128 | `codecs` | `TINKER` | Video formats | `codecs` | `PagesTricks2.kt:679` | `video_formats` | Video formats | `ToolboxToolDetailScreen.kt` | `mapped` |
| 129 | `logs` | `TINKER` | Logs | `logs` | `PagesTricks2.kt:456` | `logcat_viewer` | Logcat Viewer | Dedicated OmniShizuku screen/tool | `mapped` |
| 130 | `where` | `TINKER` | Screen names | `whatScreen` | `PagesApps2.kt:627` | `screen_names` | Screen names | `ToolboxToolDetailScreen.kt` | `mapped` |
| 131 | `overlays` | `TINKER` | Overlay switches | `overlays` | `PagesTricks2.kt:1214` | — | Not mapped | New Labs feature proposal (RRO overlay switches); island_overlay is unrelated | `new proposal` |
| 132 | `restart` | `TINKER` | Restart menu | `restartMenu` | `PagesTricks2.kt:967` | `restart_menu` | Restart menu | Dedicated screen / external handler | `mapped` |
| 133 | `setup` | `TRICKS` | Save my setup | `saveSetup` | `PagesTricks2.kt:1468` | `save_my_setup` | Save my setup | `ToolboxToolDetailScreen.kt` | `mapped` |
| 134 | `dev` | `TINKER` | Developer switches | `devSwitches` | `PagesTricks.kt:372` | `developer_switches` | Developer switches | `ToolboxToolDetailScreen.kt` | `mapped` |
