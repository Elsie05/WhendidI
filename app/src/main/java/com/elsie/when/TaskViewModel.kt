package com.elsie.`when`

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// 逻辑层
class TaskViewModel(private val dao: TaskDao) : ViewModel() {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    data class GroupedItems(
        val thisMonth: List<TaskItem> = emptyList(),
        val nextMonth: List<TaskItem> = emptyList(),
        val others: List<TaskItem> = emptyList()
    )

    // 监听数据库+实时分组
    val groupedItems: StateFlow<GroupedItems> = dao.getAllItems()
        .map { items -> groupAndSortItems(items) }
        .stateIn(viewModelScope, SharingStarted.Lazily, GroupedItems())

    private fun groupAndSortItems(items: List<TaskItem>): GroupedItems {
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, 1)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        val nextMonthStart = cal.time

        cal.add(Calendar.MONTH, 1)
        val monthAfterNextStart = cal.time

        val thisMonth = mutableListOf<TaskItem>()
        val nextMonth = mutableListOf<TaskItem>()
        val others = mutableListOf<TaskItem>()

        items.forEach { item ->
            if (item.type == "onetime" && item.isCompleted) {
                others.add(item)
            } else {
                val dueDate = try { dateFormat.parse(item.nextDueDate) ?: Date() } catch (e: Exception) { Date() }
                if (dueDate.before(nextMonthStart)) {
                    thisMonth.add(item)
                } else if (dueDate.before(monthAfterNextStart)) {
                    nextMonth.add(item)
                } else {
                    others.add(item)
                }
            }
        }

        val timeSorter = Comparator<TaskItem> { a, b ->
            val dateA = try { dateFormat.parse(a.nextDueDate) ?: Date(Long.MAX_VALUE) } catch (e: Exception) { Date(Long.MAX_VALUE) }
            val dateB = try { dateFormat.parse(b.nextDueDate) ?: Date(Long.MAX_VALUE) } catch (e: Exception) { Date(Long.MAX_VALUE) }
            dateA.compareTo(dateB)
        }

        val othersSorted = others.sortedWith { a, b ->
            val aIsCompleted = a.type == "onetime" && a.isCompleted
            val bIsCompleted = b.type == "onetime" && b.isCompleted

            if (aIsCompleted && !bIsCompleted) 1
            else if (!aIsCompleted && bIsCompleted) -1
            else timeSorter.compare(a, b)
        }

        return GroupedItems(
            thisMonth = thisMonth.sortedWith(timeSorter),
            nextMonth = nextMonth.sortedWith(timeSorter),
            others = othersSorted
        )
    }

    // 计算下次提醒时间
    private fun calculateNextDate(lastDateStr: String, interval: Int, type: String): String {
        return try {
            val date = dateFormat.parse(lastDateStr) ?: Date()
            val cal = Calendar.getInstance()
            cal.time = date
            when (type) {
                "recurring_week" -> cal.add(Calendar.WEEK_OF_YEAR, interval)
                "recurring_year" -> cal.add(Calendar.YEAR, interval)
                else -> cal.add(Calendar.MONTH, interval) // 兼容 "recurring" 和 "recurring_month"
            }
            dateFormat.format(cal.time)
        } catch (e: Exception) {
            dateFormat.format(Date())
        }
    }

    fun addItem(name: String, type: String, lastDoneDate: String?, targetDate: String, interval: Int, isFuzzy: Boolean, note: String) {
        val nextDueDate = if (type.startsWith("recurring")) {
            calculateNextDate(lastDoneDate ?: dateFormat.format(Date()), interval, type)
        } else {
            targetDate
        }

        val newItem = TaskItem(
            name = name,
            type = type,
            lastDoneDate = if (type.startsWith("recurring")) lastDoneDate else null,
            nextDueDate = nextDueDate,
            interval = interval,
            isFuzzy = isFuzzy,
            note = note,
            count = 0,
            isCompleted = false
        )
        viewModelScope.launch { dao.insertItem(newItem) }
    }

    fun markDone(item: TaskItem) {
        val todayStr = dateFormat.format(Date())
        viewModelScope.launch {
            val updatedItem = if (item.type.startsWith("recurring")) {
                item.copy(
                    count = item.count + 1,
                    lastDoneDate = todayStr,
                    nextDueDate = calculateNextDate(todayStr, item.interval, item.type)
                )
            } else {
                item.copy(count = 1, isCompleted = true, lastDoneDate = todayStr)
            }
            dao.updateItem(updatedItem)
        }
    }

    fun updateItemInfo(item: TaskItem, name: String, type: String, lastDoneDate: String, targetDate: String, interval: Int, isFuzzy: Boolean, note: String) {
        val nextDueDate = if (type.startsWith("recurring")) {
            calculateNextDate(lastDoneDate, interval, type)
        } else {
            targetDate
        }
        val updatedItem = item.copy(
            name = name,
            type = type,
            lastDoneDate = if (type.startsWith("recurring")) lastDoneDate else item.lastDoneDate,
            nextDueDate = nextDueDate,
            interval = interval,
            isFuzzy = isFuzzy,
            note = note
        )
        viewModelScope.launch { dao.updateItem(updatedItem) }
    }

    fun deleteItem(item: TaskItem) {
        viewModelScope.launch { dao.deleteItem(item) }
    }

    fun postponeItem(item: TaskItem, months: Int) {
        val currentDueDate = try { dateFormat.parse(item.nextDueDate) ?: Date() } catch (e: Exception) { Date() }
        val cal = Calendar.getInstance()
        cal.time = currentDueDate
        cal.add(Calendar.MONTH, months)
        val newDueDate = dateFormat.format(cal.time)

        val updatedItem = item.copy(nextDueDate = newDueDate)
        viewModelScope.launch { dao.updateItem(updatedItem) }
    }

    fun restoreData(newItems: List<TaskItem>) {
        viewModelScope.launch {
            val currentItems = dao.getAllItems().first()
            currentItems.forEach { dao.deleteItem(it) }
            newItems.forEach { dao.insertItem(it) }
        }
    }
}