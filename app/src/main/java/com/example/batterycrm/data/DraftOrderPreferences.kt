package com.example.batterycrm.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class OrderDraft(
    val folderId: Long = 0L,
    val clientName: String = "",
    val clientPhone: String = "",
    val deviceModel: String = "",
    val serialNumber: String = "",
    val stickerNumber: String = "",
    val equipment: String = "",
    val defectDescription: String = "",
    val voltage: String = "",
    val hasMoisture: Boolean = false,
    val wasOpened: Boolean = false,
    val isSwollen: Boolean = false,
    val extraSerials: List<Pair<String, String>> = emptyList()
) {
    fun isNotEmpty(): Boolean {
        return clientName.isNotBlank() ||
            clientPhone.isNotBlank() ||
            deviceModel.isNotBlank() ||
            serialNumber.isNotBlank() ||
            defectDescription.isNotBlank() ||
            extraSerials.any { it.first.isNotBlank() || it.second.isNotBlank() }
    }
}

object DraftOrderPreferences {
    private const val PREFS_NAME = "draft_order_prefs_39kwt"
    private const val KEY_DRAFT_JSON = "active_intake_draft"

    fun saveDraft(context: Context, draft: OrderDraft) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!draft.isNotEmpty()) {
            prefs.edit().remove(KEY_DRAFT_JSON).apply()
            return
        }
        val extraArray = JSONArray()
        draft.extraSerials.forEach { (label, sn) ->
            extraArray.put(JSONObject().apply {
                put("label", label)
                put("sn", sn)
            })
        }
        val json = JSONObject().apply {
            put("folderId", draft.folderId)
            put("clientName", draft.clientName)
            put("clientPhone", draft.clientPhone)
            put("deviceModel", draft.deviceModel)
            put("serialNumber", draft.serialNumber)
            put("stickerNumber", draft.stickerNumber)
            put("equipment", draft.equipment)
            put("defectDescription", draft.defectDescription)
            put("voltage", draft.voltage)
            put("hasMoisture", draft.hasMoisture)
            put("wasOpened", draft.wasOpened)
            put("isSwollen", draft.isSwollen)
            put("extraSerials", extraArray)
        }
        prefs.edit().putString(KEY_DRAFT_JSON, json.toString()).commit()
    }

    fun getDraft(context: Context): OrderDraft? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_DRAFT_JSON, null) ?: return null
        return try {
            val json = JSONObject(raw)
            val extras = mutableListOf<Pair<String, String>>()
            val arr = json.optJSONArray("extraSerials")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    extras.add(item.optString("label") to item.optString("sn"))
                }
            }
            val draft = OrderDraft(
                folderId = json.optLong("folderId", 0L),
                clientName = json.optString("clientName", ""),
                clientPhone = json.optString("clientPhone", ""),
                deviceModel = json.optString("deviceModel", ""),
                serialNumber = json.optString("serialNumber", ""),
                stickerNumber = json.optString("stickerNumber", ""),
                equipment = json.optString("equipment", ""),
                defectDescription = json.optString("defectDescription", ""),
                voltage = json.optString("voltage", ""),
                hasMoisture = json.optBoolean("hasMoisture", false),
                wasOpened = json.optBoolean("wasOpened", false),
                isSwollen = json.optBoolean("isSwollen", false),
                extraSerials = extras
            )
            if (draft.isNotEmpty()) draft else null
        } catch (e: Exception) {
            null
        }
    }

    fun clearDraft(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(KEY_DRAFT_JSON).commit()
    }
}
