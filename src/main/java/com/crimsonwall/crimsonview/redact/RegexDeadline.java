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

import java.util.concurrent.TimeUnit;

/**
 * Deadline-aware {@link CharSequence} used to abort pathological regular expressions.
 *
 * <p>Java's regex engine is not interruptible, so a timed-out {@code Matcher.find()} cannot be
 * stopped from another thread. Returning this wrapper to the matcher makes the engine call
 * {@link #charAt(int)}, where the deadline is checked; throwing from there aborts matching cleanly.
 */
public final class RegexDeadline {

    private RegexDeadline() {}

    /** Thrown from {@link DeadlineCharSequence} when a regex exceeds its time budget. */
    public static final class TimeoutException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        TimeoutException() {
            super("Regex matching exceeded deadline", null, false, false);
        }
    }

    /**
     * Wraps a character sequence with an absolute deadline.
     */
    public static final class DeadlineCharSequence implements CharSequence {
        private final CharSequence delegate;
        private final long deadlineNanos;
        private int calls;

        private DeadlineCharSequence(CharSequence delegate, long deadlineNanos) {
            this.delegate = delegate;
            this.deadlineNanos = deadlineNanos;
        }

        @Override
        public int length() {
            return delegate.length();
        }

        @Override
        public char charAt(int index) {
            if (((++calls) & 0xFF) == 0 && System.nanoTime() > deadlineNanos) {
                throw new TimeoutException();
            }
            return delegate.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new DeadlineCharSequence(delegate.subSequence(start, end), deadlineNanos);
        }

        @Override
        public String toString() {
            return delegate.toString();
        }
    }

    /**
     * Wraps {@code input} with a relative timeout in milliseconds.
     */
    public static CharSequence wrap(CharSequence input, long timeoutMs) {
        return new DeadlineCharSequence(
                input, System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs));
    }
}
