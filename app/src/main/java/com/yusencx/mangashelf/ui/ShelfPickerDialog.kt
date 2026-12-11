package com.yusencx.mangashelf.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yusencx.mangashelf.data.FolderNode

/**
 * SAF 只能一次选一个根目录；进入应用后用这个对话框勾选多个书架文件夹。
 * 勾选状态在进入子文件夹后仍然保留，可以跨层级添加多本书架。
 */
@Composable
fun ShelfPickerDialog(
    root: FolderNode,
    loadSubfolders: suspend (String) -> List<FolderNode>,
    onClose: () -> Unit,
    onConfirm: (List<FolderNode>) -> Unit
) {
    var stack by remember(root.uri) { mutableStateOf(listOf(root)) }
    val current = stack.last()
    var children by remember { mutableStateOf<List<FolderNode>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    val selected = remember(root.uri) {
        mutableStateMapOf<String, FolderNode>().apply { put(root.uri, root) }
    }

    LaunchedEffect(current.uri) {
        loading = true
        failed = false
        val result = runCatching { loadSubfolders(current.uri) }
        children = result.getOrDefault(emptyList())
        failed = result.isFailure
        loading = false
    }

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
                        .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "选择书架",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "勾选书架，点箭头进入子文件夹",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (stack.size > 1) stack = stack.dropLast(1)
                        },
                        enabled = stack.size > 1
                    ) {
                        Icon(
                            Icons.Outlined.ArrowBack,
                            contentDescription = "上一级",
                            tint = if (stack.size > 1) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            }
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = current.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stack.joinToString(" / ") { it.name },
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                Box(modifier = Modifier.weight(1f)) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            strokeWidth = 2.dp
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            item(key = "__current__") {
                                FolderSelectRow(
                                    name = "${current.name}（当前文件夹）",
                                    checked = selected.containsKey(current.uri),
                                    onToggle = { toggleSelection(selected, current) },
                                    emphasized = true
                                )
                            }

                            items(children, key = { it.uri }) { child ->
                                FolderSelectRow(
                                    name = child.name,
                                    checked = selected.containsKey(child.uri),
                                    onToggle = { toggleSelection(selected, child) },
                                    onEnter = { stack = stack + child }
                                )
                            }

                            if (children.isEmpty()) {
                                item(key = "__empty__") {
                                    Text(
                                        text = if (failed) {
                                            "无法读取这个文件夹，可返回上一级重试"
                                        } else {
                                            "这个文件夹下没有子文件夹"
                                        },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "已选 ${selected.size} 个",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClose) { Text("取消") }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = {
                            onConfirm(
                                selected.values.sortedWith { a, b ->
                                    com.yusencx.mangashelf.data.naturalCompare(a.name, b.name)
                                }
                            )
                        },
                        enabled = selected.isNotEmpty()
                    ) {
                        Text("添加")
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderSelectRow(
    name: String,
    checked: Boolean,
    onToggle: () -> Unit,
    onEnter: (() -> Unit)? = null,
    emphasized: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Icon(
            Icons.Outlined.Folder,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = name,
            fontSize = 14.sp,
            fontWeight = if (emphasized) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (onEnter != null) {
            IconButton(onClick = onEnter, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Outlined.ChevronRight,
                    contentDescription = "进入 $name",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun toggleSelection(
    selected: MutableMap<String, FolderNode>,
    node: FolderNode
) {
    if (selected.containsKey(node.uri)) {
        selected.remove(node.uri)
    } else {
        selected[node.uri] = node
    }
}
