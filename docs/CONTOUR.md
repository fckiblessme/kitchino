# Декларация инструментального контура проекта Kitchino

Автор: Скрыпникова Д.М., группа С326. Проект: Kitchino.

Позиции 1-7 - версия из ПЗ №1 МДК.01.04. Позиция 8 добавлена в ПЗ №4 МДК.03.02
(динамическая диагностика JVM-слоя участка warehouse).

| Позиция | Средство | Назначение | Способ подключения | Статус |
|---|---|---|---|---|
| 1 Сборка | Gradle 9.6.0 + AGP 9.4.0 | Компиляция Kotlin в DEX, упаковка APK | gradlew wrapper, app/build.gradle.kts | Работает |
| 2 Зависимости | Version catalog (gradle/libs.versions.toml) | Фиксация версий библиотек | app/build.gradle.kts -> libs.versions.toml | Работает |
| 3 Тестирование | JUnit 4.13.2 | Модульные проверки логики на JVM | ./gradlew test, app/src/test | Работает |
| 4 Статический анализ | Android Lint; detekt 1.23.8 (добавлен в ПЗ №3 МДК.03.02) | Поиск проблем в коде и ресурсах | ./gradlew lint; config/detekt/gate.yml, .github/workflows/warehouse-gate.yml | Работает |
| 5 Динамическая диагностика приложения | Logcat (adb logcat) + Debugger Android Studio | Диагностика времени выполнения, точки останова | Android Studio, adb | Работает |
| 6 Профилирование | Android Studio Profiler | Замер CPU, памяти, сети | Android Studio -> Profiler | По запросу |
| 7 CI | GitHub Actions | Сборка и тесты на каждый PR и push в main | .github/workflows/build.yml | Работает |
| 8 Динамическая диагностика JVM-слоя участка | JDK Flight Recorder (JDK 17) | Наблюдение исключений, файловых операций, кучи и потоков в прогоне модульных проверок участка warehouse | Ключ JVM -XX:StartFlightRecording, подключается личным контуром tools/warehouse/pz04-diagnostics.init.gradle; включение: -I tools/warehouse/pz04-diagnostics.init.gradle -Ppz04Jfr=true; отчёт docs/quality/pz04/warehouse-diagnostics-run.jfr (перезаписывается); фильтр warehouse задаётся отдельно через --tests; чтение: jfr summary, jfr print | Работает |