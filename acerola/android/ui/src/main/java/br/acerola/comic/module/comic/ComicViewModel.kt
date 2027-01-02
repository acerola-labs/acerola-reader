package br.acerola.comic.module.comic

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.acerola.comic.config.preference.ChapterPerPagePreference
import br.acerola.comic.config.preference.ChapterSortPreference
import br.acerola.comic.config.preference.VolumeViewPreference
import br.acerola.comic.config.preference.types.ChapterPageSizeType
import br.acerola.comic.config.preference.types.VolumeViewType
import br.acerola.comic.config.preference.types.sort.ChapterSortPreferenceData
import br.acerola.comic.config.preference.types.sort.ChapterSortType
import br.acerola.comic.config.preference.types.sort.SortDirection
import br.acerola.comic.dto.ChapterDto
import br.acerola.comic.dto.ComicDto
import br.acerola.comic.dto.archive.ChapterFileDto
import br.acerola.comic.dto.archive.ChapterPageDto
import br.acerola.comic.dto.archive.ComicDirectoryDto
import br.acerola.comic.dto.archive.VolumeChapterGroupDto
import br.acerola.comic.dto.history.ReadingHistoryDto
import br.acerola.comic.dto.metadata.comic.ComicMetadataDto
import br.acerola.comic.error.UserMessage
import br.acerola.comic.logging.AcerolaLogger
import br.acerola.comic.logging.LogSource
import br.acerola.comic.module.main.sync.state.PairedPeer
import br.acerola.comic.service.SyncDirection
import br.acerola.comic.service.cache.ChapterCacheHandler
import br.acerola.comic.service.network.event.P2pEvent
import br.acerola.comic.service.network.event.P2pEventBus
import br.acerola.comic.type.UiText
import br.acerola.comic.ui.R
import br.acerola.comic.usecase.DirectoryCase
import br.acerola.comic.usecase.MangadexCase
import br.acerola.comic.usecase.chapter.ObserveChaptersUseCase
import br.acerola.comic.usecase.chapter.ObserveCombinedChaptersUseCase
import br.acerola.comic.usecase.chapter.ObserveVolumeChaptersUseCase
import br.acerola.comic.usecase.comic.ObserveLibraryUseCase
import br.acerola.comic.usecase.history.ObserveComicHistoryUseCase
import br.acerola.comic.usecase.history.TrackReadingProgressUseCase
import br.acerola.comic.usecase.metadata.ManageCategoriesUseCase
import br.acerola.comic.usecase.metadata.cover.ExtractAllVolumeCoversUseCase
import br.acerola.comic.usecase.metadata.cover.ExtractVolumeCoverUseCase
import br.acerola.comic.usecase.network.P2pUseCase
import br.acerola.comic.usecase.network.SyncComicWithPeerUseCase
import br.acerola.comic.usecase.network.SyncWithPeerResult
import br.acerola.comic.usecase.network.history.SyncHistoryEntryWithPeerUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ComicViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val observeComicHistoryUseCase: ObserveComicHistoryUseCase,
        private val trackReadingProgressUseCase: TrackReadingProgressUseCase,
        @param:MangadexCase private val mangadexObserve: ObserveLibraryUseCase<ComicMetadataDto>,
        @param:DirectoryCase private val directoryObserve: ObserveLibraryUseCase<ComicDirectoryDto>,
        private val observeChaptersUseCase: ObserveCombinedChaptersUseCase,
        @param:DirectoryCase private val observeAllChaptersUseCase: ObserveChaptersUseCase<ChapterPageDto>,
        @param:DirectoryCase private val directoryObserveVolumeChapters: ObserveVolumeChaptersUseCase,
        private val manageCategoriesUseCase: ManageCategoriesUseCase,
        private val extractVolumeCoverUseCase: ExtractVolumeCoverUseCase,
        private val extractAllVolumeCoversUseCase: ExtractAllVolumeCoversUseCase,
        private val cacheHandler: ChapterCacheHandler,
        private val p2pUseCase: P2pUseCase,
        private val syncComicWithPeerUseCase: SyncComicWithPeerUseCase,
        private val syncHistoryEntryWithPeerUseCase: SyncHistoryEntryWithPeerUseCase,
        private val p2pEventBus: P2pEventBus,
    ) : ViewModel() {
        private val selectedDirectoryId = MutableStateFlow<Long?>(null)
        private val selectedComicId = MutableStateFlow<Long?>(null)

        private val _selectedChapterPerPage = MutableStateFlow(ChapterPageSizeType.SHORT)
        val selectedChapterPerPage: StateFlow<ChapterPageSizeType> = _selectedChapterPerPage.asStateFlow()

        private val _chapterSortSettings = MutableStateFlow(ChapterSortPreferenceData(ChapterSortType.NUMBER, SortDirection.ASCENDING))
        val chapterSortSettings: StateFlow<ChapterSortPreferenceData> = _chapterSortSettings.asStateFlow()

        private val _currentPage = MutableStateFlow(0)
        val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

        private val _volumeViewMode = MutableStateFlow(VolumeViewType.CHAPTER)
        val volumeViewMode: StateFlow<VolumeViewType> = _volumeViewMode.asStateFlow()

        private val _activeVolumeId = MutableStateFlow<Long?>(null)
        val activeVolumeId: StateFlow<Long?> = _activeVolumeId.asStateFlow()

        private val _volumeSectionOverrides = MutableStateFlow<Map<Long, VolumeChapterGroupDto>>(emptyMap())
        val volumeSectionOverrides: StateFlow<Map<Long, VolumeChapterGroupDto>> = _volumeSectionOverrides.asStateFlow()

        private val _isLoadingMoreVolume = MutableStateFlow(false)
        val isLoadingMoreVolume: StateFlow<Boolean> = _isLoadingMoreVolume.asStateFlow()

        private val _isExtractingVolumeCovers = MutableStateFlow(false)
        val isExtractingVolumeCovers: StateFlow<Boolean> = _isExtractingVolumeCovers.asStateFlow()

        private val _pairedPeers = MutableStateFlow<List<PairedPeer>>(emptyList())
        val pairedPeers: StateFlow<List<PairedPeer>> = _pairedPeers.asStateFlow()

        /** `peerId` of an in-progress `acerola/sync-comic/1` session for this comic, or
         *  `null` if none. `null` is also the idle value — there's never more than one active
         *  peer sync session at a time on this screen (the Rust-side guard itself already prevents
         *  two simultaneous sessions to the same peer). */
        private val syncingPeerId = MutableStateFlow<String?>(null)
        val isSyncingWithPeer: StateFlow<Boolean> =
            syncingPeerId
                .map { it != null }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        private val _uiEvents = Channel<UserMessage>(capacity = Channel.BUFFERED)
        val uiEvents: Flow<UserMessage> = _uiEvents.receiveAsFlow()

        /** `peerId` of an in-progress `acerola/sync-history-entry/1` push (sending the
         *  selected chapter(s)), or `null` if none — same reasoning as
         *  `syncingPeerId`, but separate from it: they're different protocols (this one doesn't
         *  exchange files), so they can't share the same guard. */
        private val sendingChaptersPeerId = MutableStateFlow<String?>(null)
        val isSendingChaptersToPeer: StateFlow<Boolean> =
            sendingChaptersPeerId
                .map { it != null }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        /** `peerId` of an in-progress `acerola/sync-history-entry/1` push from the
         *  "sync progress" action — same reasoning as [sendingChaptersPeerId], but separate
         *  from it: that one uses the file protocol ([syncComicWithPeerUseCase]), this one uses
         *  [syncHistoryEntryWithPeerUseCase] and completes on the `HistoryEntrySync*` events. */
        private val sendingHistoryPeerId = MutableStateFlow<String?>(null)
        val isSendingHistoryToPeer: StateFlow<Boolean> =
            sendingHistoryPeerId
                .map { it != null }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        private val _selectedChapterSorts = MutableStateFlow<Set<String>>(emptySet())
        val selectedChapterSorts: StateFlow<Set<String>> = _selectedChapterSorts.asStateFlow()

        val comicIsIndexing: StateFlow<Boolean> =
            combine(
                directoryObserve.isIndexing,
                mangadexObserve.isIndexing,
            ) { directoryIndexing, remoteInfoIndexing ->
                directoryIndexing || remoteInfoIndexing
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        val chapterIsIndexing: StateFlow<Boolean> =
            observeChaptersUseCase.isIndexing
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

        val comicProgress: StateFlow<Int> =
            combine(
                directoryObserve.isIndexing,
                directoryObserve.progress,
                mangadexObserve.isIndexing,
                mangadexObserve.progress,
            ) { directoryBusy, directoryProg, remoteInfoBusy, remoteInfoProg ->
                when {
                    directoryBusy && directoryProg != -1 -> directoryProg
                    remoteInfoBusy && remoteInfoProg != -1 -> remoteInfoProg
                    else -> -1
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), -1)

        val chapterProgress: StateFlow<Int> =
            observeChaptersUseCase.progress
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), -1)

        @OptIn(ExperimentalCoroutinesApi::class)
        val comic: StateFlow<ComicDto?> =
            combine(
                selectedDirectoryId,
                selectedComicId,
                directoryObserve(),
                mangadexObserve(),
                selectedDirectoryId.flatMapLatest { id ->
                    if (id == null) flowOf(null) else manageCategoriesUseCase.getCategoryByComicId(id)
                },
            ) { folderId, remoteInfoId, directories, remoteInfos, category ->
                if (folderId == null) return@combine null
                val directory = directories.find { it.id == folderId } ?: return@combine null

                var remote = remoteInfos.find { it.comicDirectoryFk == folderId }
                if (remote == null && remoteInfoId != null) {
                    remote = remoteInfos.find { it.id == remoteInfoId }
                }
                if (remote == null) {
                    val normalizedName = directory.name.normalizeKey()
                    remote = remoteInfos.find { it.title.normalizeKey() == normalizedName }
                }

                ComicDto(directory = directory, remoteInfo = remote, category = category)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

        @OptIn(ExperimentalCoroutinesApi::class)
        val history: StateFlow<ReadingHistoryDto?> =
            selectedDirectoryId
                .flatMapLatest { id ->
                    if (id == null) flowOf(null) else observeComicHistoryUseCase.observeByComic(id)
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

        @OptIn(ExperimentalCoroutinesApi::class)
        val readChapters: StateFlow<List<String>> =
            selectedDirectoryId
                .flatMapLatest { id ->
                    if (id == null) flowOf(emptyList()) else observeComicHistoryUseCase.observeReadChapters(id)
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        @OptIn(ExperimentalCoroutinesApi::class)
        val allChapters: StateFlow<List<ChapterFileDto>> =
            combine(selectedDirectoryId, _chapterSortSettings) { id, sort -> id to sort }
                .flatMapLatest { (folderId, sort) ->
                    if (folderId == null) {
                        flowOf(emptyList())
                    } else {
                        observeAllChaptersUseCase
                            .observeByComic(folderId, sort.type.name, sort.direction == SortDirection.ASCENDING)
                            .map { it.items }
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        @OptIn(ExperimentalCoroutinesApi::class)
        val chapters: StateFlow<ChapterDto?> =
            combine(
                selectedDirectoryId,
                selectedComicId,
                _chapterSortSettings,
                _currentPage,
                _selectedChapterPerPage,
                _volumeViewMode,
                _volumeSectionOverrides,
            ) { params ->
                val folderId = params[0] as Long?
                val remoteId = params[1] as Long?
                val sort = params[2] as ChapterSortPreferenceData
                val page = params[3] as Int
                val pageSizeType = params[4] as ChapterPageSizeType
                var viewMode = params[5] as VolumeViewType

                @Suppress("UNCHECKED_CAST")
                val volumeOverrides = params[6] as Map<Long, VolumeChapterGroupDto>

                if (folderId == null) {
                    null
                } else {
                    ChapterParams(folderId, remoteId, sort, page, pageSizeType, viewMode, volumeOverrides)
                }
            }.flatMapLatest { params ->
                if (params == null) return@flatMapLatest flowOf(null)

                observeChaptersUseCase
                    .observeCombined(
                        comicId = params.folderId,
                        remoteId = params.remoteId,
                        sort = params.sort,
                        page = params.page,
                        pageSize = params.pageSizeType.key.toInt(),
                        viewMode = params.viewMode,
                        volumeOverrides = params.volumeOverrides,
                    ).map { dto ->
                        if (dto == null) return@map null

                        val comicName = comic.value?.directory?.name ?: "Unknown"
                        val viewMode = params.viewMode

                        AcerolaLogger.i(TAG, "Comic Loaded: $comicName", LogSource.VIEWMODEL)
                        AcerolaLogger.d(
                            TAG,
                            "Mode: ${dto.effectiveViewMode.name} | HasVolumeStructure: ${dto.hasVolumeStructure} | Sections: ${dto.archive.volumeSections.size}",
                            LogSource.VIEWMODEL,
                        )

                        if (dto.hasVolumeStructure) {
                            dto.archive.volumeSections.forEach { section ->
                                AcerolaLogger.v(
                                    TAG,
                                    "  > Volume: ${section.volume.name} | Chapters: ${section.items.size}/${section.totalChapters}",
                                    LogSource.VIEWMODEL,
                                )
                            }
                        } else {
                            AcerolaLogger.v(
                                TAG,
                                "  > Total Chapters: ${dto.archive.items.size}/${dto.archive.total}",
                                LogSource.VIEWMODEL,
                            )
                        }

                        dto
                    }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

        init {
            viewModelScope.launch {
                p2pEventBus.events.collect { event ->
                    when (event) {
                        is P2pEvent.FileSyncComplete -> {
                            if (event.peerId == syncingPeerId.value) syncingPeerId.value = null

                            // `sendSelectedChaptersToPeer` uses the same file protocol
                            // (`syncComicWithPeerUseCase`, not `syncHistoryEntryWithPeerUseCase`),
                            // so it completes on the same event — this used to listen to
                            // `HistoryEntrySyncComplete`, which this flow never fires, and the
                            // chapter icon's loading stayed stuck forever.
                            if (event.peerId == sendingChaptersPeerId.value) {
                                sendingChaptersPeerId.value = null
                                _uiEvents.send(
                                    UserMessage.Raw(
                                        UiText.StringResource(R.string.message_send_chapters_peer_success),
                                        isSuccess = true,
                                    ),
                                )
                            }
                        }

                        is P2pEvent.FileSyncChapterFailed -> {
                            // Empty comic/chapter = failure of the whole session, not of one chapter
                            // (see protocol::files::mod.rs::run_and_report_scoped).
                            val isSessionFailure = event.comicName.isEmpty() && event.chapter.isEmpty()
                            if (!isSessionFailure) return@collect

                            if (event.peerId == syncingPeerId.value) {
                                syncingPeerId.value = null
                                _uiEvents.send(UserMessage.Raw(UiText.StringResource(R.string.error_sync_comic_peer_failed)))
                            }

                            if (event.peerId == sendingChaptersPeerId.value) {
                                sendingChaptersPeerId.value = null
                                // `event.error` is already a `SyncProtocolError` (e.g. `ComicNotFound`)
                                // when the wire `code` was recognized — shows the specific
                                // cause instead of the generic message whenever possible.
                                _uiEvents.send(
                                    event.error
                                        ?: UserMessage.Raw(UiText.StringResource(R.string.error_send_chapters_peer_failed)),
                                )
                            }
                        }

                        is P2pEvent.HistoryEntrySyncComplete -> {
                            if (event.peerId == sendingHistoryPeerId.value) {
                                sendingHistoryPeerId.value = null
                                _uiEvents.send(
                                    UserMessage.Raw(
                                        UiText.StringResource(R.string.message_send_history_peer_success),
                                        isSuccess = true,
                                    ),
                                )
                            }
                        }

                        is P2pEvent.HistoryEntrySyncError -> {
                            if (event.peerId == sendingHistoryPeerId.value) {
                                sendingHistoryPeerId.value = null
                                _uiEvents.send(
                                    event.error
                                        ?: UserMessage.Raw(UiText.StringResource(R.string.error_send_history_peer_failed)),
                                )
                            }
                        }

                        else -> {
                            Unit
                        }
                    }
                }
            }
        }

        fun init(
            folderId: Long,
            comicId: Long?,
        ) {
            AcerolaLogger.audit(
                TAG,
                "Initializing ComicScreen",
                LogSource.VIEWMODEL,
                mapOf("folderId" to folderId.toString(), "comicId" to comicId.toString()),
            )
            selectedDirectoryId.value = folderId
            selectedComicId.value = comicId
            _volumeSectionOverrides.value = emptyMap()
            _activeVolumeId.value = null
            _selectedChapterSorts.value = emptySet()

            viewModelScope.launch {
                ChapterPerPagePreference.chapterPerPageFlow(context).collect { size -> _selectedChapterPerPage.value = size }
            }
            viewModelScope.launch {
                ChapterSortPreference.sortFlow(context).collect { sort -> _chapterSortSettings.value = sort }
            }
            viewModelScope.launch {
                VolumeViewPreference.volumeViewFlow(context).collect { mode -> _volumeViewMode.value = mode }
            }
            viewModelScope.launch {
                comic.collect { comicDto ->
                    val newRemoteId = comicDto?.remoteInfo?.id
                    if (newRemoteId != null && newRemoteId != selectedComicId.value) {
                        AcerolaLogger.d(TAG, "Syncing remote ID: $newRemoteId", LogSource.VIEWMODEL)
                        selectedComicId.value = newRemoteId
                    }
                }
            }
        }

        fun updateChapterPerPage(size: ChapterPageSizeType) {
            if (_selectedChapterPerPage.value == size) return
            AcerolaLogger.d(TAG, "Changing chapter page size to: ${size.name}", LogSource.VIEWMODEL)
            _selectedChapterPerPage.value = size
            _currentPage.value = 0
            _volumeSectionOverrides.value = emptyMap()
            viewModelScope.launch { ChapterPerPagePreference.saveChapterPerPage(context, size) }
        }

        fun updateChapterSort(sort: ChapterSortPreferenceData) {
            _activeVolumeId.value = null
            _chapterSortSettings.value = sort
            _currentPage.value = 0
            _volumeSectionOverrides.value = emptyMap()
            viewModelScope.launch { ChapterSortPreference.saveSort(context, sort) }
        }

        fun loadMoreChapters() {
            val current = _currentPage.value
            val total = chapters.value?.archive?.total ?: 0
            val pageSize = _selectedChapterPerPage.value.key.toInt()
            val totalPages = if (total == 0) 0 else kotlin.math.ceil(total.toDouble() / pageSize).toInt()

            if (current < totalPages - 1) {
                AcerolaLogger.d(TAG, "Loading next chapter page: ${current + 1}", LogSource.VIEWMODEL)
                _currentPage.value = current + 1
            }
        }

        fun updateVolumeViewMode(mode: VolumeViewType) {
            _volumeViewMode.value = mode
            _activeVolumeId.value = null
            _currentPage.value = 0
            _volumeSectionOverrides.value = emptyMap()
            viewModelScope.launch { VolumeViewPreference.saveVolumeView(context, mode) }
        }

        fun setActiveVolume(volumeId: Long?) {
            val previousId = _activeVolumeId.value
            if (previousId != null && previousId != volumeId) {
                _volumeSectionOverrides.value -= previousId
            }
            _activeVolumeId.value = volumeId
        }

        fun loadVolumeChaptersPage(
            volumeId: Long,
            page: Int,
        ) {
            if (_isLoadingMoreVolume.value) return
            val comicId = selectedDirectoryId.value ?: return
            val currentSection =
                chapters.value
                    ?.archive
                    ?.volumeSections
                    ?.firstOrNull { it.volume.id == volumeId } ?: return
            val pageSize = _selectedChapterPerPage.value.key.toInt()

            viewModelScope.launch {
                _isLoadingMoreVolume.value = true
                try {
                    val pageItems =
                        directoryObserveVolumeChapters.loadVolumePage(
                            comicId = comicId,
                            volumeId = volumeId,
                            offset = page * pageSize,
                            pageSize = pageSize,
                            sortType = _chapterSortSettings.value.type.name,
                            isAscending = _chapterSortSettings.value.direction == SortDirection.ASCENDING,
                        )

                    val newItems = (currentSection.items + pageItems).distinctBy { it.id }

                    _volumeSectionOverrides.value += (
                        volumeId to
                            currentSection.copy(
                                items = newItems,
                                loadedCount = newItems.size,
                                hasMore = newItems.size < currentSection.totalChapters,
                                currentPage = page,
                            )
                    )
                } finally {
                    _isLoadingMoreVolume.value = false
                }
            }
        }

        fun loadPageAsync(page: Int) {
            if (page <= _currentPage.value) return
            AcerolaLogger.d(TAG, "Loading chapter list page: $page", LogSource.VIEWMODEL)
            _currentPage.value = page
        }

        fun toggleChapterReadStatus(chapterSort: String) {
            val comicId = selectedDirectoryId.value ?: return
            val isRead = readChapters.value.contains(chapterSort)
            val chapterId =
                chapters.value
                    ?.archive
                    ?.items
                    ?.find { it.chapterSort == chapterSort }
                    ?.id

            AcerolaLogger.audit(
                TAG,
                "Toggling chapter read status",
                LogSource.VIEWMODEL,
                mapOf("chapterSort" to chapterSort, "newStatus" to (!isRead).toString()),
            )
            viewModelScope.launch {
                trackReadingProgressUseCase.toggleReadStatus(comicId, chapterSort, isRead, chapterId)
                if (!isRead) {
                    trackReadingProgressUseCase.saveProgress(
                        ReadingHistoryDto(
                            comicDirectoryId = comicId,
                            chapterArchiveId = chapterId,
                            chapterSort = chapterSort,
                            lastPage = 0,
                            isCompleted = true,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
        }

        fun toggleChapterSelection(chapterSort: String) {
            _selectedChapterSorts.value =
                if (_selectedChapterSorts.value.contains(chapterSort)) {
                    _selectedChapterSorts.value - chapterSort
                } else {
                    _selectedChapterSorts.value + chapterSort
                }
        }

        fun selectAllChapters(allSorts: List<String>) {
            _selectedChapterSorts.value = allSorts.toSet()
        }

        fun clearChapterSelection() {
            _selectedChapterSorts.value = emptySet()
        }

        fun markSelectedChaptersReadStatus(markAsRead: Boolean) {
            val comicId = selectedDirectoryId.value ?: return
            val sortsToUpdate = _selectedChapterSorts.value
            val chapterItems = allChapters.value

            AcerolaLogger.audit(
                TAG,
                "Marking selected chapters read status",
                LogSource.VIEWMODEL,
                mapOf("count" to sortsToUpdate.size.toString(), "markAsRead" to markAsRead.toString()),
            )

            viewModelScope.launch {
                var lastMarkedSort: String? = null
                var lastMarkedChapterId: Long? = null

                chapterItems
                    .filter { sortsToUpdate.contains(it.chapterSort) }
                    .forEach { chapterItem ->
                        if (markAsRead) {
                            trackReadingProgressUseCase.markChapterAsRead(comicId, chapterItem.chapterSort, chapterItem.id)
                            lastMarkedSort = chapterItem.chapterSort
                            lastMarkedChapterId = chapterItem.id
                        } else {
                            trackReadingProgressUseCase.unmarkChapterAsRead(comicId, chapterItem.chapterSort)
                        }
                    }

                lastMarkedSort?.let { chapterSort ->
                    trackReadingProgressUseCase.saveProgress(
                        ReadingHistoryDto(
                            comicDirectoryId = comicId,
                            chapterArchiveId = lastMarkedChapterId,
                            chapterSort = chapterSort,
                            lastPage = 0,
                            isCompleted = true,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
                clearChapterSelection()
            }
        }

        fun extractVolumeCover(volumeId: Long) {
            val comicId = selectedDirectoryId.value ?: return
            viewModelScope.launch {
                extractVolumeCoverUseCase(comicId, volumeId).fold(
                    ifLeft = { error ->
                        AcerolaLogger.e(TAG, "Failed to extract volume cover: $error", LogSource.VIEWMODEL)
                        _uiEvents.send(UserMessage.Raw(UiText.StringResource(R.string.message_path_not_found)))
                    },
                    ifRight = {
                        AcerolaLogger.i(TAG, "Successfully extracted volume cover for volume $volumeId", LogSource.VIEWMODEL)
                        cacheHandler.clear()
                    },
                )
            }
        }

        fun extractAllVolumeCovers() {
            val comicId = selectedDirectoryId.value ?: return
            viewModelScope.launch {
                _isExtractingVolumeCovers.value = true
                try {
                    extractAllVolumeCoversUseCase(comicId).fold(
                        ifLeft = { error ->
                            AcerolaLogger.e(TAG, "Failed to extract some volume covers: $error", LogSource.VIEWMODEL)
                            _uiEvents.send(UserMessage.Raw(UiText.StringResource(R.string.message_path_not_found)))
                        },
                        ifRight = {
                            AcerolaLogger.i(TAG, "Successfully extracted all volume covers", LogSource.VIEWMODEL)
                            cacheHandler.clear()
                        },
                    )
                } finally {
                    _isExtractingVolumeCovers.value = false
                }
            }
        }

        /** Loads the paired peers for `PeerPickerSheet` — on demand (not reactive), since
         *  this list is only relevant while the sheet is open. `deviceName` already comes
         *  resolved from `getPairedPeers()` (via the persistent `known_peers()` on the native side). */
        fun loadPairedPeers() {
            viewModelScope.launch(Dispatchers.IO) {
                _pairedPeers.value = p2pUseCase.getPairedPeers().map { PairedPeer(peerId = it.id, deviceName = it.deviceName) }
            }
        }

        fun syncWithPeer(
            peerId: String,
            direction: SyncDirection,
        ) {
            val comicName = comic.value?.directory?.name ?: return

            AcerolaLogger.audit(
                TAG,
                "Syncing comic with peer",
                LogSource.VIEWMODEL,
                mapOf("peerId" to peerId, "comicName" to comicName, "direction" to direction.name),
            )

            viewModelScope.launch(Dispatchers.IO) {
                when (syncComicWithPeerUseCase(peerId, comicName, direction)) {
                    SyncWithPeerResult.NOT_PAIRED -> {
                        _uiEvents.send(UserMessage.Raw(UiText.StringResource(R.string.error_sync_comic_peer_not_paired)))
                    }

                    SyncWithPeerResult.DECLINED_MOBILE_DATA -> {
                        Unit
                    }

                    SyncWithPeerResult.STARTED -> {
                        syncingPeerId.value = peerId
                    }
                }
            }
        }

        /** Sends the FILE(S) of the currently selected chapter(s) to a peer
         *  picked in `PeerPickerSheet` — same selection used by
         *  [markSelectedChaptersReadStatus], so it covers both a single chapter (selection of 1)
         *  and several at once. Uses [syncComicWithPeerUseCase] (not
         *  [syncHistoryEntryWithPeerUseCase]) scoped to those chapters: unlike the history push
         *  (only progress/"read"), this sends the actual `.cbz`/`.cbr` and creates the
         *  comic on the target if it doesn't exist there yet. Direction is always `PUSH`: the caller
         *  is sending to the peer, never pulling from it. The protocol scopes by chapter LABEL,
         *  not `chapterSort` — that's why it resolves via [allChapters] (already loaded in
         *  memory) before firing. */
        fun sendSelectedChaptersToPeer(peerId: String) {
            val comicName = comic.value?.directory?.name ?: return
            val chapterSorts = _selectedChapterSorts.value
            if (chapterSorts.isEmpty()) return

            val chapterNames = allChapters.value.filter { it.chapterSort in chapterSorts }.map { it.name }

            AcerolaLogger.audit(
                TAG,
                "Sending selected chapters to peer",
                LogSource.VIEWMODEL,
                mapOf("peerId" to peerId, "comicName" to comicName, "count" to chapterSorts.size.toString()),
            )

            viewModelScope.launch(Dispatchers.IO) {
                when (syncComicWithPeerUseCase(peerId, comicName, SyncDirection.PUSH, chapterNames)) {
                    SyncWithPeerResult.NOT_PAIRED -> {
                        _uiEvents.send(UserMessage.Raw(UiText.StringResource(R.string.error_send_chapters_peer_not_paired)))
                    }

                    SyncWithPeerResult.DECLINED_MOBILE_DATA -> {
                        Unit
                    }

                    SyncWithPeerResult.STARTED -> {
                        sendingChaptersPeerId.value = peerId
                        clearChapterSelection()
                    }
                }
            }
        }

        /** Syncs only the reading PROGRESS ("read" markers) of the currently selected
         *  chapter(s) to a peer picked in `PeerPickerSheet` — same selection
         *  used by [sendSelectedChaptersToPeer], but via `acerola/sync-history-entry/1`
         *  ([syncHistoryEntryWithPeerUseCase]) instead of the file protocol: it doesn't send the
         *  `.cbz`/`.cbr`, nor create the comic on the target if it doesn't exist there yet (see
         *  [br.acerola.comic.error.message.SyncProtocolError.ComicNotFound]). */
        fun sendSelectedChaptersHistoryToPeer(peerId: String) {
            val comicName = comic.value?.directory?.name ?: return
            val chapterSorts = _selectedChapterSorts.value
            if (chapterSorts.isEmpty()) return

            AcerolaLogger.audit(
                TAG,
                "Syncing reading progress with peer",
                LogSource.VIEWMODEL,
                mapOf("peerId" to peerId, "comicName" to comicName, "count" to chapterSorts.size.toString()),
            )

            viewModelScope.launch(Dispatchers.IO) {
                when (syncHistoryEntryWithPeerUseCase(peerId, comicName, chapterSorts.toList())) {
                    SyncWithPeerResult.NOT_PAIRED -> {
                        _uiEvents.send(UserMessage.Raw(UiText.StringResource(R.string.error_send_history_peer_not_paired)))
                    }

                    SyncWithPeerResult.DECLINED_MOBILE_DATA -> {
                        Unit
                    }

                    SyncWithPeerResult.STARTED -> {
                        sendingHistoryPeerId.value = peerId
                        clearChapterSelection()
                    }
                }
            }
        }

        private fun String.normalizeKey(): String = this.filter { it.isLetterOrDigit() }.lowercase()

        private data class ChapterParams(
            val folderId: Long,
            val remoteId: Long?,
            val sort: ChapterSortPreferenceData,
            val page: Int,
            val pageSizeType: ChapterPageSizeType,
            val viewMode: VolumeViewType,
            val volumeOverrides: Map<Long, VolumeChapterGroupDto>,
        )

        companion object {
            private const val TAG = "ComicViewModel"
        }
    }
