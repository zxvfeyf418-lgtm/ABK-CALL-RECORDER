package com.abk.callrecorder

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.telecom.TelecomManager
import android.widget.Toast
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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF09070F)
private val Panel = Color(0xFF171321)
private val Panel2 = Color(0xFF211A2D)
private val Purple = Color(0xFFB66BFF)
private val Muted = Color(0xFFAAA1B8)
private val Green = Color(0xFF45D6A0)
private val Red = Color(0xFFFF607D)
private val Blue = Color(0xFF63B4FF)

data class CallItem(val name: String, val number: String, val type: Int, val date: Long, val duration: Long)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(9, 7, 15)
        window.navigationBarColor = android.graphics.Color.rgb(9, 7, 15)
        setContent { ABKApp() }
    }
}

@Composable
private fun ABKApp() {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var hasPermission by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) }
    var calls by remember { mutableStateOf(emptyList<CallItem>()) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    var captureStatus by remember { mutableStateOf(ABKShizukuCapture.status) }
    var showDialPad by remember { mutableStateOf(false) }
    var dialNumber by remember { mutableStateOf("") }
    var recordingsRefresh by remember { mutableIntStateOf(0) }
    var isDefaultDialer by remember { mutableStateOf(false) }
    var isCallScreening by remember { mutableStateOf(false) }

    fun refreshRole() {
        isDefaultDialer = if (Build.VERSION.SDK_INT >= 29) {
            context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        } else false
        isCallScreening = if (Build.VERSION.SDK_INT >= 29) context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true else false
    }
    fun loadCalls() {
        refreshRole()
        if (!hasPermission) return
        val result = mutableListOf<CallItem>()
        runCatching {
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
                while (cursor.moveToNext()) result.add(CallItem(
                    if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else "",
                    if (numberCol >= 0) cursor.getString(numberCol).orEmpty() else "",
                    if (typeCol >= 0) cursor.getInt(typeCol) else 0,
                    if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                    if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                ))
            }
        }
        calls = result
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refreshRole()
        val message = when {
            isDefaultDialer -> "تم تعيين أبو الأكبر تطبيق الاتصال الافتراضي"
            isCallScreening -> "تم تعيين أبو الأكبر لتعريف المتصل"
            else -> "لم يتم تغيير الدور المطلوب من إعدادات النظام"
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) loadCalls() else Toast.makeText(context, "يلزم السماح لعرض سجل المكالمات", Toast.LENGTH_SHORT).show()
    }
    val callPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && dialNumber.isNotBlank()) {
            try {
                context.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", dialNumber, null), Bundle())
            } catch (_: Exception) {
                Toast.makeText(context, "تعذر بدء المكالمة. تحقق من الشريحة وصلاحيات الهاتف", Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(context, "لم يتم منح إذن إجراء المكالمات", Toast.LENGTH_LONG).show()
        }
    }

    fun requestCallScreening() {
        if (Build.VERSION.SDK_INT < 29) {
            Toast.makeText(context, "تعريف المتصل يحتاج Android 10 أو أحدث", Toast.LENGTH_LONG).show()
            return
        }
        try {
            val manager = context.getSystemService(RoleManager::class.java)
            if (manager == null || !manager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                Toast.makeText(context, "الجهاز لا يتيح دور تعريف المتصل", Toast.LENGTH_LONG).show()
            } else if (manager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
                Toast.makeText(context, "أبو الأكبر هو تطبيق تعريف المتصل حالياً", Toast.LENGTH_SHORT).show()
            } else {
                roleLauncher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
            }
        } catch (_: Exception) {
            Toast.makeText(context, "تعذر فتح إعداد تعريف المتصل", Toast.LENGTH_LONG).show()
        }
    }

    fun placeCallFromApp() {
        if (dialNumber.isBlank()) {
            Toast.makeText(context, "أدخل رقم الهاتف أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        if (!isDefaultDialer) {
            Toast.makeText(context, "عيّن أبو الأكبر تطبيق الاتصال الافتراضي أولاً", Toast.LENGTH_LONG).show()
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
            return
        }
        try {
            context.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", dialNumber, null), Bundle())
        } catch (_: Exception) {
            Toast.makeText(context, "تعذر بدء المكالمة. تحقق من الشريحة وصلاحيات الهاتف", Toast.LENGTH_LONG).show()
        }
    }

    fun requestDefaultDialer() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val manager = context.getSystemService(RoleManager::class.java)
                if (manager == null || !manager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                    Toast.makeText(context, "هذا الجهاز لا يتيح تغيير تطبيق الاتصال من هنا", Toast.LENGTH_LONG).show()
                } else if (manager.isRoleHeld(RoleManager.ROLE_DIALER)) {
                    Toast.makeText(context, "أبو الأكبر هو تطبيق الاتصال الافتراضي حالياً", Toast.LENGTH_SHORT).show()
                } else {
                    roleLauncher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                }
            } else {
                @Suppress("DEPRECATION")
                val intent = Intent("android.telecom.action.CHANGE_DEFAULT_DIALER")
                    .putExtra("android.telecom.extra.CHANGE_DEFAULT_DIALER_PACKAGE_NAME", context.packageName)
                roleLauncher.launch(intent)
            }
        } catch (e: Exception) {
            Toast.makeText(context, "تعذر فتح نافذة تعيين التطبيق: ${e.localizedMessage ?: "خطأ بالنظام"}", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(Unit) { refreshRole(); loadCalls() }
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
    val recordingsDir = java.io.File(context.getExternalFilesDir(null), "ABK/Recordings")
    val recordings = remember(recordingsRefresh, tab) {
        recordingsDir.listFiles()?.filter { it.isFile && it.extension.equals("wav", true) }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    MaterialTheme(colorScheme = darkColorScheme(background = Bg, surface = Panel, primary = Purple, onPrimary = Color.White, onBackground = Color.White, onSurface = Color.White)) {
        Scaffold(
            containerColor = Bg,
            bottomBar = {
                NavigationBar(containerColor = Panel, contentColor = Color.White) {
                    val entries = listOf(
                        Triple("الرئيسية", Icons.Default.Home, 0),
                        Triple("لوحة المفاتيح", Icons.Default.Dialpad, 1),
                        Triple("المكالمات", Icons.Default.History, 2),
                        Triple("التسجيلات", Icons.Default.Folder, 3),
                        Triple("الإعدادات", Icons.Default.Settings, 4)
                    )
                    entries.forEach { (label, icon, index) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index; if (index == 2) loadCalls(); if (index == 3) recordingsRefresh++ },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Purple, selectedTextColor = Purple, indicatorColor = Color(0xFF342347), unselectedIconColor = Muted, unselectedTextColor = Muted)
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("أبو الأكبر", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text("اتصال وتسجيل المكالمات", fontSize = 12.sp, color = Purple)
                    }
                    Box(Modifier.size(42.dp).background(Panel2, CircleShape), contentAlignment = Alignment.Center) {
                        Text("أ", color = Purple, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    }
                }
                when (tab) {
                    0 -> {
                        Text("مرحباً بك", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("ابدأ مكالمة جديدة", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text("افتح لوحة الاتصال وأدخل الرقم", color = Muted, fontSize = 12.sp)
                                Spacer(Modifier.height(14.dp))
                                Button(onClick = { tab = 1 }, colors = ButtonDefaults.buttonColors(containerColor = Purple), shape = RoundedCornerShape(14.dp)) {
                                    Icon(Icons.Default.Call, contentDescription = null)
                                    Spacer(Modifier.width(7.dp))
                                    Text("لوحة الاتصال")
                                }
                            }
                            Box(Modifier.size(68.dp).background(Color(0xFF342347), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Call, contentDescription = null, tint = Purple, modifier = Modifier.size(32.dp))
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("نظرة عامة", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            StatCard("المكالمات", calls.size.toString(), Icons.Default.Call, Modifier.weight(1f))
                            StatCard("الواردة", calls.count { it.type == CallLog.Calls.INCOMING_TYPE }.toString(), Icons.Default.CallReceived, Modifier.weight(1f))
                            StatCard("مدة الاتصال", formatDuration(calls.sumOf { it.duration }), Icons.Default.Mic, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(14.dp))
                        StatusCard("حالة الاتصال", if (isDefaultDialer) "أبو الأكبر هو تطبيق الاتصال الافتراضي" else "لم يتم تعيين أبو الأكبر كتطبيق افتراضي", isDefaultDialer)
                        Spacer(Modifier.height(10.dp))
                        StatusCard("محرك التسجيل", captureStatus, captureStatus.contains("جاهز", true))
                        Spacer(Modifier.weight(1f))
                        Text("آخر المكالمات", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        calls.take(3).forEach { CallCard(it) }
                    }
                    1 -> {
                        Text("لوحة المفاتيح", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("أدخل الرقم للمتابعة إلى الاتصال", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(22.dp))
                        OutlinedTextField(
                            value = dialNumber,
                            onValueChange = { dialNumber = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '*' || ch == '#' } },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 27.sp, textAlign = TextAlign.Center, letterSpacing = 2.sp),
                            placeholder = { Text("رقم الهاتف", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Muted) },
                            trailingIcon = { TextButton(onClick = { if (dialNumber.isNotEmpty()) dialNumber = dialNumber.dropLast(1) }) { Text("مسح") } },
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Purple, unfocusedBorderColor = Panel2, focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Purple)
                        )
                        Spacer(Modifier.height(20.dp))
                        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            listOf("1","2","3","4","5","6","7","8","9","*","0","#").chunked(3).forEach { rowKeys ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    rowKeys.forEach { key ->
                                        Surface(
                                            onClick = { dialNumber += key },
                                            modifier = Modifier.weight(1f).height(62.dp),
                                            shape = RoundedCornerShape(19.dp),
                                            color = Panel,
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Panel2)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(key, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    placeCallFromApp()
                                },
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Green),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("اتصال", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    2 -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("سجل المكالمات", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { loadCalls() }) { Icon(Icons.Default.Refresh, contentDescription = "تحديث", tint = Purple) }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("ابحث بالاسم أو الرقم", color = Muted) }, leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Purple) }, singleLine = true, shape = RoundedCornerShape(16.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Purple, unfocusedBorderColor = Panel2, focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Purple))
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("الكل", "الواردة", "الصادرة", "الفائتة").forEachIndexed { index, label ->
                                FilterChip(selected = filter == index, onClick = { filter = index }, label = { Text(label, fontSize = 11.sp) }, modifier = Modifier.weight(1f), colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF4A2B66), selectedLabelColor = Color.White, labelColor = Muted))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        if (!hasPermission) PermissionEmpty { permissionLauncher.launch(Manifest.permission.READ_CALL_LOG) }
                        else if (filtered.isEmpty()) EmptyState("لا توجد مكالمات مطابقة")
                        else LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 16.dp)) { items(filtered, key = { "${it.date}-${it.number}" }) { CallCard(it) } }
                    }
                    3 -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("التسجيلات", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { recordingsRefresh++ }) { Icon(Icons.Default.Refresh, contentDescription = "تحديث", tint = Purple) }
                        }
                        Text("ملفات المكالمات المحفوظة على جهازك", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(12.dp))
                        if (recordings.isEmpty()) EmptyState("لا توجد تسجيلات محفوظة بعد")
                        else LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                            items(recordings, key = { it.absolutePath }) { file ->
                                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Mic, tint = Purple, contentDescription = null)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(file.name, color = Color.White, fontSize = 12.sp, maxLines = 1)
                                        Text(android.text.format.Formatter.formatShortFileSize(context, file.length()), color = Muted, fontSize = 10.sp)
                                    }
                                    TextButton(onClick = {
                                        runCatching {
                                            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".abk.files", file)
                                            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/wav").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                        }.onFailure { Toast.makeText(context, "لم يتم العثور على مشغل صوت", Toast.LENGTH_SHORT).show() }
                                    }) { Text("تشغيل") }
                                    TextButton(onClick = { file.delete(); recordingsRefresh++ }) { Text("حذف", color = Red) }
                                }
                            }
                        }
                    }
                    4 -> {
                        Text("الإعدادات", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("إدارة الاتصال والتسجيل والصلاحيات", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(16.dp))
                        SettingsSection("تطبيق الاتصال") {
                            StatusCard("التطبيق الافتراضي", if (isDefaultDialer) "مفعّل على أبو الأكبر" else "لم يتم التعيين بعد", isDefaultDialer)
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { requestDefaultDialer() }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple), shape = RoundedCornerShape(14.dp)) {
                                Icon(Icons.Default.Call, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (isDefaultDialer) "تم تعيينه. إعادة فتح إعداد النظام" else "تعيين أبو الأكبر تطبيق اتصال افتراضي")
                            }
                            Text("سيعرض Android نافذة النظام لتأكيد الاختيار. يجب الموافقة عليها حتى يعمل التطبيق كمتصل افتراضي.", color = Muted, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        SettingsSection("تعريف المتصل والحماية من الإزعاج") {
                            StatusCard("دور تعريف المتصل", if (isCallScreening) "أبو الأكبر مفعّل لتعريف المكالمات" else "لم يتم تعيين أبو الأكبر لهذا الدور", isCallScreening)
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { requestCallScreening() }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Panel2), shape = RoundedCornerShape(14.dp)) {
                                Text(if (isCallScreening) "الدور مفعّل" else "تعيين أبو الأكبر لتعريف المتصل")
                            }
                            Text("هذا يضيف التطبيق إلى خيارات تعريف المتصل. عرض اسم المتصل يحتاج إلى مصدر موثوق للأسماء.", color = Muted, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        SettingsSection("تسجيل المكالمات") {
                            StatusCard("حالة المحرك", captureStatus, captureStatus.contains("جاهز", true))
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = {
                                ABKShizukuCapture.connect(context)
                                captureStatus = ABKShizukuCapture.status
                                Toast.makeText(context, captureStatus, Toast.LENGTH_LONG).show()
                            }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Panel2)) { Text("ربط خدمة Shizuku") }
                            Text("التسجيل يعتمد على سماح النظام بالتقاط صوت المكالمة. ظهور حالة الاتصال لا يعني ضمان تسجيل صوت الطرفين.", color = Muted, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        SettingsSection("الصلاحيات والمعلومات") {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("سجل المكالمات", color = Color.White)
                                    Text(if (hasPermission) "تم منح الإذن" else "الإذن مطلوب لعرض السجل", color = Muted, fontSize = 11.sp)
                                }
                                TextButton(onClick = { permissionLauncher.launch(Manifest.permission.READ_CALL_LOG) }) { Text("إدارة") }
                            }
                            Text("أبو الأكبر · إصدار تجريبي", color = Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        if (showDialPad) {
            AlertDialog(
                onDismissRequest = { showDialPad = false },
                title = { Text("لوحة الاتصال", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = dialNumber, onValueChange = { dialNumber = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '*' || ch == '#' } }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("أدخل رقم الهاتف", color = Muted) })
                        listOf("1","2","3","4","5","6","7","8","9","*","0","#").chunked(3).forEach { rowKeys ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowKeys.forEach { key -> OutlinedButton(onClick = { dialNumber += key }, modifier = Modifier.weight(1f)) { Text(key, fontSize = 19.sp) } }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { if (dialNumber.isNotEmpty()) dialNumber = dialNumber.dropLast(1) }, modifier = Modifier.weight(1f)) { Text("مسح") }
                            Button(onClick = {
                                placeCallFromApp()
                                showDialPad = false
                            }, modifier = Modifier.weight(2f), colors = ButtonDefaults.buttonColors(containerColor = Green)) { Text("متابعة الاتصال") }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showDialPad = false }) { Text("إغلاق") } },
                containerColor = Panel
            )
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(14.dp)) {
        Text(title, color = Purple, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun StatusCard(title: String, message: String, good: Boolean) {
    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(if (good) Green else Red, CircleShape))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(message, color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun PermissionEmpty(onGrant: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("اسمح بالوصول إلى سجل المكالمات", color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Button(onClick = onGrant, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("منح الإذن") }
    }
}

@Composable
private fun EmptyState(message: String) {
    Box(Modifier.fillMaxWidth().padding(top = 70.dp), contentAlignment = Alignment.Center) { Text(message, color = Muted) }
}

@Composable
private fun StatCard(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Column(modifier.background(Panel, RoundedCornerShape(17.dp)).padding(vertical = 14.dp, horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = Purple, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(7.dp))
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background(Panel2, CircleShape), contentAlignment = Alignment.Center) { Text(title.take(1).uppercase(), color = Purple, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
            Text(item.number, color = Muted, fontSize = 11.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(label, color = tint, fontSize = 10.sp)
                Text(" · $date", color = Muted, fontSize = 9.sp)
            }
        }
        Text(formatDuration(item.duration), color = Color.White, fontSize = 11.sp)
    }
}

private fun formatDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%02d:%02d", m, s)
}
