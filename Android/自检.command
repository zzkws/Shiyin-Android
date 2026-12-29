#!/bin/zsh
# 任务 12。在本机测试，不安装到设备，也不向时间戳或线上分享服务发请求。
set -euo pipefail
umask 077
cd "${0:a:h}"
source ./环境.zsh
shiyin_android_env "$PWD/.." || {
  print -u2 '请先配置 JDK 17、Android SDK Platform 36 和 Build Tools 35.0.0。'
  exit 1
}
if [[ ! -d ../Web/node_modules ]]; then
  (cd ../Web && npm ci --ignore-scripts --no-audit --no-fund --prefer-offline --replace-registry-host=never)
fi
types=(assembleDebug assembleDebugAndroidTest)
if [[ "${1:-}" == "--project" ]]; then
  # 根目录在全新副本里同时验证三端。保留 APK 和互验检查，避免和 Xcode 争用内存。
  apk=app/build/outputs/apk/debug/app-debug.apk
else
  types+=(lintDebug assembleTrial assembleRelease)
  apk=app/build/outputs/apk/trial/app-trial.apk
fi
./gradlew --console=plain testDebugUnitTest --rerun "${types[@]}"
node tests/interop.mjs
bt="$ANDROID_HOME/build-tools/35.0.0"
"$bt/apksigner" verify --min-sdk-version 26 "$apk"
"$bt/zipalign" -c -P 16 4 "$apk"
for reader in LetterKit.html TraceKit.html sample.json; do
  unzip -p "$apk" "assets/$reader" | cmp - "../iOS/Shiyin/Resources/$reader"
done
for file in libraries.tsv Shiyin.txt GPL-2.0.txt GPL-3.0.txt Apache-2.0.txt Bouncy-Castle.txt ed25519.txt hashes.txt; do
  unzip -p "$apk" "assets/notices/$file" | cmp - "app/src/main/assets/notices/$file"
done
awk -F '\t' 'NF != 4 || seen[$1]++ {bad=1}
  $4 !~ /^(Apache-2[.]0|Bouncy-Castle|ed25519|hashes|GPL-[23][.]0|Shiyin)[.]txt$/ {bad=1}
  {has[$4]=1}
  END {exit (bad || !seen["@noble/ed25519"] || !seen["@noble/hashes"] || !has["Shiyin.txt"] || !has["GPL-2.0.txt"] || !has["GPL-3.0.txt"])}' app/src/main/assets/notices/libraries.tsv
cmp app/build/interop/android.html ../示例凭证/2.1实测/誓言印章-2026-12-25-印章测试-4265B251075D.html
grep -h '<testsuite ' app/build/test-results/testDebugUnitTest/*.xml | awk -F 'tests="' '{n+=$2+0}END{print "Android 单元测试通过 "n" 项"}'
if [[ "${1:-}" != "--project" ]]; then
  tail -1 app/build/reports/lint-results-debug.txt
fi
print 'Android 安装包、签名、对齐、阅读器及跨端凭证检查通过。'
shasum -a 256 "$apk"
