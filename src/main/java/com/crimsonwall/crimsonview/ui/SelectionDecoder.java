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

/**
 * Utility class for decoding selected text (JWT, Base64, URL-encoded strings).
 */
public final class SelectionDecoder {

    private SelectionDecoder() {}

    /**
     * Decodes a JWT token, returning the header and payload as pretty-printed JSON.
     *
     * @param token the JWT token string
     * @return formatted header + payload, or an error message
     */
    public static String decodeJwt(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length < 2) {
                return "Invalid JWT: expected at least 2 parts separated by dots";
            }

            Base64.Decoder decoder = Base64.getUrlDecoder();
            StringBuilder result = new StringBuilder();

            // Header
            result.append("=== JWT Header ===\n");
            String headerJson = new String(decoder.decode(parts[0]), StandardCharsets.UTF_8);
            result.append(BodyBeautifier.prettyPrintJson(headerJson));

            // Payload
            result.append("\n=== JWT Payload ===\n");
            String payloadJson = new String(decoder.decode(parts[1]), StandardCharsets.UTF_8);
            result.append(BodyBeautifier.prettyPrintJson(payloadJson));

            return result.toString();
        } catch (Exception e) {
            return "JWT decode failed: " + e.getMessage();
        }
    }

    /**
     * Decodes a Base64-encoded string. If the result looks like JSON, it is pretty-printed.
     *
     * @param text the Base64-encoded text
     * @return the decoded string, or an error message
     */
    public static String decodeBase64(String text) {
        try {
            byte[] decoded = Base64.getDecoder().decode(text.trim());
            String result = new String(decoded, StandardCharsets.UTF_8);
            if (result.trim().startsWith("{") || result.trim().startsWith("[")) {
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
            return URLDecoder.decode(text, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "URL decode failed: " + e.getMessage();
        }
    }
}
