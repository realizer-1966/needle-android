package com.insytics.needle

/**
 * Kotlin interface to the JNI bridge (needle_jni.cpp).
 *
 * The four functions mirror the C ABI of libneedle.a:
 *   needle_init / needle_complete / needle_reset / needle_load
 */
object NeedleEngine {

    init {
        // CMakeNamespaces sets the name below; it must match add_library() in
        // CMakeLists.txt (we call it "needlebridge").
        System.loadLibrary("needlebridge")
    }

    private external fun nativeInit(
        systemPrompt: String,
        toolsJson: String,
        toolIndexPath: String?
    ): Int

    private external fun nativeComplete(
        input: String,
        maxNewTokens: Int,
        outCapacity: Int
    ): String

    private external fun nativeReset()

    private external fun nativeLoad(cact: ByteArray): Int

    private external fun nativeVersion(): String

    val version: String get() = nativeVersion()

    /**
     * Initialize the engine with a tool schema (JSON array of tool objects).
     * Returns the engine rc (< 0 = failure).
     */
    fun init(systemPrompt: String = "", toolsJson: String, toolIndexPath: String? = null): Int =
        nativeInit(systemPrompt, toolsJson, toolIndexPath)

    /** One-turn completion; returns the JSON envelope string. */
    fun complete(input: String, maxNewTokens: Int = 256, outCapacity: Int = 65536): String =
        nativeComplete(input, maxNewTokens, outCapacity)

    /** Rewind the conversation but keep the tools loaded. */
    fun reset() = nativeReset()

    /** Load a tuned .cact weights blob. */
    fun load(cact: ByteArray): Int = nativeLoad(cact)
}
