# 提醒权限面板回归验证

## 修复范围

基线为 `main` 的 `36ba7b9`（v1.5.0，版本码 7）。`6888b98` 给权限面板外层 `Column` 增加了纵向滚动，同时保留正文的 `weight(1f, fill = false)`。外层滚动提供无限高度，正文权重分配得到零高度，因此只剩拖动条和“完成”。

修复只移除 `ReminderPermissionBottomSheet` 外层的 `verticalScroll`。正文继续独立滚动，“完成”保留在滚动区外。点击绑定、权限检查、系统设置 Intent 和提醒业务规则保持原样。版本更新为 v1.5.1，版本码 8。

## 可重复运行的 Android UI 测试

脚本为 `scripts/test_reminder_ui.py`，使用 Python 3、ADB 和 SDK 自带 UI Automator。没有增加应用依赖、测试框架或模拟权限服务。

准备 JDK 17、Android SDK 35、Android 14/API 34 的 `Pixel_7` AVD。通过环境变量指定 SDK 和 JDK，不把本机路径写入仓库。构建和运行：

```sh
./gradlew assembleDebug assembleRelease testDebugUnitTest --console=plain
python3 scripts/test_reminder_ui.py \
  --apk app/build/outputs/apk/debug/app-debug.apk \
  --output build/ui-regression/fixed-layout
```

每次运行只读取指定 AVD 的配置，并在临时目录创建全新的数据盘。脚本不连接已有设备，不读取原 AVD 数据。所有 ADB 命令指定新模拟器序列号。测试设备关闭 Wi-Fi 和移动数据，退出时停止模拟器并删除临时数据。`pm clear`、权限开关、测试提醒和字体设置均只作用于该临时设备。

可使用 `--avd` 指定另一个已有的 API 34 AVD 配置。`--profile` 与 `--case` 可以重复指定，用于复现单项失败：

```sh
python3 scripts/test_reminder_ui.py \
  --apk build/ui-regression/v1.5.0-debug.apk \
  --output build/ui-regression/old-layout \
  --profile regular-day --profile compact-night \
  --case banner --case gear
```

旧 APK 应返回非零退出码，且失败点为权限面板正文没有可见面积。新 APK 应通过。旧 APK 必须来自未修复的 v1.5.0 源码；不能用改变测试断言的方式制造失败。

| 配置 | 分辨率 | 密度 | 字体 | 模式 |
|---|---|---|---|---|
| regular-day | 1080 × 2400 | 420 dpi | 1.0 | 日间 |
| regular-night | 1080 × 2400 | 420 dpi | 1.0 | 夜间 |
| compact-day | 840 × 1470（320 × 560 dp） | 420 dpi | 2.0 | 日间 |
| compact-night | 840 × 1470（320 × 560 dp） | 420 dpi | 2.0 | 夜间 |

每组配置执行以下用例：

- `banner`：通知关闭时点击黄色卡片的“去设置”，核对标题、权限正文和“完成”的可见边界，实际点击通知设置与精确闹钟设置，核对前台系统 Activity 和应用名称。
- `gear`：从页面齿轮重复上述流程，避免遗漏共享面板的第二个入口。
- 两个权限用例都会在真实系统页打开对应开关，返回原面板后检查文案已刷新；滚动找到下方权限行并点击，最后点击“完成”，确认弹窗关闭。
- `adjacent`：选餐、1 小时计时、放纵餐标记、拒绝首次通知授权后继续计时、取消计时；提醒编辑页进入系统通知设置并返回，实际保存和重新打开提醒，放弃修改、取消删除、确认删除。

脚本使用 UI Automator 窗口层级中的实际可见边界，拒绝零尺寸节点，且必须通过屏幕点击完成跳转或关闭。仅有文本节点存在不能让测试通过。每个关键步骤保存 PNG 和 XML，动作日志记录滑动、点击、边界和跳转结果。`result.json` 记录 APK 摘要、设备 API、显示配置及逐项结果。

## 同类弹窗检查

- 选餐面板：单层纵向滚动，餐次按钮的 `weight` 属于横向 `FlowRow`，没有本次冲突。
- 提醒编辑页：滚动正文和固定保存按钮；选择类型的权重属于横向布局。通知说明、取消计时、放弃修改和删除确认使用 `AlertDialog`。
- 成员切换面板：外层高度受限，只有成员列表使用权重和滚动，未发现本次组合。
- 记录详情、高级筛选、备份密码和解锁面板：滚动正文内的权重用于横向行，未发现本次组合。
- 趋势说明、目标说明和导出日期面板没有本次嵌套滚动组合。本轮不改这些页面，也不将结构检查当作设备验收。

## 发布门槛

本轮只生成本地产物和本地提交，不推送、不打远程标签、不上传 APK、不改更新清单。

发布前须完成独立设备验收，冻结最终提交，并核对最终签名包的版本、版本码、包摘要和上一正式版签名兼容性。最终签名 APK 需重新跑上述 UI 流程。未签名的 release 构建产物不能作为可安装正式包发布。

独立验收还应覆盖实际通知送达、后台和重启恢复、厂商通知设置页、升级保留用户数据，以及本轮未覆盖的 Android 版本。上传、清单继承和完整下载校验按仓库发布流程执行；当前工作不代表这些门槛已通过。
