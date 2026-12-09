package moe.huiguang.pixiv.data.net

import moe.huiguang.pixiv.data.model.PixivisionBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PixivisionParserTest {

    @Test
    fun `parseList extracts eyecatch and standard cards`() {
        val html = """
            <article class="_article-eyecatch-card spotlight">
              <div class="aec__thumbnail-container">
                <a href="/zh/a/12056"><div class="_thumbnail aec__thumbnail" style="background-image: url(https://i.pximg.net/c/1200x630/146265066_p0.jpg)"></div></a>
                <a href="/zh/c/illustration" data-gtm-action="ClickCategory" data-gtm-label="illustration"><span class="_category-label large spotlight">插画</span></a>
              </div>
              <div class="aec__title-container"><h2 class="aec__title"><a href="/zh/a/12056">迷你裙插画特辑</a></h2></div>
              <div class="aec__footer-container"><time class="_date gray large" datetime="2026-11-19">2026.11.19</time></div>
            </article>
            <article class="_article-card spotlight">
              <div class="arc__thumbnail-container">
                <a href="https://www.pixivision.net/zh/a/12143"><div class="_thumbnail" style="background-image: url(https://i.pximg.net/c/1200x630/151112846_p0.png)"></div></a>
                <a href="https://www.pixivision.net/zh/c/manga" data-gtm-action="ClickCategory" data-gtm-label="manga"><span class="_category-label large spotlight">漫画</span></a>
              </div>
              <div class="arc__title-container"><h2 class="arc__title"><a href="https://www.pixivision.net/zh/a/12143">晚霞特辑 &amp; 故事</a></h2></div>
              <div class="arc__footer-container"><div class="arc__footer-date-pr"><time class="_date small light-gray">2026.11.18</time></div></div>
            </article>
        """.trimIndent()

        val list = PixivisionParser.parseList(html)
        assertEquals(2, list.size)
        assertEquals("12056", list[0].id)
        assertEquals("插画", list[0].category)
        assertEquals("illustration", list[0].categorySlug)
        assertEquals("迷你裙插画特辑", list[0].title)
        assertEquals("https://i.pximg.net/c/1200x630/146265066_p0.jpg", list[0].coverUrl)
        assertEquals("2026.11.19", list[0].date)

        assertEquals("12143", list[1].id)
        assertEquals("漫画", list[1].category)
        assertEquals("晚霞特辑 & 故事", list[1].title)
    }

    @Test
    fun `parseDetail extracts header, intro, tags and works`() {
        val html = """
            <header class="am__header">
              <div class="am__sub-info">
                <div class="am__categoty-pr"><a href="https://www.pixivision.net/zh/c/illustration" data-gtm-action="ClickCategory" data-gtm-label="illustration"><span class="_category-label large spotlight">插画</span></a></div>
                <time class="_date am__sub-info__date large light-gray" datetime="2026-11-19">2026.11.19</time>
              </div>
              <h1 class="am__title">迷你裙插画特辑</h1>
              <ul class="am__header-tags _tag-list">
                <li class="tls__list-item-container"><a href="/zh/t/255" class="tls__list-item">腿部</a></li>
                <li class="tls__list-item-container"><a href="/zh/t/1039" class="tls__list-item">迷你裙</a></li>
              </ul>
            </header>
            <div class="am__body">
              <div class="_feature-article-body">
                <div class="article-item _feature-article-body__article_thumbnail">
                  <div class="am__eyecatch-container"><div class="_article-illust-eyecatch"><img class="aie__image" src="https://embed.pixiv.net/pixivision/zh/a/12056/ogimage.jpg" alt="迷你裙"></div></div>
                </div>
                <div class="article-item _feature-article-body__paragraph">
                  <div class="fab__paragraph _medium-editor-text"><p>第一段简介。</p><p>第二段简介。</p></div>
                </div>
                <div class="article-item _feature-article-body__pixiv_illust">
                  <div class="am__work">
                    <div class="am__work__info">
                      <a href="https://www.pixiv.net/users/93583" class="am__work__user-icon-container"><img src="https://i.pximg.net/user-profile/9416144_170.jpg" class="am__work__uesr-icon"></a>
                      <div class="am__work__title-container">
                        <h3 class="am__work__title"><a href="https://www.pixiv.net/artworks/137701458">サトネちゃん</a></h3>
                        <p class="am__work__user-name">by <a href="https://www.pixiv.net/users/93583">92M</a></p>
                      </div>
                    </div>
                    <div class="am__work__main">
                      <a href="https://www.pixiv.net/artworks/137701458"><img src="https://i.pximg.net/c/768x1200_80/137701458_p0_master1200.jpg" class="am__work__illust"></a>
                    </div>
                  </div>
                </div>
              </div>
            </div>
        """.trimIndent()

        val detail = PixivisionParser.parseDetail("12056", html)
        assertNotNull(detail)
        detail!!
        assertEquals("迷你裙插画特辑", detail.title)
        assertEquals("插画", detail.category)
        assertEquals("2026.11.19", detail.date)
        assertEquals("https://embed.pixiv.net/pixivision/zh/a/12056/ogimage.jpg", detail.coverUrl)
        assertEquals(listOf("腿部", "迷你裙"), detail.tags)
        assertEquals("第一段简介。\n\n第二段简介。", detail.intro)
        assertEquals(1, detail.works.size)
        assertEquals("137701458", detail.works[0].workId)
        assertEquals("illust", detail.works[0].kind)
        assertEquals("サトネちゃん", detail.works[0].title)
        assertEquals("93583", detail.works[0].authorId)
        assertEquals("92M", detail.works[0].authorName)
        assertEquals("https://i.pximg.net/user-profile/9416144_170.jpg", detail.works[0].authorAvatarUrl)
        assertEquals("https://i.pximg.net/c/768x1200_80/137701458_p0_master1200.jpg", detail.works[0].imageUrl)
    }

    @Test
    fun `parseDetail avoids third-party ytimg thumbnail and skips non-https movie iframe`() {
        val html = """
            <header class="am__header">
              <div class="am__sub-info">
                <div class="am__categoty-pr"><a href="https://www.pixivision.net/zh/c/interview"><span class="_category-label large spotlight">专访</span></a></div>
              </div>
              <h1 class="am__title">专访测试</h1>
            </header>
            <div class="am__body">
              <div class="_feature-article-body">
                <div class="article-item _feature-article-body__article_thumbnail">
                  <div class="am__eyecatch-container"><div class="_article-illust-eyecatch"><img class="aie__image" src="https://embed.pixiv.net/pixivision/zh/a/99999/ogimage.jpg"></div></div>
                </div>
                <div class="article-item _feature-article-body__movie">
                  <iframe src="https://www.youtube.com/embed/dQw4w9WgXcQ"></iframe>
                </div>
                <div class="article-item _feature-article-body__movie">
                  <iframe src="http://insecure.example.com/embed"></iframe>
                </div>
              </div>
            </div>
        """.trimIndent()

        val detail = PixivisionParser.parseDetail("99999", html)
        assertNotNull(detail)
        val videos = detail!!.blocks.filterIsInstance<PixivisionBlock.Video>()
        assertEquals(1, videos.size)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", videos[0].watchUrl)
        assertEquals("https://embed.pixiv.net/pixivision/zh/a/99999/ogimage.jpg", videos[0].thumbnailUrl)
    }

    @Test
    fun `parseDetail extracts interview TOC, profile, Q&A, subheadings, images with caption, YouTube video, works and related cards`() {
        val html = """
            <html>
            <head>
              <meta property="og:title" content="Fallback Title">
              <meta property="og:image" content="https://embed.pixiv.net/pixivision/zh/a/12208/ogimage.jpg">
            </head>
            <body>
              <h1 class="am__title">揭秘插画创作过程！ - 插画师RUDA老师 -</h1>
              <span class="_category-label">专访</span>
              <a data-gtm-action="ClickCategory" data-gtm-label="interview"></a>
              <time>2026.12.01</time>
              <ul class="am__header-tags">
                <li><a class="tls__list-item">专访</a></li>
                <li><a class="tls__list-item">Artist&#39;s Spotlight</a></li>
              </ul>
              <div class="am__body">
                <div class="_feature-article-body">
                  <div class="article-item _feature-article-body__article_thumbnail">
                    <img class="aie__image" src="https://embed.pixiv.net/pixivision/zh/a/12208/ogimage.jpg">
                  </div>
                  <div class="article-item _feature-article-body__paragraph">
                    <div class="fab__paragraph _medium-editor-text"><p>第一段导语介绍。</p></div>
                  </div>
                  <div class="article-item _feature-article-body__table_of_contents">
                    <details open><summary>目录</summary><ul>
                      <li><a href="#sec-1">一、创作介绍</a></li>
                      <li><a href="#sec-2">二、视频专访</a></li>
                    </ul></details>
                  </div>
                  <div class="article-item _feature-article-body__profile">
                    <div class="making-body">
                      <img src="https://i.pximg.net/imgaz/upload/20261027/799259719.png" alt="RUDA">
                      <div class="profile-contents"><ul>
                        <li>RUDA</li>
                        <li class="_medium-editor-text"><div>韩国插画师。</div></li>
                        <li><a href="https://www.pixiv.net/users/33590509">pixiv</a><br><a href="https://x.com/RUDA_E">X</a></li>
                      </ul></div>
                    </div>
                  </div>
                  <div class="article-item _feature-article-body__heading" id="sec-1"><h3>一、创作介绍</h3></div>
                  <div class="article-item _feature-article-body__subheading"><h4>▼特别公开部分绘制过程！</h4></div>
                  <div class="article-item _feature-article-body__question"><div class="fab__paragraph _medium-editor-text question"><p>──请简单自我介绍。</p></div></div>
                  <div class="article-item _feature-article-body__answer"><div class="answer fab__paragraph"><img src="https://i.pximg.net/imgaz/upload/20261027/799259719.png" class="half left"><div class="answer-text _medium-editor-text"><p>大家好，我是RUDA。</p></div></div></div>
                  <div class="article-item _feature-article-body__image"><div class="fab__image-block__image"><img src="https://i.pximg.net/imgaz/upload/20261028/786706904.gif"></div></div>
                  <div class="article-item _feature-article-body__caption"><div class="fab__caption"><p>上色过程演示</p></div></div>
                  <div class="article-item _feature-article-body__pixiv_illust">
                    <div class="am__work">
                      <div class="am__work__info">
                        <a href="https://www.pixiv.net/users/33590509" class="am__work__user-icon-container"><img src="https://i.pximg.net/avatar.png" class="am__work__uesr-icon"></a>
                        <div class="am__work__title-container">
                          <h3 class="am__work__title"><a href="https://www.pixiv.net/artworks/139512050">作品标题</a></h3>
                          <p class="am__work__user-name"><a href="https://www.pixiv.net/users/33590509">RUDA</a></p>
                        </div>
                      </div>
                      <div class="am__work__main"><img src="https://i.pximg.net/work.jpg"></div>
                    </div>
                  </div>
                  <div class="article-item _feature-article-body__paragraph">
                    <div class="fab__paragraph _medium-editor-text"><p>后续正文总结段落。</p></div>
                  </div>
                  <div class="article-item _feature-article-body__heading" id="sec-2"><h3>二、视频专访</h3></div>
                  <div class="article-item _feature-article-body__movie"><div class="youtube"><iframe src="https://www.youtube.com/embed/RrPXzpUs1rQ"></iframe></div></div>
                  <div class="article-item _feature-article-body__article_card">
                    <article class="_article-card inspiration">
                      <a href="https://www.pixivision.net/zh/a/12013"><div style="background-image: url(https://i.pximg.net/c12013.jpg)"></div></a>
                      <a data-gtm-action="ClickCategory" data-gtm-label="interview"><span class="_category-label">专访</span></a>
                      <h2 class="arc__title"><a href="https://www.pixivision.net/zh/a/12013">往期访谈回顾</a></h2>
                      <time>2026.08.28</time>
                    </article>
                  </div>
                </div>
              </div>
            </body>
            </html>
        """.trimIndent()

        val detail = PixivisionParser.parseDetail("12208", html, lang = "zh")
        assertNotNull(detail)
        detail!!
        assertEquals("interview", detail.categorySlug)
        assertEquals("第一段导语介绍。", detail.intro)
        assertEquals(listOf("专访", "Artist's Spotlight"), detail.tags)
        assertEquals(1, detail.works.size)

        val blocks = detail.blocks
        assertTrue(blocks[0] is PixivisionBlock.TableOfContents)
        val toc = blocks[0] as PixivisionBlock.TableOfContents
        assertEquals("目录", toc.title)
        assertEquals(listOf("sec-1" to "一、创作介绍", "sec-2" to "二、视频专访"), toc.items.map { it.anchorId to it.label })

        val profile = blocks[1] as PixivisionBlock.Profile
        assertEquals("RUDA", profile.name)
        assertEquals("韩国插画师。", profile.bio)
        assertEquals(listOf("pixiv", "X"), profile.links.map { it.label })

        assertTrue(blocks[2] is PixivisionBlock.Heading)
        assertEquals("sec-1", (blocks[2] as PixivisionBlock.Heading).anchorId)
        assertEquals("▼特别公开部分绘制过程！", (blocks[3] as PixivisionBlock.Subheading).text)
        assertEquals("──请简单自我介绍。", (blocks[4] as PixivisionBlock.Question).text)
        val answer = blocks[5] as PixivisionBlock.Answer
        assertEquals("RUDA", answer.speakerName)
        assertEquals("大家好，我是RUDA。", answer.text)

        val img = blocks[6] as PixivisionBlock.Image
        assertEquals("https://i.pximg.net/imgaz/upload/20261028/786706904.gif", img.url)
        assertEquals("上色过程演示", img.caption)

        assertTrue(blocks[7] is PixivisionBlock.Work)
        assertEquals("139512050", (blocks[7] as PixivisionBlock.Work).work.workId)
        assertEquals("后续正文总结段落。", (blocks[8] as PixivisionBlock.Paragraph).text)
        assertEquals("sec-2", (blocks[9] as PixivisionBlock.Heading).anchorId)

        val video = blocks[10] as PixivisionBlock.Video
        assertEquals("YouTube", video.provider)
        assertEquals("RrPXzpUs1rQ", video.videoId)
        assertEquals("https://www.youtube.com/watch?v=RrPXzpUs1rQ", video.watchUrl)
        assertEquals("https://embed.pixiv.net/pixivision/zh/a/12208/ogimage.jpg", video.thumbnailUrl)

        val related = blocks[11] as PixivisionBlock.RelatedArticle
        assertEquals("12013", related.summary.id)
        assertEquals("往期访谈回顾", related.summary.title)
    }
}
