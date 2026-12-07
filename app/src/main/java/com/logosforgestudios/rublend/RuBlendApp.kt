package com.logosforgestudios.rublend

import android.app.Application
import com.logosforgestudios.rublend.nativebridge.NativeMeshEngine

class RuBlendApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Trigger early JNI native library check (safe fallback if unavailable)
        NativeMeshEngine.isNativeLoaded
    }
}
