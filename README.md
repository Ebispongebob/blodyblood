# 控糖伙伴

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

## 应用更新与发布清单

冷启动和手动检查共用 `https://apk.gaminghot.site/latest.json`。客户端默认优先用镜像。布尔值 `ossDownloadEnabled` 为 `false` 时，只从同版 GitHub 下载 APK。镜像下载或校验失败时，同样用清单中的大小和 SHA256 校验同版 GitHub 文件。清单请求失败、超时或内容无效时，改查 GitHub 正式 `releases/latest`，只接受指定文件名、下载地址、大小和 `sha256:` 摘要。GitHub 不提供 Android 版本码，客户端从签名 APK 读取并要求高于已安装版本。安装前再次校验包名、当前签名、版本、大小和摘要，由用户确认安装。

### 本地生成

将 Android SDK Build Tools 中的 `apksigner` 和 `aapt` 加入 `PATH`。用 Python 3 和最终签名的 APK 生成候选清单。示例沿用 1.4.0，发新版时替换文件名。

```bash
python3 scripts/generate_latest.py blodyblood-1.4.0.apk --previous current.json > latest.next.json
```

`current.json` 是当前线上清单的本地副本。脚本检查签名有效性、包名和文件名，从 APK 读取 `versionName` 和 `versionCode`，计算字节数 `size` 与 `sha256`，生成固定的 `apkUrl` 和 `githubUrl`。输入与输出必须用不同文件。缺少副本时省略 `--previous`，生成器默认关闭镜像。旧清单缺少开关也按关闭生成。开关类型错误时生成失败，禁止发布失败的输出。

### 发布顺序

1. 提升版本名和版本码。用 `apksigner verify --print-certs` 核对最终 APK 与上一正式版证书摘要一致。将同一文件作为 `vX.Y.Z` 正式版的 `blodyblood-X.Y.Z.apk` 资产，核对 GitHub 返回的 `size` 和 `digest`。
2. 镜像启用时，先将同一文件放到 `releases/vX.Y.Z/blodyblood-X.Y.Z.apk`。从候选清单的两个下载地址取回文件，逐一核对字节数和 SHA256。镜像无法验证时保持 `false`，必须验证 GitHub 文件。
3. 更新前重新读取线上开关，若期间发生变化，重新生成并复核。最后才替换 `latest.json`，对清单使用 `Cache-Control: no-cache`，回读核对。停用时只把开关改为 `false`，保留版本和校验字段。恢复前单独验证同版镜像，再明确改为 `true`。切勿用旧候选清单覆盖停用操作。开关在下次检查时生效，不中断已经开始的下载。
