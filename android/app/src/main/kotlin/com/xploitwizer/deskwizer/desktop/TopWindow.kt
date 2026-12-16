package com.xploitwizer.deskwizer.desktop

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import com.xploitwizer.deskwizer.helper.IHelper

/** Opens windows that Android only accepts while the helper lends this app its right to do so. */
object TopWindow {
    /**
     * The place above all other windows, where Android draws its own mouse pointer.
     * LayoutParams.TYPE_POINTER, which is missing from the public list.
     */
    const val ABOVE_ALL = LayoutParams.FIRST_SYSTEM_WINDOW + 18
    private const val WINDOW = "window"

    fun add(manager: WindowManager, view: View, params: LayoutParams, helper: IHelper) {
        helper.trust(true)
        try {
            manager.addView(view, trusted(params, helper))
        } finally {
            helper.trust(false)
        }
    }

    /** See IHelper.trusted. */
    fun trusted(params: LayoutParams, helper: IHelper): LayoutParams {
        val answer = helper.trusted(Bundle().apply { putParcelable(WINDOW, params) })
        @Suppress("DEPRECATION")
        return answer.getParcelable(WINDOW)!!
    }
}
