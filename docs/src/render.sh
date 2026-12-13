#!/bin/sh
# 先跑 ./gradlew :app:testDebugUnitTest 生成截图，再用 Edge 或 Chrome 把这里的页面渲染成 docs 里的图片。
# 用法：BROWSER=<浏览器路径> sh docs/src/render.sh
cd "$(dirname "$0")" || exit 1
base=$(pwd -W 2>/dev/null || pwd)
for page in *.html; do
  name=${page%.html}
  case $name in hero-*) size=1280,640 ;; *) size=800,560 ;; esac
  "$BROWSER" --headless --disable-gpu --hide-scrollbars --allow-file-access-from-files --default-background-color=00000000 \
    --force-device-scale-factor=2 --virtual-time-budget=4000 --window-size=$size --screenshot="$base/../$name.png" "file:///$base/$page"
done
