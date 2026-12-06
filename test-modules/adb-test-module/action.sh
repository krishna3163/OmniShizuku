#!/system/bin/sh
echo "ADB Test Module action.sh running"
echo "MODDIR=${MODDIR:-$(pwd)}"
id
echo "Android $(getprop ro.build.version.release) (SDK $(getprop ro.build.version.sdk))"
