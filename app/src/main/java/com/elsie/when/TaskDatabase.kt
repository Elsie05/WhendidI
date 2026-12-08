package com.elsie.`when`

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

//数据层

// 定义数据实体，规定了每个事项的结构
@Entity(tableName = "when_did_i_items")
data class TaskItem(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: String, // 'recurring' | 'onetime'
    val lastDoneDate: String?,  // 允许为null
    val nextDueDate: String,
    val interval: Int,
    val isFuzzy: Boolean,
    val note: String,
    val count: Int = 0,
    val isCompleted: Boolean = false // 主要用于单次提醒
)


// 数据访问对象，处理增删改查
@Dao
interface TaskDao {
    @Query("SELECT * FROM when_did_i_items")
    fun getAllItems(): Flow<List<TaskItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: TaskItem)

    @Update
    suspend fun updateItem(item: TaskItem)

    @Delete
    suspend fun deleteItem(item: TaskItem)
}

// 数据库
@Database(entities = [TaskItem::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao

    // 只创建一个数据库（单例模式）
    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "when_did_i_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}