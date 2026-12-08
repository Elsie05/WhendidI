package com.elsie.`when`

import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

val CreamWhite = Color(0xFFFDFCF6)
val ForestGreen = Color(0xFF4A5D4F)
val Slate700 = Color(0xFF334155)
val Slate500 = Color(0xFF64748B)
val DangerRed = Color(0xFFE63946)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = AppDatabase.getDatabase(this)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TaskViewModel(database.taskDao()) as T
            }
        }
        setContent {
            MaterialTheme {
                val viewModel: TaskViewModel = viewModel(factory = factory)
                MainScreen(viewModel)
            }
        }
    }
}

fun getDisplayDate(item: TaskItem): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val today = Calendar.getInstance()
    val due = Calendar.getInstance().apply {
        time = try { sdf.parse(item.nextDueDate) ?: Date() } catch (e: Exception) { Date() }
    }

    val monthDiff = (due.get(Calendar.YEAR) - today.get(Calendar.YEAR)) * 12 +
            (due.get(Calendar.MONTH) - today.get(Calendar.MONTH))

    if (item.type == "onetime" && item.isCompleted) return "完成于 ${item.lastDoneDate}"

    return when {
        monthDiff >= 2 -> "${monthDiff} 个月后"
        else -> if (item.isFuzzy) "" else item.nextDueDate
    }
}

fun isOverdue(dateStr: String): Boolean {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    return try {
        val date = sdf.parse(dateStr)
        val today = sdf.parse(sdf.format(Date()))
        date?.before(today) ?: false
    } catch (e: Exception) { false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: TaskViewModel) {
    val groupedItems by viewModel.groupedItems.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var itemToShowDetail by remember { mutableStateOf<TaskItem?>(null) }
    var itemToEdit by remember { mutableStateOf<TaskItem?>(null) }
    var isOthersExpanded by rememberSaveable { mutableStateOf(false) }
    var expandedMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let {
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val allItems = groupedItems.thisMonth + groupedItems.nextMonth + groupedItems.others
                    val json = exportToJson(allItems)
                    context.contentResolver.openOutputStream(it)?.use { out -> out.write(json.toByteArray()) }
                    withContext(Dispatchers.Main) { Toast.makeText(context, "备份已保存", Toast.LENGTH_SHORT).show() }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { Toast.makeText(context, "备份失败", Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val json = context.contentResolver.openInputStream(it)?.bufferedReader()?.use { reader -> reader.readText() }
                    if (json != null) {
                        val newItems = importFromJson(json)
                        viewModel.restoreData(newItems)
                        withContext(Dispatchers.Main) { Toast.makeText(context, "数据恢复成功！", Toast.LENGTH_SHORT).show() }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { Toast.makeText(context, "导入失败", Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }

    Scaffold(
        containerColor = CreamWhite,
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }, containerColor = ForestGreen, contentColor = Color.White) { Icon(Icons.Filled.Add, contentDescription = "添加") }
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp), contentPadding = PaddingValues(top = 40.dp, bottom = 100.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("When did I", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = ForestGreen, modifier = Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { expandedMenu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "菜单", tint = ForestGreen) }
                        DropdownMenu(expanded = expandedMenu, onDismissRequest = { expandedMenu = false }, modifier = Modifier.background(Color.White)) {
                            DropdownMenuItem(text = { Text("导出备份文件", color = Slate700) }, onClick = { expandedMenu = false; val d = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date()); exportLauncher.launch("WhenDidI_Backup_$d.json") })
                            DropdownMenuItem(text = { Text("从文件导入恢复", color = Slate700) }, onClick = { expandedMenu = false; importLauncher.launch(arrayOf("application/json", "*/*")) })
                        }
                    }
                }
                Text("When did I do it last time", fontSize = 14.sp, color = Color(0xFF94A3B8), modifier = Modifier.padding(bottom = 32.dp))
            }

            item { SectionHeader("这个月可能要做 🗓️", groupedItems.thisMonth.size) }
            if (groupedItems.thisMonth.isEmpty()) item { EmptyState("暂无事项，好好休息") }
            items(groupedItems.thisMonth) { item -> ItemCard(item, onClick = { itemToShowDetail = it }) }

            item { SectionHeader("下个月可能要做 🔮", groupedItems.nextMonth.size) }
            if (groupedItems.nextMonth.isEmpty()) item { EmptyState("暂无计划") }
            items(groupedItems.nextMonth) { item -> ItemCard(item, onClick = { itemToShowDetail = it }) }

            item { SectionHeader("其他事项 🗂️", groupedItems.others.size, isExpandable = true, isExpanded = isOthersExpanded, onToggle = { isOthersExpanded = !isOthersExpanded }) }
            if (isOthersExpanded) {
                if (groupedItems.others.isEmpty()) item { EmptyState("空空如也") }
                items(groupedItems.others) { item -> ItemCard(item, onClick = { itemToShowDetail = it }) }
            }
        }

        if (showAddDialog) {
            EditItemDialog(title = "新提醒", onDismiss = { showAddDialog = false }, onSave = { name, type, lastDone, target, interval, fuzzy, note -> viewModel.addItem(name, type, lastDone, target, interval, fuzzy, note); showAddDialog = false })
        }

        itemToShowDetail?.let { item ->
            TaskDetailDialog(item = item, onDismiss = { itemToShowDetail = null }, onEditRequest = { itemToShowDetail = null; itemToEdit = item }, onMarkDone = { viewModel.markDone(item); itemToShowDetail = null }, onPostpone = { months -> viewModel.postponeItem(item, months); itemToShowDetail = null })
        }

        itemToEdit?.let { item ->
            EditItemDialog(title = "编辑设置", initialItem = item, onDismiss = { itemToEdit = null }, onSave = { name, type, lastDone, target, interval, fuzzy, note -> viewModel.updateItemInfo(item, name, type, lastDone, target, interval, fuzzy, note); itemToEdit = null }, onDelete = { viewModel.deleteItem(item); itemToEdit = null })
        }
    }
}

@Composable
fun ItemCard(item: TaskItem, onClick: (TaskItem) -> Unit) {
    val displayDate = getDisplayDate(item)
    val overdue = !item.isCompleted && isOverdue(item.nextDueDate)

    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onClick(item) },
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE8EED9)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Slate700)
                if (item.type.startsWith("recurring")) {
                    Text("${item.count}次", fontSize = 11.sp, color = ForestGreen, modifier = Modifier.padding(start = 8.dp).background(Color(0xFFF3F7E8), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
                } else if (item.isCompleted) {
                    Text("已完成", fontSize = 11.sp, color = Slate500, modifier = Modifier.padding(start = 8.dp).background(Color(0xFFF1F5F9), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            if (displayDate.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (item.type.startsWith("recurring")) Icons.Filled.Schedule else Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (overdue) DangerRed else Slate500)
                    Text(" $displayDate", fontSize = 13.sp, color = if (overdue) DangerRed else Slate500, fontWeight = if (overdue) FontWeight.Bold else FontWeight.Normal)
                }
            }
            if (item.note.isNotBlank()) {
                Text(item.note, fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, count: Int, isExpandable: Boolean = false, isExpanded: Boolean = true, onToggle: () -> Unit = {}) { Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 12.dp).then(if (isExpandable) Modifier.clickable { onToggle() } else Modifier)) { Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = ForestGreen); Spacer(modifier = Modifier.width(8.dp)); if (count > 0) { Text(count.toString(), fontSize = 12.sp, color = ForestGreen, modifier = Modifier.background(Color(0xFFE8EED9), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) }; if (isExpandable) { Spacer(modifier = Modifier.weight(1f)); Icon(if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = Slate500) } } }
@Composable
fun EmptyState(text: String) { Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp)).background(Color.Transparent, RoundedCornerShape(12.dp)).padding(16.dp), contentAlignment = Alignment.Center) { Text(text, color = Color(0xFF94A3B8), fontSize = 13.sp) } }
@Composable
fun DetailRow(label: String, value: String) { Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(label, fontSize = 14.sp, color = Slate500); Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Slate700) } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailDialog(item: TaskItem, onDismiss: () -> Unit, onEditRequest: () -> Unit, onMarkDone: () -> Unit, onPostpone: (Int) -> Unit) {
    val isRecurring = item.type.startsWith("recurring")
    val canMarkDone = !item.isCompleted || isRecurring
    var isPostponing by remember { mutableStateOf(false) }
    var postponeMonths by remember { mutableFloatStateOf(1f) }

    BasicAlertDialog(onDismissRequest = onDismiss) {
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CreamWhite), shape = RoundedCornerShape(24.dp)) {
            Column(modifier = Modifier.padding(24.dp).fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Slate700, modifier = Modifier.weight(1f))
                    IconButton(onClick = onEditRequest) { Icon(Icons.Filled.Settings, contentDescription = "设置", tint = ForestGreen) }
                }
                Divider(modifier = Modifier.padding(vertical = 16.dp), color = Color.LightGray.copy(alpha = 0.5f))

                DetailRow("提醒类型", if (isRecurring) "循环提醒" else "单次事项")
                if (isRecurring) {
                    val unitLabel = when (item.type) { "recurring_week" -> "周"; "recurring_year" -> "年"; else -> "个月" }
                    DetailRow("提醒间隔", "每 ${item.interval} $unitLabel")
                    DetailRow("已坚持完成", "${item.count} 次")
                    DetailRow("上次日期", item.lastDoneDate ?: "尚未开始")
                } else {
                    DetailRow("当前状态", if (item.isCompleted) "已完成 ✅" else "待办中")
                }
                val nextDateStr = if (item.isFuzzy && item.nextDueDate.length >= 7) item.nextDueDate.substring(0, 7) else item.nextDueDate
                DetailRow(if (isRecurring) "计划下次" else "计划日期", nextDateStr)

                if (item.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("备注", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ForestGreen)
                    Text(item.note, fontSize = 15.sp, color = Slate700, modifier = Modifier.padding(top = 4.dp))
                }

                Spacer(modifier = Modifier.height(32.dp))

                if (isPostponing) {
                    Text("延后 ${postponeMonths.roundToInt()} 个月", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ForestGreen)
                    Slider(value = postponeMonths, onValueChange = { postponeMonths = it }, valueRange = 1f..6f, steps = 4, colors = SliderDefaults.colors(thumbColor = ForestGreen, activeTrackColor = ForestGreen, inactiveTrackColor = Color(0xFFE8EED9), activeTickColor = Color(0xFFE8EED9), inactiveTickColor = ForestGreen.copy(alpha=0.3f)))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { isPostponing = false }, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate500)) { Text("取消", fontWeight = FontWeight.Bold) }
                        Button(onClick = { onPostpone(postponeMonths.roundToInt()) }, modifier = Modifier.weight(1f).height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = ForestGreen), shape = RoundedCornerShape(12.dp)) { Text("确认推迟", fontWeight = FontWeight.Bold) }
                    }
                } else {
                    if (canMarkDone) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { isPostponing = true }, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = ForestGreen)) { Text("推迟", fontWeight = FontWeight.Bold) }
                            Button(onClick = onMarkDone, modifier = Modifier.weight(1f).height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = ForestGreen), shape = RoundedCornerShape(12.dp)) { Text("标记完成", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                        }
                    } else {
                        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Slate500), shape = RoundedCornerShape(12.dp)) { Text("关闭", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

// --- 核心更新：双模表单切换设计 ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditItemDialog(title: String, initialItem: TaskItem? = null, onDismiss: () -> Unit, onSave: (String, String, String, String, Int, Boolean, String) -> Unit, onDelete: (() -> Unit)? = null) {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val today = sdf.format(Date())

    // 初始化逻辑：兼容旧数据
    var name by remember { mutableStateOf(initialItem?.name ?: "") }
    var type by remember { mutableStateOf(if (initialItem?.type == "recurring") "recurring_month" else initialItem?.type ?: "recurring_month") }
    var lastDoneDate by remember { mutableStateOf(initialItem?.lastDoneDate ?: today) }
    var targetDate by remember { mutableStateOf(if (initialItem?.type == "onetime") initialItem.nextDueDate else today) }
    var interval by remember { mutableFloatStateOf(initialItem?.interval?.toFloat()?.coerceAtLeast(1f) ?: 1f) }
    var intervalStr by remember { mutableStateOf(interval.roundToInt().toString()) } // 用于输入框
    var isFuzzy by remember { mutableStateOf(initialItem?.isFuzzy ?: false) }
    var note by remember { mutableStateOf(initialItem?.note ?: "") }

    val isRecurring = type.startsWith("recurring")

    // 智能判断初始状态：如果不是按月提醒，或者月份大于12，自动展开“自定义面板”
    var showCustomInterval by remember { mutableStateOf(isRecurring && (type != "recurring_month" || interval > 12f)) }

    val context = LocalContext.current
    val showDatePicker = { isTarget: Boolean -> val current = sdf.parse(if (isTarget) targetDate else lastDoneDate) ?: Date(); val cal = Calendar.getInstance().apply { time = current }; DatePickerDialog(context, { _, y, m, d -> val c = Calendar.getInstance().apply { set(y, m, d) }; if (isTarget) targetDate = sdf.format(c.time) else lastDoneDate = sdf.format(c.time) }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show() }

    BasicAlertDialog(onDismissRequest = onDismiss) {
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CreamWhite), shape = RoundedCornerShape(24.dp)) {
            Column(modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState())) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Slate700)
                Spacer(modifier = Modifier.height(20.dp))
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(16.dp))

                Row(modifier = Modifier.fillMaxWidth().background(Color(0xFFE8EED9), RoundedCornerShape(12.dp)).padding(4.dp)) {
                    TextButton(onClick = { if (!isRecurring) type = "recurring_month" }, modifier = Modifier.weight(1f).background(if (isRecurring) ForestGreen else Color.Transparent, RoundedCornerShape(8.dp))) { Text("循环", color = if (isRecurring) Color.White else Slate500) }
                    TextButton(onClick = { type = "onetime" }, modifier = Modifier.weight(1f).background(if (type == "onetime") ForestGreen else Color.Transparent, RoundedCornerShape(8.dp))) { Text("单次", color = if (type == "onetime") Color.White else Slate500) }
                }

                if (isRecurring) {
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(value = lastDoneDate, onValueChange = {}, label = { Text("上次日期") }, enabled = false, modifier = Modifier.fillMaxWidth().clickable { showDatePicker(false) })
                    Spacer(modifier = Modifier.height(16.dp))

                    if (!showCustomInterval) {
                        // --- 模式 1：1-12个月的极简滑块 ---
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("提醒间隔: ${interval.roundToInt()} 个月", fontSize = 14.sp, color = ForestGreen, fontWeight = FontWeight.Bold)
                            Text("其他间隔", fontSize = 13.sp, color = Slate500, modifier = Modifier.clickable { showCustomInterval = true }.padding(4.dp))
                        }
                        Slider(value = interval, onValueChange = { interval = it; intervalStr = it.roundToInt().toString() }, valueRange = 1f..12f, steps = 10, colors = SliderDefaults.colors(thumbColor = ForestGreen, activeTrackColor = ForestGreen, inactiveTrackColor = Color(0xFFE8EED9), activeTickColor = Color(0xFFE8EED9), inactiveTickColor = ForestGreen.copy(alpha=0.3f)))
                    } else {
                        // --- 模式 2：周/月/年 自由组合面板 ---
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("自定义间隔", fontSize = 14.sp, color = ForestGreen, fontWeight = FontWeight.Bold)
                            Text("快捷滑块", fontSize = 13.sp, color = Slate500, modifier = Modifier.clickable { showCustomInterval = false; type = "recurring_month"; interval = interval.coerceIn(1f, 12f); intervalStr = interval.roundToInt().toString() }.padding(4.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            OutlinedTextField(
                                value = intervalStr,
                                onValueChange = { if (it.isEmpty() || it.all { char -> char.isDigit() }) { intervalStr = it; interval = it.toFloatOrNull()?.coerceAtLeast(1f) ?: 1f } },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).height(56.dp),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Row(modifier = Modifier.weight(1.5f).height(56.dp).background(Color(0xFFE8EED9), RoundedCornerShape(12.dp)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                val uWeek = type == "recurring_week"; val uYear = type == "recurring_year"; val uMonth = !uWeek && !uYear
                                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(if(uWeek) ForestGreen else Color.Transparent, RoundedCornerShape(8.dp)).clickable{ type = "recurring_week" }, contentAlignment = Alignment.Center) { Text("周", color = if(uWeek) Color.White else Slate500, fontSize = 14.sp) }
                                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(if(uMonth) ForestGreen else Color.Transparent, RoundedCornerShape(8.dp)).clickable{ type = "recurring_month" }, contentAlignment = Alignment.Center) { Text("月", color = if(uMonth) Color.White else Slate500, fontSize = 14.sp) }
                                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(if(uYear) ForestGreen else Color.Transparent, RoundedCornerShape(8.dp)).clickable{ type = "recurring_year" }, contentAlignment = Alignment.Center) { Text("年", color = if(uYear) Color.White else Slate500, fontSize = 14.sp) }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(value = targetDate, onValueChange = {}, label = { Text("计划日期") }, enabled = false, modifier = Modifier.fillMaxWidth().clickable { showDatePicker(true) })
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    Checkbox(checked = isFuzzy, onCheckedChange = { isFuzzy = it }, colors = CheckboxDefaults.colors(checkedColor = ForestGreen, checkmarkColor = Color.White, uncheckedColor = Slate500))
                    Text("模糊提醒 (只关注年月)", fontSize = 14.sp)
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (onDelete != null) OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed)) { Text("删除") }
                    Button(onClick = { onSave(name, type, lastDoneDate, targetDate, interval.roundToInt(), isFuzzy, note) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)) { Text("确认") }
                }
            }
        }
    }
}

fun exportToJson(items: List<TaskItem>): String { val array = JSONArray(); items.forEach { val obj = JSONObject().apply { put("name", it.name); put("type", it.type); put("lastDoneDate", it.lastDoneDate ?: JSONObject.NULL); put("nextDueDate", it.nextDueDate); put("interval", it.interval); put("isFuzzy", it.isFuzzy); put("note", it.note); put("count", it.count); put("isCompleted", it.isCompleted) }; array.put(obj) }; return array.toString() }
fun importFromJson(jsonString: String): List<TaskItem> { val items = mutableListOf<TaskItem>(); val array = JSONArray(jsonString); for (i in 0 until array.length()) { val obj = array.getJSONObject(i); items.add(TaskItem(name = obj.getString("name"), type = obj.getString("type"), lastDoneDate = if (obj.isNull("lastDoneDate")) null else obj.getString("lastDoneDate"), nextDueDate = obj.getString("nextDueDate"), interval = obj.getInt("interval"), isFuzzy = obj.getBoolean("isFuzzy"), note = obj.getString("note"), count = obj.getInt("count"), isCompleted = obj.getBoolean("isCompleted"))) }; return items }