#!/usr/bin/env bash
# MGCModpack 工具箱 1.0 构建脚本（裸工具链，不依赖 Gradle）
# 复用「唯呵の星链」安卓端的 toolchain（android.jar/aapt2/d8/zipalign/apksigner）。
# 端上签名用自研 V1Signer（纯 JDK 标准库，纯 MIT，零第三方依赖）——不引入 apksig/apksigner.jar。
# 工具箱 APK 自身签名仍用 apksigner CLI（仅构建期工具，非运行时依赖）。
set -e
SRC_DIR="$(cd "$(dirname "$0")" && (pwd -W 2>/dev/null || pwd))"

# ★ aapt2/javac/d8 不认含中文的路径（本工程在 03_构建 下），必须先同步到纯英文临时目录再构建。
BUILD_DIR="F:/mgctoolbox_build"
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR"
cp -r "$SRC_DIR"/java "$SRC_DIR"/res "$SRC_DIR"/assets "$SRC_DIR"/AndroidManifest.xml "$SRC_DIR"/toolchain "$BUILD_DIR"/
cd "$BUILD_DIR"

TC="$BUILD_DIR/toolchain"
BT="$TC"
AJ="$TC/android.jar"
ROOT="$BUILD_DIR"

# JDK 17+（apksig 用 Java 8+ 语法）
if [ -z "$MGC_JAVA_HOME" ]; then
  for c in \
    "C:/Users/Administrator/AppData/Local/Programs/Microsoft/jdk-21.0.8.9-hotspot" \
    "C:/Program Files/Java/jdk-21" \
    "D:/Unity/lib/jdk-21" \
    "D:/Unity/lib/jdk1.8.0_331" \
    ; do
    [ -x "$c/bin/javac.exe" ] && MGC_JAVA_HOME="$c" && break
  done
fi
JAVAC="$MGC_JAVA_HOME/bin/javac.exe"
JAVA="$MGC_JAVA_HOME/bin/java.exe"
[ -x "$JAVAC" ] || { echo "找不到 JDK（设置 MGC_JAVA_HOME）"; exit 1; }
echo "JDK: $MGC_JAVA_HOME"

# 签名密钥（给工具箱 APK 自己签名，mgc-test 与线上一致）
KS="C:/Users/Administrator/.mgc-keys/mgc-test.jks"
[ -n "$MGC_KS" ] && KS="$MGC_KS"
[ -f "$KS" ] || { echo "找不到 keystore: $KS"; exit 1; }

rm -rf build
mkdir -p build/classes build/dex build/gen

echo "== aapt2 compile/link =="
"$BT/aapt2.exe" compile --dir res -o build/res.zip
"$BT/aapt2.exe" link -o build/base.apk -I "$AJ" \
  --manifest AndroidManifest.xml --java build/gen build/res.zip

echo "== javac (工具箱源码，含自研 V1Signer) =="
SRC=$(find java build/gen -name '*.java')
"$JAVAC" -J-Duser.language=en -J-Duser.country=US \
  -source 17 -target 17 -encoding UTF-8 -nowarn \
  -cp "$AJ" -d build/classes $SRC || { echo "javac 失败"; exit 1; }

echo "== d8 (工具箱 classes → dex) =="
CLASSES=$(find build/classes -name '*.class')
"$JAVA" -cp "$TC/lib/d8.jar" com.android.tools.r8.D8 \
  --lib "$AJ" --min-api 26 --output build/dex $CLASSES

echo "== 打包 dex / assets 进 APK =="
python - <<'PYEOF'
import os, zipfile
base = 'build/base.apk'
out = 'build/unsigned.apk'
z = zipfile.ZipFile(base, 'a', zipfile.ZIP_DEFLATED)
# 工具箱 classes → dex（含自研 V1Signer，无 apksig）
n = 1
for fn in sorted(os.listdir('build/dex')):
    if fn.endswith('.dex'):
        z.write(os.path.join('build/dex', fn), 'classes.dex' if n == 1 else 'classes%d.dex' % n,
                compress_type=zipfile.ZIP_DEFLATED)
        n += 1
print('dex 总数:', n - 1)
# assets（签名密钥 + 说明）
for root, dirs, files in os.walk('assets'):
    for f in files:
        p = os.path.join(root, f)
        arc = p.replace('\\', '/')
        z.write(p, arc, compress_type=zipfile.ZIP_DEFLATED)
z.close()
# 复制到 unsigned
with open(base, 'rb') as fi, open(out, 'wb') as fo:
    fo.write(fi.read())
PYEOF

echo "== zipalign + apksigner =="
"$BT/zipalign.exe" -p -f 4 build/unsigned.apk build/aligned.apk
"$JAVA" -cp "$TC/lib/apksigner.jar" com.android.apksigner.ApkSignerTool sign \
  --ks "$KS" --ks-key-alias mgctest --ks-pass pass:mgctest123 --key-pass pass:mgctest123 \
  --out MGCToolbox.apk build/aligned.apk

echo "== 验签 =="
"$JAVA" -cp "$TC/lib/apksigner.jar" com.android.apksigner.ApkSignerTool verify --print-certs MGCToolbox.apk
ls -la MGCToolbox.apk
# ★ 产物拷回源目录：复制成带时间戳的新文件，不覆盖旧 APK
STAMP=$(date +%Y%m%d_%H%M%S)
cp MGCToolbox.apk "$SRC_DIR/MGCToolbox-$STAMP.apk"
echo "已拷回: $SRC_DIR/MGCToolbox-$STAMP.apk"
