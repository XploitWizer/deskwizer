package com.xploitwizer.deskwizer

import android.os.DeadObjectException
import android.os.IBinder
import android.os.Parcel
import com.xploitwizer.deskwizer.helper.IHelper

/**
 * The way to the helper. When the helper ends, the desktop closes itself a moment later, some phones
 * take seconds for that. Until then a moving finger or a click must not crash the app: calls that
 * come too late do nothing and answer null.
 */
class HelperLink private constructor(private val helper: IBinder) : IBinder by helper {
    override fun transact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean =
        try {
            helper.transact(code, data, reply, flags)
        } catch (_: DeadObjectException) {
            false
        }

    companion object {
        fun to(helper: IBinder): IHelper = IHelper.Stub.asInterface(HelperLink(helper))
    }
}
