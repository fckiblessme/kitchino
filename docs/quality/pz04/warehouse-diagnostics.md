# Протокол динамической диагностики участка warehouse (Р1)

Практическая работа №4, МДК.03.02. Автор: Скрыпникова Д.М., группа С326.
Проект: Kitchino, репозиторий https://github.com/fckiblessme/kitchino.

## 1. Объект и условия прогона

| Параметр | Значение |
|---|---|
| Участок | модуль «Склад и рецепты», пакет com.kitchino.app.warehouse |
| Проверяемый владелец файла отчета | app/src/main/java/com/kitchino/app/warehouse/domain/ConsumptionReportWriter.kt |
| Версия продукта | ветка warehouse, commit f3c102b (версия прогона) |
| ОС | Windows 11 10.0 |
| Среда выполнения тестов | JDK 17.0.19 (Temurin) |
| Сборка | Gradle 9.6.0, Android Gradle Plugin 9.4.0, wrapper в gradle/wrapper/gradle-wrapper.properties |
| Средство диагностики | JDK Flight Recorder, формат файла записи версии 2.1 |
| Позиция декларации контура | docs/CONTOUR.md, позиция 8 |

## 2. Средство и обоснование выбора

Выбран JDK Flight Recorder - средство динамической диагностики для JVM-стека.

Обоснование: подозреваемый механизм ошибки - работа с внешним ресурсом (файл отчета) на уровне JVM,
поэтому наблюдение ведется на стеке JVM. Профилировщик Android Studio и режимы StrictMode из
декларации контура относятся к процессу приложения и не исполняют ветки отказа владельца файла:
в поставке владелец отчета не подключен (app/src/main/java/com/kitchino/app/warehouse/WarehouseDependencies.kt
создает ConsumeIngredientsUseCase без reportWriter), поэтому отказ записи в приложении недостижим.

## 3. Ключи запуска и способ подключения

Ключ JVM:

    -XX:StartFlightRecording=filename=docs/quality/pz04/warehouse-diagnostics-run.jfr,settings=profile,dumponexit=true,
    jdk.FileWrite#threshold=0 ms,jdk.FileRead#threshold=0 ms,jdk.FileForce#threshold=0 ms,
    jdk.JavaExceptionThrow#enabled=true,jdk.JavaExceptionThrow#stackTrace=true,
    jdk.JavaErrorThrow#enabled=true,jdk.JavaErrorThrow#stackTrace=true

Ключ подключается личным контуром tools/warehouse/pz04-diagnostics.init.gradle. Контур подключается
только явным ключом -I, по умолчанию не действует, в сборку поставки не входит; общий файл
app/build.gradle.kts не изменялся.

Строка запуска:

    .\gradlew.bat :app:testDebugUnitTest --tests "com.kitchino.app.warehouse.pz04.*" --tests "com.kitchino.app.warehouse.domain.*" --rerun -I tools/warehouse/pz04-diagnostics.init.gradle -Ppz04Jfr=true

Место в контуре: расширенный прогон (по значимому изменению и по риску), в обязательный шаг
конвейера не включен.

## 4. Стимулы и число повторений

| Сценарий | Что исполняет | Повторений |
|---|---|---|
| С1 | серия успешных записей с повторным открытием и закрытием писателя | 200 |
| С2 | каталог отчета задан существующим файлом (путь занят) | 100 |
| С3 | ошибочный вход: пустой список, разделитель в поле, отрицательное количество, NaN | по 1 |
| С4 | модульные проверки участка (стимул ПЗ2): ConsumptionReportWriterTest, FakeWarehouseApiTest, ForecastTest | 27 |

Итог прогона: 30 тестов, 0 отказов, BUILD SUCCESSFUL.

## 5. Отчет средства и наблюдения

Файлы в docs/quality/pz04:

| Файл | Содержание |
|---|---|
| warehouse-diagnostics-run.jfr | запись средства, 1728480 байт |
| warehouse-diagnostics-summary.txt | сводка: перечень событий и их число |
| warehouse-diagnostics-filewrite.txt | события jdk.FileWrite с путями файлов отчета и стеками |
| warehouse-diagnostics-exceptions.txt | выжимка по исключению владельца файла |
| warehouse-diagnostics-notfound.txt | события отказа открытия файла со стеками |
| warehouse-diagnostics-observations.txt | протокол наблюдений прогона (условия, счетчики ресурсов) |

Ключевые числа записи: 312 событий jdk.FileWrite, 2436 jdk.FileRead, 1461 jdk.JavaExceptionThrow,
4 jdk.GCHeapSummary, 8 jdk.ThreadStart, 4 jdk.ThreadEnd, длительность записи 1 с.

Рисунок 1 - строка запуска и итог прогона средства (shot-01-run.png).
Выгрузки отчета средства приведены в приложении Б к отчету: рисунок Б.1 - сводка записи
(shot-03-jfr-summary.png), рисунок Б.2 - события записи файлов (shot-04-jfr-filewrite.png),
рисунок Б.3 - протокол наблюдений (shot-02-protocol.png).

## 6. Находки и их статус

| № | Ситуация | Фактическая реакция | Статус и основание |
|---|---|---|---|
| Н1 | Серия 200 успешных записей | успешных 200, различных путей 155, повторных путей 45, файлов 155 | подтверждено: имя файла содержит только миллисекунды; основание - протокол наблюдений и 312 событий записи |
| Н2 | Ресурсы при серии | открыто 200, закрыто 200, осталось открытых 0, прервано записей 0 | нарушений не обнаружено на проверенном пути |
| Н3 | Путь каталога занят файлом, 100 запусков | отказов 100 из 100, писателей открыто 0, файлов создано 0 | соответствует требованию; в записи 101 событие java.io.FileNotFoundException со стеком FileOutputStream и кадром ConsumptionReportWriter.write строка 21; сценарий исполняет ветку ошибки открытия, не ветку отказа создания каталога |
| Н4 | Разделитель в поле ingredient | результат Ok, в файле строка из 4 полей вместо 3 | подтверждено: нарушение формата CSV; в штатном потоке недостижимо, так как идентификатор числовой |
| Н5 | Отрицательное количество, NaN | результат Ok, значения записаны без проверки | недостаток требования CR-001, не дефект кода |
| Н6 | Пустой список строк | Error «Нет данных для отчета» | соответствует требованию |
| Н7 | Исключение владельца файла | в записи одно событие java.io.IOException со стеком ConsumptionReportWriterTest$workError_noPartialFileLeft$writer$1$1.write строка 58 | подтверждено: средство наблюдает ветку отказа записи |
| Н8 | Служебные исключения каркаса | 1359 событий: ClassNotFoundException 584, worker.org.gradle.internal.classloader.ClassNotFoundExceptionNoStackTrace 582, NoSuchMethodException 124, NoSuchMethodError 44, NoSuchFieldException 18, IncompatibleClassChangeError 4, TypeNotPresentException 2, NoSuchAlgorithmException 1 | ложные срабатывания: стеки в java.lang.invoke и загрузчике классов Gradle, к коду участка не относятся. Остальные 102 события относятся к участку: FileNotFoundException 101 (Н3, Н7) и IOException 1 (Н7) |
| Н9 | Отказ, не являющийся IOException | не наблюдался в этом прогоне | непроверенный класс: ветка перехвата java.io.IOException не покрывает иные исключения, проверяется в ПЗ4 этап 3 |

Кандидаты в дефекты: Н1 (потеря отчета при совпадении имени файла), Н9 (частичный файл и выход
исключения наружу при отказе, не являющемся IOException).

## 7. Проверенные пути

1. Успешная запись отчета с открытием и закрытием писателя.
2. Повторное открытие и закрытие в серии из 200 операций.
3. Отказ открытия файла при занятом пути (100 запусков).
4. Пустой вход, разделитель в поле, отрицательное количество, NaN.
5. Отказ записи в виде java.io.IOException.

## 8. Непроверенные классы условий

1. Отказ создания каталога (mkdirs возвращает false): ветка не исполнена ни одним тестом, так как
   существующий путь проходит проверку на существование. Проверяется в ПЗ4 этап 3, отказ О1.
2. Отказ записи, не являющийся java.io.IOException (например, SecurityException): проверяется в ПЗ4
   этап 3, отказ О3.
3. Нехватка места на диске и исчерпание дескрипторов: не проверялись, ограничение среды.
4. Одновременная запись из нескольких потоков: не проверялась, владелец файла не синхронизирован.
5. Поведение в приложении целиком: владелец отчета в поставке не подключен, наблюдение велось на
   уровне JVM-слоя участка.