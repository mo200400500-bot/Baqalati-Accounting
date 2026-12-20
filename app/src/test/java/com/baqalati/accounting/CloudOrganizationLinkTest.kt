package com.baqalati.accounting

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CloudOrganizationLinkTest {
    private lateinit var helper: BaqalatiDatabase

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("baqalati.db")
        helper = BaqalatiDatabase(context)
        helper.writableDatabase
    }

    @After fun tearDown() { helper.close() }

    @Test fun freshDatabaseIsNotCloudLinkedAndPendingEventsAreReboundAtomically() {
        val db = helper.writableDatabase
        val localPlaceholder = helper.organizationUuid()
        assertTrue(localPlaceholder.isNotBlank())
        assertFalse(helper.isCloudLinked())

        db.execSQL("INSERT INTO products(name) VALUES('صنف محلي')")
        assertEquals(1, db.rawQuery("SELECT COUNT(*) FROM sync_outbox WHERE organization_uuid=? AND status='PENDING'", arrayOf(localPlaceholder)).use { it.moveToFirst(); it.getInt(0) })

        val cloudOrg = "11111111-2222-4333-8444-555555555555"
        helper.setOrganizationProfile(cloudOrg, "متجر الاختبار")

        assertTrue(helper.isCloudLinked())
        assertEquals(cloudOrg, helper.organizationUuid())
        assertEquals(1, db.rawQuery("SELECT COUNT(*) FROM sync_outbox WHERE organization_uuid=? AND status='PENDING'", arrayOf(cloudOrg)).use { it.moveToFirst(); it.getInt(0) })
        assertEquals(0, db.rawQuery("SELECT COUNT(*) FROM sync_outbox WHERE organization_uuid=? AND status='PENDING'", arrayOf(localPlaceholder)).use { it.moveToFirst(); it.getInt(0) })
    }

    @Test fun confirmedCloudLinkCannotBeMovedToAnotherOrganization() {
        val first = "11111111-2222-4333-8444-555555555555"
        val second = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"
        helper.setOrganizationProfile(first, "الأولى")
        assertThrows(IllegalArgumentException::class.java) {
            helper.setOrganizationProfile(second, "الثانية")
        }
        assertEquals(first, helper.organizationUuid())
    }

    @Test fun modifiedDefaultCurrencyPreventsJoiningAnExistingOrganization() {
        assertFalse(helper.hasLocalBusinessData())
        helper.writableDatabase.execSQL("UPDATE currencies SET rate_to_yer=999 WHERE code='USD'")
        assertTrue(helper.hasLocalBusinessData())
    }

    @Test fun additionalCustomCurrencyPreventsJoiningAnExistingOrganization() {
        assertFalse(helper.hasLocalBusinessData())
        helper.writableDatabase.execSQL(
            "INSERT INTO currencies(code,name,rate_to_yer,active) VALUES('EUR','يورو',600,1)"
        )
        assertTrue(helper.hasLocalBusinessData())
    }
}
