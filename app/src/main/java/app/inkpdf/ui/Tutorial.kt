package app.inkpdf.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.R

private typealias Words = Pair<String, String>

private class Feature(val icon: ImageVector, val name: Words, val how: Words)

private class Lesson(
    val tag: Words,
    val title: Words,
    val body: Words,
    val icons: List<ImageVector>,
    val features: List<Feature>,
)

private fun f(icon: ImageVector, en: String, ar: String, howEn: String, howAr: String) =
    Feature(icon, en to ar, howEn to howAr)

private val I = InkIcons

private val LESSONS = listOf(
    Lesson(
        "WELCOME" to "أهلاً", "Meet JoyfulNotes" to "تعرّف على JoyfulNotes",
        "Read, write on and organise your PDFs in one place. This short tour shows you everything it can do." to
            "اقرأ ملفات PDF واكتب عليها ونظمها في مكان واحد. هذه الجولة القصيرة تريك كل ما يقدمه.",
        emptyList(),
        listOf(
            f(I.Read, "Read", "اقرأ", "Comfortable reading, the way you like it", "قراءة مريحة بالطريقة التي تحبها"),
            f(I.Pen, "Write", "اكتب", "Ink, highlights, notes and signatures", "حبر وتظليل وملاحظات وتوقيعات"),
            f(I.Pages, "Organise", "نظّم", "Your library, your pages, your bookmarks", "مكتبتك وصفحاتك وعلاماتك"),
        ),
    ),
    Lesson(
        "LIBRARY" to "المكتبة", "Every book in its place" to "كل كتاب في مكانه",
        "Tap + to add a PDF. JoyfulNotes remembers where you stopped in each one." to
            "اضغط + لإضافة ملف. يتذكر التطبيق أين توقفت في كل كتاب.",
        listOf(I.File, I.Home, I.Star),
        listOf(
            f(I.Add, "Open from anywhere", "افتح من أي مكان", "Your device, the cloud or another app", "جهازك أو السحابة أو تطبيق آخر"),
            f(I.Right, "Continue reading", "تابع القراءة", "Resume on the exact page you left", "استأنف من نفس الصفحة"),
            f(I.Search, "Search and sort", "بحث وترتيب", "By recent, name, size or progress, as a list or covers", "بالأحدث أو الاسم أو الحجم أو التقدم، قائمة أو أغلفة"),
            f(I.Star, "Stars and folders", "تمييز ومجلدات", "Star, rename or file a book from its options", "ميّز الكتاب أو سمّه أو ضعه في مجلد من خياراته"),
            f(I.Check, "Study streak", "سجل الدراسة", "See today's minutes, pages and your day streak", "دقائق اليوم وصفحاته وأيامك المتتالية"),
        ),
    ),
    Lesson(
        "READING" to "القراءة", "Read your way" to "اقرأ على راحتك",
        "The bar above the tools controls how pages move and fit." to
            "الشريط فوق الأدوات يتحكم في حركة الصفحات ومقاسها.",
        listOf(I.Scroll, I.Read, I.Swipe),
        listOf(
            f(I.Swipe, "Scroll or swipe", "تمرير أو سحب", "Each book remembers which one you use", "كل كتاب يتذكر طريقتك"),
            f(I.FitWidth, "Fit and zoom", "مقاس وتكبير", "Fit width or page, pinch to zoom, lock the zoom", "ملاءمة العرض أو الصفحة، تكبير بإصبعين، قفل التكبير"),
            f(I.FitPage, "One or two pages", "صفحة أو صفحتان", "Show pages side by side", "اعرض الصفحات متجاورة"),
            f(I.Back, "Jump and come back", "انتقل وارجع", "Type a page number or drag the scroll bar, then tap back", "اكتب رقم صفحة أو اسحب شريط التنقل، ثم ارجع"),
            f(I.Left, "Right-to-left books", "كتب من اليمين لليسار", "Set the book direction under Pages", "حدد اتجاه الكتاب من قائمة الصفحات"),
            f(I.Full, "Full screen", "ملء الشاشة", "Hide every control until you want it", "أخفِ كل الأدوات حتى تحتاجها"),
            f(I.Lock, "Locked PDFs", "ملفات محمية", "Password-protected files open too", "الملفات المحمية بكلمة مرور تفتح أيضاً"),
        ),
    ),
    Lesson(
        "PENS" to "الأقلام", "Write like on paper" to "اكتب كأنه ورق",
        "Tap Pen to write. Everything saves by itself. New note can also make a table." to
            "اضغط قلم لتكتب. كل شيء يُحفظ تلقائياً. ويمكن لملاحظة جديدة أن تكون جدولاً.",
        listOf(I.Sliders, I.Pen, I.Check),
        listOf(
            f(I.Pen, "Five pens", "خمسة أقلام", "Ballpoint, fountain, calligraphy, brush and pencil", "جاف وحبر وخط عربي وفرشاة ورصاص"),
            f(I.Theme, "Any colour", "أي لون", "Set width and opacity; hold a bar colour to change it", "اضبط السمك والشفافية؛ اضغط مطولاً على لون لتغييره"),
            f(I.Star, "Presets", "المحفوظات", "Save the pens you love and switch in one tap", "احفظ أقلامك المفضلة وبدّل بلمسة"),
            f(I.Select, "Perfect shapes", "أشكال دقيقة", "Hold at the end of a stroke to snap it, or straighten lines", "اثبت في نهاية الخط ليتحول لشكل، أو قوّم الخطوط"),
            f(I.FitWidth, "Ruler and grid", "مسطرة وشبكة", "Draw along a ruler, or show lines, squares or dots", "ارسم على المسطرة، أو أظهر سطوراً أو مربعات أو نقاطاً"),
            f(I.Sliders, "Smoothing", "تنعيم", "Choose how much your handwriting is steadied", "اختر مقدار تنعيم خط يدك"),
        ),
    ),
    Lesson(
        "STUDY" to "المذاكرة", "Highlight and self-test" to "ظلّل واختبر نفسك",
        "Mark what matters, then hide it and see if you remember it." to
            "حدد المهم، ثم أخفِه واختبر إن كنت تتذكره.",
        listOf(I.Eye, I.Highlight, I.EyeOff),
        listOf(
            f(I.Highlight, "Highlighters", "أقلام تظليل", "Round or chisel tip, any colour and opacity", "رأس عادي أو مشطوف، بأي لون وشفافية"),
            f(I.Down, "Underline and strike", "تسطير وشطب", "Switch the highlighter style", "بدّل نمط قلم التظليل"),
            f(I.ListAll, "Snap to text", "التصاق بالنص", "Highlights line up with the words", "التظليل يصطف مع الكلمات"),
            f(I.EyeOff, "Tape", "الشريط", "Cover an answer, tap to peel it, tap again to cover it", "غطِّ الإجابة، اضغط لكشفها، واضغط ثانية لتغطيتها"),
            f(I.Quiz, "Test yourself", "اختبر نفسك", "Menu, More, Self-test. Say Knew it or Didn't know: the tape turns green or red, then review only the misses", "القائمة ثم المزيد ثم «اختبر نفسك». قل عرفتها أو لم أعرفها: يصير الشريط أخضر أو أحمر، ثم راجع ما فاتك فقط"),
        ),
    ),
    Lesson(
        "TABLES" to "الجداول", "Lists that add themselves up" to "قوائم تجمع نفسها",
        "Tap New note, then Table. A short walk-through shows you round the first time, and again from the three dots: Show me how." to
            "اضغط ملاحظة جديدة ثم جدول. يظهر شرح قصير أول مرة، ويمكن إعادته من النقاط الثلاث: «أرني كيف».",
        listOf(I.Grid, I.Check, I.ListAll),
        listOf(
            f(I.Right, "Row after row", "صف بعد صف", "In the row form, Next on the keyboard moves down and Add another starts a new row", "في نموذج الصف ينقلك «التالي» للخانة التالية، و«أضف آخر» يبدأ صفاً جديداً"),
            f(I.Add, "Totals", "المجاميع", "Number columns are added up at the bottom, and in each group. No formulas", "أعمدة الأرقام تُجمع في الأسفل وفي كل مجموعة، دون معادلات"),
            f(I.Text, "Your own titles", "عناوينك أنت", "Tap a column title to rename it. In cards: the three dots", "اضغط عنوان العمود لتغييره. في البطاقات: من النقاط الثلاث"),
            f(I.Palette, "Your own colour", "لونك أنت", "Hold any part of the table to change its colour. Preview shows the printed pages", "اضغط مطولاً على أي جزء من الجدول لتغيير لونه. «معاينة» تُظهر الصفحات المطبوعة"),
            f(I.Check, "Tick it off", "علّم ما انتهى", "Tick a task and a pen stroke crosses it out", "علّم المهمة فيشطبها خط قلم"),
            f(I.Star, "Due reminders", "تذكير بالمواعيد", "Turn on Remind me on due dates. You are told around 9 in the morning", "فعّل «ذكّرني بالمواعيد». يصلك التذكير نحو التاسعة صباحاً"),
        ),
    ),
    Lesson(
        "EDITING" to "التعديل", "Change your mind" to "غيّر رأيك",
        "Nothing you draw is final." to "لا شيء ترسمه نهائي.",
        listOf(I.Undo, I.Erase, I.Redo),
        listOf(
            f(I.Erase, "Eraser", "الممحاة", "Remove a whole line or only the part you rub", "امسح الخط كاملاً أو الجزء الذي تلمسه فقط"),
            f(I.Undo, "Undo and redo", "تراجع وإعادة", "Use the buttons, or tap with two fingers to undo and three to redo. A pen's side button erases", "بالأزرار، أو انقر بإصبعين للتراجع وبثلاثة للإعادة"),
            f(I.Select, "Select", "تحديد", "Move, resize, turn, recolour or delete ink and typed text. Turn with two fingers or the handle on top", "حرّك الحبر والنص المكتوب أو غيّر حجمه أو أدره أو لوّنه أو احذفه. أدره بإصبعين أو بالمقبض العلوي"),
            f(I.Eye, "Show or hide ink", "إظهار وإخفاء", "See the clean page, your ink, or highlights only", "شاهد الصفحة نظيفة أو حبرك أو التظليل فقط"),
            f(I.Check, "Short hints", "تلميحات قصيرة", "The hidden gestures are explained once, when you first need them", "تُشرح الإيماءات المخفية مرة واحدة عند أول حاجة إليها"),
            f(I.Read, "Palm guard", "حماية راحة اليد", "Rest your hand on the screen while you write", "أرح يدك على الشاشة وأنت تكتب"),
        ),
    ),
    Lesson(
        "NOTES" to "الملاحظات", "More than ink" to "أكثر من حبر",
        "Tap Type, then tap the page where the words belong." to "اضغط كتابة، ثم اضغط مكان الكلام على الصفحة.",
        listOf(I.ListAll, I.Note, I.Check),
        listOf(
            f(I.File, "Text boxes", "مربعات نص", "Type straight onto the page, with lists and styles", "اكتب على الصفحة مباشرة بقوائم وتنسيقات"),
            f(I.Add, "More paper", "ورق أكثر", "At the end of a note, tap New page. Choose blank, lined, grid or dots", "في آخر الملاحظة اضغط صفحة جديدة. اختر فارغة أو مسطرة أو مربعات أو نقاط"),
            f(I.ListAll, "Fonts", "الخطوط", "While typing, tap Fonts: Cairo, Kufi, Edu hand or Playfair", "أثناء الكتابة اضغط الخطوط: القاهرة أو كوفي أو خط اليد أو Playfair"),
            f(I.FitWidth, "Close-up while typing", "تكبير أثناء الكتابة", "The view zooms to your text box and keeps it above the keyboard", "تقترب الشاشة من مربع الكتابة وتبقيه فوق لوحة المفاتيح"),
            f(I.Pen, "Signatures", "توقيعات", "Sign once and reuse it", "وقّع مرة واستخدمه دائماً"),
            f(I.Up, "Voice notes", "ملاحظات صوتية", "Record an explanation and play it back", "سجّل شرحاً واسمعه لاحقاً"),
            f(I.Check, "PDF forms", "نماذج PDF", "Tap a field to fill it in or tick it", "اضغط الخانة لتملأها أو تحددها"),
        ),
    ),
    Lesson(
        "TEXT" to "النص", "Work with the words" to "تعامل مع النص",
        "Search is in the top bar. The rest is in the menu or appears when you select text." to
            "البحث في الشريط العلوي. والباقي في القائمة أو يظهر عند تحديد النص.",
        listOf(I.File, I.Search, I.ListAll),
        listOf(
            f(I.Search, "Search", "بحث", "Find every match in the document", "اعثر على كل النتائج في الملف"),
            f(I.Select, "Copy and listen", "نسخ واستماع", "Select text to copy it or hear it read", "حدد النص لتنسخه أو تستمع إليه"),
            f(I.Up, "Read aloud", "قراءة بصوت", "Listen to the page", "استمع إلى الصفحة"),
            f(I.Search, "Read scanned pages", "قراءة الصفحات الممسوحة", "In Text view, a scanned page can be read into words you can copy. Arabic and English", "في العرض النصي يمكن تحويل الصفحة الممسوحة إلى كلمات قابلة للنسخ، بالعربية والإنجليزية"),
            f(I.ListAll, "Text view", "عرض نصي", "Read a page as clean, plain text", "اقرأ الصفحة كنص نظيف"),
            f(I.Swipe, "Reading line", "سطر القراءة", "A guide that keeps your eyes on the right line", "دليل يبقي عينك على السطر الصحيح"),
            f(I.Full, "Pin and capture", "تثبيت والتقاط", "Pin part of a page, or copy an area as an image", "ثبّت جزءاً من الصفحة، أو انسخ منطقة كصورة"),
        ),
    ),
    Lesson(
        "NAVIGATION" to "التنقل", "Never lose a page" to "لا تضيع أي صفحة",
        "Tap Pages in the toolbar to see the whole book at a glance." to
            "اضغط الصفحات في شريط الأدوات لترى الكتاب كله.",
        listOf(I.ListAll, I.Pages, I.Star),
        listOf(
            f(I.Pages, "Second PDF", "ملف ثانٍ", "A second file in a floating window. Use tools here moves every tool onto it", "ملف آخر في نافذة عائمة. «استخدم الأدوات هنا» ينقل كل الأدوات إليه"),
            f(I.Crop, "Send a piece across", "أرسل قطعة للملف الآخر", "With two files open, copy an area and choose Put on the other file", "والملفان مفتوحان، انسخ منطقة واختر «ضعها على الملف الآخر»"),
            f(I.Minimize, "One window at a time", "نافذة واحدة", "Opening the calculator, second PDF or a pin minimizes the other, after asking", "فتح الآلة الحاسبة أو الملف الثاني أو الجزء المثبت يطوي الآخر بعد سؤالك"),
            f(I.File, "Tabs", "تبويبات", "Switch them on in Settings to move between open books along the top", "فعّلها من الإعدادات للتنقل بين الكتب المفتوحة من الأعلى"),
            f(I.Grid, "Thumbnails", "مصغرات", "Four to a row. Tap one to go there", "أربع صفحات في الصف. اضغط واحدة للانتقال"),
            f(I.ListAll, "Contents", "المحتويات", "Open chapters from the PDF's own contents", "افتح الفصول من فهرس الملف"),
            f(I.Star, "Bookmarks", "العلامات", "Mark pages and give them names", "علّم الصفحات وسمّها"),
            f(I.Swipe, "Reading direction", "اتجاه القراءة", "One button: left to right or right to left", "زر واحد: من اليسار أو من اليمين"),
        ),
    ),
    Lesson(
        "PAGE EDITOR" to "محرر الصفحات", "Shape the document" to "رتّب ملفك",
        "Go to Pages, then Edit pages. Your ink and notes follow their page." to
            "افتح الصفحات ثم تحرير الصفحات. حبرك وملاحظاتك تنتقل مع صفحتها.",
        listOf(I.Add, I.Pages, I.Redo),
        listOf(
            f(I.Add, "Add pages", "إضافة صفحات", "Blank, lined, or pages from another PDF", "فارغة أو مسطرة أو من ملف PDF آخر"),
            f(I.Redo, "Tap, then act", "اضغط ثم نفّذ", "Choose a page: the arrows move it, the buttons along the bottom turn or add", "اختر صفحة: الأسهم تنقلها، والأزرار بالأسفل تديرها أو تضيف"),
            f(I.Swipe, "Reorder", "إعادة ترتيب", "Hold a page and drag it to a new spot", "اضغط مطولاً على صفحة واسحبها لمكان جديد"),
            f(I.Lock, "Safe delete", "حذف آمن", "Delete pages you added. Original pages are protected", "احذف الصفحات التي أضفتها. الصفحات الأصلية محمية"),
        ),
    ),
    Lesson(
        "SCAN" to "المسح", "Paper to PDF" to "من الورق إلى PDF",
        "Open PDF tools to scan paper or turn pictures into a PDF. It all happens on your phone." to
            "افتح أدوات PDF لمسح الورق أو تحويل الصور إلى ملف. كل ذلك يتم على هاتفك.",
        listOf(I.Crop, I.Camera, I.File),
        listOf(
            f(I.Camera, "Live page outline", "تحديد مباشر للصفحة", "Scan to PDF outlines the page as you aim. Hold still and it takes the picture; a blurred one is taken again", "المسح إلى PDF يحدد الصفحة وأنت توجّه الكاميرا. ثبّت الهاتف ليلتقطها، وتُعاد الصورة غير الواضحة"),
            f(I.Search, "Check it can be read", "تأكد من وضوحها", "Pinch or double tap a page before saving, and tap Retake if it is not sharp", "قرّب الصفحة قبل الحفظ، واضغط إعادة إن لم تكن واضحة"),
            f(I.Add, "Many pages", "صفحات كثيرة", "Keep turning pages, then tap Done", "تابع تقليب الصفحات ثم اضغط تم"),
            f(I.Crop, "Fix the corners", "ضبط الأركان", "Drag the four corners with a magnifier to guide you, turn, reorder and pick a look", "اسحب الأركان الأربعة بمساعدة المكبّر ودوّر ورتّب واختر المظهر"),
            f(I.Swipe, "Images to PDF", "صور إلى PDF", "Tap a page to see it large, swipe through them all, and cut or turn any right there", "اضغط صفحة لتكبيرها وقلّب بينها وعدّل ما تشاء قبل الإنشاء"),
        ),
    ),
    Lesson(
        "EXPORT AND BACKUP" to "التصدير والنسخ", "Your work stays yours" to "عملك يبقى لك",
        "Share a finished copy, and keep a backup of your marks." to
            "شارك نسخة جاهزة، واحتفظ بنسخة احتياطية من علاماتك.",
        listOf(I.Upload, I.Export, I.Lock),
        listOf(
            f(I.Export, "Export with ink", "تصدير مع الحبر", "All pages or only the ones you marked", "كل الصفحات أو المكتوب عليها فقط"),
            f(I.Upload, "Share or save", "مشاركة أو حفظ", "Send it to an app or save it to a folder", "أرسله لتطبيق أو احفظه في مجلد"),
            f(I.File, "Original untouched", "الأصل لا يتغير", "Your source PDF is never modified", "ملفك الأصلي لا يُعدّل أبداً"),
            f(I.File, "PDF tools", "أدوات PDF", "Compress shows how far it has got, and the size before and after, and never changes your text", "الضغط يعرض نسبة ما تم، والحجم قبل وبعد، ولا يغيّر نصك"),
            f(I.Export, "Kept on your phone", "محفوظ على هاتفك", "A PDF from the cloud, mail or chat is saved with your ink in Documents/JoyfulNotes on Android 10+, or the app’s Documents folder on older versions", "ملف PDF من السحابة أو البريد أو المحادثات يُحفظ بكتابتك في Documents/JoyfulNotes على Android 10 أو أحدث، أو في مجلد Documents الخاص بالتطبيق على الإصدارات الأقدم"),
            f(I.History, "Automatic backup", "نسخ تلقائي", "Pick a folder once and your ink is copied there when you leave the app", "اختر مجلداً مرة واحدة فيُنسخ حبرك إليه عند مغادرة التطبيق"),
            f(I.Lock, "Backup and restore", "نسخ واستعادة", "In Settings. PDFs are not inside the backup, so keep those too", "من الإعدادات. الملفات نفسها ليست داخل النسخة، فاحتفظ بها"),
        ),
    ),
    Lesson(
        "CALCULATOR" to "الآلة الحاسبة", "Maths at hand" to "الرياضيات بين يديك",
        "A scientific calculator that floats over your book. Open it from the three dots; the page stays where it was." to
            "آلة حاسبة علمية تطفو فوق كتابك. افتحها من النقاط الثلاث، وتبقى صفحتك كما هي.",
        listOf(I.Calculator, I.Lines, I.Check),
        listOf(
            f(I.Calculator, "Scientific keys", "أزرار علمية", "Fractions and roots drawn as in your book. SHIFT and ALPHA give the yellow and purple words; make it larger for every key", "الكسور والجذور مرسومة كما في كتابك. SHIFT و ALPHA للكلمات الصفراء والبنفسجية، وكبّرها لتظهر كل الأزرار"),
            f(I.Lines, "Graphs", "الرسم البياني", "Draw f(x) and g(x), find zeros, turning points, slopes and areas", "ارسم الدالتين وأوجد الأصفار ونقاط الانقلاب والميل والمساحة"),
            f(I.ListAll, "Equations and matrices", "المعادلات والمصفوفات", "Up to four unknowns, roots up to x⁴, determinants, inverses and vectors", "حتى أربعة مجاهيل وجذور حتى x⁴ ومحددات ومعكوس ومتجهات"),
            f(I.Grid, "Statistics and units", "الإحصاء والوحدات", "Mean, deviation, straight-line fit, unit conversion and constants", "المتوسط والانحراف وخط الانحدار وتحويل الوحدات والثوابت"),
            f(I.Move, "A window you place", "نافذة تضعها أينما تريد", "Drag its top bar, pull its corner to resize, or put it away as a small tab. Its tabs hold graph, convert, solve and statistics", "اسحب شريطها العلوي، واسحب ركنها لتغيير حجمها، أو اطوها. وفي تبويباتها الرسم والتحويل والحل والإحصاء"),
            f(I.Text, "Onto the page", "إلى الصفحة", "Copy a result, or insert it as typed text on your page", "انسخ الناتج أو أدرجه نصاً على صفحتك"),
        ),
    ),
    Lesson(
        "MAKE IT YOURS" to "على ذوقك", "You're ready" to "أنت جاهز",
        "A few last things to set up how you like. You can replay this tour from Settings and about." to
            "أشياء أخيرة تضبطها كما تحب. يمكنك إعادة هذه الجولة من الإعدادات وعن التطبيق.",
        emptyList(),
        listOf(
            f(I.Full, "More room for the page", "مساحة أكبر للصفحة", "In Settings: hide the top bar, or choose short or full floating bars", "من الإعدادات: أخفِ الشريط العلوي، أو اختر أشرطة عائمة قصيرة أو كاملة"),
            f(I.File, "Paper colour", "لون الورق", "White, sepia, grey or night, chosen in Settings", "أبيض أو بني فاتح أو رمادي أو ليلي، من الإعدادات"),
            f(I.Check, "Study log", "سجل المذاكرة", "Tap Study today to see two weeks and start a focus timer", "اضغط المذاكرة اليوم لترى أسبوعين وتبدأ مؤقت التركيز"),
            f(I.Moon, "Light or dark", "فاتح أو داكن", "Follow your phone or pick one. Choose which colours each of the two uses", "حسب هاتفك أو باختيارك، واختر ألوان كل منهما"),
            f(I.Read, "English or Arabic", "عربي أو إنجليزي", "The whole app, right to left included", "التطبيق كله، بما فيه الاتجاه"),
            f(I.Sliders, "Your pen bar", "شريط أقلامك", "Tap the chosen size again to change it; colours and buttons are yours too", "اضغط المقاس المختار مرة أخرى لتغييره، والألوان والأزرار كما تحب"),
            f(I.Swipe, "Bottom bar order", "ترتيب الشريط السفلي", "Put the tools in the order you like, in Settings", "رتّب الأدوات كما تحب من الإعدادات"),
            f(I.More, "Buttons outside the menu", "أزرار خارج القائمة", "Open the three dots, tap More, then hold a button to keep it outside (one at a time)", "افتح النقاط الثلاث، واضغط المزيد، ثم اضغط مطولاً على زر لإبقائه بالخارج (زر واحد)"),
            f(I.Grid, "Your wheel", "دائرتك", "The three dots open six buttons you choose. More shows every tool, and a picker that takes a colour from the page", "النقاط الثلاث تفتح ستة أزرار تختارها، والمزيد يعرض كل الأدوات ومنها التقاط لون من الصفحة"),
            f(I.Pen, "Low-latency ink", "رسم سريع", "Ink that keeps up with your hand", "حبر يواكب حركة يدك"),
        ),
    ),
)

/** Full-screen first-run tour, also replayable from About. */
@Composable
fun VisualTutorial(dark: Boolean, onFinish: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    val last = page == LESSONS.lastIndex
    val logo = painterResource(if (dark) R.drawable.logo_night else R.drawable.logo_day)
    BackHandler(enabled = page > 0) { page-- }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Centered(640.dp, Modifier.safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(logo, "JoyfulNotes", Modifier.height(30.dp))
                Spacer(Modifier.weight(1f))
                if (!last) TextButton(onClick = onFinish) {
                    Text(tr("Skip", "تخطي"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            AnimatedContent(
                page, Modifier.weight(1f),
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
                label = "tutorial",
            ) { shown ->
                val lesson = LESSONS[shown]
                val down = rememberScrollState()
                Column(Modifier.fillMaxSize().fadeEnd(down, false).verticalScroll(down).padding(horizontal = 24.dp)) {
                    Hero(dark, lesson.icons)
                    Spacer(Modifier.height(22.dp))
                    Text(tr(lesson.tag.first, lesson.tag.second), color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(tr(lesson.title.first, lesson.title.second), fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(tr(lesson.body.first, lesson.body.second), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, lineHeight = 22.sp)
                    Spacer(Modifier.height(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        lesson.features.forEach { FeatureRow(it) }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            Column(Modifier.padding(horizontal = 24.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    repeat(LESSONS.size) { i ->
                        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if (i <= page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (page > 0) TextButton(onClick = { page-- }) { Text(tr("Back", "رجوع"), color = MaterialTheme.colorScheme.onSurface) }
                    Text("${page + 1} / ${LESSONS.size}", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Button(
                        onClick = { if (last) onFinish() else page++ },
                        modifier = Modifier.height(48.dp), shape = RoundedCornerShape(16.dp),
                    ) { Text(if (last) tr("Get started", "ابدأ") else tr("Next", "التالي"), fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        }
    }
}

/**
 * Art made from the logo: its outlined page, red blade and dark triangle.
 * Chapters put their own icons on top; the first and last show the full logo.
 */
@Composable
private fun Hero(dark: Boolean, icons: List<ImageVector>) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onBackground
    Box(
        Modifier.fillMaxWidth().height(if (icons.isEmpty()) 220.dp else 168.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val u = size.height / 100f
            // Outlined page, leaning like the left half of the mark.
            val page = Path().apply {
                moveTo(12 * u, 22 * u); lineTo(38 * u, 6 * u); lineTo(38 * u, 80 * u); lineTo(12 * u, 96 * u); close()
            }
            drawPath(page, ink.copy(alpha = 0.10f), style = Stroke(3.5f * u, pathEffect = PathEffect.cornerPathEffect(8 * u)))
            translate(left = size.width - 72 * u) {
                val blade = Path().apply {
                    moveTo(8 * u, -4 * u); lineTo(66 * u, 27 * u); lineTo(66 * u, 53 * u); lineTo(8 * u, 29 * u); close()
                }
                drawPath(blade, accent.copy(alpha = 0.16f))
                val play = Path().apply {
                    moveTo(8 * u, 45 * u); lineTo(66 * u, 68 * u); lineTo(8 * u, 100 * u); close()
                }
                drawPath(play, ink.copy(alpha = 0.06f))
            }
            drawRoundRect(accent, Offset(size.width / 2 - 14 * u, size.height - 3 * u), Size(28 * u, 6 * u), CornerRadius(3 * u))
        }
        if (icons.isEmpty()) {
            Image(painterResource(if (dark) R.drawable.logo_stacked_night else R.drawable.logo_stacked_day), null, Modifier.height(160.dp))
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                icons.forEachIndexed { i, icon ->
                    val main = i == 1
                    val shape = RoundedCornerShape(if (main) 26.dp else 18.dp)
                    Box(
                        Modifier.size(if (main) 96.dp else 60.dp)
                            .shadow(if (main) 10.dp else 3.dp, shape)
                            .background(if (main) accent else MaterialTheme.colorScheme.background, shape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, null, Modifier.size(if (main) 46.dp else 27.dp), if (main) Color.White else ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureRow(feature: Feature) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) { Icon(feature.icon, null, Modifier.size(21.dp), MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tr(feature.name.first, feature.name.second), fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(tr(feature.how.first, feature.how.second), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}
