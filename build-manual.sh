#!/bin/sh
# Gradleを使わず、Android SDKツールだけでAPKを作るスクリプト。
#
# 用語ガイド:
# - aapt2: マニフェストとリソースをAPK用にリンクするSDKツール。
#   レイアウトファイルのIDを使うため、R.javaも生成する。
# - d8: Javaの.classファイルをAndroid用のclasses.dexへ変換するツール。
# - zipalign: APK内のファイル配置を揃えるツール。
# - apksigner: APKへ署名するツール。
#
# 前提:
# - Android SDK (platforms;android-35、build-tools;35.0.0) が
#   $ANDROID_HOME (既定 ~/Android/sdk) にあること。
# - JDK 17 が JAVA_HOME か ~/tools/jdk17 か PATH で使えること。
# - 署名鍵を環境変数で渡すこと:
#     SIGNING_KEYSTORE: keystoreファイルのパス
#     SIGNING_KEYSTORE_PASSWORD_FILE: パスワードを書いたファイルのパス

set -eu

version_name="1.1.0"
version_code="3"
min_sdk_version="31"
target_sdk_version="35"

project_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
android_home="${ANDROID_HOME:-$HOME/Android/sdk}"
build_tools_dir="$android_home/build-tools/35.0.0"
android_jar="$android_home/platforms/android-35/android.jar"
work_dir="$project_dir/build/manual"
output_apk="$project_dir/DefaultBrowserSwitcher_v${version_name}.apk"
package_path="jp/masamasa1029/defaultbrowserswitcher"

if [ -n "${JAVA_HOME:-}" ]; then
    java_bin_dir="$JAVA_HOME/bin"
elif [ -x "$HOME/tools/jdk17/bin/javac" ]; then
    java_bin_dir="$HOME/tools/jdk17/bin"
else
    java_bin_dir=""
fi
javac_command="${java_bin_dir:+$java_bin_dir/}javac"
if [ -n "$java_bin_dir" ]; then
    JAVA_HOME=$(dirname -- "$java_bin_dir")
    export JAVA_HOME
    PATH="$java_bin_dir:$PATH"
    export PATH
fi

# 前回の生成物が残っていると古いクラスが混ざるため、毎回作り直す。
rm -rf "$work_dir"
mkdir -p "$work_dir/classes" "$work_dir/dex" "$work_dir/gen" \
    "$work_dir/res-compiled"

# ソースのマニフェストにはpackage属性が無いため、一時コピーへ足す。
sed 's|<manifest |<manifest package="jp.masamasa1029.defaultbrowserswitcher" |' \
    "$project_dir/app/src/main/AndroidManifest.xml" \
    > "$work_dir/AndroidManifest.xml"

"$build_tools_dir/aapt2" compile \
    --dir "$project_dir/app/src/main/res" \
    -o "$work_dir/res-compiled"

"$build_tools_dir/aapt2" link \
    -o "$work_dir/unsigned.apk" \
    -I "$android_jar" \
    "$work_dir"/res-compiled/*.flat \
    --manifest "$work_dir/AndroidManifest.xml" \
    --min-sdk-version "$min_sdk_version" \
    --target-sdk-version "$target_sdk_version" \
    --version-code "$version_code" \
    --version-name "$version_name" \
    --java "$work_dir/gen"

"$javac_command" -encoding UTF-8 -source 17 -target 17 \
    -cp "$android_jar" \
    -d "$work_dir/classes" \
    "$project_dir"/app/src/main/java/$package_path/*.java \
    "$work_dir/gen/$package_path/R.java"

"$build_tools_dir/d8" --lib "$android_jar" \
    --output "$work_dir/dex" \
    "$work_dir"/classes/$package_path/*.class

(cd "$work_dir" && zip -j unsigned.apk dex/classes.dex >/dev/null)

"$build_tools_dir/zipalign" -f 4 \
    "$work_dir/unsigned.apk" "$work_dir/aligned.apk"

"$build_tools_dir/apksigner" sign \
    --ks "$SIGNING_KEYSTORE" \
    --ks-pass "file:$SIGNING_KEYSTORE_PASSWORD_FILE" \
    --out "$output_apk" \
    "$work_dir/aligned.apk"

echo "作成しました: $output_apk"
