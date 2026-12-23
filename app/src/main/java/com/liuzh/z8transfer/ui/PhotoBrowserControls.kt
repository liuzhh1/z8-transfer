package com.liuzh.z8transfer.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liuzh.z8transfer.core.PhotoSort

private val photoCategories = listOf("全部", "已标记", "照片", "RAW", "JPEG", "视频", "N-RAW", "其他")

/** Presentation-only; filtering, selection, scroll position and persistence stay in TransferContent. */
@Composable
internal fun PhotoBrowserControls(
    visibleCount: Int, totalCount: Int, columns: Int, category: String, advancedFilters: Boolean,
    cards: List<Pair<Int, String>>, card: Int?, days: List<String>, day: String, query: String,
    allowSelection: Boolean, allSelected: Boolean, selectionMode: Boolean, canToggleSelection: Boolean,
    onSelectionMode: () -> Unit,
    onColumns: (Int) -> Unit, onSort: (PhotoSort) -> Unit, onCategory: (String) -> Unit, onToggleFilters: () -> Unit,
    onCard: (Int?) -> Unit, onDay: (String) -> Unit, onQuery: (String) -> Unit,
    onSelectAll: () -> Unit, onResetSearch: () -> Unit,
    onPhotoScoring: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth().testTag("gallery-controls")) {
        Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("相机文件", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).semantics { heading() })
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                Text("$visibleCount/$totalCount", style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        .semantics { contentDescription = "显示 $visibleCount 项，共 $totalCount 项" })
            }
            TextButton(onClick = onToggleFilters, modifier = Modifier.heightIn(min = 48.dp)
                .semantics { stateDescription = if (advancedFilters) "已展开" else "已收起" }) {
                Text(if (advancedFilters) "收起筛选" else "筛选", style = MaterialTheme.typography.labelMedium)
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically) {
            FilterMenu("${columns}列", (1..6).map { it to "${it}列" }, onColumns)
            FilterMenu("排序", PhotoSort.entries.map { it to it.label }, onSort)
            if (onPhotoScoring != null) TextButton(onClick = onPhotoScoring, contentPadding = PaddingValues(8.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-ai-scoring")) { Text("AI 选片", style = MaterialTheme.typography.labelMedium) }
            TextButton(onClick = onSelectionMode, enabled = canToggleSelection, contentPadding = PaddingValues(8.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-selection-mode")) {
                Text(if (selectionMode) "退出选片" else "选择文件", style = MaterialTheme.typography.labelMedium)
            }
            if (selectionMode) TextButton(onClick = onSelectAll, enabled = allowSelection, contentPadding = PaddingValues(8.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-select-visible")) {
                Text(if (allSelected) "取消全选" else "全选结果", style = MaterialTheme.typography.labelMedium)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            photoCategories.forEach { label ->
                FilterChip(category == label, { onCategory(label) },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (category == label) FontWeight.Bold else FontWeight.Medium) },
                    leadingIcon = if (category == label) ({ Text("✓", style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.clearAndSetSemantics {}) }) else null,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-filter-$label"))
            }
        }
        if (advancedFilters) Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            FilterMenu(cards.firstOrNull { it.first == card }?.second ?: "所有存储卡", listOf(null to "所有存储卡") + cards, onCard)
            FilterMenu(day, days.map { it to it }, onDay)
        }
        if (advancedFilters || query.isNotBlank()) OutlinedTextField(query, onQuery, singleLine = true,
            placeholder = { Text("搜索文件名", style = MaterialTheme.typography.bodySmall) },
            trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { onQuery("") }) { Text("清除") } },
            shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth())
        if (card != null || day != "所有日期" || query.isNotBlank()) {
            TextButton(onClick = onResetSearch) { Text("重置卡片、日期和搜索筛选", style = MaterialTheme.typography.labelMedium) }
        }
    }
}
