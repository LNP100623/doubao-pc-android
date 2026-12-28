#!/system/bin/sh
# 解压 Ubuntu 24.04 arm64 rootfs（base.tar.gz 由 App 下载到 /data/local/tmp/doubao_linux/base.tar.gz）
ROOT=/data/local/tmp/doubao_linux
ROOTFS=$ROOT/rootfs

if [ ! -s "$ROOT/base.tar.gz" ]; then echo "NO_BASE_TAR_GZ"; exit 2; fi

if [ ! -x "$ROOTFS/usr/bin/bash" ] && [ ! -x "$ROOTFS/bin/bash" ]; then
  echo "解压 rootfs 到 $ROOTFS ..."
  mkdir -p "$ROOTFS"
  tar -xzf "$ROOT/base.tar.gz" -C "$ROOTFS" || { echo "EXTRACT_FAILED"; exit 3; }
else
  echo "rootfs 已存在，跳过解压"
fi

mkdir -p "$ROOTFS/etc" "$ROOTFS/mnt/host" "$ROOTFS/sdcard" "$ROOTFS/tmp"
printf 'nameserver 223.5.5.5\nnameserver 8.8.8.8\n' > "$ROOTFS/etc/resolv.conf"
printf '127.0.0.1 localhost\n' > "$ROOTFS/etc/hosts"

mount -o bind /dev "$ROOTFS/dev" 2>/dev/null
mount -o bind /proc "$ROOTFS/proc" 2>/dev/null
mount -o bind /sys "$ROOTFS/sys" 2>/dev/null
mount -o bind /sdcard "$ROOTFS/sdcard" 2>/dev/null
mount -o bind "$ROOT" "$ROOTFS/mnt/host" 2>/dev/null
mount -o bind /dev/pts "$ROOTFS/dev/pts" 2>/dev/null

echo "容器部署完成: $ROOTFS"
ls "$ROOTFS" | head -20
echo "DEPLOY_DONE"
