package com.example.yingshizhuizong.ui.screens.shared

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.yingshizhuizong.YingshiApp
import com.example.yingshizhuizong.data.TmdbApi
import com.example.yingshizhuizong.data.entity.WatchItem
import com.example.yingshizhuizong.data.entity.WatchStatus
import com.example.yingshizhuizong.data.entity.WatchType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 分享链接打开时的页面状态 */
sealed interface SharedItemState {
    data object Loading : SharedItemState
    data class Ready(val item: TmdbApi.ExternalItem) : SharedItemState
    data class Unavailable(val message: String) : SharedItemState
}

/**
 * 分享链接打开、本地没有这部影片时的只读详情页。
 *
 * 链接里只带 TMDB id（不是本机数据库 id，本机 id 换设备后没有意义），
 * 打开时用 TMDB 拉取基础信息，并允许一键加入自己的看单。
 */
class SharedItemViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val repo = (application as YingshiApp).repository

    private val tmdbId: Int = savedStateHandle["tmdbId"] ?: 0
    private val type: WatchType = runCatching {
        WatchType.valueOf(savedStateHandle.get<String>("type") ?: "MOVIE")
    }.getOrDefault(WatchType.MOVIE)

    private val _state = MutableStateFlow<SharedItemState>(SharedItemState.Loading)
    val state: StateFlow<SharedItemState> = _state.asStateFlow()

    private val _added = MutableStateFlow(false)
    val added: StateFlow<Boolean> = _added.asStateFlow()

    /** 本地已有这部影片时的本地 id，用于「打开我的详情」 */
    private val _localId = MutableStateFlow<Long?>(null)
    val localId: StateFlow<Long?> = _localId.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = SharedItemState.Loading
            val local = repo.findByTmdbId(tmdbId)
            if (local != null) {
                _localId.value = local.id
                _added.value = true
            }
            val external = repo.fetchExternal(type, tmdbId)
            _state.value = if (external != null) {
                SharedItemState.Ready(external)
            } else {
                SharedItemState.Unavailable(
                    "无法获取这部影片的信息\n可能是网络访问不了 TMDB，或链接已失效"
                )
            }
        }
    }

    /** 加入看单；成功返回本地 id */
    fun addToWatchlist(onDone: (Long) -> Unit) {
        val item = (_state.value as? SharedItemState.Ready)?.item ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val localId = repo.saveWatchItem(
                WatchItem(
                    title = item.title,
                    originalTitle = item.originalTitle,
                    type = item.type,
                    status = WatchStatus.WANT,
                    category = item.category,
                    posterUrl = item.posterUrl,
                    releaseDate = item.releaseDate,
                    rating = 0f,
                    comment = "",
                    tmdbId = item.tmdbId,
                    createdAt = now,
                    updatedAt = now,
                )
            )
            _added.value = true
            _localId.value = localId
            onDone(localId)
        }
    }
}