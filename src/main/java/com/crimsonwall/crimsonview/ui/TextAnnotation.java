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
import java.util.Objects;

/** Immutable record of a user-applied text annotation (underline, highlight, or callout). */
public final class TextAnnotation {

    /** Annotation type. */
    public enum Type {
        UNDERLINE,
        HIGHLIGHT,
        CALLOUT
    }

    private final int start;
    private final int length;
    private final Type type;
    private final Color color;
    private final String label;
    private final String anchorText;

    public TextAnnotation(int start, int length, Type type, Color color) {
        this(start, length, type, color, null, null);
    }

    public TextAnnotation(int start, int length, Type type, Color color, String label) {
        this(start, length, type, color, label, null);
    }

    public TextAnnotation(
            int start, int length, Type type, Color color, String label, String anchorText) {
        this.start = start;
        this.length = length;
        this.type = Objects.requireNonNull(type);
        this.color = Objects.requireNonNull(color);
        this.label = label;
        this.anchorText = anchorText;
    }

    public int getStart() {
        return start;
    }

    public int getLength() {
        return length;
    }

    public Type getType() {
        return type;
    }

    public Color getColor() {
        return color;
    }

    /** @return the callout label (e.g. "①"), or {@code null} for non-callout annotations */
    public String getLabel() {
        return label;
    }

    /** @return the rendered text this annotation was created over, used to re-anchor on re-render */
    public String getAnchorText() {
        return anchorText;
    }

    public TextAnnotation withColor(Color newColor) {
        return new TextAnnotation(start, length, type, newColor, label, anchorText);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TextAnnotation)) return false;
        TextAnnotation that = (TextAnnotation) o;
        return start == that.start
                && length == that.length
                && type == that.type
                && Objects.equals(color, that.color)
                && Objects.equals(label, that.label)
                && Objects.equals(anchorText, that.anchorText);
    }

    @Override
    public int hashCode() {
        return Objects.hash(start, length, type, color, label, anchorText);
    }
}
