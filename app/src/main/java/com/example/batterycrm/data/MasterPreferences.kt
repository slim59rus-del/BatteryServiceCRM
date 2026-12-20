package com.example.batterycrm.data

import android.content.Context
import com.example.batterycrm.pdf.MasterProfile

object MasterPreferences {
    private const val PREFS_NAME = "master_profile_prefs"

    fun isConfigured(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean("is_configured", false)
    }

    fun getProfile(context: Context): MasterProfile {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return MasterProfile(
            serviceBrand = prefs.getString("serviceBrand", "") ?: "",
            address = prefs.getString("address", "") ?: "",
            legalStatus = prefs.getString("legalStatus", "") ?: "",
            fullName = prefs.getString("fullName", "") ?: "",
            shortName = prefs.getString("shortName", "") ?: "",
            phone = prefs.getString("phone", "") ?: ""
        )
    }

    fun saveProfile(context: Context, profile: MasterProfile) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("is_configured", true)
            .putString("serviceBrand", profile.serviceBrand.trim())
            .putString("address", profile.address.trim())
            .putString("legalStatus", profile.legalStatus.trim())
            .putString("fullName", profile.fullName.trim())
            .putString("shortName", profile.shortName.trim())
            .putString("phone", profile.phone.trim())
            .apply()
    }
}
