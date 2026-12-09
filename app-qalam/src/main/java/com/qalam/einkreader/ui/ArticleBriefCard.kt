package com.qalam.einkreader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.core.eink.components.EInkButton
import com.qalam.core.eink.components.EInkTag
import com.qalam.core.eink.reader.EInkPaginator
import com.qalam.core.eink.theme.AmiriFontFamily
import com.qalam.core.eink.theme.LocalEInkColors
import com.qalam.einkreader.domain.DateFormatter
import com.qalam.einkreader.model.Article

@Composable
fun ArticleBriefCard(
    article: Article,
    indexNumber: Int? = null,
    onOpen: () -> Unit,
    onToggleSave: () -> Unit,
    onToggleRead: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEInkColors.current
    val borderStroke = if (article.isRead) 1.dp else 1.8.dp
    val borderColor = if (article.isRead) c.borderSubtle else c.borderStrong
    val isArabicTitle = EInkPaginator.containsArabic(article.title)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (article.isRead) c.surfaceAlt else c.paper)
            .border(borderStroke, borderColor)
            .clickable(onClick = onOpen)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (indexNumber != null) {
                    Text(
                        text = "%02d".format(indexNumber),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = c.ink
                    )
                }
                EInkTag(text = article.domain.shortTag, inverted = !article.isRead)
                Text(
                    text = article.feedName.uppercase(),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${DateFormatter.relativeAge(article.publishedAt)} · ${article.readTimeMin}M",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = c.inkMuted
            )
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = article.title,
            style = TextStyle(
                fontFamily = if (isArabicTitle) AmiriFontFamily else FontFamily.Serif,
                fontWeight = if (article.isRead) FontWeight.Normal else FontWeight.Bold,
                fontSize = if (isArabicTitle) 19.sp else 17.sp,
                lineHeight = if (isArabicTitle) 26.sp else 22.sp,
                color = if (article.isRead) c.inkMuted else c.ink,
                textDirection = TextDirection.Content
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (article.summary.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = article.summary,
                style = TextStyle(
                    fontFamily = if (EInkPaginator.containsArabic(article.summary)) AmiriFontFamily else FontFamily.SansSerif,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = c.inkSecondary,
                    textDirection = TextDirection.Content
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (article.briefReason.isNotBlank()) {
                    Text(
                        text = "▸ ${article.briefReason}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (article.isFullFetched) EInkTag(text = "OFFLINE")
                if (article.marginNote.isNotBlank()) EInkTag(text = "NOTE")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EInkButton(
                    text = if (article.isSaved) "★ SAVED" else "☆ SAVE",
                    onClick = onToggleSave,
                    inverted = article.isSaved,
                    compact = true
                )
                EInkButton(
                    text = if (article.isRead) "✓ READ" else "DONE",
                    onClick = onToggleRead,
                    compact = true
                )
            }
        }
    }
}
