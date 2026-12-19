# MGCModpack 工具箱

一个装在 Android 手机上的工具箱，用于：

- **安装**：把「1.9.2 原版 APK」和「MGCModpack 补丁 zip」在手机上合成，替换 APK 内的文件并用指定密钥签名，输出一个新的安装包（**每次输出新文件，不覆盖旧包、不改动原版**）。
- **地图**：列出已安装的 `.mappack` 整包和文件夹地图，逐个开关。
- **Mod**：列出已安装的 `.modpack` 整包和文件夹 Mod，逐个开关。
- **设置**：申请「所有文件访问权限」（`MANAGE_EXTERNAL_STORAGE`），以便直接读写内部存储根目录的 `MGCModpack` 文件夹。

预编译安装包在 [`apk/MGCToolbox.apk`](apk/MGCToolbox.apk)，直接安装即可。

## 许可证与依赖

**本项目代码采用 MIT 协议开源，零第三方依赖。**

- 所有 Java 源码（`java/com/weihe/mgctoolbox/`）均为本项目自研，MIT 协议。
- APK 签名在端上由自研 `V1Signer` 完成，只使用 JDK / Android 标准库（`java.security`、`java.util.zip` 等），**不引入 apksig / apksigner / BouncyCastle 等任何第三方库**，因此不存在 Apache-2.0 / GPL 等协议依赖。
- 构建脚本 `build.sh` 仅调用本机 Android SDK/JDK 的命令行工具（`aapt2`、`d8`、`zipalign`、`apksigner`），这些是构建期工具，不是运行时依赖。
- UI 的代码拼装风格参考了「唯呵の星链」的布局思路，但代码为本项目独立实现。

> 说明：APK 的 v1 (JAR) 签名格式是公开标准，`V1Signer` 是对该标准的最小实现，未复制任何第三方实现代码。

## 签名密钥

`signing/` 目录存放用于给合成后的安装包签名的密钥：

- `private.pem` —— PKCS#8 私钥（PEM）
- `cert.pem` —— X.509 证书（PEM）

这两份文件放在仓库里是为了**备份、防止丢失**。它们是测试用途的自签名密钥（`CN=MGC Test`），不是任何官方发布密钥。任何人都可以用它们签名，请勿依赖其做身份验证或安全校验。

## 工作原理

1. **合成**：把补丁 zip 里的每个条目按同名覆盖进原版 APK，去掉旧的 `META-INF/*.SF`、`*.RSA`、`MANIFEST.MF` 签名文件。用标准 zip 库重写时会自动丢弃原 APK 的 v2/v3 签名块。
2. **签名**：目标 APK 为 `targetSdkVersion=28`，v1 (JAR) 签名即可安装，无需 v2/v3 和 zipalign 对齐。`V1Signer` 依次生成：
   - `META-INF/MANIFEST.MF`：每个条目解压后字节的 SHA-256 摘要；
   - `META-INF/CERT.SF`：整个 MANIFEST 的 SHA-256 + 每个 section 的 SHA-256；
   - `META-INF/CERT.RSA`：对 CERT.SF 的 PKCS#7 SignedData 签名（SHA256withRSA）。
3. **开关**：读写 `MGCModpack/Mods/ModpackState/ModpackState.xml`、`Maps/MapPackState/MapPackState.xml` 的 `<Entry Key="..." Value="1/0" />`，以及各文件夹内 `<名称>.xml` 的 `WillBeEnabled`，与游戏主体一致。

## 构建

需要本机有 Android build-tools（aapt2/d8/zipalign/apksigner）与 JDK。 bare 工具链可直接复用「唯呵の星链」安卓端的 `toolchain/`。

```bash
# 将本仓库源码与 toolchain 放到纯英文路径后：
bash build.sh
```

产物为带时间戳的 `MGCToolbox-<时间>.apk`，不会覆盖已有文件。

## 目录结构

```
.
├── README.md
├── LICENSE              MIT
├── AndroidManifest.xml  申请 MANAGE_EXTERNAL_STORAGE
├── build.sh             裸工具链构建脚本
├── java/                工具箱源码（含自研 V1Signer）
├── res/                 图标资源
├── signing/             签名密钥备份
└── apk/                 预编译安装包
```
