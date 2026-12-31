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
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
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
    // The most search passes. Text that needs more passes is withheld.
    private static final int MAX_PASSES = 20;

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
     * Applies manual redactions to a document that has no automatic redaction.
     *
     * @param doc the document
     * @param redactions stored redactions
     * @param redactedAttr style of the replacement text
     * @param replacementText replacement text
     */
    public static void applyToDocument(
            StyledDocument doc,
            List<ManualRedaction> redactions,
            SimpleAttributeSet redactedAttr,
            String replacementText) {
        applyToDocument(doc, redactions, redactedAttr, replacementText, null);
    }

    /**
     * Applies manual redactions. The method searches for each recorded text in the raw text and in
     * the text that the user can have seen. It maps each match to the raw text. It then hides every
     * copy of that raw text. When a recorded text cannot be found, it withholds the document.
     *
     * @param doc the document; replacement runs carry the text that they hide
     * @param redactions stored redactions
     * @param redactedAttr style of the replacement text
     * @param replacementText replacement text
     * @param rulesView the same message with all active rules applied; can be null
     */
    public static void applyToDocument(
            StyledDocument doc,
            List<ManualRedaction> redactions,
            SimpleAttributeSet redactedAttr,
            String replacementText,
            StyledDocument rulesView) {
        if (doc == null || redactions == null || redactions.isEmpty()) {
            return;
        }
        int docLen = doc.getLength();
        if (docLen == 0) {
            return;
        }
        String replacement = (replacementText != null) ? replacementText : "[redacted]";
        List<int[]> resolved = new ArrayList<>();
        try {
            TextView target = TextView.of(doc);
            List<TextView> views = new ArrayList<>();
            views.add(new TextView(target.raw));
            views.add(target);
            if (rulesView != null) {
                TextView rules = TextView.of(rulesView);
                views.add(new TextView(rules.raw));
                views.add(rules);
            }
            Set<String> pending = new LinkedHashSet<>();
            for (ManualRedaction r : redactions) {
                String anchor = r.getOriginalText();
                if (anchor == null || anchor.isEmpty()) {
                    // Old rows have no text. Only the position is known.
                    int start = Math.max(0, Math.min(r.getStart(), docLen - 1));
                    int len = Math.min(Math.max(1, r.getLength()), docLen - start);
                    resolved.add(new int[] {start, start + len});
                } else {
                    pending.add(anchor);
                }
            }
            Set<String> secrets = findSecrets(pending, views, replacement);
            // A recorded text that stays unknown can be anywhere. Show nothing.
            if (!pending.isEmpty()) {
                withhold(doc, redactedAttr);
                return;
            }
            Compact compact = secrets.isEmpty() ? null : Compact.of(target.raw);
            for (String secret : secrets) {
                List<int[]> spans = findCopies(target.raw, compact, secret);
                if (spans.isEmpty()) {
                    withhold(doc, redactedAttr);
                    return;
                }
                for (int[] span : spans) {
                    // A rule already hides this copy.
                    if (!target.covers(span[0], span[1])) {
                        resolved.add(target.toShown(span[0], span[1]));
                    }
                }
            }
        } catch (BadLocationException e) {
            LOGGER.warn("Cannot read the document", e);
            withhold(doc, redactedAttr);
            return;
        }
        replaceSpans(doc, resolved, redactedAttr, replacement);
    }

    /**
     * Returns the raw texts behind the recorded texts. It removes each found entry from {@code
     * pending}. It searches each recorded text in all views, also after a first match. A match in
     * one place does not show that the selected place was found.
     *
     * <p>The recorded texts keep their order. Each one is searched with the earlier secrets hidden,
     * as the user saw them. The search repeats until it finds no new secret.
     */
    private static Set<String> findSecrets(
            Set<String> pending, List<TextView> views, String replacement) {
        Set<String> secrets = new LinkedHashSet<>();
        Set<String> found = new HashSet<>();
        List<TextView> hiddenViews = new ArrayList<>();
        // The number of secrets that the hidden views hide.
        int hiddenCount = 0;
        for (int pass = 0; pass < MAX_PASSES; pass++) {
            int before = secrets.size();
            for (String anchor : pending) {
                if (secrets.size() != hiddenCount) {
                    hiddenViews.clear();
                    for (TextView view : views) {
                        hiddenViews.add(view.hide(secrets, replacement));
                    }
                    hiddenCount = secrets.size();
                }
                List<TextView> all = new ArrayList<>(views);
                all.addAll(hiddenViews);
                for (TextView view : all) {
                    for (int[] span : findAll(view.shown, anchor)) {
                        int[] raw = view.toRaw(span[0], span[1]);
                        if (raw[1] > raw[0]) {
                            secrets.add(view.raw.substring(raw[0], raw[1]));
                            found.add(anchor);
                        }
                    }
                }
            }
            if (secrets.size() == before) {
                pending.removeAll(found);
                return secrets;
            }
        }
        // The search did not end. Keep all texts in pending, so the caller withholds the pane.
        return secrets;
    }

    /**
     * Returns every copy of a secret. A copy can differ in the white space that the JSON formatter
     * adds or removes.
     */
    private static List<int[]> findCopies(String text, Compact compact, String secret) {
        List<int[]> spans = findAll(text, secret);
        String needle = Compact.of(secret).text;
        for (int[] span : findAll(compact.text, needle)) {
            spans.add(new int[] {compact.start(span[0]), compact.start(span[1] - 1) + 1});
        }
        return spans;
    }

    /** A text without the white space next to JSON punctuation. */
    private static final class Compact {
        private static final String PUNCTUATION = "{}[],:";

        final String text;
        // The position in the source text of each character that stays.
        private final int[] positions;

        private Compact(String text, int[] positions) {
            this.text = text;
            this.positions = positions;
        }

        int start(int index) {
            return positions[index];
        }

        static Compact of(String source) {
            StringBuilder out = new StringBuilder(source.length());
            int[] positions = new int[source.length()];
            int pos = 0;
            while (pos < source.length()) {
                int end = pos;
                while (end < source.length() && Character.isWhitespace(source.charAt(end))) {
                    end++;
                }
                boolean drop =
                        end > pos
                                && (isPunctuation(source, pos - 1) || isPunctuation(source, end));
                if (!drop) {
                    // Keep the white space, or keep one character that is not white space.
                    end = Math.max(end, pos + 1);
                    for (int i = pos; i < end; i++) {
                        positions[out.length()] = i;
                        out.append(source.charAt(i));
                    }
                }
                pos = end;
            }
            return new Compact(out.toString(), positions);
        }

        private static boolean isPunctuation(String text, int index) {
            return index >= 0
                    && index < text.length()
                    && PUNCTUATION.indexOf(text.charAt(index)) >= 0;
        }
    }

    /** Returns every match, and the matches can overlap. */
    private static List<int[]> findAll(String text, String anchor) {
        List<int[]> spans = new ArrayList<>();
        int pos = 0;
        while (!anchor.isEmpty() && (pos = text.indexOf(anchor, pos)) != -1) {
            spans.add(new int[] {pos, pos + anchor.length()});
            pos++;
        }
        return spans;
    }

    /** One hidden part: its place in the raw text and its place in the shown text. */
    private static final class Hidden {
        final int rawStart;
        final int rawEnd;
        final int shownStart;
        final int shownEnd;

        Hidden(int rawStart, int rawEnd, int shownStart, int shownEnd) {
            this.rawStart = rawStart;
            this.rawEnd = rawEnd;
            this.shownStart = shownStart;
            this.shownEnd = shownEnd;
        }
    }

    /** A raw text together with the text that the user sees. */
    private static final class TextView {
        final String raw;
        final String shown;
        final List<Hidden> hidden;
        // The compact form of the raw text. The method hide makes it one time.
        private Compact compact;

        TextView(String raw) {
            this(raw, raw, Collections.emptyList());
        }

        private TextView(String raw, String shown, List<Hidden> hidden) {
            this.raw = raw;
            this.shown = shown;
            this.hidden = hidden;
        }

        /** Reads a document. Replacement runs give back the raw text. */
        static TextView of(StyledDocument doc) throws BadLocationException {
            String shown = doc.getText(0, doc.getLength());
            StringBuilder raw = new StringBuilder();
            List<Hidden> hidden = new ArrayList<>();
            int pos = 0;
            while (pos < shown.length()) {
                Element element = doc.getCharacterElement(pos);
                int end = Math.min(element.getEndOffset(), shown.length());
                AttributeSet attrs = element.getAttributes();
                Object text = attrs.getAttribute(HttpMessageRenderer.HIDDEN_TEXT);
                if (text == null) {
                    raw.append(shown, pos, end);
                    pos = end;
                    continue;
                }
                // Annotations can split one replacement into more than one element.
                Object id = attrs.getAttribute(HttpMessageRenderer.HIDDEN_ID);
                while (end < shown.length()) {
                    Element next = doc.getCharacterElement(end);
                    if (next.getAttributes().getAttribute(HttpMessageRenderer.HIDDEN_ID) != id) {
                        break;
                    }
                    end = Math.min(next.getEndOffset(), shown.length());
                }
                int rawStart = raw.length();
                raw.append((String) text);
                hidden.add(new Hidden(rawStart, raw.length(), pos, end));
                pos = end;
            }
            return new TextView(raw.toString(), shown, hidden);
        }

        /** Returns a view that also hides every copy of the given texts. */
        TextView hide(Set<String> texts, String replacement) {
            List<int[]> spans = new ArrayList<>();
            for (Hidden h : hidden) {
                spans.add(new int[] {h.rawStart, h.rawEnd});
            }
            if (compact == null) {
                compact = Compact.of(raw);
            }
            for (String text : texts) {
                spans.addAll(findCopies(raw, compact, text));
            }
            StringBuilder out = new StringBuilder();
            List<Hidden> result = new ArrayList<>();
            int pos = 0;
            for (int[] span : merge(spans)) {
                out.append(raw, pos, span[0]);
                int start = out.length();
                out.append(replacement);
                result.add(new Hidden(span[0], span[1], start, out.length()));
                pos = span[1];
            }
            out.append(raw.substring(pos));
            return new TextView(raw, out.toString(), result);
        }

        boolean covers(int rawStart, int rawEnd) {
            return hidden.stream().anyMatch(h -> h.rawStart <= rawStart && h.rawEnd >= rawEnd);
        }

        /** Maps a shown range to the raw text. A range that touches a replacement takes all. */
        int[] toRaw(int start, int end) {
            int rawStart = start;
            int rawEnd = end;
            for (Hidden h : hidden) {
                int shift = h.rawEnd - h.shownEnd;
                if (h.shownEnd <= start) {
                    rawStart = start + shift;
                } else if (h.shownStart <= start) {
                    rawStart = h.rawStart;
                }
                if (h.shownEnd <= end) {
                    rawEnd = end + shift;
                } else if (h.shownStart < end) {
                    rawEnd = h.rawEnd;
                }
            }
            return new int[] {rawStart, rawEnd};
        }

        /** Maps a raw range to the shown text. A range that touches a replacement takes all. */
        int[] toShown(int start, int end) {
            int shownStart = start;
            int shownEnd = end;
            for (Hidden h : hidden) {
                int shift = h.shownEnd - h.rawEnd;
                if (h.rawEnd <= start) {
                    shownStart = start + shift;
                } else if (h.rawStart <= start) {
                    shownStart = h.shownStart;
                }
                if (h.rawEnd <= end) {
                    shownEnd = end + shift;
                } else if (h.rawStart < end) {
                    shownEnd = h.shownEnd;
                }
            }
            return new int[] {shownStart, shownEnd};
        }
    }

    /** Sorts the spans and joins the spans that overlap. */
    private static List<int[]> merge(List<int[]> spans) {
        spans.sort((a, b) -> Integer.compare(a[0], b[0]));
        List<int[]> merged = new ArrayList<>();
        for (int[] span : spans) {
            int[] last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
            if (last != null && span[0] < last[1]) {
                last[1] = Math.max(last[1], span[1]);
            } else {
                merged.add(new int[] {span[0], span[1]});
            }
        }
        return merged;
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
        List<int[]> merged = merge(spans);
        for (int i = merged.size() - 1; i >= 0; i--) {
            int start = merged.get(i)[0];
            int end = merged.get(i)[1];
            try {
                doc.remove(start, end - start);
                doc.insertString(start, replacement, attr);
            } catch (Exception e) {
                LOGGER.warn("Failed to apply manual redaction", e);
                withhold(doc, attr);
                return;
            }
        }
    }
}
