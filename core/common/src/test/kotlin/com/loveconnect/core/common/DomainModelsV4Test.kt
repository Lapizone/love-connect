package com.loveconnect.core.common

import com.loveconnect.core.common.model.CustomThemeSpec
import com.loveconnect.core.common.model.PhotoFilterPreset
import com.loveconnect.core.common.model.PillPackType
import com.loveconnect.core.common.model.ProtectionMethod
import com.loveconnect.core.common.model.SfxSoundPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainModelsV4Test {

    @Test
    fun customThemeSpecDefaultsToSyncedWithPartner() {
        val spec = CustomThemeSpec()
        assertTrue("Theme changes should default to syncing live with partner", spec.syncedWithPartner)
        assertTrue(spec.wallpapers.isEmpty())
    }

    @Test
    fun compactLabelsFitNarrowMobileChipsWithoutTruncation() {
        ProtectionMethod.entries.forEach { method ->
            assertTrue(
                "ProtectionMethod.${method.name}.shortLabel '${method.shortLabel}' exceeds 8 chars",
                method.shortLabel.length <= 8,
            )
        }
        PillPackType.entries.forEach { pack ->
            assertTrue(
                "PillPackType.${pack.name}.shortLabel '${pack.shortLabel}' exceeds 8 chars",
                pack.shortLabel.length <= 8,
            )
        }
    }

    @Test
    fun cameraFiltersAndSoundPacksExposeUniqueIdentifiersAndLabels() {
        val ids = PhotoFilterPreset.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(PhotoFilterPreset.entries.size >= 7)
        assertTrue(SfxSoundPack.entries.contains(SfxSoundPack.SILENT))
    }
}
