package com.abk.callrecorder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val number = intent.getStringExtra("number") ?: "مكالمة"
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF08060D), surface = Color(0xFF171020), primary = Color(0xFFB45CFF))) {
                var state by remember { mutableIntStateOf(ABKInCallService.activeCall?.state ?: -1) }
                Column(Modifier.fillMaxSize().background(Color(0xFF08060D)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size(104.dp).background(Color(0xFF2A1938), CircleShape), contentAlignment = Alignment.Center) {
                        Text("أ", color = Color(0xFFB45CFF), fontSize = 44.sp)
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(number, color = Color.White, fontSize = 25.sp)
                    Spacer(Modifier.height(10.dp))
                    Text(if (state == android.telecom.Call.STATE_RINGING) "مكالمة واردة" else "المكالمة جارية", color = Color(0xFFAAA0B8))
                    Spacer(Modifier.height(42.dp))
                    if (state == android.telecom.Call.STATE_RINGING) {
                        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                            Button(onClick = { ABKInCallService.reject(); finish() }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5478))) { Text("رفض") }
                            Button(onClick = { ABKInCallService.answer(); state = android.telecom.Call.STATE_ACTIVE }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF39C987))) { Text("رد") }
                        }
                    } else {
                        Button(onClick = { ABKInCallService.end(); finish() }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5478))) { Text("إنهاء المكالمة") }
                    }
                }
            }
        }
    }
}