package com.souqelgomaa.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

fun Context.isOnline(): Boolean {
    val net = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    return net.getNetworkCapabilities(net.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
}

// بيتأكد كل ثانية إن فيه إنترنت شغال فعلاً
@Composable
fun rememberOnline(): State<Boolean> {
    val c = LocalContext.current.applicationContext
    return produceState(false) {
        val net = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        while (true) {
            value = net.getNetworkCapabilities(net.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            kotlinx.coroutines.delay(1000)
        }
    }
}
