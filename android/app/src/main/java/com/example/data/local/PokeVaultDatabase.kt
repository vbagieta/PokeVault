package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SetEntity::class,
        CardCatalogEntity::class,
        CollectionItemEntity::class,
        PortfolioSnapshotEntity::class,
        SealedProductEntity::class,
        CardVisualHashEntity::class,
        SealedCollectionItemEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class PokeVaultDatabase : RoomDatabase() {
    abstract fun setDao(): SetDao
    abstract fun cardCatalogDao(): CardCatalogDao
    abstract fun collectionDao(): CollectionDao
    abstract fun snapshotDao(): SnapshotDao
    abstract fun sealedProductDao(): SealedProductDao
    abstract fun cardVisualHashDao(): CardVisualHashDao
    abstract fun sealedCollectionDao(): SealedCollectionDao

    companion object {
        @Volatile
        private var INSTANCE: PokeVaultDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sets_cache ADD COLUMN symbolUrl TEXT")
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN lowHoloEur REAL")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sets_cache ADD COLUMN language TEXT NOT NULL DEFAULT 'en'")
                db.execSQL("ALTER TABLE sets_cache ADD COLUMN apiSetId TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sets_cache_language ON sets_cache(language)")
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN language TEXT NOT NULL DEFAULT 'en'")
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN apiCardId TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cards_catalog_language ON cards_catalog(language)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sealed_products (
                        sealedId TEXT NOT NULL PRIMARY KEY,
                        setId TEXT NOT NULL,
                        setName TEXT NOT NULL,
                        setCode TEXT NOT NULL,
                        name TEXT NOT NULL,
                        imageUrl TEXT,
                        language TEXT NOT NULL DEFAULT 'en'
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sealed_products_setId ON sealed_products(setId)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS card_visual_hashes (
                        cardId TEXT NOT NULL PRIMARY KEY,
                        language TEXT NOT NULL,
                        artDHash INTEGER NOT NULL,
                        fullDHash INTEGER NOT NULL,
                        colorSignature INTEGER NOT NULL,
                        FOREIGN KEY(cardId) REFERENCES cards_catalog(cardId) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_card_visual_hashes_language ON card_visual_hashes(language)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sealed_products_name ON sealed_products(name)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sealed_products_setCode ON sealed_products(setCode)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sealed_collection_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sealedId TEXT NOT NULL,
                        condition TEXT NOT NULL DEFAULT 'NM',
                        quantity INTEGER NOT NULL DEFAULT 1,
                        addedAt INTEGER NOT NULL,
                        FOREIGN KEY(sealedId) REFERENCES sealed_products(sealedId) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sealed_collection_items_sealedId ON sealed_collection_items(sealedId)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN manualPricePln REAL")
                db.execSQL("ALTER TABLE sealed_products ADD COLUMN manualPricePln REAL")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sealed_collection_items ADD COLUMN purchasePricePln REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN cardmarketProductId INTEGER")
                db.execSQL("ALTER TABLE sealed_products ADD COLUMN cardmarketProductId INTEGER")
                db.execSQL("ALTER TABLE sealed_products ADD COLUMN trendEur REAL")
                db.execSQL("ALTER TABLE sealed_products ADD COLUMN avg7Eur REAL")
                db.execSQL("ALTER TABLE sealed_products ADD COLUMN lowEur REAL")
                db.execSQL("ALTER TABLE sealed_products ADD COLUMN priceUpdatedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cards_catalog_cardmarketProductId ON cards_catalog(cardmarketProductId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sealed_products_cardmarketProductId ON sealed_products(cardmarketProductId)")
            }
        }

        fun getInstance(context: Context): PokeVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PokeVaultDatabase::class.java,
                    "pokevault_local.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
