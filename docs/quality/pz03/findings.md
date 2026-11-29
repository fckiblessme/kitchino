# ПР 3 МДК.03.02 — разбор находок detekt, участок dishbatch

Версия объекта: `e18cf10` (код участка на момент первого прогона; конфигурация анализатора — `ba565d7`).
Анализатор: detekt-cli 1.23.8. Команда: `./tools/detekt/dishbatch.sh full docs/quality/pz03/detekt-full-before.txt`.
Область: `dishbatch/data`, `dishbatch/domain`, `dishbatch/ui/DishBatchViewModel.kt`, `experiment/DishBatchProcessing.kt` (22 файла, 976 loc). `DishBatchScreen.kt` исключён — вёрстка, объектом не является (п. 3 методички).

Первый прогон: 39 находок, 6 правил. Gate-набор на той же версии: 25 находок (MagicNumber).

## Решения по находкам

Обозначения решений: **ИС** — исправить сейчас; **ИП** — исправить позже (технический долг, указаны причина и ответственный); **ПЛ** — подавить локально; **ПБ** — принять без изменений.

### Истинные срабатывания — исправлены (запрос на слияние: ветка `dishbatch`, коммиты `c6e3263`, `d6d0caa`)

| ID | Правило, место | Достижимость и последствие | Решение, основание | Подтверждение |
|---|---|---|---|---|
| П1 | MagicNumber — `ExpiryDiscountDecision.kt:30` (50.0) | Достижимо всегда: `recommendAction` вызывается при каждом обновлении списка партий и на каждом шаге симуляции. Уровень «тяжёлой» скидки записан литералом здесь, в `VelocityDiscountDecision:26,29` и в `DaySimulation.rateBoost:46`. Смена уровня в одном месте оставит остальные три: проверка `discountPercent == 50.0` в Velocity-провайдере перестанет срабатывать, клиент получит «скидку 50 % поверх 50 %» либо решение не усилится. Неверная скидка → прямой финансовый ущерб | ИС. Единый источник `DiscountPercent.HEAVY` | Повторный прогон: находок нет. `DiscountDecisionEngineTest` (24), `DiscountDecisionVelocityTest` (13), `HysteresisDiscountDecisionTest` (8) — PASSED |
| П2 | MagicNumber — `ExpiryDiscountDecision.kt:35` (20.0) | То же для уровня «лёгкой» скидки: дублирован в `VelocityDiscountDecision:24` и `DaySimulation:45` | ИС. `DiscountPercent.LIGHT` | То же |
| П3 | MagicNumber — `VelocityDiscountDecision.kt:24` (20.0) | Достижимо: ветка `NO_ACTION -> DISCOUNT 20` при отставании темпа продаж | ИС. `DiscountPercent.LIGHT` | То же |
| П4 | MagicNumber — `VelocityDiscountDecision.kt:26` (50.0 в сравнении) | Ключевая точка расхождения: сравнение с «чужим» литералом вместо константы движка | ИС. `DiscountPercent.HEAVY` | То же |
| П5 | MagicNumber — `VelocityDiscountDecision.kt:29` (50.0) | Ветка усиления скидки с 20 до 50 % | ИС. `DiscountPercent.HEAVY` | То же |
| П6, П7 | MagicNumber — `DaySimulation.kt:45,46` (20.0, 50.0 в `rateBoost`) | Ключи `when` должны совпадать с уровнями движка; при расхождении симуляция перестанет ускорять продажи и даст неверную оценку эффекта движка (используется в отчётах ПР2) | ИС. `DiscountPercent.LIGHT/HEAVY` | `DaySimulationTest` (4) — PASSED |
| П8, П9 | MagicNumber — `DaySimulation.kt:45,46` (1.5, 2.5) | Коэффициенты модели, используются только здесь; риск низкий, но имена раскрывают смысл | ИС. `LIGHT_DISCOUNT_BOOST`, `HEAVY_DISCOUNT_BOOST` | То же |
| П10 | MagicNumber — `DaySimulation.kt:102` (100.0) | Перевод процентов в долю; единственное место, риск низкий | ИС. `PERCENT_DIVISOR` | То же |
| П11, П12 | MagicNumber — `DaySimulation.kt:111`, `VelocityDiscountDecision.kt:19` (3_600_000.0) | Конверсия «мс в часе» записана литералом в двух местах, а в `SalesVelocity` уже есть `MILLISECONDS_PER_HOUR` (private). Три копии одной величины — риск расхождения при правке | ИС. `SalesVelocity.MILLISECONDS_PER_HOUR` сделана публичной, литералы заменены | `SalesVelocityTest` (14) — PASSED |
| П13, П14 | MagicNumber — `DiscountThresholds.kt:18` (1000.0, 10.0) | Факторы округления до десятых процента; одна функция форматирования, риск низкий | ИС. `TENTHS_OF_PERCENT`, `TENTHS_PER_PERCENT` | `DiscountThresholdsTest` (8) — PASSED |
| П15 | MagicNumber — `DishBatchViewModel.kt:81` (5000) | Таймаут `WhileSubscribed`: влияет на задержку отключения потока, не на решения | ИС. `SUBSCRIPTION_TIMEOUT_MILLIS = 5_000L` | Компилятор: параметр `Long`, литерал ранее преобразовывался неявно |
| П16–П25 | MagicNumber — `DishBatchProcessing.kt:28–40` (4L, 45, 3_600_000L, 1.05, 30, 0.15, 0.2, 6.0, 50, 10) | Параметры генератора синтетических партий для серий ПР4 «спрятаны» в теле цикла; они определяют воспроизводимость протоколов `docs/experiments/pz04-*` | ИС. Именованные константы; значения прежние, `Random(seed)` даёт ту же последовательность | `DishBatchCpuBenchmarkTest.sequentialAndParallelVersionsGiveSameResult`, `DishBatchMechanismTest`, `DishBatchSharedStateTest` — PASSED; протоколы после прогона восстановлены, цифры в отчёте ПР4 не изменены |
| П31–П35 | NewLineAtEndOfFile — `SalesLogDao`, `DishBatchDao`, `DiscountDecisionDao`, `DiscountDecisionEntity`, `DishBatchViewModel` | На поведение не влияет; добавление строки в конец файла даёт шум в diff | ИС. Добавлен перевод строки | Повторный прогон: находок нет |

### Истинные срабатывания — отложены (технический долг)

| ID | Правило, место | Достижимость и последствие | Решение, основание | Ответственный, приоритет |
|---|---|---|---|---|
| П36 | LongMethod 63/60 — `DaySimulation.simulateDish` | Достижимо при каждом прогоне симуляции. Это не дефект поведения: функция покрыта `DaySimulationTest`, выход — сравнение «с движком / без». Риск — сопровождаемость: шаг движка, учёт продаж и аккумуляция результата в одном теле | ИП. Выделить шаг движка в отдельную функцию; после сдачи, чтобы не менять структуру функции, на которой построены выводы ПР2 | Стрельцова, низкий |
| П37, П38 | LongParameterList 9/8 — `DishBatchViewModel`, `DishBatchViewModelFactory` | Конструктор вызывается фабрикой из `MainActivity`. Поведение не затронуто; риск — при добавлении зависимости правятся три места | ИП. Требуется агрегат зависимостей (`DishBatchDependencies`) и правка общей точки сборки `MainActivity` — отдельное изменение с собственным review | Стрельцова, средний |
| П39 | SwallowedException — `DiscountConfigFileSource.kt:23` (`e` не используется) | Достижимо, редко: файл проходит проверку `canRead()`, но чтение падает (файл удалён между проверкой и чтением, ошибка ввода-вывода). Причина ошибки теряется, пользователь видит общее «Ошибка чтения файла…», диагностика невозможна | ИП. В модуле нет канала журналирования; вывод причины в пользовательский текст меняет контракт, проверяемый `DiscountConfigFileSourceTest` (10 тестов) и `docs/SPEC.md` | Стрельцова, низкий |

### Принято без изменений

| ID | Правило, место | Достижимость и последствие | Решение, основание |
|---|---|---|---|
| П26–П30 | ReturnCount — `CachedDiscountConfigSource.load` (3), `DiscountConfigFileSource.load` (4), `DiscountConfigFileSource.read` (3), `SalesVelocity.calculatePortionsPerHour` (4), `calculateHoursToSellOut` (3) | Каждый `return` — отдельный исход со своим сообщением пользователю либо защитная проверка (`guard clause`) с `null`. Сведение к одному выходу потребовало бы вложенных выражений и ухудшило бы читаемость веток ошибок. Последствия для продукта нет: поведение покрыто тестами | ПБ. Правило нарушено формально; перестройка ради счётчика ухудшает код. Тесты: `DiscountConfigFileSourceTest` 10/10, `SalesVelocityTest` 14/14 |

Ложных срабатываний в отчёте нет: каждая находка проверена чтением кода; для П36–П38 подтверждено, что поведение не меняется (тесты модуля проходят без правок).

## Итог прогона после исправления

| Набор | До (`e18cf10`) | После (`c6e3263`) |
|---|---|---|
| Полный (`dishbatch-full.yml`) | 39 | 9 (П26–П39) |
| Gate (`dishbatch-gate.yml`) | 25 | 0 |

Файлы отчётов: `detekt-full-before.txt`, `detekt-full-after.txt`, `detekt-gate-after.txt`.
