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
import com.crimsonwall.crimsonview.redact.RegexDeadline;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.parosproxy.paros.Constant;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Typed representation of a redaction match range carrying its replacement text.
 *
 * <p>Supports capture-group prefix preservation: contiguous leading capture groups (for example the
 * {@code Authorization: } prefix in a header rule) are kept visible and only the secret portion is
 * replaced.
 */
public record RedactionRange(int start, int end, String replacement) {

    private static final Logger LOGGER = LogManager.getLogger(RedactionRange.class);

    private static final String WITHHELD_KEY = "crimsonview.redact.withheld";
    private static final String WITHHELD_DEFAULT = "[not redacted: content withheld]";

    /** Returns the note that replaces text that a rule could not check. */
    public static String withheldNote() {
        if (Constant.messages != null && Constant.messages.containsKey(WITHHELD_KEY)) {
            return Constant.messages.getString(WITHHELD_KEY);
        }
        return WITHHELD_DEFAULT;
    }

    private static List<RedactionRange> withholdAll(String input) {
        List<RedactionRange> all = new ArrayList<>(1);
        all.add(new RedactionRange(0, input.length(), withheldNote()));
        return all;
    }

    /**
     * Returns the time limit for one rule. A long input gets more time, because a slow or busy
     * machine must not withhold a normal body. The limit is never more than five seconds.
     */
    static long budgetMillis(int length) {
        return Math.min(5_000L, RedactEntry.MATCH_TIMEOUT_MS + length / 500);
    }

    /**
     * Collects all regex match ranges from the given active entries against {@code input}, then
     * merges overlapping ranges. Each regex match is deadline-protected to stop ReDoS.
     *
     * @param input the text to scan
     * @param activeEntries the active redaction entries
     * @param config the redaction config (used to resolve per-entry replacement text)
     * @param maxMatches cap on total matches to collect
     * @return sorted, merged list of {@link RedactionRange} instances
     */
    public static List<RedactionRange> collectAndMerge(
            String input, List<RedactEntry> activeEntries, RedactConfig config, int maxMatches) {
        List<RedactionRange> matches = new ArrayList<>(Math.min(maxMatches, 64));
        if (input == null || input.isEmpty() || activeEntries == null || config == null) {
            return matches;
        }
        long budget = budgetMillis(input.length());
        for (RedactEntry entry : activeEntries) {
            Pattern p = entry.getCompiledPattern();
            if (p == null) {
                continue;
            }
            String replacement = config.getReplacementForEntry(entry);
            try {
                Matcher m = p.matcher(RegexDeadline.wrap(input, budget));
                while (m.find()) {
                    int start = m.start();
                    int end = m.end();
                    if (end <= start) {
                        continue;
                    }
                    // More matches than the limit would leave secrets in clear text.
                    if (matches.size() >= maxMatches) {
                        return withholdAll(input);
                    }
                    int rangeStart = preservePrefix(input, m, start, end);
                    matches.add(new RedactionRange(rangeStart, end, replacement));
                }
            } catch (RuntimeException | StackOverflowError e) {
                // A rule that cannot finish can miss a secret. Withhold the full text.
                LOGGER.warn(
                        "Redaction rule '{}' did not finish; content withheld: {}",
                        entry.getName(),
                        e.getClass().getSimpleName());
                return withholdAll(input);
            }
        }
        if (matches.isEmpty()) {
            return matches;
        }
        // Sort by start ascending; ties broken by longer span first so wider ranges win
        matches.sort(
                (a, b) -> {
                    int cmp = Integer.compare(a.start(), b.start());
                    return (cmp != 0) ? cmp : Integer.compare(b.end(), a.end());
                });
        // Merge only true overlaps; adjacent spans stay separate so independent secrets get their
        // own replacements.
        List<RedactionRange> merged = new ArrayList<>(matches.size());
        for (RedactionRange match : matches) {
            if (merged.isEmpty()) {
                merged.add(match);
                continue;
            }
            RedactionRange last = merged.get(merged.size() - 1);
            if (match.start() < last.end()) {
                String bestReplacement =
                        (match.end() > last.end()) ? match.replacement() : last.replacement();
                merged.set(
                        merged.size() - 1,
                        new RedactionRange(
                                last.start(), Math.max(last.end(), match.end()), bestReplacement));
            } else {
                merged.add(match);
            }
        }
        return merged;
    }

    /**
     * Computes the effective start of the redacted span by preserving contiguous leading capture
     * groups that begin at the match start (and do not cover the whole match). Any whitespace
     * immediately after the preserved prefix is kept as part of the prefix as well.
     */
    private static int preservePrefix(String input, Matcher m, int matchStart, int matchEnd) {
        int prefixEnd = matchStart;
        int groups = m.groupCount();
        for (int g = 1; g <= groups; g++) {
            int gs;
            int ge;
            try {
                gs = m.start(g);
                ge = m.end(g);
            } catch (Exception e) {
                break;
            }
            if (gs < 0 || ge <= gs) {
                break;
            }
            if (gs == prefixEnd && ge < matchEnd) {
                prefixEnd = ge;
            } else {
                break;
            }
        }
        if (prefixEnd == matchStart) {
            return matchStart;
        }
        while (prefixEnd < matchEnd && Character.isWhitespace(input.charAt(prefixEnd))) {
            prefixEnd++;
        }
        return prefixEnd >= matchEnd ? matchStart : prefixEnd;
    }
}
