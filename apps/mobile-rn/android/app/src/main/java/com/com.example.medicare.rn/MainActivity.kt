package com.example.medicare.rn

import android.content.Context
import android.content.res.Configuration
import com.facebook.react.ReactActivity
import com.facebook.react.ReactActivityDelegate
import com.facebook.react.defaults.DefaultNewArchitectureEntryPoint.fabricEnabled
import com.facebook.react.defaults.DefaultReactActivityDelegate
import java.util.Locale

class MainActivity : ReactActivity() {

  override fun attachBaseContext(newBase: Context) {
    val vietnamese = Locale.forLanguageTag("vi-VN")
    Locale.setDefault(vietnamese)
    val configuration = Configuration(newBase.resources.configuration)
    configuration.setLocale(vietnamese)
    super.attachBaseContext(newBase.createConfigurationContext(configuration))
  }

  /**
   * Returns the name of the main component registered from JavaScript. This is used to schedule
   * rendering of the component.
   */
  override fun getMainComponentName(): String = "MediCareRN"

  /**
   * Returns the instance of the [ReactActivityDelegate]. We use [DefaultReactActivityDelegate]
   * which allows you to enable New Architecture with a single boolean flags [fabricEnabled]
   */
  override fun createReactActivityDelegate(): ReactActivityDelegate =
      DefaultReactActivityDelegate(this, mainComponentName, fabricEnabled)
}
