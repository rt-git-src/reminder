package com.github.rtgitsrc.reminder.platform.ios

import platform.Foundation.NSBundle

internal object IosStrings {
    fun get(key: String): String = NSBundle.mainBundle.localizedStringForKey(
        key = key,
        value = null,
        table = null,
    )
}
