#!/system/bin/sh
# SystemUI Tuner diagnostic summary action (OmniShizuku ADB Module)

echo "Clock seconds: $(settings get secure clock_seconds 2>/dev/null)"
echo "Battery percent: $(settings get secure status_bar_show_battery_percent 2>/dev/null)"
echo "Icon blacklist: $(settings get secure icon_blacklist 2>/dev/null)"
echo "Immersive policy: $(settings get global policy_control 2>/dev/null)"
echo "Animator scale: $(settings get global animator_duration_scale 2>/dev/null)"
