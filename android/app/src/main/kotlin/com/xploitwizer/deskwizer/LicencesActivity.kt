package com.xploitwizer.deskwizer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.xploitwizer.deskwizer.desktop.Wallpaper
import com.xploitwizer.deskwizer.phone.LicencesScreen
import com.xploitwizer.deskwizer.phone.PhoneTheme

/** Our licence and those of the work by others inside the app. */
class LicencesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Wallpaper.recallScene(this)
        setContent { PhoneTheme { LicencesScreen() } }
    }
}
