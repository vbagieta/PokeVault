package com.example

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.PokeVaultDatabase
import com.example.data.local.VaultPreferences
import com.example.data.remote.NbpApi
import com.example.data.remote.TcgdexApi
import com.example.data.repository.BackupManager
import com.example.data.repository.PokeVaultRepository
import com.example.worker.DailyPriceSyncWorker
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
                else HttpLoggingInterceptor.Level.NONE
            }
        )
        .build()

    private val tcgdexApi: TcgdexApi = Retrofit.Builder()
        .baseUrl("https://api.tcgdex.net/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(TcgdexApi::class.java)

    private val nbpApi: NbpApi = Retrofit.Builder()
        .baseUrl("https://api.nbp.pl/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(NbpApi::class.java)

    private val database: PokeVaultDatabase = PokeVaultDatabase.getInstance(application)
    private val preferences: VaultPreferences = VaultPreferences(application)
    private val backupManager: BackupManager = BackupManager(moshi)

    val repository: PokeVaultRepository = PokeVaultRepository(
        setDao = database.setDao(),
        cardCatalogDao = database.cardCatalogDao(),
        collectionDao = database.collectionDao(),
        snapshotDao = database.snapshotDao(),
        preferences = preferences,
        tcgdexApi = tcgdexApi,
        nbpApi = nbpApi,
        backupManager = backupManager
    )
}

class PokeVaultApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        scheduleDailyBackgroundSync()
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("pokevault_card_images"))
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }

    private fun scheduleDailyBackgroundSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<DailyPriceSyncWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            DailyPriceSyncWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
