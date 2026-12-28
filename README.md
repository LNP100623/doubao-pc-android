# 豆包电脑版 · 安卓本地 Linux 容器（Android）

把 Linux 版豆包放进安卓本地跑：root chroot 里的 Ubuntu 24.04 arm64 + 内置 VNC 桌面 + root shell + 无线 ADB + fastboot 刷机工具。

作者：纯爱

## 原理

- 官方「豆包电脑版」只有 Windows / macOS 版本 + 麒麟 V11 软件商店的 Linux 版 `app.web.doubao`（全架构，含 arm64）。
- Windows 版 2.35.12 是 860MB 的 x64 Chromium 147 客户端（Doubao.exe + liblark.dll + WinRT / VM 组件），Wine/Box64 基本跑不起来。
- 所以本工程走 Linux 路线：APK 用 root 在 `/data/local/tmp/doubao_linux` 建 Ubuntu 24.04 arm64 chroot → `apt install` 豆包 `.deb` → Xvfb + openbox + x11vnc → 内置 RFB 客户端（原生 Java，非网页）看桌面。

## 功能入口（主界面）

① 部署 Ubuntu 容器 ② 安装工具链 ③ 启动 Linux 桌面（VNC） ④ 导入豆包 .deb ⑤ 启动豆包

终端·容器 / 终端·安卓 su ｜ 无线 ADB ｜ 刷机·fastboot ｜ KSU 模块管理

## 使用

1. 安装 release/豆包电脑版-v2.0.0.apk → KernelSU 授权 root
2. ① → ② → ③（看到 openbox 空桌面）
3. 麒麟 V11 机器上 `apt download app.web.doubao` 拿 arm64 deb → ④ 导入 → ⑤ 启动
4. 无线调试：设置 → 开发者选项 → 无线调试 → 使用配对码配对设备 → APP「无线 ADB → adb pair」→ adb connect
5. 刷机：USB OTG 接设备 → 「刷机 · fastboot → USB 授权」→ fastboot devices

## 目录

- `app/` Android 源码（Java）+ assets shell 脚本 + build.sh（aapt2/javac/d8 手工构建）
- 详细说明见 release 附件《豆包电脑版-使用说明.md》

## 已知限制

- 未真机验证（云端 Linux 构建；已在本机 x86 Ubuntu 24.04 chroot 验证 tools.sh / desktop.sh / x11vnc 5901 与 VNC 协议，arm64 rootfs URL 已验证 200）
- 麒麟 `app.web.doubao` 不在公共源，需要自己从麒麟 V11 机器 `apt download` 提供 deb
- 中文输入靠 xdotool；VNC 为 Raw 编码 1024x640
