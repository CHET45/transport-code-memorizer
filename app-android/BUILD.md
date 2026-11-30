# Как собрать

Ниже рабочий способ сборки из командной строки и запасной через Android Studio.

## Сборка из командной строки (рабочий способ)

На некоторых конфигурациях (JDK 21 на Windows) Gradle падает с
`java.io.IOException: Unable to establish loopback connection`.
Причина машинная, не проектная: JDK 21 открывает NIO selector-pipe через **AF_UNIX**-сокет, а
`UnixDomainSockets.connect0` здесь возвращает `Invalid argument`. TCP-loopback при этом исправен.

Лечится тем, что каталог unix-сокетов указывается на несуществующий путь — тогда
`UnixDomainSockets.isSupported()` возвращает false и JVM сама переходит на TCP-loopback. Флаг
задаётся через `JAVA_TOOL_OPTIONS`, чтобы его унаследовали **все** дочерние JVM (лаунчер Gradle,
демон Gradle и демон Kotlin — иначе демон умирает с «Could not receive a message from the daemon»):

```powershell
$env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=Z:\no\such\dir"
.\gradlew.bat :app:assembleDebug --console=plain
```

APK после сборки: `app/build/outputs/apk/debug/app-debug.apk`.

Установка на подключённый телефон (данные и токены Mobilly сохраняются):

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

> `-Djdk.net.unixdomain.tmpdir` держим **только** в `JAVA_TOOL_OPTIONS` на время сборки, не в
> `gradle.properties`: это обход особенности конкретной машины, а не настройка проекта.

## Сборка через Android Studio (запасной способ)

Android Studio приносит свой JDK (JBR 21) и Android SDK, поднимает демон Gradle иначе
и в loopback обычно не упирается.

1. **File → Open** → папка `app-android`.
2. Дождаться Gradle sync (при первом открытии скачает Gradle 8.7 — нужен интернет).
3. Если предложит поставить **Android SDK Platform 34** — согласиться (`compileSdk 34`).
4. **Build → Make Project** или Run ▶ при подключённом телефоне с USB-отладкой.

## Версии

| Компонент | Версия |
|---|---|
| Android Gradle Plugin | 8.5.0 |
| Gradle | 8.7 |
| Kotlin | 1.9.24 |
| Compose compiler | 1.5.14 |
| compileSdk / targetSdk | 34 |
| minSdk | 26 |

Если Studio предложит обновить AGP/Gradle — можно согласиться, но версии в
`gradle/libs.versions.toml` и Compose compiler надо держать совместимыми.
