
package org.fossify.phone.activities

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import androidx.activity.OnBackPressedCallback
import androidx.core.os.postDelayed
import org.fossify.commons.extensions.*
import org.fossify.commons.helpers.PERMISSION_WRITE_CALL_LOG
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.phone.R
import org.fossify.phone.databinding.ActivitySimulatedCallBinding
import org.fossify.phone.helpers.SimulatedCallsHelper
import org.fossify.phone.models.Events
import org.greenrobot.eventbus.EventBus

/**
 * Local simulated outgoing call.
 * Saves the call in local history and Android System CallLog.
 */
class SimulatedCallActivity : SimpleActivity() {

    companion object {
        private const val EXTRA_NUMBER = "simulated_number"
        private const val EXTRA_NAME = "simulated_name"
        private const val DIALING_DELAY_MS = 2000L

        fun start(
            context: Context,
            number: String,
            name: String = number
        ) {
            val callIntent = Intent(
                context,
                SimulatedCallActivity::class.java
            ).apply {
                putExtra(EXTRA_NUMBER, number)
                putExtra(EXTRA_NAME, name.ifBlank { number })
            }

            // Keep Activity callers in their existing task.
            if (context !is Activity) {
                callIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            context.startActivity(callIntent)
        }
    }

    private val binding by viewBinding(
        ActivitySimulatedCallBinding::inflate
    )

    private val handler = Handler(Looper.getMainLooper())

    private var callDuration = 0
    private var isConnected = false
    private var isEnded = false

    private var startTS = 0L
    private var connectedStartTS = 0L

    private lateinit var phoneNumber: String
    private lateinit var displayName: String

    private val durationTask = object : Runnable {
        override fun run() {
            if (isEnded || !isConnected) return

            val elapsedSeconds =
                (System.currentTimeMillis() - connectedStartTS) / 1000L

            callDuration = elapsedSeconds.toInt().coerceAtLeast(0)

            binding.simulatedStatus.text =
                callDuration.getFormattedDuration()

            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(binding.root)

        // Handle Android back button and back gesture.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    endSimulatedCall()
                }
            }
        )

        phoneNumber = intent.getStringExtra(EXTRA_NUMBER).orEmpty()

        displayName = intent.getStringExtra(EXTRA_NAME)
            .orEmpty()
            .ifBlank { phoneNumber }

        if (phoneNumber.isBlank()) {
            finish()
            return
        }

        setupEdgeToEdge(
            padTopSystem = listOf(binding.simulatedCallHolder),
            padBottomSystem = listOf(binding.simulatedCallHolder)
        )

        updateTextColors(binding.simulatedCallHolder)

        binding.simulatedName.text = displayName
        binding.simulatedNumber.text = phoneNumber

        binding.simulatedAvatar.background.applyColorFilter(
            getProperPrimaryColor()
        )

        binding.simulatedEndCall.background.applyColorFilter(
            getProperBackgroundColor()
        )

        binding.simulatedBadge.setTextColor(
            getProperTextColor()
        )

        binding.simulatedEndCall.setOnClickListener {
            endSimulatedCall()
        }

        startTS = System.currentTimeMillis()

        handler.postDelayed(DIALING_DELAY_MS) {
            if (isEnded) return@postDelayed

            isConnected = true
            connectedStartTS = System.currentTimeMillis()
            callDuration = 0

            binding.simulatedStatus.text =
                0.getFormattedDuration()

            handler.post(durationTask)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun endSimulatedCall() {
        if (isEnded) return

        isEnded = true
        handler.removeCallbacksAndMessages(null)

        val durationToSave = if (isConnected) {
            (
                (System.currentTimeMillis() - connectedStartTS) / 1000L
                ).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val callStart = if (isConnected) {
            connectedStartTS
        } else {
            startTS
        }

        callDuration = durationToSave

        // Save local Frank Call history.
        SimulatedCallsHelper(this).addSimulatedCall(
            phoneNumber = phoneNumber,
            name = displayName,
            durationSeconds = durationToSave,
            startTS = callStart
        )

        EventBus.getDefault().post(
            Events.RefreshCallLog
        )

        binding.simulatedStatus.text = if (durationToSave > 0) {
            "${durationToSave.getFormattedDuration()} (${getString(R.string.call_ended)})"
        } else {
            getString(R.string.call_ended)
        }

        // Save system log, then close this activity.
        saveToSystemCallLog(
            durationSeconds = durationToSave,
            timestamp = callStart
        ) {
            if (!isFinishing) {
                handler.postDelayed(800L) {
                    if (!isFinishing) {
                        finish()
                    }
                }
            }
        }
    }

    private fun saveToSystemCallLog(
        durationSeconds: Int,
        timestamp: Long,
        onComplete: () -> Unit
    ) {
        handlePermission(PERMISSION_WRITE_CALL_LOG) { granted ->

            if (!granted) {
                onComplete()
                return@handlePermission
            }

            ensureBackgroundThread {
                try {
                    val values = ContentValues().apply {
                        put(CallLog.Calls.NUMBER, phoneNumber)
                        put(CallLog.Calls.CACHED_NAME, displayName)
                        put(
                            CallLog.Calls.TYPE,
                            CallLog.Calls.OUTGOING_TYPE
                        )
                        put(CallLog.Calls.DATE, timestamp)
                        put(CallLog.Calls.DURATION, durationSeconds)
                        put(CallLog.Calls.NEW, 1)
                    }

                    contentResolver.insert(
                        CallLog.Calls.CONTENT_URI,
                        values
                    )
                } catch (e: SecurityException) {
                    e.printStackTrace()
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                handler.post {
                    onComplete()
                }
            }
        }
    }
}
