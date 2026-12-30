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

import com.crimsonwall.crimsonview.db.AnnotationTable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyledDocument;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Thread-safe in-memory store for user-initiated manual redactions, keyed by history ID and pane.
 *
 * <p>Each redaction records the document position, length, and the original rendered text so it
 * can be safely re-anchored after a fresh render. Reads return immutable snapshots.
 */
public final class ManualRedactStore {

    private static final Logger LOGGER = LogManager.getLogger(ManualRedactStore.class);
    private static final int MAX_STORED_PANES = 500;
    private static final int MAX_WILDCARD_SPAN = 5_000;

    /** One manual redaction anchored to rendered text. */
    public static final class ManualRedaction {
        private final int start;
        private final int length;
        private final String originalText;

        public ManualRedaction(int start, int length, String originalText) {
            this.start = start;
            this.length = length;
            this.originalText = originalText;
        }

        public int getStart() {
            return start;
        }

        public int getLength() {
            return length;
        }

        public String getOriginalText() {
            return originalText;
        }
    }

    private static final class PaneKey {
        final int historyId;
        final boolean isRequest;

        PaneKey(int historyId, boolean isRequest) {
            this.historyId = historyId;
            this.isRequest = isRequest;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof PaneKey)) return false;
            PaneKey that = (PaneKey) o;
            return historyId == that.historyId && isRequest == that.isRequest;
        }

        @Override
        public int hashCode() {
            return Objects.hash(historyId, isRequest);
        }
    }

    private final Map<PaneKey, List<ManualRedaction>> store =
            new LinkedHashMap<PaneKey, List<ManualRedaction>>(16, 0.75f, true) {
                private static final long serialVersionUID = 1L;

                @Override
                protected boolean removeEldestEntry(
                        Map.Entry<PaneKey, List<ManualRedaction>> eldest) {
                    return size() > MAX_STORED_PANES;
                }
            };

    public ManualRedactStore() {}

    public synchronized List<ManualRedaction> getRedactions(int historyId, boolean isRequest) {
        List<ManualRedaction> list = store.get(new PaneKey(historyId, isRequest));
        return (list != null) ? List.copyOf(list) : Collections.emptyList();
    }

    public synchronized void addRedaction(
            int historyId, boolean isRequest, int start, int originalLength, String originalText) {
        PaneKey key = new PaneKey(historyId, isRequest);
        store.computeIfAbsent(key, k -> new ArrayList<>())
                .add(new ManualRedaction(start, originalLength, originalText));
    }

    public synchronized void setRedactions(
            int historyId, boolean isRequest, List<ManualRedaction> redactions) {
        PaneKey key = new PaneKey(historyId, isRequest);
        if (redactions == null || redactions.isEmpty()) {
            store.remove(key);
        } else {
            store.put(key, new ArrayList<>(redactions));
        }
    }

    public synchronized void clearRedactions(int historyId, boolean isRequest) {
        store.remove(new PaneKey(historyId, isRequest));
    }

    public synchronized void clearAll() {
        store.clear();
    }

    /**
     * Returns all unique history IDs currently held in the store.
     *
     * @return set of history IDs
     */
    public synchronized Set<Integer> getHistoryIds() {
        Set<Integer> ids = new HashSet<>();
        for (PaneKey key : store.keySet()) {
            ids.add(key.historyId);
        }
        return ids;
    }

    /**
     * Flushes all in-memory manual redactions to the session database (insert-only). The caller is
     * responsible for deleting existing rows before calling this method.
     */
    public synchronized void flushToDb(AnnotationTable table) {
        if (table == null) {
            return;
        }
        for (Map.Entry<PaneKey, List<ManualRedaction>> entry : store.entrySet()) {
            PaneKey key = entry.getKey();
            for (ManualRedaction r : entry.getValue()) {
                table.insert(
                        key.historyId,
                        key.isRequest,
                        "MANUAL_REDACT",
                        r.getStart(),
                        r.getLength(),
                        0,
                        null,
                        r.getOriginalText());
            }
        }
    }

    /**
     * Applies stored manual redactions to a {@link StyledDocument}, replacing each recorded span
     * with the given replacement text in the redacted style.
     */
    public static void applyToDocument(
            StyledDocument doc,
            List<ManualRedaction> redactions,
            SimpleAttributeSet redactedAttr,
            String replacementText) {
        applyToDocument(
                doc,
                redactions,
                redactedAttr,
                replacementText,
                UnaryOperator.identity(),
                anchor -> false);
    }

    /**
     * Applies manual redactions. Each occurrence of the recorded text is redacted, because the
     * text can move when the redaction settings differ. When the text cannot be found, the whole
     * document is withheld.
     *
     * @param doc the document
     * @param redactions stored redactions
     * @param redactedAttr style of the replacement text
     * @param replacementText replacement text
     * @param redactedForm returns the text as the automatic rules show it
     * @param hiddenByRules returns true when the automatic rules hide every copy of the text
     */
    public static void applyToDocument(
            StyledDocument doc,
            List<ManualRedaction> redactions,
            SimpleAttributeSet redactedAttr,
            String replacementText,
            UnaryOperator<String> redactedForm,
            Predicate<String> hiddenByRules) {
        if (doc == null || redactions == null || redactions.isEmpty()) {
            return;
        }
        int docLen = doc.getLength();
        if (docLen == 0) {
            return;
        }
        String replacement = (replacementText != null) ? replacementText : "[redacted]";
        String fullText;
        try {
            fullText = doc.getText(0, docLen);
        } catch (Exception e) {
            return;
        }
        List<int[]> resolved = new ArrayList<>();
        for (ManualRedaction r : redactions) {
            String anchor = r.getOriginalText();
            if (anchor == null || anchor.isEmpty()) {
                // Old rows have no text. Only the position is known.
                int start = Math.max(0, Math.min(r.getStart(), docLen - 1));
                int len = Math.min(Math.max(1, r.getLength()), docLen - start);
                resolved.add(new int[] {start, start + len});
                continue;
            }
            List<int[]> spans = findAll(fullText, anchor);
            if (spans.isEmpty()) {
                if (hiddenByRules.test(anchor)) {
                    continue;
                }
                String form = redactedForm.apply(anchor);
                if (!anchor.equals(form)) {
                    spans = findAll(fullText, form);
                }
            }
            if (spans.isEmpty()) {
                spans = findAround(fullText, anchor, replacement);
            }
            if (spans.isEmpty()) {
                withhold(doc, redactedAttr);
                return;
            }
            resolved.addAll(spans);
        }
        replaceSpans(doc, resolved, redactedAttr, replacement);
    }

    private static List<int[]> findAll(String text, String anchor) {
        List<int[]> spans = new ArrayList<>();
        int pos = 0;
        while (!anchor.isEmpty() && (pos = text.indexOf(anchor, pos)) != -1) {
            spans.add(new int[] {pos, pos + anchor.length()});
            pos += anchor.length();
        }
        return spans;
    }

    /**
     * Finds text that had a replacement inside it when the user selected it. The parts before and
     * after the replacement must both exist.
     */
    private static List<int[]> findAround(String text, String anchor, String replacement) {
        List<int[]> spans = new ArrayList<>();
        int first = replacement.isEmpty() ? -1 : anchor.indexOf(replacement);
        if (first <= 0) {
            return spans;
        }
        String head = anchor.substring(0, first);
        String tail = anchor.substring(anchor.lastIndexOf(replacement) + replacement.length());
        if (tail.isEmpty()) {
            return spans;
        }
        int pos = 0;
        while ((pos = text.indexOf(head, pos)) != -1) {
            int end = text.indexOf(tail, pos + head.length());
            if (end < 0 || end - pos > MAX_WILDCARD_SPAN) {
                pos += head.length();
                continue;
            }
            spans.add(new int[] {pos, end + tail.length()});
            pos = end + tail.length();
        }
        return spans;
    }

    private static void withhold(StyledDocument doc, SimpleAttributeSet attr) {
        LOGGER.warn("A manual redaction was not found. The content is withheld.");
        try {
            doc.remove(0, doc.getLength());
            doc.insertString(0, RedactionRange.withheldNote(), attr);
        } catch (Exception e) {
            LOGGER.warn("Cannot withhold the content", e);
        }
    }

    /** Merges overlapping spans and replaces them from the end to the start. */
    private static void replaceSpans(
            StyledDocument doc,
            List<int[]> spans,
            SimpleAttributeSet attr,
            String replacement) {
        spans.sort((a, b) -> Integer.compare(a[0], b[0]));
        List<int[]> merged = new ArrayList<>();
        for (int[] span : spans) {
            int[] last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
            if (last != null && span[0] < last[1]) {
                last[1] = Math.max(last[1], span[1]);
            } else {
                merged.add(span);
            }
        }
        for (int i = merged.size() - 1; i >= 0; i--) {
            int start = merged.get(i)[0];
            int end = merged.get(i)[1];
            try {
                doc.remove(start, end - start);
                doc.insertString(start, replacement, attr);
            } catch (Exception e) {
                LOGGER.debug("Failed to apply manual redaction", e);
            }
        }
    }
}
