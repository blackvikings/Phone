
package org.fossify.phone.helpers

import android.content.Context
import android.provider.CallLog.Calls
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.fossify.phone.extensions.config
import org.fossify.phone.models.RecentCall

class SimulatedCallsHelper(private val context: Context) {

    private val gson = Gson()

    private val listType =
        object : TypeToken<MutableList<RecentCall>>() {}.type

    fun getSimulatedCalls(): List<RecentCall> {
        return try {
            gson.fromJson<MutableList<RecentCall>>(
                context.config.simulatedCallsJson,
                listType
            )
                ?.map {
                    it.copy(
                        isSimulated = true,
                        groupedCalls = null
                    )
                }
                .orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addSimulatedCall(
        phoneNumber: String,
        name: String,
        durationSeconds: Int,
        startTS: Long
    ) {
        val next = context.config.simulatedCallNextId
        context.config.simulatedCallNextId = next + 1

        val call = RecentCall(
            id = SIMULATED_CALL_ID_BASE + next,
            phoneNumber = phoneNumber,
            name = name.ifBlank { phoneNumber },
            photoUri = "",
            startTS = startTS,
            duration = durationSeconds.coerceAtLeast(0),
            type = Calls.OUTGOING_TYPE,
            simID = -1,
            simColor = 0,
            specificNumber = "",
            specificType = "",
            isUnknownNumber = false,
            isSimulated = true
        )

        val updated = getSimulatedCalls().toMutableList().apply {
            add(0, call)
        }

        context.config.simulatedCallsJson = gson.toJson(updated)
    }

    fun removeByIds(ids: List<Int>) {
        val simulatedIds = ids.filter { isSimulatedId(it) }

        if (simulatedIds.isEmpty()) return

        val updated = getSimulatedCalls().filterNot {
            it.id in simulatedIds
        }

        context.config.simulatedCallsJson = gson.toJson(updated)
    }

    fun isSimulatedId(id: Int): Boolean {
        return id <= SIMULATED_CALL_ID_BASE
    }
}
