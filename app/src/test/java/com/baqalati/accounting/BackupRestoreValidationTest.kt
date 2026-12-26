package com.baqalati.accounting

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class BackupRestoreValidationTest {
    private lateinit var context: Context
    private lateinit var helper: BaqalatiDatabase

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("baqalati.db")
        File(context.getDatabasePath("baqalati.db").parentFile, "baqalati.db.previous").delete()
        File(context.getDatabasePath("baqalati.db").parentFile, "baqalati.db.restore").delete()
        helper = BaqalatiDatabase(context)
        helper.writableDatabase.execSQL("INSERT INTO products(name,sku) VALUES('بيانات أصلية','ORIGINAL')")
    }

    @After fun tearDown() {
        helper.close()
        context.deleteDatabase("baqalati-restore-validation.db")
    }

    @Test fun missingRequiredInvoiceItemsTableRejectsRestoreWithoutTouchingLiveDatabase() {
        val archiveDatabase = copyLiveDatabase("invalid-missing-invoice-items.db")
        val invalidDb = SQLiteDatabase.openDatabase(archiveDatabase.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try { invalidDb.execSQL("DROP TABLE invoice_items") } finally { invalidDb.close() }
        val archive = zipDatabase(archiveDatabase, "invalid-missing-invoice-items.zip")

        assertThrows(IllegalStateException::class.java) {
            BackupRestore.restore(context, helper, Uri.fromFile(archive))
        }
        assertEquals("بيانات أصلية", helper.readableDatabase.rawQuery(
            "SELECT name FROM products WHERE sku='ORIGINAL'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getString(0) })
    }

    @Test fun missingRequiredInvoiceItemColumnRejectsRestoreWithoutTouchingLiveDatabase() {
        val archiveDatabase = copyLiveDatabase("invalid-missing-invoice-item-column.db")
        val invalidDb = SQLiteDatabase.openDatabase(archiveDatabase.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            invalidDb.execSQL("ALTER TABLE invoice_items RENAME TO invoice_items_with_total")
            invalidDb.execSQL(
                "CREATE TABLE invoice_items(id INTEGER PRIMARY KEY AUTOINCREMENT,invoice_id INTEGER NOT NULL,product_id INTEGER NOT NULL,unit_name TEXT NOT NULL DEFAULT '',qty REAL NOT NULL,unit_price REAL NOT NULL,cost_total REAL NOT NULL,FOREIGN KEY(invoice_id) REFERENCES invoices(id),FOREIGN KEY(product_id) REFERENCES products(id))"
            )
            invalidDb.execSQL(
                "INSERT INTO invoice_items(id,invoice_id,product_id,unit_name,qty,unit_price,cost_total) SELECT id,invoice_id,product_id,unit_name,qty,unit_price,cost_total FROM invoice_items_with_total"
            )
            invalidDb.execSQL("DROP TABLE invoice_items_with_total")
        } finally { invalidDb.close() }
        val archive = zipDatabase(archiveDatabase, "invalid-missing-invoice-item-column.zip")

        assertThrows(IllegalStateException::class.java) {
            BackupRestore.restore(context, helper, Uri.fromFile(archive))
        }
        assertOriginalDatabaseIsIntact()
    }

    @Test fun corruptDatabaseArchiveIsRejectedWithoutTouchingLiveDatabase() {
        val corruptDatabase = File(context.cacheDir, "corrupt-backup.db").apply {
            writeText("not a SQLite database")
        }
        val archive = zipDatabase(corruptDatabase, "corrupt-backup.zip")

        assertThrows(RuntimeException::class.java) {
            BackupRestore.restore(context, helper, Uri.fromFile(archive))
        }
        assertOriginalDatabaseIsIntact()
    }

    @Test fun failedReplacementPreservesLiveDatabaseAndExistingRecoveryFile() {
        val archiveDatabase = copyLiveDatabase("valid-replacement-blocked.db")
        val archive = zipDatabase(archiveDatabase, "valid-replacement-blocked.zip")
        val previousDb = File(context.getDatabasePath("baqalati.db").parentFile, "baqalati.db.previous")
        previousDb.writeText("recovery data")

        try {
            assertThrows(IllegalStateException::class.java) {
                BackupRestore.restore(context, helper, Uri.fromFile(archive))
            }
            assertOriginalDatabaseIsIntact()
            assertEquals("recovery data", previousDb.readText())
        } finally {
            previousDb.delete()
        }
    }

    @Test fun supportedLegacyDatabaseIsMigratedOnDisposableCopyWithoutChangingSource() {
        val archiveDatabase = copyLiveDatabase("legacy-v14.db")
        val legacyDb = SQLiteDatabase.openDatabase(archiveDatabase.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            legacyDb.execSQL("CREATE TABLE organization_profile_v14(id INTEGER PRIMARY KEY CHECK(id=1),organization_uuid TEXT NOT NULL UNIQUE,name TEXT NOT NULL DEFAULT '',created_at TEXT NOT NULL)")
            legacyDb.execSQL("INSERT INTO organization_profile_v14(id,organization_uuid,name,created_at) SELECT id,organization_uuid,name,created_at FROM organization_profile")
            legacyDb.execSQL("DROP TABLE organization_profile")
            legacyDb.execSQL("ALTER TABLE organization_profile_v14 RENAME TO organization_profile")
            legacyDb.version = BAQALATI_DATABASE_VERSION - 1
        } finally { legacyDb.close() }

        val migrated = BackupRestore.validateAndMigrateDatabaseCopy(context, archiveDatabase)
        try {
            val migratedDb = SQLiteDatabase.openDatabase(migrated.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                assertEquals(BAQALATI_DATABASE_VERSION, migratedDb.version)
                assertTrue(migratedDb.rawQuery("PRAGMA integrity_check", null).use { it.moveToFirst() && it.getString(0) == "ok" })
                assertEquals(0, migratedDb.rawQuery("PRAGMA foreign_key_check", null).use { it.count })
            } finally { migratedDb.close() }
            val sourceDb = SQLiteDatabase.openDatabase(archiveDatabase.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try { assertEquals(BAQALATI_DATABASE_VERSION - 1, sourceDb.version) } finally { sourceDb.close() }
        } finally {
            migrated.delete()
            context.deleteDatabase("baqalati-restore-validation.db")
        }
    }

    @Test fun failedFinalSchemaValidationAfterMigrationPreservesLiveDatabase() {
        val archiveDatabase = copyLiveDatabase("legacy-v14-missing-index.db")
        val legacyDb = SQLiteDatabase.openDatabase(archiveDatabase.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            legacyDb.execSQL("DROP INDEX idx_invoice_date")
            legacyDb.version = BAQALATI_DATABASE_VERSION - 1
        } finally { legacyDb.close() }
        val archive = zipDatabase(archiveDatabase, "legacy-v14-missing-index.zip")

        assertThrows(IllegalArgumentException::class.java) {
            BackupRestore.restore(context, helper, Uri.fromFile(archive))
        }
        assertEquals(1, helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM products WHERE sku='ORIGINAL'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) })
    }

    @Test fun unsupportedFutureDatabaseVersionIsRejectedBeforeLiveDatabaseIsClosed() {
        val archiveDatabase = copyLiveDatabase("invalid-future-version.db")
        val futureDb = SQLiteDatabase.openDatabase(archiveDatabase.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try { futureDb.version = BAQALATI_DATABASE_VERSION + 1 } finally { futureDb.close() }
        val archive = zipDatabase(archiveDatabase, "invalid-future-version.zip")

        assertThrows(IllegalStateException::class.java) {
            BackupRestore.restore(context, helper, Uri.fromFile(archive))
        }
        assertEquals(1, helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM products WHERE sku='ORIGINAL'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) })
    }

    @Test fun archiveWithoutSettingsPreservesCurrentDevicePreferences() {
        val preferences = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
        assertTrue(preferences.edit().putString("restore_compatibility_probe", "keep-me").commit())
        try {
            val archiveDatabase = copyLiveDatabase("legacy-without-settings.db")
            val archive = zipDatabase(archiveDatabase, "legacy-without-settings.zip")

            BackupRestore.restore(context, helper, Uri.fromFile(archive))

            assertEquals("keep-me", preferences.getString("restore_compatibility_probe", null))
        } finally {
            preferences.edit().remove("restore_compatibility_probe").commit()
        }
    }

    private fun copyLiveDatabase(name: String): File {
        helper.writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { }
        helper.close()
        val source = context.getDatabasePath("baqalati.db")
        val target = File(context.cacheDir, name)
        source.copyTo(target, overwrite = true)
        helper = BaqalatiDatabase(context)
        helper.writableDatabase
        return target
    }

    private fun assertOriginalDatabaseIsIntact() {
        assertEquals(1, helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM products WHERE sku='ORIGINAL'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) })
    }

    private fun zipDatabase(database: File, name: String): File {
        val archive = File(context.cacheDir, name)
        ZipOutputStream(FileOutputStream(archive)).use { zip ->
            zip.putNextEntry(ZipEntry("baqalati.db"))
            database.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        return archive
    }
}
