// 歌曲列表页脚手架：通栏 Hero 252 + 浮动操作条 + 定位/排序/多选矩阵。
// 规格：v14 详情屏（Hero 252、浮动操作条、播放全部+随机、定位/排序/多选）、
// car_song_list_actions.dart 矩阵与多选批量栏（下一首/加入歌单/收藏/播放所选）。
// S-16：排序/多选/筛选词 rememberSaveable，列表滚动 rememberLazyListState 自带保持。
package com.suiting.car.ui

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.Check
import io.github.hlcaptain.symbols.material.rounded.vectors.Clear
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.Search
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.suiting.car.kugou.SongInfo
import com.suiting.car.player.PlayerEngine
import kotlinx.coroutines.launch

@Composable
fun SongListScaffold(
    title: String,
    subtitle: String?,
    coverUrl: String?,
    kind: SongListKind,
    songs: List<SongInfo>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    openRoute: (ContentRoute) -> Unit,
    heroKicker: String? = null,
    showFilter: Boolean = false,
    showNumbers: Boolean = false,
    emphasizeTopNumbers: Boolean = false,
    defaultSortLabel: String = "默认排序",
    extraActionLabel: String? = null,
    onExtraAction: (() -> Unit)? = null,
) {
    val playerState by engine.state.collectAsState()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var sortModeName by rememberSaveable { mutableStateOf(SongSortMode.DefaultOrder.name) }
    val sortMode = SongSortMode.fromName(sortModeName)
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selectAll by rememberSaveable { mutableStateOf(false) }
    var selectedKeys by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var excludedKeys by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var sortMenuOpen by rememberSaveable { mutableStateOf(false) }

    val selection = SongSelectionState(
        selecting = selecting,
        selectAll = selectAll,
        selected = selectedKeys.toSet(),
        excluded = excludedKeys.toSet(),
    )
    fun applySelection(next: SongSelectionState) {
        selecting = next.selecting
        selectAll = next.selectAll
        selectedKeys = next.selected.toList()
        excludedKeys = next.excluded.toList()
    }

    val filtered = if (showFilter && filterQuery.isNotBlank()) {
        val q = filterQuery.trim()
        songs.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.singer.contains(q, ignoreCase = true) ||
                it.albumName.contains(q, ignoreCase = true)
        }
    } else {
        songs
    }
    val displayed = if (kind.hasSort) filtered.sortedByMode(sortMode) else filtered
    val playablePool = displayed.filter { it.hash.isNotEmpty() }
    val currentHash = playerState.current?.hash

    fun playFrom(song: SongInfo) {
        if (song.hash.isEmpty()) {
            onNotice("这首歌暂不可播放")
            return
        }
        val index = playablePool.indexOfFirst { it.hash == song.hash }
        if (index >= 0) {
            engine.playQueue(playablePool, index)
            onNotice("播放「${song.name}」")
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // 通栏 Hero 252
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(Contract.HERO_HEIGHT_DP.dp)
                    .clip(
                        RoundedCornerShape(
                            bottomStart = Contract.SHAPE_EXTRA_LARGE_DP.dp,
                            bottomEnd = Contract.SHAPE_EXTRA_LARGE_DP.dp,
                        ),
                    ),
            ) {
                CoverBackdrop(url = coverUrl)
                HeroScrim()
                Surface(
                    modifier = Modifier
                        .padding(20.dp)
                        .size(Contract.SIDE_BUTTON_DP.dp)
                        .clickable { onBack() },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Symbols.Material.Rounded.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = coverTextColor(),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 32.dp, vertical = 28.dp),
                ) {
                    if (!heroKicker.isNullOrEmpty()) {
                        Text(
                            heroKicker,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.14.em,
                            ),
                            color = coverTextColor(0.9f),
                        )
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineLargeEmphasized
                            .copy(
                                fontSize = Contract.HERO_TITLE_FONT_SP.sp,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                        color = coverTextColor(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrEmpty()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = coverTextColor(0.92f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 浮动操作条（上移叠 Hero 底边，v14 .herobar margin-top:-28）
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .offset(y = (-28).dp),
                shape = RoundedCornerShape(percent = 50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 6.dp,
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (selecting) {
                        Checkbox(
                            checked = selection.allSelected(playablePool),
                            onCheckedChange = {
                                applySelection(selection.toggleSelectAll(playablePool))
                            },
                        )
                        Text("全选", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "已选 ${selection.count(playablePool)} 首",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { applySelection(selection.exit()) },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Icon(
                                Symbols.Material.Rounded.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("完成", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        Button(
                            onClick = {
                                if (playablePool.isEmpty()) {
                                    onNotice("暂无可播放歌曲")
                                } else {
                                    engine.playQueue(playablePool, 0)
                                    onNotice("播放全部 ${playablePool.size} 首")
                                }
                            },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Icon(
                                Symbols.Material.Rounded.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("播放全部", style = MaterialTheme.typography.bodyMedium)
                        }
                        FilledTonalButton(
                            onClick = {
                                if (playablePool.isEmpty()) {
                                    onNotice("暂无可播放歌曲")
                                } else {
                                    engine.playQueue(playablePool.shuffled(), 0)
                                    onNotice("随机播放 ${playablePool.size} 首")
                                }
                            },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("随机", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (extraActionLabel != null && onExtraAction != null) {
                            FilledTonalButton(
                                onClick = onExtraAction,
                                modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                            ) {
                                Text(extraActionLabel, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            "共 ${displayed.size} 首",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(
                            onClick = {
                                val index = locateCurrentIndex(displayed, currentHash)
                                if (index < 0) {
                                    onNotice("当前播放不在此列表")
                                } else {
                                    scope.launch { listState.animateScrollToItem(index) }
                                }
                            },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("定位", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (kind.hasSort) {
                            Box {
                                TextButton(
                                    onClick = { sortMenuOpen = true },
                                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                                ) {
                                    Text("排序", style = MaterialTheme.typography.labelLarge)
                                }
                                CanvasDropdownMenu(
                                    expanded = sortMenuOpen,
                                    onDismissRequest = { sortMenuOpen = false },
                                ) {
                                    SongSortMode.entries.forEach { mode ->
                                        CanvasDropdownMenuItem(
                                            text = {
                                                Text(mode.labelWithDefault(defaultSortLabel), style = MaterialTheme.typography.labelLarge)
                                            },
                                            leadingIcon = if (mode == sortMode) {
                                                { ChipCheckIcon() }
                                            } else {
                                                null
                                            },
                                            onClick = {
                                                sortModeName = mode.name
                                                sortMenuOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        TextButton(
                            onClick = { applySelection(selection.enter()) },
                            enabled = playablePool.isNotEmpty(),
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("多选", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (showFilter) {
                // 详情内搜官方 SearchBar（自查 C 段）
                CanvasSearchBar(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    onSearch = { filterQuery = it },
                    placeholder = "在歌单内搜索",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal =
                                Contract.PANE_PADDING_HORIZONTAL_DP.dp,
                        ),
                )
                Spacer(Modifier.height(12.dp))
            }

            Box(Modifier.weight(1f)) {
                when {
                    loading && displayed.isEmpty() -> LoadingState()
                    error != null && displayed.isEmpty() -> ErrorState(error, onRetry)
                    displayed.isEmpty() -> EmptyState(
                        if (filterQuery.isNotBlank()) "没有匹配「$filterQuery」的歌曲"
                        else "暂无歌曲",
                    )
                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
                            end = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
                            top = 4.dp,
                            bottom = if (selecting) 96.dp else 32.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(
                            displayed,
                            key = { index, song ->
                                "${SongSelectionState.keyOf(song)}_$index"
                            },
                        ) { index, song ->
                            SongRow(
                                groupIndex = index,
                                groupCount = displayed.size,
                                song = song,
                                isCurrent = song.hash.isNotEmpty() &&
                                    song.hash == currentHash,
                                isPlaying = playerState.isPlaying,
                                onClick = { playFrom(song) },
                                numberLabel = if (showNumbers) "${index + 1}" else null,
                                numberEmphasis = emphasizeTopNumbers && index < 3,
                                selecting = selecting,
                                selected = selection.isSelected(song),
                                onToggleSelect = {
                                    applySelection(selection.toggle(song))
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
                                                        .takeIf { it.isNotEmpty() },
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
                                                        .takeIf { it.isNotEmpty() },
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
        }

        // 多选底部批量栏（下一首 / 加入歌单 / 收藏 / 播放所选，v14 多选态屏）
        var addToPlaylistOpen by rememberSaveable { mutableStateOf(false) }
        if (selecting) {
            val selectedSongs = selection.selectedSongs(playablePool)
            val account = LocalAccount.current
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 16.dp),
                shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 8.dp,
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            engine.playNext(selectedSongs)
                            onNotice("已加入下一首 ${selectedSongs.size} 首")
                            applySelection(selection.exit())
                        },
                        enabled = selectedSongs.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("下一首", style = MaterialTheme.typography.labelLarge)
                    }
                    FilledTonalButton(
                        onClick = { addToPlaylistOpen = true },
                        enabled = selectedSongs.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("加入歌单", style = MaterialTheme.typography.labelLarge)
                    }
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                onNotice(
                                    account?.favoriteSongs(selectedSongs)
                                        ?: "登录后才能收藏，点右上账号扫码登录",
                                )
                                applySelection(selection.exit())
                            }
                        },
                        enabled = selectedSongs.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("收藏", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = {
                            engine.playQueue(selectedSongs, 0)
                            onNotice("播放所选 ${selectedSongs.size} 首")
                            applySelection(selection.exit())
                        },
                        enabled = selectedSongs.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("播放所选", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        if (addToPlaylistOpen) {
            AddToPlaylistSheet(
                songs = selection.selectedSongs(playablePool),
                onDismiss = {
                    addToPlaylistOpen = false
                    applySelection(selection.exit())
                },
            )
        }
    }
}
