@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.suiting.car.ui.phone

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.suiting.car.ui.CanvasSearchBar
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.EmptyState
import com.suiting.car.ui.ErrorState
import com.suiting.car.ui.LoadingState
import com.suiting.car.ui.SongRow
import com.suiting.car.ui.animatedItemModifier
import com.suiting.car.ui.directPlayPlaylist
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.MusicNote
import io.github.hlcaptain.symbols.material.rounded.vectors.NorthWest
import io.github.hlcaptain.symbols.material.rounded.vectors.Search
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 手机搜索（批2，定稿 04/05 屏）：初始态历史 chip+清空、
 * 热搜编号 chip 换行 FlowRow（车机已修口径同步）、输入建议
 * （停顿 300ms 联想，类型恒歌曲有据）、结果四 tab 官方
 * PrimaryTabRow 转场 slide+fade。清词回初始态（车机口径：
 * 清已搜词/结果/错误/联想）。单曲点播真实；歌单播放键直达、
 * 点卡/专辑/歌手进详情路由（批4）。搜索栏官方 SearchBar 56
 * （CanvasSearchBar 共享件）+ 语音入口真实。
 */
private enum class PhoneSearchTab(val label: String) {
    Song("单曲"),
    Playlist("歌单"),
    Album("专辑"),
    Artist("歌手"),
}

/** 搜索内容态判定（纯函数单测）：建议>搜索中>错误>结果>初始。 */
internal fun phoneSearchState(
    hasSuggestions: Boolean,
    searching: Boolean,
    hasError: Boolean,
    searchedKeyword: String,
): String = when {
    hasSuggestions -> "suggestions"
    searching -> "searching"
    hasError -> "error"
    searchedKeyword.isNotEmpty() -> "results"
    else -> "initial"
}

@Composable
internal fun PhoneSearchPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val historyStore = remember(context) { SearchHistoryStore(context) }
    var query by rememberSaveable { mutableStateOf("") }
    var tabName by rememberSaveable {
        mutableStateOf(PhoneSearchTab.Song.name)
    }
    val tab = PhoneSearchTab.entries.firstOrNull { it.name == tabName }
        ?: PhoneSearchTab.Song
    var history by remember { mutableStateOf(historyStore.history()) }
    var hotCategories by remember {
        mutableStateOf<List<SearchHotCategory>>(emptyList())
    }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchedKeyword by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var songs by remember { mutableStateOf<List<SongInfo>>(emptyList()) }
    var playlists by remember {
        mutableStateOf<List<PlaylistSummary>>(emptyList())
    }
    var albums by remember {
        mutableStateOf<List<SearchAlbumResult>>(emptyList())
    }
    var artists by remember {
        mutableStateOf<List<SearchArtistResult>>(emptyList())
    }
    val scope = rememberCoroutineScope()
    val playerState by engine.state.collectAsState()

    fun doSearch(keywordRaw: String, targetTab: PhoneSearchTab = tab) {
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
            fun fail(code: String?) {
                searchError = if (code != null) {
                    "搜索失败 错误码 $code"
                } else {
                    "搜索失败，检查网络后重试"
                }
                onNotice(searchError!!)
            }
            when (targetTab) {
                PhoneSearchTab.Song -> when (val r = runCatching {
                    ContentApi.searchSongs(client, keyword)
                }.getOrNull()) {
                    is KgApiResult.Success -> {
                        songs = r.value
                        if (songs.isEmpty()) {
                            onNotice("没有找到「$keyword」")
                        }
                    }
                    is KgApiResult.Failure ->
                        fail("${r.errorCode ?: r.status}")
                    null -> fail(null)
                }
                PhoneSearchTab.Playlist -> when (val r = runCatching {
                    ContentApi.searchPlaylists(client, keyword)
                }.getOrNull()) {
                    is KgApiResult.Success -> {
                        playlists = r.value
                        if (playlists.isEmpty()) {
                            onNotice("没有找到歌单「$keyword」")
                        }
                    }
                    is KgApiResult.Failure ->
                        fail("${r.errorCode ?: r.status}")
                    null -> fail(null)
                }
                PhoneSearchTab.Album -> when (val r = runCatching {
                    ContentApi.searchAlbums(client, keyword)
                }.getOrNull()) {
                    is KgApiResult.Success -> {
                        albums = r.value
                        if (albums.isEmpty()) {
                            onNotice("没有找到专辑「$keyword」")
                        }
                    }
                    is KgApiResult.Failure ->
                        fail("${r.errorCode ?: r.status}")
                    null -> fail(null)
                }
                PhoneSearchTab.Artist -> when (val r = runCatching {
                    ContentApi.searchArtists(client, keyword)
                }.getOrNull()) {
                    is KgApiResult.Success -> {
                        artists = r.value
                        if (artists.isEmpty()) {
                            onNotice("没有找到歌手「$keyword」")
                        }
                    }
                    is KgApiResult.Failure ->
                        fail("${r.errorCode ?: r.status}")
                    null -> fail(null)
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

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                vertical = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PhonePageHeader(title = "搜索")
            CanvasSearchBar(
                value = query,
                onValueChange = { text ->
                    query = text
                    // 清词回初始态（车机已修口径）
                    if (text.isBlank()) {
                        searchedKeyword = ""
                        suggestions = emptyList()
                        searchError = null
                        searching = false
                        songs = emptyList()
                        playlists = emptyList()
                        albums = emptyList()
                        artists = emptyList()
                    }
                },
                onSearch = { doSearch(it) },
                placeholder = "歌曲、歌手、专辑、歌单",
                modifier = Modifier.fillMaxWidth(),
                onVoiceClick = {
                    val intent = Intent(
                        RecognizerIntent.ACTION_RECOGNIZE_SPEECH,
                    ).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                        )
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                        putExtra(
                            RecognizerIntent.EXTRA_PROMPT,
                            "说出歌名或歌手",
                        )
                    }
                    try {
                        voiceLauncher.launch(intent)
                    } catch (e: ActivityNotFoundException) {
                        onNotice("这台设备没有可用的语音服务")
                    }
                },
            )
        }
        if (searchedKeyword.isNotEmpty()) {
            PhoneTabRow(
                tabs = PhoneSearchTab.entries.map { it.label },
                selectedIndex = tab.ordinal,
                onSelect = { index ->
                    val entry = PhoneSearchTab.entries[index]
                    tabName = entry.name
                    doSearch(searchedKeyword, entry)
                },
            )
        }
        val state = phoneSearchState(
            hasSuggestions = suggestions.isNotEmpty(),
            searching = searching,
            hasError = searchError != null,
            searchedKeyword = searchedKeyword,
        )
        when (state) {
            "suggestions" -> LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                    vertical = 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(suggestions, key = { _, it -> it }) {
                    index, suggestion ->
                    PhoneSuggestionRow(
                        suggestion = suggestion,
                        groupIndex = index,
                        groupCount = suggestions.size,
                        onSearch = { doSearch(suggestion) },
                        onFill = { query = suggestion },
                        modifier = animatedItemModifier(),
                    )
                }
            }
            "searching" -> LoadingState(
                "正在搜索…",
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
            "error" -> ErrorState(
                searchError ?: "搜索失败",
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                doSearch(searchedKeyword, tab)
            }
            "results" -> PhoneTabContent(
                selectedIndex = tab.ordinal,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { tabIndex ->
                PhoneSearchResults(
                    tab = PhoneSearchTab.entries[tabIndex],
                    keyword = searchedKeyword,
                    songs = songs,
                    playlists = playlists,
                    albums = albums,
                    artists = artists,
                    engine = engine,
                    currentHash = playerState.current?.hash,
                    isPlaying = playerState.isPlaying,
                    onNotice = onNotice,
                )
            }
            else -> PhoneSearchInitial(
                history = history,
                hotCategories = hotCategories,
                onSearch = { doSearch(it) },
                onClearHistory = {
                    historyStore.clear()
                    history = emptyList()
                    onNotice("搜索历史已清空")
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PhoneSearchInitial(
    history: List<String>,
    hotCategories: List<SearchHotCategory>,
    onSearch: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hotKeywords = hotCategories
        .flatMap { it.keywords }
        .distinctBy { it.keyword }
        .take(10)
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
            vertical = 12.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (history.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PhoneSectionTitle(
                        "搜索历史",
                        actionLabel = "清空",
                        onAction = onClearHistory,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        history.forEach { keyword ->
                            FilterChip(
                                selected = false,
                                onClick = { onSearch(keyword) },
                                label = {
                                    Text(
                                        keyword,
                                        style = MaterialTheme.typography
                                            .labelLarge,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
        if (hotKeywords.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PhoneSectionTitle("热门搜索")
                    // 热搜编号 chip 换行流式（车机已修口径）
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        hotKeywords.forEachIndexed { index, hot ->
                            FilterChip(
                                selected = false,
                                onClick = { onSearch(hot.keyword) },
                                label = {
                                    Text(
                                        "${index + 1} ${hot.keyword}",
                                        style = MaterialTheme.typography
                                            .labelLarge,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
        if (history.isEmpty() && hotKeywords.isEmpty()) {
            item(key = "phone-search-initial-empty") {
                EmptyState(
                    "输入关键词搜索酷狗曲库，或点语音说出歌名",
                    modifier = animatedItemModifier(),
                    icon = Symbols.Material.Rounded.Filled.Search,
                )
            }
        }
    }
}

@Composable
private fun PhoneSearchResults(
    tab: PhoneSearchTab,
    keyword: String,
    songs: List<SongInfo>,
    playlists: List<PlaylistSummary>,
    albums: List<SearchAlbumResult>,
    artists: List<SearchArtistResult>,
    engine: PlayerEngine,
    currentHash: String?,
    isPlaying: Boolean,
    onNotice: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val openRoute = LocalPhoneOpenRoute.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val coverDp = phonePlaylistCoverDp(maxWidth.value)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                vertical = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            when (tab) {
                PhoneSearchTab.Song -> {
                    if (songs.isEmpty()) {
                        item(key = "phone-search-songs-empty") {
                            EmptyState(
                                "没有找到「$keyword」",
                                modifier = animatedItemModifier(),
                                icon = Symbols.Material.Rounded
                                    .Filled.Search,
                            )
                        }
                    } else {
                        itemsIndexed(
                            songs,
                            key = { index, song ->
                                song.hash.ifEmpty { "song-$index" } +
                                    "-" + index
                            },
                        ) { index, song ->
                            SongRow(
                                modifier = animatedItemModifier(),
                                groupIndex = index,
                                groupCount = songs.size,
                                song = song,
                                isCurrent = song.hash.isNotEmpty() &&
                                    song.hash == currentHash,
                                isPlaying = isPlaying,
                                onClick = {
                                    engine.playQueue(songs, index)
                                    onNotice("正在加载「${song.name}」")
                                },
                                onPlayNext = {
                                    if (engine.playNext(
                                            listOf(song),
                                        ) > 0
                                    ) {
                                        onNotice(
                                            "下一首播放「${song.name}」",
                                        )
                                    } else {
                                        onNotice("这首歌暂不可播放")
                                    }
                                },
                                onOpenArtist = songArtistRoute(song)
                                    ?.let { route ->
                                        { openRoute(route) }
                                    },
                                onOpenAlbum = songAlbumRoute(song)
                                    ?.let { route ->
                                        { openRoute(route) }
                                    },
                            )
                        }
                    }
                }
                PhoneSearchTab.Playlist -> {
                    if (playlists.isEmpty()) {
                        item(key = "phone-search-playlists-empty") {
                            EmptyState(
                                "没有找到歌单「$keyword」",
                                modifier = animatedItemModifier(),
                                icon = Symbols.Material.Rounded
                                    .Filled.Search,
                            )
                        }
                    } else {
                        items(
                            playlists.chunked(2),
                            key = { row ->
                                row.joinToString("-") {
                                    it.id.ifEmpty { it.title }
                                }
                            },
                        ) { rowPlaylists ->
                            Row(
                                modifier = animatedItemModifier()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement =
                                    Arrangement.spacedBy(
                                        Contract.PHONE_GRID_GAP_DP.dp,
                                    ),
                            ) {
                                rowPlaylists.forEach { playlist ->
                                    PhonePlaylistCard(
                                        playlist = playlist,
                                        coverDp = coverDp,
                                        onOpen = {
                                            openRoute(
                                                playlistRoute(playlist),
                                            )
                                        },
                                        onDirectPlay = {
                                            scope.launch {
                                                directPlayPlaylist(
                                                    engine, playlist,
                                                    false, onNotice,
                                                )
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(2 - rowPlaylists.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                PhoneSearchTab.Album -> {
                    if (albums.isEmpty()) {
                        item(key = "phone-search-albums-empty") {
                            EmptyState(
                                "没有找到专辑「$keyword」",
                                modifier = animatedItemModifier(),
                                icon = Symbols.Material.Rounded
                                    .Filled.Search,
                            )
                        }
                    } else {
                        items(
                            albums.chunked(2),
                            key = { row ->
                                row.joinToString("-") {
                                    it.albumId.ifEmpty { it.albumName }
                                }
                            },
                        ) { rowAlbums ->
                            Row(
                                modifier = animatedItemModifier()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement =
                                    Arrangement.spacedBy(
                                        Contract.PHONE_GRID_GAP_DP.dp,
                                    ),
                            ) {
                                rowAlbums.forEach { album ->
                                    Column(
                                        Modifier
                                            .weight(1f)
                                            .clickable {
                                                openRoute(
                                                    albumRoute(
                                                        album.albumId,
                                                        album.albumName,
                                                        album.coverUrl,
                                                        album.artistName,
                                                    ),
                                                )
                                            },
                                    ) {
                                        CoverImage(
                                            url = album.coverUrl,
                                            contentDescription =
                                                album.albumName,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(coverDp.dp)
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
                                                .titleMediumEmphasized
                                                .copy(
                                                    fontWeight =
                                                        FontWeight.SemiBold,
                                                ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val subtitle = listOfNotNull(
                                            album.artistName
                                                .takeIf { it.isNotEmpty() },
                                            album.songCount
                                                .takeIf { it > 0 }
                                                ?.let { "$it 首" },
                                        ).joinToString(" · ")
                                        if (subtitle.isNotEmpty()) {
                                            Text(
                                                subtitle,
                                                style = MaterialTheme
                                                    .typography.bodyMedium,
                                                color = MaterialTheme
                                                    .colorScheme
                                                    .onSurfaceVariant,
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                repeat(2 - rowAlbums.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                PhoneSearchTab.Artist -> {
                    if (artists.isEmpty()) {
                        item(key = "phone-search-artists-empty") {
                            EmptyState(
                                "没有找到歌手「$keyword」",
                                modifier = animatedItemModifier(),
                                icon = Symbols.Material.Rounded
                                    .Filled.Search,
                            )
                        }
                    } else {
                        items(
                            artists,
                            key = { it.id + it.name },
                        ) { artist ->
                            PhoneArtistRow(
                                name = artist.name,
                                subtitle = null,
                                avatarUrl = artist.avatarUrl,
                                onClick = {
                                    if (artist.id.isEmpty()) {
                                        onNotice(
                                            "「${artist.name}」暂无艺人页",
                                        )
                                    } else {
                                        openRoute(
                                            artistRoute(
                                                artist.id,
                                                artist.name,
                                                artist.avatarUrl,
                                            ),
                                        )
                                    }
                                },
                                modifier = animatedItemModifier()
                                    .padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 联想行（同车机口径）：歌曲图标+副标题「歌曲」+右上填回钮。 */
@Composable
private fun PhoneSuggestionRow(
    suggestion: String,
    groupIndex: Int,
    groupCount: Int,
    onSearch: () -> Unit,
    onFill: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedListItem(
        onClick = onSearch,
        shapes = ListItemDefaults.segmentedShapes(
            index = groupIndex,
            count = groupCount,
        ),
        modifier = modifier.fillMaxWidth(),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        leadingContent = {
            Icon(
                Symbols.Material.Rounded.Filled.MusicNote,
                contentDescription = "歌曲建议",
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
