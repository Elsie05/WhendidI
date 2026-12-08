# When did I

> When did I do it last time —— 一个记录「上次是什么时候做的」的提醒应用。

- 用来管理生活中的**循环事项**（剪头发、换滤芯、约见朋友……）和**单次待办**，并按时间自动分组，提醒你「这个月可能要做」「下个月可能要做」。
- 点击右侧 release下载安装包

## 功能特性

- **循环提醒**：支持按「周 / 月 / 年」设置间隔；常用场景用 1–12 个月的极简滑块，特殊需求走自定义间隔面板。
- **单次事项**：指定一个计划日期，完成后标记为已完成。
- **智能分组**：按到期时间自动分为「这个月可能要做 🗓️」「下个月可能要做 🔮」「其他事项 🗂️」，其他事项可折叠。
- **模糊提醒**：只关注年月（如「某年某月」），无需精确到日。
- **坚持次数**：循环事项自动累计完成次数（如「第 N 次」）。
- **延后**：一键把事项推迟 1–6 个月。
- **备注**：为每个事项添加说明。
- **数据备份与恢复**：导出为 JSON 文件，或从文件导入恢复。
- **纯本地存储**：数据仅保存在设备本地，无联网、无账号、无云同步。

## 技术栈

| 类别 | 技术 |
|------|------|
| 语言 | Kotlin |
| UI | Jetpack Compose + Material 3 |
| 本地存储 | Room（+ KSP 注解处理）|
| 架构 | ViewModel + StateFlow + Coroutines |
| 构建 | Gradle 9.1.0 / AGP 8.7.3 / Kotlin 2.0.21 |
| SDK | minSdk 24 / targetSdk 36 / compileSdk 36 |

## 项目结构

```
app/src/main/java/com/elsie/when/
├── MainActivity.kt     # 入口、Compose 界面（列表 / 详情弹窗 / 编辑表单）
├── TaskViewModel.kt    # 业务逻辑：分组排序、下次到期计算、增删改查、备份恢复
├── TaskDatabase.kt     # 数据层：Room 实体 TaskItem / DAO / AppDatabase 单例
└── ui/theme/           # Compose 主题（颜色 / 字体）
```

## 构建与运行

环境要求：Android Studio、JDK 21、Android SDK（`compileSdk 36`）。

```bash
# 克隆
git clone https://github.com/Elsie05/WhendidI.git

# 构建 Debug APK（Windows 使用 gradlew.bat）
./gradlew assembleDebug
```

生成的 APK 位于 `app/build/outputs/apk/debug/`。

> 构建前请确保本地已通过 Android Studio 生成 `local.properties`（包含 SDK 路径），该文件不会纳入版本控制。

## 备份文件格式

导出/导入使用 JSON 数组，每一项结构如下：

```json
{
  "name": "更换净水器滤芯",
  "type": "recurring_month",
  "lastDoneDate": "2026-12-01",
  "nextDueDate": "2027-03-01",
  "interval": 3,
  "isFuzzy": false,
  "note": "型号 XXX",
  "count": 4,
  "isCompleted": false
}
```

`type` 取值：`recurring_week` / `recurring_month` / `recurring_year`（循环）、`onetime`（单次）。

## 隐私说明

- 应用不申请网络权限，所有数据仅存储在本机 Room 数据库中。
- 备份文件由用户手动指定导出位置，应用不会自动上传。

## License

本项目暂未指定开源许可证。如需使用请与作者联系。
