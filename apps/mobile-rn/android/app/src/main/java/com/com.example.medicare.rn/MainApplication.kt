package com.example.medicare.rn

import android.app.Application
import android.graphics.Typeface
import com.facebook.react.PackageList
import com.facebook.react.ReactApplication
import com.facebook.react.ReactHost
import com.facebook.react.ReactNativeApplicationEntryPoint.loadReactNative
import com.facebook.react.common.assets.ReactFontManager
import com.facebook.react.defaults.DefaultReactHost.getDefaultReactHost

class MainApplication : Application(), ReactApplication {

  override val reactHost: ReactHost by lazy {
    getDefaultReactHost(
      context = applicationContext,
      packageList =
        PackageList(this).packages.apply {
          // Packages that cannot be autolinked yet can be added manually here, for example:
          add(MedicareOcrPackage())
          add(MedicareReminderPackage())
        },
    )
  }

  override fun onCreate() {
    super.onCreate()
    // For weight 700 React Native looks for "<family>_bold.ttf" and, without it, quietly
    // falls back to the system font. Give it the file the app already ships.
    ReactFontManager.getInstance().setTypeface(
      "BeVietnamPro-Bold",
      Typeface.BOLD,
      Typeface.createFromAsset(assets, "fonts/BeVietnamPro-Bold.ttf"),
    )
    loadReactNative(this)
  }
}
