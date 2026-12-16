package com.xploitwizer.deskwizer.helper;

/** What the phone shows about connected screens. */
parcelable ScreenState {
    /** Where browsers on the network can connect, like 192.168.1.5:8787. Best one first. */
    List<String> addresses;
    /** The secret in the QR code. */
    String token;
    int connected;
    /** A screen is asking to connect if this is not 0. Both sides show the code. */
    int requestId;
    int code;
    /** Otherwise the phone plays sound itself. */
    boolean soundOnScreen;
}
