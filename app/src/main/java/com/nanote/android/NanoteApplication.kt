package com.nanote.android

import android.app.Application
import com.nanote.android.data.blob.BlobStore
import com.nanote.android.data.db.NanoteDatabase
import com.nanote.android.data.repo.BackupRepository
import com.nanote.android.data.repo.LibraryRepository
import com.nanote.android.data.repo.NotebookRepository
import com.nanote.android.data.repo.PdfImporter
import com.nanote.android.data.repo.SettingsRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

/** Manual DI container — everything the app needs, built once. */
class NanoteApplication : Application() {

    lateinit var db: NanoteDatabase
        private set
    lateinit var blobs: BlobStore
        private set
    lateinit var library: LibraryRepository
        private set
    lateinit var notebooks: NotebookRepository
        private set
    lateinit var settingsRepo: SettingsRepository
        private set
    lateinit var backup: BackupRepository
        private set
    lateinit var pdf: PdfImporter
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        db = NanoteDatabase.get(this)
        blobs = BlobStore(this, db.imageDao())
        library = LibraryRepository(db, blobs)
        notebooks = NotebookRepository(db, blobs)
        settingsRepo = SettingsRepository(this)
        backup = BackupRepository(db, library, blobs)
        pdf = PdfImporter(this, db, library, blobs)
        try {
            PDFBoxResourceLoader.init(applicationContext)
        } catch (e: Exception) {
            // pdfbox text layer degrades to null extraction if init fails
        }
    }

    companion object {
        lateinit var instance: NanoteApplication
            private set
    }
}
