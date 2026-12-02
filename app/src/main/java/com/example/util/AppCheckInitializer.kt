package com.example.util

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val HARNESS_META_PREFS = "police_appcheck_harness_meta"
private const val KEY_HARNESS_TOKEN_ACTIVE = "harness_token_active"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
        val harnessMeta = context.getSharedPreferences(HARNESS_META_PREFS, Context.MODE_PRIVATE)

        if (BuildConfig.DEBUG && !debugToken.isNullOrEmpty()) {
            // AI Studio emulator / harness launched with registered debug token
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            // Synchronous commit() ensures the debug token is persisted before DebugAppCheckProviderFactory reads it.
            prefs.edit()
                .putString(DEBUG_SECRET_KEY, debugToken)
                .commit()
            harnessMeta.edit()
                .putBoolean(KEY_HARNESS_TOKEN_ACTIVE, true)
                .commit()
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "App Check debug secret configured from launch Intent.")
            return
        }

        val hasHarnessDebugToken = BuildConfig.DEBUG && harnessMeta.getBoolean(KEY_HARNESS_TOKEN_ACTIVE, false)
        if (hasHarnessDebugToken) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed from persisted harness token.")
            return
        }

        // On real devices (both Release and sideloaded Debug APKs without harness intent extras),
        // DebugAppCheckProviderFactory would mint an unregistered local UUID causing
        // "Firebase App Check token is invalid". Use the provisioned reCAPTCHA Enterprise key instead.
        val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
        val siteKey = if (resId != 0) context.getString(resId).trim() else ""

        if (siteKey.isNotBlank()) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            Log.d(TAG, "RecaptchaAppCheckProviderFactory installed for device attestation.")
        } else if (BuildConfig.DEBUG) {
            Log.w(TAG, "No recaptcha_site_key and no debug token extra; falling back to DebugAppCheckProviderFactory.")
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
        } else {
            Log.e(TAG, "recaptcha_site_key string resource missing or blank.")
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
