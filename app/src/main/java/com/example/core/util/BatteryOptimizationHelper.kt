// app/src/main/java/com/example/core/util/BatteryOptimizationHelper.kt
package com.example.core.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.example.core.data.prefs.AppLanguage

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

    fun getGuides(language: AppLanguage = AppLanguage.EN): List<OemBatteryGuide> =
        if (language == AppLanguage.FA) {
            listOf(
                OemBatteryGuide(
                    title = "سامسونگ (Samsung / One UI)",
                    steps = "تنظیمات ← برنامه‌ها ← xMessenger ← باتری ← گزینه «نامحدود» (Unrestricted) را انتخاب کنید و در بخش Device Care آن را از لیست Sleeping Apps خارج کنید.",
                ),
                OemBatteryGuide(
                    title = "شیائومی / ردمی / پوکو (MIUI / HyperOS)",
                    steps = "تنظیمات ← برنامه‌ها ← مدیریت برنامه‌ها ← xMessenger ← «شروع خودکار» (Autostart) را فعال کنید و صرفه‌جویی باتری را روی «بدون محدودیت» بگذارید.",
                ),
                OemBatteryGuide(
                    title = "هواوی / آنر (EMUI / MagicOS)",
                    steps = "تنظیمات ← باتری ← راه‌اندازی برنامه (App Launch) ← xMessenger ← مدیریت خودکار را خاموش کرده و تمام گزینه‌های پس‌زمینه را روشن کنید.",
                ),
                OemBatteryGuide(
                    title = "وان‌پلاس / اوپو / ریلمی (ColorOS / OxygenOS)",
                    steps = "تنظیمات ← برنامه‌ها ← xMessenger ← مصرف باتری ← «فعالیت در پس‌زمینه» و «راه‌اندازی خودکار» را فعال کنید.",
                ),
                OemBatteryGuide(
                    title = "سایر گوشی‌ها (اندروید خام / پیکسل)",
                    steps = "تنظیمات ← برنامه‌ها ← xMessenger ← باتری برنامه ← گزینه «نامحدود» (Unrestricted) را انتخاب کنید.",
                ),
            )
        } else {
            listOf(
                OemBatteryGuide(
                    title = "Samsung (One UI)",
                    steps = "Settings → Apps → xMessenger → Battery → select Unrestricted. Also remove xMessenger from Sleeping Apps in Device Care.",
                ),
                OemBatteryGuide(
                    title = "Xiaomi / Redmi / POCO (MIUI / HyperOS)",
                    steps = "Settings → Apps → Manage apps → xMessenger → enable Autostart and set Battery saver to No restrictions.",
                ),
                OemBatteryGuide(
                    title = "Huawei / Honor (EMUI / MagicOS)",
                    steps = "Settings → Battery → App launch → xMessenger → turn off Manage automatically and enable all three background options.",
                ),
                OemBatteryGuide(
                    title = "OnePlus / OPPO / Realme (ColorOS / OxygenOS)",
                    steps = "Settings → Apps → xMessenger → Battery usage → enable Allow background activity and Allow auto-launch.",
                ),
                OemBatteryGuide(
                    title = "Pixel / Stock Android",
                    steps = "Settings → Apps → xMessenger → App battery usage → select Unrestricted.",
                ),
            )
        }
}
