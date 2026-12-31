package app.inkpdf.ui

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.LinearProgressIndicator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.inkpdf.AppViewModel
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.PasswordVisualTransformation
import app.inkpdf.PasswordRequest

/** Picks the English or Arabic wording. */
@Composable
fun tr(english: String, arabic: String) = if (LocalArabic.current) arabic else english

@Composable
fun InkApp(model: AppViewModel, onDarkChange: (Boolean) -> Unit, onFullScreen: (Boolean) -> Unit) {
    val settings = model.settings
    val dark = when (settings.theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    LaunchedEffect(dark) { onDarkChange(dark) }
    val full = settings.fullScreen || model.open?.session?.focus == true
    LaunchedEffect(dark, full) { onFullScreen(full) }

    CompositionLocalProvider(
        LocalDeleteIcon provides if (settings.deleteBin) InkIcons.Trash else InkIcons.Backspace,
        LocalArabic provides settings.arabic,
        LocalNightPages provides (settings.pageTone == "NIGHT"),
        LocalLayoutDirection provides if (settings.arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        MaterialTheme(colorScheme = colorsFor(dark), shapes = AppShapes) {
            val snackbar = remember { SnackbarHostState() }
            val message = model.message?.let { tr(it.first, it.second) }
            LaunchedEffect(model.message) {
                if (message != null) {
                    snackbar.showSnackbar(message)
                    model.message = null
                }
            }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
                if (it != null) model.import(it)
            }
            var browsing by remember { mutableStateOf(false) }
            val showTutorial = !settings.tutorialCompleted || settings.replayTutorial
            LaunchedEffect(model.open) { if (model.open != null) browsing = false }

            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize()) {
                    val open = model.open
                    val elsewhere = { picker.launch(arrayOf("application/pdf")) }
                    when {
                        open != null -> Reader(model, open, dark)
                        model.table != null -> TableScreen(model, model.table!!)
                        model.showTools -> ToolsScreen(model)
                        browsing -> DeviceFiles(model, { browsing = false }, elsewhere)
                        else -> Home(model, dark, { browsing = true }, elsewhere)
                    }

                    if (open == null && !model.scanning) model.scan?.let { ScanScreen(model, it) }
                    if (open == null && model.scanning) ScanCamera(model)

                    if (model.about && !showTutorial) About(model, dark) { model.about = false }

                    if (showTutorial) {
                        VisualTutorial(dark) {
                            settings.tutorialCompleted = true
                            settings.replayTutorial = false
                            model.about = false
                        }
                    }

                    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 84.dp))
                    SavedPop(model.done, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp)) { model.done = null }

                    model.passwordRequest?.let { PasswordDialog(model, it) }

                    if (model.busy) {
                        Box(
                            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).pointerInput(Unit) {
                                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
                            },
                            contentAlignment = Alignment.Center,
                        ) { Working(model.progress) }
                    }
                }
            }
        }
    }
}

/** What is shown while a job runs: how much is done when that is known, and after a while how long it has taken. */
@Composable
private fun Working(progress: Float?) {
    var seconds by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        val start = System.currentTimeMillis()
        while (true) {
            kotlinx.coroutines.delay(1000)
            seconds = ((System.currentTimeMillis() - start) / 1000).toInt()
        }
    }
    val time = "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (progress == null) {
            CircularProgressIndicator()
            if (seconds >= 8) Text(tr("Still working… ", "ما زال العمل جارياً… ") + time, color = Color.White)
        } else {
            LinearProgressIndicator(progress = { progress }, Modifier.width(240.dp).height(8.dp))
            Text("${(progress * 100).toInt()}%", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (seconds >= 8) Text(tr("Time so far: ", "الوقت المنقضي: ") + time, color = Color.White, fontSize = 13.sp)
        }
    }
}

@Composable
private fun PasswordDialog(model: AppViewModel, request: PasswordRequest) {
    var password by remember(request) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { model.passwordRequest = null },
        confirmButton = {
            TextButton(onClick = { model.unlock(password) }, enabled = password.isNotEmpty()) { Text(tr("Open", "فتح")) }
        },
        dismissButton = { TextButton(onClick = { model.passwordRequest = null }) { Text(tr("Cancel", "إلغاء")) } },
        title = { Text(request.book.name) },
        text = {
            Column {
                Text(
                    if (request.wrong) tr("Wrong password. Try again.", "كلمة المرور خاطئة. حاول مرة أخرى.")
                    else tr("This PDF is locked. Enter the password.", "هذا الملف محمي بكلمة مرور. اكتبها.")
                )
                OutlinedTextField(
                    password, { password = it }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
    )
}
