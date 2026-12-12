# AGENTS.md — Спидометр

Android-спидометр с записью замеров: живая скорость, маршрут, график, сохранение и экспорт GPX.
Документация описывает **текущее состояние**, история изменений не ведётся.

## Перед началом работы

1. Прочитай `AGENTS.md`, `docs/ARCHITECTURE.md`, `docs/BUILD.md`, `docs/VERIFICATION.md`, `README.md`.
2. Сверь документацию с кодом. Если они расходятся — прав код; исправь документацию в той же задаче.
3. Не полагайся на память о прошлых сессиях: состав файлов и UI могли измениться.

## Ведение документации

- Любое изменение поведения, UI, данных, разрешений, локалей, сборок или ограничений — повод обновить
  соответствующий документ **в той же задаче**.
- Только текущее состояние: без changelog, дат, «было/стало» и истории решений.
- Один факт живёт в одном месте: архитектура — `docs/ARCHITECTURE.md`, сборка — `docs/BUILD.md`,
  проверка — `docs/VERIFICATION.md`, пользовательское описание — `README.md`.

## Карта документов

| Файл | Содержание |
|---|---|
| `docs/ARCHITECTURE.md` | Слои, сервис, движок записи, данные, UI, экспорт, флейворы, ограничения |
| `docs/BUILD.md` | Тулчейн, команды Gradle, флейворы, установка, эмулятор, проверка APK |
| `docs/VERIFICATION.md` | Обязательная проверка, синтетическая поездка, чек-лист UI |
| `README.md` | Пользовательское описание, установка, экспорт, ограничения |

## Незыблемые правила

- **Без Google Play Services и Google Maps.** Геолокация — только `android.location.LocationManager`,
  карта — osmdroid + тайлы OSM. API-ключи не нужны.
- **Фоновый сервис только типа `location`.** Запуск — из видимого UI или из уведомления; ошибки старта
  (`SecurityException`, `ForegroundServiceStartNotAllowedException`) перехватываются.
- **Движок записи — чистый Kotlin** без Android-зависимостей, покрыт JVM-тестами. Пороги не менять
  без тестов.
- **Текст только из ресурсов.** Язык по умолчанию — английский (`values/`), русский — `values-ru/`;
  хардкод пользовательских строк в Kotlin запрещён.
- **Минимализм UI.** Чёрный экран, крупные белые цифры DSEG7, лаймовый акцент, никаких светлых
  поверхностей и лишних панелей.
- **Демо-данные только во флейворе `demo`.** В `prod` кнопки и кода демо в UI нет.
- **Перед выдачей собираются оба флейвора** и проходят проверку из `docs/VERIFICATION.md`.

## Быстрые команды

```powershell
$env:JAVA_HOME = "C:\Android\jdk21"
$env:ANDROID_HOME = "C:\Android\Sdk"
$env:ANDROID_SDK_ROOT = "C:\Android\Sdk"
cd C:\fun\speedometer

C:\Android\gradle-8.9\bin\gradle.bat --no-daemon :app:testProdDebugUnitTest :app:testDemoDebugUnitTest
C:\Android\gradle-8.9\bin\gradle.bat --no-daemon :app:assembleProdDebug :app:assembleDemoDebug
```

APK: `app\build\outputs\apk\prod\debug\app-prod-debug.apk` и `...\demo\debug\app-demo-debug.apk`.
Копии для выдачи: `artifacts\speedometer-prod.apk` и `artifacts\speedometer-demo.apk`.
Устройство/эмулятор: `emulator-5554`. Подробности — `docs/BUILD.md`.
