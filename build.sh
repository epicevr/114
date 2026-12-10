#!/bin/bash
set -e
# 工程根目录：默认为脚本所在目录，可用环境变量 VG_ROOT 覆盖
ROOT="${VG_ROOT:-$(cd "$(dirname "$0")" && { pwd -W 2>/dev/null || pwd; })}"
# 以下路径均可用同名 VG_* 环境变量覆盖
JDK="${VG_JDK:-C:/Users/21785/AppData/Roaming/.minecraft/runtime/java-runtime-delta/bin}"
L="${VG_LIBRARIES:-D:/.minecraft/11111/.minecraft/libraries}"
BODY="${VG_CORE:-D:/.minecraft/11111/.minecraft/versions/1.20.1-Forge_47.4.23/mods/immortal-公测V1.3-hotfix1.jar}"
# 框架 jar：优先用仓库内副本，其次用本机默认位置
FRAMEWORK="${VG_FRAMEWORK:-}"
if [ -z "$FRAMEWORK" ]; then
  if [ -f "$ROOT/tools/framework/immortal-dlc-framework.jar" ]; then
    FRAMEWORK="$ROOT/tools/framework/immortal-dlc-framework.jar"
  else
    FRAMEWORK="D:/Gong Zuo Qu/tools/framework/immortal-dlc-framework.jar"
  fi
fi

CP="$BODY"
CP="$CP;$FRAMEWORK"
CP="$CP;$L/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar"
CP="$CP;$L/net/minecraftforge/forge/1.20.1-47.4.23/forge-1.20.1-47.4.23-universal.jar"
CP="$CP;$L/net/minecraftforge/eventbus/6.0.5/eventbus-6.0.5.jar"
CP="$CP;$L/org/spongepowered/mixin/0.8.5/mixin-0.8.5.jar"
CP="$CP;$L/com/google/code/findbugs/jsr305/3.0.2/jsr305-3.0.2.jar"
CP="$CP;$L/com/mojang/brigadier/1.1.8/brigadier-1.1.8.jar"
CP="$CP;$L/net/minecraftforge/fmlcore/1.20.1-47.4.23/fmlcore-1.20.1-47.4.23.jar"
CP="$CP;$L/net/minecraftforge/fmlloader/1.20.1-47.4.23/fmlloader-1.20.1-47.4.23.jar"
CP="$CP;$L/net/minecraftforge/javafmllanguage/1.20.1-47.4.23/javafmllanguage-1.20.1-47.4.23.jar"
CP="$CP;$L/net/minecraftforge/lowcodelanguage/1.20.1-47.4.23/lowcodelanguage-1.20.1-47.4.23.jar"
CP="$CP;$L/net/minecraftforge/mclanguage/1.20.1-47.4.23/mclanguage-1.20.1-47.4.23.jar"
CP="$CP;$L/net/minecraftforge/forgespi/6.0.0/forgespi-6.0.0.jar"
CP="$CP;$L/org/slf4j/slf4j-api/2.0.1/slf4j-api-2.0.1.jar"
CP="$CP;$L/com/mojang/logging/1.1.1/logging-1.1.1.jar"
CP="$CP;$L/io/netty/netty-buffer/4.1.82.Final/netty-buffer-4.1.82.Final.jar"
CP="$CP;$L/io/netty/netty-common/4.1.82.Final/netty-common-4.1.82.Final.jar"
CP="$CP;$L/io/netty/netty-transport/4.1.82.Final/netty-transport-4.1.82.Final.jar"
CP="$CP;$L/io/netty/netty-handler/4.1.82.Final/netty-handler-4.1.82.Final.jar"
CP="$CP;$L/io/netty/netty-codec/4.1.82.Final/netty-codec-4.1.82.Final.jar"
CP="$CP;$L/io/netty/netty-resolver/4.1.82.Final/netty-resolver-4.1.82.Final.jar"
CP="$CP;$L/org/lwjgl/lwjgl/3.3.1/lwjgl-3.3.1.jar"
CP="$CP;$L/org/lwjgl/lwjgl-glfw/3.3.1/lwjgl-glfw-3.3.1.jar"
CP="$CP;$L/org/lwjgl/lwjgl-opengl/3.3.1/lwjgl-opengl-3.3.1.jar"
CP="$CP;$L/org/lwjgl/lwjgl-stb/3.3.1/lwjgl-stb-3.3.1.jar"
CP="$CP;$L/cpw/mods/modlauncher/10.0.9/modlauncher-10.0.9.jar"
CP="$CP;$L/org/joml/joml/1.10.5/joml-1.10.5.jar"
CP="$CP;$L/net/minecraftforge/mergetool/1.1.5/mergetool-1.1.5-api.jar"

OUT="$ROOT/out"
rm -rf "$OUT"; mkdir -p "$OUT/classes" "$OUT/staging"

find "$ROOT/src/main/java" -name "*.java" > "$OUT/sources.txt"
ARGS="$OUT/javac.args"
{
  echo "-encoding UTF-8"
  echo "--release 17"
  echo "-proc:none"
  printf -- '-cp "%s"\n' "$CP"
  printf -- '-d "%s"\n' "$OUT/classes"
  while IFS= read -r f; do printf '"%s"\n' "$f"; done < "$OUT/sources.txt"
} > "$ARGS"
"$JDK/javac.exe" "@$ARGS"

cp -r "$ROOT/src/main/resources/." "$OUT/staging/"
cp -r "$OUT/classes/." "$OUT/staging/"

cat > "$OUT/MANIFEST.MF" <<'EOF'
Manifest-Version: 1.0
Specification-Title: vangogh
Specification-Vendor: WorkBuddy
Specification-Version: 1
Implementation-Title: vangogh
Implementation-Version: 0.1.0
Implementation-Vendor: WorkBuddy
MixinConfigs: vangogh.mixins.json
EOF

mkdir -p "$ROOT/dist"
"$JDK/jar.exe" cfm "$ROOT/dist/vangogh-0.1.0.jar" "$OUT/MANIFEST.MF" -C "$OUT/staging" .
echo "OK: $ROOT/dist/vangogh-0.1.0.jar"
