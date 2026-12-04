@file:Suppress("unused")

package splitties.systemservices

import android.app.DownloadManager
import android.app.NotificationManager
import android.app.UiModeManager
import android.content.ClipboardManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.telephony.TelephonyManager
import android.view.LayoutInflater
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import androidx.core.content.getSystemService
import splitties.init.appCtx

inline val audioManager: AudioManager
    get() = appCtx.getSystemService()!!

inline val clipboardManager: ClipboardManager
    get() = appCtx.getSystemService()!!

inline val connectivityManager: ConnectivityManager
    get() = appCtx.getSystemService()!!

inline val displayManager: DisplayManager
    get() = appCtx.getSystemService()!!

inline val downloadManager: DownloadManager
    get() = appCtx.getSystemService()!!

inline val inputMethodManager: InputMethodManager
    get() = appCtx.getSystemService()!!

inline val layoutInflater: LayoutInflater
    get() = appCtx.getSystemService()!!

inline val Context.layoutInflater: LayoutInflater
    get() = getSystemService()!!

inline val notificationManager: NotificationManager
    get() = appCtx.getSystemService()!!

inline val powerManager: PowerManager
    get() = appCtx.getSystemService()!!

inline val telephonyManager: TelephonyManager
    get() = appCtx.getSystemService()!!

inline val uiModeManager: UiModeManager
    get() = appCtx.getSystemService()!!

inline val wifiManager: WifiManager
    get() = appCtx.getSystemService()!!

inline val windowManager: WindowManager
    get() = appCtx.getSystemService()!!

inline val Context.windowManager: WindowManager
    get() = getSystemService()!!
