package com.kitchino.app.warehouse.data.seed

import org.json.JSONArray
import org.json.JSONObject

private const val DEFAULT_LEAD_TIME_DAYS = 3
private const val DEFAULT_SHELF_LIFE_DAYS = 14
private const val EMPTY_AMOUNT = 0.0

data class SeedStock(
    val amount: Double,
    val shelfLifeDays: Int
)

data class SeedIngredient(
    val name: String,
    val unit: String,
    val leadTimeDays: Int,
    val category: String,
    val subcategory: String,
    val stock: SeedStock
)

data class SeedComponent(
    val ingredient: String,
    val amountPerUnit: Double
)

data class SeedRecipe(
    val dishName: String,
    val description: String,
    val category: String,
    val cookingTechnology: String,
    val isReadyMade: Boolean,
    val priceKopecks: Long?,
    val image: String,
    val composition: List<SeedComponent>,
    val steps: List<String>
)

data class SeedData(
    val ingredients: List<SeedIngredient>,
    val recipes: List<SeedRecipe>
)

object SeedJson {

    fun parse(json: String): SeedData {
        val root = JSONObject(json)
        return SeedData(
            ingredients = objects(root.optJSONArray("ingredients")).map(::toIngredient),
            recipes = objects(root.optJSONArray("recipes")).map(::toRecipe)
        )
    }

    private fun toIngredient(json: JSONObject): SeedIngredient {
        val stock = json.optJSONObject("stock")
        return SeedIngredient(
            name = json.optString("name").trim(),
            unit = json.optString("unit").trim(),
            leadTimeDays = json.optInt("leadTimeDays", DEFAULT_LEAD_TIME_DAYS),
            category = json.optString("category").trim(),
            subcategory = json.optString("subcategory").trim(),
            stock = SeedStock(
                amount = stock?.optDouble("amount", EMPTY_AMOUNT) ?: EMPTY_AMOUNT,
                shelfLifeDays = stock?.optInt("shelfLifeDays", DEFAULT_SHELF_LIFE_DAYS)
                    ?: DEFAULT_SHELF_LIFE_DAYS
            )
        )
    }

    private fun toRecipe(json: JSONObject): SeedRecipe = SeedRecipe(
        dishName = json.optString("dishName").trim(),
        description = json.optString("description").trim(),
        category = json.optString("category").trim(),
        cookingTechnology = json.optString("cookingTechnology").trim(),
        isReadyMade = json.optBoolean("isReadyMade", false),
        priceKopecks = priceOf(json),
        image = json.optString("image").trim(),
        composition = objects(json.optJSONArray("composition")).map(::toComponent),
        steps = stepsOf(json)
    )

    private fun priceOf(json: JSONObject): Long? =
        if (json.isNull("priceKopecks")) null else json.optLong("priceKopecks")

    private fun toComponent(json: JSONObject): SeedComponent = SeedComponent(
        ingredient = json.optString("ingredient").trim(),
        amountPerUnit = json.optDouble("amountPerUnit", EMPTY_AMOUNT)
    )

    private fun stepsOf(json: JSONObject): List<String> {
        val array = json.optJSONArray("steps") ?: return emptyList()
        return (0 until array.length())
            .map { index -> array.optString(index).trim() }
            .filter { it.isNotEmpty() }
    }

    private fun objects(array: JSONArray?): List<JSONObject> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index -> array.optJSONObject(index) }
    }
}