package com.nendo.argosy.data.moonlight

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.nendo.argosy.data.model.moonlight.MoonlightEndpoint
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * GameStream hosts announced on the local network, resolved one at a time.
 */
@Singleton
class MoonlightDiscovery @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val nsdManager: NsdManager? by lazy {
        context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    }

    fun endpoints(): Flow<MoonlightEndpoint> = services()
        .buffer(Channel.UNLIMITED)
        .mapNotNull { service -> withTimeoutOrNull(RESOLVE_TIMEOUT_MS) { resolve(service) } }

    private fun services(): Flow<NsdServiceInfo> = callbackFlow {
        val manager = nsdManager
        if (manager == null) {
            close()
            return@callbackFlow
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                trySend(serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Logger.warn(TAG, "Discovery did not start, code $errorCode")
                close()
            }
        }
        manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose {
            runCatching { manager.stopServiceDiscovery(listener) }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(service: NsdServiceInfo): MoonlightEndpoint? =
        suspendCancellableCoroutine { continuation ->
            val listener = object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    if (continuation.isActive) continuation.resume(null)
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val address = serviceInfo.host?.hostAddress?.substringBefore('%')
                    if (continuation.isActive) {
                        continuation.resume(address?.let { MoonlightEndpoint(it, serviceInfo.port) })
                    }
                }
            }
            nsdManager?.resolveService(service, listener) ?: continuation.resume(null)
        }

    private companion object {
        const val TAG = "MoonlightDiscovery"
        const val SERVICE_TYPE = "_nvstream._tcp"
        const val RESOLVE_TIMEOUT_MS = 5_000L
    }
}
