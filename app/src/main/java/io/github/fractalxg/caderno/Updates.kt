package io.github.fractalxg.caderno

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val updateChannel = "app_updates"
private val releaseTag = Regex("""v(\d+)\.(\d+)\.(\d+)""")

private data class AppUpdate(val tag: String) {
    fun intent() = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/fractalxg/caderno-android/releases/tag/$tag"))
}

private fun latestUpdate(installed: String): AppUpdate? {
    val connection = URL("https://api.github.com/repos/fractalxg/caderno-android/releases/latest")
        .openConnection() as HttpsURLConnection
    val release = try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "Caderno-Android")
        check(connection.responseCode == 200)
        connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
    } finally {
        connection.disconnect()
    }
    val tag = release.optString("tag_name")
    val remote = releaseTag.matchEntire(tag)?.groupValues?.drop(1)?.map { it.toInt() } ?: return null
    val local = releaseTag.matchEntire("v$installed")?.groupValues?.drop(1)?.map { it.toInt() } ?: return null
    val difference = remote.indices.firstOrNull { remote[it] != local[it] } ?: return null
    if (remote[difference] < local[difference]) return null
    val assets = release.optJSONArray("assets") ?: return null
    if ((0 until assets.length()).none {
            assets.optJSONObject(it)?.optString("name") == "caderno-${tag.removePrefix("v")}.apk"
        }) return null
    return AppUpdate(tag)
}

@Composable
internal fun CadernoUpdates(manualCheck: Boolean, onCloseCheck: () -> Unit) {
    val context = LocalContext.current
    var available by remember { mutableStateOf<AppUpdate?>(null) }
    var fallback by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val manager = remember { context.getSystemService(NotificationManager::class.java) }
    fun showNotification(update: AppUpdate) {
        manager.createNotificationChannel(NotificationChannel(updateChannel, "Atualizações do Caderno",
            NotificationManager.IMPORTANCE_DEFAULT))
        if (!manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(updateChannel)?.importance == NotificationManager.IMPORTANCE_NONE) {
            fallback = true
            return
        }
        val open = PendingIntent.getActivity(context, 0, update.intent(),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(70, Notification.Builder(context, updateChannel)
            .setSmallIcon(R.drawable.ic_export_note).setContentTitle("Caderno ${update.tag} disponível")
            .setContentText("Toque para abrir a atualização no GitHub.")
            .setContentIntent(open).setAutoCancel(true).build())
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) available?.let(::showNotification) else fallback = true
    }
    LaunchedEffect(manualCheck) {
        message = null
        val update = try {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                latestUpdate(version)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            message = "Não foi possível verificar as atualizações."
            return@LaunchedEffect
        }
        available = update
        if (manualCheck) {
            if (update == null) message = "Você já está usando a versão mais recente."
            return@LaunchedEffect
        }
        if (update == null) {
            manager.cancel(70)
            return@LaunchedEffect
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            showNotification(update)
        }
    }
    val update = available
    if (manualCheck || fallback && update != null) {
        fun close() {
            fallback = false
            if (manualCheck) onCloseCheck()
        }
        AlertDialog(onDismissRequest = ::close,
            title = { Text(if (update != null) "Atualização disponível" else "Atualizações") },
            text = { Text(update?.let { "O Caderno ${it.tag} está disponível no GitHub." } ?: message ?: "Verificando versões…") },
            confirmButton = {
                TextButton(onClick = {
                    if (update != null) context.startActivity(update.intent())
                    close()
                }) { Text(if (update == null) "Fechar" else "Abrir atualização") }
            },
            dismissButton = {
                if (update != null) TextButton(onClick = ::close) { Text("Depois") }
            })
    }
}
