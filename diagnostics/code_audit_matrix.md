# OmniShizuku Exhaustive Code Audit Matrix

Total files: 744 across 130 folders

### (root)/ (7 files)
- [ ] AppConstants.java
- [ ] Helps.java
- [ ] MainActivity.kt
- [ ] Manifest.java
- [ ] ShizukuApplication.kt
- [ ] ShizukuManagerProvider.kt
- [ ] ShizukuSettings.java

### about/ (2 files)
- [ ] about/AboutActivity.kt
- [ ] about/ShizukuApps.kt

### accessibility/ (5 files)
- [ ] accessibility/AccessibilityBootReceiver.kt
- [ ] accessibility/AccessibilityDaemonService.kt
- [ ] accessibility/AccessibilityKeepAliveStore.kt
- [ ] accessibility/AccessibilityManager.kt
- [ ] accessibility/AccessibilityManagerActivity.kt

### adb/ (19 files)
- [ ] adb/AdbArm.kt
- [ ] adb/AdbClient.kt
- [ ] adb/AdbException.kt
- [ ] adb/AdbKey.kt
- [ ] adb/AdbMdns.kt
- [ ] adb/AdbMessage.kt
- [ ] adb/AdbPairingAccessibilityService.kt
- [ ] adb/AdbPairingClient.kt
- [ ] adb/AdbPairingHelper.kt
- [ ] adb/AdbPairingService.kt
- [ ] adb/AdbPairingStateMachine.kt
- [ ] adb/AdbPairingTutorialActivity.kt
- [ ] adb/AdbProtocol.kt
- [ ] adb/AdbStarter.kt
- [ ] adb/StarterOutputFilter.kt
- [ ] adb/TvAdbPairingTutorialScreen.kt
- [ ] adb/WirelessAdbPinManager.kt
- [ ] adb/WirelessAdbPinService.kt
- [ ] adb/WirelessPortHunt.kt

### agy/ (1 files)
- [ ] agy/AgyCliEngine.kt

### ai/diagnostics/ (6 files)
- [ ] ai/diagnostics/ContextProviders.kt
- [ ] ai/diagnostics/DiagnosticModels.kt
- [ ] ai/diagnostics/DiagnosticPrivacyFilter.kt
- [ ] ai/diagnostics/ErrorClassifier.kt
- [ ] ai/diagnostics/ErrorKnowledgeBase.kt
- [ ] ai/diagnostics/OmniDiagnosticEngine.kt

### ai/provider/ (5 files)
- [ ] ai/provider/AIProvider.kt
- [ ] ai/provider/AIProviderAdapters.kt
- [ ] ai/provider/AIProviderCore.kt
- [ ] ai/provider/AIProviderModels.kt
- [ ] ai/provider/AIProviderStorage.kt

### ai/ui/ (3 files)
- [ ] ai/ui/DiagnosticHistoryScreen.kt
- [ ] ai/ui/OmniAiChatScreen.kt
- [ ] ai/ui/OmniAiProvidersScreen.kt

### app/ (3 files)
- [ ] app/AppActivity.kt
- [ ] app/AppBarActivity.kt
- [ ] app/ThemeHelper.java

### authorization/ (2 files)
- [ ] authorization/AuthorizationManager.kt
- [ ] authorization/RequestPermissionActivity.kt

### commandium/ (5 files)
- [ ] commandium/AiModelPicker.kt
- [ ] commandium/AiProvider.kt
- [ ] commandium/AiProviderPresets.kt
- [ ] commandium/AiProviderRepository.kt
- [ ] commandium/LocalDeviceAiAdvisor.kt

### compat/ (2 files)
- [ ] compat/DeviceCompatibilityHelper.kt
- [ ] compat/StubManager.kt

### comput/agent/ (2 files)
- [ ] comput/agent/AgentChats.kt
- [ ] comput/agent/ComputAgent.kt

### connector/ (1 files)
- [ ] connector/ShizukuConnectorProvider.kt

### debloater/ (3 files)
- [ ] debloater/CantaPackageOperations.kt
- [ ] debloater/DebloaterScreen.kt
- [ ] debloater/UadDatabase.kt

### deviceowner/ (1 files)
- [ ] deviceowner/DeviceOwnerManager.kt

### dfroot/ (1 files)
- [ ] dfroot/DFRootScreen.kt

### dhizuku/ (3 files)
- [ ] dhizuku/DhizukuAuthManager.kt
- [ ] dhizuku/DhizukuProvider.kt
- [ ] dhizuku/DhizukuService.kt

### display/ (9 files)
- [ ] display/DisplayConfigurationStore.kt
- [ ] display/DisplayConfigurationValidator.kt
- [ ] display/DisplayModels.kt
- [ ] display/DisplayProfileManager.kt
- [ ] display/DisplayRepository.kt
- [ ] display/DisplayRollbackCoordinator.kt
- [ ] display/DisplayRollbackManager.kt
- [ ] display/DisplayRollbackStateMachine.kt
- [ ] display/DisplayRollbackWorker.kt

### dnd/ (3 files)
- [ ] dnd/AutoDndManager.kt
- [ ] dnd/AutoDndScheduler.kt
- [ ] dnd/AutoDndScreen.kt

### dns/ (4 files)
- [ ] dns/DnsPresetCatalog.kt
- [ ] dns/PrivateDnsManager.kt
- [ ] dns/PrivateDnsScreen.kt
- [ ] dns/PrivateDnsTileService.kt

### dolphy/ (3 files)
- [ ] dolphy/DolphyLabPanels.kt
- [ ] dolphy/DolphyPluginsRepository.kt
- [ ] dolphy/DolphyScreen.kt

### dolphy/ble/ (19 files)
- [ ] dolphy/ble/BluetoothAdvertiser.kt
- [ ] dolphy/ble/BluetoothHelper.kt
- [ ] dolphy/ble/BluetoothJammerEngine.kt
- [ ] dolphy/ble/ContinuityDevice.kt
- [ ] dolphy/ble/ContinuitySpam.kt
- [ ] dolphy/ble/DolphyBleTelemetry.kt
- [ ] dolphy/ble/EasySetupDevice.kt
- [ ] dolphy/ble/EasySetupSpam.kt
- [ ] dolphy/ble/ElkBledomController.kt
- [ ] dolphy/ble/ElkBledomProtocol.kt
- [ ] dolphy/ble/FastPairDevice.kt
- [ ] dolphy/ble/FastPairSpam.kt
- [ ] dolphy/ble/Helper.kt
- [ ] dolphy/ble/HexUtils.kt
- [ ] dolphy/ble/Spammer.kt
- [ ] dolphy/ble/SwiftPairSpam.kt
- [ ] dolphy/ble/VivoDevice.kt
- [ ] dolphy/ble/VivoSpam.kt
- [ ] dolphy/ble/XiaomiQuickConnect.kt

### dolphy/ir/ (2 files)
- [ ] dolphy/ir/IrBackend.kt
- [ ] dolphy/ir/UsbIrManager.kt

### dolphy/viewmodel/ (1 files)
- [ ] dolphy/viewmodel/DolphyMainViewModel.kt

### essentials/ (22 files)
- [ ] essentials/BatteryCenterEngine.kt
- [ ] essentials/BatteryCenterScreen.kt
- [ ] essentials/BatteryGuardWorker.kt
- [ ] essentials/BatteryUsageDashboard.kt
- [ ] essentials/BatteryUsageStats.kt
- [ ] essentials/BypassChargingEngine.kt
- [ ] essentials/CaffeinateController.kt
- [ ] essentials/CaffeinateCoordinator.kt
- [ ] essentials/CaffeinateScreen.kt
- [ ] essentials/CaffeinateStateMachine.kt
- [ ] essentials/CaffeinateWakeLockService.kt
- [ ] essentials/ConsciousGatePrefs.kt
- [ ] essentials/EdgeLightingScreen.kt
- [ ] essentials/EssentialsScreen.kt
- [ ] essentials/IslandScreen.kt
- [ ] essentials/IslandService.kt
- [ ] essentials/MediaKeyScreen.kt
- [ ] essentials/PocketModeScreen.kt
- [ ] essentials/PocketModeService.kt
- [ ] essentials/ShutUpController.kt
- [ ] essentials/ShutUpScreen.kt
- [ ] essentials/SmartPixelsScreen.kt

### essentials/protection/ (2 files)
- [ ] essentials/protection/UniversalBatteryProtection.kt
- [ ] essentials/protection/UniversalBatteryProtectionCard.kt

### essentials/service/ (11 files)
- [ ] essentials/service/ButtonRemapController.kt
- [ ] essentials/service/EdgeLightingOverlayController.kt
- [ ] essentials/service/EssentialsAccessibilityService.kt
- [ ] essentials/service/EssentialsHealth.kt
- [ ] essentials/service/EssentialsHealthBanner.kt
- [ ] essentials/service/EssentialsNotificationListener.kt
- [ ] essentials/service/FlashlightPulseController.kt
- [ ] essentials/service/IslandOverlayController.kt
- [ ] essentials/service/IslandStateStore.kt
- [ ] essentials/service/PocketModeController.kt
- [ ] essentials/service/SmartPixelsController.kt

### feature/custom/ (1 files)
- [ ] feature/custom/CustomLabStore.kt

### feature/dolphy/ (11 files)
- [ ] feature/dolphy/DolphyDeviceBridge.kt
- [ ] feature/dolphy/DolphyDexLoader.kt
- [ ] feature/dolphy/DolphyLabSections.kt
- [ ] feature/dolphy/DolphyModels.kt
- [ ] feature/dolphy/DolphyNativeDataTools.kt
- [ ] feature/dolphy/DolphyPermissionAndSafeMode.kt
- [ ] feature/dolphy/DolphyPluginManager.kt
- [ ] feature/dolphy/DolphyPluginManifestParser.kt
- [ ] feature/dolphy/DolphyPluginRuntime.kt
- [ ] feature/dolphy/DolphyPythonInterpreter.kt
- [ ] feature/dolphy/DolphyRhinoEngine.kt

### feature/plugin/ (12 files)
- [ ] feature/plugin/BuiltInLabVisibilityStore.kt
- [ ] feature/plugin/LabPlugin.kt
- [ ] feature/plugin/LabPluginManager.kt
- [ ] feature/plugin/LabPluginStore.kt
- [ ] feature/plugin/LabsOfflineStoreRepository.kt
- [ ] feature/plugin/LabsPluginStoreCatalog.kt
- [ ] feature/plugin/LabsStoreCache.kt
- [ ] feature/plugin/LabsStoreSyncWorker.kt
- [ ] feature/plugin/ModularPluginHostScreen.kt
- [ ] feature/plugin/MultiSourceAppUpdateChecker.kt
- [ ] feature/plugin/OmniPluginContract.kt
- [ ] feature/plugin/PluginGuideTemplates.kt

### feature/registry/ (2 files)
- [ ] feature/registry/FeatureModels.kt
- [ ] feature/registry/FeatureRegistry.kt

### files/ (5 files)
- [ ] files/FileKind.kt
- [ ] files/FileOperations.kt
- [ ] files/PrivilegedFileProvider.kt
- [ ] files/PrivilegedFiles.kt
- [ ] files/PrivilegedFilesService.kt

### home/ (17 files)
- [ ] home/AccessibilityDialogHelper.kt
- [ ] home/AdbDialogFragment.kt
- [ ] home/AdbPairDialogFragment.kt
- [ ] home/AppOpeningSplashScreen.kt
- [ ] home/ContextSearchSheet.kt
- [ ] home/DetailHost.kt
- [ ] home/HomeActivity.kt
- [ ] home/HomeDashboardCards.kt
- [ ] home/HomeDiagnostics.kt
- [ ] home/HomeMetrics.kt
- [ ] home/HomeMetricsCalculator.kt
- [ ] home/HomeViewModel.kt
- [ ] home/NavBarCustomization.kt
- [ ] home/ServiceUptime.kt
- [ ] home/StartupChimePlayer.kt
- [ ] home/TVHomeScreen.kt
- [ ] home/WearHomeScreen.kt

### install/ (3 files)
- [ ] install/AppInstall.kt
- [ ] install/InstallApkActivity.kt
- [ ] install/PackageInspect.kt

### install/engine/ (3 files)
- [ ] install/engine/ApkValidator.kt
- [ ] install/engine/InstallExecutionEngine.kt
- [ ] install/engine/InstallModelsAndProfiles.kt

### ktx/ (5 files)
- [ ] ktx/ActivityResultLauncher.kt
- [ ] ktx/Context.kt
- [ ] ktx/Log.kt
- [ ] ktx/PackageManager.kt
- [ ] ktx/String.kt

### labs/appmonitor/ (2 files)
- [ ] labs/appmonitor/ActiveAppMonitorEngine.kt
- [ ] labs/appmonitor/ActiveAppMonitorScreen.kt

### labs/assistant/ (8 files)
- [ ] labs/assistant/AssistantModels.kt
- [ ] labs/assistant/AssistantSearchCoordinator.kt
- [ ] labs/assistant/EmbeddingGemmaAssistantEngine.kt
- [ ] labs/assistant/GeminiNanoAssistantEngine.kt
- [ ] labs/assistant/KeywordAssistantEngine.kt
- [ ] labs/assistant/SettingsAssistantScreen.kt
- [ ] labs/assistant/SettingsAssistantViewModel.kt
- [ ] labs/assistant/SettingsCatalog.kt

### labs/audiofocus/ (3 files)
- [ ] labs/audiofocus/AudioFocusModels.kt
- [ ] labs/audiofocus/MixedAudioFocusManager.kt
- [ ] labs/audiofocus/MixedAudioFocusScreen.kt

### labs/audiomaster/ (1 files)
- [ ] labs/audiomaster/AudioStreamMasterScreen.kt

### labs/bassbooster/ (2 files)
- [ ] labs/bassbooster/BassBoosterEngine.kt
- [ ] labs/bassbooster/BassBoosterScreen.kt

### labs/callrecorder/data/local/ (2 files)
- [ ] labs/callrecorder/data/local/RecordingPreferencesStore.kt
- [ ] labs/callrecorder/data/local/RecordingStorageManager.kt

### labs/callrecorder/data/repository/ (1 files)
- [ ] labs/callrecorder/data/repository/RecordingRepositoryImpl.kt

### labs/callrecorder/detection/ (2 files)
- [ ] labs/callrecorder/detection/CallDetectionManager.kt
- [ ] labs/callrecorder/detection/CallStateBroadcastReceiver.kt

### labs/callrecorder/diagnostics/ (1 files)
- [ ] labs/callrecorder/diagnostics/CompatibilityDiagnostics.kt

### labs/callrecorder/domain/model/ (2 files)
- [ ] labs/callrecorder/domain/model/CallRecorderModels.kt
- [ ] labs/callrecorder/domain/model/RecordingState.kt

### labs/callrecorder/domain/repository/ (1 files)
- [ ] labs/callrecorder/domain/repository/CallRecorderRepository.kt

### labs/callrecorder/permissions/ (1 files)
- [ ] labs/callrecorder/permissions/RecordingPermissionManager.kt

### labs/callrecorder/playback/ (1 files)
- [ ] labs/callrecorder/playback/RecordingPlayerManager.kt

### labs/callrecorder/recording/ (2 files)
- [ ] labs/callrecorder/recording/AudioCaptureManager.kt
- [ ] labs/callrecorder/recording/RecordingController.kt

### labs/callrecorder/service/ (1 files)
- [ ] labs/callrecorder/service/CallRecordingForegroundService.kt

### labs/callrecorder/ui/ (1 files)
- [ ] labs/callrecorder/ui/CallRecorderScreen.kt

### labs/callrecorder/ui/components/ (1 files)
- [ ] labs/callrecorder/ui/components/CallRecorderComponents.kt

### labs/callrecorder/viewmodel/ (1 files)
- [ ] labs/callrecorder/viewmodel/CallRecorderViewModel.kt

### labs/common/ (5 files)
- [ ] labs/common/AudioEffectOwnershipCoordinator.kt
- [ ] labs/common/LabExecutionMode.kt
- [ ] labs/common/LabOperationEngine.kt
- [ ] labs/common/LabSecurityAndUi.kt
- [ ] labs/common/LabsShellHelper.kt

### labs/common/components/ (3 files)
- [ ] labs/common/components/LabCardsAndStates.kt
- [ ] labs/common/components/LabControls.kt
- [ ] labs/common/components/LabOperationState.kt

### labs/customsound/ (2 files)
- [ ] labs/customsound/CustomSoundEngine.kt
- [ ] labs/customsound/CustomSoundScreen.kt

### labs/enforcedoze/ (4 files)
- [ ] labs/enforcedoze/EnforceDozeManager.kt
- [ ] labs/enforcedoze/EnforceDozeModels.kt
- [ ] labs/enforcedoze/EnforceDozeScreen.kt
- [ ] labs/enforcedoze/EnforceDozeService.kt

### labs/freezer/ (4 files)
- [ ] labs/freezer/FreezerAutoService.kt
- [ ] labs/freezer/FreezerModels.kt
- [ ] labs/freezer/FreezerRepository.kt
- [ ] labs/freezer/FreezerScreen.kt

### labs/gestures/ (2 files)
- [ ] labs/gestures/AdvancedGesturesScreen.kt
- [ ] labs/gestures/GestureEngine.kt

### labs/ghostnetwork/ (13 files)
- [ ] labs/ghostnetwork/GhostAutomationReceiver.kt
- [ ] labs/ghostnetwork/GhostBackgroundController.kt
- [ ] labs/ghostnetwork/GhostBootReceiver.kt
- [ ] labs/ghostnetwork/GhostNetworkManager.kt
- [ ] labs/ghostnetwork/GhostNetworkMask.kt
- [ ] labs/ghostnetwork/GhostNetworkModels.kt
- [ ] labs/ghostnetwork/GhostNetworkPresetCatalog.kt
- [ ] labs/ghostnetwork/GhostNetworkScreen.kt
- [ ] labs/ghostnetwork/GhostNetworkTileService.kt
- [ ] labs/ghostnetwork/GhostNetworkViewModel.kt
- [ ] labs/ghostnetwork/GhostNetworkWidgetProvider.kt
- [ ] labs/ghostnetwork/GhostProcessCollector.kt
- [ ] labs/ghostnetwork/GhostShellEngine.kt

### labs/haptics/ (2 files)
- [ ] labs/haptics/CustomHapticEngine.kt
- [ ] labs/haptics/CustomHapticScreen.kt

### labs/locationsimulation/ (3 files)
- [ ] labs/locationsimulation/LocationSimulationCore.kt
- [ ] labs/locationsimulation/LocationSimulationScreen.kt
- [ ] labs/locationsimulation/LocationSimulationService.kt

### labs/quicksettings/ (5 files)
- [ ] labs/quicksettings/LabsTileServices.kt
- [ ] labs/quicksettings/QuickSettingsCatalog.kt
- [ ] labs/quicksettings/QuickTilesActionHelpers.kt
- [ ] labs/quicksettings/QuickTilesCatalogSpec.kt
- [ ] labs/quicksettings/QuickTilesExtraServices.kt

### labs/signallock/ (3 files)
- [ ] labs/signallock/SignalLockEngine.kt
- [ ] labs/signallock/SignalLockModels.kt
- [ ] labs/signallock/SignalLockScreen.kt

### labs/soundmaster/ (7 files)
- [ ] labs/soundmaster/AudioCompatibilityManager.kt
- [ ] labs/soundmaster/AutoEqRepository.kt
- [ ] labs/soundmaster/DspEngine.kt
- [ ] labs/soundmaster/DspModels.kt
- [ ] labs/soundmaster/SoundMasterPresetImporters.kt
- [ ] labs/soundmaster/SoundMasterPresetSchema.kt
- [ ] labs/soundmaster/SoundMasterScreen.kt

### labs/systemuituner/ (5 files)
- [ ] labs/systemuituner/SystemUiTunerManager.kt
- [ ] labs/systemuituner/SystemUiTunerModels.kt
- [ ] labs/systemuituner/SystemUiTunerScreen.kt
- [ ] labs/systemuituner/SystemUiTunerSuiteEngine.kt
- [ ] labs/systemuituner/SystemUiTunerSuiteModels.kt

### labs/tethering/ (2 files)
- [ ] labs/tethering/CarrierTetheringController.kt
- [ ] labs/tethering/CarrierTetheringModels.kt

### labs/volumebooster/ (2 files)
- [ ] labs/volumebooster/VolumeBoosterEngine.kt
- [ ] labs/volumebooster/VolumeBoosterScreen.kt

### launchercontext/ (1 files)
- [ ] launchercontext/LauncherContextAccessibilityService.kt

### legacy/ (5 files)
- [ ] legacy/LegacyIsNotSupportedActivity.kt
- [ ] legacy/LegacyRishCompatibilityManager.kt
- [ ] legacy/LegacyRishCompatibilityService.kt
- [ ] legacy/LegacyRishCompatibilityStateMachine.kt
- [ ] legacy/ShellRequestHandlerActivity.kt

### logs/ (3 files)
- [ ] logs/CommandiumSheet.kt
- [ ] logs/ComputAgentSheet.kt
- [ ] logs/ComputScreen.kt

### manage/ (19 files)
- [ ] manage/ActiveFeaturesRegistry.kt
- [ ] manage/Activities.kt
- [ ] manage/AppAudit.kt
- [ ] manage/BlockedGates.kt
- [ ] manage/DeviceInfo.kt
- [ ] manage/FirewallApi.kt
- [ ] manage/ForceDark.kt
- [ ] manage/Hiding.kt
- [ ] manage/HidingGrants.kt
- [ ] manage/InstalledPackages.kt
- [ ] manage/KirizukuEngineering.kt
- [ ] manage/LabsReapply.kt
- [ ] manage/LabsToggleViewModel.kt
- [ ] manage/Logcat.kt
- [ ] manage/PackageTools.kt
- [ ] manage/TimedGrantsManager.kt
- [ ] manage/WifiBackup.kt
- [ ] manage/WifiControl.kt
- [ ] manage/WifiPasswords.kt

### management/ (5 files)
- [ ] management/AppDetailActivity.kt
- [ ] management/ApplicationManagementActivity.kt
- [ ] management/AppsViewModel.kt
- [ ] management/TvApplicationManagementScreen.kt
- [ ] management/WearApplicationManagementScreen.kt

### model/ (1 files)
- [ ] model/ServiceStatus.kt

### module/ (30 files)
- [ ] module/AdbModule.kt
- [ ] module/AdbModuleManager.kt
- [ ] module/AxBridgeProtocol.kt
- [ ] module/AxCatalogReliability.kt
- [ ] module/AxPluginDiagnostics.kt
- [ ] module/AxPluginInstallTransaction.kt
- [ ] module/AxPluginReliability.kt
- [ ] module/AxPluginRuntimeStaging.kt
- [ ] module/AxScriptExecutionController.kt
- [ ] module/AxServiceLifecycle.kt
- [ ] module/CuratedAppFeedStore.kt
- [ ] module/InstallZipModuleActivity.kt
- [ ] module/MagiskModuleStore.kt
- [ ] module/ModuleCatalog.kt
- [ ] module/ModuleCommand.kt
- [ ] module/ModuleCommandReview.kt
- [ ] module/ModuleJsBridge.kt
- [ ] module/ModulePackage.kt
- [ ] module/ModuleProp.kt
- [ ] module/ModuleScriptRunnerHelper.kt
- [ ] module/ModuleSettings.kt
- [ ] module/ModuleShortcutHelper.kt
- [ ] module/ModulesScreen.kt
- [ ] module/ModuleStoreComponents.kt
- [ ] module/ModuleUpdate.kt
- [ ] module/ModuleWebUi.kt
- [ ] module/ModuleWebViewActivity.kt
- [ ] module/TvModulesScreen.kt
- [ ] module/UnifiedStoreComponents.kt
- [ ] module/WearModulesScreen.kt

### module/catalog/ (5 files)
- [ ] module/catalog/CatalogScreen.kt
- [ ] module/catalog/TokenStore.kt
- [ ] module/catalog/TvCatalogScreen.kt
- [ ] module/catalog/WearCatalogScreen.kt
- [ ] module/catalog/WearTokenSettingsScreen.kt

### module/discovery/ (6 files)
- [ ] module/discovery/DiscoveredModule.kt
- [ ] module/discovery/DiscoveryCache.kt
- [ ] module/discovery/GitHubModels.kt
- [ ] module/discovery/ModuleDiscoveryManager.kt
- [ ] module/discovery/ModuleValidator.kt
- [ ] module/discovery/RateLimitTracker.kt

### module/download/ (10 files)
- [ ] module/download/AxPluginDetailsModel.kt
- [ ] module/download/AxPluginDetailsScreen.kt
- [ ] module/download/AxPluginDownloadsScreen.kt
- [ ] module/download/AxPluginNativeInstaller.kt
- [ ] module/download/PluginDownloadManager.kt
- [ ] module/download/PluginDownloadRepository.kt
- [ ] module/download/PluginDownloadSecurity.kt
- [ ] module/download/PluginDownloadState.kt
- [ ] module/download/PluginDownloadVerifier.kt
- [ ] module/download/PluginDownloadWorker.kt

### module/postinstall/ (1 files)
- [ ] module/postinstall/PostInstallSystem.kt

### module/update/ (14 files)
- [ ] module/update/AppUpdateController.kt
- [ ] module/update/AppUpdateDownloader.kt
- [ ] module/update/AppUpdateInstaller.kt
- [ ] module/update/AppUpdateSettingsGroup.kt
- [ ] module/update/GitHubReleaseModels.kt
- [ ] module/update/InAppUpdateBottomSheet.kt
- [ ] module/update/ModuleInstaller.kt
- [ ] module/update/SheveryAutoUpdateWorker.kt
- [ ] module/update/SheveryUpdateChecker.kt
- [ ] module/update/SheveryUpdateCheckWorker.kt
- [ ] module/update/SourceZipBuilder.kt
- [ ] module/update/UpdateChecker.kt
- [ ] module/update/UpdateResult.kt
- [ ] module/update/UpdateSettingsScreen.kt

### nightdog/ (1 files)
- [ ] nightdog/NightDogClient.kt

### notifications/ (14 files)
- [ ] notifications/HelperDismissReceiver.kt
- [ ] notifications/HelperMessageDispatcher.kt
- [ ] notifications/HelperNotificationManager.kt
- [ ] notifications/HelperNotificationPolicy.kt
- [ ] notifications/NotificationCore.kt
- [ ] notifications/NotificationLifecycleOwner.kt
- [ ] notifications/NotificationMigration.kt
- [ ] notifications/NotificationRegistry.kt
- [ ] notifications/OverlayMessageController.kt
- [ ] notifications/ServerHealth.kt
- [ ] notifications/UsbConnectionMonitor.kt
- [ ] notifications/UsbConnectionNotificationManager.kt
- [ ] notifications/UsbConnectionState.kt
- [ ] notifications/WatchdogLiveStateMapper.kt

### optimizer/ (13 files)
- [ ] optimizer/AxeronQuickBoostTileService.kt
- [ ] optimizer/AxeronRyTuneEngine.kt
- [ ] optimizer/AxeronRyTunePanels.kt
- [ ] optimizer/DeviceHardwareInfo.kt
- [ ] optimizer/DeviceOptimizations.kt
- [ ] optimizer/ExtraPowerOptimizationSpecs.kt
- [ ] optimizer/LabsTuningComponents.kt
- [ ] optimizer/LabsTuningHubScreen.kt
- [ ] optimizer/LabsTuningViewModels.kt
- [ ] optimizer/OptimizerManager.kt
- [ ] optimizer/OptimizerScreen.kt
- [ ] optimizer/SystemStats.kt
- [ ] optimizer/WakelockDrainAnalyzer.kt

### pip/ (4 files)
- [ ] pip/PipReceiver.kt
- [ ] pip/PipStarterActivity.kt
- [ ] pip/UniversalPipManager.kt
- [ ] pip/UniversalPiPScreen.kt

### plusfeatures/ (3 files)
- [ ] plusfeatures/OmniPlusPreferences.kt
- [ ] plusfeatures/OmniPlusSettingsScreen.kt
- [ ] plusfeatures/WhatsNewSheet.kt

### quicktiles/ (6 files)
- [ ] quicktiles/AdvancedPrivateDnsTileService.kt
- [ ] quicktiles/QuickActionDialogActivity.kt
- [ ] quicktiles/QuickTileSettingsManager.kt
- [ ] quicktiles/QuickTileSettingsScreen.kt
- [ ] quicktiles/ShortcutActionActivity.kt
- [ ] quicktiles/UsbDebuggingTileService.kt

### receiver/ (23 files)
- [ ] receiver/AppUpdateRestartReceiver.kt
- [ ] receiver/AuthenticatedReceiver.kt
- [ ] receiver/AutoDisableUsbDebuggingReceiver.kt
- [ ] receiver/BinderRequestReceiver.kt
- [ ] receiver/BootCompleteReceiver.kt
- [ ] receiver/HidingRestoreReceiver.kt
- [ ] receiver/IntentReceiver.kt
- [ ] receiver/LockedRunAtUnlock.kt
- [ ] receiver/ManualStartReceiver.kt
- [ ] receiver/ManualStopReceiver.kt
- [ ] receiver/NotifAttemptReceiver.kt
- [ ] receiver/NotifCancelReceiver.kt
- [ ] receiver/NotifRestoreReceiver.kt
- [ ] receiver/SheveryControlReceiver.kt
- [ ] receiver/SheveryDeviceAdminReceiver.kt
- [ ] receiver/ShizukuReceiver.kt
- [ ] receiver/ShizukuReceiverStarter.kt
- [ ] receiver/StartNowDecision.kt
- [ ] receiver/StartRequestDecision.kt
- [ ] receiver/UserUnlockedStarter.kt
- [ ] receiver/WatchdogAlarmReceiver.kt
- [ ] receiver/WatchdogStatusReceiver.kt
- [ ] receiver/WatchdogToggleReceiver.kt

### rotation/ (1 files)
- [ ] rotation/RotationScreen.kt

### search/indexing/ (1 files)
- [ ] search/indexing/SearchIndexBuilder.kt

### search/model/ (7 files)
- [ ] search/model/GeminiNanoSearchEngine.kt
- [ ] search/model/GemmaEmbeddingSearchEngine.kt
- [ ] search/model/KeywordSearchEngine.kt
- [ ] search/model/OnDeviceSemanticSearch.kt
- [ ] search/model/SearchEngine.kt
- [ ] search/model/SearchEngineRepositoryImpl.kt
- [ ] search/model/SearchModels.kt

### search/ui/ (1 files)
- [ ] search/ui/UniversalSearchSheet.kt

### security/ (6 files)
- [ ] security/AuthManager.kt
- [ ] security/AuthStateMachine.kt
- [ ] security/ScreenSecurityManager.kt
- [ ] security/ScreenSecurityScreen.kt
- [ ] security/SecuritySettings.kt
- [ ] security/SensitiveClipboard.kt

### security/safety/ (3 files)
- [ ] security/safety/AppSafetyChecker.kt
- [ ] security/safety/AppSafetyInfo.kt
- [ ] security/safety/PluginAntivirusScanner.kt

### service/ (10 files)
- [ ] service/DaemonLifecycleMachine.kt
- [ ] service/HidingWatchService.kt
- [ ] service/LockedBootStartService.kt
- [ ] service/SheveryNotificationManager.kt
- [ ] service/StartCircuitBreaker.kt
- [ ] service/StartupNotificationManager.kt
- [ ] service/WatchdogGuard.kt
- [ ] service/WatchdogManager.kt
- [ ] service/WatchdogRecoveryMachine.kt
- [ ] service/WatchdogService.kt

### settings/ (27 files)
- [ ] settings/AiManagerScreen.kt
- [ ] settings/AiProviderDialog.kt
- [ ] settings/BugReportDialog.kt
- [ ] settings/BugReportDialogActivity.kt
- [ ] settings/CompatStubsScreen.kt
- [ ] settings/CrashReportActivity.kt
- [ ] settings/DeveloperFeatures.kt
- [ ] settings/DeviceOwnerDelegationScreen.kt
- [ ] settings/DeviceOwnerScreen.kt
- [ ] settings/DeviceOwnerTransferScreen.kt
- [ ] settings/LabFeaturesActivity.kt
- [ ] settings/NavigationGesturePrefs.kt
- [ ] settings/NetworkFirewallActivity.kt
- [ ] settings/NetworkFirewallManager.kt
- [ ] settings/NightDogController.kt
- [ ] settings/SecuritySettingsScreen.kt
- [ ] settings/SettingsScreen.kt
- [ ] settings/TvLabMenuScreen.kt
- [ ] settings/TvSettingsScreen.kt
- [ ] settings/TvTokenSettingsScreen.kt
- [ ] settings/UsbDebuggingHideActivity.kt
- [ ] settings/UsbDebuggingHideManager.kt
- [ ] settings/UsbDebuggingHideService.kt
- [ ] settings/UsbDebuggingRecoveryJournal.kt
- [ ] settings/UsbDebuggingRecoveryStorageImpl.kt
- [ ] settings/UsbDebuggingStateMachine.kt
- [ ] settings/WearSettingsScreen.kt

### shell/ (14 files)
- [ ] shell/LocalShellScreen.kt
- [ ] shell/Shell.java
- [ ] shell/ShellBinderRequestHandler.kt
- [ ] shell/ShellBookmarks.kt
- [ ] shell/ShellCommands.kt
- [ ] shell/ShellContinuity.kt
- [ ] shell/ShellHistory.kt
- [ ] shell/ShellHostCommands.kt
- [ ] shell/ShellOutput.kt
- [ ] shell/ShellSession.kt
- [ ] shell/ShellSuggestions.kt
- [ ] shell/ShellTutorialActivity.kt
- [ ] shell/TvShellTutorialScreen.kt
- [ ] shell/UnifiedTerminalScreen.kt

### shizuwall/ (4 files)
- [ ] shizuwall/ShizuWallManager.kt
- [ ] shizuwall/ShizuWallScreen.kt
- [ ] shizuwall/TrackerRegistry.kt
- [ ] shizuwall/TrackerScanner.kt

### start/ (14 files)
- [ ] start/AdbPortPersistence.kt
- [ ] start/AdbStartCoordinator.kt
- [ ] start/AdbStartRun.kt
- [ ] start/AdbStartStateMachine.kt
- [ ] start/AdbWithoutDeveloperOptions.kt
- [ ] start/ForcedWirelessDebugging.kt
- [ ] start/PhantomProcessKiller.kt
- [ ] start/StartActions.kt
- [ ] start/StartMethodFallback.kt
- [ ] start/StartPermissions.kt
- [ ] start/StartStatus.kt
- [ ] start/StartTransport.kt
- [ ] start/WirelessPortLog.kt
- [ ] start/WirelessPortRetry.kt

### starter/ (4 files)
- [ ] starter/Starter.kt
- [ ] starter/StarterActivity.kt
- [ ] starter/TvStarterScreen.kt
- [ ] starter/WearStarterScreen.kt

### stealth/ (2 files)
- [ ] stealth/StealthApkGenerator.kt
- [ ] stealth/StealthTutorialViewModel.kt

### system/ (1 files)
- [ ] system/SystemToolsScreen.kt

### telemetry/ (2 files)
- [ ] telemetry/OmniTelemetryComponents.kt
- [ ] telemetry/OmniTelemetryEngine.kt

### tether/ (2 files)
- [ ] tether/TetherManager.kt
- [ ] tether/TetherScreen.kt

### tile/ (20 files)
- [ ] tile/ActionTileUtils.kt
- [ ] tile/CaffeinateTileService.kt
- [ ] tile/CustomAppTileService.kt
- [ ] tile/EssentialsTiles.kt
- [ ] tile/ServiceTile.kt
- [ ] tile/SettingsAboutPhoneTileService.kt
- [ ] tile/SettingsCastTileService.kt
- [ ] tile/SettingsConnectedDevicesTileService.kt
- [ ] tile/SettingsDataUsageTileService.kt
- [ ] tile/SettingsDisplayTileService.kt
- [ ] tile/SettingsHomeAppTileService.kt
- [ ] tile/SettingsLanguagesTileService.kt
- [ ] tile/SettingsNotificationHistoryTileService.kt
- [ ] tile/SettingsPersonalDictionaryTileService.kt
- [ ] tile/SettingsPrivacyTileService.kt
- [ ] tile/SettingsSearchTileService.kt
- [ ] tile/SettingsSystemTiles.kt
- [ ] tile/SettingsTileUtils.kt
- [ ] tile/SettingsVpnTileService.kt
- [ ] tile/WirelessAdbTile.kt

### tuner/ (2 files)
- [ ] tuner/ImmersivePerApp.kt
- [ ] tuner/RotationPerApp.kt

### ui/ (1 files)
- [ ] ui/Detail.kt

### ui/component/ (24 files)
- [ ] ui/component/AppListParts.kt
- [ ] ui/component/CardOutline.kt
- [ ] ui/component/ChoiceRow.kt
- [ ] ui/component/CollapsingScrollHeader.kt
- [ ] ui/component/ContributorAvatars.kt
- [ ] ui/component/ContributorDetailsDialog.kt
- [ ] ui/component/Contributors.kt
- [ ] ui/component/ContributorWallCanvas.kt
- [ ] ui/component/ContributorWallGeometry.kt
- [ ] ui/component/ContributorWallMotion.kt
- [ ] ui/component/ExpressiveCard.kt
- [ ] ui/component/ExpressiveSwitch.kt
- [ ] ui/component/FeaturePlateIcon.kt
- [ ] ui/component/HtmlText.kt
- [ ] ui/component/IntentForm.kt
- [ ] ui/component/LabToolScaffold.kt
- [ ] ui/component/LiveDeviceInfoSection.kt
- [ ] ui/component/PillButtons.kt
- [ ] ui/component/ScrollToTopButton.kt
- [ ] ui/component/SegmentedList.kt
- [ ] ui/component/StatusIndicator.kt
- [ ] ui/component/TelevisionFocus.kt
- [ ] ui/component/TelevisionInput.kt
- [ ] ui/component/TelevisionRefresh.kt

### ui/components/actions/ (2 files)
- [ ] ui/components/actions/ExpressiveActions.kt
- [ ] ui/components/actions/OmniUnifiedActions.kt

### ui/components/communication/ (2 files)
- [ ] ui/components/communication/ExpressiveCommunication.kt
- [ ] ui/components/communication/OmniAlert.kt

### ui/components/containment/ (2 files)
- [ ] ui/components/containment/ExpressiveContainment.kt
- [ ] ui/components/containment/OmniUnifiedContainers.kt

### ui/components/core/ (1 files)
- [ ] ui/components/core/OmniComponentContracts.kt

### ui/components/feedback/ (1 files)
- [ ] ui/components/feedback/OmniFeedback.kt

### ui/components/navigation/ (1 files)
- [ ] ui/components/navigation/ExpressiveNavigation.kt

### ui/components/progress/ (1 files)
- [ ] ui/components/progress/OmniProgressExtras.kt

### ui/components/selection/ (2 files)
- [ ] ui/components/selection/ExpressiveSelection.kt
- [ ] ui/components/selection/OmniSelectionExtras.kt

### ui/components/textinput/ (2 files)
- [ ] ui/components/textinput/ExpressiveTextInput.kt
- [ ] ui/components/textinput/OmniDropdown.kt

### ui/compose/ (10 files)
- [ ] ui/compose/AdaptiveNavigation.kt
- [ ] ui/compose/AppSafetyCheckSection.kt
- [ ] ui/compose/BounceInteraction.kt
- [ ] ui/compose/BouncyOverscroll.kt
- [ ] ui/compose/GlassPillSurface.kt
- [ ] ui/compose/MotionBlur.kt
- [ ] ui/compose/ShizukuExpressive.kt
- [ ] ui/compose/SlidingPillControls.kt
- [ ] ui/compose/SlidingPillMotion.kt
- [ ] ui/compose/TvComponents.kt

### ui/gallery/ (1 files)
- [ ] ui/gallery/OmniComponentGalleryScreen.kt

### ui/screen/ (36 files)
- [ ] ui/screen/ActivitiesScreen.kt
- [ ] ui/screen/ApkAnalyzerScreen.kt
- [ ] ui/screen/AppAuditScreen.kt
- [ ] ui/screen/AppDetailScreen.kt
- [ ] ui/screen/AppOpsPerPermissionView.kt
- [ ] ui/screen/CatalogScreen.kt
- [ ] ui/screen/DeviceInfoScreen.kt
- [ ] ui/screen/DisplayScreen.kt
- [ ] ui/screen/FilesScreen.kt
- [ ] ui/screen/ForceDarkScreen.kt
- [ ] ui/screen/HiddenApiExplorerScreen.kt
- [ ] ui/screen/HidingScreen.kt
- [ ] ui/screen/InstallerScreen.kt
- [ ] ui/screen/IntentsScreen.kt
- [ ] ui/screen/LabsAiGuideDialog.kt
- [ ] ui/screen/LabsPluginHubDialog.kt
- [ ] ui/screen/LabsScreen.kt
- [ ] ui/screen/LabsSearch.kt
- [ ] ui/screen/LabsStoreScreen.kt
- [ ] ui/screen/LabsToggleScreen.kt
- [ ] ui/screen/LogScreen.kt
- [ ] ui/screen/ManageScreen.kt
- [ ] ui/screen/MultiDeviceShizukuScreen.kt
- [ ] ui/screen/OmniAiAssistantDialog.kt
- [ ] ui/screen/PermissionsScreen.kt
- [ ] ui/screen/PluginAntivirusDialog.kt
- [ ] ui/screen/PluginSafetyAuditDialog.kt
- [ ] ui/screen/PluginUploadDialog.kt
- [ ] ui/screen/PowerScreen.kt
- [ ] ui/screen/ShellHistorySheet.kt
- [ ] ui/screen/ShellLibrary.kt
- [ ] ui/screen/ShellScreen.kt
- [ ] ui/screen/StealthScreen.kt
- [ ] ui/screen/TerminalScreen.kt
- [ ] ui/screen/ThemeSettingsScreen.kt
- [ ] ui/screen/WifiPasswordsScreen.kt

### ui/theme/ (10 files)
- [ ] ui/theme/Color.kt
- [ ] ui/theme/Dimensions.kt
- [ ] ui/theme/LabsTheme.kt
- [ ] ui/theme/Motion.kt
- [ ] ui/theme/OmniTokens.kt
- [ ] ui/theme/Shape.kt
- [ ] ui/theme/Spacing.kt
- [ ] ui/theme/Theme.kt
- [ ] ui/theme/Tokens.kt
- [ ] ui/theme/Type.kt

### utils/ (45 files)
- [ ] utils/AiClient.kt
- [ ] utils/AiExplainUtil.kt
- [ ] utils/ApkSigner.kt
- [ ] utils/ApkUtils.kt
- [ ] utils/AppLocale.kt
- [ ] utils/BackupRestoreUtil.kt
- [ ] utils/BitmapUtils.kt
- [ ] utils/BootTimeline.kt
- [ ] utils/BugsinkReporter.kt
- [ ] utils/CommandSanitizer.kt
- [ ] utils/CrashReporter.kt
- [ ] utils/CustomTabsHelper.java
- [ ] utils/Diag.kt
- [ ] utils/DnsHostnameValidator.kt
- [ ] utils/EmptySharedPreferencesImpl.java
- [ ] utils/EnvironmentUtils.kt
- [ ] utils/FirebaseTelemetry.kt
- [ ] utils/Logger.java
- [ ] utils/LogRedactor.kt
- [ ] utils/LogShare.kt
- [ ] utils/MultiDeviceShizukuManager.kt
- [ ] utils/MultiLocaleEntity.java
- [ ] utils/NotificationChannels.kt
- [ ] utils/PackageNameValidator.kt
- [ ] utils/PackageReference.kt
- [ ] utils/PendingIntentCompatUtils.kt
- [ ] utils/PermissionOwnership.kt
- [ ] utils/PolledState.kt
- [ ] utils/SafeIntentUtils.kt
- [ ] utils/SafeProcessRunner.kt
- [ ] utils/SettingsHelper.kt
- [ ] utils/SettingsPage.kt
- [ ] utils/ShakeDetector.kt
- [ ] utils/SharedHttpClient.kt
- [ ] utils/ShellArguments.kt
- [ ] utils/ShizukuGuard.kt
- [ ] utils/ShizukuShell.kt
- [ ] utils/ShizukuStateMachine.kt
- [ ] utils/ShizukuSystemApis.kt
- [ ] utils/StubApk.kt
- [ ] utils/Token.kt
- [ ] utils/UpdateHelper.kt
- [ ] utils/UrlSecurity.kt
- [ ] utils/UserHandleCompat.java
- [ ] utils/UserInfoCompat.java

### wallpaper/data/ (4 files)
- [ ] wallpaper/data/WallpaperApiRegistry.kt
- [ ] wallpaper/data/WallpaperDatabase.kt
- [ ] wallpaper/data/WallpaperPreferences.kt
- [ ] wallpaper/data/WallpaperRepository.kt

### wallpaper/engine/ (3 files)
- [ ] wallpaper/engine/WallpaperApplyManager.kt
- [ ] wallpaper/engine/WallpaperDownloadManager.kt
- [ ] wallpaper/engine/WallpaperImageProcessor.kt

### wallpaper/model/ (1 files)
- [ ] wallpaper/model/WallpaperModels.kt

### wallpaper/ui/ (4 files)
- [ ] wallpaper/ui/WallpaperDetailScreen.kt
- [ ] wallpaper/ui/WallpaperEditorScreen.kt
- [ ] wallpaper/ui/WallpaperHubScreen.kt
- [ ] wallpaper/ui/WallpaperLabsScreen.kt

### wallpaper/viewmodel/ (1 files)
- [ ] wallpaper/viewmodel/WallpaperViewModel.kt

### wallpaper/worker/ (1 files)
- [ ] wallpaper/worker/WallpaperAutoWorker.kt

### worker/ (3 files)
- [ ] worker/AdbNetworkObserver.kt
- [ ] worker/AdbStartWorker.kt
- [ ] worker/WifiDebugReassert.kt

