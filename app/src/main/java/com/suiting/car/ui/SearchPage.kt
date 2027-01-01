@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

// 批3 搜索补全。规格：v14 搜索屏（SearchBar 56、单曲/歌单/专辑/歌手、
// 热搜、搜索历史、语音入口）；功能口径对 music_api_search.dart
// （联想三形态/热搜/歌手从歌曲提取去重）与 search_history_service.dart
// （最近 10 条、去重置顶）。语音走系统 RecognizerIntent（车机/手机语音服务），
// 无语音服务时明示，不假装可用。
// S-16：关键词/结果页签 rememberSaveable。
package com.suiting.car.ui

import androidx.compose.material3.ButtonDefaults

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.TrendingUp
import io.github.hlcaptain.symbols.material.rounded.vectors.MusicNote
import io.github.hlcaptain.symbols.material.rounded.vectors.NorthWest
import io.github.hlcaptain.symbols.material.rounded.vectors.Person
import io.github.hlcaptain.symbols.material.rounded.vectors.Search
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.suiting.car.data.SearchHistoryStore
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.SearchAlbumResult
import com.suiting.car.kugou.SearchArtistResult
import com.suiting.car.kugou.SearchHotCategory
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.api.ContentApi
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.player.PlayerEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SearchTab(val label: String) {
    Song("单曲"),
    Playlist("歌单"),
    Album("专辑"),
    Artist("歌手"),
}

@Composable
fun SearchPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    val context = LocalContext.current
    val historyStore = remember(context) { SearchHistoryStore(context) }
    var query by rememberSaveable { mutableStateOf("") }
    var tabName by rememberSaveable { mutableStateOf(SearchTab.Song.name) }
    val tab = SearchTab.entries.firstOrNull { it.name == tabName } ?: SearchTab.Song
    var history by remember { mutableStateOf(historyStore.history()) }
    var hotCategories by remember { mutableStateOf<List<SearchHotCategory>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchedKeyword by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var songs by remember { mutableStateOf<List<SongInfo>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<PlaylistSummary>>(emptyList()) }
    var albums by remember { mutableStateOf<List<SearchAlbumResult>>(emptyList()) }
    var artists by remember { mutableStateOf<List<SearchArtistResult>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val playerState by engine.state.collectAsState()

    fun doSearch(keywordRaw: String, targetTab: SearchTab = tab) {
        val keyword = keywordRaw.trim()
        if (keyword.isEmpty()) {
            onNotice("先输入关键词")
            return
        }
        query = keyword
        searchedKeyword = keyword
        suggestions = emptyList()
        history = historyStore.add(keyword)
        searching = true
        searchError = null
        scope.launch {
            val client = engine.kgClientRef
            when (targetTab) {
                SearchTab.Song -> {
                    when (val r = runCatching {
                        ContentApi.searchSongs(client, keyword)
                    }.getOrNull()) {
                        is KgApiResult.Success -> {
                            songs = r.value
                            if (songs.isEmpty()) onNotice("没有找到「$keyword」")
                        }
                        is KgApiResult.Failure -> {
                            searchError = "搜索失败 错误码 ${r.errorCode ?: r.status}"
                            onNotice(searchError!!)
                        }
                        null -> {
                            searchError = "搜索失败，检查网络后重试"
                            onNotice(searchError!!)
                        }
                    }
                }
                SearchTab.Playlist -> {
                    when (val r = runCatching {
                        ContentApi.searchPlaylists(client, keyword)
                    }.getOrNull()) {
                        is KgApiResult.Success -> {
                            playlists = r.value
                            if (playlists.isEmpty()) onNotice("没有找到歌单「$keyword」")
                        }
                        is KgApiResult.Failure -> {
                            searchError = "搜索失败 错误码 ${r.errorCode ?: r.status}"
                            onNotice(searchError!!)
                        }
                        null -> {
                            searchError = "搜索失败，检查网络后重试"
                            onNotice(searchError!!)
                        }
                    }
                }
                SearchTab.Album -> {
                    when (val r = runCatching {
                        ContentApi.searchAlbums(client, keyword)
                    }.getOrNull()) {
                        is KgApiResult.Success -> {
                            albums = r.value
                            if (albums.isEmpty()) onNotice("没有找到专辑「$keyword」")
                        }
                        is KgApiResult.Failure -> {
                            searchError = "搜索失败 错误码 ${r.errorCode ?: r.status}"
                            onNotice(searchError!!)
                        }
                        null -> {
                            searchError = "搜索失败，检查网络后重试"
                            onNotice(searchError!!)
                        }
                    }
                }
                SearchTab.Artist -> {
                    when (val r = runCatching {
                        ContentApi.searchArtists(client, keyword)
                    }.getOrNull()) {
                        is KgApiResult.Success -> {
                            artists = r.value
                            if (artists.isEmpty()) onNotice("没有找到歌手「$keyword」")
                        }
                        is KgApiResult.Failure -> {
                            searchError = "搜索失败 错误码 ${r.errorCode ?: r.status}"
                            onNotice(searchError!!)
                        }
                        null -> {
                            searchError = "搜索失败，检查网络后重试"
                            onNotice(searchError!!)
                        }
                    }
                }
            }
            searching = false
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrEmpty()) {
                doSearch(spoken)
            } else {
                onNotice("没有听清，再试一次")
            }
        }
    }

    LaunchedEffect(Unit) {
        val r = runCatching {
            ContentApi.searchHotKeywords(engine.kgClientRef)
        }.getOrNull()
        if (r is KgApiResult.Success) hotCategories = r.value
    }

    // 联想：输入停顿 300ms 后拉取，已搜索词不再联想
    LaunchedEffect(query) {
        val keyword = query.trim()
        if (keyword.isEmpty() || keyword == searchedKeyword) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        val r = runCatching {
            ContentApi.searchSuggest(engine.kgClientRef, keyword)
        }.getOrNull()
        if (r is KgApiResult.Success && query.trim() == keyword) {
            suggestions = r.value
        }
    }

    // 批2 H7：删页标题，toolbar 顶置 gap8，语音收进 SearchBar 内
    // mic48+close48，搜索钮 tonal56；chip 行 gap8 + 右端热搜 chip。
    Column(
        Modifier
            .fillMaxSize()
            .panePadding(),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CanvasSearchBar(
                value = query,
                onValueChange = { query = it },
                onSearch = { doSearch(it) },
                placeholder = "搜索歌曲、歌单、专辑、歌手",
                modifier = Modifier.weight(1f),
                // O1：进入搜索页自动聚焦输入框弹 IME
                autoFocus = true,
                onVoiceClick = {
                    val intent = Intent(
                        RecognizerIntent.ACTION_RECOGNIZE_SPEECH,
                    ).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                        )
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "说出歌名或歌手")
                    }
                    try {
                        voiceLauncher.launch(intent)
                    } catch (e: ActivityNotFoundException) {
                        onNotice("这台设备没有可用的语音服务")
                    }
                },
            )
            FilledTonalButton(
                // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                shapes = ButtonDefaults.shapes(),
                onClick = { doSearch(query) },
                modifier = Modifier.height(Contract.SEARCH_BAR_HEIGHT_DP.dp),
            ) {
                Text(
                    if (searching) "搜索中…" else "搜索",
                    style = MaterialTheme.typography.labelLarge
                        .copy(fontWeight = FontWeight.Bold),
                )
            }
        }
        val chipMotion = MaterialTheme.motionScheme
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchTab.entries.forEach { entry ->
                FilterChip(
                    selected = tab == entry,
                    onClick = {
                        tabName = entry.name
                        if (searchedKeyword.isNotEmpty()) {
                            doSearch(searchedKeyword, entry)
                        }
                    },
                    label = {
                        Text(
                            entry.label,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    leadingIcon = {
                        AnimatedVisibility(
                            visible = tab == entry,
                            enter = expandHorizontally(
                                animationSpec = chipMotion.defaultSpatialSpec(),
                            ) + fadeIn(
                                animationSpec = chipMotion.fastEffectsSpec(),
                            ),
                            exit = shrinkHorizontally(
                                animationSpec = chipMotion.defaultSpatialSpec(),
                            ) + fadeOut(
                                animationSpec = chipMotion.fastEffectsSpec(),
                            ),
                        ) {
                            ChipCheckIcon()
                        }
                    },
                )
            }
            Spacer(Modifier.weight(1f))
            val topHot = hotCategories
                .flatMap { it.keywords }
                .firstOrNull()
            if (topHot != null) {
                FilterChip(
                    selected = false,
                    onClick = { doSearch(topHot.keyword) },
                    label = {
                        Text(
                            "热搜 · ${topHot.keyword}",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Symbols.Material.Rounded.Filled.TrendingUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme
                            .tertiaryContainer,
                        labelColor = MaterialTheme.colorScheme
                            .onTertiaryContainer,
                        iconColor = MaterialTheme.colorScheme
                            .onTertiaryContainer,
                    ),
                )
            }
        }

        // 四态残留补（批4包D）：联想/搜索中/错误/内容淡入淡出
        AnimatedStateContent(
            state = when {
                suggestions.isNotEmpty() -> "suggestions"
                searching -> "searching"
                searchError != null -> "error"
                else -> "content"
            },
            modifier = Modifier.weight(1f),
        ) { searchState ->
            when (searchState) {
                "suggestions" -> {
                    // 联想态独占（批2 H7 不变）
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(suggestions, key = { _, it -> it }) {
                            index, suggestion ->
                            SongSuggestionRow(
                                modifier = animatedItemModifier(),
                                suggestion = suggestion,
                                groupIndex = index,
                                groupCount = suggestions.size,
                                onSearch = { doSearch(suggestion) },
                                onFill = { query = suggestion },
                            )
                        }
                    }
                }
                "searching" -> LoadingState("正在搜索…", Modifier.fillMaxSize())
                "error" -> ErrorState(
                    searchError ?: "搜索失败",
                    Modifier.fillMaxSize(),
                ) {
                    doSearch(searchedKeyword, tab)
                }
                else -> {
                    // 内容单 LazyColumn（批2 H7）：结果 + 历史 + 热门同屏
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        if (searchedKeyword.isNotEmpty()) {
                            when (tab) {
                                SearchTab.Song -> {
                                    if (songs.isEmpty()) {
                                        item(key = "search-songs-empty") {
                                            EmptyState(
                                                "没有找到「$searchedKeyword」",
                                                modifier =
                                                    animatedItemModifier(),
                                            )
                                        }
                                    } else {
                                        val songKeys = stableSongKeys(songs)
                                        itemsIndexed(
                                            songs,
                                            key = { index, _ ->
                                                songKeys[index]
                                            },
                                        ) { index, song ->
                                            SongRow(
                                                modifier = animatedItemModifier(),
                                                groupIndex = index,
                                                groupCount = songs.size,
                                                song = song,
                                                isCurrent =
                                                    song.hash.isNotEmpty() &&
                                                        song.hash ==
                                                        playerState.current
                                                            ?.hash,
                                                isPlaying =
                                                    playerState.isPlaying,
                                                onClick = {
                                                    engine.playQueue(
                                                        songs, index,
                                                    )
                                                    onNotice(
                                                        "播放「${song.name}」",
                                                    )
                                                },
                                                onPlayNext = {
                                                    if (engine.playNext(listOf(song)) > 0) {
                                                        onNotice(
                                                            "下一首播放「${song.name}」",
                                                        )
                                                    } else {
                                                        onNotice("这首歌暂不可播放")
                                                    }
                                                },
                                                onOpenArtist = song.singers
                                                    .firstOrNull {
                                                        it.id.isNotEmpty()
                                                    }
                                                    ?.let { artist ->
                                                        {
                                                            openRoute(
                                                                ContentRoute(
                                                                    kind = RouteKind.Artist,
                                                                    id = artist.id,
                                                                    title = artist.name,
                                                                    coverUrl = artist.singerPic.takeIf { it.isNotEmpty() },
                                                                ),
                                                            )
                                                        }
                                                    },
                                                onOpenAlbum = song.albumId
                                                    .takeIf {
                                                        it.isNotEmpty() &&
                                                            it != "0"
                                                    }
                                                    ?.let { albumId ->
                                                        {
                                                            openRoute(
                                                                ContentRoute(
                                                                    kind = RouteKind.Album,
                                                                    id = albumId,
                                                                    title = song.albumName,
                                                                    coverUrl = song.image.takeIf { it.isNotEmpty() },
                                                                    subtitle = song.singer,
                                                                ),
                                                            )
                                                        }
                                                    },
                                            )
                                        }
                                    }
                                }
                                SearchTab.Playlist -> {
                                    if (playlists.isEmpty()) {
                                        item(key = "search-playlists-empty") {
                                            EmptyState(
                                                "没有找到歌单「$searchedKeyword」",
                                                modifier =
                                                    animatedItemModifier(),
                                            )
                                        }
                                    } else {
                                        items(
                                            playlists.chunked(4),
                                            key = { row ->
                                                row.joinToString("-") {
                                                    it.id.ifEmpty { it.title }
                                                }
                                            },
                                        ) { rowPlaylists ->
                                            Column(
                                                modifier =
                                                    animatedItemModifier(),
                                            ) {
                                            Spacer(Modifier.height(14.dp))
                                            Row(
                                                horizontalArrangement =
                                                    Arrangement.spacedBy(16.dp),
                                            ) {
                                                rowPlaylists.forEach {
                                                    playlist ->
                                                    PlaylistCard(
                                                        playlist = playlist,
                                                        onOpen = {
                                                            openRoute(
                                                                playlist
                                                                    .toRoute(),
                                                            )
                                                        },
                                                        onDirectPlay = {
                                                            scope.launch {
                                                                directPlayPlaylist(
                                                                    engine,
                                                                    playlist,
                                                                    false,
                                                                    onNotice,
                                                                )
                                                            }
                                                        },
                                                        modifier = Modifier
                                                            .weight(1f),
                                                    )
                                                }
                                                repeat(4 - rowPlaylists.size) {
                                                    Spacer(
                                                        Modifier.weight(1f),
                                                    )
                                                }
                                            }
                                            }
                                        }
                                    }
                                }
                                SearchTab.Album -> {
                                    if (albums.isEmpty()) {
                                        item(key = "search-albums-empty") {
                                            EmptyState(
                                                "没有找到专辑「$searchedKeyword」",
                                                modifier =
                                                    animatedItemModifier(),
                                            )
                                        }
                                    } else {
                                        items(
                                            albums.chunked(4),
                                            key = { row ->
                                                row.joinToString("-") {
                                                    it.albumId
                                                        .ifEmpty {
                                                            it.albumName
                                                        }
                                                }
                                            },
                                        ) { rowAlbums ->
                                            Column(
                                                modifier =
                                                    animatedItemModifier(),
                                            ) {
                                            Spacer(Modifier.height(14.dp))
                                            Row(
                                                horizontalArrangement =
                                                    Arrangement.spacedBy(16.dp),
                                            ) {
                                                rowAlbums.forEach { album ->
                                                    Column(
                                                        Modifier
                                                            .weight(1f)
                                                            .pressClickable {
                                                                openRoute(
                                                                    ContentRoute(
                                                                        kind = RouteKind.Album,
                                                                        id = album.albumId,
                                                                        title = album.albumName,
                                                                        coverUrl = album.coverUrl,
                                                                        subtitle = album.artistName.takeIf { it.isNotEmpty() },
                                                                    ),
                                                                )
                                                            },
                                                    ) {
                                                        CoverImage(
                                                            url = album.coverUrl,
                                                            contentDescription = album.albumName,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(Contract.PLAYLIST_COVER_HEIGHT_DP.dp)
                                                                .clip(RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp)),
                                                        )
                                                        Spacer(
                                                            Modifier.height(8.dp),
                                                        )
                                                        Text(
                                                            album.albumName,
                                                            style = MaterialTheme.typography.titleMediumEmphasized,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        val subtitle =
                                                            listOfNotNull(
                                                                album.artistName.takeIf { it.isNotEmpty() },
                                                                album.songCount.takeIf { it > 0 }?.let { "${it}首" },
                                                            ).joinToString(" · ")
                                                        if (subtitle.isNotEmpty()) {
                                                            Text(
                                                                subtitle,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                }
                                                repeat(4 - rowAlbums.size) {
                                                    Spacer(
                                                        Modifier.weight(1f),
                                                    )
                                                }
                                            }
                                            }
                                        }
                                    }
                                }
                                SearchTab.Artist -> {
                                    if (artists.isEmpty()) {
                                        item(key = "search-artists-empty") {
                                            EmptyState(
                                                "没有找到歌手「$searchedKeyword」",
                                                modifier =
                                                    animatedItemModifier(),
                                            )
                                        }
                                    } else {
                                        items(
                                            artists,
                                            key = { it.id + it.name },
                                        ) { artist ->
                                            Surface(
                                                modifier =
                                                    animatedItemModifier()
                                                        .fillMaxWidth()
                                                    .padding(vertical = 3.dp)
                                                    .pressClickable {
                                                        if (artist.id.isEmpty()) {
                                                            onNotice(
                                                                "「${artist.name}」暂无艺人页",
                                                            )
                                                        } else {
                                                            openRoute(
                                                                ContentRoute(
                                                                    kind = RouteKind.Artist,
                                                                    id = artist.id,
                                                                    title = artist.name,
                                                                    coverUrl = artist.avatarUrl,
                                                                ),
                                                            )
                                                        }
                                                    },
                                                shape = RoundedCornerShape(
                                                    Contract.SHAPE_LARGE_DP.dp,
                                                ),
                                                color = MaterialTheme
                                                    .colorScheme
                                                    .surfaceContainerLow,
                                            ) {
                                                Row(
                                                    Modifier.padding(
                                                        horizontal = 16.dp,
                                                        vertical = 12.dp,
                                                    ),
                                                    verticalAlignment =
                                                        Alignment.CenterVertically,
                                                    horizontalArrangement =
                                                        Arrangement.spacedBy(16.dp),
                                                ) {
                                                    if (!artist.avatarUrl
                                                            .isNullOrEmpty()
                                                    ) {
                                                        CoverImage(
                                                            url = artist.avatarUrl,
                                                            contentDescription = artist.name,
                                                            modifier = Modifier
                                                                .size(56.dp)
                                                                .clip(CircleShape),
                                                        )
                                                    } else {
                                                        Box(
                                                            Modifier
                                                                .size(56.dp)
                                                                .clip(CircleShape),
                                                            contentAlignment =
                                                                Alignment.Center,
                                                        ) {
                                                            Icon(
                                                                Symbols.Material.Rounded.Filled.Person,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        artist.name,
                                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (history.isNotEmpty()) {
                            item {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = 14.dp),
                                    verticalAlignment =
                                        Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "搜索历史",
                                        style = MaterialTheme.typography
                                            .titleLargeEmphasized,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                                        shapes = ButtonDefaults.shapes(),
                                        onClick = {
                                            historyStore.clear()
                                            history = emptyList()
                                            onNotice("搜索历史已清空")
                                        },
                                    ) {
                                        Text(
                                            "清空",
                                            style = MaterialTheme.typography
                                                .labelLarge,
                                        )
                                    }
                                }
                            }
                            item {
                                // 历史 chip 无单条删除盒（批2 H7 登记），
                                // 只保留清空
                                LazyRow(
                                    horizontalArrangement =
                                        Arrangement.spacedBy(8.dp),
                                ) {
                                    items(history, key = { it }) { keyword ->
                                        FilterChip(
                                            modifier = animatedItemModifier(),
                                            selected = false,
                                            onClick = { doSearch(keyword) },
                                            label = {
                                                Text(
                                                    keyword,
                                                    style = MaterialTheme
                                                        .typography.labelLarge,
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        val hotKeywords = hotCategories
                            .flatMap { it.keywords }
                            .distinctBy { it.keyword }
                            .take(10)
                        if (hotKeywords.isNotEmpty()) {
                            item {
                                Text(
                                    "热门搜索",
                                    style = MaterialTheme.typography
                                        .titleLargeEmphasized,
                                    modifier = Modifier.padding(top = 14.dp),
                                )
                            }
                            item {
                                // 热门编号 chip 单行（批2 H7）
                                LazyRow(
                                    horizontalArrangement =
                                        Arrangement.spacedBy(8.dp),
                                ) {
                                    itemsIndexed(
                                        hotKeywords,
                                        key = { _, it -> it.keyword },
                                    ) { index, hot ->
                                        FilterChip(
                                            modifier = animatedItemModifier(),
                                            selected = false,
                                            onClick = {
                                                doSearch(hot.keyword)
                                            },
                                            label = {
                                                Text(
                                                    "${index + 1} ${hot.keyword}",
                                                    style = MaterialTheme
                                                        .typography.labelLarge,
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        if (searchedKeyword.isEmpty() &&
                            history.isEmpty() && hotKeywords.isEmpty()
                        ) {
                            item(key = "search-initial-empty") {
                                EmptyState(
                                    "输入关键词搜索酷狗曲库，或点语音说出歌名",
                                    modifier = animatedItemModifier(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 联想行（自查 C 段）：类型图标 music_note + 副标题「歌曲」
 * （联想接口 MusicTipCount=10、Album/MV/Correct=0，类型为歌曲有据，
 * 不编造歌单/专辑类型）+ 右上 north_west 把词填回搜索框不直接搜；
 * 点行本身搜索。官方 SegmentedListItem 分段圆角组。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SongSuggestionRow(
    suggestion: String,
    modifier: Modifier = Modifier,
    groupIndex: Int,
    groupCount: Int,
    onSearch: () -> Unit,
    onFill: () -> Unit,
) {
    androidx.compose.material3.SegmentedListItem(
        onClick = onSearch,
        shapes = androidx.compose.material3.ListItemDefaults.segmentedShapes(
            index = groupIndex,
            count = groupCount,
        ),
        modifier = modifier.fillMaxWidth(),
        colors = androidx.compose.material3.ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        leadingContent = {
            Icon(
                Symbols.Material.Rounded.Filled.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        supportingContent = {
            Text(
                "歌曲",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            IconButton(
                // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                shapes = IconButtonDefaults.shapes(),
                onClick = onFill,
                modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.NorthWest,
                    contentDescription = "填入搜索框",
                )
            }
        },
    ) {
        Text(
            suggestion,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
