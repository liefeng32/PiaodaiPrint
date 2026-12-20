# 飘带打印 · Piaodai Print

面向 FD4022 兼容热敏飘带打印机的 80 × 1000 mm 双联挽联打印 Android 应用。  
原生 Kotlin + Jetpack Compose，包含结构化竖排排版引擎、模板库、PNG 导出、蓝牙 SPP 打印队列，以及 FD4022 兼容的图形打印协议实现。

> **非官方项目**：本项目是独立开源项目，与福道科技、NMark 或任何原厂 App 的作者没有关联，也没有获得其授权或支持。文中的 FD4022、NMark 等名称仅用于说明兼容性。  
> 本项目不包含原厂 APK、反编译代码、原厂字体、Logo 或截图。

## 当前版本

- 应用名：飘带打印
- 包名：`com.piaodai.print`
- 版本：1.1.0（versionCode 10，开源版）
- 最低系统：Android 8.0（API 26）；targetSdk 34
- 许可：Apache-2.0（字体为 SIL OFL 1.1，详见 [`FONT-LICENSES.md`](FONT-LICENSES.md)）
- 仓库不包含签名密钥或任何密码；release 构建需要自备 keystore。
- 正式版本的证书指纹与验签方式见 [`RELEASE-SIGNING.md`](RELEASE-SIGNING.md)。

1.1.0 是首个为公开开源整理的版本：6 个内置字体全部使用 SIL OFL 1.1 开源字体；仓库不包含签名材料或私有说明；补齐许可证、第三方声明和免责声明。打印协议与排版引擎的行为保持不变。

## 功能

- **竖排排版引擎**：按真实字形墨迹计算安全区，自动寻找最大字号；支持左联标题分列、右联辈分分组/成员列、左右联首尾对齐、同排名姓名首字/末字对齐、自动/手动字号、店名、燕尾、回纹/双线/单线花边、缺字回退。
- **模板**：12 个内置模板（含多辈分、空白模板）以及自定义模板的保存/重命名/删除；模板数据只保存在本机。
- **字体**：6 个字体选项，全部为 SIL OFL 1.1 开源字体。
- **打印**：经典蓝牙 SPP 串行打印队列；连接重试、发送超时、取消、失败重试、再印一份、演示打印机、前台保活。
- **FD4022 兼容协议**：接口握手 + TSPL 风格页面命令 + `GRAPHEX`/TOPIX 压缩位图；兼容路径详见下文。保留 CPCL、ESC/POS、TSPL 作为实验性备用协议。
- **导出与历史**：可导出两张 640 × 8000 的 1:1 PNG；最近 60 条保存/打印历史。
- **隐私**：没有申请网络权限，不发起网络请求；模板和历史保存在本地。

## 打印协议（FD4022 兼容路径）

默认协议 id 为 `nmark_topix`。在长图（1000 mm）模式下，它按以下顺序发送：

1. SPP 连接后发送接口选择与状态查询命令：
   - `DIAGNOSTIC INTERFACE 401 BLUETH`
   - `DIAGNOSTIC REPORT 131 ERRSTATUS`
2. TSPL 风格页面头：
   - `SIZE 80 mm,1000 mm`
   - `GAP 0 mm,0 mm`
   - `SPEED 2`、`DENSITY 8`、`OFFSET 0 mm`、`REFERENCE 0,0`
   - `SET RIBBON OFF`、`SET CUTTER OFF`、`DIRECTION 0,0`
   - `SET PEEL OFF`、`SET TEAR OFF`、`CODEPAGE 936`、`CLS`
3. 位图按 832 行为一带，原始 640 × 8000 位图先旋转 180°，再按 TOPIX 压缩；每带发送：
   - `GRAPHEX 0,0,640,<行高>,<压缩字节数>,` + 压缩数据 + 换行
4. 所有带发送完后发送 `PRINT 1,1`。

位图使用 MSB 在左、`1 = 着墨`的 1-bit 格式。TOPIX 压缩会先对相邻行做异或，再按 8/64/512 字节的层级写入掩码和非零数据。测试中的逐字节协议回归样本可以验证该实现。

实际使用中有几个边界需要注意：

- 该协议是为互操作而实现的，不是官方公开规范；不同固件版本可能需要调整页面参数或握手命令。
- 当前只发送 `ERRSTATUS` 查询，不解析打印机回包。队列显示“已发送”只表示数据已完整写入 socket，不保证物理出纸已经完成。
- 协议将连续介质、热敏、速度 2、浓度 8、偏移 0 当作当前固定值；原厂设备上如果页面偏移/速度/浓度不同，需要在代码中自行调整。
- 左右两联目前在队列中是两个独立标签作业；它们共用同一连接，但各自带一个页面头和 `PRINT`。

其他三个协议（CPCL、ESC/POS、TSPL）保留作实验性备用，和 FD4022 兼容路径没有直接关系。

## 字体

内置字体全部来自可再分发的 OFL 字体，均未修改。界面中的字体标签为：

| 标签 | 字体 | 说明 |
|---|---|---|
| 马善政楷书 | Ma Shan Zheng | 默认字体，毛笔楷书风格 |
| 志莽行书 | Zhi Mang Xing | 行书风格 |
| 思源宋体 | Source Han Serif CN | 宋体 |
| 思源宋体（繁） | Source Han Serif TW | 繁体字形覆盖 |
| 思源黑体 | Source Han Sans CN | 黑体 |
| 草书 | Liu Jian Mao Cao | 毛草书风格 |

字体文件及完整许可证位于 `app/src/main/assets/fonts/`。来源、许可证文件对应关系和版本信息见 [`FONT-LICENSES.md`](FONT-LICENSES.md)。旧版本的字体 id（`xingkai`、`kaiti`、`lishu` 等）被保留，以免已保存的草稿无法打开。

部分展示字体只覆盖常用汉字（约 7000 字），生僻字会自动回退到 Android 系统宋体。若对是否回退有疑问，可在排版报告或导出校样中检查。

## 构建

环境要求：

- JDK 17
- Android SDK Platform 34
- Android Build-Tools 34.0.0
- Gradle Wrapper 8.7（仓库已包含）

```bash
./gradlew :app:testDebugUnitTest --no-daemon
./gradlew :app:assembleDebug --no-daemon
```

`assembleDebug` 会生成带 `.debug` 后缀、使用 Android 调试签名的可安装包，适合本地预览；不要把它作为正式发布包。

在普通 x86_64 Linux / macOS / Windows 上，直接使用上面两条 Gradle 命令即可。仓库里的 `scripts/build.sh` 另外处理了在 Android 手机的 ARM64 proot 中使用 Termux AAPT2 的特殊情况，普通桌面环境不需要理会。

### 安装到设备

调试包可以与正式包同时安装（包名后缀 `.debug`）。正式包和调试包都使用经典蓝牙 SPP，不依赖 BLE。首次使用时需要授予“附近的设备”权限；Android 12 以下的旧系统还会请求存储权限，用于把 PNG 导出到公共下载目录。

## Release 签名

**仓库不包含发布签名密钥。** 正式发布前请自行生成并妥善备份：

```bash
cp keystore.properties.example keystore.properties
# 编辑 keystore.properties，或用环境变量/CI secrets 生成该文件
keytool -genkeypair -v -keystore signing/release.jks -alias release \
  -keyalg RSA -keysize 2048 -validity 10000 -storetype PKCS12
./gradlew :app:assembleRelease --no-daemon
```

如果 `keystore.properties` 不存在，Gradle 仍可构建 release 变体，但产物不会带上发布签名，需要自行签名后再分发。

- 不要把 `keystore.properties`、`*.jks` 或 `*.keystore` 提交到 Git；`.gitignore` 已排除它们。
- 同一包名的后续升级必须使用同一把发布密钥。请把密钥保存在安全位置，不要放进仓库、聊天记录或公开 CI 日志。
- 首个公开开源版本 v1.1.0 使用一把新的发布证书；在此前的私有版本或旧测试包上覆盖安装会因签名不同而失败，需先卸载旧版。
- 如果团队使用 GitHub Actions 发布，可将密钥作为加密 secret 使用；本仓库的默认 CI 只运行测试和构建 debug 包。

## 目录结构

```
PiaodaiPrint/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── assets/
│       │   │   ├── fonts/                  # 6 个 OFL 字体及许可证
│       │   │   └── licenses/               # 项目许可证、NOTICE
│       │   ├── java/com/piaodai/print/
│       │   │   ├── data/                   # 偏好、模板库、历史
│       │   │   ├── layout/                 # 纯 Kotlin 竖排排版引擎
│       │   │   ├── model/                  # 数据模型、JSON 编解码
│       │   │   ├── print/                  # 协议、蓝牙、队列、前台服务
│       │   │   ├── ui/                     # Compose 界面、绘制
│       │   │   └── util/
│       │   └── res/
│       └── test/                           # 34 个 JVM 单元测试
├── scripts/build.sh
├── gradle/wrapper/
├── .github/workflows/android.yml
├── LICENSE
├── NOTICE.md
├── FONT-LICENSES.md
├── keystore.properties.example
└── README.md
```

关键文件：

- `print/NMarkTopixProtocol.kt`：FD4022 兼容图形协议、TOPIX 压缩、832 行分带
- `print/PrintProtocol.kt`：协议接口/注册表、CPCL/ESC-POS/TSPL 实现
- `print/BluetoothPrinterManager.kt`：SPP 连接、重试、发送超时、取消
- `print/PrintQueue.kt`：串行队列、渲染、进度、历史、演示打印
- `layout/LayoutEngine.kt`：字号拟合、安全区、列/排分配、对齐规则

## 测试

当前共有 **34 个 JVM 单元测试**：

- `LayoutEngineTest`（14）：基本排版、姓名数量/字数混排、分组、长标题、店名、燕尾、花边、内置模板一致性、对齐规则、手动字号。
- `RealFontMetricsLayoutTest`（5）：用接近真实字体的最坏行框/墨迹度量复测排版，并检查全部内置模板的对齐。
- `PrintProtocolTest`（10）：CPCL/ESC-POS/TSPL 包装、RasterImage、注册表、FD4022 握手、TOPIX 压缩逐字节参考、832 行分带。
- `JsonCodecTest`（5）：文档/模板/历史 JSON 往返、坏 JSON 容错、字体与字号字段。

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```

测试报告：`app/build/reports/tests/testDebugUnitTest/index.html`（构建后生成）。

## 已知限制

- 这是针对特定 FD4022 兼容打印机的互操作实现，不是通用标签打印软件。其他型号或不同固件可能需要不同协议。
- 尚未解析打印机的状态返回、缺纸/卡纸/完成等信息；“已发送”不等于“已打印”。
- 固定 80 × 1000 mm 幅面与 8 dot/mm 栅格；尺寸参数未做成可调。
- 部分字体覆盖范围有限，生僻字会回退到系统字体；排版结果会随设备字体回退而变化。
- 目前没有多页合批的“单页面头”模式，左右联各自是一个完整作业。
- 不提供原厂技术支持或保修；打印耗材、纸张和传感器检查仍需按设备手册进行。

## 许可证

- 项目代码：**Apache License 2.0**，见 [`LICENSE`](LICENSE)。许可证也随 APK 的 `assets/licenses/APACHE-2.0.txt` 分发。
- 内置字体：**SIL Open Font License 1.1**，见 `app/src/main/assets/fonts/OFL-*.txt` 与 [`FONT-LICENSES.md`](FONT-LICENSES.md)。
- 第三方软件与免责声明：见 [`NOTICE.md`](NOTICE.md)。

## 致谢

- Android Open Source Project、AndroidX、Jetpack Compose、Kotlin。
- 字体：Ma Shan Zheng、Zhi Mang Xing、Liu Jian Mao Cao（Google Fonts 社区）；Source Han Serif / Source Han Sans（Adobe）。它们均以 SIL OFL 1.1 发布。
- 所有在设备上直接或间接帮助验证打印流程的硬件和工具维护者。
