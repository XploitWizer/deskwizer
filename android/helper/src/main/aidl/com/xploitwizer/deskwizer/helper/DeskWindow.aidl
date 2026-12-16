package com.xploitwizer.deskwizer.helper;

import android.graphics.Rect;

/** An app window on the desktop. */
parcelable DeskWindow {
    int id;
    String packageName;
    Rect bounds;
    boolean focused;
    /** Kept open but out of sight. */
    boolean minimized;
    /** The app's own background colour, or 0 if it does not say. */
    int color;
}
