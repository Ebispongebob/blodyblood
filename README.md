# BlodyBlood

Android 血糖记录应用，基于 Kotlin、Jetpack Compose、Material 3、Room 与 Hilt 构建。

## 主要功能

- 血糖记录录入与时段/状态自动评估
- 今日与多周期趋势分析
- 历史记录检索、筛选与日历视图
- 测量与用药提醒及餐后倒计时
- PDF / XLSX 报告导出与打印预览
- 加密本地备份与恢复

## 环境要求

- JDK 17
- Android SDK（compileSdk 35，minSdk 26，targetSdk 35）
- 通过环境变量 `ANDROID_HOME` 或本地 `local.properties` 指定 Android SDK 路径

## 构建与测试

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

完整构建并执行单元测试：

```bash
./gradlew assembleDebug testDebugUnitTest
```
