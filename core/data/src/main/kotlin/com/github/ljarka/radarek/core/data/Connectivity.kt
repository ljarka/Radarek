package com.github.ljarka.radarek.core.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Whether the phone has internet now. */
interface Connectivity {
    val online: StateFlow<Boolean>
}

/** Android checks by itself whether a network really leads to the internet, and only such a network counts. */
@Singleton
class AndroidConnectivity @Inject constructor(@ApplicationContext context: Context) : Connectivity {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val state = MutableStateFlow(
        manager.activeNetwork?.let(manager::getNetworkCapabilities)?.leadsToInternet() ?: false,
    )
    override val online: StateFlow<Boolean> = state

    init {
        manager.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    state.value = networkCapabilities.leadsToInternet()
                }

                override fun onLost(network: Network) {
                    state.value = false
                }
            },
        )
    }

    private fun NetworkCapabilities.leadsToInternet() = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
