package com.togurumi.orcamento.costing

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.togurumi.orcamento.estimate.JoinType
import com.togurumi.orcamento.estimate.PartSetup
import com.togurumi.orcamento.estimate.StitchSample
import com.togurumi.orcamento.library.RecipeDatabase
import com.togurumi.orcamento.ui.parseDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CostingStoreTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), RecipeDatabase::class.java)
        .addCallback(SeedChenille).build()
    private val store = CostingStore(db)

    @After fun close() = db.close()

    @Test
    fun `saves asked for one after another land in that order`() = runBlocking {
        // As when every keystroke of "200" in a field is saved: the last value wins.
        val jobs = (1..200).map { n -> launch { store.savePartSetup("uid", "Braço#0", PartSetup(join = JoinType.SEWN, joinStitches = n)) } }
        jobs.forEach { it.join() }
        assertEquals(200, store.costing("uid").first().setups.getValue("Braço#0").joinStitches)
    }

    @Test
    fun `deleting a yarn takes its samples and takes it off every recipe`() = runBlocking {
        val bege = store.saveYarn(YarnRow(name = "Chenille", colour = "bege"))
        store.addSample(StitchSample(stitch = "SINGLE_CROCHET", yarnId = bege, seconds = BigDecimal("300"), grams = BigDecimal("2"), takenAt = 1))
        store.setDefaultYarn("uid", bege)
        store.savePartSetup("uid", "Orelha#0", PartSetup(yarnId = bege))
        store.deleteYarn(bege)
        val c = store.costing("uid").first()
        assertNull(c.defaultYarnId)
        assertNull(c.setups.getValue("Orelha#0").yarnId)
        assertTrue(store.samples.first().isEmpty())
        assertEquals(listOf("Chenille"), store.yarns.first().map { it.name })
    }

    @Test
    fun `an extra with a blank or wrong number is unpriced`() = runBlocking {
        store.saveExtra(ExtraRow(0, "uid", 0, "Olhos", "2", "0.75", "3"))
        store.saveExtra(ExtraRow(0, "uid", 1, "", "1", "", "3"))
        store.saveExtra(ExtraRow(0, "uid", 2, "Chaveiro", "1", "1,2,3", "3"))
        val c = store.costing("uid").first()
        assertEquals(listOf("Olhos"), c.extraItems.map { it.name })
        assertEquals(listOf("Material", "Chaveiro"), c.unpricedExtras)
    }

    @Test
    fun `sample dates are read strictly`() {
        assertTrue(parseDate("21/12/2026") != null)
        assertNull(parseDate("31/02/2026"))
        assertNull(parseDate("2026-12-21"))
        assertNull(parseDate(""))
    }
}
