# DSH Go 接入豆包 CLI（自定义 ACP Agent）指南

> 2026-12-28 · 实测在手机本机 DSH Go 引擎（Ubuntu 24.04 aarch64 PRoot 容器）跑通。
> 豆包 CLI 2.42.1 原生支持 Linux ARM64；用 `doubao acp serve` 在 DSH Go「自定义 Agent」里注册，豆包 App 扫码登录，走豆包账号额度，**不用 API Key**。

## 原理

- 豆包 CLI `@bytedance/doubao-cli` 2.42.1：`os: linux`、`cpu: arm64`，安装脚本按 `process.arch` 自动选 `doubao-cli-2.42.1-linux-arm64-signed.tar.gz`。
- 豆包 CLI 自带 agent loop、本地文件操作和命令执行工具；`doubao acp serve` 通过 stdio 说 ACP v1。
- DSH Go「自定义 Agent」页面：任何支持 ACP 的命令行 agent 都能加进来，在这台主机上运行；只存 `label`、`command`、`args`，不拼 shell。
- DSH Go 的「模型渠道」不用配：豆包 CLI 用登录态 + 豆包账号额度。

## 1. 在 DSH Go 终端里安装

全部功能 → 终端（跑在手机本机的 Ubuntu aarch64 容器里）。

```bash
apt update && apt install -y nodejs npm curl
node -v   # 需要 >= 18

npm config set registry https://registry.npmmirror.com
npm install -g @bytedance/doubao-cli --foreground-scripts
doubao --version   # doubao 2.42.1
```

补系统库（容器最小系统缺 NSS/GLib，不补会报 `[AhaNet] initialization failed: TNet load`，共享服务一启动就退）：

```bash
apt install -y libnss3 libnspr4 libglib2.0-0t64
ldd ~/.local/share/doubao_cli/app/current/libsscronet.so | grep -c "not found"   # 应为 0
```

## 2. 登录

```bash
doubao login --qr=png
```

终端太窄（<60 列）时 `--qr=small` 会失败，所以用 png。拿到输出里的 `QR_IMAGE=...` 路径后，在另一个终端页签：

```bash
cp <QR_IMAGE 路径> ~/workspace/qr.png
python3 -m http.server 8765 --directory ~/workspace
```

手机浏览器开 `http://127.0.0.1:8765/qr.png` → 截图 → 豆包 App → 扫一扫 → 相册选截图 → 确认。
二维码几分钟就过期（过期重跑），扫完 `Ctrl+C` 关掉 http 服务。

验证：

```bash
doubao auth status --verify   # 登录成功，账号已通过验证
```

## 3. 注册到 DSH Go

「外部 Agent / Agent 设置」→「自定义 Agent」→「添加 Agent」：

- 名称：`豆包`
- 命令：`doubao acp serve --permission-mode auto`

保存后新建对话，顶部后端显示「豆包」。实测能调工具：让它 `跑 uname -m 看看，再列一下当前目录的文件`，它会返回 `已完成 · 2 次工具调用` 并给出结果。

## 4. 坑（实测踩过）

- 终端 TTY 下直接 `doubao -p ...` / `doubao model list` / `doubao acp serve` 会报 `internal_error: 无法连接标准输入，任务未启动。详细原因：Permission denied (os error 13)`（PRoot 下 TTY 交给共享服务被拒）。**管道 stdin 正常**：`echo "hi" | doubao -p -` 能回答；`(sleep 4) | timeout 4 doubao acp serve` 会撑到超时（rc=124）。DSH Go 启动 ACP 后端就是管道 stdio，不受影响。
- 日志里 `Failed to read /proc/sys/fs/inotify/max_user_watches` 是干扰项，不致命。
- 日志在 `~/.local/share/doubao_cli/logs/native/doubao-*.log`，排查看它。
- npm 11 会 warn `install-scripts`，postinstall 其实已执行，可忽略。

## 5. 权限与能力边界

- `--permission-mode default|auto|plan|bypass_permissions`，`-y/--yolo` = 全放行（`--dangerously-bypass-approvals-and-sandbox`）。
- 容器里的 root 是 PRoot 假 root，不是真机 root。要碰真机：`apt install -y android-tools-adb android-tools-fastboot python3`，开无线调试后 `adb connect 127.0.0.1:<端口>`，KSU 已授权 shell 时 `adb shell su -c "命令"` 可操作 `/data/adb/modules` 等。
- 终端是主机常驻终端，离开页面不丢、下次自动接回；只有关页签或重置本机引擎才会清掉，重置后要重装。

## 6. 其他用法

- `doubao`：TUI 交互
- `echo "…" | doubao -p -`：单次任务（用管道，不要直接 `-p "…"` tty 模式）
- `echo "…" | doubao -p - -c`：续聊
