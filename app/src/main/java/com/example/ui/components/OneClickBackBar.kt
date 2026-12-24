package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R

/**
 * Consistent top-left "← Back" pill button used across all non-Home screens,
 * sub-flows, checkout steps, and full-screen modals. Guarantees a >= 48.dp touch target
 * and clear TalkBack semantics while preserving caller testTags.
 */
@Composable
fun OneClickBackButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  label: String = "Back",
) {
  val colorScheme = MaterialTheme.colorScheme
  val backDescription = stringResource(id = R.string.back_button_description)

  TextButton(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(50),
    colors =
      ButtonDefaults.textButtonColors(
        containerColor = colorScheme.primary.copy(alpha = 0.10f),
        contentColor = colorScheme.primary,
        disabledContainerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f),
        disabledContentColor = colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
      ),
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (enabled) colorScheme.primary.copy(alpha = 0.28f)
          else colorScheme.outline.copy(alpha = 0.3f),
      ),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .semantics { contentDescription = backDescription },
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
      contentDescription = null,
      modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.width(4.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      maxLines = 1,
      softWrap = false,
    )
  }
}
