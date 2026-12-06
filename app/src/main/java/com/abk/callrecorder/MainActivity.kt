package com.abk.callrecorder

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.app.role.RoleManager
import android.os.Bundle
import android.provider.CallLog
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF08060D)
private val Panel = Color(0xFF171020)
private val Purple = Color(0xFFB45CFF)
private val Muted = Color(0xFFAAA0B8)
private val Green = Color(0xFF39C987)
private val Red = Color(0xFFFF5478)
private val Blue = Color(0xFF53A9FF)

data class CallItem(val name: String, val number: String, val type: Int, val date: Long, val duration: Long)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(8, 6, 13)
        window.navigationBarColor = android.graphics.Color.rgb(8, 6, 13)
        setContent { ABKApp() }
    }
}

@Composable
private fun ABKApp() {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED)
    }
    var calls by remember { mutableStateOf(emptyList<CallItem>()) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    var showInfo by remember { mutableStateOf(false) }
    var showRecordings by remember { mutableStateOf(false) }
    var captureStatus by remember { mutableStateOf(ABKShizukuCapture.status) }
    var showDialPad by remember { mutableStateOf(false) }
    var dialNumber by remember { mutableStateOf("") }
    var isDefaultDialer by remember { mutableStateOf(Build.VERSION.SDK_INT >= 29 && context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER)) }

    fun loadCalls() {
        if (!hasPermission) return
        val result = mutableListOf<CallItem>()
        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
                null, null, CallLog.Calls.DATE + " DESC"
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val numberCol = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val typeCol = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateCol = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durationCol = cursor.getColumnIndex(CallLog.Calls.DURATION)
                while (cursor.moveToNext()) {
                    result.add(CallItem(
                        if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else "",
                        if (numberCol >= 0) cursor.getString(numberCol).orEmpty() else "",
                        if (typeCol >= 0) cursor.getInt(typeCol) else 0,
                        if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                        if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                    ))
                }
            }
        } catch (_: SecurityException) { }
        calls = result
    }

    val dialerRoleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { isDefaultDialer = Build.VERSION.SDK_INT >= 29 && context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER); loadCalls() }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) loadCalls()
    }
    LaunchedEffect(hasPermission) { if (hasPermission) loadCalls() }

    val filtered = calls.filter { item ->
        val matchesText = query.isBlank() || item.name.contains(query, true) || item.number.contains(query, true)
        val matchesType = when (filter) {
            1 -> item.type == CallLog.Calls.INCOMING_TYPE
            2 -> item.type == CallLog.Calls.OUTGOING_TYPE
            3 -> item.type == CallLog.Calls.MISSED_TYPE
            else -> true
        }
        matchesText && matchesType
    }
    val incoming = calls.count { it.type == CallLog.Calls.INCOMING_TYPE }
    val totalDuration = calls.sumOf { it.duration }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = Purple, onPrimary = Color.White,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Scaffold(containerColor = Bg) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("أبو الأكبر", fontSize = 29.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text("ABK CALL RECORDER", fontSize = 11.sp, letterSpacing = 2.sp, color = Purple, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { showDialPad = true }) {
                        Icon(Icons.Default.Call, contentDescription = "لوحة الاتصال", tint = Purple)
                    }
                    IconButton(onClick = { loadCalls(); showInfo = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "معلومات", tint = Muted)
                    }
                }
                if (!isDefaultDialer) {
                    Button(onClick = {
                        if (Build.VERSION.SDK_INT >= 29) {
                            val roleManager = context.getSystemService(RoleManager::class.java)
                            if (roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) dialerRoleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                        } else {
                            @Suppress("DEPRECATION")
                            dialerRoleLauncher.launch(Intent("android.telecom.action.CHANGE_DEFAULT_DIALER").putExtra("android.telecom.extra.CHANGE_DEFAULT_DIALER_PACKAGE_NAME", context.packageName))
                        }
                    }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
                        Text("تعيين أبو الأكبر تطبيق الاتصال الافتراضي")
                    }
                    Spacer(Modifier.height(10.dp))
                } else {
                    Text("أبو الأكبر هو تطبيق الاتصال الافتراضي", color = Green, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                }
                Column(Modifier.fillMaxWidth().background(Color(0xFF25111B), RoundedCornerShape(12.dp)).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(if (captureStatus.contains("جاهز")) Green else Red, CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text("محرك تسجيل المكالمات", color = Color(0xFFFFA0B2), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(captureStatus, color = Muted, fontSize = 11.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { ABKShizukuCapture.connect(context); captureStatus = ABKShizukuCapture.status }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("ربط Shizuku") }
                        OutlinedButton(onClick = { showRecordings = true }) { Text("التسجيلات") }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("كل المكالمات", calls.size.toString(), Icons.Default.Call, Modifier.weight(1f))
                    StatCard("الواردة", incoming.toString(), Icons.Default.CallReceived, Modifier.weight(1f))
                    StatCard("مدة الاتصال", formatDuration(totalDuration), Icons.Default.Mic, Modifier.weight(1f))
                }
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("ابحث بالاسم أو الرقم", color = Muted) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Purple) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Purple, unfocusedBorderColor = Color(0xFF382647),
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        cursorColor = Purple
                    )
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("الكل", "الواردة", "الصادرة", "الفائتة").forEachIndexed { index, label ->
                        FilterChip(
                            selected = filter == index,
                            onClick = { filter = index },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF572080),
                                selectedLabelColor = Color.White,
                                labelColor = Muted
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true, selected = filter == index,
                                borderColor = Color(0xFF382647), selectedBorderColor = Purple
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("سجل المكالمات", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { loadCalls() }) { Icon(Icons.Default.Refresh, contentDescription = "تحديث", tint = Purple) }
                }
                if (!hasPermission) {
                    Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Default.Call, contentDescription = null, tint = Purple, modifier = Modifier.size(52.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("اسمح بالوصول إلى سجل المكالمات", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("حتى نعرض مكالماتك على هذا الجهاز", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.READ_CALL_LOG) }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
                            Text("منح الإذن")
                        }
                    }
                } else if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (calls.isEmpty()) "لا توجد مكالمات لعرضها" else "ما لقينا نتائج مطابقة", color = Muted)
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filtered, key = { "${it.date}-${it.number}" }) { item -> CallCard(item) }
                    }
                }
            }
        }
        if (showDialPad) {
            AlertDialog(
                onDismissRequest = { showDialPad = false },
                title = { Text("لوحة الاتصال", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = dialNumber,
                            onValueChange = { dialNumber = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '*' || ch == '#' } },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = { Text("أدخل رقم الهاتف", color = Muted) },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Purple, unfocusedBorderColor = Color(0xFF493356), focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Purple)
                        )
                        val keys = listOf("1","2","3","4","5","6","7","8","9","*","0","#")
                        keys.chunked(3).forEach { rowKeys ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowKeys.forEach { key ->
                                    OutlinedButton(onClick = { dialNumber += key }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF493356))) {
                                        Text(key, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { if (dialNumber.isNotEmpty()) dialNumber = dialNumber.dropLast(1) }, modifier = Modifier.weight(1f)) { Text("مسح") }
                            Button(
                                onClick = {
                                    if (dialNumber.isNotBlank()) {
                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(dialNumber)))
                                        context.startActivity(intent)
                                        showDialPad = false
                                    }
                                },
                                modifier = Modifier.weight(2f),
                                colors = ButtonDefaults.buttonColors(containerColor = Green)
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("متابعة الاتصال")
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showDialPad = false }) { Text("إغلاق") } },
                containerColor = Panel,
                titleContentColor = Color.White,
                textContentColor = Color.White
            )
        }
        if (showRecordings) {
            val dir = java.io.File(context.getExternalFilesDir(null), "ABK/Recordings")
            val files = dir.listFiles()?.filter { it.isFile && it.extension.equals("wav", true) }?.sortedByDescending { it.lastModified() } ?: emptyList()
            AlertDialog(
                onDismissRequest = { showRecordings = false },
                title = { Text("تسجيلات المكالمات", color = Color.White) },
                text = {
                    if (files.isEmpty()) Text("لا توجد تسجيلات محفوظة بعد", color = Muted)
                    else LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(files, key = { it.absolutePath }) { file ->
                            Row(Modifier.fillMaxWidth().background(Color(0xFF251B30), RoundedCornerShape(12.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(file.name, color = Color.White, fontSize = 12.sp, maxLines = 1)
                                    Text(android.text.format.Formatter.formatShortFileSize(context, file.length()), color = Muted, fontSize = 10.sp)
                                }
                                TextButton(onClick = {
                                    val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".abk.files", file)
                                    context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/wav").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                }) { Text("تشغيل") }
                                TextButton(onClick = { file.delete(); showRecordings = false; showRecordings = true }) { Text("حذف", color = Red) }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showRecordings = false }) { Text("إغلاق") } },
                containerColor = Panel,
                titleContentColor = Color.White,
                textContentColor = Muted
            )
        }
        if (showInfo) {
            AlertDialog(
                onDismissRequest = { showInfo = false },
                title = { Text("حول التطبيق") },
                text = { Text("يعتمد تسجيل صوت المكالمة على خدمة Shizuku وصلاحيات التقاط صوت المكالمة المحمية في النظام. إذا رفض HyperOS هذه الصلاحيات فلن ينشئ التطبيق تسجيلاً وهمياً. اختبر وجود صوت الطرفين قبل الاعتماد على أي ملف.") },
                confirmButton = { TextButton(onClick = { showInfo = false }) { Text("حسناً") } },
                containerColor = Panel,
                titleContentColor = Color.White,
                textContentColor = Muted
            )
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Column(modifier.background(Panel, RoundedCornerShape(18.dp)).padding(vertical = 14.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = Purple, modifier = Modifier.size(21.dp))
        Spacer(Modifier.height(7.dp))
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 10.sp, color = Muted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CallCard(item: CallItem) {
    val (label, tint, icon) = when (item.type) {
        CallLog.Calls.INCOMING_TYPE -> Triple("واردة", Green, Icons.Default.CallReceived)
        CallLog.Calls.OUTGOING_TYPE -> Triple("صادرة", Blue, Icons.Default.CallMade)
        CallLog.Calls.MISSED_TYPE -> Triple("فائتة", Red, Icons.Default.CallMissed)
        else -> Triple("مكالمة", Muted, Icons.Default.Call)
    }
    val title = item.name.ifBlank { item.number.ifBlank { "رقم غير معروف" } }
    val date = SimpleDateFormat("yyyy/MM/dd  hh:mm a", Locale.getDefault()).format(Date(item.date))
    Row(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).background(Color(0xFF2A1938), CircleShape), contentAlignment = Alignment.Center) {
            Text(title.take(1).uppercase(), color = Purple, fontWeight = FontWeight.Bold, fontSize = 19.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
            Text(item.number, color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(label, color = tint, fontSize = 11.sp)
                Text("  •  $date", color = Muted, fontSize = 10.sp)
            }
        }
        Text(formatDuration(item.duration), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

private fun formatDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}
