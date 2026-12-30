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

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utility class for decoding selected text (JWT, Base64, URL-encoded strings).
 */
public final class SelectionDecoder {

    /** Matches the JWT {@code exp} claim (a JSON number) so its remaining validity can be annotated. */
    private static final Pattern EXP_CLAIM =
            Pattern.compile("\"exp\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?)");

    private static final Pattern BEARER_PREFIX =
            Pattern.compile("(?is)^\\s*(?:authorization\\s*:\\s*)?bearer\\s+");

    private static final Pattern BASIC_PREFIX = Pattern.compile("(?is)^\\s*basic\\s+");

    private SelectionDecoder() {}

    /**
     * Decodes a JWT token, returning the header and payload as pretty-printed JSON.
     *
     * @param token the JWT token string
     * @return formatted header + payload, or an error message
     */
    public static String decodeJwt(String token) {
        try {
            if (token == null) {
                return "Invalid JWT: no token selected";
            }
            String trimmed = token.trim();
            if ((trimmed.startsWith("\"") && trimmed.endsWith("\""))
                    || (trimmed.startsWith("'") && trimmed.endsWith("'"))) {
                trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
            }
            Matcher prefix = BEARER_PREFIX.matcher(trimmed);
            if (prefix.find()) {
                trimmed = trimmed.substring(prefix.end()).trim();
            }

            String[] parts = trimmed.split("\\.", -1);
            if (parts.length == 5) {
                return "JWE tokens (5 parts) are encrypted and cannot be decoded without the key";
            }
            if (parts.length != 3 || parts[0].isEmpty() || parts[1].isEmpty()) {
                return "Invalid JWT: expected 3 dot-separated parts (header.payload.signature)";
            }

            StringBuilder result = new StringBuilder();

            // Header
            result.append("=== JWT Header ===\n");
            String headerJson =
                    new String(decodeBase64Url(parts[0]), StandardCharsets.UTF_8);
            result.append(BodyBeautifier.prettyPrintJson(headerJson));

            // Payload
            result.append("\n=== JWT Payload ===\n");
            String payloadJson =
                    new String(decodeBase64Url(parts[1]), StandardCharsets.UTF_8);
            result.append(annotateExpiry(BodyBeautifier.prettyPrintJson(payloadJson)));

            if (!parts[2].isEmpty()) {
                result.append("\n\n=== Signature ===\n")
                        .append("(not verified; ")
                        .append(parts[2].length())
                        .append(" base64url characters)");
            }

            return result.toString();
        } catch (Exception e) {
            return "JWT decode failed: " + e.getMessage();
        }
    }

    private static byte[] decodeBase64Url(String value) {
        String cleaned = value.replaceAll("\\s+", "");
        int pad = (4 - (cleaned.length() % 4)) % 4;
        cleaned = cleaned + "=".repeat(pad);
        return Base64.getUrlDecoder().decode(cleaned);
    }

    /**
     * Annotates the {@code exp} claim in a pretty-printed JWT payload with the token's remaining
     * validity (days/hours/minutes) in brackets, placed inline right after the value.
     */
    private static String annotateExpiry(String prettyPayload) {
        Matcher m = EXP_CLAIM.matcher(prettyPayload);
        if (!m.find()) {
            return prettyPayload;
        }
        long expSeconds;
        try {
            expSeconds = Math.round(Double.parseDouble(m.group(1)));
        } catch (NumberFormatException e) {
            return prettyPayload;
        }
        return new StringBuilder(prettyPayload)
                .insert(m.end(), formatValidity(expSeconds))
                .toString();
    }

    /**
     * Formats the remaining validity of a token whose expiry is the given Unix-seconds timestamp,
     * as a bracketed {@code days/hours/minutes} duration relative to the current time.
     */
    private static String formatValidity(long expSeconds) {
        long delta = expSeconds - System.currentTimeMillis() / 1000L;
        boolean expired = delta <= 0;
        long abs = Math.abs(delta);
        long days = abs / 86_400L;
        long hours = (abs % 86_400L) / 3_600L;
        long minutes = (abs % 3_600L) / 60L;
        String duration =
                (days > 0)
                        ? days + "d " + hours + "h " + minutes + "m"
                        : (hours > 0 ? hours + "h " + minutes + "m" : minutes + "m");
        return expired ? "  (expired " + duration + " ago)" : "  (valid for " + duration + ")";
    }

    /**
     * Decodes a Base64-encoded string (standard or URL-safe). If the result looks like JSON, it is
     * pretty-printed.
     *
     * @param text the Base64-encoded text
     * @return the decoded string, or an error message
     */
    public static String decodeBase64(String text) {
        try {
            if (text == null) {
                return "Base64 decode failed: no input";
            }
            String trimmed = text.trim();
            Matcher prefix = BASIC_PREFIX.matcher(trimmed);
            if (prefix.find()) {
                trimmed = trimmed.substring(prefix.end());
            }
            trimmed = trimmed.replaceAll("\\s+", "");
            if (trimmed.isEmpty()) {
                return "Base64 decode failed: no input";
            }
            byte[] decoded;
            try {
                decoded = Base64.getDecoder().decode(trimmed);
            } catch (IllegalArgumentException standardFailure) {
                String urlSafe = trimmed.replace('-', '+').replace('_', '/');
                int pad = (4 - (urlSafe.length() % 4)) % 4;
                urlSafe = urlSafe + "=".repeat(pad);
                decoded = Base64.getDecoder().decode(urlSafe);
            }
            String result = new String(decoded, StandardCharsets.UTF_8);
            String stripped = result.trim();
            if (stripped.startsWith("{") || stripped.startsWith("[")) {
                return BodyBeautifier.prettyPrintJson(result);
            }
            return result;
        } catch (Exception e) {
            return "Base64 decode failed: " + e.getMessage();
        }
    }

    /**
     * URL-decodes a string using UTF-8.
     *
     * @param text the URL-encoded text
     * @return the decoded string, or an error message
     */
    public static String decodeUrl(String text) {
        try {
            if (text == null) {
                return "URL decode failed: no input";
            }
            return URLDecoder.decode(text, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "URL decode failed: " + e.getMessage();
        }
    }
}
