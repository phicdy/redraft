package com.phicdy.redraft.shared.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phicdy.redraft.shared.data.review.ReviewCard
import com.phicdy.redraft.shared.data.review.ReviewGrade
import com.phicdy.redraft.shared.ui.PlatformBackHandler
import com.phicdy.redraft.shared.ui.history.formatDateTime
import com.phicdy.redraft.shared.ui.main.displayName
import kotlinx.datetime.TimeZone
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ReviewScreen(
    onBack: () -> Unit,
    viewModel: ReviewViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PlatformBackHandler(onBack = onBack)
    // Every visit starts a fresh session with the cards due now, including new translations.
    LaunchedEffect(viewModel) { viewModel.start() }
    val timeZone = remember { TimeZone.currentSystemDefault() }
    ReviewContent(
        uiState = uiState,
        timeZone = timeZone,
        onBack = onBack,
        onShowAnswer = viewModel::onShowAnswer,
        onGrade = viewModel::onGrade,
        onRetry = viewModel::start,
    )
}

/** Stateless review screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReviewContent(
    uiState: ReviewUiState,
    timeZone: TimeZone,
    onBack: () -> Unit,
    onShowAnswer: () -> Unit,
    onGrade: (ReviewGrade) -> Unit,
    onRetry: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("復習") },
                navigationIcon = { TextButton(onClick = onBack) { Text("戻る") } },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (val phase = uiState.phase) {
                    ReviewPhase.Loading -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
                        CircularProgressIndicator()
                    }

                    is ReviewPhase.Reviewing -> Reviewing(phase, onShowAnswer, onGrade)
                    is ReviewPhase.Finished -> Finished(phase, uiState.reviewedCount, timeZone)
                    ReviewPhase.Failed -> {
                        Message("カードを読み込めませんでした")
                        Button(onClick = onRetry) { Text("もう一度読み込む") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Reviewing(
    phase: ReviewPhase.Reviewing,
    onShowAnswer: () -> Unit,
    onGrade: (ReviewGrade) -> Unit,
) {
    Text(
        text = "残り ${phase.remaining} 枚",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val content = phase.card.content
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = content.kindLabel(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(text = content.front(), style = MaterialTheme.typography.headlineSmall)
            if (phase.isAnswerShown) {
                HorizontalDivider()
                Text(text = content.back(), style = MaterialTheme.typography.bodyLarge)
                if (content.example.isNotBlank()) {
                    Text(
                        text = content.example,
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (phase.isAnswerShown) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onGrade(ReviewGrade.Again) }, modifier = Modifier.weight(1f)) {
                Text("もう一度")
            }
            Button(onClick = { onGrade(ReviewGrade.Good) }, modifier = Modifier.weight(1f)) {
                Text("覚えた")
            }
            FilledTonalButton(onClick = { onGrade(ReviewGrade.Easy) }, modifier = Modifier.weight(1f)) {
                Text("簡単")
            }
        }
    } else {
        Button(onClick = onShowAnswer, modifier = Modifier.fillMaxWidth()) {
            Text("答えを見る")
        }
    }
}

@Composable
private fun Finished(phase: ReviewPhase.Finished, reviewedCount: Int, timeZone: TimeZone) {
    when {
        phase.totalCards == 0 -> Message("まだカードがありません\n英訳すると、覚えたい表現と文法ポイントがカードになります")
        reviewedCount > 0 -> Message("$reviewedCount 枚を復習しました。おつかれさまです")
        else -> Message("いま復習するカードはありません")
    }
    phase.nextDueAt?.let { next ->
        Text(
            text = "次の復習: ${formatDateTime(next, timeZone)}",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
    )
}

private fun ReviewCard.Content.kindLabel(): String = when (this) {
    is ReviewCard.Content.Expression -> "表現 · ${type.displayName()}"
    is ReviewCard.Content.GrammarPoint -> "文法 · ${category.displayName()}"
}

private fun ReviewCard.Content.front(): String = when (this) {
    is ReviewCard.Content.Expression -> expression
    is ReviewCard.Content.GrammarPoint -> title
}

private fun ReviewCard.Content.back(): String = when (this) {
    is ReviewCard.Content.Expression -> meaning
    is ReviewCard.Content.GrammarPoint -> explanation
}
