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
        SealedCollectionItemEntity::class,
        ItemPriceSnapshotEntity::class
    ],
    version = 17,
    exportSchema = false
)
abstract class PokeVaultDatabase : RoomDatabase() {
    abstract fun setDao(): SetDao
    abstract fun cardCatalogDao(): CardCatalogDao
    abstract fun collectionDao(): CollectionDao
    abstract fun snapshotDao(): SnapshotDao
    abstract fun sealedProductDao(): SealedProductDao
    abstract fun sealedCollectionDao(): SealedCollectionDao
    abstract fun itemPriceSnapshotDao(): ItemPriceSnapshotDao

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

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS item_price_snapshots (
                        itemType TEXT NOT NULL,
                        itemId TEXT NOT NULL,
                        dateKey TEXT NOT NULL,
                        pricePln REAL NOT NULL,
                        eurPlnRate REAL NOT NULL,
                        recordedAt INTEGER NOT NULL,
                        PRIMARY KEY(itemType, itemId, dateKey)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_item_price_snapshots_itemType_itemId ON item_price_snapshots(itemType, itemId)")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE portfolio_snapshots ADD COLUMN totalValueLowPln REAL")
                db.execSQL("ALTER TABLE portfolio_snapshots ADD COLUMN totalValueLowEur REAL")
                db.execSQL("ALTER TABLE item_price_snapshots ADD COLUMN avgPricePln REAL")
                db.execSQL("ALTER TABLE item_price_snapshots ADD COLUMN lowPricePln REAL")
                db.execSQL("ALTER TABLE item_price_snapshots ADD COLUMN manualPricePln REAL")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS card_visual_hashes")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN avgHoloEur REAL")
                db.execSQL("ALTER TABLE item_price_snapshots ADD COLUMN avgHoloPricePln REAL")
                db.execSQL("ALTER TABLE item_price_snapshots ADD COLUMN lowHoloPricePln REAL")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_item_price_snapshots_dateKey ON item_price_snapshots(dateKey)")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN tcgplayerProductId INTEGER")
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN tcgMarketUsd REAL")
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN tcgLowUsd REAL")
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN tcgMarketHoloUsd REAL")
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN tcgLowHoloUsd REAL")
                db.execSQL("ALTER TABLE cards_catalog ADD COLUMN preferredPriceSource TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cards_catalog_tcgplayerProductId ON cards_catalog(tcgplayerProductId)")

                db.execSQL("ALTER TABLE sealed_products ADD COLUMN tcgplayerProductId INTEGER")
                db.execSQL("ALTER TABLE sealed_products ADD COLUMN tcgMarketUsd REAL")
                db.execSQL("ALTER TABLE sealed_products ADD COLUMN tcgLowUsd REAL")
                db.execSQL("ALTER TABLE sealed_products ADD COLUMN preferredPriceSource TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sealed_products_tcgplayerProductId ON sealed_products(tcgplayerProductId)")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS portfolio_snapshots_new (
                        dateKey TEXT NOT NULL,
                        totalValuePln REAL NOT NULL,
                        totalValueEur REAL NOT NULL,
                        totalCostPln REAL NOT NULL,
                        eurPlnRate REAL NOT NULL,
                        totalCardsCount INTEGER NOT NULL,
                        recordedAt INTEGER NOT NULL,
                        totalValueLowPln REAL,
                        totalValueLowEur REAL,
                        priceSource TEXT NOT NULL DEFAULT 'CARDMARKET',
                        PRIMARY KEY(dateKey, priceSource)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO portfolio_snapshots_new (
                        dateKey, totalValuePln, totalValueEur, totalCostPln, eurPlnRate,
                        totalCardsCount, recordedAt, totalValueLowPln, totalValueLowEur, priceSource
                    )
                    SELECT dateKey, totalValuePln, totalValueEur, totalCostPln, eurPlnRate,
                           totalCardsCount, recordedAt, totalValueLowPln, totalValueLowEur, 'CARDMARKET'
                    FROM portfolio_snapshots
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE portfolio_snapshots")
                db.execSQL("ALTER TABLE portfolio_snapshots_new RENAME TO portfolio_snapshots")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS item_price_snapshots_new (
                        itemType TEXT NOT NULL,
                        itemId TEXT NOT NULL,
                        dateKey TEXT NOT NULL,
                        pricePln REAL NOT NULL,
                        eurPlnRate REAL NOT NULL,
                        recordedAt INTEGER NOT NULL,
                        avgPricePln REAL,
                        lowPricePln REAL,
                        avgHoloPricePln REAL,
                        lowHoloPricePln REAL,
                        manualPricePln REAL,
                        priceSource TEXT NOT NULL DEFAULT 'CARDMARKET',
                        PRIMARY KEY(itemType, itemId, dateKey, priceSource)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO item_price_snapshots_new (
                        itemType, itemId, dateKey, pricePln, eurPlnRate, recordedAt,
                        avgPricePln, lowPricePln, avgHoloPricePln, lowHoloPricePln, manualPricePln, priceSource
                    )
                    SELECT itemType, itemId, dateKey, pricePln, eurPlnRate, recordedAt,
                           avgPricePln, lowPricePln, avgHoloPricePln, lowHoloPricePln, manualPricePln, 'CARDMARKET'
                    FROM item_price_snapshots
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE item_price_snapshots")
                db.execSQL("ALTER TABLE item_price_snapshots_new RENAME TO item_price_snapshots")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_item_price_snapshots_itemType_itemId ON item_price_snapshots(itemType, itemId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_item_price_snapshots_dateKey ON item_price_snapshots(dateKey)")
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
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
