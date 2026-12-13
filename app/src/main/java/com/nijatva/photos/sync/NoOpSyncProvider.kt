package com.nijatva.photos.sync

/**
 * The provider that is always active: this app has no cloud of its own.
 * Everything stays on the device; sync attempts report [SyncResult.NotConfigured].
 */
class NoOpSyncProvider : CloudSyncProvider {

    override val providerId: String = "local-only"
    override val label: String = "Local only \u2014 no cloud configured"

    override suspend fun isConfigured(): Boolean = false

    override suspend fun authenticate(credentials: SyncCredentials): SyncAccount =
        throw UnsupportedOperationException("No cloud provider is connected in this version.")

    override suspend fun disconnect() = Unit

    override suspend fun upload(mediaId: Long): SyncResult = SyncResult.NotConfigured

    override suspend fun availableQuotaBytes(): Long? = null
}
