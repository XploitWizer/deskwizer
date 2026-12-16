package com.xploitwizer.deskwizer.helper;

import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Bundle;
import android.view.SurfaceControl;
import com.xploitwizer.deskwizer.helper.IScreenListener;
import com.xploitwizer.deskwizer.helper.IWindowListener;

/** Privileged control of the desktop. Only the Deskwizer app may call it. */
interface IHelper {
    /**
     * Lends the app the right to draw system windows. It is needed for the first window of the
     * process and for each trusted one, so the app calls trust(true), shows it, then trust(false).
     */
    void trust(boolean on);

    /**
     * Marks the window settings under the key "window" as trusted. Android otherwise refuses clicks
     * on an app while any window of another app, even an invisible part of it, lies above.
     */
    Bundle trusted(in Bundle window);

    oneway void setWindowListener(IWindowListener listener);

    /** Opens an app in a window, or brings its existing window forward. */
    oneway void launch(in ComponentName app, in Rect bounds);
    /** Opens a page of the phone's settings in a window. */
    oneway void openSettings(in Intent intent, in Rect bounds);
    oneway void setBounds(int windowId, in Rect bounds);
    oneway void focus(int windowId);
    oneway void close(int windowId);
    /** Takes the window off the screen but keeps the app open. focus() brings it back. */
    oneway void minimize(int windowId);
    /** A picture of what the window shows now, or null if Android has none. */
    @nullable HardwareBuffer picture(int windowId);

    /**
     * Shows a live copy of the desktop in a layer of the app's window, without encoding it. Both
     * return at once: a window that waits here could hold up all of Android.
     */
    oneway void startMirror(IBinder token, in SurfaceControl layer, int width, int height);
    oneway void endMirror(IBinder token);
    /** Shows the desktop on the phone's own screen. */
    oneway void showOnPhone();

    /** Mouse and keys from the phone's own screen. Buttons as in MotionEvent, positions on the desktop. */
    oneway void pointer(int buttons, int x, int y);
    /** In hundredths of a wheel notch. */
    oneway void scroll(int x, int y, int dx, int dy);
    oneway void key(boolean down, int keyCode, int metaState);
    /** Writes text in any language where the cursor is on the desktop. */
    oneway void type(String text);

    /** Switches the whole phone between light and dark, like its own quick setting. */
    oneway void setDark(boolean on);

    oneway void setScreenListener(IScreenListener listener);
    /** The user's answer to ScreenState.requestId. */
    oneway void decide(int requestId, boolean allow);
    /** Where sound plays while a screen is connected: there, or on the phone. */
    oneway void setSoundOnScreen(boolean on);

    /**
     * Lets the app start the desktop by itself from now on. Android opens its pairing service under
     * the given name and expects the given password; the app then pairs like a computer would.
     */
    void openPairing(String serviceName, String password);
    void closePairing();

    /** Ends the desktop and restores the phone. */
    oneway void stop();
}
