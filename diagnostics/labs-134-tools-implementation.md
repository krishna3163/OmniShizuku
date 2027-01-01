# OmniShizuku Labs — 134 Tools Implementation Tracker

Status pipeline: `NOT_STARTED` → `ANALYZED` → `MAPPED` → `IMPLEMENTED` → `UI_COMPLETE` → `TESTED` → `VERIFIED` (`BLOCKED` when restricted/missing environment).

> **Honesty Note:** No Gradle build, Compose UI test, or physical Android device verification can execute inside this sandbox (no full `krishna3163/OmniShizuku` clone or Android SDK). Therefore **0 tools** are marked `TESTED` or `VERIFIED`. `dolphy/` (3,078 files) remains strictly untouched.

## Category Progress Summary

| Category | Total | Analyzed | Mapped | Implemented/UI | Tested/Verified | Status |
|---|---:|---:|---:|---:|---:|---|
| `SCREEN` | 33 | 33 | 33 | 33 | 0 | Active batch complete (static audit + surgical patch) |
| `APPS` | 22 | 22 | 22 | 0 (pending audit) | 0 | Queued next |
| `TRICKS` | 18 | 18 | 18 | 0 (pending audit) | 0 | Queued |
| `LOOK` | 14 | 14 | 14 | 0 (pending audit) | 0 | Queued |
| `NETWORK` | 13 | 13 | 13 | 0 (pending audit) | 0 | Queued |
| `SOUND` | 12 | 12 | 12 | 0 (pending audit) | 0 | Queued |
| `POWER` | 11 | 11 | 11 | 0 (pending audit) | 0 | Queued |
| `TINKER` | 11 | 11 | 9 (+1 partial, +1 new) | 0 (pending audit) | 0 | Queued |

## SCREEN (33 tools)

| # | Ref ID | Tool Name | Capability | Ref Entry | Target ID | Status | Notes |
|---:|---|---|---|---|---|---|---|
| 1 | `red` | Red lamp | `SHIZUKU_OR_DRAW` | `PagesScreen.kt:19` | `red_lamp` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 2 | `dots` | Pixel dots | `SHIZUKU_OR_DRAW` | `PagesScreen.kt:41` | `pixel_dots` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 3 | `hz` | Refresh rate | `SHIZUKU` | `PagesScreen.kt:132` | `refresh_rate` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 4 | `dim` | Extra dim | `SHIZUKU_OR_DRAW` | `PagesScreen.kt:183` | `extra_dim` | `IMPLEMENTED` | Backed by DisplayCtrl + OverlaySvc; null-safety patched in ToolboxDisplayBridgeService.kt |
| 5 | `tint` | Color lens | `SHIZUKU_OR_DRAW` | `PagesScreen.kt:206` | `color_lens` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 6 | `color` | Color strength | `SHIZUKU` | `PagesScreen.kt:239` | `color_strength` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 7 | `smart` | Smart invert | `SHIZUKU` | `Held.kt:778, PagesScreen.kt:256` | `smart_invert` | `IMPLEMENTED` | Backed by DisplayCtrl; null-safety patched in ToolboxDisplayBridgeService.kt |
| 8 | `mono` | Pure black and white | `SHIZUKU` | `PagesFilters.kt:52` | `pure_bw` | `IMPLEMENTED` | Backed by DisplayCtrl; null-safety patched in ToolboxDisplayBridgeService.kt |
| 9 | `looks` | Color looks | `SHIZUKU` | `PagesFilters.kt:72` | `color_looks` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 10 | `mix` | Color mixer | `SHIZUKU` | `PagesFilters.kt:11` | `color_mixer` | `IMPLEMENTED` | Backed by DisplayCtrl; null-safety patched in ToolboxDisplayBridgeService.kt |
| 11 | `texture` | Textures | `SHIZUKU_OR_DRAW` | `PagesFilters.kt:136` | `textures` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 12 | `cover` | Cover up | `SHIZUKU_OR_DRAW` | `PagesFilters.kt:159` | `cover_up` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 13 | `grid` | Grid lines | `SHIZUKU_OR_DRAW` | `PagesFilters.kt:189` | `grid_lines` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 14 | `cross` | Crosshair | `SHIZUKU_OR_DRAW` | `PagesFilters.kt:223` | `crosshair` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 15 | `guide` | Reading line | `DRAW` | `PagesTricks2.kt:1380` | `reading_line` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 16 | `hdr` | No HDR | `SHIZUKU` | `PagesLook2.kt:7` | `no_hdr` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 17 | `vision` | Color vision | `SECURE` | `PagesScreen.kt:315` | `color_vision` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 18 | `shrink` | Shrink and mirror | `SHIZUKU` | `PagesScreen.kt:335` | `shrink_mirror` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 19 | `size` | Resolution | `SHIZUKU` | `PagesScreen.kt:384` | `resolution` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 20 | `density` | Display size | `SHIZUKU` | `PagesScreen.kt:417` | `display_size` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 21 | `font` | Text size | `SYSTEM` | `PagesScreen.kt:452` | `text_size` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 22 | `timeout` | Screen timeout | `SYSTEM` | `PagesScreen.kt:482` | `screen_timeout` | `UI_COMPLETE` | Patched double-selection bug + initial Settings.System read in labs-screen-fixes.patch |
| 23 | `light` | Exact brightness | `SYSTEM` | `PagesLook2.kt:18` | `exact_brightness` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 24 | `easy` | Easy reading | `SECURE` | `PagesLook2.kt:43` | `easy_reading` | `IMPLEMENTED` | Backed by DisplayCtrl; null-safety patched in ToolboxDisplayBridgeService.kt |
| 25 | `breaks` | Eye breaks | `DRAW` | `Care.kt:518` | `eye_breaks` | `IMPLEMENTED` | Note/toast reminder only; full overlay break timer pending |
| 26 | `neck` | Neck check | `DRAW` | `Care.kt:778` | `neck_check` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 27 | `awake` | Keep awake | `NOTHING` | `PagesScreen.kt:496` | `keep_awake` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 28 | `rotate` | Force rotation | `DRAW` | `PagesScreen.kt:517` | `force_rotation` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 29 | `shield` | Palm guard | `DRAW` | `PagesScreen.kt:545` | `palm_guard` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 30 | `clock` | Night clock | `NOTHING` | `PagesFilters.kt:257` | `night_clock` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 31 | `shot` | Clean screenshot | `SHIZUKU` | `PagesScreen.kt:86` | `clean_screenshot` | `IMPLEMENTED` | Backed by DisplayCtrl + OverlaySvc + Shell; null-safety patched |
| 32 | `finger` | Fingerprint spot | `SHIZUKU` | `Finger.kt:330` | `fingerprint_spot` | `IMPLEMENTED` | Route & engine wired in ToolboxToolDetailScreen.kt; runtime QA pending |
| 33 | `filters` | Filter check | `NOTHING` | `Report.kt:124` | `filter_check` | `IMPLEMENTED` | Backed by DisplayCtrl; null-safety patched in ToolboxDisplayBridgeService.kt |

## APPS (22 tools)

| # | Ref ID | Tool Name | Capability | Ref Entry | Target ID | Status | Notes |
|---:|---|---|---|---|---|---|---|
| 1 | `freeze` | Freezer | `SHIZUKU` | `PagesApps.kt:17` | `freezer` | `MAPPED` | Queued for per-category deep audit |
| 2 | `rest` | Background limits | `SHIZUKU` | `PagesApps.kt:83` | `background_limits` | `MAPPED` | Queued for per-category deep audit |
| 3 | `hogs` | What's eating my phone | `SHIZUKU` | `PagesApps.kt:195` | `eating_phone` | `MAPPED` | Queued for per-category deep audit |
| 4 | `sweep` | Sweep | `SHIZUKU` | `PagesApps.kt:362` | `sweep` | `MAPPED` | Queued for per-category deep audit |
| 5 | `kill` | Close this app | `SHIZUKU` | `PagesApps2.kt:604` | `close_this_app` | `MAPPED` | Queued for per-category deep audit |
| 6 | `pin` | Stay in this app | `SHIZUKU` | `PagesApps2.kt:671` | `stay_in_app` | `MAPPED` | Queued for per-category deep audit |
| 7 | `remover` | App remover | `SHIZUKU` | `PagesApps2.kt:28` | `app_remover` | `MAPPED` | Queued for per-category deep audit |
| 8 | `installer` | APK installer | `SHIZUKU` | `PagesApps2.kt:127` | `apk_installer` | `MAPPED` | Queued for per-category deep audit |
| 9 | `xray` | App X-ray | `NOTHING` | `PagesApps2.kt:378` | `app_xray` | `MAPPED` | Queued for per-category deep audit |
| 10 | `links` | Link openers | `SHIZUKU` | `PagesApps2.kt:696` | `link_openers` | `MAPPED` | Queued for per-category deep audit |
| 11 | `ime` | Keyboard switch | `SECURE` | `PagesApps2.kt:768` | `keyboard_switch` | `MAPPED` | Queued for per-category deep audit |
| 12 | `time` | App time | `NOTHING` | `PagesApps2.kt:840` | `app_time` | `MAPPED` | Queued for per-category deep audit |
| 13 | `sizes` | App sizes | `NOTHING` | `PagesApps2.kt:978` | `app_sizes` | `MAPPED` | Queued for per-category deep audit |
| 14 | `starters` | Who starts with the phone | `NOTHING` | `PagesApps2.kt:1046` | `who_starts` | `MAPPED` | Queued for per-category deep audit |
| 15 | `notelog` | Notification history | `SECURE` | `PagesApps2.kt:1079` | `notification_history` | `MAPPED` | Queued for per-category deep audit |
| 16 | `compile` | App tune-up | `SHIZUKU` | `PagesApps.kt:389` | `app_tune_up` | `MAPPED` | Queued for per-category deep audit |
| 17 | `lang` | App language | `SHIZUKU` | `PagesApps.kt:465` | `app_language` | `MAPPED` | Queued for per-category deep audit |
| 18 | `game` | Game tuning | `SHIZUKU` | `PagesApps.kt:550` | `game_tuning` | `MAPPED` | Queued for per-category deep audit |
| 19 | `windows` | Floating windows | `SHIZUKU` | `PagesApps.kt:631` | `floating_windows` | `MAPPED` | Queued for per-category deep audit |
| 20 | `apk` | APK grabber | `NOTHING` | `PagesApps.kt:663` | `apk_grabber` | `MAPPED` | Queued for per-category deep audit |
| 21 | `doors` | Secret screens | `NOTHING` | `PagesApps.kt:731` | `secret_screens` | `MAPPED` | Queued for per-category deep audit |
| 22 | `lock` | App lock | `SHIZUKU` | `Lock.kt:623` | `app_lock` | `MAPPED` | Queued for per-category deep audit |

## TRICKS (18 tools)

| # | Ref ID | Tool Name | Capability | Ref Entry | Target ID | Status | Notes |
|---:|---|---|---|---|---|---|---|
| 1 | `lab` | Screen lab | `NOTHING` | `PagesScreen.kt:566` | `screen_lab` | `MAPPED` | Queued for per-category deep audit |
| 2 | `eye` | Color picker | `SHIZUKU` | `PagesTricks2.kt:1522` | `color_picker` | `MAPPED` | Queued for per-category deep audit |
| 3 | `ruler` | Ruler | `NOTHING` | `PagesFilters.kt:286` | `ruler` | `MAPPED` | Queued for per-category deep audit |
| 4 | `rules` | Rules | `NOTHING` | `Rules.kt:471` | `rules` | `MAPPED` | Queued for per-category deep audit |
| 5 | `float` | Floating button | `DRAW` | `Float.kt:231` | `floating_button` | `MAPPED` | Queued for per-category deep audit |
| 6 | `keys` | Volume tricks | `SHIZUKU` | `Acts.kt:246` | `volume_tricks` | `MAPPED` | Queued for per-category deep audit |
| 7 | `buttons` | Buttons | `SHIZUKU` | `PagesTricks.kt:307` | `buttons` | `MAPPED` | Queued for per-category deep audit |
| 8 | `place` | Fake place | `SHIZUKU` | `PagesTricks2.kt:128` | `fake_place` | `MAPPED` | Queued for per-category deep audit |
| 9 | `zone` | Time zone | `SHIZUKU` | `PagesTricks2.kt:155` | `time_zone` | `MAPPED` | Queued for per-category deep audit |
| 10 | `type` | Type for me | `SHIZUKU` | `PagesTricks2.kt:203` | `type_for_me` | `MAPPED` | Queued for per-category deep audit |
| 11 | `tapper` | Auto tapper | `SHIZUKU` | `PagesTricks2.kt:430` | `auto_tapper` | `MAPPED` | Queued for per-category deep audit |
| 12 | `record` | Screen recorder | `SHIZUKU` | `Record.kt:627` | `screen_recorder` | `MAPPED` | Queued for per-category deep audit |
| 13 | `note` | Pinned note | `NOTHING` | `PagesTricks2.kt:931` | `pinned_note` | `MAPPED` | Queued for per-category deep audit |
| 14 | `qr` | QR maker | `NOTHING` | `PagesNet.kt:362` | `qr_maker` | `MAPPED` | Queued for per-category deep audit |
| 15 | `sensors` | Sensors | `NOTHING` | `PagesTricks2.kt:792` | `sensors` | `MAPPED` | Queued for per-category deep audit |
| 16 | `level` | Level | `NOTHING` | `PagesTricks2.kt:864` | `level` | `MAPPED` | Queued for per-category deep audit |
| 17 | `metal` | Metal finder | `NOTHING` | `PagesTricks2.kt:871` | `metal_finder` | `MAPPED` | Queued for per-category deep audit |
| 18 | `setup` | Save my setup | `NOTHING` | `PagesTricks2.kt:1468` | `save_my_setup` | `MAPPED` | Queued for per-category deep audit |

## LOOK (14 tools)

| # | Ref ID | Tool Name | Capability | Ref Entry | Target ID | Status | Notes |
|---:|---|---|---|---|---|---|---|
| 1 | `palette` | Color palette | `SECURE` | `PagesLook.kt:27` | `color_palette` | `MAPPED` | Queued for per-category deep audit |
| 2 | `sets` | Color check | `NOTHING` | `ColorSets.kt:663` | `color_check` | `MAPPED` | Queued for per-category deep audit |
| 3 | `anim` | Animation speed | `SECURE` | `PagesLook.kt:76` | `animation_speed` | `MAPPED` | Queued for per-category deep audit |
| 4 | `dark` | Dark theme | `SHIZUKU` | `PagesLook.kt:125` | `dark_theme` | `MAPPED` | Queued for per-category deep audit |
| 5 | `forcedark` | Dark for every app | `SHIZUKU` | `PagesLook.kt:130` | `dark_every_app` | `MAPPED` | Queued for per-category deep audit |
| 6 | `bar` | Status bar icons | `SECURE` | `PagesLook.kt:144` | `status_bar_icons` | `MAPPED` | Queued for per-category deep audit |
| 7 | `demo` | Clean status bar | `SHIZUKU` | `PagesLook.kt:191` | `clean_status_bar` | `MAPPED` | Queued for per-category deep audit |
| 8 | `strip` | Hide bar parts | `SHIZUKU` | `PagesLook2.kt:56` | `hide_bar_parts` | `MAPPED` | Queued for per-category deep audit |
| 9 | `clicks` | Silent phone | `SECURE` | `PagesSound.kt:544` | `silent_phone` | `MAPPED` | Queued for per-category deep audit |
| 10 | `dream` | Screensaver | `SECURE` | `PagesLook2.kt:90` | `screensaver` | `MAPPED` | Queued for per-category deep audit |
| 11 | `back` | Back gesture | `SECURE` | `PagesLook.kt:242` | `back_gesture` | `MAPPED` | Queued for per-category deep audit |
| 12 | `touch` | Long press | `SECURE` | `PagesLook.kt:265` | `long_press` | `MAPPED` | Queued for per-category deep audit |
| 13 | `blur` | No blur | `SECURE` | `PagesLook.kt:307` | `no_blur` | `MAPPED` | Queued for per-category deep audit |
| 14 | `peek` | No popups | `SECURE` | `PagesLook.kt:320` | `no_popups` | `MAPPED` | Queued for per-category deep audit |

## NETWORK (13 tools)

| # | Ref ID | Tool Name | Capability | Ref Entry | Target ID | Status | Notes |
|---:|---|---|---|---|---|---|---|
| 1 | `dns` | Private DNS | `SECURE` | `PagesMore.kt:258` | `private_dns` | `MAPPED` | Queued for per-category deep audit |
| 2 | `check` | Internet check | `SECURE` | `PagesMore.kt:304` | `internet_check` | `MAPPED` | Queued for per-category deep audit |
| 3 | `fire` | App firewall | `SHIZUKU` | `PagesNet.kt:59` | `app_firewall` | `MAPPED` | Queued for per-category deep audit |
| 4 | `live` | Live connections | `SHIZUKU` | `PagesNet.kt:117` | `live_connections` | `MAPPED` | Queued for per-category deep audit |
| 5 | `eaten` | Data eaters | `NOTHING` | `PagesApps2.kt:907` | `data_eaters` | `MAPPED` | Queued for per-category deep audit |
| 6 | `wifis` | Saved Wi-Fi | `SHIZUKU` | `PagesNet.kt:285, ShellService.kt:156` | `saved_wifi` | `MAPPED` | Queued for per-category deep audit |
| 7 | `net` | Connection | `NOTHING` | `PagesNet.kt:173` | `connection` | `MAPPED` | Queued for per-category deep audit |
| 8 | `race` | Server race | `SHIZUKU` | `PagesNet.kt:391` | `server_race` | `MAPPED` | Queued for per-category deep audit |
| 9 | `scan` | No hidden scanning | `SECURE` | `PagesNet.kt:527` | `no_hidden_scanning` | `MAPPED` | Queued for per-category deep audit |
| 10 | `radios` | Radio desk | `SHIZUKU` | `PagesMore.kt:327` | `radio_desk` | `MAPPED` | Queued for per-category deep audit |
| 11 | `plane` | Gentle airplane | `SECURE` | `PagesMore.kt:439` | `gentle_airplane` | `MAPPED` | Queued for per-category deep audit |
| 12 | `data` | Data saver | `SHIZUKU` | `PagesMore.kt:448` | `data_saver` | `MAPPED` | Queued for per-category deep audit |
| 13 | `wifiadb` | Wireless debugging | `SECURE` | `PagesMore.kt:455` | `wireless_debugging` | `MAPPED` | Queued for per-category deep audit |

## SOUND (12 tools)

| # | Ref ID | Tool Name | Capability | Ref Entry | Target ID | Status | Notes |
|---:|---|---|---|---|---|---|---|
| 1 | `volume` | Volume desk | `NOTHING` | `PagesMore.kt:472` | `volume_desk` | `MAPPED` | Queued for per-category deep audit |
| 2 | `ears` | Mono and balance | `SHIZUKU` | `PagesMore.kt:502` | `mono_balance` | `MAPPED` | Queued for per-category deep audit |
| 3 | `quiet` | Quiet levels | `SHIZUKU` | `PagesSound.kt:526` | `quiet_levels` | `MAPPED` | Queued for per-category deep audit |
| 4 | `eq` | Equalizer | `NOTHING` | `PagesSound.kt:494` | `equalizer` | `MAPPED` | Queued for per-category deep audit |
| 5 | `tone` | Tone maker | `NOTHING` | `PagesSound.kt:96` | `tone_maker` | `MAPPED` | Queued for per-category deep audit |
| 6 | `metro` | Metronome | `NOTHING` | `PagesSound.kt:242` | `metronome` | `MAPPED` | Queued for per-category deep audit |
| 7 | `morse` | Morse | `NOTHING` | `PagesSound.kt:354` | `morse` | `MAPPED` | Queued for per-category deep audit |
| 8 | `sleep` | Sleep timer | `NOTHING` | `Float.kt:326` | `sleep_timer` | `MAPPED` | Queued for per-category deep audit |
| 9 | `noise` | Noise | `NOTHING` | `PagesMore.kt:515` | `noise` | `MAPPED` | Queued for per-category deep audit |
| 10 | `torch` | Flashlight | `NOTHING` | `PagesMore.kt:631` | `flashlight` | `MAPPED` | Queued for per-category deep audit |
| 11 | `lamp` | Screen lamp | `NOTHING` | `PagesMore.kt:666` | `screen_lamp` | `MAPPED` | Queued for per-category deep audit |
| 12 | `buzz` | Buzz | `NOTHING` | `Care.kt:269, PagesMore.kt:688, PagesScreen.kt:709, Rescue.kt:161` | `buzz` | `MAPPED` | Queued for per-category deep audit |

## POWER (11 tools)

| # | Ref ID | Tool Name | Capability | Ref Entry | Target ID | Status | Notes |
|---:|---|---|---|---|---|---|---|
| 1 | `battery` | Battery facts | `NOTHING` | `PagesMore.kt:20` | `battery_facts` | `MAPPED` | Queued for per-category deep audit |
| 2 | `bell` | Charge bell | `NOTHING` | `PagesPower.kt:95` | `charge_bell` | `MAPPED` | Queued for per-category deep audit |
| 3 | `eaters` | Battery eaters | `SHIZUKU` | `PagesPower.kt:129` | `battery_eaters` | `MAPPED` | Queued for per-category deep audit |
| 4 | `wakers` | Who is awake | `SHIZUKU` | `PagesPower.kt:210` | `who_is_awake` | `MAPPED` | Queued for per-category deep audit |
| 5 | `cpu` | Processor | `SHIZUKU` | `PagesPower.kt:310` | `processor` | `MAPPED` | Queued for per-category deep audit |
| 6 | `bench` | Little benchmark | `NOTHING` | `PagesPower.kt:401` | `little_benchmark` | `MAPPED` | Queued for per-category deep audit |
| 7 | `perf` | Steady speed | `SHIZUKU` | `PagesPower.kt:387` | `steady_speed` | `MAPPED` | Queued for per-category deep audit |
| 8 | `meter` | Little meter | `DRAW` | `PagesMore.kt:169` | `little_meter` | `MAPPED` | Queued for per-category deep audit |
| 9 | `doze` | Deep sleep now | `SHIZUKU` | `PagesMore.kt:201` | `deep_sleep_now` | `MAPPED` | Queued for per-category deep audit |
| 10 | `saver` | Battery saver | `SHIZUKU` | `PagesMore.kt:216` | `battery_saver` | `MAPPED` | Queued for per-category deep audit |
| 11 | `fakebat` | Fake battery | `SHIZUKU` | `PagesMore.kt:221` | `fake_battery` | `MAPPED` | Queued for per-category deep audit |

## TINKER (11 tools)

| # | Ref ID | Tool Name | Capability | Ref Entry | Target ID | Status | Notes |
|---:|---|---|---|---|---|---|---|
| 1 | `raw` | Raw settings | `SHIZUKU` | `PagesTricks.kt:26` | `settings_assistant` | `MAPPED` | Partial match; candidate for dedicated Raw Settings editor |
| 2 | `diff` | What changed? | `SHIZUKU` | `PagesTricks.kt:135` | `what_changed` | `MAPPED` | Queued for per-category deep audit |
| 3 | `shell` | Command line | `SHIZUKU` | `PagesTricks.kt:223` | `command_line` | `MAPPED` | Queued for per-category deep audit |
| 4 | `hidden` | Hidden switches | `SHIZUKU` | `PagesTricks2.kt:1157` | `hidden_switches` | `MAPPED` | Queued for per-category deep audit |
| 5 | `facts` | Phone facts | `NOTHING` | `PagesTricks2.kt:548` | `phone_facts` | `MAPPED` | Queued for per-category deep audit |
| 6 | `codecs` | Video formats | `NOTHING` | `PagesTricks2.kt:679` | `video_formats` | `MAPPED` | Queued for per-category deep audit |
| 7 | `logs` | Logs | `SHIZUKU` | `PagesTricks2.kt:456` | `logcat_viewer` | `MAPPED` | Maps to existing Logcat Viewer |
| 8 | `where` | Screen names | `SHIZUKU` | `PagesApps2.kt:627` | `screen_names` | `MAPPED` | Queued for per-category deep audit |
| 9 | `overlays` | Overlay switches | `SHIZUKU` | `PagesTricks2.kt:1214` | `—` | `BLOCKED` | Not present in Labs yet (RRO overlay switches proposal) |
| 10 | `restart` | Restart menu | `SHIZUKU` | `PagesTricks2.kt:967` | `restart_menu` | `MAPPED` | Queued for per-category deep audit |
| 11 | `dev` | Developer switches | `SHIZUKU` | `PagesTricks.kt:372` | `developer_switches` | `MAPPED` | Queued for per-category deep audit |
