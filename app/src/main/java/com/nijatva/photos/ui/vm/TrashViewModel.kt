package com.nijatva.photos.ui.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nijatva.photos.data.MediaItem
import com.nijatva.photos.data.PhotoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** A trash entry plus how many of its 30 retention days are left. */
data class TrashEntry(val item: MediaItem, val daysLeft: Int)

class TrashViewModel(private val repository: PhotoRepository) : ViewModel() {

    val items = MutableStateFlow<List<TrashEntry>>(emptyList())

    fun load() {
        viewModelScope.launch {
            val day = 24L * 60 * 60 * 1000
            items.value = repository.trashEntries().map { (item, trashedAt) ->
                val elapsedDays = (System.currentTimeMillis() - trashedAt) / day
                TrashEntry(item, (30 - elapsedDays).toInt().coerceAtLeast(0))
            }
        }
    }

    fun restore(mediaId: Long) {
        viewModelScope.launch {
            repository.restoreFromTrash(mediaId)
            items.value = items.value.filterNot { it.item.id == mediaId }
        }
    }

    /** Called after the file was permanently deleted from the MediaStore. */
    fun onDeletedForever(mediaId: Long) {
        viewModelScope.launch {
            repository.removeFromTrash(mediaId)
            items.value = items.value.filterNot { it.item.id == mediaId }
        }
    }
}

class CleanupViewModel(private val repository: PhotoRepository) : ViewModel() {

    val duplicateGroups = MutableStateFlow<List<List<MediaItem>>>(emptyList())
    val largeFiles = MutableStateFlow<List<MediaItem>>(emptyList())

    /** Groups of photos that look alike (perceptual hash). Filled on demand - it is slow. */
    val similarGroups = MutableStateFlow<List<List<MediaItem>>>(emptyList())
    val similarProgress = MutableStateFlow<Pair<Int, Int>?>(null)

    /** Photos that look out of focus. Filled on demand - hashing every thumbnail is slow. */
    val blurryPhotos = MutableStateFlow<List<MediaItem>>(emptyList())
    val blurryProgress = MutableStateFlow<Pair<Int, Int>?>(null)

    fun findBlurry() {
        if (blurryProgress.value != null) return
        viewModelScope.launch {
            blurryProgress.value = 0 to 0
            blurryPhotos.value = repository.blurryPhotos { done, total ->
                blurryProgress.value = done to total
            }
            blurryProgress.value = null
        }
    }

    fun findSimilar() {
        if (similarProgress.value != null) return
        viewModelScope.launch {
            similarProgress.value = 0 to 0
            similarGroups.value = repository.similarGroups { done, total ->
                similarProgress.value = done to total
            }
            similarProgress.value = null
        }
    }

    fun load() {
        viewModelScope.launch {
            duplicateGroups.value = repository.duplicateGroups()
            largeFiles.value = repository.largeFiles()
        }
    }

    fun trash(mediaId: Long) {
        viewModelScope.launch {
            repository.moveToTrash(mediaId)
            duplicateGroups.value = duplicateGroups.value
                .map { group -> group.filterNot { it.id == mediaId } }
                .filter { it.size > 1 }
            largeFiles.value = largeFiles.value.filterNot { it.id == mediaId }
            similarGroups.value = similarGroups.value
                .map { group -> group.filterNot { it.id == mediaId } }
                .filter { it.size > 1 }
            blurryPhotos.value = blurryPhotos.value.filterNot { it.id == mediaId }
        }
    }
}
