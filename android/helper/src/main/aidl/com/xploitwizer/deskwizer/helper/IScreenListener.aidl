package com.xploitwizer.deskwizer.helper;

import com.xploitwizer.deskwizer.helper.ScreenState;

oneway interface IScreenListener {
    void onScreensChanged(in ScreenState state);
}
