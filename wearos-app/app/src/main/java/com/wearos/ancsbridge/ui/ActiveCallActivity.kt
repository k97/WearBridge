package com.wearos.ancsbridge.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.wearos.ancsbridge.R
import com.wearos.ancsbridge.ancs.AncsService
import com.wearos.ancsbridge.ancs.NotificationActionReceiver
import com.wearos.ancsbridge.ble.AncsConstants
import com.wearos.ancsbridge.ui.theme.AncsBridgeTheme

/**
 * Small screen for a call that is in progress on the iPhone, opened from the ongoing
 * activity chip on the watch face. Its one job is to hang up.
 *
 * The audio stays on the iPhone, and ANCS offers nothing but the notification's negative
 * action ("End Call"), so there is no mute or speaker control to show.
 */
class ActiveCallActivity : ComponentActivity() {

    companion object {
        const val EXTRA_CALLER_NAME = "caller_name"
        const val EXTRA_NOTIFICATION_UID = "notification_uid"
        const val EXTRA_END_LABEL = "end_label"

        /** Sent by AncsService when the iPhone removes the active-call notification. */
        const val ACTION_ACTIVE_CALL_ENDED = "com.wearos.ancsbridge.ACTIVE_CALL_ENDED"
    }

    private val callEndedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val callerName = intent.getStringExtra(EXTRA_CALLER_NAME).orEmpty()
        val notificationUid = intent.getLongExtra(EXTRA_NOTIFICATION_UID, -1)
        val endLabel = intent.getStringExtra(EXTRA_END_LABEL) ?: "End Call"

        registerReceiver(
            callEndedReceiver,
            IntentFilter(ACTION_ACTIVE_CALL_ENDED),
            RECEIVER_NOT_EXPORTED
        )

        setContent {
            AncsBridgeTheme {
                ActiveCallScreen(
                    callerName = callerName,
                    endLabel = endLabel,
                    onEndCall = {
                        if (notificationUid != -1L) {
                            startService(
                                Intent(this, AncsService::class.java).apply {
                                    action = AncsService.ACTION_PERFORM_NOTIFICATION_ACTION
                                    putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_UID, notificationUid)
                                    putExtra(AncsService.EXTRA_ACTION_ID, AncsConstants.ACTION_NEGATIVE)
                                }
                            )
                        }
                        finish()
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(callEndedReceiver)
        } catch (_: IllegalArgumentException) { }
    }
}

@Composable
fun ActiveCallScreen(
    callerName: String,
    endLabel: String,
    onEndCall: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = callerName.ifBlank { "Call" },
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = "On iPhone",
            fontSize = 12.sp,
            color = Color(0xFF22C55E),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = onEndCall,
            modifier = Modifier.size(56.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_call_decline),
                contentDescription = endLabel,
                modifier = Modifier.size(26.dp),
                tint = Color.White
            )
        }
    }
}
