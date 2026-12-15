window.OMNI_TILES = [
  {
    "category": "device",
    "title": "Android version",
    "description": "Android release",
    "command": "getprop ro.build.version.release"
  },
  {
    "category": "device",
    "title": "SDK level",
    "description": "Android API level",
    "command": "getprop ro.build.version.sdk"
  },
  {
    "category": "device",
    "title": "Device model",
    "description": "Model identifier",
    "command": "getprop ro.product.model"
  },
  {
    "category": "device",
    "title": "Manufacturer",
    "description": "Device manufacturer",
    "command": "getprop ro.product.manufacturer"
  },
  {
    "category": "device",
    "title": "Device codename",
    "description": "Product device codename",
    "command": "getprop ro.product.device"
  },
  {
    "category": "device",
    "title": "Build fingerprint",
    "description": "Build identity",
    "command": "getprop ro.build.fingerprint"
  },
  {
    "category": "device",
    "title": "Build number",
    "description": "Build display ID",
    "command": "getprop ro.build.display.id"
  },
  {
    "category": "device",
    "title": "CPU architecture",
    "description": "Primary ABI",
    "command": "getprop ro.product.cpu.abi"
  },
  {
    "category": "device",
    "title": "Supported ABIs",
    "description": "Available CPU ABIs",
    "command": "getprop ro.product.cpu.abilist"
  },
  {
    "category": "device",
    "title": "Kernel version",
    "description": "Linux kernel release",
    "command": "uname -r"
  },
  {
    "category": "device",
    "title": "Kernel details",
    "description": "Kernel build information",
    "command": "uname -a"
  },
  {
    "category": "device",
    "title": "Uptime",
    "description": "Time since boot",
    "command": "cat /proc/uptime"
  },
  {
    "category": "device",
    "title": "Boot reason",
    "description": "Last boot reason",
    "command": "getprop sys.boot.reason"
  },
  {
    "category": "device",
    "title": "Hardware platform",
    "description": "Board platform",
    "command": "getprop ro.board.platform"
  },
  {
    "category": "device",
    "title": "Security patch",
    "description": "Android security patch level",
    "command": "getprop ro.build.version.security_patch"
  },
  {
    "category": "device",
    "title": "OpenGL renderer",
    "description": "GPU renderer information",
    "command": "dumpsys SurfaceFlinger | grep -i -m 1 GLES"
  },
  {
    "category": "device",
    "title": "Display resolution",
    "description": "Physical display size",
    "command": "wm size"
  },
  {
    "category": "device",
    "title": "Display density",
    "description": "Logical display density",
    "command": "wm density"
  },
  {
    "category": "device",
    "title": "RAM summary",
    "description": "Memory availability",
    "command": "cat /proc/meminfo | head -n 8"
  },
  {
    "category": "device",
    "title": "Storage summary",
    "description": "Data partition capacity",
    "command": "df -h /data"
  },
  {
    "category": "connectivity",
    "title": "Wi-Fi state",
    "description": "Wi-Fi service state",
    "command": "settings get global wifi_on"
  },
  {
    "category": "connectivity",
    "title": "Airplane mode",
    "description": "Airplane mode setting",
    "command": "settings get global airplane_mode_on"
  },
  {
    "category": "connectivity",
    "title": "Bluetooth state",
    "description": "Bluetooth setting state",
    "command": "settings get global bluetooth_on"
  },
  {
    "category": "connectivity",
    "title": "NFC state",
    "description": "NFC adapter setting",
    "command": "settings get secure nfc_on"
  },
  {
    "category": "connectivity",
    "title": "Location mode",
    "description": "Location provider mode",
    "command": "settings get secure location_mode"
  },
  {
    "category": "connectivity",
    "title": "Private DNS mode",
    "description": "Private DNS policy",
    "command": "settings get global private_dns_mode"
  },
  {
    "category": "connectivity",
    "title": "Private DNS hostname",
    "description": "Configured DNS hostname",
    "command": "settings get global private_dns_specifier"
  },
  {
    "category": "connectivity",
    "title": "Data saver",
    "description": "Restrict background data setting",
    "command": "settings get global restrict_background_data"
  },
  {
    "category": "connectivity",
    "title": "Mobile data",
    "description": "Mobile data setting",
    "command": "settings get global mobile_data"
  },
  {
    "category": "connectivity",
    "title": "Wi-Fi interface",
    "description": "Wi-Fi interface details",
    "command": "ip -brief addr show wlan0"
  },
  {
    "category": "connectivity",
    "title": "Default route",
    "description": "Current default route",
    "command": "ip route show default"
  },
  {
    "category": "connectivity",
    "title": "Proxy host",
    "description": "Global proxy host",
    "command": "settings get global http_proxy"
  },
  {
    "category": "connectivity",
    "title": "VPN status",
    "description": "VPN service summary",
    "command": "dumpsys connectivity | grep -i -m 8 vpn"
  },
  {
    "category": "display",
    "title": "Screen brightness",
    "description": "Current brightness value",
    "command": "settings get system screen_brightness"
  },
  {
    "category": "display",
    "title": "Brightness mode",
    "description": "Automatic brightness mode",
    "command": "settings get system screen_brightness_mode"
  },
  {
    "category": "display",
    "title": "Screen timeout",
    "description": "Screen-off timeout in milliseconds",
    "command": "settings get system screen_off_timeout"
  },
  {
    "category": "display",
    "title": "Auto-rotate",
    "description": "Accelerometer rotation setting",
    "command": "settings get system accelerometer_rotation"
  },
  {
    "category": "display",
    "title": "User rotation",
    "description": "Current user rotation",
    "command": "settings get system user_rotation"
  },
  {
    "category": "display",
    "title": "Font scale",
    "description": "System font scale",
    "command": "settings get system font_scale"
  },
  {
    "category": "display",
    "title": "Window animation",
    "description": "Window animation scale",
    "command": "settings get global window_animation_scale"
  },
  {
    "category": "display",
    "title": "Transition animation",
    "description": "Transition animation scale",
    "command": "settings get global transition_animation_scale"
  },
  {
    "category": "display",
    "title": "Animator duration",
    "description": "Animator duration scale",
    "command": "settings get global animator_duration_scale"
  },
  {
    "category": "display",
    "title": "Dark theme",
    "description": "UI night mode setting",
    "command": "cmd uimode night"
  },
  {
    "category": "display",
    "title": "Refresh rate policy",
    "description": "Peak refresh rate",
    "command": "settings get system peak_refresh_rate"
  },
  {
    "category": "display",
    "title": "Minimum refresh rate",
    "description": "Minimum refresh rate",
    "command": "settings get system min_refresh_rate"
  },
  {
    "category": "sound",
    "title": "Ringer mode",
    "description": "Current ringer mode",
    "command": "settings get system mode_ringer"
  },
  {
    "category": "sound",
    "title": "Media volume",
    "description": "Media stream volume",
    "command": "settings get system volume_music"
  },
  {
    "category": "sound",
    "title": "Alarm volume",
    "description": "Alarm stream volume",
    "command": "settings get system volume_alarm"
  },
  {
    "category": "sound",
    "title": "Ring volume",
    "description": "Ring stream volume",
    "command": "settings get system volume_ring"
  },
  {
    "category": "sound",
    "title": "Notification volume",
    "description": "Notification stream volume",
    "command": "settings get system volume_notification"
  },
  {
    "category": "sound",
    "title": "Touch sounds",
    "description": "Touch sound setting",
    "command": "settings get system sound_effects_enabled"
  },
  {
    "category": "sound",
    "title": "Haptic feedback",
    "description": "Haptic feedback setting",
    "command": "settings get system haptic_feedback_enabled"
  },
  {
    "category": "sound",
    "title": "Do Not Disturb",
    "description": "Zen mode status",
    "command": "settings get global zen_mode"
  },
  {
    "category": "sound",
    "title": "Vibrate on ring",
    "description": "Vibrate setting",
    "command": "settings get system vibrate_when_ringing"
  },
  {
    "category": "system",
    "title": "Locale",
    "description": "System locale",
    "command": "getprop persist.sys.locale"
  },
  {
    "category": "system",
    "title": "Time zone",
    "description": "System time zone",
    "command": "getprop persist.sys.timezone"
  },
  {
    "category": "system",
    "title": "SELinux mode",
    "description": "SELinux enforcement state",
    "command": "getenforce"
  },
  {
    "category": "system",
    "title": "Android user",
    "description": "Current Android user",
    "command": "am get-current-user"
  },
  {
    "category": "system",
    "title": "Package count",
    "description": "Installed package count",
    "command": "pm list packages | wc -l"
  },
  {
    "category": "system",
    "title": "Process count",
    "description": "Running process count",
    "command": "ps -A | wc -l"
  },
  {
    "category": "system",
    "title": "CPU information",
    "description": "CPU model information",
    "command": "cat /proc/cpuinfo | grep -m 1 -E 'Hardware|model name|Processor'"
  },
  {
    "category": "system",
    "title": "Battery service",
    "description": "Battery service summary",
    "command": "dumpsys battery | head -n 24"
  },
  {
    "category": "system",
    "title": "Thermal status",
    "description": "Thermal service summary",
    "command": "dumpsys thermalservice | head -n 32"
  },
  {
    "category": "system",
    "title": "Power service",
    "description": "Power manager summary",
    "command": "dumpsys power | grep -i -m 12 'Wakefulness\\|Display Power\\|mWakefulness'"
  },
  {
    "category": "developer",
    "title": "ADB enabled",
    "description": "ADB debugging setting",
    "command": "settings get global adb_enabled"
  },
  {
    "category": "developer",
    "title": "USB debugging",
    "description": "USB debugging setting",
    "command": "settings get global development_settings_enabled"
  },
  {
    "category": "developer",
    "title": "Stay awake",
    "description": "Stay-awake developer setting",
    "command": "settings get global stay_on_while_plugged_in"
  },
  {
    "category": "developer",
    "title": "Strict mode",
    "description": "Strict mode visual indicator",
    "command": "settings get global strict_mode"
  },
  {
    "category": "developer",
    "title": "GPU debug layers",
    "description": "GPU debug app",
    "command": "settings get global gpu_debug_app"
  },
  {
    "category": "developer",
    "title": "Show touches",
    "description": "Pointer location / touch overlay",
    "command": "settings get system show_touches"
  },
  {
    "category": "developer",
    "title": "Pointer location",
    "description": "Pointer location setting",
    "command": "settings get system pointer_location"
  },
  {
    "category": "developer",
    "title": "ADB TCP port",
    "description": "ADB TCP port property",
    "command": "getprop service.adb.tcp.port"
  },
  {
    "category": "privacy",
    "title": "Unknown sources policy",
    "description": "Global install source policy",
    "command": "settings get secure install_non_market_apps"
  },
  {
    "category": "privacy",
    "title": "Location providers",
    "description": "Enabled location providers",
    "command": "settings get secure location_providers_allowed"
  },
  {
    "category": "privacy",
    "title": "Clipboard service",
    "description": "Clipboard service availability",
    "command": "service check clipboard"
  },
  {
    "category": "privacy",
    "title": "Accessibility services",
    "description": "Enabled accessibility services setting",
    "command": "settings get secure enabled_accessibility_services"
  },
  {
    "category": "privacy",
    "title": "Notification listeners",
    "description": "Enabled notification listeners setting",
    "command": "settings get secure enabled_notification_listeners"
  },
  {
    "category": "omni",
    "title": "Module identity",
    "description": "Current module metadata from host bridge",
    "command": "__MODULE_INFO__"
  },
  {
    "category": "omni",
    "title": "Bridge permission",
    "description": "Module shell bridge policy from host",
    "command": "__BRIDGE_PERMISSION__"
  },
  {
    "category": "omni",
    "title": "Shizuku identity",
    "description": "Shizuku process identity",
    "command": "id"
  },
  {
    "category": "omni",
    "title": "Shell environment",
    "description": "Current shell environment summary",
    "command": "echo \"uid=$(id -u) sdk=$(getprop ro.build.version.sdk) module=$SHIZUKU_MODULE_ID\""
  }
];