package com.bahar.navigation

import android.app.Application
import com.bahar.navigation.maps.MapLibreNetworkConfig

class BaharApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        MapLibreNetworkConfig.ensureConfigured(this)
    }
}
