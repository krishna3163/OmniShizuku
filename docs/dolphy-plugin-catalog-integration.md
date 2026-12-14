# Dolphy plugin catalog integration

OmniShizuku's built-in Dolphy Hardware Lab reads the canonical catalog from:

https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/main/index.json

The response contract is dolphy-plugins-v1 with a count and plugins array. Each plugin entry supplies a stable ID, display name, version, author, localized description, package path, HTTPS package URL, optional source post and update timestamp.

The client must fetch index.json itself, not the GitHub repository root Contents listing. It validates the catalog format/count, rejects duplicate IDs, requires package paths under plugins/ ending in .dolphyplugin, and only accepts HTTPS raw.githubusercontent.com URLs scoped to the trusted repository. Unknown optional fields are ignored for forward compatibility.

The Plugins tab shows version, author, description and update time. Download saves the original .dolphyplugin package into app-private Dolphy plugin storage; it does not execute or silently enable the package. Users remain responsible for reviewing third-party plugin behavior and compatibility.

New entries published to the default branch become discoverable after Refresh or the next catalog load; no APK release is needed for catalog metadata updates.
