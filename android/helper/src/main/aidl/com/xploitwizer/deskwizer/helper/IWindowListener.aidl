package com.xploitwizer.deskwizer.helper;

import com.xploitwizer.deskwizer.helper.DeskWindow;

oneway interface IWindowListener {
    /** Windows on the desktop, front to back. */
    void onWindowsChanged(in List<DeskWindow> windows);
}
