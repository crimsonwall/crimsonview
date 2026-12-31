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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.crimsonwall.crimsonview.redact.RedactConfig;
import com.crimsonwall.crimsonview.redact.RedactEntry;
import com.crimsonwall.crimsonview.redact.RedactStorage;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultStyledDocument;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.parosproxy.paros.network.HttpRequestHeader;

/** Regression tests for the review findings. */
class ReviewRegressionTest {

    @TempDir static Path tempDir;

    @BeforeAll
    static void setUp() {
        org.parosproxy.paros.Constant.setZapHome(tempDir.toString());
    }

    private static RedactConfig config(List<RedactEntry> entries) {
        RedactConfig config = new RedactConfig();
        config.setEnabled(true);
        config.setReplacementText("[redacted]");
        config.setEntries(entries);
        return config;
    }

    private static RedactConfig defaults() {
        return config(RedactStorage.createDefaults());
    }

    private static String text(StyledDocument doc) throws BadLocationException {
        return doc.getText(0, doc.getLength());
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void ruleThatCannotFinishWithholdsTheContent() {
        // This rule needs quadratic time on the repeated text, so it cannot finish.
        RedactConfig config =
                config(List.of(new RedactEntry("crimson-slow", "ey[a-z]{10,}\\.x", true)));
        String input = "CW-secret " + "ey".repeat(200_000);
        assertFalse(BodyBeautifier.redactBodyPlain(input, config).contains("CW-secret"));
    }

    @Test
    void defaultRulesRedactTheWholeSecret() {
        RedactConfig config = defaults();
        String[][] cases = {
            {"password=CW-P@ssw0rd!2026", "P@ssw0rd"},
            {"password=CWabc%40defghijkl&x=1", "defghijkl"},
            {"password=CWsecret1234!tail", "tail"},
            {"{\"password\":\"CWpass\\u0021more\"}", "more"},
            {"{\"client_secret\":\"CWclientvalue\"}", "CWclientvalue"},
            {"{\"id_token\":\"CWidvalue\"}", "CWidvalue"},
            {"{\"accessToken\":\"CWaccessvalue\"}", "CWaccessvalue"},
            {"{\"authorization\":\"Bearer CWjsonauth\"}", "CWjsonauth"},
            {"passwd=CWpasswdval", "CWpasswdval"},
            {"pwd=CWpwdvalue", "CWpwdvalue"},
            {"sessionid=CWsessionval", "CWsessionval"},
            {"/cb?code=CWcodevalue&client_secret=CWqsecret", "CWcodevalue"},
            {"<password>CWxmlvalue</password>", "CWxmlvalue"},
            {
                "Content-Disposition: form-data; name=\"password\"\r\n\r\nCWpartvalue\r\n",
                "CWpartvalue"
            },
            {"Authorization: Token CWtokenvalue", "CWtokenvalue"},
            {"Authorization: CWrawkeyvalue", "CWrawkeyvalue"},
            {"Api-Key: CWapikeyvalue", "CWapikeyvalue"},
            {"Location: https://cwuser:CWurlpass@crimsonwall.com/", "CWurlpass"},
            {"Authorization: AWS4-HMAC-SHA256 Credential=CW, Signature=abcdef0123", "abcdef0123"},
        };
        for (String[] c : cases) {
            String out = BodyBeautifier.redactBodyPlain(c[0], config);
            assertFalse(out.contains(c[1]), c[0] + " -> " + out);
        }
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void largeBodyIsRedactedAndNotWithheld() {
        String body =
                "{\"password\":\"CWsupersecretvalue\",\"list\":["
                        + "\"crimson item\",".repeat(150_000)
                        + "1]}";
        String out = BodyBeautifier.redactBodyPlain(body, defaults());
        assertFalse(out.equals(RedactionRange.withheldNote()));
        assertFalse(out.contains("CWsupersecretvalue"));
        String export = BodyBeautifier.redactForExport(body, defaults(), 100_000);
        assertTrue(export.length() <= 100_000);
        assertFalse(export.contains("CWsupersecretvalue"));
    }

    @Test
    void oldDefaultRulesAreUpgraded() {
        RedactConfig first = new RedactConfig();
        first.setEntries(
                List.of(
                        new RedactEntry(
                                "Authorization Header",
                                "(?i)(Authorization\\s*:\\s*)(Basic|Bearer|Digest|Negotiate|NTLM)\\s+\\S+",
                                true),
                        new RedactEntry("crimson-own", "CW-[0-9]+", true)));
        first.saveEntries();
        RedactConfig loaded = new RedactConfig();
        loaded.load();
        String out = BodyBeautifier.redactBodyPlain("Authorization: Token CWvalue", config(loaded.getEntries()));
        assertFalse(out.contains("CWvalue"), out);
        assertTrue(loaded.getEntries().stream().anyMatch(e -> e.getName().equals("crimson-own")));
    }

    @Test
    void captionUsesTheRedactedRequestLine() throws Exception {
        HttpMessageRenderer renderer = new HttpMessageRenderer();
        renderer.setRedactConfig(defaults());
        renderer.initAttributes();
        StyledDocument doc = new DefaultStyledDocument();
        renderer.renderRequest(
                doc,
                new HttpRequestHeader(
                        "GET https://crimsonwall.com/cb?access_token=CW-abcdefgh123456 HTTP/1.1\r\n"
                                + "Host: crimsonwall.com\r\n\r\n"),
                null);
        String caption = CrimsonViewPanel.buildCaption(doc, true, Instant.EPOCH);
        assertTrue(caption.startsWith("GET https://crimsonwall.com/cb"), caption);
        assertFalse(caption.contains("CW-abcdefgh123456"), caption);
    }

    @Test
    void currentViewCaptureHonoursScreenshotRedaction() {
        RedactConfig config = new RedactConfig();
        config.setEnabled(false);
        config.setRedactScreenshots(true);
        assertTrue(CrimsonViewPanel.captureConfig(config).isEnabled());
        assertTrue(new RedactConfig().isRedactScreenshots());
    }

    @Test
    @Timeout(
            value = 10,
            unit = TimeUnit.SECONDS,
            threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void loneMarkerByteDoesNotStopTheRenderer() {
        HttpMessageRenderer renderer = new HttpMessageRenderer();
        renderer.setRedactConfig(new RedactConfig());
        renderer.initAttributes();
        StyledDocument doc = new DefaultStyledDocument();
        BodyBeautifier.renderXml(doc, "<p>\u0001", renderer);
        BodyBeautifier.renderBody(doc, "text/html", "<p>\u0001".getBytes(), renderer);
        assertTrue(doc.getLength() > 0);
    }

    @Test
    void runWithNoBackgroundIsNotHighlighted() {
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        assertFalse(CrimsonViewPanel.hasHighlight(attrs, java.awt.Color.DARK_GRAY));
        StyleConstants.setBackground(attrs, java.awt.Color.YELLOW);
        assertTrue(CrimsonViewPanel.hasHighlight(attrs, java.awt.Color.DARK_GRAY));
    }

    @Test
    void manualRedactionCoversEveryCopy() throws Exception {
        StyledDocument doc = new DefaultStyledDocument();
        doc.insertString(0, "a=CW-acct-7788 b=CW-acct-7788", null);
        ManualRedactStore.applyToDocument(
                doc,
                new ArrayList<>(
                        List.of(new ManualRedactStore.ManualRedaction(19, 12, "CW-acct-7788"))),
                new SimpleAttributeSet(),
                "[redacted]");
        assertEquals("a=[redacted] b=[redacted]", text(doc));
    }

    @Test
    void missingManualAnchorWithholdsTheContent() throws Exception {
        StyledDocument doc = new DefaultStyledDocument();
        doc.insertString(0, "value CW-tail-of-secret here", null);
        ManualRedactStore.applyToDocument(
                doc,
                List.of(new ManualRedactStore.ManualRedaction(2, 6, "[redacted]gone")),
                new SimpleAttributeSet(),
                "[redacted]");
        assertEquals(RedactionRange.withheldNote(), text(doc));
    }

    // Renders a response body, then applies one manual redaction for each anchor.
    private static String manual(
            String contentType, String body, boolean rulesOn, RedactConfig rules, String... anchors)
            throws Exception {
        StyledDocument target = render(contentType, body, rulesOn ? rules : new RedactConfig());
        List<ManualRedactStore.ManualRedaction> list = new ArrayList<>();
        for (String anchor : anchors) {
            list.add(new ManualRedactStore.ManualRedaction(0, anchor.length(), anchor));
        }
        ManualRedactStore.applyToDocument(
                target,
                list,
                new SimpleAttributeSet(),
                "[redacted]",
                render(contentType, body, rules));
        return text(target);
    }

    private static StyledDocument render(String contentType, String body, RedactConfig config) {
        HttpMessageRenderer renderer = new HttpMessageRenderer();
        renderer.setRedactConfig(config);
        renderer.initAttributes();
        StyledDocument doc = new DefaultStyledDocument();
        BodyBeautifier.renderBody(doc, contentType, body.getBytes(), renderer);
        return doc;
    }

    private static RedactConfig jwtRule() {
        return config(
                List.of(
                        new RedactEntry(
                                "crimson-jwt",
                                "ey[A-Za-z]{4,}\\.[A-Za-z]{4,}\\.[A-Za-z]+",
                                true)));
    }

    @Test
    void selectionWithAReplacementHidesTheWholeSecret() throws Exception {
        String body = "tok eyCWhead.CWpayload.CWsig. end";
        for (String type : new String[] {"text/plain", "text/html", "application/xml"}) {
            String wrapped = type.endsWith("xml") ? "<a>" + body + "</a>" : body;
            for (boolean rulesOn : new boolean[] {false, true}) {
                String out = manual(type, wrapped, rulesOn, jwtRule(), "tok [redacted].");
                assertFalse(out.contains("CWpayload"), out);
                assertFalse(out.contains("CWsig"), out);
                assertTrue(out.contains("end"), out);
            }
        }
        String json =
                manual(
                        "application/json",
                        "{\"a\":\"tok eyCWhead.CWpayload.CWsig.\",\"b\":1}",
                        false,
                        jwtRule(),
                        "\"tok [redacted].\"");
        assertFalse(json.contains("CWsig"), json);
        assertTrue(json.contains("\"b\""), json);
    }

    @Test
    void manualRedactionAlsoCoversACopyThatARuleChanged() throws Exception {
        RedactConfig rules =
                config(List.of(new RedactEntry("crimson-kv", "(password=)\\S+", true)));
        String body = "password=CW-abc def\nnote CW-abc def";
        String out = manual("text/plain", body, true, rules, "CW-abc def");
        assertFalse(out.contains("def"), out);
        assertFalse(out.contains("CW-abc"), out);
    }

    @Test
    void selectionThatStartsOnAReplacementKeepsTheOtherText() throws Exception {
        String out =
                manual("text/plain", "x CW-one b y", false, defaults(), "CW-one", "[redacted] b");
        assertEquals("x [redacted] y", out);
    }

    @Test
    void unknownAnchorWithAReplacementWithholds() throws Exception {
        String out = manual("text/plain", "CW-a CW-b", false, defaults(), "gone [redacted].");
        assertEquals(RedactionRange.withheldNote(), out);
    }

    @Test
    void escapedAndEncodedSecretsAreRedacted() {
        RedactConfig config = defaults();
        String[][] cases = {
            {"{\"data\":\"{\\\"password\\\":\\\"CWnested1\\\"}\"}", "CWnested1"},
            {
                "{\"data\":\"{\\\"password\\\": \\\"CWa\\\\\\\"CWtail\\\"}\"}",
                "CWtail"
            },
            {"next=%2Fx%3Fpassword%3DCWenc12345", "CWenc12345"},
            {"user_pass=CWuserpass1", "CWuserpass1"},
            {"{\"pass\": \"CWpassvalue\"}", "CWpassvalue"},
            {"{\"passwords\":[\"CWarrayvalue\"]}", "CWarrayvalue"},
            {"{\"passwords\": [\n \"CWa]x\", \"CWsecond\"\n]}", "CWsecond"},
            {"password=CW secret words&x=1", "words"},
        };
        for (String[] c : cases) {
            String out = BodyBeautifier.redactBodyPlain(c[0], config);
            assertFalse(out.contains(c[1]), c[0] + " -> " + out);
        }
        assertTrue(RedactStorage.createDefaults().stream()
                .allMatch(e -> e.getValidationError() == null));
    }

    @Test
    void rulesOfTheLastReleaseAreUpgraded() {
        List<RedactEntry> stored = new ArrayList<>();
        stored.add(
                new RedactEntry(
                        "Generic Secret Assignment",
                        "(?i)((?<![\\w.-])[\\w.-]{0,64}?(?:password|passwd|pwd|secret|token|session|api[_-]?key|access[_-]?key|private[_-]?key|client[_-]?key|auth[_-]?key|credential|(?<![a-z])auth(?![a-z]))[\\w.-]{0,64}+[\"']?[ \\t]*[=:][ \\t]*)(?![\\s\"'{\\[])[^\\s\"'&;<]{3,}[^\\s\"'&;<,}\\]]",
                        true));
        RedactConfig old = new RedactConfig();
        old.setEntries(stored);
        old.saveEntries();
        RedactConfig loaded = new RedactConfig();
        loaded.load();
        String out =
                BodyBeautifier.redactBodyPlain("user_pass=CWuserpass1", config(loaded.getEntries()));
        assertFalse(out.contains("CWuserpass1"), out);
    }
}
