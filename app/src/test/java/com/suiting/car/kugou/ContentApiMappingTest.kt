// 批3 协议映射单测：模拟原版响应喂解析器 + 请求参数对拍 prepare 注入。
// 规格：discover.rs/playlist.rs/rank.rs/fm.rs/artist.rs/album.rs/search.rs、
// music_api_*.dart 解析口径、playlist.dart/song.dart/fm.dart/search_rank.dart。
package com.suiting.car.kugou

import com.google.gson.JsonParser
import com.suiting.car.kugou.api.ContentApi
import com.suiting.car.kugou.api.KgApiResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentApiMappingTest {

    private fun json(s: String) = JsonParser.parseString(s)

    private fun bodyOf(prepared: KgTransport.Prepared) =
        JsonParser.parseString(String(prepared.bodyBytes!!, Charsets.UTF_8)).asJsonObject

    // ===== 首页/发现请求 =====

    @Test
    fun recommendPlaylistsRequestMatchesOriginal() {
        val session = KgSession(userid = "1001", dfid = "DFID123")
        session.normalize()
        val req = ContentApi.buildRecommendPlaylistsRequest(
            session, categoryId = 0, page = 2, clientTimeSec = 1700000000L,
        )
        val prepared = KgTransport.prepare(session, req, nowSecs = 1700000000L)
        assertTrue(prepared.url.contains("/v2/special_recommend?"))
        assertEquals("specialrec.service.kugou.com", prepared.headers["x-router"])
        val body = bodyOf(prepared)
        assertEquals("3116", body.get("appid").asString)
        assertEquals(KgCrypto.md5Str("DFID123"), body.get("mid").asString)
        assertEquals("11440", body.get("clientver").asString)
        assertEquals("android", body.get("platform").asString)
        assertEquals(1700000000L, body.get("clienttime").asLong)
        assertEquals("1001", body.get("userid").asString)
        assertEquals(1, body.get("module_id").asInt)
        assertEquals(2, body.get("page").asInt)
        assertEquals(30, body.get("pagesize").asInt)
        assertEquals(KgSigner.calcLoginKey(1700000000L), body.get("key").asString)
        val special = body.getAsJsonObject("special_recommend")
        assertEquals(1, special.get("withtag").asInt)
        assertEquals(0, special.get("withsong").asInt)
        assertEquals(1, special.get("sort").asInt)
        assertEquals(1, special.get("ugc").asInt)
        assertEquals(0, special.get("is_selected").asInt)
        assertEquals(1, special.get("withrecommend").asInt)
        assertEquals(1, special.get("area_code").asInt)
        assertEquals(0, special.get("categoryid").asInt)
        assertEquals(1, body.get("req_multi").asInt)
        assertEquals(5, body.get("retrun_min").asInt) // 原版拼写
        assertEquals(1, body.get("return_special_falg").asInt) // 原版拼写
    }

    @Test
    fun dailyAndNewSongsAndCardRequests() {
        val session = KgSession(userid = "0", dfid = "-")
        session.normalize()
        val daily = KgTransport.prepare(
            session, ContentApi.buildDailyRecommendRequest(session),
            nowSecs = 1700000000L,
        )
        assertTrue(daily.url.contains("/everyday_song_recommend?"))
        assertEquals("everydayrec.service.kugou.com", daily.headers["x-router"])
        assertEquals("android", bodyOf(daily).get("platform").asString)
        assertEquals("0", bodyOf(daily).get("userid").asString)

        val newSongs = KgTransport.prepare(
            session, ContentApi.buildNewSongsRequest(session, rankId = 21608, page = 1),
            nowSecs = 1700000000L,
        )
        assertTrue(newSongs.url.contains("/musicadservice/container/v1/newsong_publish?"))
        val nsBody = bodyOf(newSongs)
        assertEquals(21608, nsBody.get("rank_id").asInt)
        assertEquals(30, nsBody.get("pagesize").asInt)
        assertTrue(nsBody.get("tags").isJsonArray)

        val card = KgTransport.prepare(
            session,
            ContentApi.buildTopCardRequest(session, cardId = 3014, clientTimeMs = 1700000000000L),
            nowSecs = 1700000000L,
        )
        assertTrue(card.url.contains("/singlecardrec.service/v1/single_card_recommend?"))
        assertEquals("3014", card.mergedParams["card_id"])
        assertEquals("ios", card.mergedParams["platform"])
        assertEquals("1", card.mergedParams["area_code"])
        assertNotNull(card.mergedParams["fakem"])
        val cardBody = bodyOf(card)
        assertEquals(1700000000000L, cardBody.get("clienttime").asLong)
        assertEquals(KgSigner.calcLoginKey(1700000000000L), cardBody.get("key").asString)
        assertEquals("-", cardBody.get("uuid").asString)
    }

    @Test
    fun personalFmRequestGuestAndLoggedIn() {
        val guest = KgSession()
        guest.normalize()
        val guestBody = bodyOf(
            KgTransport.prepare(
                guest,
                ContentApi.buildPersonalFmRequest(guest, clientTimeMs = 1700000000000L),
                nowSecs = 1700000000L,
            ),
        )
        assertEquals("play", guestBody.get("action").asString)
        assertEquals("normal", guestBody.get("mode").asString)
        assertEquals(0, guestBody.get("song_pool_id").asInt)
        assertEquals(0, guestBody.get("is_overplay").asInt)
        assertNull(guestBody.get("userid")) // 游客不带 userid/kguid
        assertNull(guestBody.get("token"))

        val user = KgSession(userid = "1001", token = "TOK", vipType = "2")
        user.normalize()
        val prepared = KgTransport.prepare(
            user,
            ContentApi.buildPersonalFmRequest(
                user, hash = "HASH", songId = "55", playtime = 12,
                isOverplay = true, clientTimeMs = 1700000000000L,
            ),
            nowSecs = 1700000000L,
        )
        assertEquals("persnfm.service.kugou.com", prepared.headers["x-router"])
        val body = bodyOf(prepared)
        assertEquals(1001, body.get("userid").asInt)
        assertEquals(1001, body.get("kguid").asInt)
        assertEquals("TOK", body.get("token").asString)
        assertEquals(2, body.get("vip_type").asInt)
        assertEquals("HASH", body.get("hash").asString)
        assertEquals("55", body.get("songid").asString)
        assertEquals(12, body.get("playtime").asInt)
        assertEquals(1, body.get("is_overplay").asInt)
    }

    // ===== getSpecial =====

    @Test
    fun getSpecialUrlsAndParsing() {
        assertEquals(
            "http://www2.kugou.kugou.com/yueku/v9/special/getSpecial?is_smarty=1&",
            ContentApi.playlistTagGroupsUrl(),
        )
        assertTrue(
            ContentApi.playlistsByTagUrl("华语", page = 2)
                .contains("is_ajax=1&cdn=cdn&t=5&c="),
        )
        assertTrue(ContentApi.playlistsByTagUrl("华语", page = 2).endsWith("&p=2"))

        val groups = parseKugouPlaylistTagGroups(
            json(
                """{"status":1,"data":{"tagids":{
                  "主题":{"id":1,"data":[{"id":10,"name":"驾驶"},{"id":11,"name":"雨天"}]},
                  "语种":{"id":2,"data":[{"id":20,"name":"华语"}]},
                  "空组":{"id":3,"data":[]}
                }}}""",
            ),
        )
        assertEquals(listOf("主题", "语种"), groups.map { it.name })
        assertEquals(listOf("驾驶", "雨天"), groups[0].tags.map { it.name })
        assertEquals("10", groups[0].tags[0].id)
        assertTrue(parseKugouPlaylistTagGroups(json("""{"status":0}""")).isEmpty())

        val playlists = parseKugouSpecialPlaylists(
            json(
                """{"special_db":[{
                  "global_collection_id":"collection_3_1_2_0","specialid":99,
                  "specialname":"雨天咖啡馆","nickname":"编辑",
                  "img":"http://imge.kugou.com/stdmusic/240/20260101/x.jpg",
                  "songcount":48,"total_play_count":"5970.7万"
                }]}""",
            ),
        )
        assertEquals(1, playlists.size)
        assertEquals("collection_3_1_2_0", playlists[0].id)
        assertEquals(48L, playlists[0].songCount)
        assertEquals(59707000L, playlists[0].playCount)
        assertTrue(playlists[0].coverUrl!!.contains("/800/"))
        assertEquals("5970.7万播放", formatPlaylistPlayCount(playlists[0].playCount))
    }

    @Test
    fun playCountFormatting() {
        assertEquals("", formatPlaylistPlayCount(null))
        assertEquals("", formatPlaylistPlayCount(0))
        assertEquals("123播放", formatPlaylistPlayCount(123))
        assertEquals("1.2亿播放", formatPlaylistPlayCount(120000000))
        assertEquals("5970.7万播放", formatPlaylistPlayCount(59707000))
    }

    // ===== 歌单详情 =====

    @Test
    fun playlistInfoAndTracksRequests() {
        val session = KgSession(userid = "1001", token = "TOK")
        session.normalize()
        val info = KgTransport.prepare(
            session, ContentApi.buildPlaylistInfoRequest(session, "GID1"),
            nowSecs = 1700000000L,
        )
        assertTrue(info.url.contains("/v3/get_list_info?"))
        assertEquals("pubsongs.kugou.com", info.headers["x-router"])
        val infoBody = bodyOf(info)
        assertEquals(
            "GID1",
            infoBody.getAsJsonArray("data")[0].asJsonObject
                .get("global_collection_id").asString,
        )
        assertEquals("1001", infoBody.get("userid").asString)

        val tracks = KgTransport.prepare(
            session, ContentApi.buildPlaylistTracksRequest("GID1", beginIdx = 200, pageSize = 200),
            nowSecs = 1700000000L,
        )
        assertTrue(tracks.url.contains("/pubsongs/v2/get_other_list_file_nofilt?"))
        val p = tracks.mergedParams
        assertEquals("1", p["area_code"])
        assertEquals("200", p["begin_idx"])
        assertEquals("1", p["plat"])
        assertEquals("1", p["type"])
        assertEquals("1", p["mode"])
        assertEquals("1", p["personal_switch"])
        assertEquals("abtags,hot_cmt,popularization", p["extend_fields"])
        assertEquals("200", p["pagesize"])
        assertEquals("GID1", p["global_collection_id"])
    }

    @Test
    fun playlistDetailAndTrackParsing() {
        val info = ContentApi.parsePlaylistInfo(
            json(
                """[{"global_collection_id":"GID1","name":"雨天咖啡馆",
                  "list_create_username":"编辑","pic":"https://img/{size}/c.jpg",
                  "count":48,"heat":59707000}]""",
            ),
        )
        assertEquals("GID1", info.id)
        assertEquals("雨天咖啡馆", info.title)
        assertEquals(48L, info.songCount)
        assertEquals(59707000L, info.playCount)
        assertTrue(info.coverUrl!!.contains("/800/"))

        val page = ContentApi.parsePlaylistTrackPage(
            json(
                """{"songs":[
                  {"name":"歌手甲 - 窗外的雨","hash":"H1","timelen":252000,
                   "mixsongid":777,"album_id":9,
                   "singerinfo":[{"id":5,"name":"歌手甲"}],
                   "albuminfo":{"name":"爵士集","sizable_cover":"https://img/{size}/a.jpg"},
                   "cover":"https://img/{size}/s.jpg"},
                  {"fileid":123,"shield":1}
                ]}""",
            ),
        )
        assertEquals(2, page.rawItemCount)
        assertEquals(2, page.allSongs.size)
        assertEquals(1, page.songs.size) // 无 hash 不进可播放
        val first = page.allSongs[0]
        assertEquals("窗外的雨", first.name) // 歌手前缀剥离
        assertEquals("歌手甲", first.singer)
        assertEquals("5", first.singers[0].id)
        assertEquals(252L, first.duration)
        assertEquals("777", first.albumAudioId)
        assertEquals("爵士集", first.albumName)
        assertEquals("", page.allSongs[1].hash)
        assertEquals("123", page.allSongs[1].id)
    }

    // ===== 首页解析 =====

    @Test
    fun homeParsing() {
        val playlists = ContentApi.parseRecommendedPlaylists(
            json(
                """{"special_list":[{
                  "global_collection_id":"G1","specialname":"高速巡航",
                  "nickname":"编辑","flexible_cover":"https://img/{size}/p.jpg",
                  "play_count":12345}]}""",
            ),
        )
        assertEquals("G1", playlists[0].id)
        assertEquals(12345L, playlists[0].playCount)
        assertEquals("编辑 · 1.2万播放", playlists[0].subtitleWithPlayCount())

        val daily = ContentApi.parseDailyRecommend(
            json(
                """{"creation_date":"2026-12-31","sub_title":"为你更新",
                  "cover_img_url":"https://img/{size}/d.jpg",
                  "song_list":[{"songname":"歌手 - 夜航星","author_name":"歌手",
                    "hash":"H1","time_length":258.5,"album_id":3,
                    "album_audio_id":44,"sizable_cover":"https://img/{size}/s.jpg"}]}""",
            ),
        )
        assertEquals("每日推荐 2026-12-31", daily.title)
        assertEquals(1, daily.songs.size)
        assertEquals("夜航星", daily.songs[0].name)
        assertEquals(258L, daily.songs[0].duration)
        assertEquals("44", daily.songs[0].albumAudioId)

        val topSongs = ContentApi.parseTopSongs(
            json(
                """{"data":[{"songname":"歌手 - 新歌","author_name":"歌手",
                  "hash":"H2","timelength":200000,"album_id":4,
                  "album_audio_id":55,"album_sizable_cover":"https://img/{size}/t.jpg"},
                  {"songname":"无hash","author_name":"歌手"}]}""",
            ),
        )
        assertEquals(1, topSongs.size)
        assertEquals("新歌", topSongs[0].name)
        assertEquals(200L, topSongs[0].duration)

        val card = ContentApi.parseTopCard(
            json(
                """{"rec_desc":"猜你喜欢","song_list":[
                  {"songname":"卡歌","author_name":"歌手","hash":"H3",
                   "time_length":259.16,"mixsongid":66,
                   "sizable_cover":"https://img/{size}/c.jpg"}]}""",
            ),
            cardId = 1, title = "私人专属好歌",
        )
        assertEquals("猜你喜欢", card.description)
        assertEquals(259L, card.songs[0].duration)
        assertEquals("66", card.songs[0].albumAudioId)
        assertNotNull(card.coverUrl)

        val fm = ContentApi.parsePersonalFm(
            json(
                """{"song_list":[
                  {"songname":"FM歌","author_name":"歌手","hash":"HF",
                   "time_length":180,"songid":7},
                  {"songname":"FM歌","author_name":"歌手","hash":"HF",
                   "time_length":180,"songid":7}]}""",
            ),
        )
        assertTrue(fm is KgApiResult.Success)
        assertEquals(1, (fm as KgApiResult.Success).value.size) // 去重
        val fmError = ContentApi.parsePersonalFm(
            json("""{"status":0,"error_code":500}"""),
        )
        assertTrue(fmError is KgApiResult.Failure) // 失败不伪装空推荐
    }

    // ===== 排行榜/电台 =====

    @Test
    fun rankRequestsAndParsing() {
        val session = KgSession()
        session.normalize()
        val list = KgTransport.prepare(
            session, ContentApi.buildRankListRequest(withSong = 1),
            nowSecs = 1700000000L,
        )
        assertTrue(list.url.contains("/ocean/v6/rank/list?"))
        assertEquals("2", list.mergedParams["plat"])
        assertEquals("1", list.mergedParams["withsong"])
        assertEquals("0", list.mergedParams["parentid"])

        val audio = KgTransport.prepare(
            session,
            ContentApi.buildRankAudioRequest(rankId = 8888, page = 1, pageSize = 50),
            nowSecs = 1700000000L,
        )
        assertTrue(audio.url.contains("/openapi/kmr/v2/rank/audio?"))
        assertEquals("369", audio.headers["kg-tid"])
        val audioBody = bodyOf(audio)
        assertEquals(8888, audioBody.get("rank_id").asInt)
        assertEquals(50, audioBody.get("pagesize").asInt)
        assertEquals(1, audioBody.get("show_portrait_mv").asInt)

        val categories = ContentApi.parseRankList(
            json(
                """{"data":{"info":[{
                  "rankid":8888,"rankname":"飙升榜","imgurl":"https://img/{size}/r.jpg",
                  "update_frequency":"每日更新",
                  "songinfo":[{"name":"夜航星","author":"林晚舟",
                    "trans_param":{"union_cover":"https://img/{size}/u.jpg"}}],
                  "children":[{"rankid":9999,"rankname":"子榜"}]}]}}""",
            ),
        )
        assertEquals(1, categories.size)
        assertEquals(8888L, categories[0].rankId)
        assertEquals("夜航星", categories[0].topPreviews[0].title)
        assertTrue(categories[0].cardCoverUrl!!.contains("/800/"))
        assertEquals(9999L, categories[0].children[0].rankId)

        val rankPage = ContentApi.parseRankAudio(
            json(
                """{"total":100,"songlist":[
                  {"songname":"榜歌","singername":"歌手","hash":"HR",
                   "time_length":210,"album_audio_id":88},
                  {"base":{"audio_name":"嵌套歌","album_id":6},
                   "audio_info":{"hash":"HN","duration":190000},
                   "album_info":{"album_name":"专辑"}}]}""",
            ),
        )
        assertEquals(100L, rankPage.total)
        assertEquals(2, rankPage.songs.size)
        assertEquals(210L, rankPage.songs[0].duration)
        assertEquals("嵌套歌", rankPage.songs[1].name)
        assertEquals(190L, rankPage.songs[1].duration)
    }

    @Test
    fun fmRequestsAndParsing() {
        val session = KgSession(userid = "1001", dfid = "DFID123")
        session.normalize()
        val recommend = KgTransport.prepare(
            session,
            ContentApi.buildFmRecommendRequest(session, nowMs = 1700000000000L),
            nowSecs = 1700000000L,
        )
        assertTrue(recommend.url.contains("/v1/rcmd_list?"))
        assertEquals("fm.service.kugou.com", recommend.headers["x-router"])
        val recBody = bodyOf(recommend)
        assertEquals("1005", recBody.get("appid").asString) // 标准客户端身份
        assertEquals("20489", recBody.get("clientver").asString)
        assertEquals(
            KgSigner.calcOfficialKey(1700000000000L),
            recBody.get("key").asString,
        )
        assertEquals(KgCrypto.calcNewMid("DFID123"), recBody.get("mid").asString)
        assertEquals(1, recBody.get("rcmdsongcount").asInt)

        val songsReq = KgTransport.prepare(
            session,
            ContentApi.buildFmSongsRequest(
                session, fmIds = "12", fmType = 2, nowMs = 1700000000000L,
            ),
            nowSecs = 1700000000L,
        )
        val songsBody = bodyOf(songsReq)
        val firstData = songsBody.getAsJsonArray("data")[0].asJsonObject
        assertEquals("12", firstData.get("fmid").asString)
        assertEquals(-1, firstData.get("offset").asInt) // Dart 口径
        assertEquals(20, firstData.get("size").asInt)
        assertEquals("1001", songsBody.get("uid").asString)

        val groups = ContentApi.parseFmClassGroups(
            json(
                """{"class_list":[{"classid":1,"classname":"场景",
                  "fmlist":[{"fmid":12,"fmname":"雨天电台","fmtype":2,
                    "classname":"场景","imgurl":"https://img/{size}/f.jpg"}]}]}""",
            ),
        )
        assertEquals("场景", groups[0].name)
        assertEquals("雨天电台", groups[0].stations[0].name)
        assertEquals(2L, groups[0].stations[0].type)

        val fmSongs = ContentApi.parseFmSongs(
            json(
                """[{"fmid":12,"fmtype":2,"songs":[
                  {"audio_name":"歌手 - 电台歌","hash":"HF1","time":180000,
                   "album_audio_id":99}]}]""",
            ),
        )
        assertEquals(1, fmSongs.size)
        assertEquals("电台歌", fmSongs[0].name)
        assertEquals("歌手", fmSongs[0].singer)
        assertEquals(180L, fmSongs[0].duration)

        val images = ContentApi.parseFmImages(
            json("""[{"fmid":12,"imgUrl100":"https://img/{size}/i.jpg"}]"""),
        )
        assertTrue(images["12"]!!.imageUrl!!.contains("/800/"))
    }

    // ===== 艺人/专辑 =====

    @Test
    fun artistAlbumRequestsAndParsing() {
        val session = KgSession(dfid = "DFID123")
        session.normalize()
        val detail = KgTransport.prepare(
            session, ContentApi.buildArtistDetailRequest("12345"),
            nowSecs = 1700000000L,
        )
        assertTrue(detail.url.contains("/kmr/v3/author?"))
        assertEquals("openapi.kugou.com", detail.headers["x-router"])
        assertEquals("36", detail.headers["kg-tid"])
        assertEquals("12345", bodyOf(detail).get("author_id").asString)

        val audios = KgTransport.prepare(
            session,
            ContentApi.buildArtistAudiosRequest(
                session, "12345", pageSize = 50,
                clientTimeSec = 1700000000L, clientTimeMs = 1700000000000L,
            ),
            nowSecs = 1700000000L,
        )
        assertTrue(audios.url.startsWith("https://openapi.kugou.com/kmr/v1/audio_group/author?"))
        assertEquals("220", audios.headers["kg-tid"])
        val audiosBody = bodyOf(audios)
        assertEquals(1, audiosBody.get("sort").asInt) // hot
        assertEquals("all", audiosBody.get("area_code").asString)
        assertEquals(
            KgSigner.calcLoginKey(1700000000000L),
            audiosBody.get("key").asString,
        )

        val albumsReq = KgTransport.prepare(
            session, ContentApi.buildArtistAlbumsRequest("12345"),
            nowSecs = 1700000000L,
        )
        assertEquals(1, bodyOf(albumsReq).get("sort").asInt) // new
        assertEquals(1, bodyOf(albumsReq).get("category").asInt)

        val albumDetail = KgTransport.prepare(
            session, ContentApi.buildAlbumDetailRequest("678"),
            nowSecs = 1700000000L,
        )
        assertEquals("255", albumDetail.headers["kg-tid"])
        assertTrue(bodyOf(albumDetail).get("fields").asString.contains("sizable_cover"))

        val artist = ContentApi.parseArtistDetail(
            json(
                """{"author_name":"林晚舟","sizable_avatar":"https://img/{size}/a.jpg",
                  "intro":"简介正文",
                  "long_intro":[{"title":"简介","content":"简介正文"},
                                {"title":"荣誉记录","content":""},
                                {"title":"基本信息","content":"出生地"}]}""",
            ),
            id = "12345",
        )
        assertEquals("林晚舟", artist.name)
        // 重复分段与空正文分段跳过（playlist.dart introText）
        assertEquals("简介正文\n\n基本信息\n出生地", artist.introText)

        val hot = ContentApi.parseArtistAudios(
            json(
                """{"data":[{"audio_name":"热门歌","author_name":"林晚舟",
                  "hash":"HA","timelength":200000,"album_audio_id":11,
                  "album_name":"星尘集"}]}""",
            ),
            artistId = "12345",
        )
        assertEquals(1, hot.size)
        assertEquals("12345", hot[0].singers[0].id) // 无歌手 id 时回填艺人 id

        val albumPage = ContentApi.parseAlbumSongPage(
            json(
                """{"songs":[
                  {"base":{"audio_name":"专辑歌","album_id":678,"album_audio_id":22},
                   "audio_info":{"hash":"HB","duration":180000},
                   "album_info":{"album_name":"星尘集","cover":"https://img/{size}/b.jpg"},
                   "authors":[{"author_id":12345,"author_name":"林晚舟"}]},
                  {"base":{"audio_name":"下架歌"},"audio_info":{},"album_info":{}}]}""",
            ),
        )
        assertEquals(2, albumPage.rawItemCount)
        assertEquals(1, albumPage.songs.size)
        assertEquals("22", albumPage.songs[0].albumAudioId)
        assertEquals("林晚舟", albumPage.songs[0].singer)

        val album = ContentApi.parseAlbumDetail(
            json(
                """[{"album_id":678,"album_name":"星尘集",
                  "sizable_cover":"https://img/{size}/b.jpg",
                  "author_name":"林晚舟","publish_date":"2026-01-01",
                  "language":"国语"}]""",
            ),
        )
        assertEquals("星尘集", album!!.name)
        assertEquals("国语", album.language)
    }

    // ===== 搜索 =====

    @Test
    fun searchRequestsAndParsing() {
        val session = KgSession()
        session.normalize()
        val songSearch = KgTransport.prepare(
            session, ContentApi.buildSearchRawRequest("夜航", searchType = "song"),
            nowSecs = 1700000000L,
        )
        assertTrue(songSearch.url.contains("/v3/search/song?"))
        val specialSearch = KgTransport.prepare(
            session, ContentApi.buildSearchRawRequest("夜航", searchType = "special"),
            nowSecs = 1700000000L,
        )
        assertTrue(specialSearch.url.contains("/v1/search/special?"))
        assertEquals("complexsearch.kugou.com", specialSearch.headers["x-router"])
        assertEquals("AndroidFilter", specialSearch.mergedParams["platform"])

        val hot = KgTransport.prepare(
            session, ContentApi.buildSearchHotRequest(), nowSecs = 1700000000L,
        )
        assertTrue(hot.url.contains("/api/v3/search/hot_tab?"))
        assertEquals("msearch.kugou.com", hot.headers["x-router"])
        assertEquals("1", hot.mergedParams["navid"])
        assertEquals("2", hot.mergedParams["plat"])

        val suggest = KgTransport.prepare(
            session, ContentApi.buildSearchSuggestRequest("夜"),
            nowSecs = 1700000000L,
        )
        assertTrue(suggest.url.contains("/v2/getSearchTip?"))
        assertEquals("searchtip.kugou.com", suggest.headers["x-router"])
        assertEquals("10", suggest.mergedParams["MusicTipCount"])
        assertEquals("0", suggest.mergedParams["AlbumTipCount"])
        assertEquals("1", suggest.mergedParams["radiotip"])

        val songs = ContentApi.parseSearchSongs(
            json(
                """{"lists":[{"FileHash":"HS","OriSongName":"夜航星","Suffix":"(Live)",
                  "FileName":"林晚舟 - 夜航星","SingerName":"林晚舟",
                  "Singers":[{"id":5,"name":"林晚舟"}],
                  "AlbumID":9,"AlbumName":"星尘集","Duration":258,
                  "Image":"https://img/{size}/s.jpg","MixSongID":777}]}""",
            ),
        )
        assertEquals("夜航星 (Live)", songs[0].name)
        assertEquals("777", songs[0].albumAudioId)
        assertEquals("5", songs[0].singers[0].id)

        val artists = extractSearchArtists(songs + songs)
        assertEquals(1, artists.size) // 去重
        assertEquals("林晚舟", artists[0].name)

        val albums = ContentApi.parseSearchAlbums(
            json(
                """{"lists":[{"albumid":678,"albumname":"星尘集","singer":"林晚舟",
                  "img":"https://img/{size}/b.jpg","songcount":10}]}""",
            ),
        )
        assertEquals("678", albums[0].albumId)
        assertEquals("林晚舟", albums[0].artistName) // singer 字段名
        assertEquals(10L, albums[0].songCount)

        val playlists = ContentApi.parseSearchPlaylists(
            json(
                """{"lists":[{"gid":"G9","specialid":1,"specialname":"夜航歌单",
                  "nickname":"编辑","img":"https://img/{size}/p.jpg",
                  "song_count":30,"total_play_count":"1.2亿"}]}""",
            ),
        )
        assertEquals("G9", playlists[0].id) // 只认 gid
        assertEquals(120000000L, playlists[0].playCount)

        val hotCategories = ContentApi.parseSearchHot(
            json(
                """{"list":[{"name":"热搜","keywords":[
                  {"keyword":"星尘集","reason":"新歌"}]}]}""",
            ),
        )
        assertEquals("星尘集", hotCategories[0].keywords[0].keyword)

        // 联想三形态
        assertEquals(
            listOf("夜航星", "夜航线"),
            ContentApi.parseSearchSuggest(
                json(
                    """[{"RecordDatas":[{"HintInfo":"夜航星"},
                      {"HintInfo":"夜航线"},{"HintInfo":"夜航星"}]}]""",
                ),
            ),
        )
        assertEquals(
            listOf("夜航星"),
            ContentApi.parseSearchSuggest(
                json("""{"data":[{"RecordDatas":[{"HintInfo":"夜航星"}]}]}"""),
            ),
        )
        assertEquals(
            listOf("夜航星"),
            ContentApi.parseSearchSuggest(
                json("""{"music":[{"keyword":"夜航星"}]}"""),
            ),
        )
        // 主分组为空退到其余分组
        assertEquals(
            listOf("夜航线"),
            ContentApi.parseSearchSuggest(
                json(
                    """[{"RecordDatas":[]},
                      {"RecordDatas":[{"HintInfo":"夜航线"}]}]""",
                ),
            ),
        )
    }

    @Test
    fun failureEnvelopeDetection() {
        assertNull(ContentApi.failureOf(json("""{"status":1,"error_code":0}""")))
        assertNull(ContentApi.failureOf(json("""{"special_list":[]}""")))
        val failure = ContentApi.failureOf(json("""{"status":0,"errcode":20028}"""))
        assertNotNull(failure)
        assertEquals(20028L, failure!!.errorCode)
    }

    // ===== 发现专辑/歌手（自查 B 段，请求对原版 top_album/singer_list） =====

    @Test
    fun newAlbumsRequestMatchesOriginalTopAlbum() {
        val session = KgSession(userid = "1001", token = "TOK", dfid = "DFID123")
        session.normalize()
        val req = ContentApi.buildNewAlbumsRequest(session, page = 2, pageSize = 30)
        val prepared = KgTransport.prepare(session, req, nowSecs = 1700000000L)
        assertTrue(prepared.url.contains("/musicadservice/v1/mobile_newalbum_sp"))
        val body = bodyOf(prepared)
        assertEquals(20, body.get("apiver").asInt)
        assertEquals("TOK", body.get("token").asString)
        assertEquals(2, body.get("page").asInt)
        assertEquals(30, body.get("pagesize").asInt)
        assertEquals(1, body.get("withpriv").asInt)
    }

    @Test
    fun parseNewAlbumsDefensiveShapes() {
        val albums = ContentApi.parseNewAlbums(
            json(
                """{"data":[{"album_id":"11","album_name":"夜航","author_name":"甲",
                  "sizable_cover":"http://x/{size}.jpg","publish_date":"2026-12-01"},
                  {"album_id":"11","album_name":"重复"},
                  {"album_name":"无id"}]}""",
            ),
        )
        assertEquals(1, albums.size)
        assertEquals("11", albums[0].id)
        assertEquals("夜航", albums[0].name)
        assertEquals("甲", albums[0].authorName)
        // 嵌套首列表兜底
        val nested = ContentApi.parseNewAlbums(
            json("""{"data":{"album_list":[{"id":"22","name":"乙碟"}]}}"""),
        )
        assertEquals(listOf("22"), nested.map { it.id })
        assertTrue(ContentApi.parseNewAlbums(json("""{"status":1}""")).isEmpty())
    }

    @Test
    fun singerListRequestMatchesOriginal() {
        val session = KgSession(userid = "0", dfid = "DFID123")
        session.normalize()
        val req = ContentApi.buildSingerListRequest()
        val prepared = KgTransport.prepare(session, req, nowSecs = 1700000000L)
        assertTrue(prepared.url.contains("/ocean/v6/singer/list"))
        assertTrue(prepared.url.contains("sextype=0"))
        assertTrue(prepared.url.contains("type=0"))
        assertTrue(prepared.url.contains("hotsize=200"))
    }

    @Test
    fun parseSingerListDefensiveShapes() {
        val singers = ContentApi.parseSingerList(
            json(
                """{"data":[{"singerid":"501","singername":"歌手甲",
                  "imgurl":"http://x/{size}.jpg"},
                  {"singerid":"501","singername":"重复"},
                  {"singername":"无id"}]}""",
            ),
        )
        assertEquals(1, singers.size)
        assertEquals("501", singers[0].id)
        assertEquals("歌手甲", singers[0].name)
        assertTrue(singers[0].avatarUrl!!.contains("800"))
        val nested = ContentApi.parseSingerList(
            json("""{"data":{"singers":[{"author_id":"502","author_name":"歌手乙"}]}}"""),
        )
        assertEquals(listOf("502"), nested.map { it.id })
        assertTrue(ContentApi.parseSingerList(json("""{"status":1}""")).isEmpty())
    }
}
