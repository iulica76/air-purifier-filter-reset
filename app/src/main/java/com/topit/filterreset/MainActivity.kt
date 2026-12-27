package com.topit.filterreset

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.topit.filterreset.ui.AppTheme
import com.topit.filterreset.ui.ResetScreen

class MainActivity : ComponentActivity() {

    private val viewModel: ResetViewModel by viewModels()
    private val nfcAdapter: NfcAdapter? by lazy { NfcAdapter.getDefaultAdapter(this) }

    /** NFC can be toggled from the quick settings panel while the app stays open. */
    private val nfcStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refreshNfc()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            AppTheme {
                ResetScreen(
                    state = state,
                    onButtonPressed = viewModel::onButtonPressed,
                    onOpenNfcSettings = { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(nfcStateReceiver, IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED))
        refreshNfc()
    }

    override fun onPause() {
        unregisterReceiver(nfcStateReceiver)
        nfcAdapter?.disableReaderMode(this)
        viewModel.onHidden()
        super.onPause()
    }

    private fun refreshNfc() {
        val adapter = nfcAdapter
        val status = when {
            adapter == null -> NfcStatus.MISSING
            adapter.isEnabled -> NfcStatus.READY
            else -> NfcStatus.OFF
        }
        viewModel.onNfcStatus(status)

        // Reader mode stays on while the app is visible, so other NFC apps don't pop up
        // over it. Nothing is written until the reset button is pressed.
        if (status == NfcStatus.READY) {
            adapter?.enableReaderMode(
                this,
                viewModel::onTagDiscovered,
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
                null,
            )
        }
    }
}
