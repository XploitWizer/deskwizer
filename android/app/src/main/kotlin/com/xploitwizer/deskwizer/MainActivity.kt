package com.xploitwizer.deskwizer

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.xploitwizer.deskwizer.desktop.Wallpaper
import com.xploitwizer.deskwizer.phone.ApprovalSheet
import com.xploitwizer.deskwizer.phone.HomeScreen
import com.xploitwizer.deskwizer.phone.PhoneTheme
import com.xploitwizer.deskwizer.phone.StartScreen
import com.xploitwizer.deskwizer.remote.Remote
import com.xploitwizer.deskwizer.remote.TouchpadScreen
import com.xploitwizer.deskwizer.start.Starter
import com.xploitwizer.deskwizer.tv.Tvs

/** The app on the phone's own screen. */
class MainActivity : ComponentActivity() {
    private var resumes by mutableIntStateOf(0)
    private var touchpadOpen by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        Starter.onAppResumed()
        resumes++
    }

    /** Keys of a keyboard that is connected to the phone belong to the desktop while this is its touchpad. */
    @SuppressLint("RestrictedApi") // a false alarm: this is Activity's own public method
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val remote = ScreenConnection.remote?.takeIf { touchpadOpen && ScreenConnection.state != null }
        return remote?.key(event) == true || super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Wallpaper.recallScene(this)
        setContent {
            PhoneTheme {
                val state = ScreenConnection.state
                val remote = ScreenConnection.remote
                if (state == null || remote == null) {
                    // Wi-Fi and developer options can change while the app is in the background.
                    key(resumes) { StartScreen() }
                } else {
                    // The live picture rests while the touchpad covers it.
                    if (!touchpadOpen) HomeScreen(state, remote) { touchpadOpen = true }
                    ForTv(remote)
                    if (state.requestId != 0) ApprovalSheet(state)
                }
            }
        }
    }

    /** The touchpad opens by itself with a TV, because nothing else can control the desktop there. */
    @Composable
    private fun ForTv(remote: Remote) {
        val tvs = Tvs.connected
        var forTv by remember { mutableStateOf(false) }
        LaunchedEffect(tvs.keys) {
            if (tvs.isNotEmpty()) { touchpadOpen = true; forTv = true }
            else if (forTv) { touchpadOpen = false; forTv = false }
        }
        if (touchpadOpen) TouchpadScreen(remote, tvs.values.firstOrNull() ?: stringResource(R.string.touchpad)) { touchpadOpen = false }
    }
}
