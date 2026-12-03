package com.kruzenlab.nexoracloud.ui.gallery

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kruzenlab.nexoracloud.data.cache.ThumbnailCacheManager
import com.kruzenlab.nexoracloud.data.cache.ThumbnailCacheStats
import com.kruzenlab.nexoracloud.data.local.FileCategory
import com.kruzenlab.nexoracloud.data.local.IndexedFileRecord
import com.kruzenlab.nexoracloud.data.local.LocalFileDatabase
import com.kruzenlab.nexoracloud.data.local.StorageSourceRecord
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class GalleryCategory(val label: String, val dbCategory: String?) {
    ALL_MEDIA("All Media", null),
    PHOTOS("Photos", FileCategory.IMAGE),
    VIDEOS("Videos", FileCategory.VIDEO),
    AUDIO("Audio", FileCategory.AUDIO),
    DOCUMENTS("Documents", FileCategory.DOCUMENT),
    OTHER("Other Files", FileCategory.OTHER)
}

enum class GalleryViewMode {
    GRID,
    LIST
}

data class TimelineHourBucket(
    val key: String,
    val hourLabel: String,
    val items: List<IndexedFileRecord>
)

data class TimelineDayBucket(
    val key: String,
    val dayLabel: String,
    val totalCount: Int,
    val hours: List<TimelineHourBucket>
)

data class TimelineMonthBucket(
    val key: String,
    val monthLabel: String,
    val totalCount: Int,
    val days: List<TimelineDayBucket>
)

data class TimelineYearBucket(
    val key: String,
    val yearLabel: String,
    val totalCount: Int,
    val months: List<TimelineMonthBucket>
)

data class GalleryUiState(
    val activeChatId: Long = LocalFileDatabase.CHAT_ID_SAVED_MESSAGES,
    val activeSource: StorageSourceRecord? = null,
    val category: GalleryCategory = GalleryCategory.ALL_MEDIA,
    val viewMode: GalleryViewMode = GalleryViewMode.GRID,
    val gridColumns: Int = 3,
    val timezoneLabel: String = "Asia/Jakarta",
    val smartTimelineEnabled: Boolean = true,
    val searchQuery: String = "",
    val items: List<IndexedFileRecord> = emptyList(),
    val timelineYears: List<TimelineYearBucket> = emptyList(),
    val cacheStats: ThumbnailCacheStats = ThumbnailCacheStats(0, 0L, ThumbnailCacheManager.DEFAULT_MAX_MB),
    val noticeMessage: String? = null
)

class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val db = LocalFileDatabase.get(application)

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            db.mutationTick.collect {
                refresh()
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val prev = _uiState.value
            val loaded = withContext(Dispatchers.IO) {
                val activeId = db.activeChatId()
                val activeSrc = db.listStorageSources().firstOrNull { it.chatId == activeId }
                val rawItems = if (prev.category == GalleryCategory.ALL_MEDIA) {
                    val media = db.listFilesForSmartGallery(activeId, null, prev.searchQuery)
                    media.filter { it.category == FileCategory.IMAGE || it.category == FileCategory.VIDEO }
                } else {
                    db.listFilesForSmartGallery(activeId, prev.category.dbCategory, prev.searchQuery)
                }
                val tzSetting = db.getSetting(LocalFileDatabase.SETTING_TIMEZONE_ID, "Asia/Jakarta").ifBlank { "Asia/Jakarta" }
                val activeZone = if (tzSetting == "DEVICE_LOCAL") TimeZone.getDefault() else TimeZone.getTimeZone(tzSetting)
                val zoneLabel = if (tzSetting == "DEVICE_LOCAL") activeZone.id else tzSetting
                val cols = when (db.getSetting(LocalFileDatabase.SETTING_GRID_DENSITY, "STANDARD")) {
                    "COMPACT" -> 4
                    "COMFORTABLE" -> 2
                    else -> 3
                }
                val timeline = buildSmartTimeline(rawItems, activeZone)
                val stats = ThumbnailCacheManager.stats(appContext, db)
                prev.copy(
                    activeChatId = activeId,
                    activeSource = activeSrc,
                    gridColumns = cols,
                    timezoneLabel = zoneLabel,
                    items = rawItems,
                    timelineYears = timeline,
                    cacheStats = stats
                )
            }
            _uiState.value = loaded
        }
    }

    fun selectCategory(category: GalleryCategory) {
        _uiState.update { it.copy(category = category) }
        refresh()
    }

    fun toggleViewMode() {
        _uiState.update {
            it.copy(viewMode = if (it.viewMode == GalleryViewMode.GRID) GalleryViewMode.LIST else GalleryViewMode.GRID)
        }
    }

    fun toggleSmartTimeline() {
        _uiState.update { it.copy(smartTimelineEnabled = !it.smartTimelineEnabled) }
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        refresh()
    }

    fun updateThumbnailCacheLimit(limitMb: Int) {
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) {
                ThumbnailCacheManager.setMaxLimitMb(appContext, db, limitMb)
                ThumbnailCacheManager.stats(appContext, db)
            }
            _uiState.update {
                it.copy(
                    cacheStats = stats,
                    noticeMessage = "Thumbnail cache limit set to ${stats.maxLimitMb} MB."
                )
            }
        }
    }

    fun clearThumbnailCache() {
        viewModelScope.launch {
            val (deleted, stats) = withContext(Dispatchers.IO) {
                val count = ThumbnailCacheManager.clearAll(appContext)
                count to ThumbnailCacheManager.stats(appContext, db)
            }
            _uiState.update {
                it.copy(
                    cacheStats = stats,
                    noticeMessage = "Cleared $deleted cached thumbnail(s)."
                )
            }
        }
    }

    fun clearNotice() {
        _uiState.update { it.copy(noticeMessage = null) }
    }

    /**
     * Groups records into Year -> Month -> Day -> Hour hierarchy using the configured timezone (Asia/Jakarta default).
     */
    private fun buildSmartTimeline(records: List<IndexedFileRecord>, zone: TimeZone): List<TimelineYearBucket> {
        if (records.isEmpty()) return emptyList()
        val monthFmt = SimpleDateFormat("MMMM yyyy", Locale.US).apply { timeZone = zone }
        val dayFmt = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.US).apply { timeZone = zone }
        val cal = Calendar.getInstance(zone)
        val shortTz = if (zone.id == "Asia/Jakarta") "WIB" else zone.getDisplayName(false, TimeZone.SHORT, Locale.US)

        data class KeyedRecord(
            val year: Int,
            val monthKey: String,
            val monthLabel: String,
            val dayKey: String,
            val dayLabel: String,
            val hour: Int,
            val record: IndexedFileRecord
        )

        val keyed = records.map { item ->
            val ts = (if (item.modifiedAtMs > 0L) item.modifiedAtMs else item.importedAtMs).coerceAtLeast(0L)
            cal.timeInMillis = ts
            val yr = cal.get(Calendar.YEAR)
            val mo = cal.get(Calendar.MONTH) + 1
            val dy = cal.get(Calendar.DAY_OF_MONTH)
            val hr = cal.get(Calendar.HOUR_OF_DAY)
            val d = Date(ts)
            KeyedRecord(
                year = yr,
                monthKey = String.format(Locale.US, "%04d-%02d", yr, mo),
                monthLabel = monthFmt.format(d),
                dayKey = String.format(Locale.US, "%04d-%02d-%02d", yr, mo, dy),
                dayLabel = dayFmt.format(d),
                hour = hr,
                record = item
            )
        }

        return keyed.groupBy { it.year }
            .entries
            .sortedByDescending { it.key }
            .map { (year, yearItems) ->
                val months = yearItems.groupBy { it.monthKey }
                    .entries
                    .sortedByDescending { it.key }
                    .map { (monthKey, monthItems) ->
                        val days = monthItems.groupBy { it.dayKey }
                            .entries
                            .sortedByDescending { it.key }
                            .map { (dayKey, dayItems) ->
                                val hours = dayItems.groupBy { it.hour }
                                    .entries
                                    .sortedByDescending { it.key }
                                    .map { (hour, hourItems) ->
                                        val hourLabel = String.format(Locale.US, "%02d:00 – %02d:59 %s", hour, hour, shortTz)
                                        TimelineHourBucket(
                                            key = "$dayKey-$hour",
                                            hourLabel = hourLabel,
                                            items = hourItems.map { it.record }
                                        )
                                    }
                                TimelineDayBucket(
                                    key = dayKey,
                                    dayLabel = dayItems.first().dayLabel,
                                    totalCount = dayItems.size,
                                    hours = hours
                                )
                            }
                        TimelineMonthBucket(
                            key = monthKey,
                            monthLabel = monthItems.first().monthLabel,
                            totalCount = monthItems.size,
                            days = days
                        )
                    }
                TimelineYearBucket(
                    key = year.toString(),
                    yearLabel = year.toString(),
                    totalCount = yearItems.size,
                    months = months
                )
            }
    }
}
