# 中文 / English — Android 2×1 一键切换系统语言桌面小组件

专为 **Samsung Galaxy S21 5G (One UI 6.1 / 7.0)** 及 Android 8.0–15 设计的极简美观 **2×1 桌面小组件**，点一下即可在 **中文** 和 **English** 之间无缝切换系统语言。

---

## ✨ 特性亮点

- **2×1 精致胶囊小组件**：专为 Galaxy S21 5G One UI 桌面比例（`2×1`）打磨，自动适配浅色 / AMOLED 深色模式，当前语言高亮显示。
- **点一下秒切系统语言**：点击桌面小组件的 `中文 / EN` 胶囊，直接在中英文之间切换整个 Android 系统语言（同时保留其他次选语言列表）。
- **点进去显示「中文 / English」**：点击应用图标或小组件右侧 `›` 按钮，打开精致的一键双语卡片界面，直观展示 **中文 / English** 并支持随时切换。
- **安装极简**：内置 **「一键添加到桌面 (2×1)」** 按钮（One UI 原生固定小组件弹窗），无需在组件抽屉里翻找。
- **附带快捷面板磁贴 (Quick Settings Tile)**：下拉三星控制中心也可以一键切换中英文。
- **支持区域偏好**：自由选择 `简体中文 (zh-CN)` / `繁體中文 (zh-TW)` 与 `English (US)` / `English (UK)`。

---

## 📥 直接下载安装 (APK)

- **直接点击下载安装包 (1.7 MB，已签名)**：[LangSwitchWidget-v1.0.0.apk](releases/LangSwitchWidget-v1.0.0.apk?raw=true)（或前往 **[Releases 页面](../../releases/latest)** 下载）
- 在 **Samsung Galaxy S21 5G** 上点击已下载的 APK 安装（如提示「未知来源应用」，允许即可）。
- 打开 **「中文/English」** 应用，点击 **「一键添加到桌面 (2×1)」** 即可将 2×1 小组件放到主屏幕。

---

## ⚡ 首次使用：一次性授权（1 分钟搞定，重启永久有效）

由于 Android 系统安全限制，普通第三方应用需要以下两项一次性权限才能直接修改系统语言（**无需 Root**）：

1. **允许修改系统设置**：在应用内点击 **「去开启」**，打开开关即可。
2. **系统语言切换权限 (`CHANGE_CONFIGURATION`)** — 任选以下一种方式：
   - **方式 A（免电脑，推荐 — Shizuku）**：
     1. 安装并开启 [Shizuku](https://shizuku.rikka.app/download/)（三星 S21 5G 支持「无线调试」直接在手机上启动）。
     2. 打开本应用，点击 **「Shizuku 一键授权」**。
     3. 授权完成后即为永久权限，**之后即使关闭 Shizuku 或重启手机，桌面 2×1 小组件依然可以一键秒切！**
   - **方式 B（电脑 ADB 一行命令）**：
     手机开启 USB 调试并连接电脑，在终端执行一次即可（卸载前永久有效）：
     ```bash
     adb shell pm grant com.eucagit.langswitch android.permission.CHANGE_CONFIGURATION
     ```
   - **方式 C（Root 设备）**：直接在应用内点击 **「Root 授权」**。
   - **免授权模式**：未授权时，点击小组件也会贴心跳转至应用界面并提供直达系统语言设置的快捷入口。

---

## 🛠️ 本地编译

```bash
./gradlew testDebugUnitTest assembleRelease
```

编译产物位于 `app/build/outputs/apk/release/`。

## 📄 License

MIT License
