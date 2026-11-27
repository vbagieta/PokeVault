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
        PortfolioSnapshotEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class PokeVaultDatabase : RoomDatabase() {
    abstract fun setDao(): SetDao
    abstract fun cardCatalogDao(): CardCatalogDao
    abstract fun collectionDao(): CollectionDao
    abstract fun snapshotDao(): SnapshotDao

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

        fun getInstance(context: Context): PokeVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PokeVaultDatabase::class.java,
                    "pokevault_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
