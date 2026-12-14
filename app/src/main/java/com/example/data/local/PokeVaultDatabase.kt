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
        SealedProductEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class PokeVaultDatabase : RoomDatabase() {
    abstract fun setDao(): SetDao
    abstract fun cardCatalogDao(): CardCatalogDao
    abstract fun collectionDao(): CollectionDao
    abstract fun snapshotDao(): SnapshotDao
    abstract fun sealedProductDao(): SealedProductDao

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

        fun getInstance(context: Context): PokeVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PokeVaultDatabase::class.java,
                    "pokevault_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
