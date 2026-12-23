
package org.fossify.phone.activities

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.telecom.TelecomManager
import android.widget.Toast
import org.fossify.commons.extensions.*
import org.fossify.commons.helpers.REQUEST_CODE_SET_DEFAULT_DIALER
import org.fossify.phone.R
import org.fossify.phone.extensions.config
import org.fossify.phone.extensions.getHandleToUse

class DialerActivity : SimpleActivity() {

    private var callNumber: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (intent.action == Intent.ACTION_CALL && intent.data != null) {
            callNumber = intent.data

            if (config.simulatedCallMode) {
                startSimulatedCall()
                return
            }

            if (!isDefaultDialer()) {
                launchSetDefaultDialerIntent()
            } else {
                initOutgoingCall()
            }
        } else {
            toast(R.string.unknown_error_occurred)
            finish()
        }
    }

    private fun startSimulatedCall() {
        val number = callNumber
            ?.schemeSpecificPart
            ?.let { Uri.decode(it) }
            .orEmpty()

        if (number.isBlank()) {
            toast(R.string.unknown_error_occurred)
            finish()
            return
        }

        // Start Frank Call in the existing activity task.
        SimulatedCallActivity.start(this, number)

        // Remove the intermediate DialerActivity.
        finish()
    }

    @SuppressLint("MissingPermission")
    private fun initOutgoingCall() {
        try {
            val number = callNumber
                ?.toString()
                ?.replace("tel:", "")
                .orEmpty()

            if (isNumberBlocked(number, getBlockedNumbers())) {
                toast(R.string.calling_blocked_number)
                finish()
                return
            }

            val uri = callNumber ?: run {
                finish()
                return
            }

            getHandleToUse(intent, uri.toString()) { handle ->
                if (handle != null) {
                    Bundle().apply {
                        putParcelable(
                            TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE,
                            handle
                        )

                        putBoolean(
                            TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE,
                            false
                        )

                        putBoolean(
                            TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE,
                            false
                        )

                        telecomManager.placeCall(uri, this)
                    }
                }

                finish()
            }
        } catch (e: Exception) {
            showErrorToast(e)
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        resultData: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, resultData)

        if (requestCode == REQUEST_CODE_SET_DEFAULT_DIALER) {
            if (!isDefaultDialer()) {
                try {
                    hideKeyboard()

                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                    ).apply {
                        data = Uri.parse("package:$packageName")
                        startActivity(this)
                    }

                    toast(
                        R.string.default_phone_app_prompt,
                        Toast.LENGTH_LONG
                    )
                } catch (_: Exception) {
                }

                finish()
            } else {
                initOutgoingCall()
            }
        }
    }
}
