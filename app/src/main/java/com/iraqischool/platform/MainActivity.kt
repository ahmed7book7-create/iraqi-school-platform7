package com.iraqischool.platform

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iraqischool.platform.ui.AppContainer
import com.iraqischool.platform.ui.IraqiSchoolAppNav
import com.iraqischool.platform.ui.MainViewModel
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme

class MainActivity : ComponentActivity() {
  private val appContainer: AppContainer by lazy { AppContainer(applicationContext) }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          val mainViewModel: MainViewModel = viewModel(factory = MainViewModel.Factory(appContainer))
          IraqiSchoolAppNav(viewModel = mainViewModel)
        }
      }
    }
  }
}
