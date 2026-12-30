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

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.util.List;
import javax.swing.text.Highlighter;
import javax.swing.text.JTextComponent;
import javax.swing.text.StyledDocument;

/** Applies annotations to a text pane, including callout number badges. */
public final class AnnotationRenderer {

    private AnnotationRenderer() {}

    /**
     * Applies annotations to the pane's document and adds callout badge highlighters. Existing
     * highlights on the pane (search, previous callouts) should be cleared by the caller before
     * invoking this during a full re-render.
     */
    public static void applyToPane(javax.swing.JTextPane pane, List<TextAnnotation> annotations) {
        if (pane == null || annotations == null || annotations.isEmpty()) {
            return;
        }
        StyledDocument doc = pane.getStyledDocument();
        int docLen = doc.getLength();
        Highlighter highlighter = pane.getHighlighter();
        for (TextAnnotation ann : annotations) {
            int start =
                    AnnotationStore.resolvePosition(
                            doc, ann.getStart(), ann.getLength(), ann.getAnchorText());
            if (start < 0) {
                continue;
            }
            int len = Math.min(ann.getLength(), docLen - start);
            if (len <= 0) {
                continue;
            }
            // Re-anchor the annotation so the document styling and badge line up.
            TextAnnotation resolvedAnn =
                    (start == ann.getStart())
                            ? ann
                            : new TextAnnotation(
                                    start, len, ann.getType(), ann.getColor(), ann.getLabel(),
                                    ann.getAnchorText());
            AnnotationStore.applyToDocument(doc, List.of(resolvedAnn));
            if (ann.getType() == TextAnnotation.Type.CALLOUT && ann.getLabel() != null) {
                try {
                    highlighter.addHighlight(
                            start,
                            Math.min(start + len, docLen),
                            new CalloutPainter(ann.getLabel(), ann.getColor()));
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** Paints a numbered callout badge over the start of a highlighted span. */
    public static final class CalloutPainter implements Highlighter.HighlightPainter {
        private final String label;
        private final Color color;

        public CalloutPainter(String label, Color color) {
            this.label = label;
            this.color = color;
        }

        @Override
        public void paint(Graphics g, int p0, int p1, Shape bounds, JTextComponent c) {
            if (bounds == null) {
                return;
            }
            Rectangle r = bounds.getBounds();
            if (r.width <= 0 || r.height <= 0) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                int d = Math.max(13, Math.min(18, r.height + 1));
                int bx = Math.max(0, r.x - d - 2);
                int by = Math.max(0, r.y + Math.max(0, (r.height - d) / 2));
                g2.setColor(color);
                g2.fillOval(bx, by, d, d);
                g2.setColor(Color.BLACK);
                g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(9, d - 5)));
                java.awt.FontMetrics fm = g2.getFontMetrics();
                String text = (label != null) ? label : "";
                int tw = fm.stringWidth(text);
                g2.drawString(text, bx + (d - tw) / 2, by + (d + fm.getAscent() - fm.getDescent()) / 2);
            } finally {
                g2.dispose();
            }
        }
    }
}
