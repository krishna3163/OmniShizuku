#!/system/bin/sh
set -eu
echo "OmniShizuku Quick Settings Tiles"
echo "Module: ${SHIZUKU_MODULE_ID:-unknown}"
echo "Mode: ${SHIZUKU_MODULE_MODE:-unknown}"
echo "Identity:"
id
echo
echo "Android:"
echo "Release: $(getprop ro.build.version.release)"
echo "SDK: $(getprop ro.build.version.sdk)"
echo "Model: $(getprop ro.product.model)"
echo
echo "This action is read-only. Open the module WebUI for the 74 on-demand checks."
