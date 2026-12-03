package com.baqalati.accounting

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Offline-first local store. Every document and its stock/cash/ledger effects commit atomically. */
class BaqalatiDatabase(context: Context) : SQLiteOpenHelper(context, "baqalati.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE products(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,sku TEXT NOT NULL DEFAULT '',unit TEXT NOT NULL DEFAULT 'حبة',cost REAL NOT NULL DEFAULT 0,price REAL NOT NULL DEFAULT 0,qty REAL NOT NULL DEFAULT 0,min_qty REAL NOT NULL DEFAULT 0,active INTEGER NOT NULL DEFAULT 1)")
        db.execSQL("CREATE TABLE parties(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,phone TEXT NOT NULL DEFAULT '',type TEXT NOT NULL CHECK(type IN ('CUSTOMER','SUPPLIER')),balance REAL NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE invoices(id INTEGER PRIMARY KEY AUTOINCREMENT,number TEXT NOT NULL UNIQUE,type TEXT NOT NULL,party_id INTEGER,product_id INTEGER NOT NULL,qty REAL NOT NULL,unit_price REAL NOT NULL,total REAL NOT NULL,paid REAL NOT NULL,cost_total REAL NOT NULL,created_at TEXT NOT NULL,FOREIGN KEY(party_id) REFERENCES parties(id),FOREIGN KEY(product_id) REFERENCES products(id))")
        db.execSQL("CREATE TABLE stock_movements(id INTEGER PRIMARY KEY AUTOINCREMENT,product_id INTEGER NOT NULL,qty_change REAL NOT NULL,unit_cost REAL NOT NULL,source TEXT NOT NULL,source_id INTEGER NOT NULL,created_at TEXT NOT NULL)")
        db.execSQL("CREATE TABLE cash_entries(id INTEGER PRIMARY KEY AUTOINCREMENT,type TEXT NOT NULL,amount REAL NOT NULL,note TEXT NOT NULL,source TEXT NOT NULL DEFAULT 'MANUAL',source_id INTEGER NOT NULL DEFAULT 0,created_at TEXT NOT NULL,party_id INTEGER,party_type TEXT)")
        db.execSQL("CREATE TABLE journal_entries(id INTEGER PRIMARY KEY AUTOINCREMENT,source TEXT NOT NULL,source_id INTEGER NOT NULL,account TEXT NOT NULL,debit REAL NOT NULL DEFAULT 0,credit REAL NOT NULL DEFAULT 0,created_at TEXT NOT NULL)")
        db.execSQL("CREATE INDEX idx_invoice_date ON invoices(created_at)")
        db.execSQL("CREATE INDEX idx_stock_product ON stock_movements(product_id)")
        db.execSQL("CREATE INDEX idx_journal_source ON journal_entries(source,source_id)")
        db.execSQL("CREATE INDEX idx_cash_party_date ON cash_entries(party_id,created_at)")
    }
    override fun onConfigure(db: SQLiteDatabase) { super.onConfigure(db); db.setForeignKeyConstraintsEnabled(true) }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE cash_entries ADD COLUMN party_id INTEGER")
            db.execSQL("ALTER TABLE cash_entries ADD COLUMN party_type TEXT")

            // Link historical invoice payments to the invoice account.
            db.execSQL("""
                UPDATE cash_entries
                SET party_id = (
                    SELECT i.party_id FROM invoices i
                    WHERE i.id = cash_entries.source_id
                ),
                party_type = (
                    SELECT p.type
                    FROM invoices i JOIN parties p ON p.id = i.party_id
                    WHERE i.id = cash_entries.source_id
                )
                WHERE source IN ('SALE','PURCHASE')
                  AND EXISTS (
                    SELECT 1 FROM invoices i
                    WHERE i.id = cash_entries.source_id
                      AND i.party_id IS NOT NULL
                  )
            """.trimIndent())

            // Historical settlement source_id stores the party id.
            db.execSQL("""
                UPDATE cash_entries
                SET party_id = source_id,
                    party_type = (
                        SELECT type FROM parties WHERE id = cash_entries.source_id
                    )
                WHERE source = 'SETTLEMENT'
                  AND EXISTS (
                    SELECT 1 FROM parties WHERE id = cash_entries.source_id
                  )
            """.trimIndent())

            db.execSQL("CREATE INDEX IF NOT EXISTS idx_cash_party_date ON cash_entries(party_id,created_at)")
        }
    }

    private fun now() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    private fun values(block: ContentValues.() -> Unit) = ContentValues().apply(block)
    private fun SQLiteDatabase.scalar(sql: String): Double = rawQuery(sql, null).use { if (it.moveToFirst()) it.getDouble(0) else 0.0 }

    fun products(): List<Product> = readableDatabase.rawQuery("SELECT id,name,sku,unit,cost,price,qty,min_qty FROM products WHERE active=1 ORDER BY name", null).use { c ->
        buildList { while (c.moveToNext()) add(Product(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getDouble(4),c.getDouble(5),c.getDouble(6),c.getDouble(7))) }
    }
    fun parties(type: String): List<Party> = readableDatabase.rawQuery("SELECT id,name,phone,balance FROM parties WHERE type=? ORDER BY name", arrayOf(type)).use { c ->
        buildList { while (c.moveToNext()) add(Party(c.getLong(0),c.getString(1),c.getString(2),c.getDouble(3))) }
    }
    fun invoices(type: String? = null): List<Invoice> {
        val sql = if (type == null) "SELECT i.id,i.number,i.type,COALESCE(p.name,''),pr.name,i.qty,i.unit_price,i.total,i.paid,i.created_at FROM invoices i LEFT JOIN parties p ON p.id=i.party_id JOIN products pr ON pr.id=i.product_id ORDER BY i.id DESC LIMIT 100" else "SELECT i.id,i.number,i.type,COALESCE(p.name,''),pr.name,i.qty,i.unit_price,i.total,i.paid,i.created_at FROM invoices i LEFT JOIN parties p ON p.id=i.party_id JOIN products pr ON pr.id=i.product_id WHERE i.type=? ORDER BY i.id DESC LIMIT 100"
        return readableDatabase.rawQuery(sql, if(type==null) null else arrayOf(type)).use { c -> buildList { while(c.moveToNext()) add(Invoice(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getDouble(5),c.getDouble(6),c.getDouble(7),c.getDouble(8),c.getString(9))) } }
    }
    fun cashEntries(): List<CashEntry> = readableDatabase.rawQuery("SELECT id,type,amount,note,created_at FROM cash_entries ORDER BY id DESC LIMIT 100", null).use { c -> buildList { while(c.moveToNext()) add(CashEntry(c.getLong(0),c.getString(1),c.getDouble(2),c.getString(3),c.getString(4))) } }
    fun journalEntries(): List<JournalEntry> = readableDatabase.rawQuery(
        "SELECT id,source,source_id,account,debit,credit,created_at FROM journal_entries ORDER BY id DESC LIMIT 150", null
    ).use { c ->
        buildList {
            while (c.moveToNext()) add(JournalEntry(
                c.getLong(0), c.getString(1), c.getLong(2), c.getString(3),
                c.getDouble(4), c.getDouble(5), c.getString(6)
            ))
        }
    }
    fun stockMovements(): List<StockMovement> = readableDatabase.rawQuery(
        "SELECT m.id,p.name,m.qty_change,m.unit_cost,m.source,m.created_at FROM stock_movements m JOIN products p ON p.id=m.product_id ORDER BY m.id DESC LIMIT 150", null
    ).use { c ->
        buildList {
            while (c.moveToNext()) add(StockMovement(
                c.getLong(0), c.getString(1), c.getDouble(2), c.getDouble(3),
                c.getString(4), c.getString(5)
            ))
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
        val rows = db.rawQuery("""
            SELECT created_at, description, kind, increase, decrease
            FROM (
                SELECT i.created_at AS created_at,
                       i.number AS description,
                       'INVOICE' AS kind,
                       i.total AS increase,
                       0.0 AS decrease,
                       i.id AS event_id,
                       0 AS event_order
                FROM invoices i
                WHERE i.party_id=? AND i.type=?

                UNION ALL

                SELECT c.created_at AS created_at,
                       c.note AS description,
                       'CASH' AS kind,
                       0.0 AS increase,
                       c.amount AS decrease,
                       c.id AS event_id,
                       1 AS event_order
                FROM cash_entries c
                WHERE c.party_id=? AND c.party_type=?
            )
            ORDER BY created_at ASC, event_order ASC, event_id ASC
        """.trimIndent(), arrayOf(
            partyId.toString(), invoiceType, partyId.toString(), partyType
        )).use { c ->
            buildList {
                var balance = 0.0
                while (c.moveToNext()) {
                    val increase = c.getDouble(3)
                    val decrease = c.getDouble(4)
                    balance += increase - decrease
                    add(
                        PartyStatementEntry(
                            c.getString(0),
                            c.getString(1),
                            c.getString(2),
                            increase,
                            decrease,
                            balance
                        )
                    )
                }
            }
        }
        return rows
    }

    fun dashboard(): Dashboard {
        val db = readableDatabase
        return Dashboard(db.scalar("SELECT COALESCE(SUM(qty*cost),0) FROM products WHERE active=1"), db.scalar("SELECT COALESCE(SUM(CASE WHEN type='IN' THEN amount ELSE -amount END),0) FROM cash_entries"), db.scalar("SELECT COALESCE(SUM(total),0) FROM invoices WHERE type='SALE' AND date(created_at)=date('now','localtime')"), db.scalar("SELECT COALESCE(SUM(balance),0) FROM parties WHERE type='CUSTOMER'"), db.scalar("SELECT COALESCE(SUM(balance),0) FROM parties WHERE type='SUPPLIER'"), db.scalar("SELECT COUNT(*) FROM products WHERE active=1 AND qty<=min_qty").toInt())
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
        val sales = total("SELECT COALESCE(SUM(total),0) FROM invoices WHERE type='SALE' AND date(created_at) BETWEEN date(?) AND date(?)")
        val purchases = total("SELECT COALESCE(SUM(total),0) FROM invoices WHERE type='PURCHASE' AND date(created_at) BETWEEN date(?) AND date(?)")
        val costOfSales = total("SELECT COALESCE(SUM(cost_total),0) FROM invoices WHERE type='SALE' AND date(created_at) BETWEEN date(?) AND date(?)")
        val expenses = total("SELECT COALESCE(SUM(amount),0) FROM cash_entries WHERE type='OUT' AND source='MANUAL' AND date(created_at) BETWEEN date(?) AND date(?)")
        val otherIncome = total("SELECT COALESCE(SUM(amount),0) FROM cash_entries WHERE type='IN' AND source='MANUAL' AND date(created_at) BETWEEN date(?) AND date(?)")
        val cashIn = total("SELECT COALESCE(SUM(amount),0) FROM cash_entries WHERE type='IN' AND date(created_at) BETWEEN date(?) AND date(?)")
        val cashOut = total("SELECT COALESCE(SUM(amount),0) FROM cash_entries WHERE type='OUT' AND date(created_at) BETWEEN date(?) AND date(?)")
        val debits = total("SELECT COALESCE(SUM(debit),0) FROM journal_entries WHERE date(created_at) BETWEEN date(?) AND date(?)")
        val credits = total("SELECT COALESCE(SUM(credit),0) FROM journal_entries WHERE date(created_at) BETWEEN date(?) AND date(?)")
        val invoiceCount = count("SELECT COUNT(*) FROM invoices WHERE date(created_at) BETWEEN date(?) AND date(?)")
        val cashCount = count("SELECT COUNT(*) FROM cash_entries WHERE date(created_at) BETWEEN date(?) AND date(?)")
        val customerDebt = db.scalar("SELECT COALESCE(SUM(balance),0) FROM parties WHERE type='CUSTOMER'")
        val supplierDebt = db.scalar("SELECT COALESCE(SUM(balance),0) FROM parties WHERE type='SUPPLIER'")
        val stockValue = db.scalar("SELECT COALESCE(SUM(qty*cost),0) FROM products WHERE active=1")
        val cashBalance = db.scalar("SELECT COALESCE(SUM(CASE WHEN type='IN' THEN amount ELSE -amount END),0) FROM cash_entries")
        return ReportSummary(
            sales, purchases, costOfSales, expenses, otherIncome,
            sales - costOfSales - expenses + otherIncome,
            cashIn, cashOut, cashBalance, stockValue, customerDebt,
            supplierDebt, debits, credits, invoiceCount, cashCount
        )
    }

    fun addProduct(name: String, sku: String, unit: String, cost: Double, price: Double, openingQty: Double, minQty: Double) {
        require(name.isNotBlank()); require(cost >= 0 && price >= 0 && openingQty >= 0 && minQty >= 0)
        writableDatabase.beginTransaction()
        try {
            val db=writableDatabase
            val cleanSku = sku.trim()
            if (cleanSku.isNotEmpty()) {
                db.rawQuery(
                    "SELECT id FROM products WHERE active=1 AND lower(sku)=lower(?) LIMIT 1",
                    arrayOf(cleanSku)
                ).use { c ->
                    if (c.moveToFirst()) error("هذا الباركود مسجل مسبقاً لصنف آخر")
                }
            }
            val id=db.insertOrThrow("products",null,values { put("name",name.trim());put("sku",cleanSku);put("unit",unit.trim().ifBlank { "حبة" });put("cost",cost);put("price",price);put("qty",openingQty);put("min_qty",minQty) })
            if(openingQty>0) {
                val stamp=now()
                db.insertOrThrow("stock_movements",null,values { put("product_id",id);put("qty_change",openingQty);put("unit_cost",cost);put("source","OPENING");put("source_id",id);put("created_at",stamp) })
                journal(db,"OPENING_STOCK",id,"INVENTORY",openingQty*cost,0.0,stamp)
                journal(db,"OPENING_STOCK",id,"OPENING_EQUITY",0.0,openingQty*cost,stamp)
            }
            db.setTransactionSuccessful()
        } finally { writableDatabase.endTransaction() }
    }
    fun addParty(name: String, phone: String, type: String) {
        require(name.isNotBlank()); require(type=="CUSTOMER" || type=="SUPPLIER")
        writableDatabase.insertOrThrow("parties",null,values { put("name",name.trim());put("phone",phone.trim());put("type",type) })
    }

    /** Creates one-line purchase/sale document with stock, party balance, cash and balanced journal rows. */
    fun createInvoice(type: String, partyId: Long?, productId: Long, qty: Double, unitPrice: Double, paid: Double): String {
        require(type=="SALE" || type=="PURCHASE"); require(qty>0 && unitPrice>=0 && paid>=0)
        var invoiceNumber = ""; val db=writableDatabase; db.beginTransaction()
        try {
            val p=db.rawQuery("SELECT cost,price,qty FROM products WHERE id=? AND active=1",arrayOf(productId.toString())).use { c -> if(!c.moveToFirst()) error("الصنف غير موجود"); Triple(c.getDouble(0),c.getDouble(1),c.getDouble(2)) }
            val customerOrSupplier = if(type=="SALE") "CUSTOMER" else "SUPPLIER"
            if(partyId!=null) db.rawQuery("SELECT id FROM parties WHERE id=? AND type=?",arrayOf(partyId.toString(),customerOrSupplier)).use { if(!it.moveToFirst()) error("الحساب المحدد غير صحيح") }
            if(partyId==null && paid+0.000001<qty*unitPrice) error("اختر حساب العميل أو المورد لتسجيل المبلغ الآجل")
            if(type=="SALE" && p.third<qty) error("الكمية المتاحة غير كافية؛ المتاح ${p.third}")
            val total=qty*unitPrice; if(paid>total+0.000001) error("المبلغ المدفوع أكبر من إجمالي الفاتورة")
            val costTotal=qty*p.first; val stamp=now(); val number=(if(type=="SALE") "S" else "P")+System.currentTimeMillis().toString(); invoiceNumber = number
            val id=db.insertOrThrow("invoices",null,values { put("number",number);put("type",type);if(partyId==null) putNull("party_id") else put("party_id",partyId);put("product_id",productId);put("qty",qty);put("unit_price",unitPrice);put("total",total);put("paid",paid);put("cost_total",costTotal);put("created_at",stamp) })
            val change=if(type=="PURCHASE") qty else -qty
            val newCost=if(type=="PURCHASE" && p.third+qty>0) ((p.third*p.first)+(qty*unitPrice))/(p.third+qty) else p.first
            db.update("products",values { put("qty",p.third+change);if(type=="PURCHASE") put("cost",newCost) },"id=?",arrayOf(productId.toString()))
            db.insertOrThrow("stock_movements",null,values { put("product_id",productId);put("qty_change",change);put("unit_cost",if(type=="PURCHASE") unitPrice else p.first);put("source",type);put("source_id",id);put("created_at",stamp) })
            if(partyId!=null) db.execSQL("UPDATE parties SET balance=balance+? WHERE id=?",arrayOf(total-paid,partyId))
            if(paid>0) db.insertOrThrow("cash_entries",null,values {
                put("type",if(type=="SALE") "IN" else "OUT")
                put("amount",paid)
                put("note",if(type=="SALE") "تحصيل فاتورة $number" else "سداد فاتورة $number")
                put("source",type)
                put("source_id",id)
                put("created_at",stamp)
                if(partyId != null) {
                    put("party_id",partyId)
                    put("party_type",customerOrSupplier)
                }
            })
            if(type=="PURCHASE") {
                journal(db,"INVOICE_PURCHASE",id,"INVENTORY",total,0.0,stamp); journal(db,"INVOICE_PURCHASE",id,"CASH",0.0,paid,stamp); journal(db,"INVOICE_PURCHASE",id,"SUPPLIERS_PAYABLE",0.0,total-paid,stamp)
            } else {
                journal(db,"INVOICE_SALE",id,"CASH",paid,0.0,stamp); journal(db,"INVOICE_SALE",id,"CUSTOMERS_RECEIVABLE",total-paid,0.0,stamp); journal(db,"INVOICE_SALE",id,"SALES_REVENUE",0.0,total,stamp)
                journal(db,"INVOICE_SALE",id,"COST_OF_GOODS_SOLD",costTotal,0.0,stamp); journal(db,"INVOICE_SALE",id,"INVENTORY",0.0,costTotal,stamp)
            }
            assertBalanced(db, if(type=="SALE") "INVOICE_SALE" else "INVOICE_PURCHASE", id)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return invoiceNumber
    }
    private fun journal(db: SQLiteDatabase, source: String, id: Long, account: String, debit: Double, credit: Double, stamp: String) {
        if(debit==0.0 && credit==0.0) return
        db.insertOrThrow("journal_entries",null,values { put("source",source);put("source_id",id);put("account",account);put("debit",debit);put("credit",credit);put("created_at",stamp) })
    }
    fun settleParty(partyId: Long, amount: Double) {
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
            partyId = partyId
        )
    }

    private fun assertBalanced(db: SQLiteDatabase, source: String, id: Long) {
        val totals=db.rawQuery("SELECT COALESCE(SUM(debit),0),COALESCE(SUM(credit),0) FROM journal_entries WHERE source=? AND source_id=?",arrayOf(source,id.toString())).use { c -> c.moveToFirst(); Pair(c.getDouble(0),c.getDouble(1)) }
        check(kotlin.math.abs(totals.first-totals.second)<0.000001) { "القيد المحاسبي غير متوازن" }
    }
    fun addCash(type: String, amount: Double, note: String, partyId: Long? = null) {
        require((type=="IN" || type=="OUT") && amount>0 && note.isNotBlank())
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stamp = now()
            var partyType: String? = null

            if (partyId != null) {
                val party = db.rawQuery(
                    "SELECT type,balance FROM parties WHERE id=?",
                    arrayOf(partyId.toString())
                ).use { c ->
                    if (!c.moveToFirst()) error("الحساب غير موجود")
                    Pair(c.getString(0), c.getDouble(1))
                }

                val expectedType = if (type == "IN") "CUSTOMER" else "SUPPLIER"
                if (party.first != expectedType) {
                    error(if (type == "IN") "سند القبض يجب أن يرتبط بعميل" else "سند الصرف يجب أن يرتبط بمورد")
                }
                if (amount > party.second + 0.000001) {
                    error("المبلغ أكبر من الرصيد المستحق")
                }
                partyType = party.first
                db.execSQL(
                    "UPDATE parties SET balance=balance-? WHERE id=?",
                    arrayOf(amount, partyId)
                )
            }

            val id = db.insertOrThrow("cash_entries", null, values {
                put("type", type)
                put("amount", amount)
                put("note", note.trim())
                put("source", if (partyId == null) "MANUAL" else "SETTLEMENT")
                put("source_id", if (partyId == null) 0 else partyId)
                put("created_at", stamp)
                if (partyId != null) {
                    put("party_id", partyId)
                    put("party_type", partyType)
                }
            })

            if (partyId != null && partyType == "CUSTOMER") {
                journal(db, "CASH_MANUAL", id, "CASH", amount, 0.0, stamp)
                journal(db, "CASH_MANUAL", id, "CUSTOMERS_RECEIVABLE", 0.0, amount, stamp)
            } else if (partyId != null && partyType == "SUPPLIER") {
                journal(db, "CASH_MANUAL", id, "SUPPLIERS_PAYABLE", amount, 0.0, stamp)
                journal(db, "CASH_MANUAL", id, "CASH", 0.0, amount, stamp)
            } else {
                journal(db, "CASH_MANUAL", id, if(type=="IN") "CASH" else "EXPENSE", amount, 0.0, stamp)
                journal(db, "CASH_MANUAL", id, if(type=="IN") "OTHER_INCOME" else "CASH", 0.0, amount, stamp)
            }

            assertBalanced(db, "CASH_MANUAL", id)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
    }

data class Product(val id:Long,val name:String,val sku:String,val unit:String,val cost:Double,val price:Double,val qty:Double,val minQty:Double)
data class Party(val id:Long,val name:String,val phone:String,val balance:Double)
data class Invoice(val id:Long,val number:String,val type:String,val party:String,val product:String,val qty:Double,val unitPrice:Double,val total:Double,val paid:Double,val date:String)
data class CashEntry(val id:Long,val type:String,val amount:Double,val note:String,val date:String)
data class JournalEntry(val id:Long,val source:String,val sourceId:Long,val account:String,val debit:Double,val credit:Double,val date:String)
data class StockMovement(val id:Long,val product:String,val qtyChange:Double,val unitCost:Double,val source:String,val date:String)
data class PartyStatementEntry(val date:String,val description:String,val kind:String,val increase:Double,val decrease:Double,val balance:Double)
data class Dashboard(val stockValue:Double,val cash:Double,val todaySales:Double,val customerDebt:Double,val supplierDebt:Double,val lowStock:Int)
data class ReportSummary(
    val sales: Double, val purchases: Double, val costOfSales: Double,
    val expenses: Double, val otherIncome: Double, val netProfit: Double,
    val cashIn: Double, val cashOut: Double, val cashBalance: Double,
    val stockValue: Double, val customerDebt: Double, val supplierDebt: Double,
    val journalDebits: Double, val journalCredits: Double,
    val invoiceCount: Int, val cashCount: Int
)
