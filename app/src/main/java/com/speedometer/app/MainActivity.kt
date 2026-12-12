package com.speedometer.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.speedometer.app.ui.SpeedoApp
import com.speedometer.app.ui.theme.SpeedoTheme
import com.speedometer.app.util.AppPermissions

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            SpeedoTheme {
                SpeedoApp(container = AppContainer.get(this))
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val container = AppContainer.get(this)
        if (AppPermissions.hasAnyLocation(this)) {
            container.startLive()
        }
    }

    override fun onStop() {
        super.onStop()
        AppContainer.get(this).stopLiveIfIdle()
    }
}
