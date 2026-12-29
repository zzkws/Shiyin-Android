# 只给当前检查进程选用已安装的 SDK 和 JDK。Android Studio 使用自己的项目配置。
shiyin_android_env() {
  local project_root="$1" sdk jdk
  for sdk in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk" "$project_root/work/android/sdk"; do
    if [[ -n "$sdk" && -d "$sdk/platforms/android-36" && -x "$sdk/build-tools/35.0.0/apksigner" ]]; then
      export ANDROID_HOME="$sdk"
      break
    fi
  done
  [[ -n "${ANDROID_HOME:-}" && -d "$ANDROID_HOME/platforms/android-36" && -x "$ANDROID_HOME/build-tools/35.0.0/apksigner" ]] || return 1
  for jdk in "${JAVA_HOME:-}" "$project_root/work/android/jdk/Contents/Home" "/Applications/Android Studio.app/Contents/jbr/Contents/Home"; do
    if [[ -n "$jdk" && -x "$jdk/bin/java" ]]; then
      export JAVA_HOME="$jdk"
      break
    fi
  done
  if [[ -n "${JAVA_HOME:-}" ]]; then
    export PATH="$JAVA_HOME/bin:$PATH"
  fi
  java -version >/dev/null 2>&1 || return 1
}
