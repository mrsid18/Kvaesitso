package de.mm20.launcher2.ui.launcher.search.common.grid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.ui.ktx.withCorners
import de.mm20.launcher2.ui.theme.transparency.transparency
import kotlin.math.ceil

fun <T : SavableSearchable> LazyListScope.GridResults(
    key: String,
    items: List<T>,
    itemContent: @Composable (T) -> Unit,
    columns: Int,
) {
    val rows = ceil(items.size / columns.toFloat()).toInt()
    items(
        rows,
        key = {
            "$key-$it"
        },
        contentType = { key }
    ) {

        val isFirst = it == 0
        val isLast = it == rows - 1
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = if (isLast) 8.dp else 0.dp)
                .background(
                    MaterialTheme.colorScheme.surface.copy(alpha = MaterialTheme.transparency.surface),
                    MaterialTheme.shapes.medium.withCorners(
                        topStart = isFirst,
                        topEnd = isFirst,
                        bottomEnd = isLast,
                        bottomStart = isLast,
                    )
                )
                .padding(
                    top = if (isFirst) 8.dp else 0.dp,
                    bottom = if (isLast) 8.dp else 0.dp,
                    start = if (columns == 1) 0.dp else 4.dp,
                    end = if (columns == 1) 0.dp else 4.dp,
                )
        ) {
            Row {
                for (i in 0 until columns) {
                    val item = items.getOrNull(it * columns + i)
                    if (item != null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                        ) {
                            itemContent(item)
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                }
            }
        }
    }
}
