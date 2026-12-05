package com.example.memeplayer.core_lib.playlist

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        VideoTagEntity::class,
        PlaylistSearchEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class PlaylistDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS playlist_search
                    USING fts4(playlistId, searchableText)
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    INSERT INTO playlist_search(playlistId, searchableText)
                    SELECT
                        p.id,
                        trim(
                            coalesce(p.name, '') || ' ' ||
                            coalesce(p.normalizedName, '') || ' ' ||
                            coalesce((
                                SELECT group_concat(pi.displayName, ' ')
                                FROM playlist_items pi
                                WHERE pi.playlistId = p.id
                            ), '') || ' ' ||
                            coalesce((
                                SELECT group_concat(pi.normalizedDisplayName, ' ')
                                FROM playlist_items pi
                                WHERE pi.playlistId = p.id
                            ), '') || ' ' ||
                            coalesce((
                                SELECT group_concat(pi.filePath, ' ')
                                FROM playlist_items pi
                                WHERE pi.playlistId = p.id
                            ), '') || ' ' ||
                            coalesce((
                                SELECT group_concat(vt.tag, ' ')
                                FROM video_tags vt
                                INNER JOIN playlist_items pi ON pi.videoUri = vt.videoUri
                                WHERE pi.playlistId = p.id
                            ), '') || ' ' ||
                            coalesce((
                                SELECT group_concat(vt.normalizedTag, ' ')
                                FROM video_tags vt
                                INNER JOIN playlist_items pi ON pi.videoUri = vt.videoUri
                                WHERE pi.playlistId = p.id
                            ), '')
                        )
                    FROM playlists p
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: PlaylistDatabase? = null

        fun getInstance(context: Context): PlaylistDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PlaylistDatabase::class.java,
                    "playlist_library.db"
                ).addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }

        internal fun resetInstanceForTest() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
        }
    }
}
