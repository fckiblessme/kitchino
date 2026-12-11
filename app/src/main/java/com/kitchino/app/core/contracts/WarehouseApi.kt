package com.kitchino.app.core.contracts

/**
 * Публичный контракт модуля склада и рецептов.
 *
 * Назначение: списание ингредиентов со склада при приготовлении блюда по рецепту
 * и предоставление справочных данных о рецептах другим модулям (партии блюд,
 * сотрудники). За границей контракта скрыты работа с базой Room, расчёт дефицита
 * и распределение списания по партиям.
 *
 * Зависимости: реализация обращается к базе данных Room через репозиторий и DAO
 * склада. Сети и системных часов как источника бизнес-времени контракт не использует.
 * Реализация формирует CSV-файл отчета о списании; владелец файла
 * ConsumptionReportWriter, наружу выходит только путь к файлу.
 *
 * Потребитель зависит от контракта, а не от конкретной реализации, поэтому
 * реализацию можно подменить без изменения потребителя.
 */
interface WarehouseApi {

    /**
     * Списать ингредиенты со склада по рецепту.
     *
     * Проверяет право сотрудника на приготовление, существование рецепта и
     * достаточность каждого ингредиента; при успехе уменьшает остаток партий
     * и записывает списание в журнал.
     *
     * @param recipeId идентификатор рецепта.
     * @param batchSize число порций, строго больше нуля.
     * @return результат списания:
     *   - [ConsumeResult.Success] — все ингредиенты списаны;
     *   - [ConsumeResult.NotPermitted] — у текущего сотрудника нет права
     *     MAKE_DISH, склад не изменён;
     *   - [ConsumeResult.InsufficientStock] — дефицит, склад не изменён;
     *   - [ConsumeResult.RecipeNotFound] — рецепт не найден, склад не изменён;
     *   - [ConsumeResult.DishLimitReached] — превышен предел количества порций
     *     одного блюда, склад не изменён.
     * @throws IllegalArgumentException если [batchSize] <= 0.
     *
     * Порядок проверки нарушений: [batchSize] > 0 -> право MAKE_DISH ->
     * рецепт существует -> предел порций блюда -> достаточность ингредиентов ->
     * списание. При любом отказе склад и журнал остаются без изменений.
     *
     * Владение: входные аргументы не изменяются; возвращаемый результат (в том
     * числе список [ConsumeResult.InsufficientStock.missing]) принадлежит
     * вызывающему и не разделяется с внутренним состоянием.
     *
     * Побочные эффекты: изменение [remainingVolume] партий, вставка записей в
     * `consumption_log`, запись действия в журнал аудита. Списание по партиям
     * ведётся в порядке возрастания срока годности (FEFO).
     *
     * Пример:
     * ```
     * when (val r = api.consumeIngredients(recipeId, 2)) {
     *     is ConsumeResult.Success -> show("Готово")
     *     ConsumeResult.NotPermitted -> show("Нет прав на приготовление")
     *     is ConsumeResult.InsufficientStock -> show("Не хватает: ${r.missing}")
     *     ConsumeResult.RecipeNotFound -> show("Рецепт не найден")
     *     is ConsumeResult.DishLimitReached -> show("Предел порций этого блюда")
     * }
     * ```
     */
    suspend fun consumeIngredients(recipeId: Long, batchSize: Int): ConsumeResult

    /**
     * Вернуть информацию о рецепте по идентификатору.
     *
     * Побочные эффекты отсутствуют: операция только читает базу.
     *
     * @param recipeId идентификатор рецепта.
     * @return [RecipeInfo] для существующего рецепта или `null`, если рецепта нет.
     */
    suspend fun getRecipeInfo(recipeId: Long): RecipeInfo?

    /**
     * Вернуть список всех рецептов.
     *
     * Побочные эффекты отсутствуют: операция только читает базу.
     *
     * @return список [RecipeInfo]; пустой список, если рецептов нет.
     */
    suspend fun listRecipes(): List<RecipeInfo>
}

/**
 * Результат списания ингредиентов.
 *
 * Категории ошибок различимы типом, а не текстом, поэтому потребитель
 * обрабатывает их через `when` без разбора строк.
 */
sealed interface ConsumeResult {

    /**
     * Успешное списание: остатки партий уменьшены, записи в журнале добавлены.
     *
     * При успехе дополнительно формируется CSV-отчет о списании:
     * reportPath содержит путь к файлу отчета или null, если отчет не формировался;
     * reportError содержит сообщение об ошибке формирования отчета или null.
     * Ошибка отчета не отменяет списание: склад и журнал изменены, ложный успех не публикуется.
     */
    data class Success(
        val reportPath: String? = null,
        val reportError: String? = null
    ) : ConsumeResult

    /**
     * У текущего сотрудника нет права MAKE_DISH. Склад и журнал не изменены.
     *
     * Возвращается, когда сотрудник не вошёл в систему или его роль не
     * предполагает приготовление блюд.
     */
    data object NotPermitted : ConsumeResult

    /**
     * Нехватка хотя бы одного ингредиента. Склад и журнал не изменены.
     *
     * @property missing перечень дефицитов: идентификатор, название, недостающее
     * количество и единица измерения для каждого ингредиента.
     */
    data class InsufficientStock(
        val missing: List<MissingIngredient>
    ) : ConsumeResult

    /** Рецепт не найден. Склад и журнал не изменены. */
    data object RecipeNotFound : ConsumeResult

    /**
     * Превышен предел количества порций одного блюда. Склад и журнал не изменены.
     *
     * @property limitPortions допустимый предел в порциях.
     * @property currentPortions сколько порций уже есть: на раздаче или
     * приготовлено за текущие сутки, в зависимости от [perDay].
     * @property perDay true — превышен суточный предел приготовления,
     * false — предел готовых порций на раздаче.
     */
    data class DishLimitReached(
        val limitPortions: Int,
        val currentPortions: Int,
        val perDay: Boolean
    ) : ConsumeResult
}

/**
 * Информация о рецепте для отображения и межмодульного обмена.
 *
 * @property id идентификатор рецепта.
 * @property dishName название блюда.
 */
data class RecipeInfo(
    val id: Long,
    val dishName: String
)

/**
 * Описание одного недостающего ингредиента.
 *
 * @property ingredientId идентификатор ингредиента.
 * @property name название ингредиента.
 * @property missingAmount недостающее количество.
 * @property unit единица измерения.
 */
data class MissingIngredient(
    val ingredientId: Long,
    val name: String,
    val missingAmount: Double,
    val unit: String
)