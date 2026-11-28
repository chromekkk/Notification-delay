package com.example.matchdelay

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.app.NotificationManager
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import android.graphics.drawable.BitmapDrawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF0B1110)
private val Panel = Color(0xFF141D1B)
private val Mint = Color(0xFFA7F3D0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 42)
        }
        setContent { MatchDelayApp() }
    }

    companion object {
        const val PREFS = "match_delay_settings"
        const val KEY_SELECTED = "selected_apps"
        const val KEY_GLOBAL_DELAY = "global_delay"
        fun appDelayKey(pkg: String) = "delay_$pkg"
    }
}

private data class InstalledApp(val label: String, val packageName: String, val icon: android.graphics.Bitmap)

@Composable
private fun MatchDelayApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE) }
    var revision by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) revision++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var globalDelay by remember { mutableIntStateOf(prefs.getInt(MainActivity.KEY_GLOBAL_DELAY, 30)) }
    var enabled by remember(revision) { mutableStateOf(prefs.getBoolean("delay_enabled", true)) }
    val wybrane = remember(revision) { prefs.getStringSet(MainActivity.KEY_SELECTED, emptySet())?.toSet() ?: emptySet() }
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var perAppExpanded by remember { mutableStateOf<String?>(null) }
    val listenerEnabled = remember(revision) {
        if (Build.VERSION.SDK_INT >= 27) {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .isNotificationListenerAccessGranted(ComponentName(context, DelayNotificationListener::class.java))
        } else {
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        }
    }
    val notificationPermission = Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            val installed = context.packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
            installed.asSequence().filter { it.packageName != context.packageName && it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
                .mapNotNull { app -> try {
                    val d = context.packageManager.getApplicationIcon(app)
                    val bmp = if (d is BitmapDrawable) d.bitmap else {
                        val w = 96; val h = 96; val b = android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888)
                        d.setBounds(0,0,w,h); d.draw(android.graphics.Canvas(b)); b
                    }
                    InstalledApp(context.packageManager.getApplicationLabel(app).toString(), app.packageName, bmp)
                } catch (_: Exception) { null } }
                .sortedBy { it.label.lowercase() }.toList()
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Mint, onBackground = Color(0xFFE6F0EC), onSurface = Color(0xFFE6F0EC), secondary = Color(0xFF89BDA8))) {
        Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Mint), contentAlignment = Alignment.Center) {
                        Text("M", color = Ink, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("MATCH DELAY", style = MaterialTheme.typography.labelLarge, color = Mint, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                        Text("Daj powiadomieniom chwilę", style = MaterialTheme.typography.bodySmall, color = Color(0xFF9BAFA8))
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text("Odzyskaj swoją uwagę", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text("Wybierz aplikacje, których powiadomienia mogą poczekać. Wszystko działa na tym urządzeniu.", color = Color(0xFF9BAFA8), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text("Treść oczekujących powiadomień pozostaje w pamięci i znika po zatrzymaniu usługi przez Androida. System może na chwilę pokazać powiadomienie, zanim usługa je ukryje.", color = Color(0xFF74877F), style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(18.dp))

                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Dostęp do powiadomień", fontWeight = FontWeight.SemiBold)
                                Text(if (listenerEnabled) "Połączono · można opóźniać" else "Zezwól na obsługę wybranych powiadomień", color = Color(0xFF9BAFA8), style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text(if (listenerEnabled) "Ustawienia" else "Włącz") }
                        }
                        if (!notificationPermission) {
                            HorizontalDivider(color = Color(0xFF293632))
                            Text("Zezwól aplikacji Match Delay na wyświetlanie opóźnionych powiadomień.", color = Color(0xFFF2C98C), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("DOMYŚLNE OPÓŹNIENIE", style = MaterialTheme.typography.labelSmall, color = Mint, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("${globalDelay}s", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                        Slider(value = globalDelay.toFloat(), onValueChange = { globalDelay = it.toInt() }, valueRange = 0f..300f, steps = 299, onValueChangeFinished = { prefs.edit().putInt(MainActivity.KEY_GLOBAL_DELAY, globalDelay).apply() })
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("0 s", color = Color(0xFF9BAFA8), style = MaterialTheme.typography.labelSmall); Text("5 min", color = Color(0xFF9BAFA8), style = MaterialTheme.typography.labelSmall) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Aplikacje", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${wybrane.size} wybrane", color = Mint, style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = enabled, onCheckedChange = { enabled = it; prefs.edit().putBoolean("delay_enabled", it).apply() }, modifier = Modifier.testTag("delay_enabled_switch"), colors = SwitchDefaults.colors(checkedThumbColor = Ink, checkedTrackColor = Mint))
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = query, onValueChange = { query = it }, placeholder = { Text("Znajdź aplikację") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Mint, unfocusedBorderColor = Color(0xFF293632), focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Mint))
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(bottom = 24.dp)) {
                    apps.filter { it.label.contains(query, true) || it.packageName.contains(query, true) }.forEach { app ->
                        val checked = app.packageName in wybrane
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                            val next = wybrane.toMutableSet(); if (!next.add(app.packageName)) next.remove(app.packageName)
                            prefs.edit().putStringSet(MainActivity.KEY_SELECTED, next).apply(); revision++
                        }.padding(horizontal = 8.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Image(app.icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) { Text(app.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium); Text("${prefs.getInt(MainActivity.appDelayKey(app.packageName), globalDelay)}s wait", color = Color(0xFF9BAFA8), style = MaterialTheme.typography.labelSmall) }
                            Checkbox(checked = checked, onCheckedChange = { isChecked ->
                                val next = wybrane.toMutableSet(); if (isChecked) next.add(app.packageName) else next.remove(app.packageName)
                                prefs.edit().putStringSet(MainActivity.KEY_SELECTED, next).apply(); revision++
                            }, colors = CheckboxDefaults.colors(checkedColor = Mint, checkmarkColor = Ink))
                            TextButton(onClick = { perAppExpanded = if (perAppExpanded == app.packageName) null else app.packageName }) { Text("⋯", color = Mint, style = MaterialTheme.typography.titleLarge) }
                        }
                        if (perAppExpanded == app.packageName) {
                            Column(Modifier.fillMaxWidth().padding(start = 58.dp, end = 10.dp, bottom = 10.dp)) {
                                val appDelay = prefs.getInt(MainActivity.appDelayKey(app.packageName), globalDelay)
                                Text("Opóźnienie · ${appDelay}s", color = Color(0xFF9BAFA8), style = MaterialTheme.typography.labelMedium)
                                var sliderValue by remember(app.packageName, revision, globalDelay) { mutableFloatStateOf(appDelay.toFloat()) }
                                Slider(value = sliderValue, onValueChange = { sliderValue = it }, valueRange = 0f..300f, steps = 299, onValueChangeFinished = { prefs.edit().putInt(MainActivity.appDelayKey(app.packageName), sliderValue.toInt()).apply(); revision++ }, colors = SliderDefaults.colors(thumbColor = Mint, activeTrackColor = Mint))
                                TextButton(onClick = { prefs.edit().remove(MainActivity.appDelayKey(app.packageName)).apply(); revision++; perAppExpanded = null }) { Text("Użyj domyślnego (${globalDelay}s)", color = Mint) }
                            }
                        }
                    }
                }
            }
        }
    }
}
