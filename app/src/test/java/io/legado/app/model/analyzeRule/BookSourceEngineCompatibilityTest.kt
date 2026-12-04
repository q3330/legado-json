package io.legado.app.model.analyzeRule

import cn.hutool.crypto.digest.DigestUtil
import cn.hutool.crypto.symmetric.AES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Golden regression tests guarding book-source parsing & crypto engine upgrades
 * (jsoup, JsoupXpath, json-path, hutool-crypto).
 */
class BookSourceEngineCompatibilityTest {

    private val sampleHtml = """
        <html>
          <body>
            <div class="list">
              <div class="item">
                <a class="title" href="/book/1">Book One<span>Extra</span></a>
                <p class="desc">Line A<br/>Line B</p>
              </div>
              <div class="item">
                <a class="title" href="/book/2">Book Two</a>
                <p class="desc">Line C</p>
              </div>
            </div>
          </body>
        </html>
    """.trimIndent()

    @Test
    fun `jsoup parses css, text, ownText, attr, and combinators`() {
        val analyzer = AnalyzeByJSoup(sampleHtml)

        assertEquals(2, analyzer.getElements("class.item").size)
        assertEquals("Book OneExtra\nBook Two", analyzer.getString("class.title@text"))
        assertEquals("Book One", analyzer.getString("class.title.0@ownText"))
        assertEquals("/book/1\n/book/2", analyzer.getString("class.title@href"))
        assertEquals("Book OneExtra", analyzer.getString("class.missing@text||class.title.0@text"))
        assertEquals("Book OneExtra\nLine C", analyzer.getString("class.title.0@text&&class.desc.1@text"))
        assertEquals(
            listOf("Book OneExtra", "/book/1", "Book Two", "/book/2"),
            analyzer.getStringList("class.title@text%%class.title@href"),
        )
    }

    @Test
    fun `xpath parses html, fragment auto-wrap, and combinators`() {
        val analyzer = AnalyzeByXPath(sampleHtml)
        assertEquals(listOf("Book OneExtra", "Book Two"), analyzer.getStringList("//a[@class='title']/allText()"))
        assertEquals(listOf("/book/1", "/book/2"), analyzer.getStringList("//a[@class='title']/@href"))
        assertEquals(listOf("Book Two"), analyzer.getStringList("//span[@class='none']/text()||//a[@href='/book/2']/text()"))

        val tdFragment = AnalyzeByXPath("<td>CellValue</td>")
        assertEquals(listOf("CellValue"), tdFragment.getStringList("//td/text()"))
    }

    @Test
    fun `jsonpath parses nested arrays, predicates, and combinators`() {
        val json = """
            {
              "code": 0,
              "data": {
                "items": [
                  {"id": 1, "name": "Alpha", "vip": false},
                  {"id": 2, "name": "Beta", "vip": true}
                ]
              }
            }
        """.trimIndent()
        val analyzer = AnalyzeByJSonPath(json)

        assertEquals(listOf("Alpha", "Beta"), analyzer.getStringList("$.data.items[*].name"))
        assertEquals("Beta", analyzer.getString("$.data.items[?(@.vip == true)].name"))
        assertEquals("Alpha", analyzer.getString("$.missing||$.data.items[0].name"))
    }

    @Test
    fun `hutool 5_8 crypto maintains package and aes-md5 compatibility`() {
        assertEquals("5d41402abc4b2a76b9719d911017c592", DigestUtil.md5Hex("hello"))

        val key = "1234567890123456".toByteArray()
        val iv = "6543210987654321".toByteArray()
        val aes = AES("CBC", "PKCS5Padding", key, iv)
        val encrypted = aes.encryptBase64("legado-book-source")
        assertTrue(encrypted.isNotBlank())
        assertEquals("legado-book-source", aes.decryptStr(encrypted))
    }
}
