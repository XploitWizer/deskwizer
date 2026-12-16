package com.xploitwizer.deskwizer.start

import java.io.IOException

/** The pairing code was mistyped or has expired. */
class WrongCodeException(message: String) : IOException(message)

/** Android does not know this app's key, or no longer does. */
class NotPairedException(message: String) : IOException(message)

/** Talks to the phone's own debugging service. Implemented in Rust (engine/starter). Blocks. */
internal object DebuggingClient {
    init {
        System.loadLibrary("deskwizer")
    }

    /** Makes Android trust the key in [keyFile], which is created if missing. */
    @JvmStatic external fun pair(keyFile: String, port: Int, code: String)

    /** Runs a shell command with USB debugging rights and returns its output. */
    @JvmStatic external fun run(keyFile: String, port: Int, command: String): String
}
