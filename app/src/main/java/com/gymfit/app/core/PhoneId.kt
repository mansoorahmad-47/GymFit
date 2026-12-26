package com.gymfit.app.core

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings

/**
 * Tells the user's own phones apart. It stays the same when GymFit is installed again, which a random id would not,
 * and is different for every app. It goes nowhere but into the user's own Google Drive.
 */
@SuppressLint("HardwareIds")
fun phoneId(context: Context): String =
    Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "phone"
