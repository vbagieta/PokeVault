package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.PokeVaultDatabase
import com.example.data.local.VaultPreferences
import com.example.data.remote.AppUpdateManager
import com.example.data.remote.CardmarketPriceGuideClient
import com.example.data.remote.CardmarketPriceSyncJobService
import com.example.data.remote.HiResImageManager
import com.example.data.remote.RemoteCatalogManager
import com.example.data.remote.VaultNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.example.data.repository.BackupManager
import com.example.data.repository.PokeVaultRepository
import com.example.data.source.DatabaseZipImporter
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

class AppContainer(application: Application) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val database: PokeVaultDatabase = PokeVaultDatabase.getInstance(application)
    private val preferences: VaultPreferences = VaultPreferences(application)
    private val backupManager: BackupManager = BackupManager(moshi)
    val remoteCatalogManager: RemoteCatalogManager = RemoteCatalogManager(moshi)
    private val cardmarketPriceClient: CardmarketPriceGuideClient = CardmarketPriceGuideClient(moshi)
    private val zipImporter: DatabaseZipImporter = DatabaseZipImporter(
        moshi = moshi,
        database = database,
        setDao = database.setDao(),
        cardCatalogDao = database.cardCatalogDao(),
        sealedProductDao = database.sealedProductDao()
    )

    val repository: PokeVaultRepository = PokeVaultRepository(
        setDao = database.setDao(),
        cardCatalogDao = database.cardCatalogDao(),
        collectionDao = database.collectionDao(),
        snapshotDao = database.snapshotDao(),
        sealedProductDao = database.sealedProductDao(),
        sealedCollectionDao = database.sealedCollectionDao(),
        itemPriceSnapshotDao = database.itemPriceSnapshotDao(),
        priceClient = cardmarketPriceClient,
        database = database,
        preferences = preferences,
        zipImporter = zipImporter,
        backupManager = backupManager
    )
}

class PokeVaultApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var startedActivitiesCount = 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: android.app.Activity) {
                startedActivitiesCount++
                isInForeground = startedActivitiesCount > 0
            }
            override fun onActivityStopped(activity: android.app.Activity) {
                startedActivitiesCount = (startedActivitiesCount - 1).coerceAtLeast(0)
                isInForeground = startedActivitiesCount > 0
            }
            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) = Unit
            override fun onActivityResumed(activity: android.app.Activity) = Unit
            override fun onActivityPaused(activity: android.app.Activity) = Unit
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) = Unit
            override fun onActivityDestroyed(activity: android.app.Activity) = Unit
        })
        VaultNotifications.registerAllChannels(this)
        AppUpdateManager.initialize(this)
        HiResImageManager.initialize(this)
        container = AppContainer(this)
        appScope.launch {
            AppUpdateManager.checkForUpdateIfDue(this@PokeVaultApp, force = false, notify = false)
        }
        appScope.launch {
            container.repository.prefsFlow
                .map { it.gyroCardTiltEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    HiResImageManager.setGyroCardTiltEnabled(enabled)
                }
        }
        CardmarketPriceSyncJobService.schedule(this)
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
            .allowRgb565(true)
            .crossfade(false)
            .build()
    }

    companion object {
        @Volatile
        var isInForeground: Boolean = false
            private set
    }
}
