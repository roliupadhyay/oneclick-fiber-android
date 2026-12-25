package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppNotice
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun NoticeCenterSheet(
  notices: List<AppNotice>,
  onDismiss: () -> Unit,
  onNoticeClick: (AppNotice) -> Unit = {},
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colorScheme = MaterialTheme.colorScheme
  val formatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colorScheme.surface,
    contentColor = colorScheme.onSurface,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    modifier = Modifier.testTag("notice_center_sheet"),
  ) {
    BackHandler { onDismiss() }
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f).padding(end = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = colorScheme.primaryContainer,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier.size(44.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.Campaign,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(22.dp),
              )
            }
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(id = R.string.notices_sheet_title),
              style = MaterialTheme.typography.titleLarge,
              color = colorScheme.onSurface,
            )
            Text(
              text = stringResource(id = R.string.notices_sheet_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("notice_sheet_close_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(id = R.string.notices_close_button),
            tint = colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(color = colorScheme.outline)

      if (notices.isEmpty()) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(50),
            color = colorScheme.surfaceVariant,
            modifier = Modifier.size(56.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.NotificationsNone,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
              )
            }
          }
          Text(
            text = stringResource(id = R.string.notices_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("notices_empty_state"),
          )
          Text(
            text = stringResource(id = R.string.notices_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
          contentPadding = PaddingValues(vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          itemsIndexed(
            items = notices,
            key = { index, notice -> notice.id.takeIf(String::isNotBlank) ?: "${notice.title}_$index" },
            contentType = { _, _ -> "notice_card" },
          ) { _, notice ->
            NoticeItemCard(
              notice = notice,
              formatter = formatter,
              onClick = { onNoticeClick(notice) },
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))
    }
  }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun NoticeItemCard(
  notice: AppNotice,
  formatter: SimpleDateFormat,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val isHighPriority = notice.priority.equals("high", ignoreCase = true)
  val accentColor = if (isHighPriority) colorScheme.secondary else colorScheme.primary
  val dateLabel = remember(notice.createdAt) { notice.createdAt?.toDate()?.let { formatter.format(it) } }
  val cleanArea = notice.area.trim()

  Surface(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().testTag("notice_item_card"),
    shape = MaterialTheme.shapes.medium,
    color = colorScheme.background,
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        androidx.compose.foundation.layout.FlowRow(
          modifier = Modifier.weight(1f).padding(end = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (isHighPriority) {
            Icon(
              imageVector = Icons.Rounded.PriorityHigh,
              contentDescription = null,
              tint = colorScheme.secondary,
              modifier = Modifier.size(16.dp),
            )
          }
          if (notice.category.isNotBlank()) {
            Surface(
              shape = RoundedCornerShape(50),
              color = accentColor.copy(alpha = 0.14f),
            ) {
              Text(
                text = notice.category.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          if (cleanArea.isNotBlank()) {
            Surface(
              shape = RoundedCornerShape(50),
              color = colorScheme.primary.copy(alpha = 0.10f),
            ) {
              Text(
                text = if (cleanArea.contains("421306")) "📍 $cleanArea" else "📍 $cleanArea • 421306",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          if (notice.isTargeted) {
            Surface(
              shape = RoundedCornerShape(50),
              color = colorScheme.secondary.copy(alpha = 0.14f),
            ) {
              Text(
                text = "FOR YOU",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.secondary,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
        }

        if (!dateLabel.isNullOrBlank()) {
          Text(
            text = dateLabel,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }

      Text(
        text = notice.displayTitleEn,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = colorScheme.onSurface,
      )

      if (notice.displayMessageEn.isNotBlank()) {
        Text(
          text = notice.displayMessageEn,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
      }

      if (notice.hasMarathi) {
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.35f))
        if (notice.titleMr.isNotBlank()) {
          Text(
            text = notice.titleMr,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )
        }
        if (notice.messageMr.isNotBlank()) {
          Text(
            text = notice.messageMr,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
