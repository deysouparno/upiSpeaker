package com.example.upispeaker.core.txinterceptor.service

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/** True when the user granted notification access to the shared capture service. */
fun isNotificationListenerEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners"
    )
    val componentName = ComponentName(context, UpiNotificationService::class.java)
    return flat?.contains(componentName.flattenToString()) == true
}
