# Сборка, установка, эмулятор

## Тулчейн

Всё лежит вне проекта, в `C:\Android` (не удалять и не переносить):

| Компонент | Путь / версия |
|---|---|
| JDK | `C:\Android\jdk21` (Temurin 21) |
| Gradle | `C:\Android\gradle-8.9\bin\gradle.bat` |
| Android SDK | `C:\Android\Sdk` — platform 35, build-tools 35.0.0, platform-tools |
| Эмулятор | AVD `wp_test` (Android 14, API 34, x86_64, 1080×2400), WHPX |

`local.properties` содержит `sdk.dir=C:\\Android\\Sdk`.
Gradle wrapper JAR отсутствует намеренно; используется установленный Gradle 8.9.

## Переменные окружения

```powershell
$env:JAVA_HOME = "C:\Android\jdk21"
$env:ANDROID_HOME = "C:\Android\Sdk"
$env:ANDROID_SDK_ROOT = "C:\Android\Sdk"
```

Обычно переменные уже прописаны в пользовательской среде Windows; в новой оболочке достаточно `cd` в проект.

## Флейворы

| | `prod` | `demo` |
|---|---|---|
| applicationId | `com.speedometer.app` | `com.speedometer.app.demo` |
| Ярлык | `@string/app_name` | `@string/app_name_demo` |
| Демо-кнопка «Добавить демо-замер» | нет | есть |
| `BuildConfig.DEMO_ENABLED` | `false` | `true` |

Обе версии можно держать на одном устройстве: данные и БД раздельные.

```powershell
# тесты обоих вариантов
C:\Android\gradle-8.9\bin\gradle.bat --no-daemon :app:testProdDebugUnitTest :app:testDemoDebugUnitTest

# сборка
C:\Android\gradle-8.9\bin\gradle.bat --no-daemon :app:assembleProdDebug :app:assembleDemoDebug

# установка
C:\Android\Sdk\platform-tools\adb.exe install -r app\build\outputs\apk\prod\debug\app-prod-debug.apk
C:\Android\Sdk\platform-tools\adb.exe install -r app\build\outputs\apk\demo\debug\app-demo-debug.apk
```

Собирать нужно именно `ProdDebug` / `DemoDebug`: у проекта два обязательных флейвора.
Готовые копии кладутся в `artifacts\speedometer-prod.apk` и `artifacts\speedometer-demo.apk`.

## Release-подпись

Ключ и пароли локальные, в репозиторий не попадают: `signing\speedometer-release.jks` и
`keystore.properties` в корне (оба в `.gitignore`). Формат:

```properties
storeFile=signing/speedometer-release.jks
storePassword=...
keyAlias=speedometer
keyPassword=...
```

Если файл есть, `assembleProdRelease` / `assembleDemoRelease` подписываются автоматически; если нет —
release APK собирается неподписанным. Команды:

```powershell
C:\Android\gradle-8.9\bin\gradle.bat --no-daemon :app:assembleProdRelease :app:assembleDemoRelease
```

Ключ нужно сохранить: без него нельзя выпустить обновление поверх установленного приложения.

## Эмулятор

```powershell
# запуск (если не работает)
C:\Android\Sdk\emulator\emulator.exe -avd wp_test -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot

# ожидание загрузки
C:\Android\Sdk\platform-tools\adb.exe wait-for-device
C:\Android\Sdk\platform-tools\adb.exe shell getprop sys.boot_completed   # должно быть 1
```

Серийный номер обычно `emulator-5554`. Скриншоты: `adb exec-out screencap -p > file.png`,
UI-дамп: `adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml`.

Синтетическая поездка: `adb emu geo fix <lon> <lat> 200 8 <скорость_узлы>`; из последовательных
фиксов приложение считает скорость и пишет маршрут (подробнее — `docs/VERIFICATION.md`).

## Разрешения для автотестов

```powershell
$adb = "C:\Android\Sdk\platform-tools\adb.exe"
& $adb shell pm grant com.speedometer.app android.permission.ACCESS_FINE_LOCATION
& $adb shell pm grant com.speedometer.app android.permission.ACCESS_COARSE_LOCATION
& $adb shell pm grant com.speedometer.app android.permission.POST_NOTIFICATIONS
```

Для `demo`-пакета заменить `com.speedometer.app` на `com.speedometer.app.demo`.

## Переключение языка

```powershell
& $adb shell cmd locale set-app-locales com.speedometer.app --locales ru-RU
& $adb shell am force-stop com.speedometer.app
```

Поддерживаются: `en` (по умолчанию), `ru`, `es`, `pt`, `de`, `fr`, `it`, `pl`, `tr`, `uk`,
`zh-CN`, `ja`, `ko`, `ar`, `hi`. Отсутствующий перевод падает в английский. Список языков также
объявлен в `res/xml/locales_config.xml`, поэтому на Android 13+ язык можно выбрать в системных
настройках приложения. Для проверки RTL использовать `ar`.

## Проверка APK

```powershell
& C:\Android\Sdk\build-tools\35.0.0\aapt2.exe dump badging app\build\outputs\apk\prod\debug\app-prod-debug.apk
& C:\Android\Sdk\build-tools\35.0.0\apksigner.bat verify --print-certs app\build\outputs\apk\prod\debug\app-prod-debug.apk
```

Ожидаемо: minSdk 26, targetSdk 35, debug-подпись, `foregroundServiceType="location"`,
разрешения `ACCESS_FINE_LOCATION`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`.

## Подводные камни

- Windows PowerShell 5.1: русский текст в выводе `gradle.bat` может выглядеть искажённым — это
  кодировка консоли, не ошибка сборки.
- Gradle-демон иногда держит файлы APK; при `Access is denied` остановить демоны
  (`C:\Android\gradle-8.9\bin\gradle.bat --stop`) или повторить сборку.
- Две параллельные сборки в одном проекте конфликтуют за lock; запускать последовательно.
- Эмулятор и `adb` должны быть одной версии SDK; путь к `adb` — только
  `C:\Android\Sdk\platform-tools\adb.exe`.
