// 批3 搜索补全。规格：v14 搜索屏（SearchBar 56、单曲/歌单/专辑/歌手、
// 热搜、搜索历史、语音入口）；功能口径对 music_api_search.dart
// （联想三形态/热搜/歌手从歌曲提取去重）与 search_history_service.dart
// （最近 10 条、去重置顶）。语音走系统 RecognizerIntent（车机/手机语音服务），
// 无语音服务时明示，不假装可用。
// S-16：关键词/结果页签 rememberSaveable。
package com.suiting.car.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
                            searchError = "搜索失败 error_code=${r.errorCode ?: r.status}"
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
                            searchError = "搜索失败 error_code=${r.errorCode ?: r.status}"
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
                            searchError = "搜索失败 error_code=${r.errorCode ?: r.status}"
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
                            searchError = "搜索失败 error_code=${r.errorCode ?: r.status}"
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

    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "搜索",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .weight(1f)
                    .height(Contract.SEARCH_BAR_HEIGHT_DP.dp),
                placeholder = { Text("搜索歌曲、歌单、专辑、歌手") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "清空")
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(percent = 50),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { doSearch(query) }),
            )
            FilledTonalButton(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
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
                modifier = Modifier.height(Contract.SEARCH_BAR_HEIGHT_DP.dp),
            ) {
                Text("语音")
            }
            Button(
                onClick = { doSearch(query) },
                modifier = Modifier.height(Contract.SEARCH_BAR_HEIGHT_DP.dp),
            ) {
                Text(if (searching) "搜索中…" else "搜索")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SearchTab.entries.forEach { entry ->
                FilterChip(
                    selected = tab == entry,
                    onClick = {
                        tabName = entry.name
                        if (searchedKeyword.isNotEmpty()) {
                            doSearch(searchedKeyword, entry)
                        }
                    },
                    label = { Text(entry.label) },
                    leadingIcon = if (tab == entry) {
                        { ChipCheckIcon() }
                    } else {
                        null
                    },
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                )
            }
        }

        Box(Modifier.weight(1f)) {
            when {
                suggestions.isNotEmpty() -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(suggestions, key = { it }) { suggestion ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { doSearch(suggestion) },
                                shape = RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Row(
                                    Modifier.padding(
                                        horizontal = 20.dp,
                                        vertical = 14.dp,
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        suggestion,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                searching -> LoadingState("正在搜索…")
                searchError != null -> ErrorState(searchError!!) {
                    doSearch(searchedKeyword, tab)
                }
                searchedKeyword.isEmpty() -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        if (history.isNotEmpty()) {
                            item {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "搜索历史",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = {
                                            historyStore.clear()
                                            history = emptyList()
                                            onNotice("搜索历史已清空")
                                        },
                                        modifier = Modifier.height(
                                            Contract.TOUCH_TARGET_MIN_DP.dp,
                                        ),
                                    ) {
                                        Text("清空")
                                    }
                                }
                            }
                            item {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(history, key = { it }) { keyword ->
                                        FilterChip(
                                            selected = false,
                                            onClick = { doSearch(keyword) },
                                            label = { Text(keyword) },
                                            trailingIcon = {
                                                Icon(
                                                    Icons.Filled.Clear,
                                                    contentDescription = "删除$keyword",
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clickable {
                                                            history =
                                                                historyStore.remove(keyword)
                                                        },
                                                )
                                            },
                                            modifier = Modifier.height(
                                                Contract.TOUCH_TARGET_MIN_DP.dp,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                        if (hotCategories.isNotEmpty()) {
                            item {
                                Text(
                                    "热门搜索",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            items(hotCategories) { category ->
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (category.name.isNotEmpty()) {
                                        Text(
                                            category.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(
                                            category.keywords,
                                            key = { it.keyword },
                                        ) { hot ->
                                            FilterChip(
                                                selected = false,
                                                onClick = { doSearch(hot.keyword) },
                                                label = { Text(hot.keyword) },
                                                modifier = Modifier.height(
                                                    Contract.TOUCH_TARGET_MIN_DP.dp,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (history.isEmpty() && hotCategories.isEmpty()) {
                            item {
                                EmptyState("输入关键词搜索酷狗曲库，或点语音说出歌名")
                            }
                        }
                    }
                }
                else -> {
                    when (tab) {
                        SearchTab.Song -> {
                            if (songs.isEmpty()) {
                                EmptyState("没有找到「$searchedKeyword」")
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                ) {
                                    itemsIndexed(
                                        songs,
                                        key = { index, song -> "${song.hash}_$index" },
                                    ) { index, song ->
                                        SongRow(
                                            song = song,
                                            isCurrent = song.hash.isNotEmpty() &&
                                                song.hash == playerState.current?.hash,
                                            isPlaying = playerState.isPlaying,
                                            onClick = {
                                                engine.playQueue(songs, index)
                                                onNotice("播放「${song.name}」")
                                            },
                                            onPlayNext = {
                                                engine.playNext(listOf(song))
                                                onNotice("下一首播放「${song.name}」")
                                            },
                                            onOpenArtist = song.singers
                                                .firstOrNull { it.id.isNotEmpty() }
                                                ?.let { artist ->
                                                    {
                                                        openRoute(
                                                            ContentRoute(
                                                                kind = RouteKind.Artist,
                                                                id = artist.id,
                                                                title = artist.name,
                                                                coverUrl = artist.singerPic
                                                                    .takeIf {
                                                                        it.isNotEmpty()
                                                                    },
                                                            ),
                                                        )
                                                    }
                                                },
                                            onOpenAlbum = song.albumId
                                                .takeIf { it.isNotEmpty() && it != "0" }
                                                ?.let { albumId ->
                                                    {
                                                        openRoute(
                                                            ContentRoute(
                                                                kind = RouteKind.Album,
                                                                id = albumId,
                                                                title = song.albumName,
                                                                coverUrl = song.image
                                                                    .takeIf {
                                                                        it.isNotEmpty()
                                                                    },
                                                                subtitle = song.singer,
                                                            ),
                                                        )
                                                    }
                                                },
                                        )
                                    }
                                }
                            }
                        }
                        SearchTab.Playlist -> {
                            if (playlists.isEmpty()) {
                                EmptyState("没有找到歌单「$searchedKeyword」")
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                ) {
                                    items(playlists.chunked(4)) { rowPlaylists ->
                                        Row(
                                            horizontalArrangement =
                                                Arrangement.spacedBy(16.dp),
                                        ) {
                                            rowPlaylists.forEach { playlist ->
                                                PlaylistCard(
                                                    playlist = playlist,
                                                    onOpen = {
                                                        openRoute(playlist.toRoute())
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
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            repeat(4 - rowPlaylists.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        SearchTab.Album -> {
                            if (albums.isEmpty()) {
                                EmptyState("没有找到专辑「$searchedKeyword」")
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                ) {
                                    items(albums.chunked(4)) { rowAlbums ->
                                        Row(
                                            horizontalArrangement =
                                                Arrangement.spacedBy(16.dp),
                                        ) {
                                            rowAlbums.forEach { album ->
                                                Column(
                                                    Modifier
                                                        .weight(1f)
                                                        .clickable {
                                                            openRoute(
                                                                ContentRoute(
                                                                    kind = RouteKind.Album,
                                                                    id = album.albumId,
                                                                    title = album.albumName,
                                                                    coverUrl = album.coverUrl,
                                                                    subtitle = album
                                                                        .artistName
                                                                        .takeIf {
                                                                            it.isNotEmpty()
                                                                        },
                                                                ),
                                                            )
                                                        },
                                                ) {
                                                    CoverImage(
                                                        url = album.coverUrl,
                                                        contentDescription = album.albumName,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(
                                                                Contract
                                                                    .PLAYLIST_COVER_HEIGHT_DP.dp,
                                                            )
                                                            .clip(
                                                                RoundedCornerShape(
                                                                    Contract
                                                                        .SHAPE_LARGE_INCREASED_DP
                                                                        .dp,
                                                                ),
                                                            ),
                                                    )
                                                    Spacer(Modifier.height(8.dp))
                                                    Text(
                                                        album.albumName,
                                                        style = MaterialTheme.typography
                                                            .titleMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val subtitle = listOfNotNull(
                                                        album.artistName
                                                            .takeIf { it.isNotEmpty() },
                                                        album.songCount
                                                            .takeIf { it > 0 }
                                                            ?.let { "${it}首" },
                                                    ).joinToString(" · ")
                                                    if (subtitle.isNotEmpty()) {
                                                        Text(
                                                            subtitle,
                                                            style = MaterialTheme.typography
                                                                .bodyMedium,
                                                            color = MaterialTheme.colorScheme
                                                                .onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                            }
                                            repeat(4 - rowAlbums.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        SearchTab.Artist -> {
                            if (artists.isEmpty()) {
                                EmptyState("没有找到歌手「$searchedKeyword」")
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                ) {
                                    items(artists, key = { it.id + it.name }) { artist ->
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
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
                                            color = MaterialTheme.colorScheme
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
                                                if (!artist.avatarUrl.isNullOrEmpty()) {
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
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            Icons.Filled.Person,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme
                                                                .primary,
                                                        )
                                                    }
                                                }
                                                Text(
                                                    artist.name,
                                                    style = MaterialTheme.typography
                                                        .titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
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
                }
            }
        }
    }
}
