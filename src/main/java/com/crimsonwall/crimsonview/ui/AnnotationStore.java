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
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Thread-safe in-memory store for user annotations (underlines, highlights, and callouts), keyed by
 * history ID and pane. Reads return immutable snapshots and the store is bounded with LRU eviction.
 */
public final class AnnotationStore {

    private static final Logger LOGGER = LogManager.getLogger(AnnotationStore.class);
    private static final int MAX_STORED_PANES = 500;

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

    private final Map<PaneKey, List<TextAnnotation>> store =
            new LinkedHashMap<PaneKey, List<TextAnnotation>>(16, 0.75f, true) {
                private static final long serialVersionUID = 1L;

                @Override
                protected boolean removeEldestEntry(Map.Entry<PaneKey, List<TextAnnotation>> eldest) {
                    return size() > MAX_STORED_PANES;
                }
            };

    public AnnotationStore() {}

    public synchronized List<TextAnnotation> getAnnotations(int historyId, boolean isRequest) {
        List<TextAnnotation> list = store.get(new PaneKey(historyId, isRequest));
        return (list != null) ? List.copyOf(list) : Collections.emptyList();
    }

    public synchronized void addAnnotation(
            int historyId, boolean isRequest, TextAnnotation annotation) {
        PaneKey key = new PaneKey(historyId, isRequest);
        store.computeIfAbsent(key, k -> new ArrayList<>()).add(annotation);
    }

    public synchronized void setAnnotations(
            int historyId, boolean isRequest, List<TextAnnotation> annotations) {
        PaneKey key = new PaneKey(historyId, isRequest);
        if (annotations == null || annotations.isEmpty()) {
            store.remove(key);
        } else {
            store.put(key, new ArrayList<>(annotations));
        }
    }

    public synchronized void clearAnnotations(int historyId, boolean isRequest) {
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
     * Flushes all in-memory annotations to the session database (insert-only). The caller is
     * responsible for deleting existing rows before calling this method.
     */
    public synchronized void flushToDb(AnnotationTable table) {
        if (table == null) {
            return;
        }
        for (Map.Entry<PaneKey, List<TextAnnotation>> entry : store.entrySet()) {
            PaneKey key = entry.getKey();
            for (TextAnnotation ann : entry.getValue()) {
                table.insert(
                        key.historyId,
                        key.isRequest,
                        ann.getType().name(),
                        ann.getStart(),
                        ann.getLength(),
                        ann.getColor().getRGB(),
                        ann.getLabel(),
                        ann.getAnchorText());
            }
        }
    }

    /**
     * Resolves the start position of an annotation/highlight in the given document. If anchor text
     * is present and no longer matches at the recorded offset (e.g. because redaction changed the
     * rendered text), the nearest occurrence of the anchor text is used. Returns {@code -1} when
     * the span cannot be located.
     */
    public static int resolvePosition(
            StyledDocument doc, int start, int length, String anchorText) {
        if (doc == null || start < 0 || length <= 0) {
            return -1;
        }
        int docLen = doc.getLength();
        if (anchorText == null || anchorText.isEmpty()) {
            return start < docLen ? start : -1;
        }
        try {
            if (start + length <= docLen
                    && doc.getText(start, length).equals(anchorText)) {
                return start;
            }
            String full = doc.getText(0, docLen);
            int best = -1;
            int bestDistance = Integer.MAX_VALUE;
            int pos = 0;
            while ((pos = full.indexOf(anchorText, pos)) != -1) {
                int distance = Math.abs(pos - start);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = pos;
                }
                pos += Math.max(1, anchorText.length());
            }
            return best;
        } catch (Exception e) {
            LOGGER.debug("Failed to resolve annotation anchor", e);
            return -1;
        }
    }

    /**
     * Applies a list of annotations to a {@link StyledDocument}, merging with existing character
     * attributes (e.g. syntax highlighting) rather than replacing them.
     */
    public static void applyToDocument(StyledDocument doc, List<TextAnnotation> annotations) {
        if (doc == null || annotations == null || annotations.isEmpty()) {
            return;
        }
        int docLen = doc.getLength();
        for (TextAnnotation ann : annotations) {
            int resolved =
                    resolvePosition(doc, ann.getStart(), ann.getLength(), ann.getAnchorText());
            if (resolved < 0) {
                continue;
            }
            int len = Math.min(ann.getLength(), docLen - resolved);
            if (len <= 0) {
                continue;
            }
            SimpleAttributeSet attr = new SimpleAttributeSet();
            if (ann.getType() == TextAnnotation.Type.UNDERLINE) {
                StyleConstants.setUnderline(attr, true);
                StyleConstants.setForeground(attr, ann.getColor());
            } else if (ann.getType() == TextAnnotation.Type.CALLOUT) {
                StyleConstants.setBackground(attr, ann.getColor());
                StyleConstants.setBold(attr, true);
            } else {
                StyleConstants.setBackground(attr, ann.getColor());
            }
            try {
                doc.setCharacterAttributes(resolved, len, attr, false);
            } catch (Exception ignored) {
                // Skip out-of-range annotations (e.g. truncated bodies)
            }
        }
    }
}
