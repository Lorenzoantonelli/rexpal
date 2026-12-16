package com.rexpal.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

data class TailscaleStatus(
    val appInstalled: Boolean,
    val vpnActive: Boolean,
)

object TailscaleDetector {
    const val TAILSCALE_PACKAGE = "com.tailscale.ipn"

    fun isTailscaleInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(TAILSCALE_PACKAGE, PackageManager.PackageInfoFlags.of(0))
        true
    }.recoverCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(TAILSCALE_PACKAGE, 0)
        true
    }.getOrDefault(false)

    fun isVpnActive(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        @Suppress("DEPRECATION")
        val networks = cm.allNetworks
        return networks.any { net ->
            cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
    }

    fun currentStatus(context: Context): TailscaleStatus = TailscaleStatus(
        appInstalled = isTailscaleInstalled(context),
        vpnActive = isVpnActive(context),
    )

    fun observeStatus(context: Context): Flow<TailscaleStatus> = callbackFlow {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        fun emitNow() {
            trySend(currentStatus(context))
        }
        emitNow()

        if (cm == null) {
            awaitClose { }
            return@callbackFlow
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = emitNow()
            override fun onLost(network: Network) = emitNow()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = emitNow()
        }
        // Split-tunnel Tailscale does not replace the default network, so watch TRANSPORT_VPN explicitly.
        val vpnRequest = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val vpnCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = emitNow()
            override fun onLost(network: Network) = emitNow()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = emitNow()
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
        runCatching { cm.registerNetworkCallback(vpnRequest, vpnCallback) }
        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
            runCatching { cm.unregisterNetworkCallback(vpnCallback) }
        }
    }.distinctUntilChanged()

    // Open sockets do not notice default-network switches (e.g. Wi-Fi to mobile).
    fun observeNetworkChanges(context: Context): Flow<Unit> = callbackFlow {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            awaitClose { }
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            private var current = cm.activeNetwork

            override fun onAvailable(network: Network) = update(network)
            override fun onLost(network: Network) = update(null)

            private fun update(network: Network?) {
                if (network == current) return
                current = network
                trySend(Unit)
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
        awaitClose { runCatching { cm.unregisterNetworkCallback(callback) } }
    }

    fun openTailscaleApp(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(TAILSCALE_PACKAGE)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
        } else {
            val market = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$TAILSCALE_PACKAGE"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(market) }
        }
    }
}
