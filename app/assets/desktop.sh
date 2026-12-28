#!/bin/bash
# 在 Ubuntu 容器内启动 Xvfb + openbox + x11vnc（127.0.0.1:5901，无密码）
export DISPLAY=:1
export HOME=/root
mkdir -p /tmp/.X11-unix
if ! pgrep -x Xvfb >/dev/null 2>&1; then
  nohup Xvfb :1 -screen 0 1024x640x24 -ac -dpi 120 >/tmp/xvfb.log 2>&1 &
  sleep 1
fi
if ! pgrep -x openbox >/dev/null 2>&1; then
  nohup openbox >/tmp/openbox.log 2>&1 &
  sleep 1
fi
if ! pgrep -x x11vnc >/dev/null 2>&1; then
  nohup x11vnc -display :1 -forever -shared -nopw -rfbport 5901 -localhost >/tmp/x11vnc.log 2>&1 &
  sleep 2
fi
if pgrep -x Xvfb >/dev/null 2>&1; then echo "XVFB_OK"; else echo "XVFB_FAIL"; tail -20 /tmp/xvfb.log 2>/dev/null; fi
if pgrep -x x11vnc >/dev/null 2>&1; then echo "VNC_OK"; else echo "VNC_FAIL"; tail -20 /tmp/x11vnc.log 2>/dev/null; fi
