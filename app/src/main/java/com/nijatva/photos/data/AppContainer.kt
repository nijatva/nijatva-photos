package com.nijatva.photos.data

import android.content.Context
import com.nijatva.photos.data.db.AppDatabase
import com.nijatva.photos.sync.NoOpSyncProvider
import com.nijatva.photos.sync.SyncEngine

/**
 * Manual dependency container for the app.
 *
 * Note the sync engine is deliberately built with [NoOpSyncProvider]:
 * no cloud account is used, in this version or any other. If a destination is ever added,
 * swap the provider after sign-in via [SyncEngine.setProvider].
 */
class AppContainer(context: Context) {

    val database: AppDatabase = AppDatabase.build(context)

    val repository: PhotoRepository = PhotoRepository(
        mediaSource = MediaStoreDataSource(context),
        db = database
    )

    val smartIndexer: SmartIndexer = SmartIndexer(context, database)


    val syncEngine: SyncEngine = SyncEngine(
        queueDao = database.uploadQueueDao(),
        provider = NoOpSyncProvider()
    )
}
