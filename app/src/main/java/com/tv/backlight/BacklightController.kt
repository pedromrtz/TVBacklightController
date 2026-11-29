package com.tv.backlight

import android.content.Context
import android.provider.Settings
import android.util.Log

/**
 * Changes the Android system brightness setting used by this TV's firmware.
 *
 * The upstream project used the vendor-specific global key `picture_backlight`.
 * This TV exposes brightness through Settings.System.screen_brightness instead.
 */
object BacklightController {

    var value = 0
        private set

    fun increase(context: Context): Boolean = apply(context, STEP)

    fun decrease(context: Context): Boolean = apply(context, -STEP)

    fun refresh(context: Context): Int? {
        return try {
            val brightness = Settings.System.getInt(
                context.contentResolver,
                SCREEN_BRIGHTNESS
            ).coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
            updateValue(brightness)
            brightness
        } catch (e: Exception) {
            Log.e(TAG, "Could not read screen brightness", e)
            null
        }
    }

    private fun apply(context: Context, delta: Int): Boolean {
        return try {
            val resolver = context.contentResolver
            val currentBrightness = refresh(context) ?: return false
            val newBrightness = (currentBrightness + delta)
                .coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)

            val success = Settings.System.putInt(resolver, SCREEN_BRIGHTNESS, newBrightness)
            if (!success) {
                Log.w(TAG, "Failed to set $SCREEN_BRIGHTNESS")
                return false
            }

            updateValue(newBrightness)
            Log.d(TAG, "Set $SCREEN_BRIGHTNESS to: $newBrightness ($value%)")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not change screen brightness", e)
            false
        }
    }

    private fun updateValue(brightness: Int) {
        value = ((brightness - MIN_BRIGHTNESS) * 100) /
            (MAX_BRIGHTNESS - MIN_BRIGHTNESS)
    }

    private const val TAG = "TVBACKLIGHT"
    private const val SCREEN_BRIGHTNESS = "screen_brightness"
    private const val MIN_BRIGHTNESS = 1
    private const val MAX_BRIGHTNESS = 255
    private const val STEP = 13
}
