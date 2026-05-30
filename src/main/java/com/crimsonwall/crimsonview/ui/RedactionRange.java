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
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Typed representation of a redaction match range carrying its per-entry replacement text.
 *
 * <p>Also provides a shared static utility for collecting, sorting, and merging regex match
 * ranges — eliminating the duplicated logic that previously existed in both {@link BodyBeautifier}
 * and {@link HttpMessageRenderer}.
 */
public record RedactionRange(int start, int end, String replacement) {

    /**
     * Collects all regex match ranges from the given active entries against {@code input}, then
     * merges overlapping ranges. When two ranges overlap, the replacement text from the
     * wider-matching rule is kept.
     *
     * @param input         the text to scan
     * @param activeEntries the active redaction entries
     * @param config        the redaction config (used to resolve per-entry replacement text)
     * @param maxMatches    cap on total matches to collect
     * @return sorted, merged list of {@link RedactionRange} instances
     */
    public static List<RedactionRange> collectAndMerge(
            String input, List<RedactEntry> activeEntries, RedactConfig config, int maxMatches) {
        List<RedactionRange> matches = new ArrayList<>(Math.min(maxMatches, 64));
        for (RedactEntry entry : activeEntries) {
            Pattern p = entry.getCompiledPattern();
            if (p == null) {
                continue;
            }
            String replacement = config.getReplacementForEntry(entry);
            try {
                Matcher m = p.matcher(input);
                while (m.find()) {
                    if (matches.size() >= maxMatches) {
                        break;
                    }
                    matches.add(new RedactionRange(m.start(), m.end(), replacement));
                }
            } catch (Exception ignored) {
            }
            if (matches.size() >= maxMatches) {
                break;
            }
        }
        if (matches.isEmpty()) {
            return matches;
        }
        // Sort by start ascending; ties broken by longer span first so wider ranges win
        matches.sort(
                (a, b) -> {
                    int cmp = Integer.compare(a.start, b.start);
                    return (cmp != 0) ? cmp : Integer.compare(b.end, a.end);
                });
        // Merge overlapping ranges; when extending, keep replacement from the wider match
        List<RedactionRange> merged = new ArrayList<>(matches.size());
        for (RedactionRange match : matches) {
            if (merged.isEmpty()) {
                merged.add(match);
                continue;
            }
            RedactionRange last = merged.get(merged.size() - 1);
            if (match.start <= last.end) {
                // Overlapping — extend end and keep replacement from the wider-matching rule
                String bestReplacement = (match.end > last.end) ? match.replacement : last.replacement;
                merged.set(merged.size() - 1,
                        new RedactionRange(last.start, Math.max(last.end, match.end), bestReplacement));
            } else {
                merged.add(match);
            }
        }
        return merged;
    }
}
