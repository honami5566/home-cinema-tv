package com.honami.tv

import com.honami.tv.data.model.MediaCategory
import com.honami.tv.data.parser.VarietyEpisodeParser
import com.honami.tv.data.parser.VodSourceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTests {

    @Test
    fun `variety parser separates extras and sorts main episodes newest first`() {
        val playFrom = "线路A\$\$\$线路M3U8"
        val playUrl = "2026-12-12 第1期\$https://a.example.com/1.mp4#" +
            "2026-12-26 第3期\$https://a.example.com/3.mp4#" +
            "2026-12-19 第2期\$https://a.example.com/2.mp4#" +
            "第3期加更版\$https://a.example.com/3_extra.mp4#" +
            "幕后花絮彩蛋\$https://a.example.com/clip.mp4" +
            "\$\$\$" +
            "2026-12-12 第1期\$https://b.example.com/1.m3u8#" +
            "2026-12-26 第3期\$https://b.example.com/3.m3u8"

        val lines = VarietyEpisodeParser.parsePlayLines(
            playFromRaw = playFrom,
            playUrlRaw = playUrl,
            sourceId = "s1",
            sourceName = "测试源",
            category = MediaCategory.VARIETY
        )

        assertEquals(2, lines.size)
        // HLS (.m3u8) line should be prioritized first
        assertEquals("线路M3U8", lines[0].lineName)
        assertEquals("2026-12-26 第3期", lines[0].mainEpisodes.first().name)

        // Check extra separation & newest-first ordering on MP4 line
        val lineA = lines[1]
        assertEquals(3, lineA.mainEpisodes.size)
        assertEquals(2, lineA.extraEpisodes.size)
        assertEquals("2026-12-26 第3期", lineA.mainEpisodes[0].name)
        assertEquals("2026-12-19 第2期", lineA.mainEpisodes[1].name)
        assertEquals("2026-12-12 第1期", lineA.mainEpisodes[2].name)
        assertTrue(lineA.extraEpisodes.all { it.isExtra })
        assertFalse(lineA.mainEpisodes.any { it.isExtra })
    }

    @Test
    fun `category inference classifies drama movie variety and anime accurately`() {
        assertEquals(MediaCategory.VARIETY, VarietyEpisodeParser.inferCategory("大陆综艺"))
        assertEquals(MediaCategory.DRAMA, VarietyEpisodeParser.inferCategory("国产剧"))
        assertEquals(MediaCategory.MOVIE, VarietyEpisodeParser.inferCategory("科幻片"))
        assertEquals(MediaCategory.ANIME, VarietyEpisodeParser.inferCategory("日漫"))
    }

    @Test
    fun `vod json parser handles messy types and html tags`() {
        val sampleJson = """
            {
              "code": 1,
              "list": [
                {
                  "vod_id": 10086,
                  "vod_name": "测试大剧",
                  "type_name": "国产剧",
                  "vod_pic": "https://img.example.com/p.jpg",
                  "vod_remarks": "更新至第12集",
                  "vod_year": 2026,
                  "vod_area": "中国大陆",
                  "vod_score": "8.9",
                  "vod_content": "<p>精彩剧情&nbsp;不容错过</p>",
                  "vod_play_from": "极速m3u8",
                  "vod_play_url": "第1集${'$'}https://cdn.example.com/1.m3u8#第2集${'$'}https://cdn.example.com/2.m3u8"
                }
              ]
            }
        """.trimIndent()

        val list = VodSourceParser.parseVodJsonList(sampleJson, "src1", "源1")
        assertEquals(1, list.size)
        assertEquals("10086", list[0].vodId)
        assertEquals("测试大剧", list[0].title)
        assertEquals("精彩剧情 不容错过", list[0].overview)
        assertEquals(MediaCategory.DRAMA, list[0].category)

        val detail = VodSourceParser.parseVodJsonDetail(sampleJson, "src1", "源1")
        assertNotNull(detail)
        assertEquals(2, detail!!.totalEpisodeCount)
        assertEquals(1, detail.lines.size)
        assertEquals("第1集", detail.lines[0].mainEpisodes[0].name)
    }

    @Test
    fun `m3u playlist parser extracts logos groups and urls`() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://img.example.com/1.png" group-title="电影",测试高清电影
            https://stream.example.com/movie.m3u8
            #EXTINF:-1 group-title="大陆综艺",周末欢乐秀
            http://stream.example.com/variety.m3u8
        """.trimIndent()

        val items = VodSourceParser.parseM3uPlaylist(m3u, "m3u1", "我的M3U")
        assertEquals(2, items.size)
        assertEquals("测试高清电影", items[0].title)
        assertEquals(MediaCategory.MOVIE, items[0].category)
        assertEquals("https://stream.example.com/movie.m3u8", items[0].directPlayUrl)
        assertEquals(MediaCategory.VARIETY, items[1].category)
    }

    @Test
    fun `douban discovery json parser parses hot subjects cleanly`() {
        val raw = """
            {
              "subjects": [
                {
                  "id": "3500001",
                  "title": "热播综艺秀",
                  "cover": "https://img.example.com/v.jpg",
                  "rate": "8.4",
                  "episodes_info": "更新至第8期",
                  "is_new": true
                }
              ]
            }
        """.trimIndent()

        val items = VodSourceParser.parseDoubanHotJson(raw, MediaCategory.VARIETY)
        assertEquals(1, items.size)
        assertTrue(items[0].isDiscoveryOnly)
        assertEquals("热播综艺秀", items[0].title)
        assertEquals("更新至第8期", items[0].remarks)
    }
}
