package com.droid.dolphy

import androidx.core.content.FileProvider

/**
 * Dedicated FileProvider subclass for embedded :dolphy so manifest merge does not
 * collide with OmniShizuku's host androidx.core.content.FileProvider.
 */
class DolphyFileProvider : FileProvider()
