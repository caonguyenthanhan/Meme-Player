package com.example.memeplayer.core_lib.streaming

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

object StreamCacheFactory {
    private const val CACHE_FOLDER = "stream_cache"
    private const val MAX_CACHE_BYTES = 256L * 1024L * 1024L

    @Volatile
    private var simpleCache: SimpleCache? = null

    fun createCachingDataSourceFactory(context: Context): DefaultDataSource.Factory {
        val upstreamFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("MemePlayer/1.6.0")
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(18_000)
            .setAllowCrossProtocolRedirects(true)

        val cacheFactory = CacheDataSource.Factory()
            .setCache(getCache(context))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        return DefaultDataSource.Factory(context, cacheFactory)
    }

    private fun getCache(context: Context): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: SimpleCache(
                File(context.cacheDir, CACHE_FOLDER),
                LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                StandaloneDatabaseProvider(context)
            ).also { simpleCache = it }
        }
    }
}
