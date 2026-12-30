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
package com.crimsonwall.crimsonview.redact;

import java.util.regex.Pattern;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * A single redaction rule consisting of a display name, a regex pattern, an enabled flag, and an
 * optional per-rule replacement label.
 *
 * <p>The compiled {@link Pattern} is cached lazily and invalidated whenever the pattern string
 * changes. Returns {@code null} from {@link #getCompiledPattern()} if the pattern is empty, too
 * long, or invalid.
 */
public class RedactEntry {

    private static final Logger LOGGER = LogManager.getLogger(RedactEntry.class);

    /** Maximum allowed regex pattern length. */
    public static final int MAX_PATTERN_LENGTH = 500;

    /** Timeout in milliseconds for regex matching to prevent ReDoS. */
    public static final long MATCH_TIMEOUT_MS = 100;

    private volatile String name;
    private volatile String pattern;
    private volatile boolean enabled;
    private volatile String replacement;

    /** Cached compiled pattern; volatile so reads are always fresh across threads. */
    private volatile transient Pattern compiledPattern;

    /** Creates a default enabled entry with empty name and pattern. */
    public RedactEntry() {
        this("", "", true, null);
    }

    /**
     * Creates a new redaction rule using the global replacement text.
     *
     * @param name human-readable display name for this rule
     * @param pattern Java regex pattern string; compiled lazily on first access
     * @param enabled whether this rule is active
     */
    public RedactEntry(String name, String pattern, boolean enabled) {
        this(name, pattern, enabled, null);
    }

    /**
     * Creates a new redaction rule with an optional per-rule replacement label.
     *
     * @param name human-readable display name for this rule
     * @param pattern Java regex pattern string; compiled lazily on first access
     * @param enabled whether this rule is active
     * @param replacement per-rule replacement text, or {@code null} to use the global default
     */
    public RedactEntry(String name, String pattern, boolean enabled, String replacement) {
        this.name = name;
        this.pattern = pattern;
        this.enabled = enabled;
        this.replacement = replacement;
    }

    /** Creates a deep copy of another rule. */
    public RedactEntry(RedactEntry other) {
        this(other.name, other.pattern, other.enabled, other.replacement);
        this.compiledPattern = other.compiledPattern;
    }

    /** @return the display name of this rule */
    public String getName() {
        return name;
    }

    /** @param name the new display name */
    public void setName(String name) {
        this.name = name;
    }

    /** @return the raw regex pattern string */
    public String getPattern() {
        return pattern;
    }

    /**
     * @param pattern the new regex pattern string; invalidates any cached compiled pattern.
     */
    public void setPattern(String pattern) {
        this.pattern = pattern;
        this.compiledPattern = null;
    }

    /** @return {@code true} if this rule is active */
    public boolean isEnabled() {
        return enabled;
    }

    /** @param enabled whether this rule should be active */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** @return the per-rule replacement text, or {@code null} to use the global default */
    public String getReplacement() {
        return replacement;
    }

    /** @param replacement per-rule replacement text, or {@code null} to use the global default */
    public void setReplacement(String replacement) {
        this.replacement = replacement;
    }

    /**
     * Returns why this rule currently cannot be compiled, or {@code null} when it is valid.
     */
    public String getValidationError() {
        String p = pattern;
        if (p == null || p.isEmpty()) {
            return "Pattern is empty";
        }
        if (p.length() > MAX_PATTERN_LENGTH) {
            return "Pattern exceeds " + MAX_PATTERN_LENGTH + " characters";
        }
        try {
            Pattern.compile(p);
            return null;
        } catch (Exception e) {
            return e.getMessage();
        }
    }

    /**
     * Returns the compiled {@link Pattern} for this rule, compiling it lazily on first access.
     *
     * @return the compiled pattern, or {@code null} if the pattern is empty or syntactically
     *     invalid
     */
    public Pattern getCompiledPattern() {
        Pattern cached = compiledPattern;
        if (cached != null) {
            return cached;
        }
        String p = pattern;
        if (p == null || p.isEmpty() || p.length() > MAX_PATTERN_LENGTH) {
            return null;
        }
        try {
            Pattern compiled = Pattern.compile(p);
            compiledPattern = compiled;
            return compiled;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Tests whether this pattern matches the given input with deadline protection.
     *
     * @param input the string to test
     * @return {@code true} if a match is found, {@code false} if no match or timeout
     */
    public boolean matchesWithTimeout(String input) {
        Pattern p = getCompiledPattern();
        if (p == null || input == null) {
            return false;
        }
        try {
            return p.matcher(RegexDeadline.wrap(input, MATCH_TIMEOUT_MS)).find();
        } catch (RegexDeadline.TimeoutException e) {
            LOGGER.warn("Regex timed out after {}ms for pattern: {}", MATCH_TIMEOUT_MS, pattern);
            return false;
        } catch (Exception e) {
            return false;
        }
    }
}
