package com.baqalati.accounting

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

internal const val BAQALATI_DATABASE_VERSION = 16

class BaqalatiDatabase(context: Context, databaseName: String = "baqalati.db") : SQLiteOpenHelper(context, databaseName, null, BAQALATI_DATABASE_VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE products(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,sku TEXT NOT NULL DEFAULT '',category TEXT NOT NULL DEFAULT 'عام',unit TEXT NOT NULL DEFAULT 'حبة',cost REAL NOT NULL DEFAULT 0,price REAL NOT NULL DEFAULT 0,qty REAL NOT NULL DEFAULT 0,min_qty REAL NOT NULL DEFAULT 0,active INTEGER NOT NULL DEFAULT 1)")
        db.execSQL("CREATE TABLE product_units(id INTEGER PRIMARY KEY AUTOINCREMENT,product_id INTEGER NOT NULL,unit_name TEXT NOT NULL,factor REAL NOT NULL DEFAULT 1,price REAL NOT NULL DEFAULT 0,barcode TEXT NOT NULL DEFAULT '',FOREIGN KEY(product_id) REFERENCES products(id))")
        db.execSQL("CREATE TABLE parties(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,phone TEXT NOT NULL DEFAULT '',type TEXT NOT NULL CHECK(type IN ('CUSTOMER','SUPPLIER')),balance REAL NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE invoices(id INTEGER PRIMARY KEY AUTOINCREMENT,number TEXT NOT NULL UNIQUE,type TEXT NOT NULL,party_id INTEGER,product_id INTEGER NOT NULL,qty REAL NOT NULL,unit_price REAL NOT NULL,total REAL NOT NULL,paid REAL NOT NULL,cost_total REAL NOT NULL,created_at TEXT NOT NULL,FOREIGN KEY(party_id) REFERENCES parties(id),FOREIGN KEY(product_id) REFERENCES products(id))")
        db.execSQL("CREATE TABLE invoice_items(id INTEGER PRIMARY KEY AUTOINCREMENT,invoice_id INTEGER NOT NULL,product_id INTEGER NOT NULL,unit_name TEXT NOT NULL DEFAULT '',qty REAL NOT NULL,unit_price REAL NOT NULL,total REAL NOT NULL,cost_total REAL NOT NULL,unit_factor REAL NOT NULL DEFAULT 1,base_qty REAL NOT NULL DEFAULT 0,FOREIGN KEY(invoice_id) REFERENCES invoices(id),FOREIGN KEY(product_id) REFERENCES products(id))")
        db.execSQL("CREATE TABLE stock_movements(id INTEGER PRIMARY KEY AUTOINCREMENT,product_id INTEGER NOT NULL,qty_change REAL NOT NULL,unit_cost REAL NOT NULL,source TEXT NOT NULL,source_id INTEGER NOT NULL,created_at TEXT NOT NULL,value_delta REAL NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE cash_entries(id INTEGER PRIMARY KEY AUTOINCREMENT,type TEXT NOT NULL,amount REAL NOT NULL,note TEXT NOT NULL,source TEXT NOT NULL DEFAULT 'MANUAL',source_id INTEGER NOT NULL DEFAULT 0,created_at TEXT NOT NULL,party_id INTEGER,party_type TEXT)")
        db.execSQL("CREATE TABLE journal_entries(id INTEGER PRIMARY KEY AUTOINCREMENT,source TEXT NOT NULL,source_id INTEGER NOT NULL,account TEXT NOT NULL,debit REAL NOT NULL DEFAULT 0,credit REAL NOT NULL DEFAULT 0,created_at TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS journal_vouchers(id INTEGER PRIMARY KEY AUTOINCREMENT,number TEXT NOT NULL UNIQUE,description TEXT NOT NULL,reference TEXT NOT NULL DEFAULT '',created_at TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS expenses(id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT NOT NULL,category TEXT NOT NULL DEFAULT 'مصروفات عامة',amount REAL NOT NULL,party_name TEXT NOT NULL DEFAULT '',from_cash INTEGER NOT NULL DEFAULT 1,note TEXT NOT NULL DEFAULT '',created_at TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS currencies(code TEXT PRIMARY KEY,name TEXT NOT NULL,rate_to_yer REAL NOT NULL DEFAULT 1,active INTEGER NOT NULL DEFAULT 1)")
        db.execSQL("INSERT OR IGNORE INTO currencies(code,name,rate_to_yer) VALUES('YER','ريال يمني',1),('SAR','ريال سعودي',140),('USD','دولار أمريكي',530)")
        db.execSQL("CREATE TABLE IF NOT EXISTS cash_accounts(currency_code TEXT PRIMARY KEY,balance REAL NOT NULL DEFAULT 0)")
        db.execSQL("INSERT OR IGNORE INTO cash_accounts(currency_code,balance) VALUES('YER',0),('SAR',0),('USD',0)")
        db.execSQL("CREATE TABLE IF NOT EXISTS party_balances(party_id INTEGER NOT NULL,currency_code TEXT NOT NULL,balance REAL NOT NULL DEFAULT 0,PRIMARY KEY(party_id,currency_code),FOREIGN KEY(party_id) REFERENCES parties(id) ON DELETE CASCADE)")
        db.execSQL("INSERT OR IGNORE INTO party_balances(party_id,currency_code,balance) SELECT id,'YER',balance FROM parties")
        db.execSQL("ALTER TABLE invoices ADD COLUMN currency_code TEXT NOT NULL DEFAULT 'YER'")
        db.execSQL("ALTER TABLE invoices ADD COLUMN exchange_rate REAL NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE cash_entries ADD COLUMN currency_code TEXT NOT NULL DEFAULT 'YER'")
        db.execSQL("ALTER TABLE cash_entries ADD COLUMN exchange_rate REAL NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE journal_entries ADD COLUMN currency_code TEXT NOT NULL DEFAULT 'YER'")
        db.execSQL("ALTER TABLE journal_entries ADD COLUMN exchange_rate REAL NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE expenses ADD COLUMN currency_code TEXT NOT NULL DEFAULT 'YER'")
        db.execSQL("ALTER TABLE expenses ADD COLUMN exchange_rate REAL NOT NULL DEFAULT 1")
        db.execSQL("UPDATE cash_accounts SET balance=(SELECT COALESCE(SUM(CASE WHEN type='IN' THEN amount ELSE -amount END),0) FROM cash_entries WHERE currency_code='YER') WHERE currency_code='YER'")
        db.execSQL("CREATE TABLE IF NOT EXISTS annual_closings(fiscal_year INTEGER PRIMARY KEY,period_start TEXT NOT NULL,period_end TEXT NOT NULL,closed_at TEXT NOT NULL,sales REAL NOT NULL,purchases REAL NOT NULL,cost_of_sales REAL NOT NULL,expenses REAL NOT NULL,net_profit REAL NOT NULL,cash_balance REAL NOT NULL,stock_value REAL NOT NULL,customer_debt REAL NOT NULL,supplier_debt REAL NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS annual_opening_balances(id INTEGER PRIMARY KEY AUTOINCREMENT,fiscal_year INTEGER NOT NULL,account_type TEXT NOT NULL,account_id INTEGER,currency_code TEXT NOT NULL,quantity REAL NOT NULL DEFAULT 0,amount REAL NOT NULL,base_amount REAL NOT NULL,created_at TEXT NOT NULL,UNIQUE(fiscal_year,account_type,account_id,currency_code))")
        db.execSQL("CREATE INDEX idx_annual_opening_year ON annual_opening_balances(fiscal_year,account_type)")
        db.execSQL("CREATE INDEX idx_invoice_date ON invoices(created_at)")
        db.execSQL("CREATE INDEX idx_invoice_items_invoice ON invoice_items(invoice_id)")
        db.execSQL("CREATE INDEX idx_stock_product ON stock_movements(product_id)")
        db.execSQL("CREATE INDEX idx_journal_source ON journal_entries(source,source_id)")
        db.execSQL("CREATE INDEX idx_cash_party_date ON cash_entries(party_id,created_at)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_cash_date ON cash_entries(created_at)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_expenses_date ON expenses(created_at)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_product_units_pid ON product_units(product_id)")
        installSyncInfrastructure(db)
        installSyncPayloadInfrastructure(db)
        installSyncRuntimeInfrastructure(db)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    private fun addColumnIfMissing(db: SQLiteDatabase, table: String, column: String, definition: String) {
        val columns = db.rawQuery("PRAGMA table_info(`$table`)", null).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
            }
        }
        if (column !in columns) db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definition")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            addColumnIfMissing(db, "cash_entries", "party_id", "INTEGER")
            addColumnIfMissing(db, "cash_entries", "party_type", "TEXT")
            db.execSQL("""
                UPDATE cash_entries
                SET party_id = (SELECT i.party_id FROM invoices i WHERE i.id = cash_entries.source_id),
                    party_type = (SELECT p.type FROM invoices i JOIN parties p ON p.id = i.party_id WHERE i.id = cash_entries.source_id)
                WHERE source IN ('SALE','PURCHASE')
                  AND EXISTS (SELECT 1 FROM invoices i WHERE i.id = cash_entries.source_id AND i.party_id IS NOT NULL)
            """.trimIndent())
            db.execSQL("""
                UPDATE cash_entries
                SET party_id = source_id,
                    party_type = (SELECT type FROM parties WHERE id = cash_entries.source_id)
                WHERE source = 'SETTLEMENT'
                  AND EXISTS (SELECT 1 FROM parties WHERE id = cash_entries.source_id)
            """.trimIndent())
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_cash_party_date ON cash_entries(party_id,created_at)")
        }
        if (oldVersion < 3) {
            db.execSQL("CREATE TABLE IF NOT EXISTS invoice_items(id INTEGER PRIMARY KEY AUTOINCREMENT,invoice_id INTEGER NOT NULL,product_id INTEGER NOT NULL,qty REAL NOT NULL,unit_price REAL NOT NULL,total REAL NOT NULL,cost_total REAL NOT NULL,FOREIGN KEY(invoice_id) REFERENCES invoices(id),FOREIGN KEY(product_id) REFERENCES products(id))")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_invoice_items_invoice ON invoice_items(invoice_id)")
            db.execSQL("""
                INSERT INTO invoice_items(invoice_id,product_id,qty,unit_price,total,cost_total)
                SELECT id,product_id,qty,unit_price,total,cost_total
                FROM invoices
                WHERE NOT EXISTS (SELECT 1 FROM invoice_items ii WHERE ii.invoice_id = invoices.id)
            """.trimIndent())
        }
        if (oldVersion < 4) {
            db.execSQL("CREATE TABLE IF NOT EXISTS expenses(id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT NOT NULL,category TEXT NOT NULL DEFAULT 'مصروفات عامة',amount REAL NOT NULL,party_name TEXT NOT NULL DEFAULT '',from_cash INTEGER NOT NULL DEFAULT 1,note TEXT NOT NULL DEFAULT '',created_at TEXT NOT NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_expenses_date ON expenses(created_at)")
        }
        if (oldVersion < 5) {
            addColumnIfMissing(db, "products", "category", "TEXT NOT NULL DEFAULT 'عام'")
            addColumnIfMissing(db, "invoice_items", "unit_name", "TEXT NOT NULL DEFAULT ''")
            db.execSQL("CREATE TABLE IF NOT EXISTS product_units(id INTEGER PRIMARY KEY AUTOINCREMENT,product_id INTEGER NOT NULL,unit_name TEXT NOT NULL,factor REAL NOT NULL DEFAULT 1,price REAL NOT NULL DEFAULT 0,barcode TEXT NOT NULL DEFAULT '',FOREIGN KEY(product_id) REFERENCES products(id))")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_product_units_pid ON product_units(product_id)")
        }
        if (oldVersion < 6) {
            db.execSQL("CREATE TABLE IF NOT EXISTS currencies(code TEXT PRIMARY KEY,name TEXT NOT NULL,rate_to_yer REAL NOT NULL DEFAULT 1,active INTEGER NOT NULL DEFAULT 1)")
            db.execSQL("INSERT OR IGNORE INTO currencies(code,name,rate_to_yer) VALUES('YER','ريال يمني',1),('SAR','ريال سعودي',140),('USD','دولار أمريكي',530)")
            db.execSQL("CREATE TABLE IF NOT EXISTS cash_accounts(currency_code TEXT PRIMARY KEY,balance REAL NOT NULL DEFAULT 0)")
            db.execSQL("INSERT OR IGNORE INTO cash_accounts(currency_code,balance) VALUES('YER',0),('SAR',0),('USD',0)")
            db.execSQL("CREATE TABLE IF NOT EXISTS party_balances(party_id INTEGER NOT NULL,currency_code TEXT NOT NULL,balance REAL NOT NULL DEFAULT 0,PRIMARY KEY(party_id,currency_code),FOREIGN KEY(party_id) REFERENCES parties(id) ON DELETE CASCADE)")
            db.execSQL("INSERT OR IGNORE INTO party_balances(party_id,currency_code,balance) SELECT id,'YER',balance FROM parties")
            listOf(
                Triple("invoices", "currency_code", "TEXT NOT NULL DEFAULT 'YER'"),
                Triple("invoices", "exchange_rate", "REAL NOT NULL DEFAULT 1"),
                Triple("cash_entries", "currency_code", "TEXT NOT NULL DEFAULT 'YER'"),
                Triple("cash_entries", "exchange_rate", "REAL NOT NULL DEFAULT 1"),
                Triple("journal_entries", "currency_code", "TEXT NOT NULL DEFAULT 'YER'"),
                Triple("journal_entries", "exchange_rate", "REAL NOT NULL DEFAULT 1"),
                Triple("expenses", "currency_code", "TEXT NOT NULL DEFAULT 'YER'"),
                Triple("expenses", "exchange_rate", "REAL NOT NULL DEFAULT 1")
            ).forEach { (table, column, definition) ->
                addColumnIfMissing(db, table, column, definition)
            }
            db.execSQL("UPDATE cash_accounts SET balance=(SELECT COALESCE(SUM(CASE WHEN type='IN' THEN amount ELSE -amount END),0) FROM cash_entries WHERE currency_code='YER') WHERE currency_code='YER'")
        }
        if (oldVersion < 7) {
            db.execSQL("CREATE TABLE IF NOT EXISTS annual_closings(fiscal_year INTEGER PRIMARY KEY,period_start TEXT NOT NULL,period_end TEXT NOT NULL,closed_at TEXT NOT NULL,sales REAL NOT NULL,purchases REAL NOT NULL,cost_of_sales REAL NOT NULL,expenses REAL NOT NULL,net_profit REAL NOT NULL,cash_balance REAL NOT NULL,stock_value REAL NOT NULL,customer_debt REAL NOT NULL,supplier_debt REAL NOT NULL)")
        }
        if (oldVersion < 8) {
            db.execSQL("CREATE TABLE IF NOT EXISTS annual_opening_balances(id INTEGER PRIMARY KEY AUTOINCREMENT,fiscal_year INTEGER NOT NULL,account_type TEXT NOT NULL,account_id INTEGER,currency_code TEXT NOT NULL,quantity REAL NOT NULL DEFAULT 0,amount REAL NOT NULL,base_amount REAL NOT NULL,created_at TEXT NOT NULL,UNIQUE(fiscal_year,account_type,account_id,currency_code))")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_annual_opening_year ON annual_opening_balances(fiscal_year,account_type)")
        }
        if (oldVersion < 9) {
            db.execSQL("CREATE TABLE IF NOT EXISTS journal_vouchers(id INTEGER PRIMARY KEY AUTOINCREMENT,number TEXT NOT NULL UNIQUE,description TEXT NOT NULL,reference TEXT NOT NULL DEFAULT '',created_at TEXT NOT NULL)")
        }
        if (oldVersion < 10) {
            installSyncInfrastructure(db)
        }
        if (oldVersion < 11) {
            installSyncPayloadInfrastructure(db)
        }
        if (oldVersion < 12) installSyncRuntimeInfrastructure(db)
        if (oldVersion < 13) {
            installSyncPayloadInfrastructure(db)
            installSyncRuntimeInfrastructure(db)
        }
        if (oldVersion < 14) {
            // Recreate payload triggers with the real accounting types and repair queued snapshots
            // created by earlier versions where RECEIVABLE/PAYABLE account UUIDs were omitted.
            installSyncPayloadInfrastructure(db)
            repairOpeningBalanceSyncRefs(db)
        }
        if (oldVersion < 15) {
            // Explicitly distinguish a local placeholder identity from a confirmed cloud link.
            val organizationColumns = mutableSetOf<String>()
            db.rawQuery("PRAGMA table_info(organization_profile)", null).use { c ->
                while (c.moveToNext()) organizationColumns += c.getString(c.getColumnIndexOrThrow("name"))
            }
            if ("cloud_linked" !in organizationColumns) {
                db.execSQL("ALTER TABLE organization_profile ADD COLUMN cloud_linked INTEGER NOT NULL DEFAULT 0")
            }
            // A store name alone is not evidence of a cloud link.
            db.execSQL("""UPDATE organization_profile SET cloud_linked=1
                WHERE id=1 AND (EXISTS(SELECT 1 FROM sync_outbox WHERE status='SENT')
                    OR EXISTS(SELECT 1 FROM sync_entity_versions)
                    OR EXISTS(SELECT 1 FROM sync_inbox)
                    OR EXISTS(SELECT 1 FROM sync_runtime WHERE pull_cursor>0 OR last_sync_at<>''))""")
        }
        if (oldVersion < 16) {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_cash_date ON cash_entries(created_at)")
            addColumnIfMissing(db, "invoice_items", "unit_factor", "REAL NOT NULL DEFAULT 1")
            addColumnIfMissing(db, "invoice_items", "base_qty", "REAL NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "stock_movements", "value_delta", "REAL NOT NULL DEFAULT 0")
            db.execSQL("UPDATE sync_apply_state SET applying=1 WHERE id=1")
            db.execSQL("UPDATE stock_movements SET value_delta=qty_change*unit_cost WHERE value_delta=0")
            // Best-effort legacy backfill: preserve the factor currently known for each named unit.
            // Rows with no matching unit retain factor=1 and are explicitly not guessed further.
            db.execSQL("""UPDATE invoice_items
                SET unit_factor=COALESCE((SELECT pu.factor FROM product_units pu
                    WHERE pu.product_id=invoice_items.product_id
                      AND lower(trim(pu.unit_name))=lower(trim(invoice_items.unit_name))
                    ORDER BY pu.id LIMIT 1),1.0),
                    base_qty=qty*COALESCE((SELECT pu.factor FROM product_units pu
                    WHERE pu.product_id=invoice_items.product_id
                      AND lower(trim(pu.unit_name))=lower(trim(invoice_items.unit_name))
                    ORDER BY pu.id LIMIT 1),1.0)
                WHERE base_qty=0""")
            installSyncPayloadInfrastructure(db)
            db.execSQL("UPDATE sync_apply_state SET applying=0 WHERE id=1")
        }
    }

    private fun repairOpeningBalanceSyncRefs(db: SQLiteDatabase) {
        db.execSQL("""
            UPDATE sync_outbox
            SET payload=json_set(payload, '$._sync_refs', json_object(
                'account_id', CASE
                    WHEN json_extract(payload, '$.account_id') IS NULL THEN NULL
                    WHEN json_extract(payload, '$.account_type')='INVENTORY' THEN (
                        SELECT sync_uuid FROM products
                        WHERE id=CAST(json_extract(sync_outbox.payload, '$.account_id') AS INTEGER)
                    )
                    WHEN json_extract(payload, '$.account_type') IN ('RECEIVABLE','PAYABLE','CUSTOMER','SUPPLIER') THEN (
                        SELECT sync_uuid FROM parties
                        WHERE id=CAST(json_extract(sync_outbox.payload, '$.account_id') AS INTEGER)
                    )
                    ELSE NULL
                END
            ))
            WHERE entity_table='annual_opening_balances'
              AND operation<>'DELETE'
              AND status IN ('PENDING','FAILED')
        """.trimIndent())
    }

    /**
     * Local-first synchronization foundation. This migration is additive: existing rows and
     * financial balances are preserved. Network delivery is deliberately handled by a later
     * authenticated sync client; this table is a durable transactional outbox, not a server.
     */
    private fun installSyncInfrastructure(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS organization_profile(id INTEGER PRIMARY KEY CHECK(id=1), organization_uuid TEXT NOT NULL UNIQUE, name TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL, cloud_linked INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_installation(id INTEGER PRIMARY KEY CHECK(id=1), device_uuid TEXT NOT NULL UNIQUE, created_at TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_outbox(id INTEGER PRIMARY KEY AUTOINCREMENT, event_uuid TEXT NOT NULL UNIQUE, entity_table TEXT NOT NULL, entity_uuid TEXT NOT NULL, operation TEXT NOT NULL CHECK(operation IN ('INSERT','UPDATE','DELETE')), created_at TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','SENT','FAILED')), attempts INTEGER NOT NULL DEFAULT 0, last_error TEXT NOT NULL DEFAULT '')")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sync_outbox_pending ON sync_outbox(status,id)")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_conflicts(id INTEGER PRIMARY KEY AUTOINCREMENT, entity_table TEXT NOT NULL, entity_uuid TEXT NOT NULL, local_payload TEXT NOT NULL DEFAULT '', remote_payload TEXT NOT NULL DEFAULT '', detected_at TEXT NOT NULL, resolution TEXT NOT NULL DEFAULT 'OPEN')")

        val tables = listOf(
            "products" to "id", "product_units" to "id", "parties" to "id",
            "invoices" to "id", "invoice_items" to "id", "stock_movements" to "id",
            "cash_entries" to "id", "journal_entries" to "id", "journal_vouchers" to "id",
            "expenses" to "id", "currencies" to "code", "cash_accounts" to "currency_code",
            "party_balances" to "party_id || ':' || currency_code",
            "annual_closings" to "fiscal_year", "annual_opening_balances" to "id"
        )
        val uuidExpr = "lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) || '-4' || substr(lower(hex(randomblob(2))),2) || '-' || substr('89ab',(random() & 3) + 1,1) || substr(lower(hex(randomblob(2))),2) || '-' || lower(hex(randomblob(6)))"
        tables.forEach { (table, keyExpression) ->
            val columns = mutableSetOf<String>()
            db.rawQuery("PRAGMA table_info(`$table`)", null).use { c ->
                val nameIndex = c.getColumnIndex("name")
                while (c.moveToNext()) columns += c.getString(nameIndex)
            }
            if ("sync_uuid" !in columns) db.execSQL("ALTER TABLE `$table` ADD COLUMN sync_uuid TEXT")
            db.execSQL("UPDATE `$table` SET sync_uuid=$uuidExpr WHERE sync_uuid IS NULL OR sync_uuid=''")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_${table}_sync_uuid ON `$table`(sync_uuid)")

            listOf("INSERT", "UPDATE", "DELETE").forEach { operation ->
                val trigger = "trg_sync_${table}_${operation.lowercase(Locale.US)}"
                val newKeyExpression = if (table == "party_balances") "NEW.party_id || ':' || NEW.currency_code" else "NEW.$keyExpression"
                val oldKeyExpression = if (table == "party_balances") "OLD.party_id || ':' || OLD.currency_code" else "OLD.$keyExpression"
                db.execSQL("DROP TRIGGER IF EXISTS `$trigger`")
                val triggerSql = when (operation) {
                    "INSERT" -> """
                        CREATE TRIGGER `$trigger` AFTER INSERT ON `$table`
                        BEGIN
                          UPDATE `$table` SET sync_uuid=$uuidExpr
                          WHERE rowid=NEW.rowid AND (sync_uuid IS NULL OR sync_uuid='');
                          INSERT INTO sync_outbox(event_uuid,entity_table,entity_uuid,operation,created_at)
                          VALUES($uuidExpr,'$table',COALESCE((SELECT sync_uuid FROM `$table` WHERE rowid=NEW.rowid),CAST($newKeyExpression AS TEXT)),'INSERT',datetime('now'));
                        END
                    """.trimIndent()
                    "UPDATE" -> """
                        CREATE TRIGGER `$trigger` AFTER UPDATE ON `$table`
                        WHEN NEW.sync_uuid IS OLD.sync_uuid
                        BEGIN
                          INSERT INTO sync_outbox(event_uuid,entity_table,entity_uuid,operation,created_at)
                          VALUES($uuidExpr,'$table',COALESCE(NEW.sync_uuid,CAST($newKeyExpression AS TEXT)),'UPDATE',datetime('now'));
                        END
                    """.trimIndent()
                    else -> """
                        CREATE TRIGGER `$trigger` AFTER DELETE ON `$table`
                        BEGIN
                          INSERT INTO sync_outbox(event_uuid,entity_table,entity_uuid,operation,created_at)
                          VALUES($uuidExpr,'$table',COALESCE(OLD.sync_uuid,CAST($oldKeyExpression AS TEXT)),'DELETE',datetime('now'));
                        END
                    """.trimIndent()
                }
                db.execSQL(triggerSql)
            }
        }
        val stamp = now()
        db.execSQL("INSERT OR IGNORE INTO organization_profile(id,organization_uuid,name,created_at) VALUES(1,?,?,?)", arrayOf(UUID.randomUUID().toString(), "", stamp))
        db.execSQL("INSERT OR IGNORE INTO sync_installation(id,device_uuid,created_at) VALUES(1,?,?)", arrayOf(UUID.randomUUID().toString(), stamp))
    }

    /**
     * Adds immutable JSON snapshots to the local outbox. Existing rows are preserved.
     * These snapshots are transport envelopes; the cloud layer still validates membership,
     * permissions and optimistic versions before accepting them.
     */
    private fun installSyncPayloadInfrastructure(db: SQLiteDatabase) {
        val additions = listOf(
            "payload TEXT NOT NULL DEFAULT '{}'",
            "organization_uuid TEXT NOT NULL DEFAULT ''",
            "device_uuid TEXT NOT NULL DEFAULT ''",
            "actor_user_id TEXT NOT NULL DEFAULT ''"
        )
        val existing = mutableSetOf<String>()
        db.rawQuery("PRAGMA table_info(sync_outbox)", null).use { c ->
            while (c.moveToNext()) existing += c.getString(c.getColumnIndexOrThrow("name"))
        }
        additions.forEach { definition ->
            val column = definition.substringBefore(' ')
            if (column !in existing) db.execSQL("ALTER TABLE sync_outbox ADD COLUMN $definition")
        }

        val tables = listOf(
            "products" to "id", "product_units" to "id", "parties" to "id",
            "invoices" to "id", "invoice_items" to "id", "stock_movements" to "id",
            "cash_entries" to "id", "journal_entries" to "id", "journal_vouchers" to "id",
            "expenses" to "id", "currencies" to "code", "cash_accounts" to "currency_code",
            "party_balances" to "party_id || ':' || currency_code",
            "annual_closings" to "fiscal_year", "annual_opening_balances" to "id"
        )
        val uuidExpr = "lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) || '-4' || substr(lower(hex(randomblob(2))),2) || '-' || substr('89ab',(random() & 3) + 1,1) || substr(lower(hex(randomblob(2))),2) || '-' || lower(hex(randomblob(6)))"
        tables.forEach { (table, keyExpression) ->
            val columns = mutableListOf<String>()
            db.rawQuery("PRAGMA table_info(`$table`)", null).use { c ->
                val ix = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) columns += c.getString(ix)
            }
            val jsonCurrent = columns.flatMap { listOf("'${it.replace("'", "''")}'", "`$it`") }.joinToString(",")
            val jsonNew = columns.flatMap { listOf("'${it.replace("'", "''")}'", "NEW.`$it`") }.joinToString(",")
            val jsonOld = columns.flatMap { listOf("'${it.replace("'", "''")}'", "OLD.`$it`") }.joinToString(",")
            fun refs(alias: String): String {
                val mappings = when (table) {
                    "product_units" -> listOf("product_id" to "products")
                    "invoices" -> listOf("party_id" to "parties", "product_id" to "products")
                    "invoice_items" -> listOf("invoice_id" to "invoices", "product_id" to "products")
                    "stock_movements" -> listOf("product_id" to "products")
                    "cash_entries" -> listOf("party_id" to "parties")
                    "party_balances" -> listOf("party_id" to "parties")
                    else -> emptyList()
                }
                val result = mappings.flatMap { (column, parent) ->
                    listOf("'$column'", "(SELECT sync_uuid FROM `$parent` WHERE id=$alias.`$column`)")
                }.toMutableList()
                if (table == "annual_opening_balances") {
                    result += "'account_id'"
                    result += "CASE WHEN $alias.account_id IS NULL THEN NULL WHEN $alias.account_type='INVENTORY' THEN (SELECT sync_uuid FROM products WHERE id=$alias.account_id) WHEN $alias.account_type IN ('RECEIVABLE','PAYABLE','CUSTOMER','SUPPLIER') THEN (SELECT sync_uuid FROM parties WHERE id=$alias.account_id) ELSE NULL END"
                }
                if (table in setOf("stock_movements", "cash_entries", "journal_entries")) {
                    val sourceUuid = when (table) {
                        "stock_movements" -> "CASE WHEN $alias.source IN ('SALE','PURCHASE') THEN (SELECT sync_uuid FROM invoices WHERE id=$alias.source_id) WHEN $alias.source IN ('OPENING','ADJUSTMENT','REVALUATION') THEN (SELECT sync_uuid FROM products WHERE id=$alias.source_id) END"
                        "cash_entries" -> "CASE WHEN $alias.source IN ('SALE','PURCHASE') THEN (SELECT sync_uuid FROM invoices WHERE id=$alias.source_id) WHEN $alias.source='SETTLEMENT' THEN (SELECT sync_uuid FROM parties WHERE id=$alias.source_id) WHEN $alias.source='EXPENSE' THEN (SELECT sync_uuid FROM expenses WHERE id=$alias.source_id) END"
                        else -> "CASE WHEN $alias.source IN ('INVOICE_SALE','INVOICE_PURCHASE') THEN (SELECT sync_uuid FROM invoices WHERE id=$alias.source_id) WHEN $alias.source='EXPENSE' THEN (SELECT sync_uuid FROM expenses WHERE id=$alias.source_id) WHEN $alias.source='CASH_MANUAL' THEN (SELECT sync_uuid FROM cash_entries WHERE id=$alias.source_id) WHEN $alias.source='MANUAL_VOUCHER' THEN (SELECT sync_uuid FROM journal_vouchers WHERE id=$alias.source_id) WHEN $alias.source IN ('OPENING_STOCK','PRODUCT_ADJUSTMENT') THEN (SELECT sync_uuid FROM products WHERE id=$alias.source_id) END"
                    }
                    result += "'source_id'"
                    result += "CASE WHEN COALESCE($alias.source_id,0)=0 THEN NULL ELSE $sourceUuid END"
                }
                return result.joinToString(",")
            }
            listOf("INSERT", "UPDATE", "DELETE").forEach { operation ->
                val trigger = "trg_sync_${table}_${operation.lowercase(Locale.US)}"
                val newKeyExpression = if (table == "party_balances") "NEW.party_id || ':' || NEW.currency_code" else "NEW.$keyExpression"
                val oldKeyExpression = if (table == "party_balances") "OLD.party_id || ':' || OLD.currency_code" else "OLD.$keyExpression"
                db.execSQL("DROP TRIGGER IF EXISTS `$trigger`")
                val sql = when (operation) {
                    "INSERT" -> """
                        CREATE TRIGGER `$trigger` AFTER INSERT ON `$table`
                        BEGIN
                          UPDATE `$table` SET sync_uuid=$uuidExpr WHERE rowid=NEW.rowid AND (sync_uuid IS NULL OR sync_uuid='');
                          INSERT INTO sync_outbox(event_uuid,entity_table,entity_uuid,operation,created_at,payload,organization_uuid,device_uuid)
                          SELECT $uuidExpr,'$table',sync_uuid,'INSERT',datetime('now'),json_set(json_object($jsonCurrent),'$._sync_refs',json_object(${refs("t")})),
                            COALESCE((SELECT organization_uuid FROM organization_profile WHERE id=1),''),
                            COALESCE((SELECT device_uuid FROM sync_installation WHERE id=1),'')
                          FROM `$table` t WHERE rowid=NEW.rowid AND COALESCE((SELECT applying FROM sync_apply_state WHERE id=1),0)=0;
                        END
                    """.trimIndent()
                    "UPDATE" -> """
                        CREATE TRIGGER `$trigger` AFTER UPDATE ON `$table`
                        WHEN NEW.sync_uuid IS OLD.sync_uuid AND COALESCE((SELECT applying FROM sync_apply_state WHERE id=1),0)=0
                        BEGIN
                          INSERT INTO sync_outbox(event_uuid,entity_table,entity_uuid,operation,created_at,payload,organization_uuid,device_uuid)
                          VALUES($uuidExpr,'$table',COALESCE(NEW.sync_uuid,CAST($newKeyExpression AS TEXT)),'UPDATE',datetime('now'),json_set(json_object($jsonNew),'$._sync_refs',json_object(${refs("NEW")})),
                            COALESCE((SELECT organization_uuid FROM organization_profile WHERE id=1),''),
                            COALESCE((SELECT device_uuid FROM sync_installation WHERE id=1),''));
                        END
                    """.trimIndent()
                    else -> """
                        CREATE TRIGGER `$trigger` AFTER DELETE ON `$table`
                        WHEN COALESCE((SELECT applying FROM sync_apply_state WHERE id=1),0)=0
                        BEGIN
                          INSERT INTO sync_outbox(event_uuid,entity_table,entity_uuid,operation,created_at,payload,organization_uuid,device_uuid)
                          VALUES($uuidExpr,'$table',COALESCE(OLD.sync_uuid,CAST($oldKeyExpression AS TEXT)),'DELETE',datetime('now'),json_set(json_object($jsonOld),'$._sync_refs',json_object(${refs("OLD")})),
                            COALESCE((SELECT organization_uuid FROM organization_profile WHERE id=1),''),
                            COALESCE((SELECT device_uuid FROM sync_installation WHERE id=1),''));
                        END
                    """.trimIndent()
                }
                db.execSQL(sql)
            }
        }
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sync_outbox_org_device ON sync_outbox(organization_uuid,device_uuid,id)")
    }


    private fun installSyncRuntimeInfrastructure(db: SQLiteDatabase) {
        val cols = mutableSetOf<String>()
        db.rawQuery("PRAGMA table_info(sync_outbox)", null).use { c ->
            while (c.moveToNext()) cols += c.getString(c.getColumnIndexOrThrow("name"))
        }
        if ("base_version" !in cols) db.execSQL("ALTER TABLE sync_outbox ADD COLUMN base_version INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_entity_versions(entity_table TEXT NOT NULL,entity_uuid TEXT NOT NULL,version INTEGER NOT NULL DEFAULT 0,PRIMARY KEY(entity_table,entity_uuid))")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_apply_state(id INTEGER PRIMARY KEY CHECK(id=1),applying INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("INSERT OR IGNORE INTO sync_apply_state(id,applying) VALUES(1,0)")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_inbox(remote_id INTEGER PRIMARY KEY,event_uuid TEXT NOT NULL UNIQUE,payload TEXT NOT NULL,received_at TEXT NOT NULL,applied INTEGER NOT NULL DEFAULT 0,apply_error TEXT NOT NULL DEFAULT '')")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_runtime(id INTEGER PRIMARY KEY CHECK(id=1),pull_cursor INTEGER NOT NULL DEFAULT 0,last_sync_at TEXT NOT NULL DEFAULT '',last_error TEXT NOT NULL DEFAULT '')")
        db.execSQL("INSERT OR IGNORE INTO sync_runtime(id,pull_cursor) VALUES(1,0)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sync_inbox_pending ON sync_inbox(applied,remote_id)")
    }

    fun syncRuntimeSummary(): String {
        val d = readableDatabase
        fun count(sql: String) = d.rawQuery(sql, null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val pending = count("SELECT COUNT(*) FROM sync_outbox WHERE status IN ('PENDING','FAILED')")
        val permissionDenied = count("SELECT COUNT(*) FROM sync_outbox WHERE status='FAILED' AND last_error IN ('ENTITY_PERMISSION_DENIED','CASH_ENTRY_REFERENCE_INVALID')")
        val received = count("SELECT COUNT(*) FROM sync_inbox WHERE applied=0")
        val blocked = count("SELECT COUNT(*) FROM sync_inbox WHERE applied=0 AND apply_error<>''")
        val conflicts = count("SELECT COUNT(*) FROM sync_conflicts WHERE resolution='OPEN'")
        val blockedReason = d.rawQuery("SELECT apply_error FROM sync_inbox WHERE applied=0 AND apply_error<>'' ORDER BY remote_id LIMIT 1", null).use { if (it.moveToFirst()) it.getString(0) else "" }
        val accountMismatch = d.rawQuery("SELECT last_error FROM sync_runtime WHERE id=1", null).use {
            if (it.moveToFirst()) it.getString(0) in setOf("LOCAL_CLOUD_ORGANIZATION_MISMATCH", "ACTIVE_MEMBERSHIP_REQUIRED") else false
        }
        val cursor = d.rawQuery("SELECT pull_cursor FROM sync_runtime WHERE id=1", null).use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val reason = if (blockedReason.isBlank()) "" else " — سبب التوقف: $blockedReason"
        val accountReason = if (accountMismatch) " — أوقف الرفع: تحقق من تطابق الحساب والمنشأة المرتبطة" else ""
        return "بانتظار الرفع: $pending (منها $permissionDenied مرفوضة بصلاحيات أو مراجع الحساب) — أحداث مستلمة: $received (منها $blocked متوقفة بسبب علاقة أو تعارض)$reason$accountReason — تعارضات تحتاج مراجعة: $conflicts — مؤشر السحابة: $cursor"
    }

    fun seedInitialSyncOutbox() {
        val db = writableDatabase
        val eventUuidExpr = "lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) || '-4' || substr(lower(hex(randomblob(2))),2) || '-' || substr('89ab',(random() & 3) + 1,1) || substr(lower(hex(randomblob(2))),2) || '-' || lower(hex(randomblob(6)))"
        db.beginTransaction()
        try {
            val tables = listOf("products","product_units","parties","invoices","invoice_items","stock_movements","cash_entries","journal_entries","journal_vouchers","expenses","currencies","cash_accounts","party_balances","annual_closings","annual_opening_balances")
            for (table in tables) {
                val columns = mutableListOf<String>()
                db.rawQuery("PRAGMA table_info(`$table`)", null).use { c -> while (c.moveToNext()) columns += c.getString(c.getColumnIndexOrThrow("name")) }
                if (columns.isEmpty() || "sync_uuid" !in columns) continue
                val json = columns.flatMap { listOf("'${it.replace("'", "''")}'", "`$it`") }.joinToString(",")
                val refs = when (table) {
                    "product_units" -> "'product_id',(SELECT sync_uuid FROM products WHERE id=t.product_id)"
                    "invoices" -> "'party_id',(SELECT sync_uuid FROM parties WHERE id=t.party_id),'product_id',(SELECT sync_uuid FROM products WHERE id=t.product_id)"
                    "invoice_items" -> "'invoice_id',(SELECT sync_uuid FROM invoices WHERE id=t.invoice_id),'product_id',(SELECT sync_uuid FROM products WHERE id=t.product_id)"
                    "stock_movements" -> "'product_id',(SELECT sync_uuid FROM products WHERE id=t.product_id),'source_id',CASE WHEN t.source_id=0 THEN NULL WHEN t.source IN ('SALE','PURCHASE') THEN (SELECT sync_uuid FROM invoices WHERE id=t.source_id) WHEN t.source IN ('OPENING','ADJUSTMENT') THEN (SELECT sync_uuid FROM products WHERE id=t.source_id) END"
                    "cash_entries" -> "'party_id',(SELECT sync_uuid FROM parties WHERE id=t.party_id),'source_id',CASE WHEN t.source_id=0 THEN NULL WHEN t.source IN ('SALE','PURCHASE') THEN (SELECT sync_uuid FROM invoices WHERE id=t.source_id) WHEN t.source='SETTLEMENT' THEN (SELECT sync_uuid FROM parties WHERE id=t.source_id) WHEN t.source='EXPENSE' THEN (SELECT sync_uuid FROM expenses WHERE id=t.source_id) END"
                    "journal_entries" -> "'source_id',CASE WHEN t.source_id=0 THEN NULL WHEN t.source IN ('INVOICE_SALE','INVOICE_PURCHASE') THEN (SELECT sync_uuid FROM invoices WHERE id=t.source_id) WHEN t.source='EXPENSE' THEN (SELECT sync_uuid FROM expenses WHERE id=t.source_id) WHEN t.source='CASH_MANUAL' THEN (SELECT sync_uuid FROM cash_entries WHERE id=t.source_id) WHEN t.source='MANUAL_VOUCHER' THEN (SELECT sync_uuid FROM journal_vouchers WHERE id=t.source_id) WHEN t.source IN ('OPENING_STOCK','PRODUCT_ADJUSTMENT') THEN (SELECT sync_uuid FROM products WHERE id=t.source_id) END"
                    "party_balances" -> "'party_id',(SELECT sync_uuid FROM parties WHERE id=t.party_id)"
                    "annual_opening_balances" -> "'account_id',CASE WHEN t.account_id IS NULL THEN NULL WHEN t.account_type='INVENTORY' THEN (SELECT sync_uuid FROM products WHERE id=t.account_id) WHEN t.account_type IN ('RECEIVABLE','PAYABLE','CUSTOMER','SUPPLIER') THEN (SELECT sync_uuid FROM parties WHERE id=t.account_id) ELSE NULL END"
                    else -> ""
                }
                val payload = "json_set(json_object($json),'\$._sync_refs',json_object($refs))"
                val legacyRefs = when (table) {
                    "product_units" -> "'product_id',(SELECT sync_uuid FROM products WHERE id=CAST(json_extract(sync_outbox.payload,'\$.product_id') AS INTEGER))"
                    "invoices" -> "'party_id',(SELECT sync_uuid FROM parties WHERE id=CAST(json_extract(sync_outbox.payload,'\$.party_id') AS INTEGER)),'product_id',(SELECT sync_uuid FROM products WHERE id=CAST(json_extract(sync_outbox.payload,'\$.product_id') AS INTEGER))"
                    "invoice_items" -> "'invoice_id',(SELECT sync_uuid FROM invoices WHERE id=CAST(json_extract(sync_outbox.payload,'\$.invoice_id') AS INTEGER)),'product_id',(SELECT sync_uuid FROM products WHERE id=CAST(json_extract(sync_outbox.payload,'\$.product_id') AS INTEGER))"
                    "stock_movements" -> "'product_id',(SELECT sync_uuid FROM products WHERE id=CAST(json_extract(sync_outbox.payload,'\$.product_id') AS INTEGER)),'source_id',CASE WHEN json_extract(sync_outbox.payload,'\$.source') IN ('SALE','PURCHASE') THEN (SELECT sync_uuid FROM invoices WHERE id=CAST(json_extract(sync_outbox.payload,'\$.source_id') AS INTEGER)) WHEN json_extract(sync_outbox.payload,'\$.source') IN ('OPENING','ADJUSTMENT') THEN (SELECT sync_uuid FROM products WHERE id=CAST(json_extract(sync_outbox.payload,'\$.source_id') AS INTEGER)) END"
                    "cash_entries" -> "'party_id',(SELECT sync_uuid FROM parties WHERE id=CAST(json_extract(sync_outbox.payload,'\$.party_id') AS INTEGER)),'source_id',CASE WHEN json_extract(sync_outbox.payload,'\$.source') IN ('SALE','PURCHASE') THEN (SELECT sync_uuid FROM invoices WHERE id=CAST(json_extract(sync_outbox.payload,'\$.source_id') AS INTEGER)) WHEN json_extract(sync_outbox.payload,'\$.source')='SETTLEMENT' THEN (SELECT sync_uuid FROM parties WHERE id=CAST(json_extract(sync_outbox.payload,'\$.source_id') AS INTEGER)) WHEN json_extract(sync_outbox.payload,'\$.source')='EXPENSE' THEN (SELECT sync_uuid FROM expenses WHERE id=CAST(json_extract(sync_outbox.payload,'\$.source_id') AS INTEGER)) END"
                    "journal_entries" -> "'source_id',CASE WHEN json_extract(sync_outbox.payload,'\$.source') IN ('INVOICE_SALE','INVOICE_PURCHASE') THEN (SELECT sync_uuid FROM invoices WHERE id=CAST(json_extract(sync_outbox.payload,'\$.source_id') AS INTEGER)) WHEN json_extract(sync_outbox.payload,'\$.source')='EXPENSE' THEN (SELECT sync_uuid FROM expenses WHERE id=CAST(json_extract(sync_outbox.payload,'\$.source_id') AS INTEGER)) WHEN json_extract(sync_outbox.payload,'\$.source')='CASH_MANUAL' THEN (SELECT sync_uuid FROM cash_entries WHERE id=CAST(json_extract(sync_outbox.payload,'\$.source_id') AS INTEGER)) WHEN json_extract(sync_outbox.payload,'\$.source')='MANUAL_VOUCHER' THEN (SELECT sync_uuid FROM journal_vouchers WHERE id=CAST(json_extract(sync_outbox.payload,'\$.source_id') AS INTEGER)) WHEN json_extract(sync_outbox.payload,'\$.source') IN ('OPENING_STOCK','PRODUCT_ADJUSTMENT') THEN (SELECT sync_uuid FROM products WHERE id=CAST(json_extract(sync_outbox.payload,'\$.source_id') AS INTEGER)) END"
                    "party_balances" -> "'party_id',(SELECT sync_uuid FROM parties WHERE id=CAST(json_extract(sync_outbox.payload,'\$.party_id') AS INTEGER))"
                    "annual_opening_balances" -> "'account_id',CASE WHEN json_extract(sync_outbox.payload,'\$.account_id') IS NULL THEN NULL WHEN json_extract(sync_outbox.payload,'\$.account_type')='INVENTORY' THEN (SELECT sync_uuid FROM products WHERE id=CAST(json_extract(sync_outbox.payload,'\$.account_id') AS INTEGER)) WHEN json_extract(sync_outbox.payload,'\$.account_type') IN ('RECEIVABLE','PAYABLE','CUSTOMER','SUPPLIER') THEN (SELECT sync_uuid FROM parties WHERE id=CAST(json_extract(sync_outbox.payload,'\$.account_id') AS INTEGER)) ELSE NULL END"
                    else -> ""
                }
                if (legacyRefs.isNotBlank()) {
                    db.execSQL("""UPDATE sync_outbox
                        SET payload=json_set(payload,'$._sync_refs',json_object($legacyRefs))
                        WHERE entity_table='$table' AND operation<>'DELETE'
                          AND status IN ('PENDING','FAILED')
                          AND json_type(payload,'$._sync_refs') IS NULL""")
                }
                val snapshotKey = when (table) {
                    "currencies" -> "code"
                    "cash_accounts" -> "currency_code"
                    "party_balances" -> "party_id"
                    "annual_closings" -> "fiscal_year"
                    else -> "id"
                }
                db.execSQL("""INSERT INTO sync_outbox(event_uuid,entity_table,entity_uuid,operation,created_at,payload,organization_uuid,device_uuid,base_version)
                    SELECT $eventUuidExpr,'$table',t.sync_uuid,
                      CASE WHEN COALESCE((SELECT version FROM sync_entity_versions v WHERE v.entity_table='$table' AND v.entity_uuid=t.sync_uuid),0)=0 THEN 'INSERT' ELSE 'UPDATE' END,
                      datetime('now'),$payload,
                      (SELECT organization_uuid FROM organization_profile WHERE id=1),
                      (SELECT device_uuid FROM sync_installation WHERE id=1),
                      COALESCE((SELECT version FROM sync_entity_versions v WHERE v.entity_table='$table' AND v.entity_uuid=t.sync_uuid),0)
                    FROM `$table` t
                    WHERE EXISTS(SELECT 1 FROM sync_outbox o WHERE o.entity_table='$table' AND o.entity_uuid=t.sync_uuid
                      AND o.status IN ('PENDING','FAILED')
                      AND o.id=(SELECT MAX(x.id) FROM sync_outbox x WHERE x.entity_table='$table' AND x.entity_uuid=t.sync_uuid AND x.status IN ('PENDING','FAILED'))
                          AND json_type(o.payload,'$.$snapshotKey') IS NULL)""")
                db.execSQL("""INSERT INTO sync_outbox(event_uuid,entity_table,entity_uuid,operation,created_at,payload,organization_uuid,device_uuid,base_version)
                    SELECT $eventUuidExpr,'$table',sync_uuid,'INSERT',datetime('now'),$payload,
                    (SELECT organization_uuid FROM organization_profile WHERE id=1),(SELECT device_uuid FROM sync_installation WHERE id=1),0
                    FROM `$table` t WHERE NOT EXISTS(SELECT 1 FROM sync_outbox o WHERE o.entity_table='$table' AND o.entity_uuid=t.sync_uuid)""")
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** Number of local changes waiting for a future authenticated sync worker. */
    /** Stores the cloud organization identity used by local outbox triggers. */
    fun setOrganizationProfile(organizationUuid: String, name: String) {
        require(organizationUuid.matches(Regex("^[0-9a-fA-F-]{36}$"))) { "معرّف المنشأة غير صالح" }
        val target = organizationUuid.lowercase(Locale.US)
        val db = writableDatabase
        db.beginTransaction()
        try {
            var previous = ""
            var linked = false
            db.rawQuery("SELECT organization_uuid,cloud_linked FROM organization_profile WHERE id=1", null).use { c ->
                if (c.moveToFirst()) { previous = c.getString(0); linked = c.getInt(1) == 1 }
            }
            require(!linked || previous.equals(target, ignoreCase = true)) {
                "هذه القاعدة مرتبطة سحابياً بمنشأة أخرى؛ لن ننقل أحداثها إلى منشأة مختلفة"
            }
            if (!linked && previous.isNotBlank() && !previous.equals(target, ignoreCase = true)) {
                // Only re-tag unsent events from the local placeholder. Sent history is immutable.
                db.execSQL("UPDATE sync_outbox SET organization_uuid=? WHERE organization_uuid=? AND status IN ('PENDING','FAILED')",
                    arrayOf(target, previous))
            }
            db.execSQL("UPDATE organization_profile SET organization_uuid=?,name=?,cloud_linked=1 WHERE id=1",
                arrayOf(target, name.trim()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    /** Marks a legacy installation linked only after the signed-in account proves the exact same org. */
    fun confirmExistingCloudLink(organizationUuid: String): Boolean {
        val db = writableDatabase
        var matched = false
        db.beginTransaction()
        try {
            db.rawQuery("SELECT organization_uuid FROM organization_profile WHERE id=1", null).use { c ->
                matched = c.moveToFirst() && c.getString(0).equals(organizationUuid, ignoreCase = true)
            }
            if (matched) db.execSQL("UPDATE organization_profile SET cloud_linked=1 WHERE id=1")
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return matched
    }

    fun isCloudLinked(): Boolean = readableDatabase.rawQuery(
        "SELECT cloud_linked FROM organization_profile WHERE id=1", null
    ).use { it.moveToFirst() && it.getInt(0) == 1 }

    /**
     * Existing cloud organizations may only be joined from an empty local ledger.
     * Default currency and zero-balance cash-account rows are infrastructure, not business data.
     */
    fun hasLocalBusinessData(): Boolean {
        val tables = listOf(
            "products", "product_units", "parties", "invoices", "invoice_items",
            "stock_movements", "cash_entries", "journal_entries", "journal_vouchers",
            "expenses", "party_balances", "annual_closings", "annual_opening_balances"
        )
        val db = readableDatabase
        val accountingRowsExist = tables.any { table ->
            db.rawQuery("SELECT 1 FROM `$table` LIMIT 1", null).use { it.moveToFirst() }
        }
        if (accountingRowsExist) return true
        val customCurrency = db.rawQuery("""SELECT 1 FROM currencies
            WHERE code NOT IN ('YER','SAR','USD')
               OR (code='YER' AND (name<>'ريال يمني' OR ABS(rate_to_yer-1)>0.000001 OR active<>1))
               OR (code='SAR' AND (name<>'ريال سعودي' OR ABS(rate_to_yer-140)>0.000001 OR active<>1))
               OR (code='USD' AND (name<>'دولار أمريكي' OR ABS(rate_to_yer-530)>0.000001 OR active<>1))
            LIMIT 1""", null).use { it.moveToFirst() }
        if (customCurrency) return true
        return db.rawQuery("SELECT 1 FROM cash_accounts WHERE ABS(balance)>0.000001 LIMIT 1", null).use { it.moveToFirst() }
    }

    fun pendingSyncCount(): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM sync_outbox WHERE status IN ('PENDING','FAILED')", null
    ).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** Stable device identifier used to distinguish locally-created records across installations. */
    fun deviceUuid(): String = readableDatabase.rawQuery(
        "SELECT device_uuid FROM sync_installation WHERE id=1", null
    ).use { if (it.moveToFirst()) it.getString(0) else "" }

    /** Stable organization identifier; the current product scope intentionally supports one store. */
    fun organizationUuid(): String = readableDatabase.rawQuery(
        "SELECT organization_uuid FROM organization_profile WHERE id=1", null
    ).use { if (it.moveToFirst()) it.getString(0) else "" }

    private fun now() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    private fun values(block: ContentValues.() -> Unit) = ContentValues().apply(block)
    private fun SQLiteDatabase.scalar(sql: String): Double = rawQuery(sql, null).use { if (it.moveToFirst()) it.getDouble(0) else 0.0 }

    private fun adjustCashAccount(db: SQLiteDatabase, currencyCode: String, delta: Double) {
        db.execSQL("INSERT OR IGNORE INTO cash_accounts(currency_code,balance) VALUES(?,0)", arrayOf(currencyCode))
        db.execSQL("UPDATE cash_accounts SET balance=balance+? WHERE currency_code=?", arrayOf(delta, currencyCode))
    }

    private fun adjustPartyCurrencyBalance(db: SQLiteDatabase, partyId: Long, currencyCode: String, delta: Double) {
        db.execSQL("INSERT OR IGNORE INTO party_balances(party_id,currency_code,balance) VALUES(?,?,0)", arrayOf(partyId, currencyCode))
        db.execSQL("UPDATE party_balances SET balance=balance+? WHERE party_id=? AND currency_code=?", arrayOf(delta, partyId, currencyCode))
    }

    fun productUnits(productId: Long): List<ProductUnit> = readableDatabase.rawQuery(
        "SELECT id, product_id, unit_name, factor, price, barcode FROM product_units WHERE product_id=? ORDER BY id ASC",
        arrayOf(productId.toString())
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(ProductUnit(c.getLong(0), c.getLong(1), c.getString(2), c.getDouble(3), c.getDouble(4), c.getString(5)))
            }
        }
    }

    fun allProductUnitsMap(): Map<Long, List<ProductUnit>> = readableDatabase.rawQuery(
        "SELECT id, product_id, unit_name, factor, price, barcode FROM product_units ORDER BY id ASC",
        null
    ).use { c ->
        val map = mutableMapOf<Long, MutableList<ProductUnit>>()
        while (c.moveToNext()) {
            val pu = ProductUnit(c.getLong(0), c.getLong(1), c.getString(2), c.getDouble(3), c.getDouble(4), c.getString(5))
            map.getOrPut(pu.productId) { mutableListOf() }.add(pu)
        }
        map
    }

    fun currencies(includeInactive: Boolean = false): List<CurrencyInfo> = readableDatabase.rawQuery(
        "SELECT code,name,rate_to_yer,active FROM currencies ${if (includeInactive) "" else "WHERE active=1"} ORDER BY CASE code WHEN 'YER' THEN 0 WHEN 'SAR' THEN 1 WHEN 'USD' THEN 2 ELSE 3 END,code",
        null
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(CurrencyInfo(cursor.getString(0), cursor.getString(1), cursor.getDouble(2), cursor.getInt(3) == 1))
        }
    }

    fun addCurrency(code: String, name: String, rateToYer: Double) {
        EmployeeLocalWriteGate.requireWrite("currencies", "INSERT")
        val normalizedCode = code.trim().uppercase(Locale.US)
        require(normalizedCode.matches(Regex("^[A-Z][A-Z0-9]{2,7}$"))) { "رمز العملة يجب أن يكون من 3 إلى 8 أحرف/أرقام لاتينية ويبدأ بحرف" }
        require(name.isNotBlank() && name.trim().length <= 60) { "أدخل اسم عملة صحيحاً (حتى 60 حرفاً)" }
        require(rateToYer.isFinite() && rateToYer > 0.0) { "سعر الصرف يجب أن يكون رقماً موجباً وصحيحاً" }
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertOrThrow("currencies", null, values {
                put("code", normalizedCode)
                put("name", name.trim())
                put("rate_to_yer", rateToYer)
                put("active", 1)
            })
            db.insertOrThrow("cash_accounts", null, values {
                put("currency_code", normalizedCode)
                put("balance", 0.0)
            })
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun setCurrencyActive(code: String, active: Boolean) {
        EmployeeLocalWriteGate.requireWrite("currencies", "UPDATE")
        val normalizedCode = code.trim().uppercase(Locale.US)
        require(normalizedCode.isNotBlank()) { "رمز العملة غير صحيح" }
        require(normalizedCode != "YER" || active) { "لا يمكن تعطيل الريال اليمني لأنه العملة الأساسية للحسابات" }
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (!active) {
                val inUse = listOf(
                    "SELECT 1 FROM invoices WHERE currency_code=? LIMIT 1",
                    "SELECT 1 FROM cash_entries WHERE currency_code=? LIMIT 1",
                    "SELECT 1 FROM journal_entries WHERE currency_code=? LIMIT 1",
                    "SELECT 1 FROM expenses WHERE currency_code=? LIMIT 1",
                    "SELECT 1 FROM party_balances WHERE currency_code=? LIMIT 1",
                    "SELECT 1 FROM annual_opening_balances WHERE currency_code=? LIMIT 1",
                    "SELECT 1 FROM cash_accounts WHERE currency_code=? AND ABS(balance)>0.000001 LIMIT 1"
                ).any { sql -> db.rawQuery(sql, arrayOf(normalizedCode)).use { it.moveToFirst() } }
                require(!inUse) { "لا يمكن إيقاف $normalizedCode لأنها مستخدمة في حركات أو أرصدة محفوظة" }
            }
            val updated = db.update(
                "currencies",
                values { put("active", if (active) 1 else 0) },
                "code=?",
                arrayOf(normalizedCode)
            )
            check(updated == 1) { "العملة غير معرفة: $normalizedCode" }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateCurrencyRate(code: String, rateToYer: Double) {
        EmployeeLocalWriteGate.requireWrite("currencies", "UPDATE")
        val normalizedCode = code.trim().uppercase(Locale.US)
        require(rateToYer.isFinite() && rateToYer > 0.0) { "سعر الصرف يجب أن يكون رقماً موجباً وصحيحاً" }
        val updated = writableDatabase.update("currencies", values { put("rate_to_yer", rateToYer) }, "code=?", arrayOf(normalizedCode))
        check(updated == 1) { "العملة غير معرفة: $normalizedCode" }
    }

    private fun validateCurrency(code: String, exchangeRate: Double) {
        val normalizedCode = code.trim().uppercase(Locale.US)
        require(normalizedCode.isNotBlank() && code == normalizedCode && exchangeRate.isFinite() && exchangeRate > 0.0) { "رمز العملة أو سعر الصرف غير صحيح" }
        val active = readableDatabase.rawQuery("SELECT active FROM currencies WHERE code=?", arrayOf(normalizedCode)).use { cursor ->
            cursor.moveToFirst() && cursor.getInt(0) == 1
        }
        require(active) { "العملة غير موجودة أو غير مفعلة: $normalizedCode" }
    }

    fun currencyRate(code: String): Double = readableDatabase.rawQuery("SELECT rate_to_yer FROM currencies WHERE code=? AND active=1", arrayOf(code.trim().uppercase(Locale.US))).use { c ->
        if (c.moveToFirst()) c.getDouble(0) else error("العملة غير معرفة أو غير مفعلة: $code")
    }

    fun cashBalancesByCurrency(): Map<String, Double> = readableDatabase.rawQuery("SELECT currency_code,balance FROM cash_accounts ORDER BY currency_code", null).use { c ->
        buildMap { while (c.moveToNext()) put(c.getString(0), c.getDouble(1)) }
    }

    fun openingCashCurrencies(): Set<String> = readableDatabase.rawQuery(
        "SELECT reference FROM journal_vouchers WHERE reference LIKE 'OPENING_CASH:%'", null
    ).use { c ->
        buildSet { while (c.moveToNext()) add(c.getString(0).substringAfter(':')) }
    }

    fun products(): List<Product> {
        val unitsMap = allProductUnitsMap()
        return readableDatabase.rawQuery(
            "SELECT id,name,sku,COALESCE(NULLIF(category,''),'عام'),unit,cost,price,qty,min_qty FROM products WHERE active=1 ORDER BY name",
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    add(
                        Product(
                            id = id,
                            name = c.getString(1),
                            sku = c.getString(2),
                            category = c.getString(3),
                            unit = c.getString(4),
                            cost = c.getDouble(5),
                            price = c.getDouble(6),
                            qty = c.getDouble(7),
                            minQty = c.getDouble(8),
                            extraUnits = unitsMap[id].orEmpty()
                        )
                    )
                }
            }
        }
    }

    fun categories(): List<String> {
        val defaults = listOf(
            "الحليبات والألبان",
            "الأجبان",
            "المشروبات والعصائر",
            "البقوليات والحبوب",
            "الزيوت والدهون",
            "المعلبات",
            "المخبوزات والحلويات",
            "المنظفات والورقيات",
            "عام"
        )
        val fromDb = readableDatabase.rawQuery(
            "SELECT DISTINCT COALESCE(NULLIF(category,''),'عام') FROM products WHERE active=1",
            null
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
        return (defaults + fromDb).distinct()
    }

    fun parties(type: String): List<Party> = readableDatabase.rawQuery("SELECT id,name,phone,balance FROM parties WHERE type=? ORDER BY name", arrayOf(type)).use { c ->
        buildList { while (c.moveToNext()) add(Party(c.getLong(0), c.getString(1), c.getString(2), c.getDouble(3))) }
    }

    fun partyCurrencyBalances(partyId: Long): Map<String, Double> = readableDatabase.rawQuery(
        "SELECT currency_code,balance FROM party_balances WHERE party_id=? ORDER BY currency_code",
        arrayOf(partyId.toString())
    ).use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getDouble(1)) } }

    fun invoices(
        type: String? = null,
        allRecords: Boolean = false,
        fromDate: String? = null,
        toDate: String? = null,
        search: String? = null
    ): List<Invoice> {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (type != null) { clauses += "i.type=?"; args += type }
        if (!fromDate.isNullOrBlank()) { clauses += "substr(i.created_at,1,10)>=?"; args += fromDate }
        if (!toDate.isNullOrBlank()) { clauses += "substr(i.created_at,1,10)<=?"; args += toDate }
        if (!search.isNullOrBlank()) {
            clauses += "(i.number LIKE ? OR COALESCE(p.name,'') LIKE ? OR EXISTS(SELECT 1 FROM invoice_items sx JOIN products sp ON sp.id=sx.product_id WHERE sx.invoice_id=i.id AND sp.name LIKE ?))"
            val pattern = "%${search.trim()}%"
            args += pattern; args += pattern; args += pattern
        }
        val where = if (clauses.isEmpty()) "" else "WHERE ${clauses.joinToString(" AND ")}"
        val rowLimit = if (allRecords) "" else "LIMIT 200"
        val sql = """
            SELECT i.id,i.number,i.type,COALESCE(p.name,''),
                   COALESCE((SELECT GROUP_CONCAT(pr2.name || CASE WHEN COALESCE(ii.unit_name,'')<>'' THEN ' (' || ii.unit_name || ')' ELSE '' END || ' × ' || ii.qty, ' + ')
                             FROM invoice_items ii JOIN products pr2 ON pr2.id=ii.product_id
                             WHERE ii.invoice_id=i.id), pr.name) AS items_summary,
                   i.qty,i.unit_price,i.total,i.paid,i.created_at,i.currency_code,i.exchange_rate,i.party_id
            FROM invoices i
            LEFT JOIN parties p ON p.id=i.party_id
            JOIN products pr ON pr.id=i.product_id
            $where
            ORDER BY i.id DESC $rowLimit
        """.trimIndent()
        return readableDatabase.rawQuery(sql, args.toTypedArray().takeIf { it.isNotEmpty() }).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Invoice(
                        c.getLong(0), c.getString(1), c.getString(2), c.getString(3),
                        c.getString(4), c.getDouble(5), c.getDouble(6), c.getDouble(7),
                        c.getDouble(8), c.getString(9), c.getString(10), c.getDouble(11),
                        if (c.isNull(12)) null else c.getLong(12)
                    )
                )
            }
        }
    }

    fun getInvoiceForEdit(invoiceId: Long): EditableInvoice {
        val db = readableDatabase
        val header = db.rawQuery(
            "SELECT id, number, type, party_id, paid, currency_code, exchange_rate FROM invoices WHERE id=?",
            arrayOf(invoiceId.toString())
        ).use { c ->
            if (!c.moveToFirst()) error("الفاتورة غير موجودة")
            EditableInvoice(
                id = c.getLong(0),
                number = c.getString(1),
                type = c.getString(2),
                partyId = if (c.isNull(3)) null else c.getLong(3),
                paid = c.getDouble(4),
                currencyCode = c.getString(5),
                exchangeRate = c.getDouble(6),
                lines = emptyList()
            )
        }
        val lines = db.rawQuery(
            """
            SELECT ii.product_id, pr.name, COALESCE(NULLIF(ii.unit_name,''), pr.unit) AS u_name,
                   ii.qty, ii.unit_price,
                   COALESCE((SELECT pu.factor FROM product_units pu WHERE pu.product_id=ii.product_id AND lower(trim(pu.unit_name))=lower(trim(ii.unit_name)) LIMIT 1), 1.0) AS factor
            FROM invoice_items ii
            JOIN products pr ON pr.id = ii.product_id
            WHERE ii.invoice_id=?
            ORDER BY ii.id ASC
            """.trimIndent(),
            arrayOf(invoiceId.toString())
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        InvoiceDraftLine(
                            productId = c.getLong(0),
                            productName = c.getString(1),
                            unit = c.getString(2),
                            qty = c.getDouble(3),
                            unitPrice = c.getDouble(4),
                            unitFactor = c.getDouble(5).let { if (it > 0) it else 1.0 }
                        )
                    )
                }
            }
        }
        return header.copy(lines = lines)
    }

    fun cashEntries(allRecords: Boolean = false, fromDate: String? = null, toDate: String? = null): List<CashEntry> {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (!fromDate.isNullOrBlank()) { clauses += "substr(c.created_at,1,10)>=?"; args += fromDate }
        if (!toDate.isNullOrBlank()) { clauses += "substr(c.created_at,1,10)<=?"; args += toDate }
        val where = if (clauses.isEmpty()) "" else "WHERE ${clauses.joinToString(" AND ")}"
        val rowLimit = if (allRecords) "" else "LIMIT 200"
        return readableDatabase.rawQuery(
            """
            SELECT c.id, c.type, c.amount, c.note, c.created_at,
                   COALESCE(p.name, '') AS party_name,
                   COALESCE(c.party_type, '') AS party_type,
                   c.source, c.currency_code, c.exchange_rate
            FROM cash_entries c
            LEFT JOIN parties p ON p.id = c.party_id
            $where
            ORDER BY c.id DESC $rowLimit
            """.trimIndent(),
            args.toTypedArray().takeIf { it.isNotEmpty() }
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        CashEntry(
                            id = c.getLong(0),
                            type = c.getString(1),
                            amount = c.getDouble(2),
                            note = c.getString(3).replace(" [OPENING_BALANCE]", ""),
                            date = c.getString(4),
                            partyName = c.getString(5),
                            partyType = c.getString(6),
                            source = c.getString(7),
                            currencyCode = c.getString(8),
                            exchangeRate = c.getDouble(9)
                        )
                    )
                }
            }
        }
    }

    fun expenses(allRecords: Boolean = false, fromDate: String? = null, toDate: String? = null, search: String? = null): List<ExpenseEntry> {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (!fromDate.isNullOrBlank()) { clauses += "substr(created_at,1,10)>=?"; args += fromDate }
        if (!toDate.isNullOrBlank()) { clauses += "substr(created_at,1,10)<=?"; args += toDate }
        if (!search.isNullOrBlank()) {
            clauses += "(title LIKE ? OR category LIKE ? OR party_name LIKE ?)"
            val pattern = "%${search.trim()}%"
            args += pattern; args += pattern; args += pattern
        }
        val where = if (clauses.isEmpty()) "" else "WHERE ${clauses.joinToString(" AND ")}"
        val rowLimit = if (allRecords) "" else "LIMIT 200"
        return readableDatabase.rawQuery(
            "SELECT id, title, category, amount, party_name, from_cash, note, created_at, currency_code, exchange_rate FROM expenses $where ORDER BY id DESC $rowLimit",
            args.toTypedArray().takeIf { it.isNotEmpty() }
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        ExpenseEntry(
                            id = c.getLong(0),
                            title = c.getString(1),
                            category = c.getString(2),
                            amount = c.getDouble(3),
                            partyName = c.getString(4),
                            fromCash = c.getInt(5) == 1,
                            note = c.getString(6),
                            date = c.getString(7),
                            currencyCode = c.getString(8),
                            exchangeRate = c.getDouble(9)
                        )
                    )
                }
            }
        }
    }

    fun journalEntries(): List<JournalEntry> = readableDatabase.rawQuery(
        "SELECT id,source,source_id,account,debit,credit,created_at FROM journal_entries ORDER BY id DESC", null
    ).use { c ->
        buildList {
            while (c.moveToNext()) add(
                JournalEntry(
                    c.getLong(0), c.getString(1), c.getLong(2), c.getString(3),
                    c.getDouble(4), c.getDouble(5), c.getString(6)
                )
            )
        }
    }

    fun stockMovements(): List<StockMovement> = readableDatabase.rawQuery(
        "SELECT m.id,m.product_id,p.name,m.qty_change,m.unit_cost,m.source,m.created_at,p.qty FROM stock_movements m JOIN products p ON p.id=m.product_id ORDER BY m.id DESC LIMIT 150", null
    ).use { c ->
        buildList {
            while (c.moveToNext()) add(
                StockMovement(
                    c.getLong(0), c.getLong(1), c.getString(2), c.getDouble(3),
                    c.getDouble(4), c.getString(5), c.getString(6), c.getDouble(7)
                )
            )
        }
    }

    fun partyStatement(partyId: Long): List<PartyStatementEntry> {
        val db = readableDatabase
        val partyType = db.rawQuery(
            "SELECT type FROM parties WHERE id=?",
            arrayOf(partyId.toString())
        ).use { c ->
            if (!c.moveToFirst()) error("الحساب غير موجود")
            c.getString(0)
        }

        val invoiceType = if (partyType == "CUSTOMER") "SALE" else "PURCHASE"
        return db.rawQuery("""
            SELECT created_at, doc_number, items_text, note_text, kind, increase, decrease, doc_id, invoice_type
            FROM (
                SELECT i.created_at AS created_at,
                       i.number AS doc_number,
                       COALESCE(
                           (SELECT GROUP_CONCAT(pr2.name, '، ')
                            FROM invoice_items ii JOIN products pr2 ON pr2.id=ii.product_id
                            WHERE ii.invoice_id=i.id),
                           (SELECT pr.name FROM products pr WHERE pr.id=i.product_id)
                       ) AS items_text,
                       '' AS note_text,
                       'INVOICE' AS kind,
                       i.total * i.exchange_rate AS increase,
                       0.0 AS decrease,
                       i.id AS doc_id,
                       i.type AS invoice_type,
                       0 AS event_order
                FROM invoices i
                WHERE i.party_id=? AND i.type=?

                UNION ALL

                SELECT c.created_at AS created_at,
                       CAST(c.id AS TEXT) AS doc_number,
                       '' AS items_text,
                       c.note AS note_text,
                       'CASH' AS kind,
                       0.0 AS increase,
                       c.amount * c.exchange_rate AS decrease,
                       c.id AS doc_id,
                       '' AS invoice_type,
                       1 AS event_order
                FROM cash_entries c
                WHERE c.party_id=? AND c.party_type=?
            )
            ORDER BY created_at ASC, event_order ASC, doc_id ASC
        """.trimIndent(), arrayOf(
            partyId.toString(), invoiceType, partyId.toString(), partyType
        )).use { c ->
            buildList {
                var balance = 0.0
                while (c.moveToNext()) {
                    val createdAt = c.getString(0)
                    val docNumber = c.getString(1)
                    val itemsText = c.getString(2).orEmpty().ifBlank { "أصناف" }
                    val noteText = c.getString(3).orEmpty()
                    val kind = c.getString(4)
                    val increase = c.getDouble(5)
                    val decrease = c.getDouble(6)
                    val docId = c.getLong(7)
                    val invType = c.getString(8).orEmpty()
                    balance += increase - decrease

                    val formattedDesc = if (kind == "INVOICE") {
                        val invLabel = if (invType == "SALE") "مبيعات" else "مشتروات"
                        val amtText = String.format(Locale.US, "%,.2f", increase)
                        "عليكم $amtText ريال يمني مقابل $itemsText بفاتورة $invLabel برقم $docNumber"
                    } else {
                        val amtText = String.format(Locale.US, "%,.2f", decrease)
                        val voucherLabel = if (partyType == "CUSTOMER") "بسند قبض رقم $docId" else "بسند صرف رقم $docId"
                        val extraNote = if (noteText.isNotBlank()) " ($noteText)" else ""
                        "لكم واصل مبلغ $amtText ريال يمني $voucherLabel$extraNote"
                    }

                    add(
                        PartyStatementEntry(
                            date = createdAt,
                            description = formattedDesc,
                            kind = kind,
                            increase = increase,
                            decrease = decrease,
                            balance = balance,
                            docNumber = docNumber,
                            itemsSummary = itemsText,
                            invoiceType = invType,
                            voucherId = docId
                        )
                    )
                }
            }
        }
    }

    fun dashboard(): Dashboard {
        val db = readableDatabase
        val todaySales = db.scalar("SELECT COALESCE(SUM(total*exchange_rate),0) FROM invoices WHERE type='SALE' AND date(created_at)=date('now','localtime')")
        val todayCostOfSales = db.scalar("SELECT COALESCE(SUM(cost_total),0) FROM invoices WHERE type='SALE' AND date(created_at)=date('now','localtime')")
        val todayManualOut = db.scalar("SELECT COALESCE(SUM(amount*exchange_rate),0) FROM cash_entries WHERE type='OUT' AND source='MANUAL' AND date(created_at)=date('now','localtime')")
        val todayRecordedExpenses = db.scalar("SELECT COALESCE(SUM(amount*exchange_rate),0) FROM expenses WHERE date(created_at)=date('now','localtime')")
        val todayOtherIncome = db.scalar("SELECT COALESCE(SUM(amount*exchange_rate),0) FROM cash_entries WHERE type='IN' AND source='MANUAL' AND note NOT LIKE '%[OPENING_BALANCE]%' AND date(created_at)=date('now','localtime')")
        val todayExpenses = todayManualOut + todayRecordedExpenses
        return Dashboard(
            stockValue = db.scalar("SELECT COALESCE(SUM(qty*cost),0) FROM products WHERE active=1"),
            cash = db.scalar("SELECT COALESCE(SUM(CASE WHEN type='IN' THEN amount*exchange_rate ELSE -amount*exchange_rate END),0) FROM cash_entries"),
            todaySales = todaySales,
            customerDebt = db.scalar("SELECT COALESCE(SUM(balance),0) FROM parties WHERE type='CUSTOMER'"),
            supplierDebt = db.scalar("SELECT COALESCE(SUM(balance),0) FROM parties WHERE type='SUPPLIER'"),
            lowStock = db.scalar("SELECT COUNT(*) FROM products WHERE active=1 AND qty<=min_qty").toInt(),
            totalStockQty = db.scalar("SELECT COALESCE(SUM(qty),0) FROM products WHERE active=1"),
            todayCreditSalesQty = db.scalar("SELECT COALESCE(SUM(qty),0) FROM invoices WHERE type='SALE' AND (total - paid) > 0.0001 AND date(created_at)=date('now','localtime')"),
            todayExpenses = todayExpenses,
            todayNetProfit = todaySales - todayCostOfSales - todayExpenses + todayOtherIncome
        )
    }

    fun report(fromDate: String, toDate: String): ReportSummary {
        val db = readableDatabase
        val from = fromDate.ifBlank { "0001-01-01" }
        val to = toDate.ifBlank { "9999-12-31" }
        fun total(sql: String): Double = db.rawQuery(sql, arrayOf(from, to)).use {
            if (it.moveToFirst()) it.getDouble(0) else 0.0
        }
        fun count(sql: String): Int = db.rawQuery(sql, arrayOf(from, to)).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
        val sales = total("SELECT COALESCE(SUM(total*exchange_rate),0) FROM invoices WHERE type='SALE' AND date(created_at) BETWEEN date(?) AND date(?)")
        val purchases = total("SELECT COALESCE(SUM(total*exchange_rate),0) FROM invoices WHERE type='PURCHASE' AND date(created_at) BETWEEN date(?) AND date(?)")
        val costOfSales = total("SELECT COALESCE(SUM(cost_total),0) FROM invoices WHERE type='SALE' AND date(created_at) BETWEEN date(?) AND date(?)")
        val manualOut = total("SELECT COALESCE(SUM(amount*exchange_rate),0) FROM cash_entries WHERE type='OUT' AND source='MANUAL' AND date(created_at) BETWEEN date(?) AND date(?)")
        val recordedExpenses = total("SELECT COALESCE(SUM(amount*exchange_rate),0) FROM expenses WHERE date(created_at) BETWEEN date(?) AND date(?)")
        val expenses = manualOut + recordedExpenses
        val otherIncome = total("SELECT COALESCE(SUM(amount*exchange_rate),0) FROM cash_entries WHERE type='IN' AND source='MANUAL' AND note NOT LIKE '%[OPENING_BALANCE]%' AND date(created_at) BETWEEN date(?) AND date(?)")
        val cashIn = total("SELECT COALESCE(SUM(amount*exchange_rate),0) FROM cash_entries WHERE type='IN' AND date(created_at) BETWEEN date(?) AND date(?)")
        val cashOut = total("SELECT COALESCE(SUM(amount*exchange_rate),0) FROM cash_entries WHERE type='OUT' AND date(created_at) BETWEEN date(?) AND date(?)")
        val debits = total("SELECT COALESCE(SUM(debit),0) FROM journal_entries WHERE date(created_at) BETWEEN date(?) AND date(?)")
        val credits = total("SELECT COALESCE(SUM(credit),0) FROM journal_entries WHERE date(created_at) BETWEEN date(?) AND date(?)")
        val invoiceCount = count("SELECT COUNT(*) FROM invoices WHERE date(created_at) BETWEEN date(?) AND date(?)")
        val cashCount = count("SELECT COUNT(*) FROM cash_entries WHERE date(created_at) BETWEEN date(?) AND date(?)")
        val customerDebt = db.scalar("SELECT COALESCE(SUM(balance),0) FROM parties WHERE type='CUSTOMER'")
        val supplierDebt = db.scalar("SELECT COALESCE(SUM(balance),0) FROM parties WHERE type='SUPPLIER'")
        val stockValue = db.scalar("SELECT COALESCE(SUM(qty*cost),0) FROM products WHERE active=1")
        val cashBalance = db.scalar("SELECT COALESCE(SUM(CASE WHEN type='IN' THEN amount*exchange_rate ELSE -amount*exchange_rate END),0) FROM cash_entries")
        return ReportSummary(
            sales, purchases, costOfSales, expenses, otherIncome,
            sales - costOfSales - expenses + otherIncome,
            cashIn, cashOut, cashBalance, stockValue, customerDebt,
            supplierDebt, debits, credits, invoiceCount, cashCount
        )
    }

    private fun validateProductPrices(
        cost: Double,
        price: Double,
        extraUnits: List<ProductUnitDraft>
    ) {
        require(cost.isFinite() && price.isFinite() && cost >= 0 && price >= 0) {
            "التكلفة وسعر البيع يجب أن يكونا صفراً أو أكثر"
        }
        require(price + 0.000001 >= cost) {
            "مرفوض: سعر بيع الصنف أقل من سعر التكلفة"
        }

        extraUnits.filter { it.unitName.isNotBlank() }.forEach { unit ->
            require(unit.factor.isFinite() && unit.price.isFinite() && unit.factor > 0 && unit.price >= 0) {
                "بيانات الوحدة ${unit.unitName} غير صحيحة"
            }
            val unitCost = cost * unit.factor
            require(unitCost.isFinite()) { "تكلفة الوحدة ${unit.unitName} خارج النطاق الحسابي" }
            require(unit.price + 0.000001 >= unitCost) {
                "مرفوض: سعر بيع ${unit.unitName} أقل من تكلفتها (${unitCost})"
            }
        }
    }

    private fun verifiedInvoiceUnit(
        db: SQLiteDatabase,
        productId: Long,
        baseUnit: String,
        line: InvoiceDraftLine
    ): Pair<String, Double> {
        val unitName = line.unit.trim().ifBlank { baseUnit }
        val expectedFactor = if (unitName == baseUnit) {
            1.0
        } else {
            db.rawQuery(
                "SELECT factor FROM product_units WHERE product_id=? AND unit_name=? ORDER BY id LIMIT 1",
                arrayOf(productId.toString(), unitName)
            ).use { c ->
                if (!c.moveToFirst()) error("وحدة الصنف $unitName غير معرفة لهذا المنتج")
                c.getDouble(0)
            }
        }
        require(expectedFactor.isFinite() && expectedFactor > 0.0 &&
            line.unitFactor.isFinite() && line.unitFactor > 0.0 &&
            kotlin.math.abs(expectedFactor - line.unitFactor) <= 0.000001
        ) { "معامل تحويل وحدة $unitName غير مطابق لتعريف الصنف" }
        return unitName to expectedFactor
    }

    fun addProduct(
        name: String,
        sku: String,
        unit: String,
        cost: Double,
        price: Double,
        openingQty: Double,
        minQty: Double,
        category: String = "عام",
        extraUnits: List<ProductUnitDraft> = emptyList()
    ) {
        EmployeeLocalWriteGate.requireWrite("products", "INSERT")
        if (openingQty > 0.0) EmployeeLocalWriteGate.requireWrite("stock_movements", "INSERT")
        if (extraUnits.isNotEmpty()) EmployeeLocalWriteGate.requireWrite("product_units", "INSERT")
        require(name.isNotBlank()) { "أدخل اسم الصنف" }
        require(cost.isFinite() && openingQty.isFinite() && minQty.isFinite() && cost >= 0 && openingQty >= 0 && minQty >= 0) {
            "التكلفة والكميات يجب أن تكون صفراً أو أكثر"
        }
        validateProductPrices(cost, price, extraUnits)
        require((openingQty * cost).isFinite()) { "قيمة المخزون الافتتاحي خارج النطاق الحسابي" }
        writableDatabase.beginTransaction()
        try {
            val db = writableDatabase
            val cleanSku = sku.trim()
            if (cleanSku.isNotEmpty()) {
                db.rawQuery(
                    "SELECT id FROM products WHERE active=1 AND lower(sku)=lower(?) LIMIT 1",
                    arrayOf(cleanSku)
                ).use { c ->
                    if (c.moveToFirst()) error("هذا الباركود مسجل مسبقاً لصنف آخر")
                }
            }
            val id = db.insertOrThrow("products", null, values {
                put("name", name.trim())
                put("sku", cleanSku)
                put("category", category.trim().ifBlank { "عام" })
                put("unit", unit.trim().ifBlank { "حبة" })
                put("cost", cost)
                put("price", price)
                put("qty", openingQty)
                put("min_qty", minQty)
            })
            saveProductUnitsInternal(db, id, extraUnits)
            if (openingQty > 0) {
                val stamp = now()
                db.insertOrThrow("stock_movements", null, values {
                    put("product_id", id)
                    put("qty_change", openingQty)
                    put("unit_cost", cost)
                    put("value_delta", openingQty * cost)
                    put("source", "OPENING")
                    put("source_id", id)
                    put("created_at", stamp)
                })
                journal(db, "OPENING_STOCK", id, "INVENTORY", openingQty * cost, 0.0, stamp)
                journal(db, "OPENING_STOCK", id, "OPENING_EQUITY", 0.0, openingQty * cost, stamp)
            }
            db.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun updateProduct(
        id: Long,
        name: String,
        sku: String,
        unit: String,
        cost: Double,
        price: Double,
        qty: Double,
        minQty: Double,
        category: String = "عام",
        extraUnits: List<ProductUnitDraft> = emptyList()
    ) {
        EmployeeLocalWriteGate.requireWrite("products", "UPDATE")
        require(name.isNotBlank()) { "أدخل اسم الصنف" }
        require(cost.isFinite() && qty.isFinite() && minQty.isFinite() && cost >= 0 && qty >= 0 && minQty >= 0) {
            "التكلفة والكميات يجب أن تكون صفراً أو أكثر"
        }
        validateProductPrices(cost, price, extraUnits)
        val db = writableDatabase
        db.beginTransaction()
        try {
            val existing = db.rawQuery("SELECT qty, cost FROM products WHERE id=? AND active=1", arrayOf(id.toString())).use { c ->
                if (!c.moveToFirst()) error("الصنف غير موجود")
                Pair(c.getDouble(0), c.getDouble(1))
            }
            val oldStockValue = existing.first * existing.second
            val newStockValue = qty * cost
            if (kotlin.math.abs(qty - existing.first) > 0.000001 ||
                kotlin.math.abs(newStockValue - oldStockValue) > 0.000001
            ) EmployeeLocalWriteGate.requireWrite("stock_movements", "INSERT")
            require(newStockValue.isFinite()) { "قيمة المخزون الجديدة خارج النطاق الحسابي" }
            val cleanSku = sku.trim()
            if (cleanSku.isNotEmpty()) {
                db.rawQuery(
                    "SELECT id FROM products WHERE active=1 AND id<>? AND lower(sku)=lower(?) LIMIT 1",
                    arrayOf(id.toString(), cleanSku)
                ).use { c ->
                    if (c.moveToFirst()) error("هذا الباركود مسجل مسبقاً لصنف آخر")
                }
            }
            db.update(
                "products",
                values {
                    put("name", name.trim())
                    put("sku", cleanSku)
                    put("category", category.trim().ifBlank { "عام" })
                    put("unit", unit.trim().ifBlank { "حبة" })
                    put("cost", cost)
                    put("price", price)
                    put("qty", qty)
                    put("min_qty", minQty)
                },
                "id=?",
                arrayOf(id.toString())
            )
            saveProductUnitsInternal(db, id, extraUnits)
            val qtyDiff = qty - existing.first
            val valueDiff = newStockValue - oldStockValue
            if (kotlin.math.abs(qtyDiff) > 0.000001 || kotlin.math.abs(valueDiff) > 0.000001) {
                val stamp = now()
                if (kotlin.math.abs(qtyDiff) > 0.000001) {
                    db.insertOrThrow("stock_movements", null, values {
                        put("product_id", id)
                        put("qty_change", qtyDiff)
                        put("unit_cost", cost)
                        put("value_delta", qtyDiff * cost)
                        put("source", "ADJUSTMENT")
                        put("source_id", id)
                        put("created_at", stamp)
                    })
                }
                val revaluation = existing.first * (cost - existing.second)
                if (kotlin.math.abs(revaluation) > 0.000001) {
                    db.insertOrThrow("stock_movements", null, values {
                        put("product_id", id)
                        put("qty_change", 0.0)
                        put("unit_cost", cost)
                        put("value_delta", revaluation)
                        put("source", "REVALUATION")
                        put("source_id", id)
                        put("created_at", stamp)
                    })
                }
                if (valueDiff > 0.000001) {
                    journal(db, "PRODUCT_ADJUSTMENT", id, "INVENTORY", valueDiff, 0.0, stamp)
                    journal(db, "PRODUCT_ADJUSTMENT", id, "STOCK_ADJUSTMENT", 0.0, valueDiff, stamp)
                } else if (valueDiff < -0.000001) {
                    journal(db, "PRODUCT_ADJUSTMENT", id, "STOCK_ADJUSTMENT", -valueDiff, 0.0, stamp)
                    journal(db, "PRODUCT_ADJUSTMENT", id, "INVENTORY", 0.0, -valueDiff, stamp)
                }
                assertBalanced(db, "PRODUCT_ADJUSTMENT", id)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun saveProductUnitsInternal(db: SQLiteDatabase, productId: Long, units: List<ProductUnitDraft>) {
        val normalized = units.mapNotNull { draft ->
            val name = draft.unitName.trim()
            if (name.isEmpty()) null else {
                require(draft.factor.isFinite() && draft.factor > 0.0) { "معامل الوحدة يجب أن يكون أكبر من صفر" }
                require(draft.price.isFinite() && draft.price >= 0.0) { "سعر الوحدة غير صحيح" }
                name to draft.copy(unitName = name, barcode = draft.barcode.trim())
            }
        }
        val baseUnit = db.rawQuery("SELECT unit FROM products WHERE id=?", arrayOf(productId.toString())).use { c ->
            if (c.moveToFirst()) c.getString(0).trim() else ""
        }
        val duplicateName = normalized.groupBy { it.first.lowercase(Locale.ROOT) }.values.any { it.size > 1 }
        require(!duplicateName) { "اسم الوحدة مكرر لهذا الصنف" }
        require(normalized.none { it.first.equals(baseUnit, ignoreCase = true) }) { "لا يمكن تكرار اسم الوحدة الأساسية كوحدة إضافية" }
        val barcodes = normalized.map { it.second.barcode }.filter { it.isNotBlank() }
        require(barcodes.map { it.lowercase(Locale.ROOT) }.distinct().size == barcodes.size) { "باركود الوحدة مكرر" }
        barcodes.forEach { barcode ->
            db.rawQuery("SELECT 1 FROM products WHERE active=1 AND sku<>'' AND lower(sku)=lower(?) UNION ALL SELECT 1 FROM product_units WHERE product_id<>? AND barcode<>'' AND lower(barcode)=lower(?) LIMIT 1",
                arrayOf(barcode, productId.toString(), barcode)).use { c ->
                require(!c.moveToFirst()) { "باركود الوحدة مسجل مسبقاً لصنف آخر" }
            }
        }
        val existingUnits = db.rawQuery(
            "SELECT id,unit_name FROM product_units WHERE product_id=?",
            arrayOf(productId.toString())
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getLong(0) to cursor.getString(1))
            }
        }
        val requestedNames = normalized.map { it.first.lowercase(Locale.ROOT) }.toSet()
        val removedUnits = existingUnits.filter { it.second.lowercase(Locale.ROOT) !in requestedNames }
        if (removedUnits.isNotEmpty()) {
            EmployeeLocalWriteGate.requireWrite("product_units", "DELETE")
        }
        normalized.forEach { (unitName, unitDraft) ->
            val existing = existingUnits.firstOrNull {
                it.second.equals(unitName, ignoreCase = true)
            }
            val unitValues = values {
                put("product_id", productId)
                put("unit_name", unitDraft.unitName)
                put("factor", unitDraft.factor)
                put("price", unitDraft.price)
                put("barcode", unitDraft.barcode)
            }
            if (existing == null) {
                EmployeeLocalWriteGate.requireWrite("product_units", "INSERT")
                db.insertOrThrow("product_units", null, unitValues)
            } else {
                EmployeeLocalWriteGate.requireWrite("product_units", "UPDATE")
                db.update("product_units", unitValues, "id=?", arrayOf(existing.first.toString()))
            }
        }
        removedUnits.forEach { (id, _) ->
            db.delete("product_units", "id=?", arrayOf(id.toString()))
        }
    }

    fun deleteProduct(id: Long) {
        EmployeeLocalWriteGate.requireWrite("products", "UPDATE")
        writableDatabase.update("products", values { put("active", 0) }, "id=?", arrayOf(id.toString()))
    }

    fun addParty(name: String, phone: String, type: String) {
        EmployeeLocalWriteGate.requirePartyWrite(type)
        EmployeeLocalWriteGate.requireWrite("party_balances", "INSERT")
        require(name.isNotBlank()) { "أدخل الاسم" }
        require(type == "CUSTOMER" || type == "SUPPLIER")
        val db = writableDatabase
        val id = db.insertOrThrow("parties", null, values {
            put("name", name.trim())
            put("phone", phone.trim())
            put("type", type)
        })
        db.insertOrThrow("party_balances", null, values {
            put("party_id", id)
            put("currency_code", "YER")
            put("balance", 0.0)
        })
    }

    fun createInvoice(
        type: String,
        partyId: Long?,
        productId: Long,
        qty: Double,
        unitPrice: Double,
        paid: Double,
        currencyCode: String = "YER",
        exchangeRate: Double = 1.0
    ): String {
        return createMultiItemInvoice(
            type = type,
            partyId = partyId,
            lines = listOf(InvoiceDraftLine(productId = productId, productName = "", unit = "", qty = qty, unitPrice = unitPrice, unitFactor = 1.0)),
            paid = paid,
            currencyCode = currencyCode,
            exchangeRate = exchangeRate
        )
    }

    fun createMultiItemInvoice(
        type: String,
        partyId: Long?,
        lines: List<InvoiceDraftLine>,
        paid: Double,
        currencyCode: String = "YER",
        exchangeRate: Double = 1.0
    ): String {
        EmployeeLocalWriteGate.requireInvoiceWrite(type, "INSERT")
        EmployeeLocalWriteGate.requireWrite("invoice_items", "INSERT")
        EmployeeLocalWriteGate.requireWrite("stock_movements", "INSERT")
        if (paid > 0.0) EmployeeLocalWriteGate.requireWrite("cash_entries", "INSERT")
        EmployeeLocalWriteGate.requireWrite("party_balances", "UPDATE")
        require(type == "SALE" || type == "PURCHASE")
        require(lines.isNotEmpty()) { "أضف صنفاً واحداً على الأقل للفاتورة" }
        require(paid.isFinite() && paid >= 0) { "المبلغ المدفوع غير صحيح" }
        validateCurrency(currencyCode, exchangeRate)

        val invoiceLines = lines.toList()
        var invoiceNumber = ""
        val db = writableDatabase
        db.beginTransaction()
        try {
            val customerOrSupplier = if (type == "SALE") "CUSTOMER" else "SUPPLIER"
            if (partyId != null) {
                db.rawQuery("SELECT id FROM parties WHERE id=? AND type=?", arrayOf(partyId.toString(), customerOrSupplier)).use {
                    if (!it.moveToFirst()) error("الحساب المحدد غير صحيح")
                }
            }

            var total = 0.0
            var totalBaseQty = 0.0
            var costTotal = 0.0
            data class ResolvedLine(
                val productId: Long,
                val name: String,
                val unitName: String,
                val qty: Double,
                val baseQty: Double,
                val unitPrice: Double,
                val oldCost: Double,
                val oldQty: Double
            )
            val resolved = mutableListOf<ResolvedLine>()

            for (line in invoiceLines) {
                require(line.qty.isFinite() && line.unitPrice.isFinite() && line.unitFactor.isFinite() && line.qty > 0 && line.unitPrice >= 0 && line.unitFactor > 0) { "الكمية والسعر والوحدة يجب أن تكون أرقاماً صحيحة لكل صنف" }
                val p = db.rawQuery("SELECT name,cost,price,qty,unit FROM products WHERE id=? AND active=1", arrayOf(line.productId.toString())).use { c ->
                    if (!c.moveToFirst()) error("أحد الأصناف غير موجود")
                    val (unitName, unitFactor) = verifiedInvoiceUnit(db, line.productId, c.getString(4), line)
                    val baseQty = line.qty * unitFactor
                    ResolvedLine(
                        productId = line.productId,
                        name = c.getString(0),
                        unitName = unitName,
                        qty = line.qty,
                        baseQty = baseQty,
                        unitPrice = line.unitPrice,
                        oldCost = c.getDouble(1),
                        oldQty = c.getDouble(3)
                    )
                }
                val unitCost = p.oldCost * (p.baseQty / line.qty)
                require(p.baseQty.isFinite() && unitCost.isFinite()) { "قيمة أو كمية أحد الأصناف خارج النطاق الحسابي" }
                if (type == "SALE" && (line.unitPrice * exchangeRate) + 0.000001 < unitCost) {
                    error("مرفوض: لا يمكن بيع (${p.name}) بسعر (${String.format(Locale.US, "%,.2f", line.unitPrice)}) أقل من سعر التكلفة (${String.format(Locale.US, "%,.2f", unitCost / exchangeRate)})")
                }
                total += line.qty * line.unitPrice
                totalBaseQty += p.baseQty
                costTotal += p.baseQty * p.oldCost
                resolved.add(p)
            }
            require(total.isFinite() && totalBaseQty.isFinite() && costTotal.isFinite() && (total * exchangeRate).isFinite()) {
                "إجمالي الفاتورة خارج النطاق الحسابي"
            }

            if (type == "SALE") {
                resolved.groupBy { it.productId }.forEach { (_, productLines) ->
                    val requestedBaseQty = productLines.sumOf { it.baseQty }
                    val availableQty = productLines.first().oldQty
                    if (availableQty + 0.000001 < requestedBaseQty) {
                        error("الكمية المتاحة من (${productLines.first().name}) غير كافية؛ المتاح $availableQty")
                    }
                }
            }

            if (partyId == null && paid + 0.000001 < total) {
                error("اختر حساب العميل أو المورد لتسجيل المبلغ الآجل")
            }
            if (paid > total + 0.000001) {
                error("المبلغ المدفوع أكبر من إجمالي الفاتورة")
            }

            val stamp = now()
            val number = (if (type == "SALE") "S" else "P") + System.currentTimeMillis().toString()
            invoiceNumber = number
            val firstLine = resolved.first()
            val avgUnitPrice = if (totalBaseQty > 0) total / totalBaseQty else firstLine.unitPrice

            val invoiceId = db.insertOrThrow("invoices", null, values {
                put("number", number)
                put("type", type)
                if (partyId == null) putNull("party_id") else put("party_id", partyId)
                put("product_id", firstLine.productId)
                put("qty", totalBaseQty)
                put("unit_price", avgUnitPrice)
                put("total", total)
                put("paid", paid)
                put("cost_total", costTotal)
                put("created_at", stamp)
                put("currency_code", currencyCode)
                put("exchange_rate", exchangeRate)
            })

            for (item in resolved) {
                val lineTotal = item.qty * item.unitPrice
                val lineCost = item.baseQty * item.oldCost
                db.insertOrThrow("invoice_items", null, values {
                    put("invoice_id", invoiceId)
                    put("product_id", item.productId)
                    put("unit_name", item.unitName)
                    put("unit_factor", if (item.qty > 0) item.baseQty / item.qty else 1.0)
                    put("base_qty", item.baseQty)
                    put("qty", item.qty)
                    put("unit_price", item.unitPrice)
                    put("total", lineTotal)
                    put("cost_total", lineCost)
                })
            }

            resolved.groupBy { it.productId }.forEach { (productId, productLines) ->
                val first = productLines.first()
                val productBaseQty = productLines.sumOf { it.baseQty }
                val change = if (type == "PURCHASE") productBaseQty else -productBaseQty
                val purchaseValue = productLines.sumOf { it.qty * it.unitPrice * exchangeRate }
                val weightedPurchaseCost = if (productBaseQty > 0) purchaseValue / productBaseQty else first.oldCost
                val newCost = if (type == "PURCHASE" && first.oldQty + productBaseQty > 0) {
                    ((first.oldQty * first.oldCost) + purchaseValue) / (first.oldQty + productBaseQty)
                } else first.oldCost
                db.update(
                    "products",
                    values {
                        put("qty", (first.oldQty + change).coerceAtLeast(0.0))
                        if (type == "PURCHASE") put("cost", newCost)
                    },
                    "id=?",
                    arrayOf(productId.toString())
                )
                db.insertOrThrow("stock_movements", null, values {
                    put("product_id", productId)
                    put("qty_change", change)
                    put("unit_cost", if (type == "PURCHASE") weightedPurchaseCost else first.oldCost)
                    put("value_delta", if (type == "PURCHASE") purchaseValue else -productBaseQty * first.oldCost)
                    put("source", type)
                    put("source_id", invoiceId)
                    put("created_at", stamp)
                })
            }

            if (partyId != null) {
                val outstanding = total - paid
                db.execSQL("UPDATE parties SET balance=balance+? WHERE id=?", arrayOf(outstanding * exchangeRate, partyId))
                adjustPartyCurrencyBalance(db, partyId, currencyCode, outstanding)
            }

            if (paid > 0) {
                db.insertOrThrow("cash_entries", null, values {
                    put("type", if (type == "SALE") "IN" else "OUT")
                    put("amount", paid)
                    put("note", if (type == "SALE") "تحصيل فاتورة $number" else "سداد فاتورة $number")
                    put("source", type)
                    put("source_id", invoiceId)
                    put("created_at", stamp)
                    put("currency_code", currencyCode)
                    put("exchange_rate", exchangeRate)
                    if (partyId != null) {
                        put("party_id", partyId)
                        put("party_type", customerOrSupplier)
                    }
                })
                val cashDelta = if (type == "SALE") paid else -paid
                adjustCashAccount(db, currencyCode, cashDelta)
            }

            val cogsBase = costTotal
            if (type == "PURCHASE") {
                journal(db, "INVOICE_PURCHASE", invoiceId, "INVENTORY", total * exchangeRate, 0.0, stamp)
                journal(db, "INVOICE_PURCHASE", invoiceId, "CASH", 0.0, paid * exchangeRate, stamp)
                journal(db, "INVOICE_PURCHASE", invoiceId, "SUPPLIERS_PAYABLE", 0.0, (total - paid) * exchangeRate, stamp)
            } else {
                journal(db, "INVOICE_SALE", invoiceId, "CASH", paid * exchangeRate, 0.0, stamp)
                journal(db, "INVOICE_SALE", invoiceId, "CUSTOMERS_RECEIVABLE", (total - paid) * exchangeRate, 0.0, stamp)
                journal(db, "INVOICE_SALE", invoiceId, "SALES_REVENUE", 0.0, total * exchangeRate, stamp)
                journal(db, "INVOICE_SALE", invoiceId, "COST_OF_GOODS_SOLD", cogsBase, 0.0, stamp)
                journal(db, "INVOICE_SALE", invoiceId, "INVENTORY", 0.0, cogsBase, stamp)
            }
            assertBalanced(db, if (type == "SALE") "INVOICE_SALE" else "INVOICE_PURCHASE", invoiceId)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return invoiceNumber
    }

    fun updateMultiItemInvoice(
        invoiceId: Long,
        partyId: Long?,
        lines: List<InvoiceDraftLine>,
        paid: Double,
        currencyCode: String = "YER",
        exchangeRate: Double = 1.0
    ): String {
        val invoiceTypeForAccess = readableDatabase.rawQuery(
            "SELECT type FROM invoices WHERE id=?", arrayOf(invoiceId.toString())
        ).use { c -> if (c.moveToFirst()) c.getString(0) else error("الفاتورة المطلوب تعديلها غير موجودة") }
        EmployeeLocalWriteGate.requireInvoiceWrite(invoiceTypeForAccess, "UPDATE")
        require(lines.isNotEmpty()) { "أضف صنفاً واحداً على الأقل للفاتورة" }
        require(paid.isFinite() && paid >= 0) { "المبلغ المدفوع غير صحيح" }
        validateCurrency(currencyCode, exchangeRate)

        val db = writableDatabase
        db.beginTransaction()
        try {
            val oldInv = db.rawQuery(
                "SELECT number, type, party_id, total, paid, currency_code, exchange_rate, created_at FROM invoices WHERE id=?",
                arrayOf(invoiceId.toString())
            ).use { c ->
                if (!c.moveToFirst()) error("الفاتورة المطلوب تعديلها غير موجودة")
                object {
                    val number = c.getString(0)
                    val type = c.getString(1)
                    val partyId = if (c.isNull(2)) null else c.getLong(2)
                    val total = c.getDouble(3)
                    val paid = c.getDouble(4)
                    val currencyCode = c.getString(5)
                    val exchangeRate = c.getDouble(6)
                    val createdAt = c.getString(7)
                }
            }

            EmployeeLocalWriteGate.requireWrite("cash_entries", "DELETE")
            EmployeeLocalWriteGate.requireWrite("stock_movements", "DELETE")
            EmployeeLocalWriteGate.requireWrite("journal_entries", "DELETE")
            EmployeeLocalWriteGate.requireWrite("invoice_items", "DELETE")

            db.rawQuery(
                """
                SELECT fiscal_year
                FROM annual_closings
                WHERE date(?) BETWEEN date(period_start) AND date(period_end)
                LIMIT 1
                """.trimIndent(),
                arrayOf(oldInv.createdAt)
            ).use { c ->
                check(!c.moveToFirst()) {
                    "لا يمكن تعديل فاتورة من فترة مالية مقفلة. استخدم إجراء تصحيح محاسبي معتمد."
                }
            }

            val invoiceNumber = oldInv.number
            val type = oldInv.type
            val customerOrSupplier = if (type == "SALE") "CUSTOMER" else "SUPPLIER"

            if (type == "PURCHASE") {
                db.rawQuery(
                    """
                    SELECT p.name, p.qty,
                           SUM(CASE WHEN ii.base_qty>0 THEN ii.base_qty ELSE ii.qty*COALESCE(ii.unit_factor,1.0) END)
                    FROM invoice_items ii
                    JOIN products p ON p.id=ii.product_id
                    WHERE ii.invoice_id=?
                    GROUP BY p.id, p.name, p.qty
                    """.trimIndent(),
                    arrayOf(invoiceId.toString())
                ).use { c ->
                    while (c.moveToNext()) {
                        require(c.getDouble(1) + 0.000001 >= c.getDouble(2)) {
                            "لا يمكن تعديل فاتورة الشراء: الكمية المتاحة من (${c.getString(0)}) أقل من الكمية الأصلية"
                        }
                    }
                }
            }

            if (partyId != null) {
                db.rawQuery("SELECT id FROM parties WHERE id=? AND type=?", arrayOf(partyId.toString(), customerOrSupplier)).use {
                    if (!it.moveToFirst()) error("الحساب المحدد غير صحيح")
                }
            }

            db.rawQuery(
                """
                SELECT ii.product_id,
                       CASE WHEN ii.base_qty>0 THEN ii.base_qty ELSE ii.qty*COALESCE(ii.unit_factor,1.0) END AS base_qty
                FROM invoice_items ii
                WHERE ii.invoice_id=?
                """.trimIndent(),
                arrayOf(invoiceId.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val pid = c.getLong(0)
                    val oldBaseQty = c.getDouble(1)
                    val revertDelta = if (type == "SALE") oldBaseQty else -oldBaseQty
                    db.execSQL("UPDATE products SET qty = qty + ? WHERE id=?", arrayOf(revertDelta, pid))
                }
            }

            if (oldInv.partyId != null) {
                val oldOutstanding = oldInv.total - oldInv.paid
                db.execSQL("UPDATE parties SET balance = balance - ? WHERE id=?", arrayOf(oldOutstanding * oldInv.exchangeRate, oldInv.partyId))
                adjustPartyCurrencyBalance(db, oldInv.partyId, oldInv.currencyCode, -oldOutstanding)
            }

            if (oldInv.paid > 0.0) {
                val oldCashDelta = if (type == "SALE") -oldInv.paid else oldInv.paid
                adjustCashAccount(db, oldInv.currencyCode, oldCashDelta)
            }

            db.delete("cash_entries", "source=? AND source_id=?", arrayOf(type, invoiceId.toString()))
            db.delete("stock_movements", "source=? AND source_id=?", arrayOf(type, invoiceId.toString()))
            db.delete("journal_entries", "source=? AND source_id=?", arrayOf(if (type == "SALE") "INVOICE_SALE" else "INVOICE_PURCHASE", invoiceId.toString()))
            db.delete("invoice_items", "invoice_id=?", arrayOf(invoiceId.toString()))

            var total = 0.0
            var totalBaseQty = 0.0
            var costTotal = 0.0
            data class ResolvedLine(
                val productId: Long,
                val name: String,
                val unitName: String,
                val qty: Double,
                val baseQty: Double,
                val unitPrice: Double,
                val oldCost: Double,
                val oldQty: Double
            )
            val resolved = mutableListOf<ResolvedLine>()

            for (line in lines) {
                require(line.qty.isFinite() && line.unitPrice.isFinite() && line.unitFactor.isFinite() && line.qty > 0 && line.unitPrice >= 0 && line.unitFactor > 0) { "الكمية والسعر والوحدة يجب أن تكون أرقاماً صحيحة لكل صنف" }
                val p = db.rawQuery("SELECT name,cost,price,qty,unit FROM products WHERE id=? AND active=1", arrayOf(line.productId.toString())).use { c ->
                    if (!c.moveToFirst()) error("أحد الأصناف غير موجود")
                    val (unitName, unitFactor) = verifiedInvoiceUnit(db, line.productId, c.getString(4), line)
                    val baseQty = line.qty * unitFactor
                    ResolvedLine(
                        productId = line.productId,
                        name = c.getString(0),
                        unitName = unitName,
                        qty = line.qty,
                        baseQty = baseQty,
                        unitPrice = line.unitPrice,
                        oldCost = c.getDouble(1),
                        oldQty = c.getDouble(3)
                    )
                }
                val unitCost = p.oldCost * (p.baseQty / line.qty)
                require(p.baseQty.isFinite() && unitCost.isFinite()) { "قيمة أو كمية أحد الأصناف خارج النطاق الحسابي" }
                if (type == "SALE" && (line.unitPrice * exchangeRate) + 0.000001 < unitCost) {
                    error("مرفوض: لا يمكن بيع (${p.name}) بسعر (${String.format(Locale.US, "%,.2f", line.unitPrice)}) أقل من سعر التكلفة (${String.format(Locale.US, "%,.2f", unitCost / exchangeRate)})")
                }
                total += line.qty * line.unitPrice
                totalBaseQty += p.baseQty
                costTotal += p.baseQty * p.oldCost
                resolved.add(p)
            }
            require(total.isFinite() && totalBaseQty.isFinite() && costTotal.isFinite() && (total * exchangeRate).isFinite()) {
                "إجمالي الفاتورة خارج النطاق الحسابي"
            }

            if (type == "SALE") {
                resolved.groupBy { it.productId }.forEach { (_, productLines) ->
                    val requestedBaseQty = productLines.sumOf { it.baseQty }
                    val availableQty = productLines.first().oldQty
                    if (availableQty + 0.000001 < requestedBaseQty) {
                        error("الكمية المتاحة من (${productLines.first().name}) غير كافية؛ المتاح $availableQty")
                    }
                }
            }

            if (partyId == null && paid + 0.000001 < total) {
                error("اختر حساب العميل أو المورد لتسجيل المبلغ الآجل")
            }
            if (paid > total + 0.000001) {
                error("المبلغ المدفوع أكبر من إجمالي الفاتورة")
            }

            val stamp = now()
            val firstLine = resolved.first()
            val avgUnitPrice = if (totalBaseQty > 0) total / totalBaseQty else firstLine.unitPrice

            db.update(
                "invoices",
                values {
                    if (partyId == null) putNull("party_id") else put("party_id", partyId)
                    put("product_id", firstLine.productId)
                    put("qty", totalBaseQty)
                    put("unit_price", avgUnitPrice)
                    put("total", total)
                    put("paid", paid)
                    put("cost_total", costTotal)
                    put("currency_code", currencyCode)
                    put("exchange_rate", exchangeRate)
                },
                "id=?",
                arrayOf(invoiceId.toString())
            )

            for (item in resolved) {
                db.insertOrThrow("invoice_items", null, values {
                    put("invoice_id", invoiceId)
                    put("product_id", item.productId)
                    put("unit_name", item.unitName)
                    put("unit_factor", if (item.qty > 0) item.baseQty / item.qty else 1.0)
                    put("base_qty", item.baseQty)
                    put("qty", item.qty)
                    put("unit_price", item.unitPrice)
                    put("total", item.qty * item.unitPrice)
                    put("cost_total", item.baseQty * item.oldCost)
                })
            }

            resolved.groupBy { it.productId }.forEach { (productId, productLines) ->
                val first = productLines.first()
                val productBaseQty = productLines.sumOf { it.baseQty }
                val change = if (type == "PURCHASE") productBaseQty else -productBaseQty
                val purchaseValue = productLines.sumOf { it.qty * it.unitPrice * exchangeRate }
                val weightedPurchaseCost = if (productBaseQty > 0) purchaseValue / productBaseQty else first.oldCost
                val newCost = if (type == "PURCHASE" && first.oldQty + productBaseQty > 0) {
                    ((first.oldQty * first.oldCost) + purchaseValue) / (first.oldQty + productBaseQty)
                } else first.oldCost
                db.update(
                    "products",
                    values {
                        put("qty", (first.oldQty + change).coerceAtLeast(0.0))
                        if (type == "PURCHASE") put("cost", newCost)
                    },
                    "id=?",
                    arrayOf(productId.toString())
                )
                db.insertOrThrow("stock_movements", null, values {
                    put("product_id", productId)
                    put("qty_change", change)
                    put("unit_cost", if (type == "PURCHASE") weightedPurchaseCost else first.oldCost)
                    put("value_delta", if (type == "PURCHASE") purchaseValue else -productBaseQty * first.oldCost)
                    put("source", type)
                    put("source_id", invoiceId)
                    put("created_at", stamp)
                })
            }

            if (partyId != null) {
                val outstanding = total - paid
                db.execSQL("UPDATE parties SET balance=balance+? WHERE id=?", arrayOf(outstanding * exchangeRate, partyId))
                adjustPartyCurrencyBalance(db, partyId, currencyCode, outstanding)
            }

            if (paid > 0) {
                db.insertOrThrow("cash_entries", null, values {
                    put("type", if (type == "SALE") "IN" else "OUT")
                    put("amount", paid)
                    put("note", if (type == "SALE") "تحصيل فاتورة $invoiceNumber (معدلة)" else "سداد فاتورة $invoiceNumber (معدلة)")
                    put("source", type)
                    put("source_id", invoiceId)
                    put("created_at", stamp)
                    put("currency_code", currencyCode)
                    put("exchange_rate", exchangeRate)
                    if (partyId != null) {
                        put("party_id", partyId)
                        put("party_type", customerOrSupplier)
                    }
                })
                val cashDelta = if (type == "SALE") paid else -paid
                adjustCashAccount(db, currencyCode, cashDelta)
            }

            val cogsBase = costTotal
            if (type == "PURCHASE") {
                journal(db, "INVOICE_PURCHASE", invoiceId, "INVENTORY", total * exchangeRate, 0.0, stamp)
                journal(db, "INVOICE_PURCHASE", invoiceId, "CASH", 0.0, paid * exchangeRate, stamp)
                journal(db, "INVOICE_PURCHASE", invoiceId, "SUPPLIERS_PAYABLE", 0.0, (total - paid) * exchangeRate, stamp)
            } else {
                journal(db, "INVOICE_SALE", invoiceId, "CASH", paid * exchangeRate, 0.0, stamp)
                journal(db, "INVOICE_SALE", invoiceId, "CUSTOMERS_RECEIVABLE", (total - paid) * exchangeRate, 0.0, stamp)
                journal(db, "INVOICE_SALE", invoiceId, "SALES_REVENUE", 0.0, total * exchangeRate, stamp)
                journal(db, "INVOICE_SALE", invoiceId, "COST_OF_GOODS_SOLD", cogsBase, 0.0, stamp)
                journal(db, "INVOICE_SALE", invoiceId, "INVENTORY", 0.0, cogsBase, stamp)
            }
            assertBalanced(db, if (type == "SALE") "INVOICE_SALE" else "INVOICE_PURCHASE", invoiceId)
            db.setTransactionSuccessful()
            return invoiceNumber
        } finally {
            db.endTransaction()
        }
    }

    private fun journal(db: SQLiteDatabase, source: String, id: Long, account: String, debit: Double, credit: Double, stamp: String) {
        if (debit == 0.0 && credit == 0.0) return
        db.insertOrThrow("journal_entries", null, values {
            put("source", source)
            put("source_id", id)
            put("account", account)
            put("debit", debit)
            put("credit", credit)
            put("created_at", stamp)
        })
    }

    fun createJournalVoucher(
        description: String,
        reference: String,
        debitAccount: String,
        creditAccount: String,
        amount: Double
    ): String {
        EmployeeLocalWriteGate.requireWrite("journal_vouchers", "INSERT")
        val cleanDescription = description.trim()
        val cleanDebit = debitAccount.trim()
        val cleanCredit = creditAccount.trim()

        require(cleanDescription.isNotBlank()) { "أدخل بيان القيد" }
        require(cleanDebit.isNotBlank() && cleanCredit.isNotBlank()) { "أدخل الحساب المدين والدائن" }
        require(!cleanDebit.equals(cleanCredit, ignoreCase = true)) { "لا يمكن أن يكون الحساب المدين هو نفسه الدائن" }
        require(amount > 0.0 && amount.isFinite()) { "أدخل مبلغاً صحيحاً أكبر من صفر" }

        val db = writableDatabase
        db.beginTransaction()
        try {
            val stamp = now()
            val number = "JV${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(8)}"
            val voucherId = db.insertOrThrow("journal_vouchers", null, values {
                put("number", number)
                put("description", cleanDescription)
                put("reference", reference.trim())
                put("created_at", stamp)
            })

            journal(db, "MANUAL_VOUCHER", voucherId, cleanDebit, amount, 0.0, stamp)
            journal(db, "MANUAL_VOUCHER", voucherId, cleanCredit, 0.0, amount, stamp)
            assertBalanced(db, "MANUAL_VOUCHER", voucherId)

            db.setTransactionSuccessful()
            return number
        } finally {
            db.endTransaction()
        }
    }

    /** Creates a balanced, multi-line opening journal voucher exactly once per fiscal year. */
    fun createOpeningJournalVoucher(
        fiscalYear: Int,
        effectiveDate: String,
        description: String,
        lines: List<OpeningJournalLine>
    ): String {
        EmployeeLocalWriteGate.requireWrite("journal_vouchers", "INSERT")
        EmployeeLocalWriteGate.requireWrite("journal_entries", "INSERT")
        require(fiscalYear in 2000..2100) { "السنة المالية غير صحيحة" }
        require(isValidIsoDate(effectiveDate) && effectiveDate.startsWith("$fiscalYear-")) {
            "تاريخ القيد يجب أن يقع ضمن السنة المالية المحددة"
        }
        require(description.isNotBlank()) { "أدخل بيان القيد الافتتاحي" }
        require(lines.size >= 2) { "أضف حسابين على الأقل للقيد الافتتاحي" }

        val cleanLines = lines.map { line ->
            val account = line.account.trim()
            require(account.isNotBlank()) { "اسم الحساب لا يمكن أن يكون فارغاً" }
            require(line.debit.isFinite() && line.credit.isFinite() && line.debit >= 0.0 && line.credit >= 0.0) {
                "قيم المدين والدائن يجب أن تكون أرقاماً صحيحة غير سالبة"
            }
            require((line.debit > 0.0) xor (line.credit > 0.0)) {
                "يجب إدخال مبلغ في جانب واحد فقط لكل حساب"
            }
            line.copy(account = account)
        }
        require(cleanLines.map { it.account.lowercase(Locale.US) }.distinct().size == cleanLines.size) {
            "لا تكرر الحساب نفسه في القيد الافتتاحي؛ اجمع رصيده في سطر واحد"
        }
        val totalDebit = cleanLines.sumOf { it.debit }
        val totalCredit = cleanLines.sumOf { it.credit }
        require(totalDebit.isFinite() && totalCredit.isFinite() && totalDebit > 0.0) { "إجمالي القيد غير صالح" }
        require(kotlin.math.abs(totalDebit - totalCredit) < 0.000001) { "القيد الافتتاحي غير متوازن: المدين لا يساوي الدائن" }

        val db = writableDatabase
        db.beginTransaction()
        try {
            require(cleanLines.none { it.account.equals("CASH", ignoreCase = true) }) {
                "سجّل رصيد الصندوق من شاشة الخزينة حسب العملة؛ لا تستخدم حساب CASH في القيد الافتتاحي العام"
            }
            val reference = "OPENING:$fiscalYear"
            val alreadyExists = db.rawQuery(
                "SELECT 1 FROM journal_vouchers WHERE reference=? LIMIT 1",
                arrayOf(reference)
            ).use { it.moveToFirst() }
            require(!alreadyExists) { "يوجد قيد افتتاحي مسجل مسبقاً للسنة المالية $fiscalYear" }

            val stamp = "$effectiveDate 00:00:00"
            val number = "JV${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(8)}"
            val voucherId = db.insertOrThrow("journal_vouchers", null, values {
                put("number", number)
                put("description", description.trim())
                put("reference", reference)
                put("created_at", stamp)
            })
            cleanLines.forEach { line ->
                journal(db, "MANUAL_VOUCHER", voucherId, line.account, line.debit, line.credit, stamp)
            }
            assertBalanced(db, "MANUAL_VOUCHER", voucherId)
            db.setTransactionSuccessful()
            return number
        } finally {
            db.endTransaction()
        }
    }

    /** Initializes a currency cash balance once, before any cash movement exists for that currency. */
    fun createOpeningCashBalance(amount: Double, currencyCode: String, exchangeRate: Double): String {
        EmployeeLocalWriteGate.requireWrite("cash_accounts", "INSERT")
        EmployeeLocalWriteGate.requireWrite("cash_accounts", "UPDATE")
        EmployeeLocalWriteGate.requireCashEntryWrite("MANUAL", "IN", null)
        EmployeeLocalWriteGate.requireWrite("journal_vouchers", "INSERT")
        EmployeeLocalWriteGate.requireWrite("journal_entries", "INSERT")
        require(amount.isFinite() && amount > 0.0) { "أدخل رصيداً افتتاحياً أكبر من صفر" }
        validateCurrency(currencyCode, exchangeRate)
        val baseAmount = amount * exchangeRate
        require(baseAmount.isFinite() && baseAmount > 0.0) { "قيمة الرصيد المكافئة بالريال اليمني غير صالحة" }

        val code = currencyCode.trim().uppercase(Locale.US)
        val db = writableDatabase
        db.beginTransaction()
        try {
            val existingBalance = db.rawQuery(
                "SELECT balance FROM cash_accounts WHERE currency_code=?",
                arrayOf(code)
            ).use { if (it.moveToFirst()) it.getDouble(0) else 0.0 }
            require(kotlin.math.abs(existingBalance) < 0.000001) {
                "لا يمكن ضبط رصيد افتتاحي لأن للصندوق رصيداً حالياً بهذه العملة"
            }
            val hasHistory = db.rawQuery(
                "SELECT 1 FROM cash_entries WHERE currency_code=? LIMIT 1",
                arrayOf(code)
            ).use { it.moveToFirst() }
            require(!hasHistory) { "توجد حركات نقدية سابقة بهذه العملة؛ لا يمكن تسجيل رصيد افتتاحي فوقها" }

            val hasCashInGeneralOpening = db.rawQuery(
                """SELECT 1 FROM journal_vouchers v
                   JOIN journal_entries e ON e.source='MANUAL_VOUCHER' AND e.source_id=v.id
                   WHERE v.reference LIKE 'OPENING:%' AND upper(e.account)='CASH' LIMIT 1""",
                null
            ).use { it.moveToFirst() }
            require(!hasCashInGeneralOpening) {
                "يوجد حساب CASH في قيد افتتاحي عام؛ لا تسجل رصيد الصندوق مرة أخرى من هذه الشاشة"
            }
            val reference = "OPENING_CASH:$code"
            val alreadyExists = db.rawQuery(
                "SELECT 1 FROM journal_vouchers WHERE reference=? LIMIT 1",
                arrayOf(reference)
            ).use { it.moveToFirst() }
            require(!alreadyExists) { "سبق تسجيل الرصيد الافتتاحي للصندوق بهذه العملة" }

            val stamp = now()
            val note = "رصيد افتتاحي للصندوق"
            val cashEntryNote = "$note [OPENING_BALANCE]"
            db.insertOrThrow("cash_entries", null, values {
                put("type", "IN")
                put("amount", amount)
                put("note", cashEntryNote)
                put("source", "MANUAL")
                put("source_id", 0)
                put("created_at", stamp)
                put("currency_code", code)
                put("exchange_rate", exchangeRate)
            })
            adjustCashAccount(db, code, amount)

            val number = "JV${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(8)}"
            val voucherId = db.insertOrThrow("journal_vouchers", null, values {
                put("number", number)
                put("description", "$note ($code)")
                put("reference", reference)
                put("created_at", stamp)
            })
            journal(db, "MANUAL_VOUCHER", voucherId, "CASH", baseAmount, 0.0, stamp)
            journal(db, "MANUAL_VOUCHER", voucherId, "OPENING_EQUITY", 0.0, baseAmount, stamp)
            assertBalanced(db, "MANUAL_VOUCHER", voucherId)
            db.setTransactionSuccessful()
            return number
        } finally {
            db.endTransaction()
        }
    }

    fun journalVouchers(): List<JournalVoucher> =
        readableDatabase.rawQuery(
            """SELECT v.id,v.number,v.description,v.reference,v.created_at,
                (SELECT group_concat(account, '، ') FROM journal_entries
                 WHERE source='MANUAL_VOUCHER' AND source_id=v.id AND debit>0),
                (SELECT group_concat(account, '، ') FROM journal_entries
                 WHERE source='MANUAL_VOUCHER' AND source_id=v.id AND credit>0),
                (SELECT COALESCE(SUM(debit),0) FROM journal_entries
                 WHERE source='MANUAL_VOUCHER' AND source_id=v.id)
                FROM journal_vouchers v ORDER BY v.id DESC LIMIT 100""",
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        JournalVoucher(
                            id = c.getLong(0),
                            number = c.getString(1),
                            description = c.getString(2),
                            reference = c.getString(3),
                            date = c.getString(4),
                            debitAccount = c.getString(5) ?: "",
                            creditAccount = c.getString(6) ?: "",
                            amount = c.getDouble(7)
                        )
                    )
                }
            }
        }

    fun settleParty(partyId: Long, amount: Double, currencyCode: String = "YER", exchangeRate: Double = 1.0) {
        addCash(
            type = run {
                val type = writableDatabase.rawQuery(
                    "SELECT type FROM parties WHERE id=?",
                    arrayOf(partyId.toString())
                ).use { c ->
                    if (!c.moveToFirst()) error("الحساب غير موجود")
                    c.getString(0)
                }
                if (type == "CUSTOMER") "IN" else "OUT"
            },
            amount = amount,
            note = "تسوية رصيد",
            partyId = partyId,
            currencyCode = currencyCode,
            exchangeRate = exchangeRate
        )
    }

    private fun assertBalanced(db: SQLiteDatabase, source: String, id: Long) {
        val totals = db.rawQuery("SELECT COALESCE(SUM(debit),0),COALESCE(SUM(credit),0) FROM journal_entries WHERE source=? AND source_id=?", arrayOf(source, id.toString())).use { c ->
            c.moveToFirst()
            Pair(c.getDouble(0), c.getDouble(1))
        }
        check(kotlin.math.abs(totals.first - totals.second) < 0.000001) { "القيد المحاسبي غير متوازن" }
    }

    fun addCash(type: String, amount: Double, note: String, partyId: Long? = null, externalEntity: String = "", currencyCode: String = "YER", exchangeRate: Double = 1.0) {
        require((type == "IN" || type == "OUT") && amount.isFinite() && amount > 0) { "أدخل مبلغاً صحيحاً" }
        require(note.isNotBlank() || partyId != null || externalEntity.isNotBlank()) { "أدخل البيان أو اختر الطرف" }
        validateCurrency(currencyCode, exchangeRate)
        require((amount * exchangeRate).isFinite()) { "المبلغ المكافئ بالريال اليمني خارج النطاق الحسابي" }
        if (partyId == null) EmployeeLocalWriteGate.requireCashEntryWrite("MANUAL", type, null)
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stamp = now()
            var partyType: String? = null
            var resolvedPartyName = ""

            if (partyId != null) {
                val party = db.rawQuery(
                    "SELECT type,name FROM parties WHERE id=?",
                    arrayOf(partyId.toString())
                ).use { c ->
                    if (!c.moveToFirst()) error("الحساب غير موجود")
                    Pair(c.getString(0), c.getString(1))
                }

                val expectedType = if (type == "IN") "CUSTOMER" else "SUPPLIER"
                if (party.first != expectedType) {
                    error(if (type == "IN") "سند القبض يجب أن يرتبط بعميل" else "سند الصرف يجب أن يرتبط بمورد")
                }
                val currencyBalance = db.rawQuery("SELECT balance FROM party_balances WHERE party_id=? AND currency_code=?", arrayOf(partyId.toString(), currencyCode)).use { c -> if (c.moveToFirst()) c.getDouble(0) else 0.0 }
                if (amount > currencyBalance + 0.000001) error("المبلغ أكبر من رصيد الحساب بهذه العملة (${currencyBalance})")
                partyType = party.first
                resolvedPartyName = party.second
                EmployeeLocalWriteGate.requireCashEntryWrite("SETTLEMENT", type, partyType)
                db.execSQL("UPDATE parties SET balance=balance-? WHERE id=?", arrayOf(amount * exchangeRate, partyId))
                db.execSQL("UPDATE party_balances SET balance=balance-? WHERE party_id=? AND currency_code=?", arrayOf(amount, partyId, currencyCode))
            }

            val finalNote = buildString {
                val cleanNote = note.trim()
                val cleanExternal = externalEntity.trim()
                if (cleanNote.isNotEmpty()) append(cleanNote)
                if (resolvedPartyName.isNotEmpty()) {
                    if (isNotEmpty()) append(" — ")
                    append(if (partyType == "CUSTOMER") "عميل: $resolvedPartyName" else "مورد: $resolvedPartyName")
                } else if (cleanExternal.isNotEmpty()) {
                    if (isNotEmpty()) append(" — ")
                    append("جهة: $cleanExternal")
                }
                if (isEmpty()) append(if (type == "IN") "سند قبض" else "سند صرف")
            }

            val id = db.insertOrThrow("cash_entries", null, values {
                put("type", type)
                put("amount", amount)
                put("note", finalNote)
                put("source", if (partyId == null) "MANUAL" else "SETTLEMENT")
                put("source_id", if (partyId == null) 0 else partyId)
                put("created_at", stamp)
                put("currency_code", currencyCode)
                put("exchange_rate", exchangeRate)
                if (partyId != null) {
                    put("party_id", partyId)
                    put("party_type", partyType)
                }
            })

            val baseAmount = amount * exchangeRate
            val cashDelta = if (type == "IN") amount else -amount
            adjustCashAccount(db, currencyCode, cashDelta)
            if (partyId != null && partyType == "CUSTOMER") {
                journal(db, "CASH_MANUAL", id, "CASH", baseAmount, 0.0, stamp)
                journal(db, "CASH_MANUAL", id, "CUSTOMERS_RECEIVABLE", 0.0, baseAmount, stamp)
            } else if (partyId != null && partyType == "SUPPLIER") {
                journal(db, "CASH_MANUAL", id, "SUPPLIERS_PAYABLE", baseAmount, 0.0, stamp)
                journal(db, "CASH_MANUAL", id, "CASH", 0.0, baseAmount, stamp)
            } else {
                journal(db, "CASH_MANUAL", id, if (type == "IN") "CASH" else "EXPENSE", baseAmount, 0.0, stamp)
                journal(db, "CASH_MANUAL", id, if (type == "IN") "OTHER_INCOME" else "CASH", 0.0, baseAmount, stamp)
            }

            assertBalanced(db, "CASH_MANUAL", id)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun addExpense(
        title: String,
        category: String,
        amount: Double,
        partyName: String = "",
        fromCash: Boolean = true,
        note: String = "",
        currencyCode: String = "YER",
        exchangeRate: Double = 1.0
    ) {
        EmployeeLocalWriteGate.requireWrite("expenses", "INSERT")
        if (fromCash) EmployeeLocalWriteGate.requireWrite("cash_entries", "INSERT")
        require(title.isNotBlank()) { "أدخل بيان المصروف" }
        require(amount.isFinite() && amount > 0 && (amount * exchangeRate).isFinite()) { "مبلغ المصروف يجب أن يكون رقماً موجباً ضمن النطاق" }
        validateCurrency(currencyCode, exchangeRate)
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stamp = now()
            val cleanCategory = category.trim().ifBlank { "مصروفات عامة" }
            val cleanParty = partyName.trim()
            val combinedNote = buildString {
                append("مصروف ($cleanCategory): ${title.trim()}")
                if (cleanParty.isNotEmpty()) append(" — جهة: $cleanParty")
                if (note.isNotBlank()) append(" (${note.trim()})")
            }
            val expenseId = db.insertOrThrow("expenses", null, values {
                put("title", title.trim())
                put("category", cleanCategory)
                put("amount", amount)
                put("party_name", cleanParty)
                put("from_cash", if (fromCash) 1 else 0)
                put("note", note.trim())
                put("created_at", stamp)
                put("currency_code", currencyCode)
                put("exchange_rate", exchangeRate)
            })

            if (fromCash) {
                db.insertOrThrow("cash_entries", null, values {
                    put("type", "OUT")
                    put("amount", amount)
                    put("note", combinedNote)
                    put("source", "EXPENSE")
                    put("source_id", expenseId)
                    put("created_at", stamp)
                    put("currency_code", currencyCode)
                    put("exchange_rate", exchangeRate)
                })
                adjustCashAccount(db, currencyCode, -amount)
                journal(db, "EXPENSE", expenseId, "EXPENSE", amount * exchangeRate, 0.0, stamp)
                journal(db, "EXPENSE", expenseId, "CASH", 0.0, amount * exchangeRate, stamp)
            } else {
                journal(db, "EXPENSE", expenseId, "EXPENSE", amount * exchangeRate, 0.0, stamp)
                journal(db, "EXPENSE", expenseId, "ACCRUED_EXPENSES", 0.0, amount * exchangeRate, stamp)
            }
            assertBalanced(db, "EXPENSE", expenseId)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun closeFiscalYear(fiscalYear: Int, periodStart: String, periodEnd: String): Boolean {
        EmployeeLocalWriteGate.requireWrite("annual_closings", "INSERT")
        EmployeeLocalWriteGate.requireWrite("annual_opening_balances", "INSERT")
        require(fiscalYear in 2000..2100) { "السنة المالية غير صحيحة" }
        require(isValidIsoDate(periodStart) && isValidIsoDate(periodEnd)) { "صيغة فترة السنة غير صحيحة" }
        require(periodStart <= periodEnd) { "بداية الفترة يجب أن تسبق نهايتها" }
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        require(periodEnd < today) { "لا يمكن إقفال سنة مالية لم تنتهِ بعد" }
        val db = writableDatabase
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        db.beginTransaction()
        try {
            val summary = report(periodStart, periodEnd)
            db.rawQuery("SELECT 1 FROM annual_closings WHERE fiscal_year=?", arrayOf(fiscalYear.toString())).use {
                check(!it.moveToFirst()) { "تم إقفال السنة المالية $fiscalYear مسبقاً" }
            }
            val openingYear = fiscalYear + 1
            db.rawQuery("SELECT 1 FROM annual_opening_balances WHERE fiscal_year=? LIMIT 1", arrayOf(openingYear.toString())).use {
                check(!it.moveToFirst()) { "توجد أرصدة افتتاحية مسجلة للسنة $openingYear مسبقاً" }
            }

            val cashBalance = db.rawQuery(
                "SELECT COALESCE(SUM(CASE WHEN type='IN' THEN amount*exchange_rate ELSE -amount*exchange_rate END),0) FROM cash_entries WHERE date(created_at)<=date(?)",
                arrayOf(periodEnd)
            ).use { if (it.moveToFirst()) it.getDouble(0) else 0.0 }
            val stockValue = db.rawQuery(
                "SELECT COALESCE(SUM(qty_change*unit_cost),0) FROM stock_movements WHERE date(created_at)<=date(?)",
                arrayOf(periodEnd)
            ).use { if (it.moveToFirst()) it.getDouble(0) else 0.0 }
            val customerDebt = historicalPartyDebt(db, "CUSTOMER", "SALE", "IN", periodEnd)
            val supplierDebt = historicalPartyDebt(db, "SUPPLIER", "PURCHASE", "OUT", periodEnd)

            val closingValues = ContentValues().apply {
                put("fiscal_year", fiscalYear); put("period_start", periodStart); put("period_end", periodEnd)
                put("closed_at", stamp); put("sales", summary.sales); put("purchases", summary.purchases)
                put("cost_of_sales", summary.costOfSales); put("expenses", summary.expenses)
                put("net_profit", summary.netProfit); put("cash_balance", cashBalance)
                put("stock_value", stockValue); put("customer_debt", customerDebt); put("supplier_debt", supplierDebt)
            }
            db.insertOrThrow("annual_closings", null, closingValues)

            db.rawQuery(
                "SELECT currency_code,COALESCE(SUM(CASE WHEN type='IN' THEN amount ELSE -amount END),0),COALESCE(SUM(CASE WHEN type='IN' THEN amount*exchange_rate ELSE -amount*exchange_rate END),0) FROM cash_entries WHERE date(created_at)<=date(?) GROUP BY currency_code",
                arrayOf(periodEnd)
            ).use { c ->
                while (c.moveToNext()) insertOpeningBalance(db, openingYear, "CASH", null, c.getString(0), 0.0, c.getDouble(1), c.getDouble(2), stamp)
            }

            db.rawQuery(
                "SELECT product_id,COALESCE(SUM(qty_change),0),COALESCE(SUM(qty_change*unit_cost),0) FROM stock_movements WHERE date(created_at)<=date(?) GROUP BY product_id HAVING ABS(SUM(qty_change))>0.000001 OR ABS(SUM(qty_change*unit_cost))>0.000001",
                arrayOf(periodEnd)
            ).use { c ->
                while (c.moveToNext()) insertOpeningBalance(db, openingYear, "INVENTORY", c.getLong(0), "YER", c.getDouble(1), c.getDouble(2), c.getDouble(2), stamp)
            }

            insertPartyOpeningBalances(db, openingYear, "CUSTOMER", "SALE", "IN", periodEnd, stamp)
            insertPartyOpeningBalances(db, openingYear, "SUPPLIER", "PURCHASE", "OUT", periodEnd, stamp)
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    private fun isValidIsoDate(value: String): Boolean = value.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && runCatching {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        format.parse(value) != null
    }.getOrDefault(false)

    fun annualBalancePreview(asOf: String): Map<String, Double> {
        require(isValidIsoDate(asOf)) { "تاريخ نهاية الفترة غير صحيح" }
        val db = readableDatabase
        val cash = db.rawQuery(
            "SELECT COALESCE(SUM(CASE WHEN type='IN' THEN amount*exchange_rate ELSE -amount*exchange_rate END),0) FROM cash_entries WHERE date(created_at)<=date(?)",
            arrayOf(asOf)
        ).use { if (it.moveToFirst()) it.getDouble(0) else 0.0 }
        val stock = db.rawQuery(
            "SELECT COALESCE(SUM(qty_change*unit_cost),0) FROM stock_movements WHERE date(created_at)<=date(?)",
            arrayOf(asOf)
        ).use { if (it.moveToFirst()) it.getDouble(0) else 0.0 }
        return mapOf(
            "cash" to cash,
            "stock" to stock,
            "customerDebt" to historicalPartyDebt(db, "CUSTOMER", "SALE", "IN", asOf),
            "supplierDebt" to historicalPartyDebt(db, "SUPPLIER", "PURCHASE", "OUT", asOf)
        )
    }

    private fun insertOpeningBalance(db: SQLiteDatabase, fiscalYear: Int, accountType: String, accountId: Long?, currencyCode: String, quantity: Double, amount: Double, baseAmount: Double, stamp: String) {
        val row = ContentValues().apply {
            put("fiscal_year", fiscalYear); put("account_type", accountType)
            if (accountId == null) putNull("account_id") else put("account_id", accountId)
            put("currency_code", currencyCode); put("quantity", quantity); put("amount", amount)
            put("base_amount", baseAmount); put("created_at", stamp)
        }
        db.insertOrThrow("annual_opening_balances", null, row)
    }

    private fun historicalPartyDebt(db: SQLiteDatabase, partyType: String, invoiceType: String, settlementType: String, asOf: String): Double {
        val invoiced = db.rawQuery(
            "SELECT COALESCE(SUM((total-paid)*exchange_rate),0) FROM invoices WHERE type=? AND party_id IN (SELECT id FROM parties WHERE type=?) AND date(created_at)<=date(?)",
            arrayOf(invoiceType, partyType, asOf)
        ).use { if (it.moveToFirst()) it.getDouble(0) else 0.0 }
        val settled = db.rawQuery(
            "SELECT COALESCE(SUM(amount*exchange_rate),0) FROM cash_entries WHERE source='SETTLEMENT' AND party_type=? AND type=? AND date(created_at)<=date(?)",
            arrayOf(partyType, settlementType, asOf)
        ).use { if (it.moveToFirst()) it.getDouble(0) else 0.0 }
        return invoiced - settled
    }

    private fun insertPartyOpeningBalances(db: SQLiteDatabase, fiscalYear: Int, partyType: String, invoiceType: String, settlementType: String, asOf: String, stamp: String) {
        db.rawQuery(
            "SELECT party_id,currency_code,COALESCE(SUM(total-paid),0),COALESCE(SUM((total-paid)*exchange_rate),0) FROM invoices WHERE type=? AND party_id IN (SELECT id FROM parties WHERE type=?) AND date(created_at)<=date(?) GROUP BY party_id,currency_code",
            arrayOf(invoiceType, partyType, asOf)
        ).use { c ->
            while (c.moveToNext()) {
                val partyId = c.getLong(0); val currency = c.getString(1)
                val invoicedAmount = c.getDouble(2); val invoicedBase = c.getDouble(3)
                val settled = db.rawQuery(
                    "SELECT COALESCE(SUM(amount),0),COALESCE(SUM(amount*exchange_rate),0) FROM cash_entries WHERE source='SETTLEMENT' AND party_id=? AND party_type=? AND type=? AND currency_code=? AND date(created_at)<=date(?)",
                    arrayOf(partyId.toString(), partyType, settlementType, currency, asOf)
                ).use { if (it.moveToFirst()) it.getDouble(0) to it.getDouble(1) else 0.0 to 0.0 }
                val amount = invoicedAmount - settled.first; val base = invoicedBase - settled.second
                if (kotlin.math.abs(amount) > 0.000001 || kotlin.math.abs(base) > 0.000001) {
                    insertOpeningBalance(db, fiscalYear, if (partyType == "CUSTOMER") "RECEIVABLE" else "PAYABLE", partyId, currency, 0.0, amount, base, stamp)
                }
            }
        }
    }

    fun annualClosings(): List<Map<String, Any>> {
        val result = mutableListOf<Map<String, Any>>()
        readableDatabase.rawQuery("SELECT fiscal_year,period_start,period_end,closed_at,sales,purchases,net_profit,cash_balance,stock_value,customer_debt,supplier_debt FROM annual_closings ORDER BY fiscal_year DESC", null).use { c ->
            while (c.moveToNext()) result.add(mapOf<String, Any>(
                "year" to c.getInt(0), "from" to c.getString(1), "to" to c.getString(2), "closedAt" to c.getString(3),
                "sales" to c.getDouble(4), "purchases" to c.getDouble(5), "profit" to c.getDouble(6),
                "cash" to c.getDouble(7), "stock" to c.getDouble(8), "customerDebt" to c.getDouble(9), "supplierDebt" to c.getDouble(10)
            ))
        }
        return result
    }

    fun annualOpeningBalances(fiscalYear: Int): List<Map<String, Any>> {
        val rows = mutableListOf<Map<String, Any>>()
        readableDatabase.rawQuery(
            "SELECT account_type,account_id,currency_code,quantity,amount,base_amount FROM annual_opening_balances WHERE fiscal_year=? ORDER BY account_type,currency_code,account_id",
            arrayOf(fiscalYear.toString())
        ).use { c ->
            while (c.moveToNext()) rows.add(mapOf(
                "type" to c.getString(0), "accountId" to if (c.isNull(1)) 0L else c.getLong(1),
                "currency" to c.getString(2), "quantity" to c.getDouble(3), "amount" to c.getDouble(4), "baseAmount" to c.getDouble(5)
            ))
        }
        return rows
    }
}

data class CurrencyInfo(
    val code: String,
    val name: String,
    val rateToYer: Double,
    val active: Boolean
)

data class ProductUnit(
    val id: Long,
    val productId: Long,
    val unitName: String,
    val factor: Double,
    val price: Double,
    val barcode: String = ""
)

data class ProductUnitDraft(
    val unitName: String,
    val factor: Double,
    val price: Double,
    val barcode: String = ""
)

data class Product(
    val id: Long,
    val name: String,
    val sku: String,
    val category: String = "عام",
    val unit: String,
    val cost: Double,
    val price: Double,
    val qty: Double,
    val minQty: Double,
    val extraUnits: List<ProductUnit> = emptyList()
)

data class Party(val id: Long, val name: String, val phone: String, val balance: Double)

data class InvoiceDraftLine(
    val productId: Long,
    val productName: String,
    val unit: String,
    val qty: Double,
    val unitPrice: Double,
    val unitFactor: Double = 1.0
)

data class Invoice(
    val id: Long,
    val number: String,
    val type: String,
    val party: String,
    val product: String,
    val qty: Double,
    val unitPrice: Double,
    val total: Double,
    val paid: Double,
    val date: String,
    val currencyCode: String = "YER",
    val exchangeRate: Double = 1.0,
    val partyId: Long? = null
)

data class EditableInvoice(
    val id: Long,
    val number: String,
    val type: String,
    val partyId: Long?,
    val paid: Double,
    val currencyCode: String,
    val exchangeRate: Double,
    val lines: List<InvoiceDraftLine>
)

data class CashEntry(
    val id: Long,
    val type: String,
    val amount: Double,
    val note: String,
    val date: String,
    val partyName: String = "",
    val partyType: String = "",
    val source: String = "MANUAL",
    val currencyCode: String = "YER",
    val exchangeRate: Double = 1.0
)

data class ExpenseEntry(
    val id: Long,
    val title: String,
    val category: String,
    val amount: Double,
    val partyName: String,
    val fromCash: Boolean,
    val note: String,
    val date: String,
    val currencyCode: String = "YER",
    val exchangeRate: Double = 1.0
)

data class OpeningJournalLine(
    val account: String,
    val debit: Double,
    val credit: Double
)

data class JournalVoucher(
    val id: Long,
    val number: String,
    val description: String,
    val reference: String,
    val date: String,
    val debitAccount: String,
    val creditAccount: String,
    val amount: Double
)

data class JournalEntry(
    val id: Long,
    val source: String,
    val sourceId: Long,
    val account: String,
    val debit: Double,
    val credit: Double,
    val date: String
)

data class StockMovement(
    val id: Long,
    val productId: Long,
    val product: String,
    val qtyChange: Double,
    val unitCost: Double,
    val source: String,
    val date: String,
    val currentQty: Double
)

data class PartyStatementEntry(
    val date: String,
    val description: String,
    val kind: String,
    val increase: Double,
    val decrease: Double,
    val balance: Double,
    val docNumber: String = "",
    val itemsSummary: String = "",
    val invoiceType: String = "",
    val voucherId: Long = 0
)

data class Dashboard(
    val stockValue: Double,
    val cash: Double,
    val todaySales: Double,
    val customerDebt: Double,
    val supplierDebt: Double,
    val lowStock: Int,
    val totalStockQty: Double = 0.0,
    val todayCreditSalesQty: Double = 0.0,
    val todayExpenses: Double = 0.0,
    val todayNetProfit: Double = 0.0
)

data class ReportSummary(
    val sales: Double,
    val purchases: Double,
    val costOfSales: Double,
    val expenses: Double,
    val otherIncome: Double,
    val netProfit: Double,
    val cashIn: Double,
    val cashOut: Double,
    val cashBalance: Double,
    val stockValue: Double,
    val customerDebt: Double,
    val supplierDebt: Double,
    val journalDebits: Double,
    val journalCredits: Double,
    val invoiceCount: Int,
    val cashCount: Int
)
