package moe.shizuku.manager.labs.toolbox.display;

interface IToolboxDisplayBridge {
    String applyColorTransform(in float[] matrix12, boolean skipScreenshots);
    void clearColorTransform();
    String probeCapabilities();
    void destroy();
}
