# DSH Go 接入豆包 CLI（自定义 ACP Agent）指南

> 2026-12-28 · 豆包 CLI 2.42.1 已原生支持 Linux ARM64（`linux-arm64` 制品），直接装进 DSH Go 的 aarch64 Ubuntu 容器，不需要 box64。
> 接入方式：DSH Go「自定义 Agent（ACP 后端）」→ `doubao acp serve`。登录用手机豆包 App 扫码，走豆包账号额度，**不用 API Key**。

## 原理

- 豆包 CLI `@bytedance/doubao-cli` 2.42.1：`os: linux`、`cpu: arm64`，安装脚本按 `process.arch` 自动选 `doubao-cli-2.42.1-linux-arm64-signed.tar.gz`（sha256 `88235f254b238b5fcc3c5424eaf89fa3917bc966bae6b9ee33102e57e21c2f76`）。
- 豆包 CLI 自带 agent loop、本地文件操作和命令执行工具；ACP 模式 `doubao acp serve` 通过 stdio 说 ACP v1。
- DSH Go「自定义 Agent」页面：任何支持 ACP 的命令行 agent 都能加进来，在这台主机上运行；只存 `label`、`command`、`args`，不拼 shell。
- DSH Go 的「模型渠道」不用配：豆包 CLI 用登录态 + 豆包账号额度，不走渠道。

## 1. 在 DSH Go 终端里安装

打开 DSH Go → 全部功能 → 终端（跑在手机本机的 Ubuntu aarch64 容器里）。

```bash
# 依赖（容器已自带 node >= 18 可跳过）
apt update && apt install -y nodejs npm curl
node -v   # 需要 >= v18

# 安装豆包 CLI（npmmirror 加速；postinstall 会从豆包 CDN 拉 linux-arm64 制品并用 curl 下载）
npm config set registry https://registry.npmmirror.com
npm install -g @bytedance/doubao-cli --foreground-scripts

# 验证
doubao --version   # doubao 2.42.1
which doubao       # 一般是 /usr/local/bin/doubao
```

## 2. 扫码登录（走豆包账号额度）

```bash
doubao login --qr=small
doubao auth status --verify
```

- 终端里打印二维码 → 手机豆包 App 扫码确认。
- 扫不出来换 `doubao login --qr=full`，或 `doubao login --qr=png` 会输出临时 PNG 路径（用文件管理器打开再扫）。
- `doubao model list` 可看当前账号可用模型；`--model` / `--effort` 可指定。

## 3. 先确认它能在容器里干活

```bash
doubao -p "执行 uname -m 并告诉我当前目录有哪些文件"
```

## 4. 接进 DSH Go：自定义 Agent（ACP 后端）

1. DSH Go →「外部 Agent / Agent 设置」→「自定义 Agent」（副标题：任何支持 ACP 的命令行 agent 都能加进来，在这台主机上运行）
2. 点「添加 Agent」：
   - 名称：`豆包`
   - 命令：`doubao acp serve --permission-mode auto`
   （界面把一行按空格拆成 command + args；路径有空格用引号；检测失败时改用绝对路径 `/usr/local/bin/doubao acp serve --permission-mode auto`）
3. 保存后 DSH Go 会探测这个命令，通过后新建对话选「豆包」这个后端。
4. 权限模式 `--permission-mode`：`default` 默认 / `auto` 自动少确认 / `plan` 计划模式 / `bypass_permissions` 或 `-y` 全放行（等于 `--dangerously-bypass-approvals-and-sandbox`，慎用）。
5. 其他参数：`-C /root` 指定默认工作目录；`--skill-dir 目录` 额外加载本地技能；`--model`、`--effort` 选模型/推理强度。

## 5. 让豆包能真正动手（工具）

DSH Go 本机引擎跑在手机的 Ubuntu 上，是 PRoot（用户态）容器：里面的 root 是容器里的 root，**不是真机 root**。豆包 CLI 的 shell 工具就在这个容器里执行。要碰真机/系统：

```bash
apt install -y android-tools-adb android-tools-fastboot python3 git unzip
```

- 手机开无线调试：`adb connect 127.0.0.1:<端口>`（端口看无线调试页）。
- 真机已 root（KSU）并已给 shell 授权时：`adb shell su -c "命令"` 就能动系统文件和 KSU 模块目录 `/data/adb/modules`。
- 或让豆包写脚本，用 `doubao -p "..."` 跑。

## 6. 备选用法（不走 ACP）

- 容器终端直接 `doubao`（TUI 交互）或 `doubao -p "..."`（单次任务）。
- 续聊：`doubao -c -p "..."`（当前目录最近会话）/ `doubao --resume <会话ID> -p "..."`。

## 7. 常见问题

- npm 慢/失败：`npm config set registry https://registry.npmmirror.com`；postinstall 下载地址 `lf-flow-web-cdn.doubao.com`，需要 curl。
- `doubao: command not found`：`npm prefix -g` 看全局 bin 是否在 PATH，直接把绝对路径填到 DSH 自定义 Agent 命令里。
- DSH 检测自定义 Agent 不通过：先跑 `doubao acp serve --help`，再 `doubao auth status` 确认已登录，最后用绝对路径。
- 登录失效：重新 `doubao login`。
- 额度：登录态即豆包账号额度，无需 API Key。
