package com.pocketpal

import android.app.Application
import com.facebook.react.PackageList
import com.facebook.react.ReactApplication
import com.facebook.react.ReactHost
import com.facebook.react.ReactNativeApplicationEntryPoint.loadReactNative
import com.facebook.react.defaults.DefaultReactHost.getDefaultReactHost

class MainApplication : Application(), ReactApplication {

  override val reactHost: ReactHost by lazy {
    getDefaultReactHost(
      context = applicationContext,
      packageList =
        PackageList(this).packages.apply {
          // Packages that cannot be autolinked yet can be added manually here, for example:
          add(PocketPalPackage())
        },
    )
  }

  override fun onCreate() {
    super.onCreate()
    // Speech-bubble buttons (Done / Snooze / Dismiss) go to the reminder engine, which works without the JS runtime.
    OverlayHooks.onBubbleAction = { id, action ->
      Thread {
        if (id == "quick") {
          val st = NativeStore(applicationContext)
          if (action == "quick:water") st.pushEvent("water", "", st.settings().glassMl) // logged in the app the next time it opens
          if (action == "quick:break") st.pushEvent("break", "quick")
        } else ReminderEngine.handleAction(applicationContext, id, action)
      }.start()
    }
    loadReactNative(this)
  }
}
