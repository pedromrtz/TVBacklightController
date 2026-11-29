package com.tv.backlight

import android.content.Context
import android.provider.Settings
import android.util.Log
import kotlin.math.roundToInt

/**
 * Changes the Android system brightness setting used by this TV's firmware.
 *
 * The upstream project used the vendor-specific global key `picture_backlight`.
 * This TV exposes brightness through Settings.System.screen_brightness instead.
 */
object BacklightController {

    var value = 0
        private set

    fun increase(context: Context): Boolean = apply(context, STEP_PERCENT)

    fun decrease(context: Context): Boolean = apply(context, -STEP_PERCENT)

    fun refresh(context: Context): Int? {
        return try {
            val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            val brightness = if (preferences.contains(DESIRED_BRIGHTNESS)) {
                preferences.getInt(DESIRED_BRIGHTNESS, DEFAULT_BRIGHTNESS)
            } else {
                // Seed the saved target once, before a streaming app can replace the system value.
                Settings.System.getInt(
                    context.contentResolver,
                    SCREEN_BRIGHTNESS
                ).coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS).also {
                    preferences.edit().putInt(DESIRED_BRIGHTNESS, it).apply()
                }
            }.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
            val percentage = if (preferences.contains(DESIRED_PERCENTAGE)) {
                preferences.getInt(DESIRED_PERCENTAGE, DEFAULT_PERCENTAGE)
            } else {
                nearestStepPercentage(brightness).also {
                    preferences.edit().putInt(DESIRED_PERCENTAGE, it).apply()
                }
            }.coerceIn(MIN_PERCENTAGE, MAX_PERCENTAGE)
            updateValue(percentage)
            percentage
        } catch (e: Exception) {
            Log.e(TAG, "Could not read screen brightness", e)
            null
        }
    }

    private fun apply(context: Context, delta: Int): Boolean {
        return try {
            val resolver = context.contentResolver
            val currentPercentage = refresh(context) ?: return false
            val newPercentage = (currentPercentage + delta)
                .coerceIn(MIN_PERCENTAGE, MAX_PERCENTAGE)
            val newBrightness = brightnessForPercentage(newPercentage)

            val success = Settings.System.putInt(resolver, SCREEN_BRIGHTNESS, newBrightness)
            if (!success) {
                Log.w(TAG, "Failed to set $SCREEN_BRIGHTNESS")
                return false
            }

            context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit()
                .putInt(DESIRED_BRIGHTNESS, newBrightness)
                .putInt(DESIRED_PERCENTAGE, newPercentage)
                .apply()
            updateValue(newPercentage)
            Log.d(TAG, "Set $SCREEN_BRIGHTNESS to: $newBrightness ($value%)")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not change screen brightness", e)
            false
        }
    }

    private fun updateValue(percentage: Int) {
        value = percentage
    }

    private fun nearestStepPercentage(brightness: Int): Int {
        val percentage = (brightness - MIN_BRIGHTNESS) * 100f /
            (MAX_BRIGHTNESS - MIN_BRIGHTNESS)
        return ((percentage / STEP_PERCENT).roundToInt() * STEP_PERCENT)
            .coerceIn(MIN_PERCENTAGE, MAX_PERCENTAGE)
    }

    private fun brightnessForPercentage(percentage: Int): Int =
        (MIN_BRIGHTNESS + (MAX_BRIGHTNESS - MIN_BRIGHTNESS) * percentage / 100f)
            .roundToInt()
            .coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)

    private const val TAG = "TVBACKLIGHT"
    private const val SCREEN_BRIGHTNESS = "screen_brightness"
    private const val PREFERENCES = "backlight_preferences"
    private const val DESIRED_BRIGHTNESS = "desired_brightness"
    private const val DESIRED_PERCENTAGE = "desired_percentage"
    private const val DEFAULT_BRIGHTNESS = 128
    private const val DEFAULT_PERCENTAGE = 50
    private const val MIN_BRIGHTNESS = 1
    private const val MAX_BRIGHTNESS = 255
    private const val MIN_PERCENTAGE = 0
    private const val MAX_PERCENTAGE = 100
    private const val STEP_PERCENT = 5
}
