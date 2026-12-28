#!/bin/bash
# 在 Ubuntu 容器内启动已安装的豆包客户端（.desktop 或 doubao 命令）
export DISPLAY=:1
export HOME=/root
F=$(grep -l -i doubao /usr/share/applications/*.desktop 2>/dev/null | head -1)
if [ -n "$F" ]; then
  CMD=$(grep -m1 '^Exec=' "$F" | cut -d= -f2- | sed 's/ %[A-Za-z]//g')
  echo "desktop: $F"
  echo "exec: $CMD"
  nohup sh -c "$CMD" >/tmp/doubao.log 2>&1 &
  sleep 2
  echo "LAUNCHED"
elif command -v doubao >/dev/null 2>&1; then
  nohup doubao >/tmp/doubao.log 2>&1 &
  sleep 2
  echo "LAUNCHED: doubao"
else
  echo "NO_DOUBAO"
  echo "可用 .desktop 列表:"
  ls /usr/share/applications/ 2>/dev/null | head -30
fi
