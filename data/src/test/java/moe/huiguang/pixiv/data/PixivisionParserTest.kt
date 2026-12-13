package moe.huiguang.pixiv.data

import moe.huiguang.pixiv.data.model.PixivisionBlock
import moe.huiguang.pixiv.data.net.PixivisionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PixivisionParserTest {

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
