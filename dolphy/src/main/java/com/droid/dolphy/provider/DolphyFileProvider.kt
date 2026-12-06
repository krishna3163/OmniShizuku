package com.droid.dolphy.provider

import androidx.core.content.FileProvider

/**
 * A distinct FileProvider subclass so the merged app manifest can keep Dolphy's
 * `${applicationId}.provider` authority alongside OmniShizuku's own
 * `${applicationId}.fileprovider` without the manifest merger collapsing the two
 * into a single provider element (which would force conflicting attributes).
 */
class DolphyFileProvider : FileProvider()
