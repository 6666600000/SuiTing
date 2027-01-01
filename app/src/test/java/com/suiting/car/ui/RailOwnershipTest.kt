// 批1 rail 选中归属单测（裁决 C14）：二级页保持所属目的地，
// 恒有一项选中；歌词/登录保持进入前（routeKind=null）。
package com.suiting.car.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class RailOwnershipTest {

    @Test
    fun libraryRoutesKeepLibrarySelected() {
        for (kind in listOf(
            RouteKind.CollectedPlaylists,
            RouteKind.CollectedAlbums,
            RouteKind.Cloud,
            RouteKind.Recent,
            RouteKind.Follows,
            RouteKind.Account,
        )) {
            assertEquals(
                Destination.Library,
                railOwner(Destination.Settings, kind),
            )
            assertEquals(
                Destination.Library,
                railOwner(Destination.Library, kind),
            )
        }
    }

    @Test
    fun discoverRoutesKeepDiscoverSelected() {
        for (kind in listOf(
            RouteKind.RankList,
            RouteKind.Rank,
            RouteKind.Radio,
            RouteKind.FmStation,
            RouteKind.PersonalFm,
        )) {
            assertEquals(
                Destination.Discover,
                railOwner(Destination.Home, kind),
            )
        }
    }

    @Test
    fun artistAlbumKeepSourceDestination() {
        assertEquals(
            Destination.Search,
            railOwner(Destination.Search, RouteKind.Artist),
        )
        assertEquals(
            Destination.Library,
            railOwner(Destination.Library, RouteKind.Album),
        )
        assertEquals(
            Destination.Discover,
            railOwner(Destination.Settings, RouteKind.Artist),
        )
    }

    @Test
    fun playlistAndTopLevelKeepDestination() {
        assertEquals(
            Destination.Home,
            railOwner(Destination.Home, RouteKind.Playlist),
        )
        assertEquals(
            Destination.Discover,
            railOwner(Destination.Discover, RouteKind.Daily),
        )
        // 歌词/登录：无 route，保持进入前目的地
        for (dest in Destination.entries) {
            assertEquals(dest, railOwner(dest, null))
        }
    }
}
