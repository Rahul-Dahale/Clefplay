package com.clefplay.player

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clefplay.core.Config
import com.clefplay.core.Pairing
import com.clefplay.core.PlayerClient
import com.clefplay.core.Repo
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current; val uri = LocalUriHandler.current; val scope = rememberCoroutineScope()
    val user by Repo.user.collectAsState(); val offline by Repo.offline.collectAsState(); val downloaded by Repo.downloaded.collectAsState()
    val ver = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "1.0" }
    var confirmClear by remember { mutableStateOf(false) }; var syncing by remember { mutableStateOf(false) }
    var signingIn by remember { mutableStateOf(false) }
    val scanner = remember { GmsBarcodeScanning.getClient(ctx) }
    Column(Modifier.fillMaxSize()) {
        Header("Settings", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SectionLabel("Appearance")
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.values().forEach { m ->
                    FilterChip(selected = Look.mode == m, onClick = { Look.setMode(ctx, m) },
                        label = { Text(when (m) { ThemeMode.SYSTEM -> "System"; ThemeMode.DARK -> "Dark"; ThemeMode.LIGHT -> "Light" }) }, shape = RoundedCornerShape(50))
                }
            }
            Row(Modifier.fillMaxWidth().padding(20.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Colours from album art", fontWeight = FontWeight.SemiBold); Text("The song that plays sets the accent and background colours.", color = TextSub, fontSize = 13.sp) }
                Switch(Look.albumColors, { Look.setAlbumColors(ctx, it) })
            }
            SectionLabel("Account")
            Info("Name", user?.name.orEmpty()); Info("Email", user?.email.orEmpty()); Info("Role", if (user?.isAdmin == true) "Admin" else "Listener")
            SectionLabel("TV and watch")
            Text("Open Clefplay on a TV or watch, then scan the QR code it shows. The TV or watch signs in to this account without typing a password.", color = TextSub, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp))
            OutlinedButton({
                signingIn = true
                scanner.startScan()
                    .addOnSuccessListener { code ->
                        val id = Pairing.idFromScan(code.rawValue.orEmpty())
                        if (id == null) { signingIn = false; Repo.notice.value = "That QR code is not from a TV or watch." }
                        else scope.launch {
                            val r = runCatching { Pairing.approve(id) }
                            signingIn = false
                            Repo.notice.value = if (r.isSuccess) "The TV or watch is signed in." else (r.exceptionOrNull()?.message ?: "Could not sign in the TV or watch.")
                        }
                    }
                    .addOnFailureListener { signingIn = false; Repo.notice.value = "The scanner is not available on this phone." }
                    .addOnCanceledListener { signingIn = false }
            }, Modifier.padding(20.dp, 8.dp), enabled = !signingIn) {
                Icon(Icons.Filled.QrCodeScanner, null); Spacer(Modifier.width(8.dp)); Text(if (signingIn) "Signing in…" else "Scan a TV or watch code")
            }
            SectionLabel("Offline")
            Row(Modifier.fillMaxWidth().padding(20.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Offline mode", fontWeight = FontWeight.SemiBold); Text("Only play and show songs you downloaded. Uses no mobile data.", color = TextSub, fontSize = 13.sp) }
                Switch(offline, { Repo.setOffline(it) })
            }
            Info("Downloads", "${downloaded.size} songs · ${"%.1f".format(Repo.downloadsBytes() / 1_048_576.0)} MB")
            TextButton({ confirmClear = true }, Modifier.padding(horizontal = 12.dp), enabled = downloaded.isNotEmpty()) { Text("Remove all downloads", color = Red) }
            SectionLabel("Sync")
            Text("Likes, playlists and the last played song sync to every device that is logged in to this account.", color = TextSub, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp))
            OutlinedButton({ syncing = true; scope.launch { Repo.refreshAll(); syncing = false } }, Modifier.padding(20.dp, 8.dp), enabled = !syncing) { Text(if (syncing) "Syncing…" else "Sync now") }
            SectionLabel("About Clefplay")
            Info("Version", ver); Info("Created by", "Rahul Dahale")
            Row(Modifier.fillMaxWidth().padding(20.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Code, null, tint = Red); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { Text("Source code on GitHub", fontWeight = FontWeight.SemiBold); Text(Config.GITHUB.removePrefix("https://"), color = TextSub, fontSize = 12.sp) }
                IconButton({ uri.openUri(Config.GITHUB) }) { Icon(Icons.Filled.OpenInNew, "Open") }
            }
            Spacer(Modifier.height(12.dp))
            Button({ PlayerClient.stop(); Repo.signOut() }, Modifier.fillMaxWidth().padding(20.dp, 0.dp).height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = Surface2, contentColor = Red)) { Text("Log out", fontWeight = FontWeight.Bold) }
        }
    }
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false }, title = { Text("Remove all downloads?") }, text = { Text("The songs stay in the library, but need internet to play again.") },
        confirmButton = { TextButton({ Repo.removeAllDownloads(); confirmClear = false }) { Text("Remove", color = Red) } }, dismissButton = { TextButton({ confirmClear = false }) { Text("Cancel") } })
}

@Composable
private fun Info(k: String, v: String) = Row(Modifier.fillMaxWidth().padding(20.dp, 6.dp), Arrangement.SpaceBetween) { Text(k, color = TextSub); Text(v, fontWeight = FontWeight.SemiBold) }
