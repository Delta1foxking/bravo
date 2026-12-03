package com.your.app.name // Replace with your actual package name

import android.content.Intent
import android.net.Uri
import android.provider.SearchManager
import com.facebook.react.bridge.*

class SystemCommandModule(reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext) {

    override fun getName() = "SystemCommandModule"

    @ReactMethod
    fun dialPhone(phoneNumber: String, promise: Promise) {
        try {
            val intent = Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse("tel:$phoneNumber")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            reactApplicationContext.startActivity(intent)
            promise.resolve("ok")
        } catch (e: Exception) { promise.reject("DIAL_FAIL", e) }
    }

    @ReactMethod
    fun sendSms(phoneNumber: String, message: String, promise: Promise) {
        try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:$phoneNumber")
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            reactApplicationContext.startActivity(intent)
            promise.resolve("ok")
        } catch (e: Exception) { promise.reject("SMS_FAIL", e) }
    }

    @ReactMethod
    fun openApp(packageName: String, promise: Promise) {
        try {
            val intent = reactApplicationContext.packageManager
                .getLaunchIntentForPackage(packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                reactApplicationContext.startActivity(intent)
                promise.resolve("ok")
            } else {
                promise.reject("APP_NOT_FOUND", "No launch intent")
            }
        } catch (e: Exception) { promise.reject("OPEN_FAIL", e) }
    }

    @ReactMethod
    fun webSearch(query: String, promise: Promise) {
        try {
            val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra(SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(reactApplicationContext.packageManager) != null) {
                reactApplicationContext.startActivity(intent)
            } else {
                val browser = Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}"))
                browser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                reactApplicationContext.startActivity(browser)
            }
            promise.resolve("ok")
        } catch (e: Exception) { promise.reject("SEARCH_FAIL", e) }
    }
}