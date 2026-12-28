package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardColors
import com.terasumi.sellerkeyboard.suggestion.TextCandidate

/** Three slots of equal width, so a suggestion never moves while the finger is on its way. */
@Composable
fun CandidateBar(
    candidates: List<TextCandidate>,
    myColor: KeyboardColors,
    isLandscape: Boolean,
    onCandidate: (TextCandidate) -> Unit,
    onDisplayed: () -> Unit = {}
) {
    SideEffect(onDisplayed)
    Row(
        modifier = Modifier.fillMaxWidth().height(KEYBOARD_STRIP_HEIGHT),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val best = candidates.firstOrNull()
        bestInTheMiddle(candidates).forEachIndexed { index, candidate ->
            if (index > 0) {
                Box(Modifier.width(1.dp).height(20.dp).background(myColor.hintColor.copy(alpha = 0.35f)))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Candidate ${candidate.text}"
                    }
                    .clickable(role = Role.Button) { onCandidate(candidate) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = candidate.text,
                    color = myColor.iconColor,
                    fontSize = if (isLandscape) 16.sp else 17.sp,
                    fontWeight = if (candidate == best) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** The strongest suggestion goes where the thumbs meet, as on other keyboards. */
internal fun <T> bestInTheMiddle(ranked: List<T>): List<T> =
    if (ranked.size >= 3) listOf(ranked[1], ranked[0], ranked[2]) else ranked
