package com.yusencx.mangashelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yusencx.mangashelf.data.FitMode
import com.yusencx.mangashelf.data.PagedLayout
import com.yusencx.mangashelf.data.PreloadMode
import com.yusencx.mangashelf.data.ReadingDirection
import com.yusencx.mangashelf.data.ReadingMode
import com.yusencx.mangashelf.data.Settings
import kotlin.math.roundToInt

@Composable
fun SettingsDialog(
    settings: Settings,
    onClose: () -> Unit,
    onApply: (Settings) -> Unit,
    onResetProgress: () -> Unit
) {
    var draft by remember(settings) { mutableStateOf(settings) }
    var showResetConfirm by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "设置",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClose) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭设置")
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                ) {
                    SectionTitle("阅读")

                    FieldLabel("阅读模式")
                    OptionChips(
                        options = listOf(
                            ReadingMode.PAGED to "左右翻页",
                            ReadingMode.SCROLL to "上下滚动"
                        ),
                        selected = draft.defaultMode,
                        onSelect = { draft = draft.copy(defaultMode = it) }
                    )

                    Spacer(Modifier.height(14.dp))
                    FieldLabel("翻页方向")
                    OptionChips(
                        options = listOf(
                            ReadingDirection.LTR to "从左到右",
                            ReadingDirection.RTL to "从右到左"
                        ),
                        selected = draft.direction,
                        onSelect = { draft = draft.copy(direction = it) }
                    )

                    Spacer(Modifier.height(14.dp))
                    FieldLabel("页面适应")
                    OptionChips(
                        options = listOf(
                            FitMode.CONTAIN to "适应页面",
                            FitMode.WIDTH to "适应宽度",
                            FitMode.HEIGHT to "适应高度"
                        ),
                        selected = draft.fitMode,
                        onSelect = { draft = draft.copy(fitMode = it) }
                    )

                    Spacer(Modifier.height(14.dp))
                    FieldLabel("左右翻页样式")
                    OptionChips(
                        options = listOf(
                            PagedLayout.MATTE to "黑边",
                            PagedLayout.ADJACENT to "相邻页"
                        ),
                        selected = draft.pagedLayout,
                        onSelect = { draft = draft.copy(pagedLayout = it) }
                    )
                    Hint("黑边：两侧保持黑色；相邻页：两侧显示前后漫画页。")

                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "上下渐变遮罩",
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${(draft.chromeGradientOpacity * 100).roundToInt()}%",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = draft.chromeGradientOpacity * 100f,
                        onValueChange = {
                            draft = draft.copy(chromeGradientOpacity = (it / 100f).coerceIn(0f, 1f))
                        },
                        valueRange = 0f..100f,
                        steps = 19
                    )
                    Hint("控制阅读器顶部和底部渐变遮罩的强度，0% 为完全透明，100% 为默认。")

                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "滚动惯性",
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${(draft.scrollFlingSpeed * 10).roundToInt() / 10f}×",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = draft.scrollFlingSpeed,
                        onValueChange = {
                            draft = draft.copy(
                                scrollFlingSpeed = (it * 10).roundToInt() / 10f
                            )
                        },
                        valueRange = 0.5f..3f,
                        steps = 24
                    )
                    Hint("上下滚动模式松手后的惯性速度，数值越大滑得越远；快速上滑到头后也更容易触发下一本。")

                    Spacer(Modifier.height(20.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Spacer(Modifier.height(18.dp))
                    SectionTitle("预加载")

                    FieldLabel("策略")
                    OptionChips(
                        options = listOf(
                            PreloadMode.AUTO to "智能",
                            PreloadMode.COUNT to "固定页数",
                            PreloadMode.ALL to "全部"
                        ),
                        selected = draft.preloadMode,
                        onSelect = { draft = draft.copy(preloadMode = it) }
                    )

                    when (draft.preloadMode) {
                        PreloadMode.AUTO -> {
                            Spacer(Modifier.height(16.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "内存预算",
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatMemory(draft.memoryBudgetMB),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Slider(
                                value = draft.memoryBudgetMB.toFloat(),
                                onValueChange = {
                                    draft = draft.copy(
                                        memoryBudgetMB = (it / 256f).roundToInt() * 256
                                    )
                                },
                                valueRange = 256f..4096f,
                                steps = 14
                            )
                            Hint("按图片体积估算预加载页数，预算越大预加载越多。")
                        }

                        PreloadMode.COUNT -> {
                            Spacer(Modifier.height(16.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "页数",
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${draft.preloadCount} 页",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Slider(
                                value = draft.preloadCount.toFloat(),
                                onValueChange = {
                                    draft = draft.copy(preloadCount = it.roundToInt())
                                },
                                valueRange = 3f..80f,
                                steps = 76
                            )
                            Hint("优先加载当前页之后的内容，并保留前两页。")
                        }

                        PreloadMode.ALL -> {
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Warning,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = "整本漫画会读入内存，页数较多时可能占用大量内存。",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Spacer(Modifier.height(18.dp))
                    SectionTitle("书架")

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "每页漫画数",
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${draft.comicsPerPage} 本",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = draft.comicsPerPage.toFloat(),
                        onValueChange = {
                            draft = draft.copy(comicsPerPage = it.roundToInt())
                        },
                        valueRange = 6f..120f,
                        steps = 113
                    )
                    Hint("“全部”“书架”和“单本漫画”列表都按这个数量分页。")

                    Spacer(Modifier.height(20.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Spacer(Modifier.height(18.dp))
                    SectionTitle("数据")
                    Hint("清除所有漫画的阅读进度和继续阅读入口，不会删除漫画文件。")
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { showResetConfirm = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text("重置所有阅读进度")
                    }

                    Spacer(Modifier.height(28.dp))
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onClose) { Text("取消") }
                    Spacer(Modifier.size(8.dp))
                    Button(onClick = { onApply(draft) }) { Text("保存") }
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("重置阅读进度") },
            text = { Text("确定清除所有漫画的阅读进度？此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    onResetProgress()
                    showResetConfirm = false
                    onClose()
                }) {
                    Text("确认重置", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun FieldLabel(text: String) {
    Text(text = text, fontSize = 14.sp)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun <T> OptionChips(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, label) in options) {
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label, fontSize = 12.sp) }
            )
        }
    }
}

private fun formatMemory(megabytes: Int): String {
    return if (megabytes >= 1024) {
        String.format(java.util.Locale.US, "%.1f GB", megabytes / 1024f)
    } else {
        "$megabytes MB"
    }
}
