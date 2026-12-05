package com.github.rtgitsrc.reminder.platform

import org.koin.core.module.Module

/** One Koin module per platform; :composeApp starts Koin with it. */
expect fun platformModule(): Module
