@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.suiting.car.ui.phone

import com.suiting.car.data.networkHintText

import com.suiting.car.data.loadFailureText

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.suiting.car.kugou.ArtistAlbum
import com.suiting.car.kugou.FmClassGroup
import com.suiting.car.kugou.FmStation
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.PlaylistTag
import com.suiting.car.kugou.PlaylistTagGroup
import com.suiting.car.kugou.SearchArtistResult
import com.suiting.car.kugou.api.ContentApi
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.player.PlayerEngine
import com.suiting.car.ui.CardPlayButton
import com.suiting.car.ui.ChipCheckIcon
import com.suiting.car.ui.ContentRoute
import com.suiting.car.ui.RouteKind
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.EmptyState
import com.suiting.car.ui.ErrorState
import com.suiting.car.ui.HeroScrim
import com.suiting.car.ui.LoadingState
import com.suiting.car.ui.animatedItemModifier
import com.suiting.car.ui.directPlayPlaylist
import com.suiting.car.ui.discoverShouldCacheLoaded
import com.suiting.car.ui.discoverTabLoading
import com.suiting.car.ui.radioLoadOutcome
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.AccountCircle
import io.github.hlcaptain.symbols.material.rounded.vectors.Radio
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 手机发现（批2，定稿 02/03 屏）：歌单/专辑/歌手/电台四 tab
 * 官方 PrimaryTabRow，转场 slide+fade 与车机同口径（D5）。
 * 数据与车机 DiscoverPage 同接口（标签分组/推荐歌单/新碟/
 * 热门歌手/电台分组+推荐）；分类 chip 换行 FlowRow 不横滑
 * 裁切（车机已修口径同步）。精选宽卡 368×196 全宽压字、
 * 歌单卡方形封面 2 列。批4：点歌单/专辑/歌手/电台进详情
 * 路由；播放键直达真实播放，私人 FM 卡进 FM 页、播放键直达。
 */
private val PHONE_DISCOVER_TABS = listOf("歌单", "专辑", "歌手", "电台")

/** 进程级缓存：切目的地回来不重拉不闪加载态（同车机口径）。 */
private object PhoneDiscoverCache {
    var tagGroups: List<PlaylistTagGroup> = emptyList()
    var playlists: List<PlaylistSummary> = emptyList()
    var playlistsLoadedFor: Pair<String, Int>? = null
    var albums: List<ArtistAlbum> = emptyList()
    var albumsLoaded: Boolean = false
    var singers: List<SearchArtistResult> = emptyList()
    var singersLoaded: Boolean = false
    var radioGroups: List<FmClassGroup> = emptyList()
    var radioRecommended: List<FmStation> = emptyList()
    var radioLoaded: Boolean = false
}

@Composable
internal fun PhoneDiscoverPage(
    engine: PlayerEngine,
    account: com.suiting.car.ui.AccountController,
    onNotice: (String) -> Unit,
) {
    val openRoute = LocalPhoneOpenRoute.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedTagId by rememberSaveable { mutableStateOf("") }
    var selectedTagName by rememberSaveable {
        mutableStateOf(PlaylistTag.ALL.name)
    }
    var tagGroups by remember {
        mutableStateOf(PhoneDiscoverCache.tagGroups)
    }
    var tagGroupsError by remember { mutableStateOf<String?>(null) }
    var playlists by remember {
        mutableStateOf(PhoneDiscoverCache.playlists)
    }
    var loading by remember {
        mutableStateOf(PhoneDiscoverCache.playlistsLoadedFor == null)
    }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }
    // 批C 中11：歌单标签筛选态返回先回「全部」，再交壳层回首页
    BackHandler(
        enabled = selectedTab == 0 && selectedTagId.isNotEmpty(),
    ) {
        selectedTagId = ""
        selectedTagName = PlaylistTag.ALL.name
    }
    var albums by remember { mutableStateOf(PhoneDiscoverCache.albums) }
    var albumsLoaded by remember {
        mutableStateOf(PhoneDiscoverCache.albumsLoaded)
    }
    var albumsLoading by remember { mutableStateOf(false) }
    var albumsError by remember { mutableStateOf<String?>(null) }
    var singers by remember { mutableStateOf(PhoneDiscoverCache.singers) }
    var singersLoaded by remember {
        mutableStateOf(PhoneDiscoverCache.singersLoaded)
    }
    var singersLoading by remember { mutableStateOf(false) }
    var singersError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey) {
        if (PhoneDiscoverCache.tagGroups.isNotEmpty() && reloadKey == 0) {
            tagGroups = PhoneDiscoverCache.tagGroups
            return@LaunchedEffect
        }
        val result = runCatching {
            ContentApi.playlistTagGroups(engine.kgClientRef.http)
        }.getOrNull()
        // 批B 同类静默失败：标签组失败明示可重试，不只剩「全部」
        when (result) {
            is KgApiResult.Success -> {
                tagGroups = result.value
                PhoneDiscoverCache.tagGroups = result.value
                tagGroupsError = null
            }
            is KgApiResult.Failure -> tagGroupsError =
                "歌单分类加载失败 错误码 " +
                    "${result.errorCode ?: result.status}"
            null -> tagGroupsError = loadFailureText("歌单分类加载")
        }
    }

    LaunchedEffect(selectedTagId, reloadKey) {
        if (PhoneDiscoverCache.playlistsLoadedFor ==
            (selectedTagId to reloadKey)
        ) {
            playlists = PhoneDiscoverCache.playlists
            loading = false
            return@LaunchedEffect
        }
        loading = playlists.isEmpty()
        error = null
        val client = engine.kgClientRef
        val result = runCatching {
            if (selectedTagId.isEmpty()) {
                ContentApi.recommendedPlaylists(client)
            } else {
                ContentApi.playlistsByTag(client.http, selectedTagId)
            }
        }.getOrNull()
        when (result) {
            is KgApiResult.Success -> {
                playlists = result.value
                PhoneDiscoverCache.playlists = result.value
                PhoneDiscoverCache.playlistsLoadedFor =
                    selectedTagId to reloadKey
            }
            is KgApiResult.Failure -> {
                playlists = emptyList()
                error = "歌单加载失败 错误码 " +
                    "${result.errorCode ?: result.status}"
            }
            null -> {
                playlists = emptyList()
                error = loadFailureText("歌单加载")
            }
        }
        loading = false
    }

    LaunchedEffect(selectedTab, reloadKey) {
        val client = engine.kgClientRef
        if (selectedTab == 1 && !albumsLoaded) {
            albumsLoading = true
            albumsError = null
            val albumsResult = runCatching {
                ContentApi.newAlbums(client)
            }.getOrNull()
            when (albumsResult) {
                is KgApiResult.Success -> {
                    albums = albumsResult.value
                    PhoneDiscoverCache.albums = albumsResult.value
                }
                is KgApiResult.Failure -> {
                    albums = emptyList()
                    albumsError = "专辑加载失败 错误码 " +
                        "${albumsResult.errorCode ?: albumsResult.status}"
                }
                null -> {
                    albums = emptyList()
                    albumsError = loadFailureText("专辑加载")
                }
            }
            // 批B 中6：失败不置 Loaded/不写缓存，重进自动重试、
            // 错误态重试钮可达，不再假空「暂无专辑」
            if (discoverShouldCacheLoaded(
                    albumsResult is KgApiResult.Success,
                )
            ) {
                albumsLoaded = true
                PhoneDiscoverCache.albumsLoaded = true
            }
            albumsLoading = false
        }
        if (selectedTab == 2 && !singersLoaded) {
            singersLoading = true
            singersError = null
            val singersResult = runCatching {
                ContentApi.singerList(client)
            }.getOrNull()
            when (singersResult) {
                is KgApiResult.Success -> {
                    singers = singersResult.value
                    PhoneDiscoverCache.singers = singersResult.value
                }
                is KgApiResult.Failure -> {
                    singers = emptyList()
                    singersError = "歌手加载失败 错误码 " +
                        "${singersResult.errorCode ?: singersResult.status}"
                }
                null -> {
                    singers = emptyList()
                    singersError = loadFailureText("歌手加载")
                }
            }
            if (discoverShouldCacheLoaded(
                    singersResult is KgApiResult.Success,
                )
            ) {
                singersLoaded = true
                PhoneDiscoverCache.singersLoaded = true
            }
            singersLoading = false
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
            PhonePageHeader(
                title = "发现",
                subtitle = "新歌、歌单与电台",
                trailing = {
                    androidx.compose.material3.IconButton(
                        onClick = {
                            openRoute(ContentRoute(RouteKind.Account))
                        },
                        modifier = Modifier.size(
                            Contract.TOUCH_TARGET_MIN_DP.dp,
                        ),
                    ) {
                        val avatar = account.avatarUrl
                        if (!avatar.isNullOrEmpty()) {
                            CoverImage(
                                url = avatar,
                                contentDescription = "账号头像",
                                modifier = Modifier
                                    .size(
                                        Contract.ICON_BUTTON_LARGE_DP.dp,
                                    )
                                    .clip(CircleShape),
                            )
                        } else {
                            Icon(
                                Symbols.Material.Rounded.Filled
                                    .AccountCircle,
                                contentDescription = "账号",
                                modifier = Modifier.size(
                                    Contract.ICON_SIZE_LARGE_DP.dp,
                                ),
                            )
                        }
                    }
                },
            )
        }
        PhoneTabRow(
            tabs = PHONE_DISCOVER_TABS,
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it },
        )
        PhoneTabContent(
            selectedIndex = selectedTab,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { tab ->
            when (tab) {
                0 -> PhoneDiscoverPlaylistsTab(
                    engine = engine,
                    tagGroups = tagGroups,
                    tagGroupsError = tagGroupsError,
                    selectedTagId = selectedTagId,
                    selectedTagName = selectedTagName,
                    playlists = playlists,
                    loading = loading,
                    error = error,
                    onSelectTag = { tag ->
                        selectedTagId = tag.id
                        selectedTagName = tag.name
                    },
                    onRetry = { reloadKey++ },
                    onNotice = onNotice,
                )
                1 -> PhoneDiscoverAlbumsTab(
                    albums = albums,
                    loading = discoverTabLoading(
                        albumsLoading,
                        albumsLoaded,
                        albumsError,
                    ),
                    error = albumsError,
                    onRetry = {
                        albumsLoaded = false
                        PhoneDiscoverCache.albumsLoaded = false
                        reloadKey++
                    },
                    onNotice = onNotice,
                )
                2 -> PhoneDiscoverSingersTab(
                    singers = singers,
                    loading = discoverTabLoading(
                        singersLoading,
                        singersLoaded,
                        singersError,
                    ),
                    error = singersError,
                    onRetry = {
                        singersLoaded = false
                        PhoneDiscoverCache.singersLoaded = false
                        reloadKey++
                    },
                    onNotice = onNotice,
                )
                else -> PhoneRadioTab(engine = engine, onNotice = onNotice)
            }
        }
    }
}

@Composable
private fun DiscoverTagChip(
    tag: PlaylistTag,
    selected: Boolean,
    onSelectTag: (PlaylistTag) -> Unit,
) {
    val chipMotion = MaterialTheme.motionScheme
    FilterChip(
        selected = selected,
        onClick = { onSelectTag(tag) },
        label = {
            Text(
                tag.name,
                style = MaterialTheme.typography.labelLarge,
            )
        },
        leadingIcon = {
            AnimatedVisibility(
                visible = selected,
                enter = expandHorizontally(
                    animationSpec = chipMotion.fastSpatialSpec(),
                ) + fadeIn(
                    animationSpec = chipMotion.fastEffectsSpec(),
                ),
                exit = shrinkHorizontally(
                    animationSpec = chipMotion.fastSpatialSpec(),
                ) + fadeOut(
                    animationSpec = chipMotion.fastEffectsSpec(),
                ),
            ) {
                ChipCheckIcon()
            }
        },
    )
}

@Composable
private fun PhoneDiscoverPlaylistsTab(
    engine: PlayerEngine,
    tagGroups: List<PlaylistTagGroup>,
    tagGroupsError: String?,
    selectedTagId: String,
    selectedTagName: String,
    playlists: List<PlaylistSummary>,
    loading: Boolean,
    error: String?,
    onSelectTag: (PlaylistTag) -> Unit,
    onRetry: () -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (tagGroupsError != null) {
                item(key = "phone-discover-tag-groups-error") {
                    ErrorState(tagGroupsError, animatedItemModifier(), phoneLayout = true) {
                        onRetry()
                    }
                }
            }
            item {
                // 批D 附录 P12：chip 组名独立行（不再内联挤在
                // chip 流里），每组组名一行+chip 换行
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DiscoverTagChip(
                            tag = PlaylistTag.ALL,
                            selected = PlaylistTag.ALL.id ==
                                selectedTagId,
                            onSelectTag = onSelectTag,
                        )
                    }
                    tagGroups.forEach { group ->
                        Text(
                            group.name,
                            style = MaterialTheme.typography.labelMedium
                                .copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement =
                                Arrangement.spacedBy(8.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(8.dp),
                        ) {
                            group.tags.forEach { tag ->
                                DiscoverTagChip(
                                    tag = tag,
                                    selected = tag.id == selectedTagId,
                                    onSelectTag = onSelectTag,
                                )
                            }
                        }
                    }
                }
            }
            when {
                loading -> item(key = "phone-discover-loading") {
                    LoadingState(phoneLayout = true, modifier = animatedItemModifier())
                }
                error != null -> item(key = "phone-discover-error") {
                    ErrorState(error, animatedItemModifier(), phoneLayout = true) { onRetry() }
                }
                playlists.isEmpty() -> item(key = "phone-discover-empty") {
                    EmptyState(
                        phoneLayout = true,
                        "「$selectedTagName」暂无歌单",
                        modifier = animatedItemModifier(),
                    )
                }
                else -> {
                    item {
                        val featured = playlists.first()
                        PhoneFeatureCard(
                            playlist = featured,
                            onOpen = {
                                openRoute(playlistRoute(featured))
                            },
                            onDirectPlay = {
                                scope.launch {
                                    directPlayPlaylist(
                                        engine, featured, false, onNotice,
                                    )
                                }
                            },
                        )
                    }
                    items(
                        playlists.drop(1).chunked(2),
                        key = { row ->
                            row.joinToString("-") {
                                it.id.ifEmpty { it.title }
                            }
                        },
                    ) { rowPlaylists ->
                        Row(
                            modifier = animatedItemModifier(),
                            horizontalArrangement = Arrangement.spacedBy(
                                Contract.PHONE_GRID_GAP_DP.dp,
                            ),
                        ) {
                            rowPlaylists.forEach { playlist ->
                                PhonePlaylistCard(
                                    playlist = playlist,
                                    coverDp = coverDp,
                                    onOpen = {
                                        openRoute(playlistRoute(playlist))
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
        }
    }
}

/** 精选宽卡 368×196（D-P10）：全宽封面压字+右下播放键 44。 */
@Composable
private fun PhoneFeatureCard(
    playlist: PlaylistSummary,
    onOpen: () -> Unit,
    onDirectPlay: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(Contract.PHONE_FEATURE_CARD_HEIGHT_DP.dp)
            .clip(
                RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
            )
            .clickable { onOpen() },
    ) {
        CoverImage(
            url = playlist.coverUrl,
            contentDescription = playlist.title,
            modifier = Modifier.fillMaxSize(),
        )
        HeroScrim(bottomAlpha = 0.55f, transparentFraction = 0.55f)
        Text(
            "编辑精选",
            style = MaterialTheme.typography.labelMedium
                .copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
                .fillMaxWidth(),
        ) {
            Text(
                playlist.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(
                playlist.songCount?.takeIf { it > 0 }?.let { "$it 首" },
                playlist.subtitleWithPlayCount()
                    .takeIf { it.isNotEmpty() },
            ).joinToString(" · ")
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        CardPlayButton(
            description = "播放${playlist.title}",
            onClick = onDirectPlay,
            sizeDp = Contract.PHONE_CARD_PLAY_BUTTON_DP,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        )
    }
}

@Composable
private fun PhoneDiscoverAlbumsTab(
    albums: List<ArtistAlbum>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val openRoute = LocalPhoneOpenRoute.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val coverDp = phonePlaylistCoverDp(maxWidth.value)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                vertical = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { PhoneSectionTitle("新碟上架") }
            when {
                loading -> item(key = "phone-albums-loading") {
                    LoadingState(
                        phoneLayout = true,
                        "正在加载专辑…",
                        modifier = animatedItemModifier(),
                    )
                }
                error != null -> item(key = "phone-albums-error") {
                    ErrorState(error, animatedItemModifier(), phoneLayout = true) { onRetry() }
                }
                albums.isEmpty() -> item(key = "phone-albums-empty") {
                    EmptyState(
                        phoneLayout = true,
                        "暂无新碟",
                        modifier = animatedItemModifier(),
                    )
                }
                else -> items(
                    albums.chunked(2),
                    key = { row ->
                        row.joinToString("-") { it.id.ifEmpty { it.name } }
                    },
                ) { rowAlbums ->
                    Row(
                        modifier = animatedItemModifier(),
                        horizontalArrangement = Arrangement.spacedBy(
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
                                                album.id,
                                                album.name,
                                                album.coverUrl,
                                                album.authorName,
                                            ),
                                        )
                                    },
                            ) {
                                CoverImage(
                                    url = album.coverUrl,
                                    contentDescription = album.name,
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
                                    album.name,
                                    style = MaterialTheme.typography
                                        .titleMediumEmphasized
                                        .copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitle = listOfNotNull(
                                    album.authorName
                                        ?.takeIf { it.isNotEmpty() },
                                    album.publishDate
                                        ?.takeIf { it.isNotEmpty() },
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
                        repeat(2 - rowAlbums.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneDiscoverSingersTab(
    singers: List<SearchArtistResult>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val openRoute = LocalPhoneOpenRoute.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
            vertical = 12.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { PhoneSectionTitle("热门歌手") }
        when {
            loading -> item(key = "phone-singers-loading") {
                LoadingState(
                    phoneLayout = true,
                    "正在加载歌手…",
                    modifier = animatedItemModifier(),
                )
            }
            error != null -> item(key = "phone-singers-error") {
                ErrorState(error, animatedItemModifier(), phoneLayout = true) { onRetry() }
            }
            singers.isEmpty() -> item(key = "phone-singers-empty") {
                EmptyState("暂无歌手", phoneLayout = true, modifier = animatedItemModifier())
            }
            else -> items(
                singers,
                key = { it.id + it.name },
            ) { singer ->
                PhoneArtistRow(
                    name = singer.name,
                    subtitle = "热门歌手",
                    avatarUrl = singer.avatarUrl,
                    onClick = {
                        if (singer.id.isEmpty()) {
                            onNotice("「${singer.name}」暂无艺人页")
                        } else {
                            openRoute(
                                artistRoute(
                                    singer.id,
                                    singer.name,
                                    singer.avatarUrl,
                                ),
                            )
                        }
                    },
                    modifier = animatedItemModifier(),
                )
            }
        }
    }
}

/**
 * 电台 tab（定稿 03 屏）：私人 FM 卡进 FM 页（播放键直达）、
 * 推荐电台与分组电台真实数据；点电台站进站页，播放键直达。
 */
@Composable
private fun PhoneRadioTab(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
) {
    var groups by remember {
        mutableStateOf(PhoneDiscoverCache.radioGroups)
    }
    var recommended by remember {
        mutableStateOf(PhoneDiscoverCache.radioRecommended)
    }
    var loading by remember {
        mutableStateOf(!PhoneDiscoverCache.radioLoaded)
    }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val openRoute = LocalPhoneOpenRoute.current

    LaunchedEffect(reloadKey) {
        if (PhoneDiscoverCache.radioLoaded && reloadKey == 0) {
            groups = PhoneDiscoverCache.radioGroups
            recommended = PhoneDiscoverCache.radioRecommended
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        val client = engine.kgClientRef
        val (groupsResult, recommendedResult) = coroutineScope {
            val groupsDeferred = async {
                runCatching {
                    ContentApi.fmClassGroups(client)
                }.getOrNull()
            }
            val recommendedDeferred = async {
                runCatching {
                    ContentApi.fmRecommendedStations(client)
                }.getOrNull()
            }
            groupsDeferred.await() to recommendedDeferred.await()
        }
        var loadedGroups =
            (groupsResult as? KgApiResult.Success)?.value.orEmpty()
        var loadedRecommended =
            (recommendedResult as? KgApiResult.Success)?.value.orEmpty()
        val missingIds = (loadedRecommended +
            loadedGroups.flatMap { it.stations })
            .filter { it.artworkUrl.isNullOrEmpty() }
            .map { it.id }
            .distinct()
            .take(60)
        if (missingIds.isNotEmpty()) {
            val images = runCatching {
                (ContentApi.fmImages(client, missingIds)
                    as? KgApiResult.Success)?.value
            }.getOrNull().orEmpty()
            if (images.isNotEmpty()) {
                fun merge(station: FmStation): FmStation {
                    val image = images[station.id] ?: return station
                    return station.copy(
                        imageUrl = image.imageUrl ?: station.imageUrl,
                        bannerUrl = image.bannerUrl ?: station.bannerUrl,
                    )
                }
                loadedRecommended = loadedRecommended.map(::merge)
                loadedGroups = loadedGroups.map { group ->
                    group.copy(stations = group.stations.map(::merge))
                }
            }
        }
        groups = loadedGroups
        recommended = loadedRecommended
        // 批B 同类部分失败：双路结局判定——部分失败明示且不写
        // 缓存（重进重试），双成功全空呈真空态不报假错误，
        // 有失败全空错误态可重试（旧一律「加载失败」+部分静默缓存）
        when (
            radioLoadOutcome(
                groupsSuccess = groupsResult is KgApiResult.Success,
                recommendedSuccess =
                    recommendedResult is KgApiResult.Success,
                groupsEmpty = loadedGroups.isEmpty(),
                recommendedEmpty = loadedRecommended.isEmpty(),
            )
        ) {
            "content", "empty" -> {
                PhoneDiscoverCache.radioGroups = loadedGroups
                PhoneDiscoverCache.radioRecommended = loadedRecommended
                PhoneDiscoverCache.radioLoaded = true
            }
            "partial" -> onNotice("部分电台加载失败，重进本页重试")
            else -> {
                val failure = (groupsResult as? KgApiResult.Failure)
                    ?: (recommendedResult as? KgApiResult.Failure)
                error = if (failure != null) {
                    "电台加载失败 错误码 " +
                        "${failure.errorCode ?: failure.status}"
                } else {
                    loadFailureText("电台加载")
                }
            }
        }
        loading = false
    }

    fun directPlayStation(station: FmStation) {
        scope.launch {
            onNotice("正在加载「${station.name}」…")
            when (val r = runCatching {
                ContentApi.fmSongs(engine.kgClientRef, station)
            }.getOrNull()) {
                is KgApiResult.Success -> {
                    if (r.value.isEmpty()) {
                        onNotice("「${station.name}」暂无可播放歌曲")
                    } else {
                        engine.playQueue(r.value, 0)
                        onNotice("正在加载「${station.name}」")
                    }
                }
                is KgApiResult.Failure ->
                    onNotice(
                        "加载失败 错误码 ${r.errorCode ?: r.status}",
                    )
                null -> onNotice(loadFailureText("加载"))
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
            vertical = 12.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(
                        RoundedCornerShape(
                            Contract.SHAPE_EXTRA_LARGE_DP.dp,
                        ),
                    )
                    .clickable {
                        openRoute(
                            ContentRoute(
                                kind = RouteKind.PersonalFm,
                                title = "私人 FM",
                            ),
                        )
                    },
                shape = RoundedCornerShape(
                    Contract.SHAPE_EXTRA_LARGE_DP.dp,
                ),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        Modifier
                            .size(Contract.TOUCH_TARGET_MIN_DP.dp)
                            .clip(CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Symbols.Material.Rounded.Filled.Radio,
                            contentDescription = "私人 FM",
                            tint = MaterialTheme.colorScheme
                                .onPrimaryContainer,
                            modifier = Modifier.size(
                                Contract.ICON_SIZE_LARGE_DP.dp,
                            ),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "私人 FM",
                            style = MaterialTheme.typography
                                .titleLargeEmphasized
                                .copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme
                                .onPrimaryContainer,
                        )
                        Text(
                            "为你无限播放",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme
                                .onPrimaryContainer,
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .size(Contract.PHONE_CARD_PLAY_BUTTON_DP.dp)
                            .clip(CircleShape)
                            .clickable {
                                scope.launch {
                                    onNotice("正在为你选歌…")
                                    when (val r = runCatching {
                                        ContentApi.personalFm(
                                            engine.kgClientRef,
                                        )
                                    }.getOrNull()) {
                                        is KgApiResult.Success -> {
                                            if (r.value.isEmpty()) {
                                                onNotice("私人 FM 暂无推荐")
                                            } else {
                                                engine.playQueue(r.value, 0)
                                                onNotice("开始收听私人 FM")
                                            }
                                        }
                                        is KgApiResult.Failure -> onNotice(
                                            "私人 FM 加载失败 错误码 " +
                                                "${r.errorCode ?: r.status}",
                                        )
                                        null -> onNotice(
                                            "私人 FM 加载失败，" +
                                                networkHintText(),
                                        )
                                    }
                                }
                            },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Symbols.Material.Rounded.Filled.PlayArrow,
                                contentDescription = "开始收听私人 FM",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(
                                    Contract.ICON_SIZE_DP.dp,
                                ),
                            )
                        }
                    }
                }
            }
        }
        when {
            loading -> item(key = "phone-radio-loading") {
                LoadingState(phoneLayout = true, modifier = animatedItemModifier())
            }
            error != null -> item(key = "phone-radio-error") {
                ErrorState(error!!, animatedItemModifier(), phoneLayout = true) {
                    PhoneDiscoverCache.radioLoaded = false
                    reloadKey++
                }
            }
            else -> {
                if (recommended.isEmpty() && groups.isEmpty()) {
                    item(key = "phone-radio-empty") {
                        EmptyState(
                            phoneLayout = true,
                            "暂无电台",
                            modifier = animatedItemModifier(),
                        )
                    }
                }
                if (recommended.isNotEmpty()) {
                    item { PhoneSectionTitle("推荐电台") }
                    items(
                        recommended,
                        key = { it.id.ifEmpty { it.name } },
                    ) { station ->
                        PhoneStationRow(
                            station = station,
                            onOpen = {
                                openRoute(
                                    ContentRoute(
                                        kind = RouteKind.FmStation,
                                        id = station.id,
                                        title = station.name,
                                        coverUrl = station.artworkUrl,
                                        subtitle = station.subtitle,
                                        extra = station.type.toString(),
                                    ),
                                )
                            },
                            onDirectPlay = { directPlayStation(station) },
                            modifier = animatedItemModifier(),
                        )
                    }
                }
                groups.forEach { group ->
                    item(key = "radio-group-${group.id}") {
                        PhoneSectionTitle(group.name)
                    }
                    items(
                        group.stations,
                        key = { group.id + "-" + it.id.ifEmpty { it.name } },
                    ) { station ->
                        PhoneStationRow(
                            station = station,
                            onOpen = {
                                openRoute(
                                    ContentRoute(
                                        kind = RouteKind.FmStation,
                                        id = station.id,
                                        title = station.name,
                                        coverUrl = station.artworkUrl,
                                        subtitle = station.subtitle,
                                        extra = station.type.toString(),
                                    ),
                                )
                            },
                            onDirectPlay = { directPlayStation(station) },
                            modifier = animatedItemModifier(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneStationRow(
    station: FmStation,
    onOpen: () -> Unit,
    onDirectPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp))
            .clickable { onOpen() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CoverImage(
                url = station.artworkUrl,
                contentDescription = station.name,
                modifier = Modifier
                    .size(Contract.PHONE_ARTIST_AVATAR_DP.dp)
                    .clip(
                        RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
                    ),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    station.name,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = station.subtitle
                if (!subtitle.isNullOrEmpty()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            CardPlayButton(
                description = "播放${station.name}",
                onClick = onDirectPlay,
                sizeDp = Contract.PHONE_CARD_PLAY_BUTTON_DP,
            )
        }
    }
}
