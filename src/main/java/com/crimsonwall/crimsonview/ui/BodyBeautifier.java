/*
 * CrimsonView - Document-Ready HTTP Screenshots for ZAP.
 *
 * Renico Koen / Crimson Wall / 2026
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.crimsonwall.crimsonview.ui;

import com.crimsonwall.crimsonview.redact.RedactConfig;
import com.crimsonwall.crimsonview.redact.RedactEntry;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyledDocument;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;

/**
 * Formats and syntax-highlights HTTP body content for display in a {@link StyledDocument}.
 *
 * <p>Supports JSON (pretty-print + highlight), XML (pretty-print + highlight), HTML (highlight
 * only), and plain text. Bodies exceeding size thresholds are either truncated or displayed as
 * plain text without highlighting to keep the UI responsive.
 *
 * <p>Redaction is performed before formatting by pre-processing the body string with {@link
 * #redactBody}. Redacted spans are wrapped in {@link #REDACT_START} / {@link #REDACT_END} sentinel
 * sequences so the per-format highlighters can emit them in the redacted colour without disrupting
 * surrounding syntax colouring.
 */
public final class BodyBeautifier {

    private static final Logger LOGGER = LogManager.getLogger(BodyBeautifier.class);

    private static final int MAX_BODY_BYTES = 1_000_000;
    private static final int MAX_BODY_LENGTH = 500_000;
    private static final int MAX_JSON_INPUT = 300_000;
    private static final int MAX_XML_INPUT = 50_000;
    private static final int MAX_HTML_INPUT = 50_000;
    private static final int MAX_JSON_HIGHLIGHT = 60_000;
    private static final int MAX_PLAIN_LENGTH = 200_000;
    private static final int MAX_TAG_NAME_LENGTH = 1_024;
    private static final int MAX_ATTR_VALUE_LENGTH = 10_000;
    private static final int MAX_XML_ATTRS = 100;
    private static final int MAX_XML_HIGHLIGHT_TOTAL = 500_000;

    private static final String TRUNCATION_NOTE = "\n\n--- Body truncated at %d characters ---\n";

    private static final Pattern CONTENT_TYPE_CHARSET = Pattern.compile("charset=([\\w-]+)");

    /** Start sentinel for a redacted span embedded in pre-processed body text. */
    static final String REDACT_START = "\001R[";

    /** End sentinel for a redacted span. */
    static final String REDACT_END = "]\001";

    /** Separates the hidden text index from the replacement in a marker. */
    private static final char INDEX_MARK = '\002';

    /** Thread-local factory hardened against XXE and XML bombs. */
    private static final ThreadLocal<TransformerFactory> TRANSFORMER_FACTORY =
            ThreadLocal.withInitial(
                    () -> {
                        TransformerFactory tf = TransformerFactory.newInstance();
                        boolean secureProcessingEnabled = false;
                        try {
                            tf.setFeature(
                                    "http://javax.xml.XMLConstants/feature/secure-processing",
                                    true);
                            secureProcessingEnabled = true;
                        } catch (Exception e) {
                            LOGGER.warn("Secure processing not supported, XXE protection disabled");
                        }
                        try {
                            tf.setFeature(
                                    "http://apache.org/xml/features/disallow-doctype-decl",
                                    true);
                        } catch (Exception e) {
                            if (secureProcessingEnabled) {
                                LOGGER.warn("Could not disable DOCTYPE declarations");
                            }
                        }
                        try {
                            tf.setFeature(
                                    "http://xml.org/sax/features/external-general-entities",
                                    false);
                        } catch (Exception e) {
                            if (secureProcessingEnabled) {
                                LOGGER.warn("Could not disable external general entities");
                            }
                        }
                        try {
                            tf.setFeature(
                                    "http://xml.org/sax/features/external-parameter-entities",
                                    false);
                        } catch (Exception e) {
                            if (secureProcessingEnabled) {
                                LOGGER.warn("Could not disable external parameter entities");
                            }
                        }
                        if (!secureProcessingEnabled) {
                            throw new IllegalStateException(
                                    "XML processor does not support secure processing");
                        }
                        return tf;
                    });

    private BodyBeautifier() {}

    /**
     * Renders body bytes into the given document, choosing the appropriate formatter based on the
     * Content-Type header.
     *
     * @param doc the target document
     * @param contentType the Content-Type header value; may be {@code null}
     * @param bodyBytes the raw body bytes
     * @param renderer the renderer supplying colour attributes and redaction state
     */
    public static void renderBody(
            StyledDocument doc,
            String contentType,
            byte[] bodyBytes,
            HttpMessageRenderer renderer) {
        if (bodyBytes == null || bodyBytes.length == 0) {
            return;
        }
        if (bodyBytes.length > MAX_BODY_BYTES) {
            renderTruncated(doc, bodyBytes, renderer);
            return;
        }
        // The markers use the hidden texts only during this render.
        renderer.clearHiddenBodyTexts();
        try {
            renderDecodedBody(doc, contentType, bodyBytes, renderer);
        } finally {
            renderer.clearHiddenBodyTexts();
        }
    }

    /** Decodes, redacts and formats a body that is not too large. */
    private static void renderDecodedBody(
            StyledDocument doc,
            String contentType,
            byte[] bodyBytes,
            HttpMessageRenderer renderer) {
        String charset = extractCharset(contentType);
        String body = bytesToString(bodyBytes, charset);

        boolean truncated = false;
        if (body.length() > MAX_BODY_LENGTH) {
            body = body.substring(0, MAX_BODY_LENGTH);
            truncated = true;
        }

        // Remove marker bytes from the input in all modes.
        body = sanitizeSentinels(body);

        // XML is formatted first and redacted in renderXml. Markers are not legal XML.
        if (renderer.isRedactEnabled() && !isXml(contentType)) {
            body = redactBody(body, renderer);
        }

        if (contentType == null) {
            renderPlain(doc, body, renderer);
        } else {
            String lower = contentType.toLowerCase();
            if (lower.contains("application/json") || lower.contains("text/json")) {
                renderJson(doc, body, renderer);
            } else if (isXml(contentType)) {
                renderXml(doc, body, renderer);
            } else if (lower.contains("text/html")) {
                renderHtml(doc, body, renderer);
            } else {
                renderPlain(doc, body, renderer);
            }
        }
        if (truncated) {
            appendText(
                    doc,
                    String.format(TRUNCATION_NOTE, MAX_BODY_LENGTH),
                    renderer.getAttrOffset());
        }
    }

    private static boolean isXml(String contentType) {
        if (contentType == null) {
            return false;
        }
        String lower = contentType.toLowerCase();
        return !lower.contains("json")
                && (lower.contains("application/xml")
                        || lower.contains("text/xml")
                        || (lower.contains("application/") && lower.contains("+xml")));
    }

    // Extra text that redaction can see after the cut, so a secret at the edge stays complete.
    private static final int EXPORT_OVERLAP = 10_000;

    /**
     * Redacts a body for a text export and limits its length. The method cuts the input before
     * redaction, so a large body does not use up the time budget.
     *
     * @param body the body text
     * @param config the redaction configuration
     * @param limit the most characters to return
     * @return the redacted text
     */
    static String redactForExport(String body, RedactConfig config, int limit) {
        boolean cut = body.length() > limit + EXPORT_OVERLAP;
        String input = cut ? body.substring(0, limit + EXPORT_OVERLAP) : body;
        String redacted = redactBodyPlain(input, config);
        if (redacted.equals(RedactionRange.withheldNote())) {
            return redacted;
        }
        // The end of a cut input can hold a part of a secret. Remove it.
        int keep = cut ? redacted.length() - EXPORT_OVERLAP : redacted.length();
        return redacted.substring(0, Math.max(0, Math.min(limit, keep)));
    }

    /**
     * Pre-processes a body string, wrapping matched redaction spans in {@link #REDACT_START} and
     * {@link #REDACT_END} sentinels. All active rules are matched against the original input in a
     * single pass (ranges are collected, merged, then replaced) so that no rule can corrupt another
     * rule's sentinel markers.
     *
     * @param body the body string to process
     * @param renderer the renderer supplying the active redaction config
     * @return the body with redacted spans wrapped in sentinels
     */
    static String redactBody(String body, HttpMessageRenderer renderer) {
        RedactConfig config = renderer.getRedactConfig();
        if (config == null || !config.isEnabled()) {
            return body;
        }
        List<RedactEntry> activeEntries = config.getActiveEntries();
        if (activeEntries.isEmpty()) {
            return body;
        }

        String input = sanitizeSentinels(body);

        List<RedactionRange> merged = collectMergedRangesWithReplacement(input, activeEntries, config);
        if (merged.isEmpty()) {
            return body;
        }

        return buildRedactedStringWithSentinels(input, merged, renderer).toString();
    }

    /**
     * Applies redaction rules to {@code body}, replacing matched spans with the configured
     * replacement text (plain string, no sentinels). Suitable for text exports such as cURL
     * commands and Markdown where sentinel colouring is not needed.
     *
     * @param body the body string to process
     * @param config the active redaction configuration
     * @return the body with matched spans replaced by plain replacement text
     */
    static String redactBodyPlain(String body, RedactConfig config) {
        if (config == null || !config.isEnabled()) {
            return body;
        }
        List<RedactEntry> activeEntries = config.getActiveEntries();
        if (activeEntries.isEmpty()) {
            return body;
        }

        String input = sanitizeSentinels(body);

        List<RedactionRange> merged = collectMergedRangesWithReplacement(input, activeEntries, config);
        if (merged.isEmpty()) {
            return body;
        }

        return buildRedactedStringPlain(input, merged).toString();
    }

    private static final int MAX_REDACT_MATCHES = 1_000_000;

    /**
     * Collects all regex match ranges from all active entries against {@code input}, then merges
     * overlapping ranges. Each merged range carries its per-entry replacement text.
     * Matching is done on the original input so no rule can affect another.
     *
     * @return sorted, merged list of {@link RedactionRange} instances
     */
    private static List<RedactionRange> collectMergedRangesWithReplacement(
            String input, List<RedactEntry> activeEntries, RedactConfig config) {
        return RedactionRange.collectAndMerge(input, activeEntries, config, MAX_REDACT_MATCHES);
    }

    /** Builds the redacted output string with sentinel-wrapped replacement for colour tracking. */
    private static StringBuilder buildRedactedStringWithSentinels(
            String input, List<RedactionRange> merged, HttpMessageRenderer renderer) {
        StringBuilder result = new StringBuilder(input.length() + 64);
        int pos = 0;
        for (RedactionRange range : merged) {
            if (range.start() > pos) {
                result.append(input, pos, range.start());
            }
            // The renderer keeps the hidden text. The marker holds only its index.
            int index = renderer.addHiddenBodyText(input.substring(range.start(), range.end()));
            result.append(REDACT_START)
                    .append(index)
                    .append(INDEX_MARK)
                    .append(range.replacement())
                    .append(REDACT_END);
            pos = range.end();
        }
        if (pos < input.length()) {
            result.append(input, pos, input.length());
        }
        return result;
    }

    /** Builds the redacted output string with plain replacement text (no sentinels). */
    private static StringBuilder buildRedactedStringPlain(
            String input, List<RedactionRange> merged) {
        StringBuilder result = new StringBuilder(input.length() + 64);
        int pos = 0;
        for (RedactionRange range : merged) {
            if (range.start() > pos) {
                result.append(input, pos, range.start());
            }
            result.append(range.replacement());
            pos = range.end();
        }
        if (pos < input.length()) {
            result.append(input, pos, input.length());
        }
        return result;
    }

    private static void renderTruncated(
            StyledDocument doc, byte[] bodyBytes, HttpMessageRenderer renderer) {
        SimpleAttributeSet attrPunct = renderer.getAttrPunct();
        SimpleAttributeSet attrOffset = renderer.getAttrOffset();
        appendText(doc, "[Body too large to display: ", attrPunct);
        appendText(doc, String.format("%,d bytes", bodyBytes.length), attrOffset);
        appendText(doc, " (max ", attrPunct);
        appendText(doc, String.format("%,d", MAX_BODY_BYTES), attrOffset);
        appendText(doc, ", body sha256 hash: ", attrPunct);
        appendText(doc, sha256Hex(bodyBytes), attrOffset);
        appendText(doc, ")]", attrPunct);
    }

    /**
     * Computes the SHA-256 hash of the given bytes as a lowercase hex string.
     *
     * @param bytes the bytes to hash
     * @return the 64-character hex hash, or {@code "<unavailable>"} if SHA-256 is not supported
     */
    private static String sha256Hex(byte[] bytes) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            LOGGER.warn("SHA-256 not available for oversized body hash", e);
            return "<unavailable>";
        }
    }

    /**
     * Renders a JSON body, falling back to plain text if the input exceeds the JSON size limit.
     *
     * @param doc      the target document
     * @param json     the JSON string to render
     * @param renderer the renderer supplying colour attributes
     */
    static void renderJson(StyledDocument doc, String json, HttpMessageRenderer renderer) {
        if (json.length() > MAX_JSON_INPUT) {
            renderPlain(doc, json, renderer);
            return;
        }
        String pretty = prettyPrintJson(json);
        // Highlighting adds one text run for each token. It is too slow for large bodies.
        if (pretty.length() > MAX_JSON_HIGHLIGHT) {
            renderPlain(doc, pretty, renderer);
            return;
        }
        highlightJson(doc, pretty, renderer);
    }

    /**
     * Pretty-prints a JSON string using a minimal hand-written formatter that preserves embedded
     * redaction sentinels.
     *
     * @param json the JSON string to format
     * @return the indented JSON string
     */
    static String prettyPrintJson(String json) {
        if (json == null || json.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        int indent = 0;
        boolean inString = false;
        boolean escape = false;

        int len = json.length();
        for (int i = 0; i < len; i++) {
            char c = json.charAt(i);

            // Copy a redaction marker unchanged, inside and outside strings.
            if (c == '\001') {
                int end = json.indexOf(REDACT_END, i);
                if (end >= 0) {
                    out.append(json, i, end + REDACT_END.length());
                    i = end + REDACT_END.length() - 1;
                    escape = false;
                    continue;
                }
            }

            if (escape) {
                out.append(c);
                if (c == 'u' && i + 4 < len) {
                    out.append(json, i + 1, i + 5);
                    i += 4;
                }
                escape = false;
                continue;
            }
            if (c == '\\' && inString) {
                out.append(c);
                escape = true;
                continue;
            }
            if (c == '"') {
                inString = !inString;
                out.append(c);
                continue;
            }
            if (inString) {
                out.append(c);
                continue;
            }

            switch (c) {
                case '[':
                case '{':
                    out.append(c);
                    indent += 2;
                    out.append('\n');
                    out.append(" ".repeat(indent));
                    break;
                case ']':
                case '}':
                    indent = Math.max(0, indent - 2);
                    {
                        int last = out.length() - 1;
                        while (last >= 0 && Character.isWhitespace(out.charAt(last))) {
                            last--;
                        }
                        if (last >= 0 && (out.charAt(last) == '{' || out.charAt(last) == '[')) {
                            // Keep empty containers compact: {}, []
                            out.setLength(last + 1);
                            out.append(c);
                        } else {
                            out.append('\n');
                            out.append(" ".repeat(indent));
                            out.append(c);
                        }
                    }
                    break;
                case ',':
                    out.append(c);
                    out.append('\n');
                    out.append(" ".repeat(indent));
                    break;
                case ':':
                    out.append(c);
                    out.append(' ');
                    break;
                default:
                    if (!Character.isWhitespace(c)) {
                        out.append(c);
                    }
                    break;
            }
        }
        return out.toString();
    }

    /**
     * Applies One Dark syntax highlighting to a JSON string, emitting styled segments into the document.
     * Handles embedded redaction sentinels by rendering them in the redacted colour.
     *
     * @param doc      the target document
     * @param json     the (pretty-printed) JSON to highlight
     * @param renderer the renderer supplying colour attributes
     */
    static void highlightJson(StyledDocument doc, String json, HttpMessageRenderer renderer) {
        SimpleAttributeSet attrKey = renderer.getAttrKey();
        SimpleAttributeSet attrString = renderer.getAttrString();
        SimpleAttributeSet attrNumber = renderer.getAttrNumber();
        SimpleAttributeSet attrBoolNull = renderer.getAttrBoolNull();
        SimpleAttributeSet attrPunct = renderer.getAttrPunct();

        int i = 0;
        int len = json.length();
        while (i < len) {
            char c = json.charAt(i);

            if (c == '\001' && json.startsWith(REDACT_START, i)) {
                int end = json.indexOf(REDACT_END, i);
                if (end >= 0) {
                    appendMarker(doc, json.substring(i + REDACT_START.length(), end), renderer);
                    i = end + REDACT_END.length();
                    continue;
                }
            }

            if (Character.isWhitespace(c)
                    || c == '{'
                    || c == '}'
                    || c == '['
                    || c == ']'
                    || c == ':'
                    || c == ',') {
                appendText(doc, String.valueOf(c), attrPunct);
                i++;
                continue;
            }

            if (c == '"') {
                // Scan the string token, splitting around embedded redaction sentinels so
                // redacted values inside JSON strings are rendered in the redacted colour.
                i++;
                List<String> segments = new ArrayList<>();
                List<Boolean> redacted = new ArrayList<>();
                StringBuilder normal = new StringBuilder();
                normal.append('"');
                while (i < len) {
                    char sc = json.charAt(i);
                    if (sc == '\\' && i + 1 < len && json.charAt(i + 1) != '\001') {
                        normal.append(json, i, i + 2);
                        i += 2;
                        continue;
                    }
                    if (sc == '\001' && json.startsWith(REDACT_START, i)) {
                        int end = json.indexOf(REDACT_END, i);
                        if (end >= 0) {
                            if (normal.length() > 0) {
                                segments.add(normal.toString());
                                redacted.add(Boolean.FALSE);
                                normal.setLength(0);
                            }
                            segments.add(json.substring(i + REDACT_START.length(), end));
                            redacted.add(Boolean.TRUE);
                            i = end + REDACT_END.length();
                            continue;
                        }
                    }
                    if (sc == '"') {
                        normal.append(sc);
                        i++;
                        break;
                    }
                    normal.append(sc);
                    i++;
                }
                if (normal.length() > 0) {
                    segments.add(normal.toString());
                    redacted.add(Boolean.FALSE);
                }
                boolean isKey = false;
                int peek = i;
                while (peek < len && json.charAt(peek) == ' ') {
                    peek++;
                }
                if (peek < len && json.charAt(peek) == ':') {
                    isKey = true;
                }
                SimpleAttributeSet base = isKey ? attrKey : attrString;
                for (int s = 0; s < segments.size(); s++) {
                    if (redacted.get(s).booleanValue()) {
                        appendMarker(doc, segments.get(s), renderer);
                    } else {
                        appendText(doc, segments.get(s), base);
                    }
                }
                continue;
            }

            if (c == '-' || (c >= '0' && c <= '9')) {
                int start = i;
                while (i < len) {
                    char nc = json.charAt(i);
                    if (nc == '-'
                            || nc == '+'
                            || nc == '.'
                            || nc == 'e'
                            || nc == 'E'
                            || (nc >= '0' && nc <= '9')) {
                        i++;
                    } else {
                        break;
                    }
                }
                appendText(doc, json.substring(start, i), attrNumber);
                continue;
            }

            if (json.startsWith("true", i)) {
                appendText(doc, "true", attrBoolNull);
                i += 4;
                continue;
            }
            if (json.startsWith("false", i)) {
                appendText(doc, "false", attrBoolNull);
                i += 5;
                continue;
            }
            if (json.startsWith("null", i)) {
                appendText(doc, "null", attrBoolNull);
                i += 4;
                continue;
            }

            appendText(doc, String.valueOf(c), attrPunct);
            i++;
        }
    }

    /**
     * Renders an XML body, falling back to plain text if the input exceeds the XML size limit.
     *
     * @param doc      the target document
     * @param xml      the XML string to render
     * @param renderer the renderer supplying colour attributes
     */
    static void renderXml(StyledDocument doc, String xml, HttpMessageRenderer renderer) {
        if (xml.length() > MAX_XML_INPUT) {
            renderPlain(
                    doc,
                    renderer.isRedactEnabled() ? redactBody(xml, renderer) : xml,
                    renderer);
            return;
        }
        // Pretty-print raw XML first, then apply redaction once; this avoids feeding sentinel
        // control characters through the XSLT processor and keeps redacted spans styled.
        String pretty = prettyPrintXml(xml);
        if (pretty.length() > MAX_XML_HIGHLIGHT_TOTAL) {
            pretty = pretty.substring(0, MAX_XML_HIGHLIGHT_TOTAL);
        }
        if (renderer.isRedactEnabled()) {
            pretty = redactBody(pretty, renderer);
        }
        highlightXml(doc, pretty, renderer);
    }

    /**
     * Pretty-prints XML using the JDK XSLT identity transform with indentation enabled.
     *
     * @param xml the XML string to format
     * @return indented XML, or the original string if transformation fails
     */
    static String prettyPrintXml(String xml) {
        try {
            Transformer transformer = TRANSFORMER_FACTORY.get().newTransformer();
            transformer.setOutputProperty("indent", "yes");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            transformer.setOutputProperty("omit-xml-declaration", "yes");
            StreamSource source = new StreamSource(new StringReader(xml));
            StringWriter writer = new StringWriter();
            StreamResult result = new StreamResult(writer);
            transformer.transform(source, result);
            return writer.toString().trim();
        } catch (IllegalStateException e) {
            LOGGER.warn("XML pretty-print disabled due to XXE vulnerability", e);
            return "[XML formatting disabled for security]";
        } catch (Exception e) {
            return xml;
        }
    }

    /**
     * Applies syntax highlighting to XML/HTML content, recognising tags, attributes, comments,
     * CDATA sections, and embedded redaction sentinels.
     *
     * @param doc      the target document
     * @param xml      the XML string to highlight
     * @param renderer the renderer supplying colour attributes
     */
    static void highlightXml(StyledDocument doc, String xml, HttpMessageRenderer renderer) {
        SimpleAttributeSet attrKey = renderer.getAttrKey();
        SimpleAttributeSet attrString = renderer.getAttrString();
        SimpleAttributeSet attrNumber = renderer.getAttrNumber();
        SimpleAttributeSet attrPunct = renderer.getAttrPunct();
        SimpleAttributeSet attrOffset = renderer.getAttrOffset();

        int[] totalInserted = {0};
        int i = 0;
        int len = xml.length();

        while (i < len) {
            if (totalInserted[0] >= MAX_XML_HIGHLIGHT_TOTAL) {
                appendText(doc, "\n...[display truncated]", attrPunct);
                return;
            }

            if (xml.charAt(i) == '\001' && xml.startsWith(REDACT_START, i)) {
                int end = xml.indexOf(REDACT_END, i);
                if (end >= 0) {
                    appendMarkerTracked(
                            doc,
                            xml.substring(i + REDACT_START.length(), end),
                            renderer,
                            totalInserted);
                    i = end + REDACT_END.length();
                    continue;
                }
            }

            if (i + 3 < len && xml.charAt(i) == '<' && xml.startsWith("<!--", i)) {
                int end = xml.indexOf("-->", i + 4);
                end = (end == -1) ? len - 3 : end + 3;
                // This section can hold redaction markers.
                appendRedactedContent(
                        doc,
                        xml.substring(i, Math.min(end, i + MAX_XML_HIGHLIGHT_TOTAL)),
                        attrOffset,
                        renderer,
                        totalInserted);
                i = end;
                continue;
            }
            if (i + 8 < len && xml.startsWith("<![CDATA[", i)) {
                int end = xml.indexOf("]]>", i + 9);
                end = (end == -1) ? len - 3 : end + 3;
                // This section can hold redaction markers.
                appendRedactedContent(
                        doc,
                        xml.substring(i, Math.min(end, i + MAX_XML_HIGHLIGHT_TOTAL)),
                        attrString,
                        renderer,
                        totalInserted);
                i = end;
                continue;
            }
            if (xml.charAt(i) == '<') {
                i =
                        highlightXmlTag(
                                doc,
                                xml,
                                i,
                                len,
                                attrKey,
                                attrString,
                                attrNumber,
                                attrPunct,
                                renderer,
                                totalInserted);
                continue;
            }
            // Always take one character, or a lone sentinel byte stops the loop.
            int start = i++;
            while (i < len && xml.charAt(i) != '<' && xml.charAt(i) != '\001') {
                i++;
            }
            appendTextTracked(doc, xml.substring(start, i), attrPunct, totalInserted);
        }
    }

    private static int highlightXmlTag(
            StyledDocument doc,
            String xml,
            int i,
            int len,
            SimpleAttributeSet attrKey,
            SimpleAttributeSet attrString,
            SimpleAttributeSet attrNumber,
            SimpleAttributeSet attrPunct,
            HttpMessageRenderer renderer,
            int[] totalInserted) {
        appendTextTracked(doc, "<", attrPunct, totalInserted);
        i++;

        if (i < len && xml.charAt(i) == '/') {
            appendTextTracked(doc, "/", attrPunct, totalInserted);
            i++;
        }

        int start = i;
        int nameLimit = Math.min(i + MAX_TAG_NAME_LENGTH, len);
        while (i < nameLimit
                && !Character.isWhitespace(xml.charAt(i))
                && xml.charAt(i) != '>'
                && xml.charAt(i) != '/') {
            // A marker is one unit. Its replacement can contain a delimiter.
            i = next(xml, i);
        }
        appendRedactedContent(doc, xml.substring(start, i), attrKey, renderer, totalInserted);

        int attrCount = 0;
        while (i < len) {
            start = i;
            while (i < len && Character.isWhitespace(xml.charAt(i))) {
                i++;
            }
            if (i > start) {
                appendTextTracked(doc, xml.substring(start, i), attrPunct, totalInserted);
            }

            if (i >= len) {
                break;
            }
            if (xml.charAt(i) == '>') {
                appendTextTracked(doc, ">", attrPunct, totalInserted);
                i++;
                break;
            }
            if (i + 1 < len && xml.charAt(i) == '/' && xml.charAt(i + 1) == '>') {
                appendTextTracked(doc, "/>", attrPunct, totalInserted);
                i += 2;
                break;
            }

            attrCount++;
            if (attrCount > MAX_XML_ATTRS) {
                int end = xml.indexOf('>', i);
                end = (end == -1) ? len : end + 1;
                appendRedactedContent(
                        doc, xml.substring(i, end), attrPunct, renderer, totalInserted);
                i = end;
                break;
            }

            start = i;
            while (i < len
                    && xml.charAt(i) != '='
                    && xml.charAt(i) != '>'
                    && !Character.isWhitespace(xml.charAt(i))) {
                // An unquoted value is read here too, so it can hold a marker.
                i = next(xml, i);
            }
            if (i > start) {
                appendRedactedContent(
                        doc, xml.substring(start, i), attrNumber, renderer, totalInserted);
            }

            start = i;
            while (i < len && Character.isWhitespace(xml.charAt(i))) {
                i++;
            }
            if (i > start) {
                appendTextTracked(doc, xml.substring(start, i), attrPunct, totalInserted);
            }

            if (i < len && xml.charAt(i) == '=') {
                appendTextTracked(doc, "=", attrPunct, totalInserted);
                i++;
            }

            start = i;
            while (i < len && Character.isWhitespace(xml.charAt(i))) {
                i++;
            }
            if (i > start) {
                appendTextTracked(doc, xml.substring(start, i), attrPunct, totalInserted);
            }

            if (i < len && (xml.charAt(i) == '"' || xml.charAt(i) == '\'')) {
                char quote = xml.charAt(i);
                appendTextTracked(doc, String.valueOf(quote), attrPunct, totalInserted);
                start = ++i;
                while (i < len && xml.charAt(i) != quote) {
                    i = next(xml, i);
                }
                String value = xml.substring(start, i);
                if (value.length() > MAX_ATTR_VALUE_LENGTH) {
                    value = cut(value, MAX_ATTR_VALUE_LENGTH) + "...";
                }
                appendRedactedContent(doc, value, attrString, renderer, totalInserted);
                if (i < len) {
                    appendTextTracked(doc, String.valueOf(quote), attrPunct, totalInserted);
                    i++;
                }
            }
        }
        return i;
    }

    /** Returns the position after the character, or after the marker that starts there. */
    private static int next(String text, int pos) {
        if (text.startsWith(REDACT_START, pos)) {
            int end = text.indexOf(REDACT_END, pos);
            if (end >= 0) {
                return end + REDACT_END.length();
            }
        }
        return pos + 1;
    }

    /** Returns the first part of the text. The cut does not divide a marker. */
    private static String cut(String text, int limit) {
        int start = text.lastIndexOf(REDACT_START, limit - 1);
        boolean inMarker = start >= 0 && next(text, start) > limit;
        return text.substring(0, inMarker ? start : limit);
    }

    private static void appendRedactedContent(
            StyledDocument doc,
            String text,
            SimpleAttributeSet defaultAttr,
            HttpMessageRenderer renderer,
            int[] totalInserted) {
        scanSentinels(
                text,
                content -> appendTextTracked(doc, content, defaultAttr, totalInserted),
                marker -> appendMarkerTracked(doc, marker, renderer, totalInserted));
    }

    /** Appends the replacement of one marker. The marker text is the index and the replacement. */
    private static void appendMarker(
            StyledDocument doc, String marker, HttpMessageRenderer renderer) {
        int mark = marker.indexOf(INDEX_MARK);
        renderer.appendReplacement(doc, marker.substring(mark + 1), hiddenFor(marker, renderer));
    }

    /** Same as appendMarker, but it counts the characters against the display limit. */
    private static void appendMarkerTracked(
            StyledDocument doc, String marker, HttpMessageRenderer renderer, int[] total) {
        int mark = marker.indexOf(INDEX_MARK);
        appendTextTracked(
                doc,
                marker.substring(mark + 1),
                renderer.hiddenAttr(hiddenFor(marker, renderer)),
                total);
    }

    private static String hiddenFor(String marker, HttpMessageRenderer renderer) {
        int mark = marker.indexOf(INDEX_MARK);
        if (mark <= 0) {
            return null;
        }
        try {
            return renderer.hiddenBodyText(Integer.parseInt(marker.substring(0, mark)));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Renders HTML content using the XML highlighter, falling back to plain text on parse errors.
     *
     * @param doc      the target document
     * @param html     the HTML string to render
     * @param renderer the renderer supplying colour attributes
     */
    static void renderHtml(StyledDocument doc, String html, HttpMessageRenderer renderer) {
        boolean truncated = html.length() > MAX_HTML_INPUT;
        if (truncated) {
            html = cut(html, MAX_HTML_INPUT);
        }
        try {
            highlightXml(doc, html, renderer);
        } catch (Exception e) {
            // HTML is not guaranteed to be valid XML; fall back to plain text on error
            renderer.clearDocument(doc);
            renderPlain(doc, html, renderer);
        }
        if (truncated) {
            appendText(
                    doc,
                    String.format(TRUNCATION_NOTE, MAX_HTML_INPUT),
                    renderer.getAttrOffset());
        }
    }

    /**
     * Renders plain text with sentinel-aware redaction, truncating if the body exceeds
     * {@link #MAX_PLAIN_LENGTH} characters.
     *
     * @param doc      the target document
     * @param text     the plain text to render
     * @param renderer the renderer supplying colour attributes
     */
    static void renderPlain(StyledDocument doc, String text, HttpMessageRenderer renderer) {
        SimpleAttributeSet attrPunct = renderer.getAttrPunct();
        if (text.length() > MAX_PLAIN_LENGTH) {
            String truncated = cut(text, MAX_PLAIN_LENGTH);
            appendWithRedactSentinels(doc, truncated, attrPunct, renderer);
            appendText(
                    doc,
                    String.format(TRUNCATION_NOTE, MAX_PLAIN_LENGTH),
                    renderer.getAttrOffset());
        } else {
            appendWithRedactSentinels(doc, text, attrPunct, renderer);
        }
    }

    private static void appendWithRedactSentinels(
            StyledDocument doc,
            String text,
            SimpleAttributeSet defaultAttr,
            HttpMessageRenderer renderer) {
        scanSentinels(
                text,
                content -> appendText(doc, content, defaultAttr),
                marker -> appendMarker(doc, marker, renderer));
    }

    /**
     * Scans {@code text} for embedded redaction markers. It sends each plain part to {@code plain}
     * and the content of each marker to {@code marker}, in order.
     */
    private static void scanSentinels(
            String text,
            java.util.function.Consumer<String> plain,
            java.util.function.Consumer<String> marker) {
        int pos = 0;
        while (pos < text.length()) {
            int startIdx = text.indexOf(REDACT_START, pos);
            if (startIdx < 0) {
                plain.accept(text.substring(pos));
                break;
            }
            if (startIdx > pos) {
                plain.accept(text.substring(pos, startIdx));
            }
            int endIdx = text.indexOf(REDACT_END, startIdx);
            if (endIdx < 0) {
                plain.accept(text.substring(startIdx));
                break;
            }
            marker.accept(text.substring(startIdx + REDACT_START.length(), endIdx));
            pos = endIdx + REDACT_END.length();
        }
    }

    /**
     * Converts raw bytes to a string using the given charset, falling back to UTF-8 on error.
     *
     * @param bytes the raw bytes
     * @param charset the charset name
     * @return the decoded string
     */
    static String bytesToString(byte[] bytes, String charset) {
        try {
            return new String(bytes, charset);
        } catch (Exception e) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    /**
     * Extracts the charset name from a Content-Type header value.
     *
     * @param contentType the Content-Type value; may be {@code null}
     * @return the charset name, defaulting to {@code "UTF-8"}
     */
    static String extractCharset(String contentType) {
        if (contentType == null) {
            return "UTF-8";
        }
        Matcher m = CONTENT_TYPE_CHARSET.matcher(contentType);
        if (m.find()) {
            return m.group(1);
        }
        return "UTF-8";
    }

    /**
     * Strips any pre-existing sentinel markers ({@code \001}) from the input to prevent
     * false-positive matches during redaction processing.
     *
     * @param input the text to sanitize
     * @return the text with sentinel control characters removed
     */
    private static String sanitizeSentinels(String input) {
        String out = input.indexOf('\001') >= 0 ? input.replace("\001", "") : input;
        return out.indexOf(INDEX_MARK) >= 0 ? out.replace(String.valueOf(INDEX_MARK), "") : out;
    }

    private static void appendText(StyledDocument doc, String text, SimpleAttributeSet attr) {
        if (text == null || text.isEmpty()) {
            return;
        }
        try {
            doc.insertString(doc.getLength(), text, attr);
        } catch (Exception ignored) {
        }
    }

    private static void appendTextTracked(
            StyledDocument doc, String text, SimpleAttributeSet attr, int[] total) {
        if (text == null || text.isEmpty()) {
            return;
        }
        if (total[0] + text.length() > MAX_XML_HIGHLIGHT_TOTAL) {
            text = text.substring(0, Math.max(0, MAX_XML_HIGHLIGHT_TOTAL - total[0]));
        }
        if (text.isEmpty()) {
            return;
        }
        total[0] += text.length();
        try {
            doc.insertString(doc.getLength(), text, attr);
        } catch (Exception ignored) {
        }
    }
}
