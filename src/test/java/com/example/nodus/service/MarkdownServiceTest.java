package com.example.nodus.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Markdown Rendering & HTML Sanitization (XSS) Unit Tests")
class MarkdownServiceTest {

    private MarkdownService markdownService;

    @BeforeEach
    void setUp() {
        markdownService = new MarkdownService();
    }

    @Test
    @DisplayName("Merender heading, paragraf, bold, italic, list, blockquote, dan code block")
    void rendersStandardMarkdownElements() {
        String md = """
                # Panduan Nodus

                Paragraf dengan **teks tebal**, *teks miring*, dan `kode inline`.

                - Item pertama
                - Item kedua

                1. Langkah satu
                2. Langkah dua

                > Catatan penting sistem.

                ```java
                System.out.println("Halo");
                ```
                """;

        String html = markdownService.renderSafeHtml(md);

        assertThat(html).contains("<h1>Panduan Nodus</h1>");
        assertThat(html).contains("<p>Paragraf dengan <strong>teks tebal</strong>, <em>teks miring</em>, dan <code>kode inline</code>.</p>");
        assertThat(html).contains("<ul><li>Item pertama</li><li>Item kedua</li></ul>");
        assertThat(html).contains("<ol><li>Langkah satu</li><li>Langkah dua</li></ol>");
        assertThat(html).contains("<blockquote><p>Catatan penting sistem.</p></blockquote>");
        assertThat(html).contains("<pre><code class=\"language-java\">System.out.println(&quot;Halo&quot;);</code></pre>");
    }

    @Test
    @DisplayName("Mengembalikan string kosong untuk input null atau kosong")
    void returnsEmptyStringForNullOrBlankInput() {
        assertThat(markdownService.renderSafeHtml(null)).isEmpty();
        assertThat(markdownService.renderSafeHtml("   \n  ")).isEmpty();
        assertThat(markdownService.sanitizeHtml(null)).isEmpty();
        assertThat(markdownService.sanitizeHtml("   ")).isEmpty();
    }

    @Test
    @DisplayName("Mengizinkan tautan dengan skema aman dan menambahkan rel=noopener noreferrer")
    void rendersSafeLinksWithNoopener() {
        String md = "Lihat [Dokumentasi](https://example.com/docs) dan [Bagian](#instalasi) serta [Lokal](/ui/books).";

        String html = markdownService.renderSafeHtml(md);

        assertThat(html).contains("<a href=\"https://example.com/docs\" rel=\"noopener noreferrer\">Dokumentasi</a>");
        assertThat(html).contains("<a href=\"#instalasi\" rel=\"noopener noreferrer\">Bagian</a>");
        assertThat(html).contains("<a href=\"/ui/books\" rel=\"noopener noreferrer\">Lokal</a>");
    }

    @Test
    @DisplayName("Mencegah XSS dari tag script, img onerror, dan svg onload pada input Markdown")
    void neutralizesRawHtmlAndScriptPayloadsInMarkdown() {
        String malicious = """
                Halo <script>alert('xss')</script>
                <img src=x onerror="alert(1)">
                <svg onload=alert(2)></svg>
                """;

        String html = markdownService.renderSafeHtml(malicious);

        assertThat(html).doesNotContain("<script>");
        assertThat(html).doesNotContain("<img");
        assertThat(html).doesNotContain("<svg");
        assertThat(html).contains("&lt;script&gt;alert(&#39;xss&#39;)&lt;/script&gt;");
    }

    @Test
    @DisplayName("Memblokir skema URL berbahaya (javascript:, data:, vbscript:, protocol-relative) pada tautan Markdown")
    void blocksUnsafeSchemesInMarkdownLinks() {
        String md = """
                [Klik1](javascript:alert(1))
                [Klik2](JaVaScRiPt:alert(2))
                [Klik3](data:text/html,<script>alert(3)</script>)
                [Klik4](vbscript:msgbox(4))
                [Klik5](//evil.example.com/phish)
                """;

        String html = markdownService.renderSafeHtml(md);

        assertThat(html).doesNotContain("<a href");
        assertThat(html).doesNotContain("javascript:");
        assertThat(html).doesNotContain("vbscript:");
        assertThat(html).doesNotContain("data:text/html");
        assertThat(html).contains("Klik1", "Klik2", "Klik3", "Klik4", "Klik5");
    }

    @Test
    @DisplayName("sanitizeHtml menghapus script, iframe, svg, dan atribut event handler on*=")
    void sanitizeHtmlStripsDangerousTagsAndEventHandlers() {
        String dirtyHtml = """
                <p onclick="alert(1)">Aman</p>
                <script>document.cookie='stolen'</script>
                <iframe src="https://evil.example.com"></iframe>
                <svg onload="alert('svg')"><circle r="10"/></svg>
                <img src="x" onerror="alert('img')">
                <a href="javascript:alert(1)" onclick="steal()">Link Jahat</a>
                <a href="https://lps.go.id" onmouseover="alert(2)">Link Aman</a>
                """;

        String clean = markdownService.sanitizeHtml(dirtyHtml);

        assertThat(clean).contains("<p>Aman</p>");
        assertThat(clean).contains("<a href=\"https://lps.go.id\" rel=\"noopener noreferrer\">Link Aman</a>");
        assertThat(clean).contains("<a>Link Jahat</a>");
        assertThat(clean).doesNotContain("<script", "</script", "<iframe", "<svg", "<img");
        assertThat(clean).doesNotContain("onclick", "onerror", "onload", "onmouseover", "javascript:");
    }

    @Test
    @DisplayName("isSafeUrl memvalidasi skema URL dengan ketat termasuk obfuscation spasi/tab")
    void validatesUrlSchemesStrictly() {
        assertThat(markdownService.isSafeUrl("https://lps.go.id/docs")).isTrue();
        assertThat(markdownService.isSafeUrl("http://localhost:8080/ui/books")).isTrue();
        assertThat(markdownService.isSafeUrl("mailto:tim@nodus.local")).isTrue();
        assertThat(markdownService.isSafeUrl("/ui/books/1")).isTrue();
        assertThat(markdownService.isSafeUrl("#chapter-1")).isTrue();

        assertThat(markdownService.isSafeUrl("javascript:alert(1)")).isFalse();
        assertThat(markdownService.isSafeUrl("java\tscript:alert(1)")).isFalse();
        assertThat(markdownService.isSafeUrl("  DATA:text/html;base64,PHNjcmlwdD4=")).isFalse();
        assertThat(markdownService.isSafeUrl("//evil.com/x")).isFalse();
        assertThat(markdownService.isSafeUrl("")).isFalse();
        assertThat(markdownService.isSafeUrl(null)).isFalse();
    }
}
