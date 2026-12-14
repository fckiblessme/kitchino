# Модульная карта проекта Kitchino

Версия: 1.4.
Статус: актуально для веток dishbatch, warehouse и employee.

## Обозначения

- **Модуль** — часть программы с определенной ответственностью и публичной границей.
- **Контракт** — публичный интерфейс модуля, через который его использует потребитель.
- **Зависимость** — направление «потребитель → модуль» (стрелка). Потребитель зависит от контракта, а не от конкретной реализации; реализация выбирается в точке сборки.
- **Точка сборки** — место, где выбирается и связывается конкретная реализация контракта.

## Модули

| Модуль | Пакет | Ответственность | Контракт |
|---|---|---|---|
| dishbatch/decision | `com.kitchino.app.dishbatch.domain` | Рекомендация для партии блюда (без действия / скидка / списание) | `DiscountDecisionProvider.recommendAction(batch, currentTime)` |
| dishbatch/sales | `com.kitchino.app.dishbatch.domain` | Темп продаж в порциях в час | `SalesVelocity.calculatePortionsPerHour(...)` |
| dishbatch/data | `com.kitchino.app.dishbatch.data` | Хранение партий, решений и журнала продаж (Room) | `DishBatchDao`, `SalesLogDao`, `DiscountDecisionDao` |
| warehouse | `com.kitchino.app.warehouse` | Учет ингредиентов, рецептов, списание по рецепту | `WarehouseApi`, `ConsumeIngredientsUseCase` |
| warehouse/consume | `com.kitchino.app.core.contracts`, `com.kitchino.app.warehouse.domain` | Списание ингредиентов по рецепту с проверкой достаточности и дефицитным анализом | `WarehouseApi.consumeIngredients(recipeId, batchSize): ConsumeResult` |
| warehouse/forecast | `com.kitchino.app.warehouse.domain` | Прогноз расхода и срока годности ингредиента | `Forecast` (чистые функции), `ForecastUseCase.execute(id)` |
| warehouse/data | `com.kitchino.app.warehouse.data` | Хранение ингредиентов, партий, рецептов, журнала списаний (Room), фотографии рецептов | `IngredientDao`, `IngredientBatchDao`, `RecipeDao`, `ConsumptionLogDao`, `RecipeImages` |
| warehouse/seed | `com.kitchino.app.warehouse.data.seed` | Автозаполнение справочника из `assets/seed` при старте: ингредиенты, рецепты, фотографии, партии, цены | `RecipeSeeder.seedMissing(): SeedReport`, `SeedData` / `SeedJson.parse` |
| warehouse/ui | `com.kitchino.app.warehouse.ui` | Экраны склада, рецептов, истории, приготовления и общий диалог фильтра | ViewModel + StateFlow, `IngredientCategoryFilterDialog`, `RecipeFilterDialog` |
| employee/session | `com.kitchino.app.employee.domain`, `com.kitchino.app.auth` | Вход по имени и PIN, текущий сотрудник, матрица прав | `EmployeeApi`, `SessionManager`, `PermissionChecker` |
| employee/audit | `com.kitchino.app.employee.domain`, `.ui.audit` | Запись и проверка хеш-цепочки, просмотр и экспорт журнала | `AuditApi`, `AuditChain`, `AuditLogDao` |
| employee/management | `com.kitchino.app.employee.ui.management` | Добавление сотрудника, смена PIN, удаление | `EmployeeManagementViewModel`, `EmployeeDao` |
| employee/training | `com.kitchino.app.employee.ui` (файлы в `ui/training`), `.domain` | Шаги приготовления, прогресс сотрудника, расчёт интервалов SM-2 | `CookingGuideViewModel`, `Sm2Scheduler`, `TrainingDao`; `TrainingApi` существует, текущая навигация его не использует |
| employee/service | `com.kitchino.app.employee.service` | Приём строк через локальный сокет в отдельном процессе, вывод в Logcat | `AuditService`, `audit_channel`; не основной Room-журнал |
| ui | `com.kitchino.app.dishbatch.ui` и др. | Экраны Compose | ViewModel + StateFlow |
| employee/auth | `com.kitchino.app.employee.domain`, `com.kitchino.app.auth` | Вход по PIN, роль в сессии, проверка прав на действие | `EmployeeRepository.login(name, pin): LoginResult`, `PermissionChecker.can(role, action)`, `SessionManager` |
| employee/audit | `com.kitchino.app.employee.domain`, `com.kitchino.app.employee.data` | Журнал действий с цепочкой хешей: добавление и проверка | `AuditChain.append(...)`, `AuditChain.verifyChain(logs): Long?`, `AuditLogDao` |
| employee/training | `com.kitchino.app.employee.domain`, `com.kitchino.app.employee.data` | Интервальные повторения по SM-2 и прогресс шагов рецепта | `Sm2Scheduler.schedule(progress, quality, now)`, `TrainingDao` |
| employee/data | `com.kitchino.app.employee.data` | Хранение сотрудников, прогресса обучения и журнала (Room) | `EmployeeDao`, `TrainingDao`, `AuditLogDao` |
| employee/ui | `com.kitchino.app.employee.ui` | Экраны входа, регистрации, меню, журнала аудита, управления сотрудниками и приготовления по шагам | ViewModel + StateFlow |
| employee/service | `com.kitchino.app.employee.service` | Приём сообщений по локальному сокету в отдельном процессе (`:audit_process`) | `AuditService` |

## Реализации контрактов

| Контракт | Реализация | Назначение | Статус |
|---|---|---|---|
| `EmployeeApi` | `EmployeeApiImpl` | Текущий сотрудник и права текущей сессии | подключён через `EmployeeDependencies` |
| `AuditApi` | `AuditApiImpl` | Запись в основной Room-журнал с хеш-цепочкой | подключён через `EmployeeDependencies` |
| `TrainingApi` | `TrainingApiImpl` | Навигация к обучению | существует; текущий переход из рецептов выполняется напрямую |
| `WarehouseApi` | `WarehouseApiImpl` | Списание через базу Room | работает |
| `WarehouseApi` | `FakeWarehouseApi` | Списание в памяти без базы (демо и тест потребителя) | работает |
| `DiscountDecisionProvider` | `ExpiryDiscountDecision` | Решение по доле остатка срока годности | работает |
| `DiscountDecisionProvider` | `VelocityDiscountDecision` | Решение с учетом темпа продаж | работает |
| `AuditApi` | `AuditApiImpl` | Запись действия в журнал через `AuditChain.append` | работает |
| `EmployeeApi` | `EmployeeApiImpl` | Список сотрудников и поиск по имени | работает |
| `TrainingApi` | `TrainingApiImpl` | Карточки обучения по рецепту | не используется (задел) |

## Зависимости
```
ui/RecipesScreen → ui/MakeDishViewModel ui/MakeDishViewModel → warehouse/consume (WarehouseApi) ui/IngredientsScreen → ui/IngredientsViewModel → warehouse/forecast (ForecastUseCase)
warehouse/consume: WarehouseApiImpl → ConsumeIngredientsUseCase → warehouse/data warehouse/consume: FakeWarehouseApi → (без БД, in-memory) warehouse/forecast: ForecastUseCase → Forecast (чистые функции), warehouse/data warehouse/data → AppDatabase (единая схема Room), warehouse/consume: ConsumeIngredientsUseCase → ConsumptionReportWriter (CSV-отчет о списании)
ui/DishBatchScreen → ui/DishBatchViewModel ui/DishBatchViewModel → dishbatch/decision (DiscountDecisionProvider) dishbatch/decision → dishbatch/sales (SalesVelocity), dishbatch/data (DishBatchEntity) dishbatch/sales → dishbatch/data (SalesLogEntity) dishbatch/data → AppDatabase (единая схема Room)
ui/LoginScreen → AuthViewModel → employee/auth (EmployeeRepository.login) → employee/audit (AuditChain.append) → employee/data (AuditLogDao)
ui/RegistrationScreen → AuthViewModel → employee/data (EmployeeDao) ui/MenuScreen → employee/auth (PermissionChecker, SessionManager)
ui/AuditScreen → AuditViewModel → employee/audit (AuditChain.verifyChain) employee/audit: AuditApiImpl → AuditChain → employee/data (AuditLogDao)
ui/CookingGuideScreen → CookingGuideViewModel → warehouse/consume (WarehouseApi), employee/training (Sm2Scheduler), employee/data (TrainingDao)
employee/service: MainActivity.startService → AuditService ← AuditViewModel.sendToProcess (сокет audit_channel, процесс :audit_process)
```

Загрузчик сида `warehouse/seed` читает только `assets/seed` (`recipes.json`, `recipe_images/`), разбирает данные `SeedJson` и пишет через DAO; фотографии копирует `RecipeImages` в `filesDir/recipe_images`. Общий диалог `ui/components/IngredientCategoryFilterDialog` используют экраны склада и истории, `ui/recipes` работает с собственным `RecipeFilterDialog`.

## Точки сборки

`WarehouseDependencies` создаёт свойство `warehouseApi` с выведенным типом `WarehouseApiImpl`. `MainActivity` передаёт контейнер зависимостей в `AppNavHost`, где создаётся `MakeDishViewModelFactory(warehouseApi = ...)`; потребитель принимает интерфейс `WarehouseApi`. Для подмены достаточно передать `FakeWarehouseApi` в ту же фабрику — код `MakeDishViewModel` не изменяется, так как потребитель зависит от контракта, а не от конкретной реализации. `DishBatchViewModel` получает `DiscountDecisionProvider` через фабрику в `MainActivity` тем же способом.
Модуль `employee` собирается в `EmployeeDependencies` (`MainActivity` создаёт один экземпляр): `repository`, `permissionChecker`, `sessionManager`, `employeeApi`, `auditApi`. `AuthViewModel` получает `EmployeeDao` и `EmployeeRepository` через фабрику в `AppNavHost`, `CookingGuideViewModel` — репозиторий, `WarehouseApi` и функцию загрузки шагов `loadSteps`, поэтому подмена `WarehouseApi` на `FakeWarehouseApi` не меняет код экрана приготовления.

## Связи и точка сборки employee

`EmployeeDependencies` создаёт `EmployeeRepository`, `SessionManager`, `PermissionChecker`, `EmployeeApiImpl` и `AuditApiImpl`. `AppNavHost` передаёт вошедшего сотрудника в общую сессию и собирает экраны сотрудников, аудита и пошагового приготовления.

```text
AuthViewModel → EmployeeRepository.login → EmployeeDao, PinHasher, AuditChain, AuditLogDao
AppNavHost → SessionManager → EmployeeApiImpl → PermissionChecker
EmployeeManagementViewModel → EmployeeDao, AuditApi
AuditViewModel → AuditLogDao, EmployeeDao, SessionManager, PermissionChecker, AuditChain
CookingGuideViewModel → EmployeeRepository, Sm2Scheduler, WarehouseApi, загрузка шагов рецепта
AuditViewModel → локальный сокет audit_channel → AuditService (:audit_process) → Logcat
```

Контракт `TrainingApi` не используется текущим переходом из рецептов: `AppNavHost` вызывает навигацию напрямую. Основной аудит в Room и диагностический сокет — разные каналы. Подробности, матрица прав и ограничения: [EMPLOYEE.md](EMPLOYEE.md).

## Границы

- `dishbatch/decision` **не зависит** от UI и напрямую от БД: вход — сущность и время, выход — решение. Проверяется тестами на JVM без эмулятора.
- `warehouse/consume` (контракт `WarehouseApi`) не зависит от UI. Потребитель `MakeDishViewModel` зависит только от контракта; реализация `WarehouseApiImpl` скрыта за границей и обращается к Room. `FakeWarehouseApi` работает без базы. Реализация дополнительно пишет CSV-отчет о списании: владелец файла ConsumptionReportWriter, дескриптор закрывается блоком use, наружу выходит только путь к файлу.
- `warehouse/forecast` (`Forecast`) — чистые функции без обращений к БД и системным часам; `ForecastUseCase` читает данные из репозитория и передает их в `Forecast`.
- `warehouse/seed` зависит от `assets` и DAO, но не от UI: результат — `SeedReport` и строки в лог, ошибки не пробрасываются в экраны.
- Все модули данных сходятся в единой `AppDatabase` (версия 8), зарегистрированы миграции 1→…→8 в `AppDatabase.kt`.
- Изоляция контрактами неполная: `ConsumeIngredientsUseCase` напрямую создаёт `DishBatchEntity`, а `DishBatchViewModel` получает DAO рецептов, сотрудников и общую базу.
- В `DishBatchViewModel.recordSale` транзакция объединяет продажу, остаток и аудит. Применение решения и ручное списание используют `BatchDecisionStore`: история, свежая партия и основной аудит объединены транзакцией; дополнительная IPC-отправка выполняется после неё.
- `MainActivity` напрямую загружает `DiscountConfigFileSource`; кэширующая обёртка исследована, но в этой точке не используется.
- `employee/domain` не зависит от Android: `AuditChain`, `Sm2Scheduler`, `PermissionChecker` — обычные классы и объекты, проверяются на JVM без эмулятора (`AuditChainTest` — 6 тестов, `TrainingSchedulerTest` — 6 тестов, `PermissionCheckerTest`).
- `employee/auth`: `EmployeeRepository.login` — единственное место, где проверяется PIN (`PinHasher.verify`, bcrypt cost 10) и одновременно пишется запись в журнал (`LOGIN` / `LOGIN_FAILED`), то есть FR-12 выполняется в том же вызове, что и проверка.
- `employee/audit`: сущность журнала имеет `hash` и `prevHash`; `verifyChain` возвращает `null` для целой цепочки и id записи при расхождении. Ограничение: хеш-цепочка без внешней опорной точки не обнаруживает полностью пересчитанный хвост — это зафиксировано тестом `recomputedHashBreaksNextLink`.
- `employee/training`: прогресс шагов хранится в таблице `progress` (`cardId` = `recipe_step.idStep`), поэтому миграция схемы не потребовалась; «Начать сначала» — это режим экрана (`reviewing`), записи прогресса не удаляются.
- Изоляция контрактами неполная: `AuthViewModel` получает `EmployeeDao` напрямую для регистрации, а `EmployeeRepository` содержит неиспользуемые методы карточек обучения; `RoleEntity` объявлена, но не входит в `AppDatabase`.
- `employee/service`: `AuditService` слушает `LocalServerSocket("audit_channel")` в процессе `:audit_process`, сообщения пишутся только в Logcat — это демонстрация IPC из практической, к журналу аудита не относится.
- Гейт модуля: `.github/workflows/employee-gate.yml` запускает `testDebugUnitTest` по `com.kitchino.app.employee.*` и `detekt` по каталогу модуля с общим `config/detekt/gate.yml`; модуль проходит с 0 замечаний.
