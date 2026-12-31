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
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import org.parosproxy.paros.network.HttpBody;
import org.parosproxy.paros.network.HttpHeader;
import org.parosproxy.paros.network.HttpHeaderField;
import org.parosproxy.paros.network.HttpRequestHeader;
import org.parosproxy.paros.network.HttpResponseHeader;

/**
 * Renders HTTP request and response messages into a {@link StyledDocument} with syntax
 * highlighting using a One Dark colour scheme.
 *
 * <p>When redaction is enabled, header values and URI text that match active {@link RedactEntry}
 * patterns are replaced inline with the configured replacement string, shown in the redacted colour.
 * Body text is pre-processed by {@link BodyBeautifier}, which embeds sentinel markers for
 * redacted spans.
 *
 * <p>Subclasses may override {@link #initAttributes()} to supply an alternative colour palette
 * (e.g. a light-mode variant for screenshots).
 */
public class HttpMessageRenderer {

    // One Dark palette
    private static final Color COLOR_KEY = new Color(224, 108, 117);
    private static final Color COLOR_STRING = new Color(152, 195, 127);
    private static final Color COLOR_NUMBER = new Color(209, 154, 102);
    private static final Color COLOR_BOOL_NULL = new Color(198, 120, 221);
    private static final Color COLOR_PUNCT = new Color(171, 178, 191);
    private static final Color COLOR_OFFSET = new Color(92, 99, 112);
    private static final Color COLOR_REDACTED = new Color(86, 156, 214);

    private static final int MAX_HEADERS = 200;
    private static final int MAX_HEADER_VALUE_LENGTH = 10000;
    private static final int MAX_URI_LENGTH = 10000;

    /** Orange accent — HTTP method line, JSON numbers, XML attribute names. */
    protected final SimpleAttributeSet attrAccent = new SimpleAttributeSet();
    /** Red keyword — HTTP header names, JSON keys, XML tag names. */
    protected final SimpleAttributeSet attrKeyword = new SimpleAttributeSet();
    /** Green literal — HTTP header values, JSON strings, XML attribute values. */
    protected final SimpleAttributeSet attrLiteral = new SimpleAttributeSet();
    protected final SimpleAttributeSet attrPunct = new SimpleAttributeSet();
    protected final SimpleAttributeSet attrStatus2xx = new SimpleAttributeSet();
    protected final SimpleAttributeSet attrStatus3xx = new SimpleAttributeSet();
    protected final SimpleAttributeSet attrStatus4xx = new SimpleAttributeSet();
    protected final SimpleAttributeSet attrStatus5xx = new SimpleAttributeSet();
    protected final SimpleAttributeSet attrRedacted = new SimpleAttributeSet();
    protected final SimpleAttributeSet attrBoolNull = new SimpleAttributeSet();
    protected final SimpleAttributeSet attrOffset = new SimpleAttributeSet();
    /** Bold HTTP method (GET, POST, etc.) */
    protected final SimpleAttributeSet attrBoldMethod = new SimpleAttributeSet();
    /** Navy blue URL */
    protected final SimpleAttributeSet attrUrlNavy = new SimpleAttributeSet();

    private RedactConfig redactConfig;

    /** Attribute key: the text that a replacement run hides. */
    static final Object HIDDEN_TEXT = new Object();

    /** Attribute key: the identity of one replacement run. It stops Swing from joining two runs. */
    static final Object HIDDEN_ID = new Object();

    /** Hidden texts of the current body. The body markers refer to them by index. */
    private final List<String> hiddenBodyTexts = new ArrayList<>();

    /**
     * Constructs a renderer. Callers must invoke {@link #initAttributes()} after construction to
     * populate colour attributes (this keeps the constructor safe from virtual-dispatch
     * this-escape on overridable methods).
     */
    public HttpMessageRenderer() {}

    /**
     * @param config the redaction configuration to use; {@code null} disables redaction
     */
    public void setRedactConfig(RedactConfig config) {
        this.redactConfig = config;
    }

    /** @return the current redaction configuration, or {@code null} */
    public RedactConfig getRedactConfig() {
        return redactConfig;
    }

    /** Initialises all styled-document attribute sets with their default colours. */
    protected void initAttributes() {
        initAttr(attrAccent, COLOR_NUMBER);
        initAttr(attrKeyword, COLOR_KEY);
        initAttr(attrLiteral, COLOR_STRING);
        initAttr(attrPunct, COLOR_PUNCT);
        initAttr(attrStatus2xx, COLOR_STRING);
        initAttr(attrStatus3xx, COLOR_NUMBER);
        initAttr(attrStatus4xx, COLOR_KEY);
        initAttr(attrStatus5xx, new Color(232, 92, 92));
        initAttr(attrBoolNull, COLOR_BOOL_NULL);
        initAttr(attrOffset, COLOR_OFFSET);
        initAttr(attrRedacted, COLOR_REDACTED);
        initAttrBold(attrBoldMethod, COLOR_NUMBER);
        initAttr(attrUrlNavy, COLOR_STRING);
    }

    /**
     * Configures a single attribute set with monospaced font and the given foreground colour.
     *
     * @param attr the attribute set to configure
     * @param fg the foreground colour
     */
    protected void initAttr(SimpleAttributeSet attr, Color fg) {
        int size = (redactConfig != null) ? redactConfig.getFontSize() : 12;
        StyleConstants.setFontFamily(attr, "Monospaced");
        StyleConstants.setFontSize(attr, size);
        StyleConstants.setForeground(attr, fg);
    }

    /**
     * Configures a single attribute set with monospaced font, bold style, and the given foreground colour.
     *
     * @param attr the attribute set to configure
     * @param fg the foreground colour
     */
    protected void initAttrBold(SimpleAttributeSet attr, Color fg) {
        int size = (redactConfig != null) ? redactConfig.getFontSize() : 12;
        StyleConstants.setFontFamily(attr, "Monospaced");
        StyleConstants.setFontSize(attr, size);
        StyleConstants.setForeground(attr, fg);
        StyleConstants.setBold(attr, true);
    }

    /**
     * Renders an HTTP request into the given document.
     *
     * @param doc the target styled document (will be cleared first)
     * @param header the request header; if {@code null} the document is left empty
     * @param body the request body; may be {@code null} or empty
     */
    public void renderRequest(StyledDocument doc, HttpRequestHeader header, HttpBody body) {
        clearDocument(doc);
        if (header == null) {
            return;
        }
        try {
            String method = header.getMethod();
            String uri;
            try {
                uri = header.getURI().toString();
            } catch (Exception e) {
                uri = "/";
            }
            String version = header.getVersion();

            appendText(doc, (method != null) ? method : "GET", attrBoldMethod);
            appendText(doc, " ", attrPunct);

            if (uri != null) {
                appendRedactedText(
                        doc,
                        (uri.length() > MAX_URI_LENGTH) ? (uri.substring(0, MAX_URI_LENGTH) + "...") : uri,
                        attrUrlNavy);
            } else {
                appendText(doc, "/", attrPunct);
            }

            appendText(doc, " ", attrPunct);
            appendText(doc, (version != null) ? version : "HTTP/1.1", attrPunct);
            appendText(doc, "\n", attrPunct);

            renderHeaders(doc, (HttpHeader) header);
            appendText(doc, "\n", attrPunct);

            String contentType = header.getHeader("Content-Type");
            if (body != null && body.length() > 0) {
                BodyBeautifier.renderBody(doc, contentType, body.getBytes(), this);
            }
        } catch (Exception e) {
            appendText(doc, "[Error rendering request: " + e.getMessage() + "]", attrPunct);
        }
    }

    /**
     * Renders an HTTP response into the given document.
     *
     * @param doc the target styled document (will be cleared first)
     * @param header the response header; if {@code null} the document is left empty
     * @param body the response body; may be {@code null} or empty
     */
    public void renderResponse(StyledDocument doc, HttpResponseHeader header, HttpBody body) {
        clearDocument(doc);
        if (header == null) {
            return;
        }
        try {
            String version = header.getVersion();
            int statusCode = header.getStatusCode();
            String reason = header.getReasonPhrase();

            SimpleAttributeSet statusAttr = getStatusAttr(statusCode);

            appendText(doc, (version != null) ? version : "HTTP/1.1", attrPunct);
            appendText(doc, " ", attrPunct);
            appendText(doc, String.valueOf(statusCode), statusAttr);
            appendText(doc, " ", attrPunct);
            if (reason != null && reason.length() > MAX_URI_LENGTH) {
                appendText(doc, reason.substring(0, MAX_URI_LENGTH) + "...", attrPunct);
            } else {
                appendRedactedText(doc, (reason != null) ? reason : "", attrPunct);
            }
            appendText(doc, "\n", attrPunct);

            renderHeaders(doc, (HttpHeader) header);
            appendText(doc, "\n", attrPunct);

            String contentType = header.getHeader("Content-Type");
            if (body != null && body.length() > 0) {
                BodyBeautifier.renderBody(doc, contentType, body.getBytes(), this);
            }
        } catch (Exception e) {
            appendText(doc, "[Error rendering response: " + e.getMessage() + "]", attrPunct);
        }
    }

    private void renderHeaders(StyledDocument doc, HttpHeader header) {
        List<HttpHeaderField> headers = header.getHeaders();
        if (headers == null) {
            return;
        }
        int count = 0;
        for (HttpHeaderField field : headers) {
            count++;
            if (count > MAX_HEADERS) {
                appendText(
                        doc,
                        "... [" + (headers.size() - MAX_HEADERS) + " more headers omitted]\n",
                        attrPunct);
                break;
            }
            String value = field.getValue();
            if (value != null && value.length() > MAX_HEADER_VALUE_LENGTH) {
                value = value.substring(0, MAX_HEADER_VALUE_LENGTH) + "...";
            }
            appendRedactedHeaderLine(doc, field.getName(), value, attrKeyword, attrLiteral);
            appendText(doc, "\n", attrPunct);
        }
    }

    /**
     * Appends a single header line, redacting the value if the full {@code name: value} line
     * matches any active rule.
     */
    private void appendRedactedHeaderLine(
            StyledDocument doc,
            String name,
            String value,
            SimpleAttributeSet nameAttr,
            SimpleAttributeSet valueAttr) {
        String safeName = (name != null) ? name : "";
        String safeValue = (value != null) ? value : "";
        boolean truncated = false;
        if (safeValue.length() > MAX_HEADER_VALUE_LENGTH) {
            safeValue = safeValue.substring(0, MAX_HEADER_VALUE_LENGTH);
            truncated = true;
        }
        String fullLine = safeName + ": " + safeValue;
        if (!isRedactEnabled() || safeValue.isEmpty()) {
            appendText(doc, safeName, nameAttr);
            appendText(doc, ": ", attrPunct);
            appendText(doc, safeValue, valueAttr);
            if (truncated) {
                appendText(doc, "...", attrPunct);
            }
            return;
        }
        List<RedactionRange> merged =
                RedactionRange.collectAndMerge(
                        fullLine,
                        redactConfig.getActiveEntries(),
                        redactConfig,
                        MAX_TOTAL_MATCHES);
        int nameLen = safeName.length();
        int pos = 0;
        for (RedactionRange range : merged) {
            appendStyledLineSegment(
                    doc, fullLine, pos, range.start(), nameLen, nameAttr, valueAttr);
            appendReplacement(
                    doc, range.replacement(), fullLine.substring(range.start(), range.end()));
            pos = range.end();
        }
        appendStyledLineSegment(doc, fullLine, pos, fullLine.length(), nameLen, nameAttr, valueAttr);
        if (truncated) {
            appendText(doc, "...", attrPunct);
        }
    }

    private void appendStyledLineSegment(
            StyledDocument doc,
            String line,
            int from,
            int to,
            int nameLen,
            SimpleAttributeSet nameAttr,
            SimpleAttributeSet valueAttr) {
        if (from >= to) {
            return;
        }
        int nameEnd = Math.min(to, nameLen);
        if (from < nameEnd) {
            appendText(doc, line.substring(from, nameEnd), nameAttr);
        }
        int sepStart = Math.max(from, nameLen);
        int sepEnd = Math.min(to, nameLen + 2);
        if (sepStart < sepEnd) {
            appendText(doc, line.substring(sepStart, sepEnd), attrPunct);
        }
        int valueStart = Math.max(from, nameLen + 2);
        if (valueStart < to) {
            appendText(doc, line.substring(valueStart, to), valueAttr);
        }
    }

    private static final int MAX_TOTAL_MATCHES = 100_000;

    /**
     * Appends text to the document, replacing spans that match active redaction rules with the
     * per-entry or global replacement text in the redacted colour. Non-matching portions use
     * {@code defaultAttr}. Redaction covers the entire supplied text.
     *
     * @param doc the target document
     * @param text the text to append
     * @param defaultAttr attribute set to use for non-redacted spans
     */
    public void appendRedactedText(
            StyledDocument doc, String text, SimpleAttributeSet defaultAttr) {
        if (!isRedactEnabled() || text == null || text.isEmpty()) {
            appendText(doc, text, defaultAttr);
            return;
        }
        List<RedactEntry> activeEntries = redactConfig.getActiveEntries();
        if (activeEntries.isEmpty()) {
            appendText(doc, text, defaultAttr);
            return;
        }

        List<RedactionRange> merged =
                RedactionRange.collectAndMerge(text, activeEntries, redactConfig, MAX_TOTAL_MATCHES);

        if (merged.isEmpty()) {
            appendText(doc, text, defaultAttr);
            return;
        }

        int pos = 0;
        for (RedactionRange range : merged) {
            if (range.start() > pos) {
                appendText(doc, text.substring(pos, range.start()), defaultAttr);
            }
            appendReplacement(
                    doc, range.replacement(), text.substring(range.start(), range.end()));
            pos = range.end();
        }
        if (pos < text.length()) {
            appendText(doc, text.substring(pos), defaultAttr);
        }
    }

    /**
     * Returns {@code true} if redaction is enabled and a config is set.
     *
     * @return whether redaction is active
     */
    public boolean isRedactEnabled() {
        return (redactConfig != null && redactConfig.isEnabled());
    }

    private SimpleAttributeSet getStatusAttr(int statusCode) {
        if (statusCode >= 200 && statusCode < 300) {
            return attrStatus2xx;
        }
        if (statusCode >= 300 && statusCode < 400) {
            return attrStatus3xx;
        }
        if (statusCode >= 400 && statusCode < 500) {
            return attrStatus4xx;
        }
        if (statusCode >= 500) {
            return attrStatus5xx;
        }
        return attrPunct;
    }

    /** Stores a hidden body text and returns its index. */
    int addHiddenBodyText(String text) {
        hiddenBodyTexts.add(text);
        return hiddenBodyTexts.size() - 1;
    }

    /** Removes the hidden body texts. The renderer must not keep secrets after a render. */
    void clearHiddenBodyTexts() {
        hiddenBodyTexts.clear();
    }

    /** Returns the number of hidden body texts that the renderer holds. */
    int hiddenBodyTextCount() {
        return hiddenBodyTexts.size();
    }

    /** Returns the hidden body text at the index, or null. */
    String hiddenBodyText(int index) {
        return (index >= 0 && index < hiddenBodyTexts.size()) ? hiddenBodyTexts.get(index) : null;
    }

    /** Appends a replacement. The run records the text that it hides. */
    void appendReplacement(StyledDocument doc, String replacement, String hidden) {
        appendText(doc, replacement, hiddenAttr(hidden));
    }

    /** Returns the redacted style with the hidden text attached. */
    SimpleAttributeSet hiddenAttr(String hidden) {
        SimpleAttributeSet attr = new SimpleAttributeSet(attrRedacted);
        if (hidden != null) {
            attr.addAttribute(HIDDEN_TEXT, hidden);
            attr.addAttribute(HIDDEN_ID, new Object());
        }
        return attr;
    }

    /** Removes all content from the given document. */
    public void clearDocument(StyledDocument doc) {
        try {
            doc.remove(0, doc.getLength());
        } catch (Exception ignored) {
        }
    }

    /**
     * Appends text to the document with the given attribute set.
     *
     * @param doc the target document
     * @param text the text to append; {@code null} or empty strings are silently ignored
     * @param attr the text style to apply
     */
    public void appendText(StyledDocument doc, String text, SimpleAttributeSet attr) {
        if (text == null || text.isEmpty()) {
            return;
        }
        try {
            doc.insertString(doc.getLength(), text, attr);
        } catch (Exception ignored) {
        }
    }

    // Attribute accessors used by BodyBeautifier

    /** @return the punctuation colour attribute */
    public SimpleAttributeSet getAttrPunct() {
        return attrPunct;
    }

    /** Returns the keyword colour (JSON keys, XML tag names). */
    public SimpleAttributeSet getAttrKey() {
        return attrKeyword;
    }

    /** Returns the literal colour (JSON strings, XML attribute values). */
    public SimpleAttributeSet getAttrString() {
        return attrLiteral;
    }

    /** Returns the accent colour (JSON numbers, XML attribute names). */
    public SimpleAttributeSet getAttrNumber() {
        return attrAccent;
    }

    /** @return the boolean/null keyword colour attribute */
    public SimpleAttributeSet getAttrBoolNull() {
        return attrBoolNull;
    }

    /** @return the offset/comment colour attribute */
    public SimpleAttributeSet getAttrOffset() {
        return attrOffset;
    }

    /** @return the redacted-text colour attribute */
    public SimpleAttributeSet getAttrRedacted() {
        return attrRedacted;
    }
}
