package com.example.mocklocation

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings

/** Developer Mode aur "Mock location app" wali settings ko khud handle karta hai. */
object DevSetup {

    private const val WRITE_SECURE = "android.permission.WRITE_SECURE_SETTINGS"

    fun adbCommand(pkg: String) =
        "adb shell pm grant $pkg $WRITE_SECURE && " +
            "adb shell appops set $pkg android:mock_location allow"

    /** Developer options on hain? */
    fun isDevEnabled(ctx: Context): Boolean = try {
        Settings.Global.getInt(
            ctx.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0
        ) == 1
    } catch (e: Exception) { false }

    /** App ke paas Settings.Global likhne ki ijazat hai? */
    fun canWriteSecure(ctx: Context): Boolean =
        ctx.checkSelfPermission(WRITE_SECURE) == PackageManager.PERMISSION_GRANTED

    /** About phone me 7 dafa tap karne ke barabar: Developer options on/off. */
    fun setDev(ctx: Context, on: Boolean): Boolean = try {
        val cr = ctx.contentResolver
        Settings.Global.putInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, if (on) 1 else 0)
        if (!on) {
            // Developer options band to USB/Wireless debugging bhi band
            try { Settings.Global.putInt(cr, Settings.Global.ADB_ENABLED, 0) } catch (_: Exception) { }
            try { Settings.Global.putInt(cr, "adb_wifi_enabled", 0) } catch (_: Exception) { }
        }
        isDevEnabled(ctx) == on   // asal me change hua ya nahi, dobara check
    } catch (e: Exception) { false }

    /** Kya yeh app "Select mock location app" me chuni hui hai? */
    fun isMockApp(ctx: Context): Boolean = try {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow("android:mock_location", Process.myUid(), ctx.packageName)
        else
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow("android:mock_location", Process.myUid(), ctx.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) { false }

    /** Root ho to command chalata hai. Background thread me chalayein. */
    fun runRoot(cmd: String): Boolean = try {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
        p.waitFor() == 0
    } catch (e: Exception) { false }

    fun rootGrantAll(pkg: String) = runRoot(
        "pm grant $pkg $WRITE_SECURE; appops set $pkg android:mock_location allow"
    )

    fun rootMockApp(pkg: String, allow: Boolean) =
        runRoot("appops set $pkg android:mock_location ${if (allow) "allow" else "default"}")

    /** Seedha Developer options screen kholta hai (7 tap ki zaroorat nahi). */
    fun openDevOptions(ctx: Context) {
        val tries = listOf(
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            Intent(Settings.ACTION_DEVICE_INFO_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (i in tries) {
            try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return }
            catch (_: Exception) { }
        }
    }
}
