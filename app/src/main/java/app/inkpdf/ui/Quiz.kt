package app.inkpdf.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook

// Darker than the tapes they turn, so white words stay readable on them.
private val YES = Color(0xFF1F7A45)
private val NO = Color(0xFFBC2F2F)

/** The self-test, at the foot of the page: one tape at a time, then the score. */
@Composable
fun QuizPanel(model: AppViewModel, open: OpenBook, state: ViewerState, modifier: Modifier = Modifier) {
    val quiz = open.session.quiz ?: return
    val card = quiz.card
    LaunchedEffect(card) {
        if (card != null) {
            val tape = card.find(model.marksOf(card.page))
            // A tape that has since been rubbed out is passed over.
            if (tape == null) open.session.quiz = quiz.copy(at = quiz.at + 1, shown = false)
            else state.show(card.page, tape.bounds)
        }
    }
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.widthIn(max = 420.dp).fillMaxWidth(), RoundedCornerShape(18.dp),
        color = colors.surfaceContainerHigh, shadowElevation = 8.dp,
    ) {
        Column(
            Modifier.animateContentSize(tween(180, easing = EaseOut)).padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        quiz.done -> tr("Finished", "انتهى الاختبار")
                        quiz.missesOnly -> tr("Missed tape ", "الشريط الفائت ") + "${quiz.at + 1} / ${quiz.cards.size}"
                        else -> tr("Tape ", "الشريط ") + "${quiz.at + 1} / ${quiz.cards.size}"
                    },
                    Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = { model.endQuiz() }) { Icon(InkIcons.Close, tr("Stop the test", "إيقاف الاختبار")) }
            }
            val progress by animateFloatAsState(quiz.at / quiz.cards.size.toFloat(), tween(200, easing = EaseOut), label = "progress")
            LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
            val tall = Modifier.heightIn(min = 48.dp)
            when {
                quiz.done -> {
                    Text(
                        tr("You knew ${quiz.knew} of ${quiz.knew + quiz.missed}.", "عرفت ${quiz.knew} من ${quiz.knew + quiz.missed}."),
                        fontSize = 20.sp,
                    )
                    if (quiz.missed > 0) Button(onClick = { model.startQuiz(missesOnly = true) }, tall.fillMaxWidth()) {
                        Text(tr("Review the ${quiz.missed} missed", "راجع ما فاتك (${quiz.missed})"))
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        TextButton(onClick = { model.clearGrades() }) { Text(tr("Clear the colours", "امسح الألوان")) }
                        TextButton(onClick = { model.endQuiz() }) { Text(tr("Done", "تم")) }
                    }
                }
                !quiz.shown -> {
                    Text(tr("Say the answer to yourself first.", "قل الإجابة لنفسك أولاً."), fontSize = 13.sp, color = colors.onSurfaceVariant)
                    Button(onClick = { model.revealCard() }, tall.fillMaxWidth()) { Text(tr("Show the answer", "أظهر الإجابة")) }
                }
                else -> {
                    Text(tr("Did you know it?", "هل عرفتها؟"), fontSize = 13.sp, color = colors.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { model.markCard(false) }, tall.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = NO, contentColor = Color.White),
                        ) { Text(tr("Didn't know", "لم أعرفها")) }
                        Button(
                            onClick = { model.markCard(true) }, tall.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = YES, contentColor = Color.White),
                        ) { Text(tr("Knew it", "عرفتها")) }
                    }
                }
            }
        }
    }
}
