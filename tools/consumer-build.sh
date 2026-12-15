#!/usr/bin/env bash
# Proves that the library module builds inside somebody else's app. It writes a throwaway app
# shaped like the consumer this library was built for (a Tauri Android project): AGP, Kotlin and
# the Compose compiler plugin on the buildscript classpath, no version catalog,
# android.builtInKotlin=false, the app on JVM 1.8 without the Compose compiler, compileSdk 37,
# minSdk 24, R8 on release, WorkManager 2.12.0, Gradle 9.6.1. The library is included as a
# subproject straight from this checkout, and both build types are assembled. The release APK is
# then read back to check that what the library finds by name at run time survived R8.
#
#   tools/consumer-build.sh                      AGP 9.3.1 + Kotlin 2.2.10, the app passes -Xskip-metadata-version-check
#   KOTLIN=2.3.21 FLAG=0 tools/consumer-build.sh   a newer compiler needs no flag
#   MIN_SDK=23 tools/consumer-build.sh            below the library's minSdk: fails, and prints why
set -uo pipefail
here=$(cd "$(dirname "$0")/.." && pwd)
agp=${AGP:-9.3.1}; kotlin=${KOTLIN:-2.2.10}; flag=${FLAG:-1}; gradle=${GRADLE:-9.6.1}; minSdk=${MIN_SDK:-24}
dir=$(mktemp -d "${TMPDIR:-/tmp}/openui-glance-consumer.XXXXXX")
if [ -n "${KEEP:-}" ]; then echo "consumer kept in $dir"; else trap 'rm -rf "$dir"' EXIT; fi
pkg="$dir/app/src/main/kotlin/com/example/consumer"
mkdir -p "$pkg" "$dir/app/src/main/res/xml" "$dir/gradle/wrapper"
[ -f "$here/local.properties" ] && cp "$here/local.properties" "$dir/"
cp "$here/gradlew" "$dir/"
cp "$here/gradle/wrapper/gradle-wrapper.jar" "$dir/gradle/wrapper/"
echo "distributionUrl=https\://services.gradle.org/distributions/gradle-$gradle-bin.zip" > "$dir/gradle/wrapper/gradle-wrapper.properties"

cat > "$dir/settings.gradle" <<SETTINGS
include ':app'
include ':openui-glance'
project(':openui-glance').projectDir = new File('$here/openui-glance')
SETTINGS
cat > "$dir/build.gradle.kts" <<ROOT
buildscript {
    repositories { google(); mavenCentral() }
    dependencies {
        classpath("com.android.tools.build:gradle:$agp")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:$kotlin")
        classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$kotlin")
    }
}
allprojects {
    repositories { google(); mavenCentral() }
}
ROOT
cat > "$dir/gradle.properties" <<PROPS
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
org.gradle.configuration-cache=true
android.useAndroidX=true
android.builtInKotlin=false
android.newDsl=false
PROPS
cat > "$dir/app/build.gradle.kts" <<APP
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    compileSdk = 37
    namespace = "com.example.consumer"
    defaultConfig {
        applicationId = "com.example.consumer"
        minSdk = $minSdk
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes {
        getByName("release") {
            optimization { enable = true }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
        $([ "$flag" = 1 ] && echo 'freeCompilerArgs.add("-Xskip-metadata-version-check")')
    }
}

dependencies {
    implementation(project(":openui-glance"))
    implementation("androidx.work:work-runtime:2.12.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-process:2.10.0")
}
APP
cat > "$dir/app/src/main/AndroidManifest.xml" <<'MANIFEST'
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application android:label="consumer">
        <receiver android:name="com.example.consumer.AnswersReceiver" android:exported="true">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data android:name="android.appwidget.provider" android:resource="@xml/answers" />
        </receiver>
    </application>
</manifest>
MANIFEST
cat > "$dir/app/src/main/res/xml/answers.xml" <<'XML'
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:minWidth="250dp" android:minHeight="110dp" android:resizeMode="horizontal|vertical"
    android:widgetCategory="home_screen" android:initialLayout="@layout/glance_default_loading_layout" />
XML
cat > "$pkg/Answers.kt" <<'KOTLIN'
package com.example.consumer

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.shinyaigeek.openui.glance.OpenUIGlanceWidget
import dev.shinyaigeek.openui.glance.runtime.ActionEvent

// Everything an app touches, written without the Compose compiler: a widget, its receiver, and a stream from a worker.
class Answers : OpenUIGlanceWidget() {
    override suspend fun onAction(context: Context, id: GlanceId, event: ActionEvent) {
        if (event.type == ActionEvent.ContinueConversation) stream(context, id).begin("root = TextContent(\"thinking\")")
        else super.onAction(context, id, event)
    }
}

class AnswersReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = Answers()
}

class Answer(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = GlanceAppWidgetManager(applicationContext).getGlanceIds(Answers::class.java).firstOrNull() ?: return Result.success()
        val stream = Answers().stream(applicationContext, id)
        stream.begin()
        stream.append("root = TextContent(\"hello\")")
        stream.finish()
        return Result.success()
    }
}
KOTLIN

echo "consumer build: AGP $agp, Kotlin and Compose compiler plugins $kotlin, Gradle $gradle, app minSdk $minSdk on JVM 1.8, -Xskip-metadata-version-check in the app: $([ "$flag" = 1 ] && echo yes || echo no)"
out=$("$dir/gradlew" -p "$dir" --no-daemon -q :app:assembleDebug :app:assembleRelease 2>&1)
status=$?
if [ $status -ne 0 ]; then
  echo "BUILD FAILED"
  grep -E "^e: |What went wrong|metadata|minSdk|> " <<<"$out" | cut -c1-400 | head -12
  exit $status
fi
echo "BUILD SUCCESSFUL: $(cd "$dir" && ls app/build/outputs/apk/*/*.apk | tr '\n' ' ')"

apk="$dir/app/build/outputs/apk/release/app-release-unsigned.apk"
sdk=$(sed -n 's/^sdk.dir=//p' "$dir/local.properties" 2>/dev/null); sdk=${sdk:-${ANDROID_HOME:-$HOME/Android/Sdk}}
dexdump=$(ls -d "$sdk"/build-tools/*/dexdump | sort -V | tail -1)
mkdir "$dir/dex" && unzip -q -o "$apk" 'classes*.dex' -d "$dir/dex"
"$dexdump" "$dir"/dex/classes*.dex > "$dir/dex/dump.txt"
# Every method the minified dex still has, one "Lpkg/Class; name (args)ret" per line.
awk '/Class descriptor/ { c = $4; gsub("\x27", "", c); m = 0 }
     /Direct methods|Virtual methods/ { m = 1 } /Static fields|Instance fields/ { m = 0 }
     m && /^      name/ { n = $3; gsub("\x27", "", n) }
     m && /^      type/ { t = $3; gsub("\x27", "", t); print c, n, t }' "$dir/dex/dump.txt" > "$dir/dex/methods.txt"
failed=0
check() { # what to look for, the file to look in, why it must be there
  if grep -qF -- "$1" "$2"; then echo "  ok      $1 $3"; else echo "  MISSING $1 $3"; failed=1; fi
}
echo "what the library finds by name at run time, in the minified release APK:"
check "Lcom/example/consumer/Answers; <init> ()V" "$dir/dex/methods.txt" "(a tap names the widget class; the library creates it)"
check "Ldev/shinyaigeek/openui/glance/OpenUIActionCallback; <init> ()V" "$dir/dex/methods.txt" "(Glance creates the tap callback by class name)"
check "Ldev/shinyaigeek/openui/glance/OpenUIInputActivity; <init> ()V" "$dir/dex/methods.txt" "(the system starts the input handoff from the manifest)"
resource=dev/shinyaigeek/openui/glance/openui-library.spec.json
unzip -Z1 "$apk" > "$dir/dex/entries.txt"
check "$resource" "$dir/dex/entries.txt" "(the default library's spec)"
strings "$dir"/dex/classes*.dex > "$dir/dex/strings.txt"
check "/$resource" "$dir/dex/strings.txt" "(the spec asked for by absolute path)"

echo "resolved on the release runtime classpath:"
"$dir/gradlew" -p "$dir" --no-daemon -q :app:dependencies --configuration releaseRuntimeClasspath 2>/dev/null |
  grep -oE "(androidx.glance:glance-appwidget|androidx.compose.runtime:runtime|androidx.core:core|org.jetbrains.kotlin:kotlin-stdlib|com.openui:openui-lang|org.jetbrains.kotlinx:kotlinx-coroutines-core|androidx.work:work-runtime):[^ ]+( -> [^ ]+)?" |
  sed -E 's/:[^: ]+ -> /:/' | sort -u | sed 's/^/  /'
exit $failed
