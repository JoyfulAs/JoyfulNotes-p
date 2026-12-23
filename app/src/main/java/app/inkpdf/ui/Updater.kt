package app.inkpdf.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.inkpdf.AppViewModel
import app.inkpdf.BuildConfig
import app.inkpdf.data.UpdateState

/** Checking, what is new, downloading and handing the file to Android to install. */
@Composable
fun UpdateDialog(model: AppViewModel, state: UpdateState) {
    val context = LocalContext.current
    val close = { model.closeUpdate() }

    fun open(intent: Intent) = runCatching { context.startActivity(intent) }.isSuccess

    fun install(file: java.io.File) {
        // Android asks once for permission to install from this app.
        if (!context.packageManager.canRequestPackageInstalls()) {
            open(Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)))
            return
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".shared", file)
        open(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    AlertDialog(
        onDismissRequest = close,
        title = {
            Text(
                when (state) {
                    is UpdateState.Checking -> tr("Checking for updates", "جارٍ البحث عن تحديث")
                    is UpdateState.Newer -> tr("Version ${state.release.version} is ready", "الإصدار ${state.release.version} جاهز")
                    is UpdateState.Downloading -> tr("Downloading", "جارٍ التنزيل")
                    is UpdateState.Ready -> tr("Ready to install", "جاهز للتثبيت")
                    is UpdateState.Current -> tr("You are up to date", "التطبيق محدّث")
                    is UpdateState.Failed -> tr("That did not work", "لم ينجح ذلك")
                },
            )
        },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                when (state) {
                    is UpdateState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    is UpdateState.Newer -> {
                        val size = if (state.release.size > 0) "  ·  %.1f MB".format(state.release.size / 1_048_576.0) else ""
                        Text(
                            tr("You have ", "لديك ") + BuildConfig.VERSION_NAME + size,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.release.notes.isNotEmpty()) Text(state.release.notes.replace("**", "").replace("## ", ""), fontSize = 13.sp)
                        Text(tr("Installing keeps your notes.", "التثبيت يحتفظ بملاحظاتك."), fontSize = 13.sp)
                    }
                    is UpdateState.Downloading -> {
                        LinearProgressIndicator({ state.done }, Modifier.fillMaxWidth())
                        Text("${(state.done * 100).toInt()}%")
                    }
                    is UpdateState.Ready -> Text(
                        tr(
                            "Tap Install. The first time, Android asks you to allow installing from JoyfulNotes; allow it, come back and tap Install again.",
                            "اضغط تثبيت. في المرة الأولى يطلب أندرويد السماح بالتثبيت من JoyfulNotes؛ اسمح ثم ارجع واضغط تثبيت مرة أخرى.",
                        ),
                    )
                    is UpdateState.Current -> Text(
                        tr("JoyfulNotes ${state.installed} is the newest version.", "JoyfulNotes ${state.installed} هو أحدث إصدار."),
                    )
                    is UpdateState.Failed -> Text(
                        tr("Check your connection and try again. (${state.reason})", "تحقق من الاتصال وحاول مرة أخرى. (${state.reason})"),
                    )
                }
                if (state is UpdateState.Current || state is UpdateState.Newer) {
                    Row(
                        Modifier.fillMaxWidth().clickable { model.settings.autoUpdates = !model.settings.autoUpdates },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(model.settings.autoUpdates, { model.settings.autoUpdates = it })
                        Text(tr("Check by itself once a day", "البحث تلقائياً مرة في اليوم"), fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Newer -> TextButton(onClick = {
                    if (state.release.apkUrl.isEmpty()) {
                        open(Intent(Intent.ACTION_VIEW, Uri.parse(state.release.pageUrl)))
                        close()
                    } else model.downloadUpdate(state.release)
                }) { Text(tr("Download", "تنزيل")) }
                is UpdateState.Ready -> TextButton(onClick = { install(state.file) }) { Text(tr("Install", "تثبيت")) }
                is UpdateState.Failed -> TextButton(onClick = { model.checkForUpdate() }) { Text(tr("Try again", "حاول مرة أخرى")) }
                is UpdateState.Current -> TextButton(onClick = close) { Text(tr("OK", "حسناً")) }
                else -> Unit
            }
        },
        dismissButton = {
            if (state !is UpdateState.Current) TextButton(onClick = close) { Text(tr("Later", "لاحقاً")) }
        },
    )
}
