package app.inkpdf.ui

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import app.inkpdf.data.FolderBackup
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import app.inkpdf.model.BarOrder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedButton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import app.inkpdf.AppViewModel
import app.inkpdf.BuildConfig
import app.inkpdf.R

/** Who made the app, its options and how to use it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun About(model: AppViewModel, dark: Boolean, close: () -> Unit) {
    val settings = model.settings
    BackHandler(onBack = close)
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) model.backUp(it)
    }
    val loader = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) model.restoreBackup(it)
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Centered(READABLE_WIDTH, Modifier.safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = close) { Icon(InkIcons.Back, tr("Close about", "إغلاق")) }
                Text(tr("Settings and about", "الإعدادات وعن التطبيق"), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            LazyColumn(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Image(painterResource(if (dark) R.drawable.logo_stacked_night else R.drawable.logo_stacked_day), "JoyfulNotes", Modifier.height(110.dp))
                    Text(tr("Version ", "الإصدار ") + BuildConfig.VERSION_NAME, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                item {
                    Heading(tr("Who is behind it", "من وراء التطبيق"))
                    Text("AlSayedAzzam", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(tr("Creator. The human behind the project.", "صاحب المشروع ومن يقف وراءه."))
                    Text("Claude", Modifier.padding(top = 8.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(tr("Partner. An AI made by Anthropic that builds it with him.", "الشريك. ذكاء اصطناعي من Anthropic يبني التطبيق معه."))
                }
                item {
                    Heading(tr("Appearance", "المظهر"))
                    Text(
                        tr("Choose the app language and how its colours follow your device.", "اختر لغة التطبيق وطريقة توافق ألوانه مع جهازك."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                    Option(tr("Arabic", "العربية"), settings.arabic) { settings.arabic = it }
                    Text(tr("Theme", "سمة التطبيق"), Modifier.padding(top = 4.dp), fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "system" to tr("System", "حسب الجهاز"),
                            "light" to tr("Light", "فاتح"),
                            "dark" to tr("Dark", "داكن"),
                        ).forEach { (value, label) ->
                            FilterChip(settings.theme == value, { settings.theme = value }, { Text(label) })
                        }
                    }
                    Shades(tr("Colours in light mode", "ألوان الوضع الفاتح"), LIGHT_SHADES, settings.lightLook) {
                        settings.lightLook = it
                        // Choosing a look for the other mode switches to it, so it can be seen.
                        if (dark) settings.theme = "light"
                    }
                    Shades(tr("Colours in dark mode", "ألوان الوضع الداكن"), DARK_SHADES, settings.darkLook) {
                        settings.darkLook = it
                        if (!dark) settings.theme = "dark"
                    }
                }
                item {
                    Heading(tr("Bottom bar order", "ترتيب الشريط السفلي"))
                    Text(tr("Move a tool towards the start or the end of the bar.", "انقل الأداة نحو بداية الشريط أو نهايته."), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    val order = BarOrder.read(settings.toolOrder)
                    var moved by remember { mutableStateOf<String?>(null) }
                    BarPreview(order, moved)
                    order.forEachIndexed { i, id ->
                        val tool = barTool(id)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(tool.first, null, Modifier.size(20.dp))
                            Text(tool.second, Modifier.weight(1f).padding(start = 12.dp))
                            val earlier = tr("Move earlier: ", "قدّم: ") + tool.second
                            val later = tr("Move later: ", "أخّر: ") + tool.second
                            IconButton(onClick = {
                                moved = id
                                settings.toolOrder = BarOrder.move(settings.toolOrder, id, -1)
                            }, enabled = i > 0) {
                                Icon(InkIcons.Up, earlier)
                            }
                            IconButton(onClick = {
                                moved = id
                                settings.toolOrder = BarOrder.move(settings.toolOrder, id, 1)
                            }, enabled = i < order.lastIndex) {
                                Icon(InkIcons.Down, later)
                            }
                        }
                    }
                    if (order != BarOrder.DEFAULT) androidx.compose.material3.TextButton({ settings.toolOrder = "" }) {
                        Text(tr("Reset order", "إعادة الترتيب الأصلي"))
                    }
                }
                item {
                    Heading(tr("Room for the page", "مساحة الصفحة"))
                    Option(tr("Hide the top bar (Back and Menu float in the corners)", "إخفاء الشريط العلوي (يظهر زرا الرجوع والقائمة في الزاويتين)"), settings.hideTopBar) { settings.hideTopBar = it }
                    Option(tr("Floating bottom bar", "شريط سفلي عائم"), settings.floatingBar) { settings.floatingBar = it }
                    Option(tr("Short pen bar", "شريط أقلام قصير"), settings.shortPenBar) { settings.shortPenBar = it }
                    Option(tr("Short page bar (swipe and fit move to Menu)", "شريط صفحات قصير (السحب والملاءمة في القائمة)"), settings.shortPageBar) { settings.shortPageBar = it }
                    Option(tr("Tabs: keep several books open along the top", "التبويبات: إبقاء عدة كتب مفتوحة في الأعلى"), settings.multiTabs) { settings.multiTabs = it }
                    Option(tr("Fade floating bars while drawing", "إخفات الأشرطة العائمة أثناء الرسم"), settings.fadeBars) { settings.fadeBars = it }
                }
                item {
                    Heading(tr("Paper colour", "لون الورق"))
                    Text(
                        tr("Softens the white of the page. Your ink and exports keep their colours.", "يخفف بياض الصفحة. ألوان حبرك والملفات المصدّرة لا تتغير."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "WHITE" to tr("White", "أبيض"), "SEPIA" to tr("Sepia", "بني فاتح"), "GREY" to tr("Grey", "رمادي"),
                            "NIGHT" to tr("Night", "ليلي"),
                        )
                            .forEach { (value, label) -> FilterChip(settings.pageTone == value, { settings.pageTone = value }, { Text(label) }) }
                    }
                }
                item {
                    Heading(tr("Reading and navigation", "القراءة والتنقل"))
                    Option(tr("Full screen", "ملء الشاشة"), settings.fullScreen) { settings.fullScreen = it }
                    Option(tr("Palm guard", "حماية راحة اليد"), settings.palmGuard) { settings.palmGuard = it }
                    Option(tr("Finger tap undo and redo", "التراجع بنقر الأصابع"), settings.fingerUndo) { settings.fingerUndo = it }
                    Option(tr("Zoom out in full screen", "تصغير الصفحة في ملء الشاشة"), settings.zoomOut) { settings.zoomOut = it }
                    Option(tr("Lock zoom when zoomed", "قفل التكبير"), settings.zoomLock) { settings.zoomLock = it }
                }
                item {
                    Heading(tr("Writing and touch", "الكتابة واللمس"))
                    Option(tr("Write with the pen only; fingers scroll", "الكتابة بالقلم فقط، والأصابع للتمرير"), settings.penOnly) { settings.penOnly = it }
                    Option(tr("Hold to snap shapes", "تثبيت الأشكال بالضغط المطول"), settings.holdToSnap) { settings.holdToSnap = it }
                    Option(tr("Low-latency ink", "رسم منخفض التأخير"), settings.lowLatency) { settings.lowLatency = it }
                    Amount(tr("Smoothing", "التنعيم"), settings.smoothing, 0f..100f) { settings.smoothing = it }
                }
                item {
                    Heading(tr("Delete button", "زر المسح"))
                    Text(
                        tr("Used on the calculator and the number pads.", "يظهر في الآلة الحاسبة ولوحات الأرقام."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                        DeleteChoice(InkIcons.Backspace, tr("Key", "مفتاح"), !settings.deleteBin) { settings.deleteBin = false }
                        DeleteChoice(InkIcons.Trash, tr("Bin", "سلة"), settings.deleteBin) { settings.deleteBin = true }
                    }
                }
                item {
                    Heading(tr("Page background", "خلفية الصفحة"))
                    Text(tr("Choose a guide to help keep your writing aligned.", "اختر دليلاً لمساعدة كتابتك على الانتظام."), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "OFF" to tr("Off", "بدون"), "LINES" to tr("Lines", "سطور"),
                            "GRID" to tr("Grid", "مربعات"), "DOTS" to tr("Dots", "نقاط"),
                        ).forEach { (value, label) -> FilterChip(settings.grid == value, { settings.grid = value }, { Text(label) }) }
                    }
                }
                // Restoring replaces saved data, so it is offered only when no book is open.
                if (model.open == null) item {
                    Heading(tr("Backup and updates", "النسخ الاحتياطي والتحديث"))
                    val folder = settings.backupFolder
                    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
                        if (it != null) model.chooseBackupFolder(it)
                    }
                    Text(
                        when {
                            folder.isEmpty() -> tr("Choose a folder and a copy of your drawings and tables is saved there each time you leave the app. The PDFs you added are not in it.", "اختر مجلداً لتُحفظ فيه نسخة من رسوماتك وجداولك كلما غادرت التطبيق. ملفات PDF التي أضفتها ليست ضمنها.")
                            settings.backupFailed -> tr("The last automatic backup failed. Choose the folder again.", "فشل آخر نسخ تلقائي. اختر المجلد من جديد.")
                            else -> tr("Automatic backup is on, in: ", "النسخ التلقائي يعمل في: ") + FolderBackup.label(folder)
                        },
                        color = if (settings.backupFailed && folder.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    OutlinedButton(onClick = { chooser.launch(null) }, Modifier.fillMaxWidth()) {
                        Text(if (folder.isEmpty()) tr("Choose a backup folder", "اختر مجلد النسخ") else tr("Change folder", "تغيير المجلد"))
                    }
                    if (folder.isNotEmpty()) androidx.compose.material3.TextButton({ settings.backupFolder = ""; settings.backupFailed = false }) {
                        Text(tr("Turn automatic backup off", "إيقاف النسخ التلقائي"))
                    }
                    OutlinedButton(onClick = { saver.launch("joyfulnotes-backup.json") }, Modifier.fillMaxWidth()) {
                        Text(tr("Back up everything", "نسخ احتياطي لكل شيء"))
                    }
                    OutlinedButton(
                        onClick = { loader.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                        Modifier.fillMaxWidth(),
                    ) { Text(tr("Restore a backup", "استعادة نسخة احتياطية")) }
                    val context = androidx.compose.ui.platform.LocalContext.current
                    // The app has no internet access, so new versions are fetched by the browser.
                    OutlinedButton(
                        onClick = {
                            val page = android.net.Uri.parse("https://github.com/JoyfulAs/JoyfulNotes-p/releases/latest")
                            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, page)) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(tr("Get new versions (opens browser)", "تنزيل الإصدارات الجديدة (يفتح المتصفح)"))
                    }
                }
                item {
                    Heading(tr("Tutorial", "شرح الاستخدام"))
                    Text(tr("Take the visual tour again, one step at a time.", "أعد الجولة المرئية خطوة بخطوة."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    androidx.compose.material3.Button(
                        onClick = { settings.replayTutorial = true; close() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    ) { Text(tr("Replay visual tutorial", "إعادة الشرح المرئي")) }
                }
                item { Text("") }
            }
        }
        }
    }
}

/** One of the two delete buttons, drawn in the orange it has on the calculator. */
@Composable
private fun RowScope.DeleteChoice(icon: ImageVector, name: String, on: Boolean, choose: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).selectable(on, role = Role.RadioButton, onClick = choose),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(CLEAR)
                .border(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.onBackground else Color.Transparent, RoundedCornerShape(12.dp)),
            Alignment.Center,
        ) { Icon(icon, null, Modifier.size(28.dp), Color.White) }
        Text(name, Modifier.padding(vertical = 4.dp), fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
    }
}

/** The looks of one mode, each shown as a slip of its own paper with its ink and pen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Shades(title: String, shades: List<Shade>, chosen: String, choose: (String) -> Unit) {
    Text(title, Modifier.padding(top = 8.dp, bottom = 6.dp), fontWeight = FontWeight.Medium)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shades.forEach { shade ->
            val on = shade.id == chosen
            val own = shade.colors
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .selectable(on, role = Role.RadioButton) { choose(shade.id) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(12.dp)).background(own.background)
                        .border(
                            if (on) 3.dp else 1.dp,
                            if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(12.dp),
                        ).padding(12.dp),
                    Arrangement.spacedBy(7.dp),
                ) {
                    Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(CircleShape).background(own.onBackground))
                    Box(Modifier.fillMaxWidth(0.55f).height(5.dp).clip(CircleShape).background(own.onSurfaceVariant))
                    Box(Modifier.width(32.dp).height(12.dp).clip(CircleShape).background(own.primary))
                }
                Text(
                    tr(shade.english, shade.arabic), Modifier.padding(vertical = 4.dp), fontSize = 12.sp, maxLines = 1,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.padding(top = 8.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Option(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = change)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = null)
    }
}

/** The bottom bar as it will look, under a slip of page. The tool just moved is lit up. */
@Composable
private fun BarPreview(order: List<String>, moved: String?) {
    val colors = MaterialTheme.colorScheme
    val tools = order.map { it to barTool(it) }
    val said = tr("Bar preview: ", "معاينة الشريط: ") + tools.joinToString { it.second.second }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 10.dp).clip(RoundedCornerShape(16.dp))
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            // One description for the whole picture, so its tools are not mistaken for the real ones.
            .clearAndSetSemantics { contentDescription = said },
    ) {
        Column(
            Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(7.dp),
        ) {
            listOf(0.92f, 0.78f, 0.86f).forEach {
                Box(Modifier.fillMaxWidth(it).height(5.dp).clip(CircleShape).background(Color(0xFFD9DCE3)))
            }
        }
        Row(Modifier.fillMaxWidth().background(colors.background).padding(horizontal = 4.dp, vertical = 2.dp)) {
            tools.forEach { (id, tool) ->
                val lit = id == moved
                Column(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (lit) colors.primaryContainer else Color.Transparent),
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    Icon(tool.first, null, Modifier.size(20.dp), if (lit) colors.onPrimaryContainer else colors.onSurfaceVariant)
                    Text(
                        tool.second, fontSize = 8.sp, maxLines = 1, softWrap = false,
                        color = if (lit) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
