package com.nanote.android.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TabEntity::class,
        FolderEntity::class,
        NotebookEntity::class,
        PageEntity::class,
        PageDocEntity::class,
        PdfTextEntity::class,
        ThumbEntity::class,
        NbPreviewEntity::class,
        RecordingEntity::class,
        TagEntity::class,
        ImageMetaEntity::class,
        MetaEntity::class,
        QuarantineEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class NanoteDatabase : RoomDatabase() {
    abstract fun tabDao(): TabDao
    abstract fun folderDao(): FolderDao
    abstract fun notebookDao(): NotebookDao
    abstract fun pageDao(): PageDao
    abstract fun recordingDao(): RecordingDao
    abstract fun tagDao(): TagDao
    abstract fun imageDao(): ImageDao
    abstract fun metaDao(): MetaDao
    abstract fun quarantineDao(): QuarantineDao

    companion object {
        @Volatile private var instance: NanoteDatabase? = null

        fun get(context: Context): NanoteDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NanoteDatabase::class.java,
                    "nanote.db",
                ).build().also { instance = it }
            }
    }
}
