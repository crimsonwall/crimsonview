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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.crimsonwall.crimsonview.redact.RedactConfig;
import com.crimsonwall.crimsonview.redact.RedactEntry;
import com.crimsonwall.crimsonview.redact.RedactStorage;
import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javax.swing.text.DefaultStyledDocument;
import javax.swing.text.StyledDocument;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;

class CrimsonViewCoreTest {

    @TempDir static Path tempDir;

    @BeforeAll
    static void setUp() {
        org.parosproxy.paros.Constant.setZapHome(tempDir.toString());
    }

    private static RedactConfig configWith(String name, String pattern) {
        RedactConfig config = new RedactConfig();
        config.setEnabled(true);
        config.setReplacementText("[redacted]");
        List<RedactEntry> entries = new ArrayList<>();
        entries.add(new RedactEntry(name, pattern, true));
        config.setEntries(entries);
        return config;
    }

    private static HttpMessageRenderer renderer(RedactConfig config) {
        HttpMessageRenderer renderer = new HttpMessageRenderer();
        renderer.setRedactConfig(config);
        renderer.initAttributes();
        return renderer;
    }

    @Test
    void redactionCoversBodyBeyond100k() {
        RedactConfig config =
                configWith("Tail Secret", "TOPSECRET-[0-9]+");
        HttpMessageRenderer r = renderer(config);
        StringBuilder body = new StringBuilder();
        body.append("a".repeat(150_000));
        body.append(" TOPSECRET-12345");
        String redacted = BodyBeautifier.redactBody(body.toString(), r);
        assertFalse(redacted.contains("TOPSECRET-12345"));
        assertTrue(redacted.contains("[redacted]"));

        String plain = BodyBeautifier.redactBodyPlain(body.toString(), config);
        assertFalse(plain.contains("TOPSECRET-12345"));
        assertTrue(plain.contains("[redacted]"));
    }

    @Test
    void preservesCaptureGroupPrefixes() {
        RedactConfig config = new RedactConfig();
        config.setEnabled(true);
        config.setReplacementText("[redacted]");
        config.setEntries(RedactStorage.createDefaults());

        assertEquals(
                "Authorization: Bearer [redacted]",
                BodyBeautifier.redactBodyPlain("Authorization: Bearer abc.def.ghi", config));
        assertEquals(
                "\"password\": \"[redacted]\"",
                BodyBeautifier.redactBodyPlain("\"password\": \"supersecretvalue\"", config));
        assertEquals(
                "Cookie: [redacted]",
                BodyBeautifier.redactBodyPlain("Cookie: session=abcdef12345", config));
    }

    @Test
    void jsonRedactionHidesSentinelsInsideStrings() {
        RedactConfig config = configWith("JWT", "ey[A-Za-z0-9_-]{10,}\\.ey[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]*");
        HttpMessageRenderer r = renderer(config);
        String json = "{\"token\":\"eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.abcdefghij\",\"empty\":{},\"list\":[]}";
        StyledDocument doc = new DefaultStyledDocument();
        BodyBeautifier.renderJson(doc, BodyBeautifier.redactBody(json, r), r);
        String text;
        try {
            text = doc.getText(0, doc.getLength());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        assertFalse(text.contains("\u0001"));
        assertFalse(text.contains("eyJhbGciOiJIUzI1NiJ9"));
        assertTrue(text.contains("[redacted]"));
        assertTrue(text.contains("\"empty\": {}"));
        assertTrue(text.contains("\"list\": []"));
    }

    @Test
    void xmlRedactionDoesNotLeaveSentinelArtifacts() {
        RedactConfig config = configWith("Secret Value", "supersecretvalue");
        HttpMessageRenderer r = renderer(config);
        String xml = "<root><password>supersecretvalue</password></root>";
        StyledDocument doc = new DefaultStyledDocument();
        BodyBeautifier.renderXml(doc, xml, r);
        String text;
        try {
            text = doc.getText(0, doc.getLength());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        assertFalse(text.contains("\u0001"));
        assertFalse(text.contains("supersecretvalue"));
        assertFalse(text.contains("R[[redacted]"));
        assertTrue(text.contains("[redacted]"));
    }

    @Test
    void regexTimeoutStopsCatastrophicPattern() {
        RedactEntry entry = new RedactEntry("evil", "(a+)+$", true);
        String input = "a".repeat(60) + "b";
        long start = System.nanoTime();
        assertFalse(entry.matchesWithTimeout(input));
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        assertTrue(elapsedMs < 2000, "Regex should time out quickly, took " + elapsedMs + "ms");

        RedactConfig config = new RedactConfig();
        config.setEnabled(true);
        config.setEntries(List.of(entry));
        List<RedactionRange> ranges =
                RedactionRange.collectAndMerge(input, config.getActiveEntries(), config, 100);
        assertTrue(ranges.isEmpty());
    }

    @Test
    void manualRedactionReanchorsAfterTextShift() {
        StyledDocument doc = new DefaultStyledDocument();
        try {
            doc.insertString(0, "XX abc secret xyz", null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        SimpleAttributeSetHolder holder = new SimpleAttributeSetHolder();
        List<ManualRedactStore.ManualRedaction> redactions =
                List.of(new ManualRedactStore.ManualRedaction(4, 6, "secret"));
        ManualRedactStore.applyToDocument(doc, redactions, holder.attr, "[redacted]");
        String text;
        try {
            text = doc.getText(0, doc.getLength());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        assertEquals("XX abc [redacted] xyz", text);
    }

    @Test
    void annotationReanchorsAndCalloutLabelPersists() {
        StyledDocument doc = new DefaultStyledDocument();
        try {
            doc.insertString(0, "prefix target suffix", null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        int pos =
                AnnotationStore.resolvePosition(
                        doc, 2, 6, "target");
        assertEquals("prefix target suffix".indexOf("target"), pos);
    }

    @Test
    void configColorsAreNormalisedToOpaqueRgb() {
        RedactConfig config = new RedactConfig();
        config.setPencilScreenshotColor(0x0000FF00);
        config.setHighlightScreenshotColor(0xFF112233);
        assertEquals(0x00FF00, config.getPencilScreenshotColor());
        assertEquals(0x112233, config.getHighlightScreenshotColor());
        Color c = new Color(config.getPencilScreenshotColor());
        assertEquals(255, c.getAlpha());
    }

    @Test
    void decodersHandlePrefixesAndUrlSafeBase64() {
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"123\"}".getBytes(StandardCharsets.UTF_8));
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        String jwt = "Authorization: Bearer " + header + "." + payload + ".";
        String decoded = SelectionDecoder.decodeJwt(jwt);
        assertTrue(decoded.contains("JWT Header"));
        assertTrue(decoded.contains("\"sub\""));
        assertTrue(decoded.contains("123"));
        assertTrue(SelectionDecoder.decodeBase64(payload).contains("\"sub\""));
        assertNotNull(SelectionDecoder.decodeUrl("a%20b"));
        assertEquals("a b", SelectionDecoder.decodeUrl("a%20b"));
    }

    @Test
    void configRoundTripPersistsSettingsAndRules() {
        RedactConfig config = new RedactConfig();
        config.setEnabled(true);
        config.setReplacementText("[hide]");
        config.setFontSize(16);
        config.setWordWrap(false);
        config.setLightModeEnabled(true);
        config.setPencilScreenshotColor(0x00FF00);
        config.setHighlightScreenshotColor(0xFFFF00);
        config.setEntries(List.of(new RedactEntry("Custom", "secret-[0-9]+", true, "X")));
        config.save();
        config.saveEntries();

        RedactConfig loaded = new RedactConfig();
        loaded.load();
        assertTrue(loaded.isEnabled());
        assertEquals("[hide]", loaded.getReplacementText());
        assertEquals(16, loaded.getFontSize());
        assertFalse(loaded.isWordWrap());
        assertTrue(loaded.isLightModeEnabled());
        assertEquals(0x00FF00, loaded.getPencilScreenshotColor());
        assertEquals(0xFFFF00, loaded.getHighlightScreenshotColor());
        assertEquals(1, loaded.getEntries().size());
        assertEquals("Custom", loaded.getEntries().get(0).getName());
        assertEquals("X", loaded.getEntries().get(0).getReplacement());
    }

    @Test
    void importRejectsXmlWithDoctype() throws Exception {
        Path evil = tempDir.resolve("evil.xml");
        java.nio.file.Files.writeString(
                evil, "<!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><redact-rules/>");
        org.junit.jupiter.api.Assertions.assertThrows(
                org.apache.commons.configuration.ConfigurationException.class,
                () -> RedactStorage.loadFromFile(evil.toFile()));
    }

    private static final class SimpleAttributeSetHolder {
        final javax.swing.text.SimpleAttributeSet attr =
                new javax.swing.text.SimpleAttributeSet();
    }
}
