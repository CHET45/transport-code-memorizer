package com.transit.saver.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.transit.saver.network.MobillyConfig

object AppLinks {
    /**
     * Opens the official Mobilly app, preferring a deep link straight to the RS e-ticket
     * screen. Falls back to a plain launch, then the Play Store page.
     */
    fun openMobilly(context: Context) {
        val pm = context.packageManager

        val deepLink = Intent(Intent.ACTION_VIEW, Uri.parse(MobillyConfig.RS_ETICKET_DEEPLINK))
            .setPackage(MobillyConfig.OFFICIAL_PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (deepLink.resolveActivity(pm) != null) {
            context.startActivity(deepLink)
            return
        }

        val launch = pm.getLaunchIntentForPackage(MobillyConfig.OFFICIAL_PACKAGE)
        if (launch != null) {
            context.startActivity(launch)
            return
        }

        val market = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=${MobillyConfig.OFFICIAL_PACKAGE}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(market)
        } catch (e: Exception) {
            Toast.makeText(context, "Mobilly не найден", Toast.LENGTH_SHORT).show()
        }
    }
}
