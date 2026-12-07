package com.example.nodus.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Layanan rendering Markdown menjadi HTML aman dan sanitasi HTML untuk mencegah celah XSS.
 */
@Service
public class MarkdownService {

    private static final Pattern HEADING_PATTERN = Pattern.compile("^(#{1,6})\\s++(.++)$");
    private static final Pattern UNORDERED_LIST_PATTERN = Pattern.compile("^[-*]\\s++(.++)$");
    private static final Pattern ORDERED_LIST_PATTERN = Pattern.compile("^\\d++\\.\\s++(.++)$");
    private static final Pattern BLOCKQUOTE_PATTERN = Pattern.compile("^>\\s?(.*)$");
    private static final Pattern HORIZONTAL_RULE_PATTERN = Pattern.compile("^([-*_]){3,}\\s*$");
    private static final Pattern FENCE_OPEN_PATTERN = Pattern.compile("^```([a-zA-Z0-9_-]*)$");

    private static final Pattern INLINE_CODE_PATTERN = Pattern.compile("`([^`]+)`");
    private static final Pattern LINK_PATTERN = Pattern.compile("\\[([^\\]]+)]\\(([^)]+)\\)");
    private static final Pattern BOLD_PATTERN = Pattern.compile("\\*\\*([^*]+)\\*\\*");
    private static final Pattern ITALIC_PATTERN = Pattern.compile("(?<!\\*)\\*([^*]+)\\*(?!\\*)");

    private static final Pattern DANGEROUS_BLOCK_TAGS = Pattern.compile(
            "(?is)<(script|style|iframe|object|embed|svg|math|form)\\b[^>]*>.*?</\\1>"
    );
    private static final Pattern DANGEROUS_VOID_TAGS = Pattern.compile(
            "(?is)<(script|style|iframe|object|embed|svg|math|form|input|button|meta|link|base)\\b[^>]*/?>"
    );
    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("(?is)<(/?)([a-zA-Z0-9]++)([^>]*+)>");
    private static final Pattern HREF_ATTR_PATTERN = Pattern.compile(
            "(?is)\\bhref\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))"
    );

    private static final Set<String> ALLOWED_TAGS = Set.of(
            "p", "br", "strong", "b", "em", "i", "code", "pre",
            "ul", "ol", "li", "blockquote", "h1", "h2", "h3", "h4", "h5", "h6", "hr", "a"
    );

    /**
     * Merender teks Markdown menjadi HTML yang sudah disanitasi dan aman dari injeksi XSS.
     */
    public String renderSafeHtml(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return "";
        }

        String normalized = markdown.replace("\r\n", "\n").replace("\r", "\n");
        String[] lines = normalized.split("\n", -1);
        StringBuilder out = new StringBuilder();
        StringBuilder paragraph = new StringBuilder();

        boolean inCodeBlock = false;
        String codeLang = "";
        StringBuilder codeBuffer = new StringBuilder();

        boolean inUl = false;
        boolean inOl = false;

        for (String line : lines) {
            if (inCodeBlock) {
                if (line.trim().equals("```")) {
                    appendCodeBlock(out, codeLang, codeBuffer.toString());
                    codeBuffer.setLength(0);
                    codeLang = "";
                    inCodeBlock = false;
                } else {
                    if (codeBuffer.length() > 0) {
                        codeBuffer.append('\n');
                    }
                    codeBuffer.append(line);
                }
                continue;
            }

            Matcher fenceOpen = FENCE_OPEN_PATTERN.matcher(line.trim());
            if (fenceOpen.matches()) {
                flushParagraph(out, paragraph);
                inUl = closeListIfOpen(out, inUl, "ul");
                inOl = closeListIfOpen(out, inOl, "ol");
                inCodeBlock = true;
                codeLang = fenceOpen.group(1);
                continue;
            }

            if (line.trim().isEmpty()) {
                flushParagraph(out, paragraph);
                inUl = closeListIfOpen(out, inUl, "ul");
                inOl = closeListIfOpen(out, inOl, "ol");
                continue;
            }

            if (HORIZONTAL_RULE_PATTERN.matcher(line.trim()).matches()) {
                flushParagraph(out, paragraph);
                inUl = closeListIfOpen(out, inUl, "ul");
                inOl = closeListIfOpen(out, inOl, "ol");
                out.append("<hr>");
                continue;
            }

            Matcher heading = HEADING_PATTERN.matcher(line);
            if (heading.matches()) {
                flushParagraph(out, paragraph);
                inUl = closeListIfOpen(out, inUl, "ul");
                inOl = closeListIfOpen(out, inOl, "ol");
                int level = heading.group(1).length();
                out.append("<h").append(level).append('>')
                        .append(renderInline(heading.group(2).trim()))
                        .append("</h").append(level).append('>');
                continue;
            }

            Matcher ulItem = UNORDERED_LIST_PATTERN.matcher(line);
            if (ulItem.matches()) {
                flushParagraph(out, paragraph);
                inOl = closeListIfOpen(out, inOl, "ol");
                if (!inUl) {
                    out.append("<ul>");
                    inUl = true;
                }
                out.append("<li>").append(renderInline(ulItem.group(1).trim())).append("</li>");
                continue;
            }

            Matcher olItem = ORDERED_LIST_PATTERN.matcher(line);
            if (olItem.matches()) {
                flushParagraph(out, paragraph);
                inUl = closeListIfOpen(out, inUl, "ul");
                if (!inOl) {
                    out.append("<ol>");
                    inOl = true;
                }
                out.append("<li>").append(renderInline(olItem.group(1).trim())).append("</li>");
                continue;
            }

            Matcher quote = BLOCKQUOTE_PATTERN.matcher(line);
            if (quote.matches()) {
                flushParagraph(out, paragraph);
                inUl = closeListIfOpen(out, inUl, "ul");
                inOl = closeListIfOpen(out, inOl, "ol");
                out.append("<blockquote><p>")
                        .append(renderInline(quote.group(1).trim()))
                        .append("</p></blockquote>");
                continue;
            }

            inUl = closeListIfOpen(out, inUl, "ul");
            inOl = closeListIfOpen(out, inOl, "ol");
            if (paragraph.length() > 0) {
                paragraph.append(' ');
            }
            paragraph.append(line.trim());
        }

        if (inCodeBlock) {
            appendCodeBlock(out, codeLang, codeBuffer.toString());
        }
        flushParagraph(out, paragraph);
        closeListIfOpen(out, inUl, "ul");
        closeListIfOpen(out, inOl, "ol");

        return out.toString();
    }

    /**
     * Menyaring HTML mentah menggunakan pendekatan allowlist tag dan atribut aman.
     * Menghapus tag berbahaya (script, iframe, svg, dll.), event handler on*=, dan skema URL berbahaya.
     */
    public String sanitizeHtml(String rawHtml) {
        if (rawHtml == null || rawHtml.isBlank()) {
            return "";
        }

        String cleaned = DANGEROUS_BLOCK_TAGS.matcher(rawHtml).replaceAll("");
        cleaned = DANGEROUS_VOID_TAGS.matcher(cleaned).replaceAll("");

        Matcher tagMatcher = HTML_TAG_PATTERN.matcher(cleaned);
        StringBuilder result = new StringBuilder();
        while (tagMatcher.find()) {
            boolean isClosing = "/".equals(tagMatcher.group(1));
            String tagName = tagMatcher.group(2).toLowerCase(Locale.ROOT);
            String rawAttrs = tagMatcher.group(3);

            if (!ALLOWED_TAGS.contains(tagName)) {
                tagMatcher.appendReplacement(result, "");
                continue;
            }

            if (isClosing) {
                tagMatcher.appendReplacement(result, Matcher.quoteReplacement("</" + tagName + ">"));
                continue;
            }

            if ("a".equals(tagName)) {
                String safeHref = extractSafeHref(rawAttrs);
                if (safeHref != null) {
                    String replacement = "<a href=\"" + escapeHtml(safeHref) + "\" rel=\"noopener noreferrer\">";
                    tagMatcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
                } else {
                    tagMatcher.appendReplacement(result, "<a>");
                }
            } else {
                tagMatcher.appendReplacement(result, Matcher.quoteReplacement("<" + tagName + ">"));
            }
        }
        tagMatcher.appendTail(result);
        return result.toString();
    }

    /**
     * Memvalidasi bahwa URL hanya memakai skema aman (http, https, mailto, relative path, atau anchor).
     */
    public boolean isSafeUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return false;
        }
        String decoded = unescapeBasicEntities(rawUrl)
                .replaceAll("[\\p{Cntrl}\\s]+", "")
                .toLowerCase(Locale.ROOT);

        if (decoded.isEmpty()) {
            return false;
        }
        if (decoded.startsWith("/") || decoded.startsWith("#")) {
            return !decoded.startsWith("//");
        }
        return decoded.startsWith("http://")
                || decoded.startsWith("https://")
                || decoded.startsWith("mailto:");
    }

    private String renderInline(String rawText) {
        String escaped = escapeHtml(rawText);

        List<String> codeTokens = new ArrayList<>();
        Matcher codeMatcher = INLINE_CODE_PATTERN.matcher(escaped);
        StringBuilder afterCode = new StringBuilder();
        while (codeMatcher.find()) {
            String token = "@@CODE" + codeTokens.size() + "@@";
            codeTokens.add("<code>" + codeMatcher.group(1) + "</code>");
            codeMatcher.appendReplacement(afterCode, Matcher.quoteReplacement(token));
        }
        codeMatcher.appendTail(afterCode);

        String formatted = afterCode.toString();

        Matcher linkMatcher = LINK_PATTERN.matcher(formatted);
        StringBuilder afterLinks = new StringBuilder();
        while (linkMatcher.find()) {
            String label = linkMatcher.group(1);
            String url = unescapeBasicEntities(linkMatcher.group(2).trim());
            if (isSafeUrl(url)) {
                String safeAnchor = "<a href=\"" + escapeHtml(url) + "\" rel=\"noopener noreferrer\">" + label + "</a>";
                linkMatcher.appendReplacement(afterLinks, Matcher.quoteReplacement(safeAnchor));
            } else {
                linkMatcher.appendReplacement(afterLinks, Matcher.quoteReplacement(label));
            }
        }
        linkMatcher.appendTail(afterLinks);

        formatted = BOLD_PATTERN.matcher(afterLinks.toString()).replaceAll("<strong>$1</strong>");
        formatted = ITALIC_PATTERN.matcher(formatted).replaceAll("<em>$1</em>");

        for (int i = 0; i < codeTokens.size(); i++) {
            formatted = formatted.replace("@@CODE" + i + "@@", codeTokens.get(i));
        }
        return formatted;
    }

    private void appendCodeBlock(StringBuilder out, String lang, String content) {
        if (lang != null && !lang.isBlank()) {
            out.append("<pre><code class=\"language-")
                    .append(escapeHtml(lang))
                    .append("\">")
                    .append(escapeHtml(content))
                    .append("</code></pre>");
        } else {
            out.append("<pre><code>")
                    .append(escapeHtml(content))
                    .append("</code></pre>");
        }
    }

    private void flushParagraph(StringBuilder out, StringBuilder paragraph) {
        if (paragraph.length() > 0) {
            out.append("<p>").append(renderInline(paragraph.toString())).append("</p>");
            paragraph.setLength(0);
        }
    }

    private boolean closeListIfOpen(StringBuilder out, boolean isOpen, String tag) {
        if (isOpen) {
            out.append("</").append(tag).append('>');
        }
        return false;
    }

    private String extractSafeHref(String rawAttrs) {
        if (rawAttrs == null || rawAttrs.isBlank()) {
            return null;
        }
        Matcher matcher = HREF_ATTR_PATTERN.matcher(rawAttrs);
        if (!matcher.find()) {
            return null;
        }
        String candidate = matcher.group(1) != null ? matcher.group(1)
                : (matcher.group(2) != null ? matcher.group(2) : matcher.group(3));
        if (candidate == null) {
            return null;
        }
        String trimmed = candidate.trim();
        return isSafeUrl(trimmed) ? trimmed : null;
    }

    private String unescapeBasicEntities(String input) {
        return input
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }

    static String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length() + 16);
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
