#!/bin/zsh
# 任务 19。只读本地 APK，无需连接设备、输入私钥或上传文件。
set -euo pipefail
umask 077
trial=0
if [[ ${1:-} == --trial ]]; then trial=1; shift; fi
if (( $# < 1 || $# > 2 )); then
    print -u2 "用法：$0 [--trial] 新版.apk [旧版.apk]"
    exit 2
fi
source "${0:a:h}/环境.zsh"
shiyin_android_env "${0:a:h}/.." || { print -u2 '请先配置 Android 工程所用的 JDK 和 SDK。'; exit 2; }
bt="$ANDROID_HOME/build-tools/35.0.0"
stop_check() { print -u2 -- "$1"; exit 1; }
read_apk() {
    local file="${1:a}" manifest certs
    [[ -s "$file" ]] || stop_check "找不到安装包：${file:t}"
    certs=$("$bt/apksigner" verify --min-sdk-version 26 --print-certs "$file") || stop_check '签名验证未通过。'
    manifest=$("$bt/aapt" dump badging "$file")
    [[ $manifest == "package: name='app.shiyin.vow.dev6b265acc' "* ]] || stop_check '应用标识不一致，请保留原安装。'
    [[ $manifest != *application-debuggable* && $manifest != *application-testOnly* ]] || stop_check '检测到可调试或仅供测试的应用。'
    apk_code=$(sed -n "1s/.*versionCode='\([0-9]*\)'.*/\1/p" <<< "$manifest")
    apk_version=$(sed -n "1s/.*versionName='\([^']*\)'.*/\1/p" <<< "$manifest")
    apk_cert=$(sed -n 's/^Signer #[0-9]* certificate SHA-256 digest: //p' <<< "$certs")
    [[ $apk_code == <-> && ${#apk_cert} -eq 64 && $apk_cert != *[^a-fA-F0-9]* ]] || stop_check '请人工核对构建号和签名证书数量。'
    if [[ $trial == 0 && $certs == *'CN=Android Debug'* ]]; then
        stop_check '检测到 Android 开发证书。请勿作为正式版分发。检查本机试用版时可加 --trial。'
    fi
}
read_apk "$1"
new_code=$apk_code
new_version=$apk_version
new_cert=$apk_cert
"$bt/zipalign" -c -P 16 4 "$1" || stop_check '安装包对齐未通过。'
if (( ! trial )); then
    # 任务 24。公司原包名的正式发布渠道共用此公开指纹。
    [[ $new_cert == 670a998f5109fc81ec37ba7f56ea84e203f17ee264f83a26d1a2433324720648 ]] || stop_check '签名与静水载舟的正式发行证书不一致。'
    print '与静水载舟正式发行证书一致。'
fi
if [[ -n ${SHIYIN_SIGNER_SHA256:-} ]]; then
    pin=${SHIYIN_SIGNER_SHA256//:/}
    [[ ${pin:l} == ${new_cert:l} ]] || stop_check '签名与预先记录的证书指纹不一致。'
    print '与预先记录的证书指纹一致。'
elif (( trial )); then
    print '未指定发行证书指纹。请与维护者从可信渠道提供的指纹比对。'
fi
if (( $# == 2 )); then
    read_apk "$2"
    [[ $apk_cert == "$new_cert" ]] || stop_check '新旧证书不同。无法确认原地更新，请保留原应用和数据，单独核对签名轮换或迁移。'
    (( new_code > apk_code )) || stop_check '新包构建号未递增。'
    print "包名、签名与版本递增检查通过，旧版 $apk_version（$apk_code），新版 $new_version（$new_code）。"
else
    print "应用版本 $new_version（$new_code）。未提供旧包，未检查覆盖更新。"
fi
if (( trial )); then print '本次为试用包检查，不代表已完成正式发布签名。'; fi
print "签名证书 SHA-256  $new_cert"
print "安装包 SHA-256  $(shasum -a 256 "$1" | cut -d' ' -f1)"
print '静态核对完成。仍需在目标设备试装并验证原件与密钥。'
