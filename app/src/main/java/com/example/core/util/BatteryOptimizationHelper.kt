// app/src/main/java/com/example/core/util/BatteryOptimizationHelper.kt
package com.example.core.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

data class OemBatteryGuide(
    val title: String,
    val steps: String,
)

object BatteryOptimizationHelper {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    @SuppressLint("BatteryLife")
    fun buildRequestExemptionIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }

    fun buildBatterySettingsFallbackIntent(): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    fun detectedManufacturerLabel(): String = Build.MANUFACTURER.orEmpty().lowercase()

    fun getGuides(): List<OemBatteryGuide> = listOf(
        OemBatteryGuide(
            title = "سامسونگ (Samsung / One UI)",
            steps = "تنظیمات ← برنامه‌ها ← هم‌آوا ← باتری ← گزینه «نامحدود» (Unrestricted) را انتخاب کنید. همچنین در بخش Device Care، هم‌آوا را از لیست Sleeping Apps خارج کنید.",
        ),
        OemBatteryGuide(
            title = "شیائومی / ردمی / پوکو (MIUI / HyperOS)",
            steps = "تنظیمات ← برنامه‌ها ← مدیریت برنامه‌ها ← هم‌آوا ← «شروع خودکار» (Autostart) را فعال کنید و در بخش «صرفه‌جویی باتری» گزینه «بدون محدودیت» (No restrictions) را انتخاب نمایید.",
        ),
        OemBatteryGuide(
            title = "هواوی / آنر (EMUI / MagicOS)",
            steps = "تنظیمات ← باتری ← راه‌اندازی برنامه (App Launch) ← هم‌آوا را پیدا کنید، «مدیریت خودکار» را خاموش کرده و هر سه گزینه شروع خودکار، شروع ثانویه و اجرا در پس‌زمینه را روشن کنید.",
        ),
        OemBatteryGuide(
            title = "وان‌پلاس / اوپو / ریلمی (ColorOS / OxygenOS)",
            steps = "تنظیمات ← برنامه‌ها ← هم‌آوا ← مصرف باتری ← «اجازه فعالیت در پس‌زمینه» و «اجازه راه‌اندازی خودکار» را فعال کنید.",
        ),
        OemBatteryGuide(
            title = "سایر گوشی‌ها (اندروید خام / پیکسل)",
            steps = "تنظیمات ← برنامه‌ها ← هم‌آوا ← باتری برنامه ← گزینه «نامحدود» (Unrestricted) را انتخاب کنید تا اتصال WebSocket در پس‌زمینه قطع نشود.",
        ),
    )
}
