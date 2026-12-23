# 控糖伙伴

Android 血糖记录应用，基于 Kotlin、Jetpack Compose、Material 3、Room 与 Hilt 构建。

## 主要功能

- 血糖记录录入与时段/状态自动评估
- 今日与多周期趋势分析
- 历史记录检索、筛选与日历视图
- 测量与用药提醒及餐后倒计时
- 桌面小组件（2×2 快速记录、4×2 血糖概览隐私遮蔽、2×2 餐后计时）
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

## 应用更新与发布清单

冷启动和手动检查共用 `https://apk.gaminghot.site/latest.json`。客户端默认优先用镜像。布尔值 `ossDownloadEnabled` 为 `false` 时，只从同版 GitHub 下载 APK。镜像下载或校验失败时，同样用清单中的大小和 SHA256 校验同版 GitHub 文件。清单请求失败、超时或内容无效时，改查 GitHub 正式 `releases/latest`，只接受指定文件名、下载地址、大小和 `sha256:` 摘要。GitHub 不提供 Android 版本码，客户端从签名 APK 读取并要求高于已安装版本。安装前再次校验包名、当前签名、版本、大小和摘要，由用户确认安装。

### 本地生成

将 Android SDK Build Tools 的 `apksigner` 和 `aapt` 加入 `PATH`。以下命令还需要 Python 3、`curl` 和 `jq`。在仓库根目录执行，按实际版本替换最终签名的 APK 文件名。脚本检查签名有效性、包名和文件名，从 APK 读取版本名及版本码，计算大小和 SHA256。所有命令只生成本地候选文件。任何一步失败都要停止，禁止使用残留文件。

**首次初始化**。仅在通过发布记录和存储端确认从未发布过清单时执行。`--initial` 明确生成 `ossDownloadEnabled=true`，默认从 OSS 下载。

```bash
python3 scripts/generate_latest.py blodyblood-1.4.0.apk --initial > latest.next.json &&
jq -e '.ossDownloadEnabled == true' latest.next.json
```

**后续发版**。每次重新获取线上清单，继承原布尔值，包括 `false`。`--previous` 和 `--initial` 必须且只能选一个。遇到 403、超时、文件缺失、解析失败、开关缺失或类型错误时，先恢复读取或核实并修复原清单，禁止改用 `--initial`。

```bash
curl -fsS --max-time 20 https://apk.gaminghot.site/latest.json -o current.json &&
python3 scripts/generate_latest.py blodyblood-1.4.0.apk --previous current.json > latest.next.json &&
jq -e --slurpfile old current.json '.ossDownloadEnabled == $old[0].ossDownloadEnabled' latest.next.json
```

**停用或恢复**。每次先重新获取当前清单。停用时执行第一组命令。恢复前先验证同版 OSS 文件，再单独执行第二组命令。两组均只改开关。

```bash
# 停用
curl -fsS --max-time 20 https://apk.gaminghot.site/latest.json -o current.json &&
jq -e 'select(.ossDownloadEnabled == true) | .ossDownloadEnabled = false' current.json > latest.next.json
```

```bash
# 恢复
curl -fsS --max-time 20 https://apk.gaminghot.site/latest.json -o current.json &&
jq -e 'select(.ossDownloadEnabled == false) | .ossDownloadEnabled = true' current.json > latest.next.json
```

### 上线前核对与发布顺序

1. 发新版时提升版本名和版本码。用 `apksigner verify --print-certs` 核对最终 APK 与上一正式版证书摘要一致。将同一文件作为 `vX.Y.Z` 正式版的 `blodyblood-X.Y.Z.apk` 资产，核对 GitHub 返回的 `size` 和 `digest`。
2. 启用镜像前，先将同一文件放到 `releases/vX.Y.Z/blodyblood-X.Y.Z.apk`。从候选清单的 `githubUrl` 和启用时的 `apkUrl` 取回文件，逐一核对字节数和 SHA256。镜像无法验证时禁止开启，始终验证 GitHub 文件。
3. 检查 `jq . latest.next.json` 的版本、地址、大小、摘要和开关。仅切换开关时，用 `diff -u current.json latest.next.json` 确认其他字段未变。替换前重新核对线上清单，若发生变化则重新生成并复核，防止覆盖刚执行的停用操作。首次初始化则再次确认尚无清单。
4. 最后才替换 `latest.json`，设置 `Cache-Control: no-cache` 并回读核对。开关在下次检查时生效，不中断已经开始的下载。
