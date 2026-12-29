package com.lagradost.cloudstream3.utils

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class UnshortenUrlTest {
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String

    @BeforeTest
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        baseUrl = "http://127.0.0.1:${server.address.port}"
        server.createContext("/uprot") { exchange ->
            val html = """<html><body><a class="btn" href="https://maxstream.video/watch/abc123" target="_blank">Continue</a></body></html>"""
                .encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/adfly-missing") { exchange ->
            val html = "<html><body>no ysmm here</body></html>".encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/nuovo-empty") { exchange ->
            val html = "<html><body>no anchor</body></html>".encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/nuovo-blank-href") { exchange ->
            val html = """<html><body><a href="   ">Blank</a></body></html>""".encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/isecure-blank-src") { exchange ->
            val html = """<html><body><iframe src=""></iframe></body></html>""".encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/linkup-action") { exchange ->
            val html = """<html><body><form action="https://target.example/go/abc_123"><button>Go</button></form></body></html>"""
                .encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/linkup-iframe") { exchange ->
            val html = """<html><body><iframe src='https://embed.example/v/42'></iframe></body></html>"""
                .encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/linkup-empty-iframe-fallback-action") { exchange ->
            val html = """<html><body><iframe src=''></iframe><form action="https://target.example/go/abc_123"><button>Go</button></form></body></html>"""
                .encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/linkup-empty-iframe-fallback-href") { exchange ->
            val html = """<html><body><iframe src='   '></iframe><script>fn("href","first");fn("href","https://href.example/watch/99");</script></body></html>"""
                .encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/linkup-action-cross-quote") { exchange ->
            val html = """<html><body><form action="foo" data-x="a/b/c"><button>Go</button></form></body></html>"""
                .encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/linkup-all-blank") { exchange ->
            val html = """<html><body><iframe src=''></iframe><script>fn("href","");fn("href","   ");</script></body></html>"""
                .encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/linkup-multi-action") { exchange ->
            val html = """<html><body><form action="bad" method="post"></form><form action="https://target.example/go/second_2"><button>Go</button></form></body></html>"""
                .encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/linkup-href-newline-and-blank") { exchange ->
            val html = "<html><body><script>fn(\"href\",\"first\");fn(\"href\",\"   \");fn(\"href\",\"https://href.example/watch/99\n\");</script></body></html>"
                .encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/linkup-href-long-unclosed") { exchange ->
            val html = ("<html><body><script>fn(\"href\",\"" + "a".repeat(12_000) + "</script></body></html>")
                .encodeToByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.start()
    }

    @AfterTest
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun unshortenUprotExtractsCleanHrefGroup() = runBlocking {
        val result = ShortLink.unshortenUprot("$baseUrl/uprot")
        assertEquals("https://maxstream.video/watch/abc123", result)
    }

    @Test
    fun unshortenAdflyAndNuovoLinkHandleMissingElementsWithoutNpe() = runBlocking {
        val adflyUrl = "$baseUrl/adfly-missing"
        assertEquals(adflyUrl, ShortLink.unshortenAdfly(adflyUrl))

        val nuovoUrl = "$baseUrl/nuovo-empty"
        assertEquals(nuovoUrl, ShortLink.unshortenNuovoLink(nuovoUrl))

        val nuovoBlankUrl = "$baseUrl/nuovo-blank-href"
        assertEquals(nuovoBlankUrl, ShortLink.unshortenNuovoLink(nuovoBlankUrl))

        val isecureBlankUrl = "$baseUrl/isecure-blank-src"
        assertEquals(isecureBlankUrl, ShortLink.unshortenIsecure(isecureBlankUrl))
    }

    @Test
    fun unshortenLinkupExtractsFullActionAndIframeUrls() = runBlocking {
        assertEquals(
            "https://target.example/go/abc_123",
            ShortLink.unshortenLinkup("$baseUrl/linkup-action")
        )
        assertEquals(
            "https://embed.example/v/42",
            ShortLink.unshortenLinkup("$baseUrl/linkup-iframe")
        )
    }

    @Test
    fun unshortenLinkupHandlesBlankMatchesAndDoesNotCrossAttributeQuotes() = runBlocking {
        assertEquals(
            "https://target.example/go/abc_123",
            ShortLink.unshortenLinkup("$baseUrl/linkup-empty-iframe-fallback-action")
        )
        assertEquals(
            "https://href.example/watch/99",
            ShortLink.unshortenLinkup("$baseUrl/linkup-empty-iframe-fallback-href")
        )
        val crossQuoteUrl = "$baseUrl/linkup-action-cross-quote"
        assertEquals(
            crossQuoteUrl,
            ShortLink.unshortenLinkup(crossQuoteUrl)
        )
        val allBlankUrl = "$baseUrl/linkup-all-blank"
        assertEquals(
            allBlankUrl,
            ShortLink.unshortenLinkup(allBlankUrl)
        )
        assertEquals(
            "https://target.example/go/second_2",
            ShortLink.unshortenLinkup("$baseUrl/linkup-multi-action")
        )
        assertEquals(
            "https://href.example/watch/99",
            ShortLink.unshortenLinkup("$baseUrl/linkup-href-newline-and-blank")
        )
        val longUnclosedUrl = "$baseUrl/linkup-href-long-unclosed"
        assertEquals(
            longUnclosedUrl,
            ShortLink.unshortenLinkup(longUnclosedUrl)
        )
    }

    @Test
    fun unshortenHandlesMalformedOrNonUrlGracefully() = runBlocking {
        assertEquals("non trovato", ShortLink.unshorten("non trovato"))
        assertEquals("", ShortLink.unshorten("   "))
    }
}
