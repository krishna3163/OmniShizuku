package com.chaquo.python

import android.content.Context

/**
 * Compile-time compatibility shim for Chaquopy while OmniShizuku builds on AGP 9.5.3
 * (where Chaquopy 17.2.0 only documents AGP 9.0-9.4 support).
 * Replace this file with the official Chaquopy Gradle plugin once AGP 9.5+ is supported.
 */
class PyObject {
    fun callAttr(name: String, vararg args: Any?): PyObject? {
        throw UnsupportedOperationException(
            "Embedded Python runtime (Chaquopy) is disabled in this AGP 9.5.3 build."
        )
    }
}

class Python private constructor() {
    fun getModule(name: String): PyObject {
        throw UnsupportedOperationException(
            "Embedded Python runtime (Chaquopy) is disabled in this AGP 9.5.3 build (module=$name)."
        )
    }

    companion object {
        @JvmStatic
        fun isStarted(): Boolean = false

        @JvmStatic
        fun start(platform: Any) {
            // No-op until Chaquopy supports AGP 9.5.3; PythonPluginSession catches UnsupportedOperationException cleanly.
        }

        @JvmStatic
        fun getInstance(): Python = Python()
    }
}
