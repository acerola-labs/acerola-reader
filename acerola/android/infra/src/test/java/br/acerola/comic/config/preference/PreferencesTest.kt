package br.acerola.comic.config.preference

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import br.acerola.comic.config.preference.types.ChapterPageSizeType
import br.acerola.comic.config.preference.types.HomeLayoutType
import br.acerola.comic.config.preference.types.ReadingMode
import br.acerola.comic.config.preference.types.VolumeViewType
import br.acerola.comic.config.preference.types.sort.ChapterSortPreferenceData
import br.acerola.comic.config.preference.types.sort.ChapterSortType
import br.acerola.comic.config.preference.types.sort.ComicSortType
import br.acerola.comic.config.preference.types.sort.HomeSortPreference
import br.acerola.comic.config.preference.types.sort.SortDirection
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files

/**
 * Each `preferencesDataStore` delegate is a process wide singleton bound to the first context it sees,
 * so all tests share one directory and each preference object is used by a single test.
 * Robolectric provides the SDK level DataStore needs to replace its file on every write.
 */
@RunWith(RobolectricTestRunner::class)
class PreferencesTest {
    companion object {
        private val filesDir: File = Files.createTempDirectory("preferences-test").toFile()
    }

    private val context =
        mockk<Context>().also {
            every { it.applicationContext } returns it
            every { it.filesDir } returns filesDir
        }

    @Test
    fun `relay settings migrate the legacy keys`() =
        runBlocking {
            val job = Job()
            val legacy =
                PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
                    File(filesDir, "datastore/relay_prefs.preferences_pb")
                }
            legacy.edit { prefs ->
                prefs[stringPreferencesKey("relay_url_override")] = " https://old.example "
                prefs[stringSetPreferencesKey("iroh_relay_urls")] = setOf("https://iroh.example")
            }
            job.cancelAndJoin()

            val migrated = RelayPreference.currentRelaySettings(context)

            assertFalse(migrated.useIrohPublicNetwork)
            assertEquals(listOf("https://iroh.example", "https://old.example"), migrated.customRelayUrls.sorted())

            RelayPreference.setUseIrohPublicNetwork(context, true)
            RelayPreference.addCustomRelayUrl(context, "https://new.example")
            val added = RelayPreference.relaySettingsFlow(context).first()

            assertTrue(added.useIrohPublicNetwork)
            assertTrue("https://new.example" in added.customRelayUrls)
            assertTrue("https://iroh.example" in added.customRelayUrls)
            assertTrue("https://old.example" in added.customRelayUrls)

            added.customRelayUrls.forEach { RelayPreference.removeCustomRelayUrl(context, it) }

            assertTrue(RelayPreference.currentRelaySettings(context).customRelayUrls.isEmpty())
        }

    @Test
    fun `library folder can be saved and cleared`() =
        runBlocking {
            assertNull(ComicDirectoryPreference.folderUriFlow(context).first())

            ComicDirectoryPreference.saveFolderUri(context, "content://library")
            assertEquals("content://library", ComicDirectoryPreference.folderUriFlow(context).first())

            ComicDirectoryPreference.clearFolderUri(context)
            assertNull(ComicDirectoryPreference.folderUriFlow(context).first())

            assertFalse(ComicDirectoryPreference.tutorialShownFlow(context).first())
            ComicDirectoryPreference.setTutorialShown(context, true)
            assertTrue(ComicDirectoryPreference.tutorialShownFlow(context).first())
        }

    @Test
    fun `sort preferences keep type and direction`() =
        runBlocking {
            assertEquals(HomeSortPreference(ComicSortType.TITLE, SortDirection.ASCENDING), ComicSortPreference.sortFlow(context).first())
            val comicSort = HomeSortPreference(ComicSortType.LAST_UPDATE, SortDirection.DESCENDING)
            ComicSortPreference.saveSort(context, comicSort)
            assertEquals(comicSort, ComicSortPreference.sortFlow(context).first())

            val chapterSort = ChapterSortPreferenceData(ChapterSortType.LAST_UPDATE, SortDirection.DESCENDING)
            ChapterSortPreference.saveSort(context, chapterSort)
            assertEquals(chapterSort, ChapterSortPreference.sortFlow(context).first())
        }

    @Test
    fun `reading and layout choices are persisted`() =
        runBlocking {
            ReadingModePreference.saveReadingMode(context, ReadingMode.WEBTOON)
            HomeLayoutPreference.saveLayout(context, HomeLayoutType.GRID)
            ChapterPerPagePreference.saveChapterPerPage(context, ChapterPageSizeType.LARGE)

            assertEquals(ReadingMode.WEBTOON, ReadingModePreference.readingModeFlow(context).first())
            assertEquals(HomeLayoutType.GRID, HomeLayoutPreference.layoutFlow(context).first())
            assertEquals(ChapterPageSizeType.LARGE, ChapterPerPagePreference.chapterPerPageFlow(context).first())
        }

    @Test
    fun `volume view never resolves to the plain chapter view`() =
        runBlocking {
            VolumeViewPreference.saveVolumeView(context, VolumeViewType.CHAPTER)
            assertEquals(VolumeViewType.VOLUME, VolumeViewPreference.volumeViewFlow(context).first())

            VolumeViewPreference.saveVolumeView(context, VolumeViewType.COVER_VOLUME)
            assertEquals(VolumeViewType.COVER_VOLUME, VolumeViewPreference.volumeViewFlow(context).first())
        }

    @Test
    fun `flags start safe and can be changed`() =
        runBlocking {
            assertTrue(MetadataPreference.generateComicInfoFlow(context).first())
            assertFalse(HomeFilterPreference.showHiddenFlow(context).first())
            assertFalse(OnboardingPreference.isCompletedFlow(context).first())
            assertFalse(MobileDataSyncPreference.alwaysAllowFlow(context).first())

            MetadataPreference.saveGenerateComicInfo(context, false)
            MetadataPreference.saveMetadataLanguage(context, "en")
            HomeFilterPreference.saveShowHidden(context, true)
            OnboardingPreference.markCompleted(context)
            MobileDataSyncPreference.setAlwaysAllow(context, true)

            assertFalse(MetadataPreference.generateComicInfoFlow(context).first())
            assertEquals("en", MetadataPreference.metadataLanguageFlow(context).first())
            assertTrue(HomeFilterPreference.showHiddenFlow(context).first())
            assertTrue(OnboardingPreference.isCompletedFlow(context).first())
            assertTrue(MobileDataSyncPreference.alwaysAllowFlow(context).first())
        }

    @Test
    fun `device alias and peer nicknames are stored, trimmed and cleared`() =
        runBlocking {
            DeviceAliasPreference.saveAlias(context, "Tablet")
            assertEquals("Tablet", DeviceAliasPreference.deviceAliasFlow(context).first())

            PeerNicknamePreference.setNickname(context, "a", "  Phone ")
            PeerNicknamePreference.setNickname(context, "b", "Desk")
            assertEquals(mapOf("a" to "Phone", "b" to "Desk"), PeerNicknamePreference.nicknamesFlow(context).first())

            PeerNicknamePreference.setNickname(context, "a", "   ")
            PeerNicknamePreference.setNickname(context, "b", null)
            assertEquals(emptyMap<String, String>(), PeerNicknamePreference.nicknamesFlow(context).first())
        }
}
