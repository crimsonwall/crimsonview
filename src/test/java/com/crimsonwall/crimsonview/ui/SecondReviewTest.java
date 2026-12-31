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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.crimsonwall.crimsonview.ExtensionCrimsonView;
import com.crimsonwall.crimsonview.db.AnnotationTable;
import com.crimsonwall.crimsonview.redact.RedactConfig;
import com.crimsonwall.crimsonview.redact.RedactEntry;
import com.crimsonwall.crimsonview.redact.RedactStorage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultStyledDocument;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyledDocument;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.parosproxy.paros.Constant;
import org.parosproxy.paros.network.HttpMessage;
import org.parosproxy.paros.network.HttpRequestHeader;
import org.parosproxy.paros.network.HttpResponseHeader;
import org.zaproxy.zap.utils.I18N;

/** Regression tests for the findings of the second review. */
class SecondReviewTest {

    @TempDir static Path tempDir;

    @BeforeAll
    static void setUp() {
        Constant.setZapHome(tempDir.toString());
        Constant.messages = new I18N(Locale.ENGLISH);
        Constant.messages.addMessageBundle(
                "crimsonview",
                ResourceBundle.getBundle(
                        "com.crimsonwall.crimsonview.resources.Messages", Locale.ENGLISH));
    }

    private static RedactConfig config(List<RedactEntry> entries) {
        RedactConfig config = new RedactConfig();
        config.setEnabled(true);
        config.setReplacementText("[redacted]");
        config.setEntries(entries);
        return config;
    }

    private static RedactConfig keyRule() {
        return config(List.of(new RedactEntry("crimson-k", "(k=)CW\\w+", true)));
    }

    private static HttpMessageRenderer renderer(RedactConfig config) {
        HttpMessageRenderer renderer = new HttpMessageRenderer();
        renderer.setRedactConfig(config);
        renderer.initAttributes();
        return renderer;
    }

    private static StyledDocument render(String type, String body, RedactConfig config) {
        StyledDocument doc = new DefaultStyledDocument();
        BodyBeautifier.renderBody(doc, type, body.getBytes(), renderer(config));
        return doc;
    }

    private static String text(StyledDocument doc) throws BadLocationException {
        return doc.getText(0, doc.getLength());
    }

    // Renders a body, then applies one manual redaction for each anchor, in order.
    private static String manual(
            String type, String body, boolean rulesOn, RedactConfig rules, String... anchors)
            throws Exception {
        StyledDocument target = render(type, body, rulesOn ? rules : new RedactConfig());
        List<ManualRedactStore.ManualRedaction> list = new ArrayList<>();
        for (String anchor : anchors) {
            list.add(new ManualRedactStore.ManualRedaction(0, anchor.length(), anchor));
        }
        ManualRedactStore.applyToDocument(
                target,
                list,
                new SimpleAttributeSet(),
                "[redacted]",
                render(type, body, rules));
        return text(target);
    }

    @Test
    void laterSelectionIsFoundAlsoWhenItMatchesElsewhere() throws Exception {
        String body = "k=CWrule CWsuffix\nb CW-manual CWsuffix";
        for (boolean rulesOn : new boolean[] {false, true}) {
            String out =
                    manual(
                            "text/plain",
                            body,
                            rulesOn,
                            keyRule(),
                            "CW-manual",
                            "[redacted] CWsuffix");
            assertFalse(out.contains("CWsuffix"), out);
            assertFalse(out.contains("CW-manual"), out);
        }
    }

    @Test
    void literalReplacementTextElsewhereDoesNotHideTheSelection() throws Exception {
        String body = "a [redacted] CWsuffix\nb CW-manual CWsuffix";
        for (boolean rulesOn : new boolean[] {false, true}) {
            String out =
                    manual(
                            "text/plain",
                            body,
                            rulesOn,
                            keyRule(),
                            "CW-manual",
                            "[redacted] CWsuffix");
            assertFalse(out.contains("CWsuffix"), out);
        }
    }

    @Test
    void aLaterRedactionDoesNotBreakAnEarlierSelection() throws Exception {
        String body = "k=CWrule CWsuffix CWtail\nb CW-manual CWsuffix CWtail";
        String out =
                manual(
                        "text/plain",
                        body,
                        true,
                        keyRule(),
                        "CW-manual",
                        "[redacted] CWsuffix CWtail",
                        "CWsuffix");
        assertFalse(out.contains("CWtail"), out);
    }

    @Test
    void ordinarySelectionKeepsTheOtherText() throws Exception {
        String out = manual("text/plain", "x CW-one y CW-two z", false, keyRule(), "CW-one");
        assertEquals("x [redacted] y CW-two z", out);
    }

    @Test
    void arraySecretIsFoundInTheFormattedText() throws Exception {
        RedactConfig rules = config(RedactStorage.createDefaults());
        String body = "{\"tokens\":[\"CWaaaa1\",\"CWbbbb2\"],\"n\":1}";
        String out = manual("application/json", body, false, rules, "[redacted]");
        assertFalse(out.contains("CWaaaa1"), out);
        assertFalse(out.contains("CWbbbb2"), out);
        assertTrue(out.contains("\"n\""), out);
    }

    @Test
    void htmlUnquotedValueShowsNoMarker() throws Exception {
        for (String replacement : new String[] {"[redacted]", "<CW gone = x>"}) {
            RedactConfig rules = config(RedactStorage.createDefaults());
            rules.setReplacementText(replacement);
            for (String body :
                    new String[] {
                        "<input name=q value=password=CWhtmlsecret1>",
                        "<a href=\"/x?password=CWhtmlsecret1\">t</a>",
                        "<password=CWhtmlsecret1>"
                    }) {
                String out = text(render("text/html", body, rules));
                assertFalse(out.contains("CWhtmlsecret1"), out);
                assertFalse(out.indexOf('\u0001') >= 0 || out.indexOf('\u0002') >= 0, out);
                assertTrue(out.contains(replacement), out);
            }
        }
    }

    @Test
    void cutTextShowsNoMarker() throws Exception {
        RedactConfig rules = config(RedactStorage.createDefaults());
        // The display limit of HTML falls inside the marker.
        String body = "x".repeat(49_985) + " password=CWcutsecret1";
        String out = text(render("text/html", body, rules));
        assertFalse(out.indexOf('\u0001') >= 0, out.substring(49_970));
        assertFalse(out.contains("CWcutsecret1"));
    }

    @Test
    void rendererKeepsNoHiddenTextAfterARender() throws Exception {
        HttpMessageRenderer renderer = renderer(config(RedactStorage.createDefaults()));
        StyledDocument doc = new DefaultStyledDocument();
        for (int i = 0; i < 100; i++) {
            BodyBeautifier.renderBody(
                    doc, "text/plain", "password=CWkept12345".getBytes(), renderer);
        }
        Field field = HttpMessageRenderer.class.getDeclaredField("hiddenBodyTexts");
        field.setAccessible(true);
        assertEquals(0, ((List<?>) field.get(renderer)).size());
        assertFalse(text(doc).contains("CWkept12345"));
    }

    @Test
    void timeLimitGrowsWithTheInputAndStops() {
        assertEquals(RedactEntry.MATCH_TIMEOUT_MS, RedactionRange.budgetMillis(10));
        assertTrue(RedactionRange.budgetMillis(2_250_000) >= 4_000);
        assertEquals(5_000, RedactionRange.budgetMillis(100_000_000));
    }

    // Builds the panel, the options panel and the menu item. No window opens.
    @Test
    void allSwingParts() {
        ExtensionCrimsonView extension = new ExtensionCrimsonView();
        assertNotNull(new CrimsonViewPanel(extension));
        OptionsRedactPanel options = new OptionsRedactPanel(extension);
        options.initParam(null);
        assertNotNull(new PopupMenuItemOpenInCrimsonView(extension));
    }

    private static Object field(Object target, Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static Method method(String name, Class<?>... types) throws Exception {
        Method method = CrimsonViewPanel.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method;
    }

    // An extension with persistence on and the given table.
    private static ExtensionCrimsonView persistent(AnnotationTable table) throws Exception {
        ExtensionCrimsonView extension = new ExtensionCrimsonView();
        extension.getRedactConfig().setPersistentAnnotations(true);
        Field field = ExtensionCrimsonView.class.getDeclaredField("annotationTable");
        field.setAccessible(true);
        field.set(extension, table);
        return extension;
    }

    @Test
    void undoChangesMemoryOnlyWhileItHoldsTheLoadLock() throws Exception {
        CrimsonViewPanel panel = new CrimsonViewPanel(persistent(mock(AnnotationTable.class)));
        ManualRedactStore store =
                (ManualRedactStore) field(panel, CrimsonViewPanel.class, "manualRedactStore");
        Method capture = method("captureState", int.class);
        Object empty = capture.invoke(panel, 7);
        store.addRedaction(7, true, 0, 6, "CW-one");
        Method restore = method("restoreState", int.class, empty.getClass());
        Thread undo =
                new Thread(
                        () -> {
                            try {
                                restore.invoke(panel, 7, empty);
                            } catch (Exception e) {
                                throw new IllegalStateException(e);
                            }
                        });
        synchronized (panel) {
            undo.start();
            undo.join(500);
            assertEquals(1, store.getRedactions(7, true).size());
        }
        undo.join(10_000);
        assertEquals(0, store.getRedactions(7, true).size());
    }

    @Test
    void storedRowsLoadOneTimeAndLoadAgainForADroppedPane() throws Exception {
        AnnotationTable table = mock(AnnotationTable.class);
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[] {true, "MANUAL_REDACT", 0, 6, 0, null, "CW-one"});
        rows.add(new Object[] {false, "HIGHLIGHT", 1, 3, 0, null, "CW-"});
        when(table.selectByHistoryId(anyInt())).thenReturn(rows);
        CrimsonViewPanel panel = new CrimsonViewPanel(persistent(table));
        Method load = method("loadPersistentIfNeeded", int.class);
        ManualRedactStore store =
                (ManualRedactStore) field(panel, CrimsonViewPanel.class, "manualRedactStore");
        AnnotationStore annotations =
                (AnnotationStore) field(panel, CrimsonViewPanel.class, "annotationStore");

        load.invoke(panel, 7);
        load.invoke(panel, 7);
        assertEquals(1, store.getRedactions(7, true).size());
        assertEquals(1, annotations.getAnnotations(7, false).size());

        store.clearRedactions(7, true);
        load.invoke(panel, 7);
        assertEquals(1, store.getRedactions(7, true).size());
    }

    @Test
    void markdownExportRedactsTheReasonPhrase() throws Exception {
        ExtensionCrimsonView extension = new ExtensionCrimsonView();
        extension.getRedactConfig().setEnabled(true);
        extension.getRedactConfig().setEntries(RedactStorage.createDefaults());
        HttpMessage msg =
                new HttpMessage(
                        new HttpRequestHeader(
                                "GET https://crimsonwall.com/ HTTP/1.1\r\n"
                                        + "Host: crimsonwall.com\r\n\r\n"));
        msg.setResponseHeader(
                new HttpResponseHeader("HTTP/1.1 200 password=CWreason123\r\n\r\n"));
        String markdown =
                (String)
                        method("buildResponseMarkdown", HttpMessage.class)
                                .invoke(new CrimsonViewPanel(extension), msg);
        assertTrue(markdown.contains("200"), markdown);
        assertFalse(markdown.contains("CWreason123"), markdown);
    }
}
