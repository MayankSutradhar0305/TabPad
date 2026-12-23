package com.tabpad.midi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
fun WifiRtpDialog(
    initialHost: String,
    initialPort: Int,
    statusMessage: String,
    isConnected: Boolean,
    onConnect: (host: String, port: Int) -> Unit,
    onDisconnect: () -> Unit,
    onSwitchToUsb: () -> Unit,
    onDismiss: () -> Unit
) {
    var host by remember(initialHost) { mutableStateOf(initialHost) }
    var portStr by remember(initialPort) { mutableStateOf(initialPort.toString()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = TabPadColors.PanelDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, TabPadColors.BorderDark)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("WI-FI RTP-MIDI (APPLEMIDI / RTPMIDI)", color = TabPadColors.BlueAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(statusMessage, color = TabPadColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp)

                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Windows PC IP Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = portStr,
                    onValueChange = { portStr = it.filter { ch -> ch.isDigit() }.take(5) },
                    label = { Text("Control Port (default 5004)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    "Windows setup: Open Tobias Erichsen rtpMIDI, create a Session (port 5004), enable it in REAPER MIDI Devices, then connect here over same Wi-Fi.",
                    color = TabPadColors.TextMuted,
                    fontSize = 13.sp
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onSwitchToUsb) { Text("USE USB", color = TabPadColors.TextMuted) }
                    if (isConnected) {
                        TextButton(onClick = onDisconnect) { Text("DISCONNECT", color = TabPadColors.RedAccent) }
                    }
                    TextButton(onClick = {
                        val p = portStr.toIntOrNull()?.coerceIn(1024, 65534) ?: 5004
                        onConnect(host, p)
                    }) { Text("CONNECT", color = TabPadColors.GreenAccent, fontWeight = FontWeight.Bold) }
                    TextButton(onClick = onDismiss) { Text("CLOSE", color = TabPadColors.TextPrimary) }
                }
            }
        }
    }
}
