package id.gydust.reader.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import id.gydust.reader.sync.DriveAuth
import id.gydust.reader.sync.DriveSync
import id.gydust.reader.sync.formatSyncTime
import id.gydust.reader.ui.theme.Literata
import id.gydust.reader.ui.theme.LocalGydustColors
import kotlinx.coroutines.launch

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ConnectScreen(driveSync: DriveSync, bookCount: Int) {
    val colors = LocalGydustColors.current
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    val syncState by driveSync.state.collectAsStateWithLifecycle()
    var signingIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    val authLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val act = activity ?: return@rememberLauncherForActivityResult
        if (result.resultCode != Activity.RESULT_OK) {
            val msg = "Izin Google Drive dibatalkan."
            authError = msg
            driveSync.reportError(msg)
        } else {
            val err = driveSync.handleAuthorizationResult(act, result.data)
            if (err != null) authError = err
        }
    }

    fun launchAuthorization() {
        val act = activity
        if (act == null) {
            authError = "Layar ini tidak bisa membuka izin Google. Coba lagi dari aplikasi."
            return
        }
        driveSync.requestAuthorization(
            activity = act,
            onResolution = { sender ->
                runCatching {
                    authLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }.onFailure {
                    authError = "Jendela izin Google tidak bisa dibuka."
                }
            },
            onError = { msg ->
                authError = msg
                driveSync.reportError(msg)
            },
        )
    }

    fun signInWithGoogle() {
        if (signingIn) return
        if (activity == null) {
            authError = "Layar ini tidak bisa membuka login Google. Coba lagi dari aplikasi."
            return
        }
        scope.launch {
            signingIn = true
            authError = null
            try {
                val option = GetSignInWithGoogleOption.Builder(DriveAuth.WEB_CLIENT_ID).build()
                val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                val response = CredentialManager.create(context).getCredential(context = context, request = request)
                val credential = response.credential
                if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    GoogleIdTokenCredential.createFrom(credential.data)
                    launchAuthorization()
                } else {
                    authError = "Akun Google tidak dikenali. Coba lagi."
                }
            } catch (e: GetCredentialException) {
                val raw = e.localizedMessage.orEmpty()
                authError = when {
                    raw.contains("28444") -> "Konfigurasi Google Cloud belum cocok (client Android dan SHA-1). Hubungi Putra."
                    raw.contains("canceled", true) || raw.contains("cancelled", true) || e.javaClass.simpleName.contains("NoCredential") -> "Masuk dengan Google dibatalkan."
                    raw.isNotBlank() -> "Masuk dengan Google gagal: $raw"
                    else -> "Masuk dengan Google gagal. Coba lagi."
                }
            } catch (e: Throwable) {
                authError = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Masuk dengan Google gagal. Coba lagi."
            } finally {
                signingIn = false
            }
        }
    }

    fun syncNow() {
        val act = activity
        if (act == null) {
            authError = "Layar ini tidak bisa membuka izin Google. Coba lagi dari aplikasi."
            return
        }
        authError = null
        driveSync.syncNow(
            activity = act,
            onResolution = { sender ->
                runCatching {
                    authLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }.onFailure { authError = "Jendela izin Google tidak bisa dibuka." }
            },
            onError = { msg ->
                authError = msg
                driveSync.reportError(msg)
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GydustTopBar(title = "Sambungkan", subtitle = "Google Drive · hanya membaca")
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GydustCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(colors.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(LucideIcons.Link2, contentDescription = null, tint = colors.accent, modifier = Modifier.size(19.dp))
                    }
                    Column(modifier = Modifier.padding(start = 10.dp)) {
                        Text("Satu Gydust, banyak layar baca", fontFamily = Literata, fontWeight = FontWeight.Bold, fontSize = 21.sp, color = colors.text)
                        Text("Reader memakai project Google Cloud yang sama dengan Gydust.", color = colors.muted, fontSize = 12.sp)
                    }
                }
                Text(
                    "Masuk dengan akun Google yang sama seperti di Gydust. Reader menarik backup Gydust dari folder aplikasi Google Drive, lalu bukunya muncul di Pustaka.",
                    color = colors.muted,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            // Kartu status + tombol
            GydustCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (syncState.signedIn) colors.accent else colors.muted.copy(alpha = 0.5f)),
                    )
                    Text(
                        if (syncState.signedIn) "Akun Google tersambung" else "Belum tersambung",
                        color = colors.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(start = 8.dp).weight(1f),
                    )
                    if (syncState.busy) {
                        CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                InfoRow("Sinkron terakhir", formatSyncTime(syncState.lastSyncAt))
                InfoRow("Buku dari Drive", if (syncState.signedIn) "${syncState.bookCount} buku" else "—")
                InfoRow("Buku di Pustaka", "$bookCount buku")

                val message = syncState.lastError.ifBlank { authError.orEmpty() }
                if (message.isNotBlank()) {
                    Text(
                        message,
                        color = colors.danger,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.danger.copy(alpha = 0.08f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                } else if (syncState.lastMessage.isNotBlank()) {
                    Text(
                        syncState.lastMessage,
                        color = if (syncState.busy) colors.muted else colors.accent,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))
                if (syncState.signedIn) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PrimaryAction(
                            text = if (syncState.busy) "Menyinkronkan…" else "Sinkronkan sekarang",
                            enabled = !syncState.busy,
                            modifier = Modifier.weight(1f),
                            onClick = { syncNow() },
                        )
                        SecondaryAction(
                            text = "Keluar",
                            enabled = !syncState.busy,
                            modifier = Modifier,
                            onClick = {
                                authError = null
                                driveSync.disconnect()
                                Toast.makeText(context, "Akun diputuskan di perangkat ini.", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                } else {
                    PrimaryAction(
                        text = if (signingIn) "Membuka akun Google…" else "Masuk dengan Google",
                        enabled = !signingIn,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { signInWithGoogle() },
                    )
                }
                Text(
                    "Arah saat ini hanya membaca: Reader menarik backup Gydust dan tidak menulis balik. Progres baca Reader disimpan di perangkat ini saja.",
                    color = colors.muted,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            // Langkah
            GydustCard(modifier = Modifier.fillMaxWidth()) {
                Text("Cara kerjanya", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.text)
                Spacer(Modifier.height(10.dp))
                StepRow("1", "Masuk dengan Google", "Pilih akun yang sama dengan aplikasi Gydust. Izin yang diminta hanya folder aplikasi Google Drive (drive.appdata).")
                StepRow("2", "Reader menarik backup", "Berkas libratamentum.json di folder aplikasi Google Drive dibaca. Buku dan babnya muncul di Pustaka Reader.")
                StepRow("3", "Lanjut membaca", "Posisi baca terakhir ikut dipulihkan bila ada di backup Gydust. Setelah itu Reader menyimpan posisi di perangkat ini.")
            }

            GydustCard(modifier = Modifier.fillMaxWidth()) {
                Text("Tarik otomatis", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.text)
                Text(
                    "Reader menarik backup saat aplikasi dibuka dan saat aplikasi kembali aktif. Kamu juga bisa menekan Sinkronkan sekarang kapan saja. Bila login gagal, akun belum tersambung, atau backup kosong, Reader menampilkan pesan di kartu status tanpa menutup aplikasi.",
                    color = colors.muted,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = LocalGydustColors.current
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = colors.muted, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        Text(value, color = colors.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

@Composable
private fun StepRow(number: String, title: String, text: String) {
    val colors = LocalGydustColors.current
    Row(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Box(
            modifier = Modifier.size(24.dp).clip(CircleShape).background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text(number, color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Column(modifier = Modifier.padding(start = 10.dp)) {
            Text(title, color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(text, color = colors.muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun PrimaryAction(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalGydustColors.current
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (enabled) colors.accent else colors.muted.copy(alpha = 0.45f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = colors.onAccent, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1)
    }
}

@Composable
private fun SecondaryAction(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalGydustColors.current
    Box(
        modifier = modifier
            .clip(CircleShape)
            .border(1.dp, colors.border, CircleShape)
            .background(colors.surface2)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, maxLines = 1)
    }
}
