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
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val updateChannel = "app_updates"
private val releaseTag = Regex("""v(\d+)\.(\d+)\.(\d+)""")

private const val installUpdateAction = "io.github.fractalxg.caderno.INSTALL_UPDATE"
private const val updateToken = "update_request_token"

internal fun Intent.isCadernoUpdate(context: Context): Boolean {
    val expected = context.getSharedPreferences("app_update", Context.MODE_PRIVATE).getString(updateToken, null)
    return action == installUpdateAction && expected != null && getStringExtra(updateToken) == expected
}
private data class AppUpdate(val tag: String, val size: Long) {
    val apkUrl get() = "https://github.com/fractalxg/caderno-android/releases/download/$tag/caderno-${tag.removePrefix("v")}.apk"
}

internal data class UpdateControls(
    val version: String, val available: String?, val check: () -> Unit, val install: () -> Unit
)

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
    val asset = (0 until assets.length()).asSequence().mapNotNull(assets::optJSONObject).firstOrNull {
        it.optString("name") == "caderno-${tag.removePrefix("v")}.apk" && it.optString("state") == "uploaded"
    } ?: return null
    val size = asset.optLong("size")
    if (size !in 1L..100_000_000L) return null
    return AppUpdate(tag, size)

}

@Suppress("DEPRECATION")
private suspend fun downloadUpdate(context: Context, update: AppUpdate, onProgress: (Float) -> Unit): File =
    withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(directory, "caderno-${update.tag}.apk")
        try {
            val connection = URL(update.apkUrl).openConnection() as HttpsURLConnection
            try {
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                check(connection.responseCode == 200)
                connection.inputStream.buffered().use { input ->
                    file.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            total += count
                            check(total <= update.size)
                            output.write(buffer, 0, count)
                            onProgress(total.toFloat() / update.size)
                        }
                        check(total == update.size)
                    }
                }
            } finally {
                connection.disconnect()
            }
            val packages = context.packageManager
            val installed = packages.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            val downloaded = checkNotNull(packages.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES))
            check(downloaded.packageName == context.packageName && downloaded.versionCode > installed.versionCode)
            val known = installed.signatures.orEmpty().toSet()
            check(known.isNotEmpty() && downloaded.signatures.orEmpty().toSet() == known)
            file
        } catch (failure: Exception) {
            file.delete()
            throw failure
        }
    }

@Composable
internal fun rememberCadernoUpdates(notificationRequest: Long): UpdateControls {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember { context.getSystemService(NotificationManager::class.java) }
    val version = remember {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    var available by remember { mutableStateOf<AppUpdate?>(null) }
    var checking by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingInstall by rememberSaveable { mutableStateOf<String?>(null) }

    fun openInstaller(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            message = "O instalador do Android está indisponível."
        }
    }

    val allowInstall = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val path = pendingInstall
        pendingInstall = null
        if (context.packageManager.canRequestPackageInstalls() && path != null) {
            val file = File(context.cacheDir, "updates/$path")
            if (file.isFile) openInstaller(file)
        } else {
            message = "Permita que o Caderno instale a atualização nas configurações do Android."
        }
    }

    fun install(update: AppUpdate) {
        if (progress != null || pendingInstall != null) return
        message = null
        progress = 0f
        scope.launch {
            try {
                val file = downloadUpdate(context, update) { progress = it }
                if (context.packageManager.canRequestPackageInstalls()) {
                    openInstaller(file)
                } else {
                    pendingInstall = file.name
                    allowInstall.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                pendingInstall = null
                message = "Não foi possível baixar ou validar a atualização. Tente novamente."
            } finally {
                progress = null
            }
        }
    }

    fun showNotification(update: AppUpdate) {
        manager.createNotificationChannel(NotificationChannel(updateChannel, "Atualizações do Caderno",
            NotificationManager.IMPORTANCE_DEFAULT))
        if (!manager.areNotificationsEnabled()) return
        val token = java.util.UUID.randomUUID().toString()
        context.getSharedPreferences("app_update", Context.MODE_PRIVATE).edit().putString(updateToken, token).apply()
        val intent = Intent(context, MainActivity::class.java).setAction(installUpdateAction)
            .putExtra(updateToken, token)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(70, Notification.Builder(context, updateChannel)
            .setSmallIcon(R.drawable.ic_export_note).setContentTitle("Caderno ${update.tag} disponível")
            .setContentText("Toque para baixar e instalar a atualização.")
            .setContentIntent(open).setAutoCancel(true).build())
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) available?.let(::showNotification)
    }

    suspend fun check(manual: Boolean, installOnArrival: Boolean = false) {
        if (manual && checking) return
        checking = true
        try {
            val update = withContext(Dispatchers.IO) { latestUpdate(version) }
            available = update
            when {
                update == null -> {
                    manager.cancel(70)
                    if (manual || installOnArrival) message = "Você já está usando a versão mais recente."
                }
                manual || installOnArrival -> install(update)
                Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> showNotification(update)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (manual || installOnArrival) message = "Não foi possível verificar as atualizações."
        } finally {
            checking = false
        }
    }

    var handledRequest by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(notificationRequest) {
        val requested = notificationRequest != 0L && notificationRequest != handledRequest
        if (requested) handledRequest = notificationRequest
        check(manual = false, installOnArrival = requested)
    }
    val download = progress
    if (download != null) {
        AlertDialog(onDismissRequest = {}, title = { Text("Baixando atualização") },
            text = { LinearProgressIndicator(progress = { download }) }, confirmButton = {})
    }
    message?.let { text ->
        AlertDialog(onDismissRequest = { message = null }, title = { Text("Atualizações") },
            text = { Text(text) }, confirmButton = { TextButton(onClick = { message = null }) { Text("Fechar") } })
    }
    return UpdateControls(version, available?.tag, { scope.launch { check(manual = true) } },
        { available?.let(::install) })
}
