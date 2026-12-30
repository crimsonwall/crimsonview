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
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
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
}
