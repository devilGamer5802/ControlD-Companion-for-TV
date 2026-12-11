package com.hatcorp.controldqs.engine

import android.util.Log
import com.hatcorp.controldqs.BuildConfig
import ctrld_library.AppCallback
import ctrld_library.Controller
import ctrld_library.Ctrld_library
import java.io.File

/**
 * Thin Kotlin wrapper around ctrld's gomobile API (app/libs/ctrld.aar).
 *
 * ctrld runs a local DNS proxy on [LISTEN_HOST]:[LISTEN_PORT] that forwards every query to Control D
 * over DoH or DoH3. `Controller.start` blocks until `stop` is called, so it runs on its own thread.
 *
 * The VPN service (chapter 04) sends the TV's DNS packets to this proxy.
 */
class CtrldEngine(
    private val homeDir: File,
    private val identity: DeviceIdentity,
    private val onExit: (reason: String) -> Unit = {},
) {
    data class Config(
        val resolverId: String,
        val clientName: String?,
        val protocol: UpstreamProtocol,
    )

    enum class StopResult { Stopped, PinRequired, NotRunning }

    private var controller: Controller? = null
    private var thread: Thread? = null

    val isRunning: Boolean
        @Synchronized get() = controller?.isRunning == true

    @Synchronized
    fun start(config: Config) {
        check(controller == null) { "ctrld is already running" }
        homeDir.mkdirs()
        // ctrld's mobile entry point (RunMobile) doesn't load its built-in defaults. With no config
        // file it writes an empty default one and panics with "missing listener config". An existing,
        // empty config.toml makes it take everything (listener + upstreams) from the Control D API for
        // the given Resolver ID, and a fresh empty file on every start drops stale settings.
        File(homeDir, CONFIG_FILE).writeText("")
        val callback = object : AppCallback {
            override fun hostname(): String = identity.hostname()
            override fun lanIp(): String = identity.lanIp()
            override fun macAddress(): String = identity.macAddress()
            override fun exit(error: String) {
                Log.w(TAG, "ctrld exited: $error")
                onExit(error)
            }
        }
        val newController = Ctrld_library.newController(callback)
        controller = newController
        thread = Thread({
            Log.i(TAG, "starting ctrld ${BuildConfig.CTRLD_VERSION} (${config.protocol.ctrldValue})")
            runCatching {
                newController.start(
                    config.resolverId,
                    /* provisionID = */ "",
                    /* customHostname = */ config.clientName.orEmpty(),
                    /* homeDir = */ homeDir.absolutePath,
                    /* upstreamProto = */ config.protocol.ctrldValue,
                    /* logLevel = */ if (BuildConfig.DEBUG) 1L else 0L,
                    /* logPath = */ File(homeDir, LOG_FILE).absolutePath,
                )
            }.onFailure { Log.e(TAG, "ctrld crashed", it) }
            Log.i(TAG, "ctrld stopped")
        }, "ctrld").apply { isDaemon = true; start() }
    }

    /**
     * Stops ctrld. If the Control D device has a deactivation PIN, pass it; a wrong or
     * missing PIN returns [StopResult.PinRequired] and ctrld keeps running.
     */
    @Synchronized
    fun stop(pin: Long = 0L): StopResult {
        val current = controller ?: return StopResult.NotRunning
        val code = current.stop(/* restart = */ false, pin)
        if (code != 0L) return StopResult.PinRequired
        controller = null
        thread?.join(STOP_TIMEOUT_MS)
        thread = null
        return StopResult.Stopped
    }

    /** Stops ctrld without checking the PIN; only for restarts after a network change. */
    @Synchronized
    fun stopForRestart() {
        controller?.stop(/* restart = */ true, 0L)
        controller = null
        thread?.join(STOP_TIMEOUT_MS)
        thread = null
    }

    companion object {
        private const val TAG = "CtrldEngine"
        private const val STOP_TIMEOUT_MS = 5_000L
        const val LOG_FILE = "ctrld.log"
        private const val CONFIG_FILE = "config.toml"

        /** Where ctrld listens on Android (patched from 0.0.0.0 to loopback, see ctrld-mobile/patches). */
        const val LISTEN_HOST = "127.0.0.1"
        const val LISTEN_PORT = 5354

        /** True if the native library for this device's ABI loads. */
        fun isAvailable(): Boolean = runCatching { Ctrld_library.touch() }.isSuccess
    }
}
