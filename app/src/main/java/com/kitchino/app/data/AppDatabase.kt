package com.kitchino.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import com.kitchino.app.warehouse.data.dao.ConsumptionLogDao
import com.kitchino.app.warehouse.data.dao.IngredientCategoryDao
import com.kitchino.app.warehouse.data.dao.IngredientDao
import com.kitchino.app.warehouse.data.dao.RecipeDao
import com.kitchino.app.warehouse.data.entity.ConsumptionLogEntity
import com.kitchino.app.warehouse.data.entity.IngredientCategoryEntity
import com.kitchino.app.warehouse.data.entity.IngredientEntity
import com.kitchino.app.warehouse.data.entity.RecipeEntity
import com.kitchino.app.warehouse.data.entity.RecipeIngredientEntity
import com.kitchino.app.warehouse.data.dao.IngredientBatchDao
import com.kitchino.app.warehouse.data.entity.IngredientBatchEntity

import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.kitchino.app.dishbatch.data.Converters
import com.kitchino.app.dishbatch.data.DiscountDecisionDao
import com.kitchino.app.dishbatch.data.DiscountDecisionEntity
import com.kitchino.app.dishbatch.data.DishBatchDao
import com.kitchino.app.dishbatch.data.DishBatchEntity
import com.kitchino.app.dishbatch.data.SalesLogDao
import com.kitchino.app.dishbatch.data.SalesLogEntity

import com.kitchino.app.employee.data.AuditLogEntity
import com.kitchino.app.employee.data.EmployeeEntity
import com.kitchino.app.employee.data.TrainingCardEntity
import com.kitchino.app.employee.data.TrainingProgressEntity
import com.kitchino.app.employee.data.EmployeeDao
import com.kitchino.app.employee.data.TrainingDao
import com.kitchino.app.employee.data.AuditLogDao

import com.kitchino.app.warehouse.data.dao.ReferenceDao
import com.kitchino.app.warehouse.data.entity.CookingTechnologyEntity
import com.kitchino.app.warehouse.data.entity.DishTypeEntity
import com.kitchino.app.warehouse.data.entity.DishTypeTechnologyEntity
import com.kitchino.app.warehouse.data.entity.RecipeStepEntity

private const val DEFAULT_MANAGER_PIN_HASH =
    "\$2a\$10\$kA5Q6W7MgwBzbspxdI5g2urbnhfF2KhO7MfgFikUrG2GqZh9exy3m"

val MIGRATION_1_2 = object : Migration(1,2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `ingredient` (`idIngredient` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `unit` TEXT NOT NULL, `leadTimeDays` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `ingredient_batch` (`idBatch` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `idIngredient` INTEGER NOT NULL, `initialVolume` REAL NOT NULL, `remainingVolume` REAL NOT NULL, `receivedAt` INTEGER NOT NULL, `expirationDate` INTEGER NOT NULL, `supplyPricePerUnit` REAL NOT NULL, FOREIGN KEY(`idIngredient`) REFERENCES `ingredient`(`idIngredient`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_ingredient_batch_idIngredient` ON `ingredient_batch` (`idIngredient`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_ingredient_batch_expirationDate` ON `ingredient_batch` (`expirationDate`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `recipe` (`idRecipe` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dishName` TEXT NOT NULL, `description` TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `recipe_ingredient` (`idRecipe` INTEGER NOT NULL, `idIngredient` INTEGER NOT NULL, `amountPerUnit` REAL NOT NULL, PRIMARY KEY(`idRecipe`, `idIngredient`), FOREIGN KEY(`idRecipe`) REFERENCES `recipe`(`idRecipe`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`idIngredient`) REFERENCES `ingredient`(`idIngredient`) ON UPDATE NO ACTION ON DELETE RESTRICT )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_ingredient_idIngredient` ON `recipe_ingredient` (`idIngredient`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `consumption_log` (`idConsumptionLog` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `idIngredient` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `amount` REAL NOT NULL, `reason` TEXT NOT NULL, `idRecipe` INTEGER, `batchSize` INTEGER)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_consumption_log_idIngredient` ON `consumption_log` (`idIngredient`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `audit_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `actorId` INTEGER NOT NULL, `action` TEXT NOT NULL, `payload` TEXT NOT NULL, `prevHash` TEXT NOT NULL, `hash` TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `employees` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `role` TEXT NOT NULL, `pinHash` TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `cards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `recipeId` INTEGER NOT NULL, `question` TEXT NOT NULL, `answer` TEXT NOT NULL, `orderId` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `progress` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `employeeId` INTEGER NOT NULL, `cardId` INTEGER NOT NULL, `interval` INTEGER NOT NULL, `factor` REAL NOT NULL, `nextReview` INTEGER NOT NULL, `repetition` INTEGER NOT NULL)")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3){
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `sales_log` (`idSale` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `idDish` INTEGER NOT NULL, `quantity` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_log_idDish` ON `sales_log` (`idDish`)")
    }
}

private fun seedReferenceData(db: SupportSQLiteDatabase) {
    db.execSQL(
        "INSERT OR IGNORE INTO dish_type (id, name) VALUES " +
                "(1, 'Закуски'), (2, 'Салаты'), (3, 'Супы'), (4, 'Основные блюда'), " +
                "(5, 'Гарнир'), (6, 'Соус'), (7, 'Выпечка'), (8, 'Десерты')"
    )
    db.execSQL(
        "INSERT OR IGNORE INTO cooking_technology (id, name) VALUES " +
                "(1, 'Варка'), (2, 'Жарка'), (3, 'Тушение'), (4, 'Запекание'), (5, 'Гриль'), " +
                "(6, 'На пару'), (7, 'Без термообработки'), (8, 'Заморозка'), (9, 'Взбивание')"
    )
    db.execSQL(
        "INSERT OR IGNORE INTO dish_type_technology (idDishType, idTechnology) VALUES " +
                "(1, 1), (1, 2), (1, 4), (1, 7), " +
                "(2, 1), (2, 4), (2, 7), " +
                "(3, 1), " +
                "(4, 1), (4, 2), (4, 3), (4, 4), (4, 5), (4, 6), " +
                "(5, 1), (5, 2), (5, 4), (5, 6), " +
                "(6, 1), (6, 7), " +
                "(7, 4), " +
                "(8, 2), (8, 4), (8, 7), (8, 8), (8, 9)"
    )
}

private fun seedIngredientCategories(db: SupportSQLiteDatabase) {
    db.execSQL(
        "INSERT OR IGNORE INTO ingredient_category (name, shelfLifeDays) VALUES " +
                "('Рыба и Морепродукты', 2), ('Морепродукты', 2), ('Рыба', 2), " +
                "('Мясо и Птица', 3), ('Птица', 3), ('Мясо', 3), " +
                "('Молочные продукты', 7), ('Хлеб', 7), ('Зелень', 7), " +
                "('Овощи', 14), ('Фрукты', 14), ('Яйца', 35), " +
                "('Бакалея', 365), ('Крупы и макароны', 365), ('Напитки', 365), " +
                "('Орехи', 365), ('Сахар и сладости', 365), ('Соусы', 365), " +
                "('Соусы и заправки', 365), ('Масла и жиры', 365), " +
                "('Консервы', 730), ('Специи и приправы', 730), " +
                "('Замороженные продукты', 90)"
    )
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `recipe` ADD COLUMN `isReadyMade` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `recipe` ADD COLUMN `category` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `recipe` ADD COLUMN `cookingTechnology` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `ingredient` ADD COLUMN `category` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `ingredient` ADD COLUMN `subcategory` TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `recipe` ADD COLUMN `priceKopecks` INTEGER")
        db.execSQL("ALTER TABLE `dish_batch` ADD COLUMN `basePriceKopecks` INTEGER")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `dish_type` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_dish_type_name` ON `dish_type` (`name`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `cooking_technology` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_cooking_technology_name` ON `cooking_technology` (`name`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `dish_type_technology` (`idDishType` INTEGER NOT NULL, `idTechnology` INTEGER NOT NULL, PRIMARY KEY(`idDishType`, `idTechnology`), FOREIGN KEY(`idDishType`) REFERENCES `dish_type`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`idTechnology`) REFERENCES `cooking_technology`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_dish_type_technology_idTechnology` ON `dish_type_technology` (`idTechnology`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `recipe_step` (`idStep` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `idRecipe` INTEGER NOT NULL, `stepNumber` INTEGER NOT NULL, `text` TEXT NOT NULL, FOREIGN KEY(`idRecipe`) REFERENCES `recipe`(`idRecipe`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_step_idRecipe` ON `recipe_step` (`idRecipe`)")
        seedReferenceData(db)
        db.execSQL("UPDATE `recipe` SET `cookingTechnology` = 'Без термообработки' WHERE `cookingTechnology` = 'Сырое'")
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `sales_log` ADD COLUMN `unitPriceKopecks` INTEGER")
        db.execSQL("ALTER TABLE `sales_log` ADD COLUMN `appliedDiscountPercent` REAL")
        db.execSQL("ALTER TABLE `sales_log` ADD COLUMN `totalKopecks` INTEGER")
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `recipe` ADD COLUMN `imagePath` TEXT")
        db.execSQL("ALTER TABLE `consumption_log` ADD COLUMN `idEmployee` INTEGER")
    }
}

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `ingredient_category` (`name` TEXT NOT NULL, `shelfLifeDays` INTEGER NOT NULL, PRIMARY KEY(`name`))")
        seedIngredientCategories(db)
        db.execSQL("INSERT OR IGNORE INTO `ingredient_category` (`name`, `shelfLifeDays`) SELECT DISTINCT trim(`category`), 365 FROM `ingredient` WHERE trim(`category`) != ''")
    }
}

@Database(entities = [DishBatchEntity::class, DiscountDecisionEntity::class,
    IngredientEntity::class, IngredientCategoryEntity::class, IngredientBatchEntity::class,
    RecipeEntity::class,
    RecipeIngredientEntity::class,ConsumptionLogEntity::class, AuditLogEntity::class,
    EmployeeEntity::class, TrainingCardEntity::class, TrainingProgressEntity::class, SalesLogEntity::class,
    DishTypeEntity::class, CookingTechnologyEntity::class, DishTypeTechnologyEntity::class,
    RecipeStepEntity::class], version = 9)
@TypeConverters(Converters::class)
abstract class AppDatabase  : RoomDatabase(){

    abstract fun returnDishBatchDao() : DishBatchDao
    abstract fun returnDiscountDecisionDao() : DiscountDecisionDao
    abstract fun returnReferenceDao(): ReferenceDao
    abstract fun returnIngredientCategoryDao(): IngredientCategoryDao
    abstract fun returnIngredientDao(): IngredientDao
    abstract fun returnIngredientBatchDao(): IngredientBatchDao
    abstract fun returnRecipeDao(): RecipeDao
    abstract fun returnConsumptionLogDao(): ConsumptionLogDao
    abstract fun returnEmployeeDao(): EmployeeDao
    abstract fun returnTrainingDao(): TrainingDao
    abstract fun returnAuditLogDao(): AuditLogDao
    abstract fun returnSalesLogDao(): SalesLogDao



    companion object{
        private var instance: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            synchronized(this) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                        context,
                        AppDatabase::class.java,
                        "app_database"
                    ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                        .addCallback(object : RoomDatabase.Callback() {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                super.onCreate(db)
                                seedReferenceData(db)
                                seedIngredientCategories(db)
                                db.execSQL(
                                    "INSERT INTO employees (name, role, pinHash) VALUES (?, ?, ?)",
                                    arrayOf("admin", "MANAGER", DEFAULT_MANAGER_PIN_HASH)
                                )
                            }
                        })
                        .build()
                }
                return instance!!
            }
        }
    }
}