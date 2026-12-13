package io.github.domenicogaudioso.mychat.p2p.tor

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import org.torproject.jni.TorService
import java.io.Closeable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

enum class TorState { STARTING, READY, ERROR }

internal object TorBootstrap {
    fun isReady(phase: String): Boolean = Regex("\\bPROGRESS=100\\b").containsMatchIn(phase)
}

class TorStatus internal constructor(
    val state: TorState,
    val socksPort: Int,
    internal val service: TorService,
    private val controller: TorController,
) : Closeable {
    fun bootstrapPhase(): String = service.torControlConnection.getInfo("status/bootstrap-phase")

    override fun close() = controller.close()
}

class TorController(private val context: Context) {
    private val appContext = context.applicationContext
    private var connection: ServiceConnection? = null
    private var status: TorStatus? = null

    @Synchronized
    fun start(): TorStatus {
        status?.let { return it }
        val connected = CountDownLatch(1)
        val serviceConnection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                val service = (binder as TorService.LocalBinder).service
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(90)
                while (System.nanoTime() < deadline) {
                    val ready = runCatching {
                        service.torControlConnection != null && TorService.socksPort > 0 &&
                            TorBootstrap.isReady(service.torControlConnection.getInfo("status/bootstrap-phase"))
                    }.getOrDefault(false)
                    if (ready) break
                    Thread.sleep(250)
                }
                check(service.torControlConnection != null) { "Tor control connection timeout" }
                check(TorService.socksPort > 0) { "Tor SOCKS port timeout" }
                check(TorBootstrap.isReady(service.torControlConnection.getInfo("status/bootstrap-phase"))) {
                    "Tor bootstrap timeout"
                }
                status = TorStatus(TorState.READY, TorService.socksPort, service, this@TorController)
                connected.countDown()
            }

            override fun onServiceDisconnected(name: ComponentName) {
                status = null
            }
        }
        connection = serviceConnection
        check(appContext.bindService(Intent(appContext, TorService::class.java), serviceConnection, Context.BIND_AUTO_CREATE)) {
            "Unable to bind embedded TorService"
        }
        check(connected.await(100, TimeUnit.SECONDS)) { "Embedded Tor startup timeout" }
        return status ?: error("Embedded Tor did not become ready")
    }

    @Synchronized
    fun close() {
        connection?.let {
            runCatching { appContext.unbindService(it) }
            appContext.stopService(Intent(appContext, TorService::class.java))
        }
        connection = null
        status = null
    }
}
