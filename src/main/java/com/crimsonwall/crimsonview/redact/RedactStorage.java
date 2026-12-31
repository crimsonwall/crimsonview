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

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.configuration.ConfigurationException;
import org.apache.commons.configuration.HierarchicalConfiguration;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.parosproxy.paros.Constant;
import org.zaproxy.zap.utils.ZapXmlConfiguration;

/**
 * Persists and loads {@link RedactEntry} rules to/from an XML file under the ZAP home directory.
 *
 * <p>Rules are stored as attributes on {@code <rule>} elements within the root element. A set of
 * sensible default rules covering common credential patterns is provided via {@link
 * #createDefaults()}.
 */
public class RedactStorage {

    private static final Logger LOGGER = LogManager.getLogger(RedactStorage.class);

    private static final String CONFIG_DIR = "crimsonhttp";
    private static final String CONFIG_FILE = "redact-rules.xml";

    private final File configFile;

    /**
     * Constructs storage pointing to {@code <ZAP_HOME>/crimsonhttp/redact-rules.xml}.
     */
    public RedactStorage() {
        File dir = new File(Constant.getZapHome(), CONFIG_DIR);
        this.configFile = new File(dir, CONFIG_FILE);
    }

    /**
     * Loads all stored redaction rules from disk.
     *
     * @return list of loaded {@link RedactEntry} objects, or an empty list if the file does not
     *     exist or cannot be read
     */
    public List<RedactEntry> load() {
        if (!configFile.exists()) {
            return new ArrayList<>();
        }
        try {
            return readEntriesFromConfig(new ZapXmlConfiguration(configFile));
        } catch (ConfigurationException e) {
            LOGGER.warn(
                    "Failed to load redact rules from {}. A copy is kept with the suffix .bad",
                    configFile.getAbsolutePath(),
                    e);
            keepBadFile();
            return new ArrayList<>();
        }
    }

    /** Returns true when the rules file exists. */
    boolean exists() {
        return configFile.exists();
    }

    /** Copies a rules file that cannot be read, so that the user can repair it. */
    private void keepBadFile() {
        try {
            java.nio.file.Files.copy(
                    configFile.toPath(),
                    configFile.toPath().resolveSibling(configFile.getName() + ".bad"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException e) {
            LOGGER.warn("Cannot copy the bad rules file", e);
        }
    }

    /**
     * Saves the given list of redaction rules to disk, overwriting any existing file.
     *
     * @param entries the rules to persist
     */
    public synchronized void save(List<RedactEntry> entries) {
        try {
            File dir = configFile.getParentFile();
            if (dir != null) {
                dir.mkdirs();
            }
            ZapXmlConfiguration config = new ZapXmlConfiguration();
            config.setRootElementName("redact-rules");
            writeEntriesToConfig(entries, config);
            writeAtomically(config, configFile);
        } catch (ConfigurationException | java.io.IOException e) {
            LOGGER.error("Failed to save redact rules to {}", configFile.getAbsolutePath(), e);
        }
    }

    /**
     * Saves the given list of redaction rules to an arbitrary file, using the same XML format as
     * {@link #save(List)}.
     *
     * @param entries the rules to persist
     * @param file    the target file
     * @throws ConfigurationException if the file cannot be written
     */
    public static void saveToFile(List<RedactEntry> entries, File file) throws ConfigurationException {
        ZapXmlConfiguration config = new ZapXmlConfiguration();
        config.setRootElementName("redact-rules");
        writeEntriesToConfig(entries, config);
        try {
            writeAtomically(config, file);
        } catch (java.io.IOException e) {
            throw new ConfigurationException(e);
        }
    }

    private static void writeAtomically(ZapXmlConfiguration config, File file)
            throws ConfigurationException, java.io.IOException {
        File dir = file.getAbsoluteFile().getParentFile();
        if (dir != null) {
            dir.mkdirs();
        }
        File tmp = File.createTempFile(file.getName(), ".tmp", dir);
        try {
            config.save(tmp);
            try {
                java.nio.file.Files.move(
                        tmp.toPath(),
                        file.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                java.nio.file.Files.move(
                        tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            if (tmp.exists()) {
                tmp.delete();
            }
        }
    }

    private static final long MAX_IMPORT_FILE_BYTES = 5L * 1024 * 1024;
    private static final int MAX_IMPORT_RULES = 200;

    /**
     * Loads redaction rules from an arbitrary file, using the same XML format as {@link #load()}.
     * Rejects oversized files and DTD/entity declarations before parsing.
     *
     * @param file the source file
     * @return list of loaded {@link RedactEntry} objects
     * @throws ConfigurationException if the file cannot be read or parsed
     */
    public static List<RedactEntry> loadFromFile(File file) throws ConfigurationException {
        if (!file.isFile()) {
            throw new ConfigurationException("File does not exist: " + file);
        }
        if (file.length() > MAX_IMPORT_FILE_BYTES) {
            throw new ConfigurationException("File is too large (max 5 MB)");
        }
        try {
            String preview =
                    new String(
                            java.nio.file.Files.readAllBytes(file.toPath()),
                            java.nio.charset.StandardCharsets.UTF_8);
            String upper = preview.toUpperCase(java.util.Locale.ROOT);
            if (upper.contains("<!DOCTYPE") || upper.contains("<!ENTITY")) {
                throw new ConfigurationException("DTD/ENTITY declarations are not allowed");
            }
            List<RedactEntry> entries = readEntriesFromConfig(new ZapXmlConfiguration(file));
            if (entries.size() > MAX_IMPORT_RULES) {
                throw new ConfigurationException(
                        "Too many rules (" + entries.size() + ", max " + MAX_IMPORT_RULES + ")");
            }
            return entries;
        } catch (java.io.IOException e) {
            throw new ConfigurationException(e);
        }
    }

    /**
     * Writes the given entries as {@code <rule>} elements into the supplied configuration.
     */
    private static void writeEntriesToConfig(List<RedactEntry> entries, ZapXmlConfiguration config) {
        for (int i = 0; i < entries.size(); i++) {
            RedactEntry entry = entries.get(i);
            String key = "rule(" + i + ")";
            config.setProperty(key + "[@name]", entry.getName());
            config.setProperty(key + "[@pattern]", entry.getPattern());
            config.setProperty(key + "[@enabled]", Boolean.valueOf(entry.isEnabled()));
            String replacement = entry.getReplacement();
            if (replacement != null && !replacement.isEmpty()) {
                config.setProperty(key + "[@replacement]", replacement);
            }
        }
    }

    /**
     * Reads all {@code <rule>} elements from the supplied configuration.
     */
    private static List<RedactEntry> readEntriesFromConfig(ZapXmlConfiguration config) {
        List<HierarchicalConfiguration> rules = config.configurationsAt("rule");
        List<RedactEntry> entries = new ArrayList<>();
        for (HierarchicalConfiguration rule : rules) {
            String name = rule.getString("[@name]", "");
            String pattern = rule.getString("[@pattern]", "");
            boolean enabled = rule.getBoolean("[@enabled]", true);
            String replacement = rule.getString("[@replacement]", null);
            entries.add(new RedactEntry(name, pattern, enabled, replacement));
        }
        return entries;
    }

    // The start of a rule that matches a secret name.
    private static final String SECRET_NAME =
            "(?<![\\w.-])[\\w.-]{0,64}?(?:password|passwd|pwd|secret|token|session|api[_-]?key"
                    + "|access[_-]?key|private[_-]?key|client[_-]?key|auth[_-]?key|credential|(?<![a-z])(?:auth|pass)(?![a-z]))[\\w.-]{0,64}+";

    // Default patterns of earlier releases. They miss common secrets.
    private static final java.util.Map<String, java.util.Set<String>> OLD_DEFAULTS =
            java.util.Map.of(
                    "Authorization Header",
                    java.util.Set.of(
                            "(?i)(Authorization\\s*:\\s*)(Basic|Bearer|Digest|Negotiate|NTLM)\\s+\\S+"),
                    "Proxy-Authorization Header",
                    java.util.Set.of(
                            "(?i)(Proxy-Authorization\\s*:\\s*)(Basic|Bearer|Digest|Negotiate|NTLM)\\s+\\S+"),
                    "JWT Token",
                    java.util.Set.of(
                            "ey[A-Za-z0-9_-]{10,}\\.ey[A-Za-z0-9/\\\\_-]{10,}\\.[A-Za-z0-9/\\\\_-]*"),
                    "Generic Secret Assignment",
                    java.util.Set.of(
                            "(?i)((?:\"?\\b(?:password|secret|apikey|api_key|refresh_token|access_token|token|auth)\\b\"?\\s*[=:]\\s*)['\"]?)[A-Za-z0-9_\\-./+=]{8,}",
                            "(?i)((?<![\\w.-])[\\w.-]{0,64}?(?:password|passwd|pwd|secret|token|session|api[_-]?key|access[_-]?key|private[_-]?key|client[_-]?key|auth[_-]?key|credential|(?<![a-z])auth(?![a-z]))[\\w.-]{0,64}+[\"']?[ \\t]*[=:][ \\t]*)(?![\\s\"'{\\[])[^\\s\"'&;<]{3,}[^\\s\"'&;<,}\\]]"),
                    "Access Token in URL",
                    java.util.Set.of(
                            "(?i)((?:access_token|api_key)\\s*[=:]\\s*['\"]?)[A-Za-z0-9_\\-./+=]{8,}"),
                    "Quoted Secret Assignment",
                    java.util.Set.of(
                            "(?i)((?<![\\w.-])[\\w.-]{0,64}?(?:password|passwd|pwd|secret|token|session|api[_-]?key|access[_-]?key|private[_-]?key|client[_-]?key|auth[_-]?key|credential|(?<![a-z])auth(?![a-z]))[\\w.-]{0,64}+[\"']?[ \\t]*[=:][ \\t]*[\"'])(?:(?<=\")(?=[^\"\\r\\n])[^\"\\\\\\r\\n]*+(?:\\\\.[^\"\\\\\\r\\n]*+)*+|(?<=')(?=[^'\\r\\n])[^'\\\\\\r\\n]*+(?:\\\\.[^'\\\\\\r\\n]*+)*+)"));

    /**
     * Replaces old default patterns with the current ones. A rule that the user changed stays.
     * New default rules are added only when an old default rule was found.
     *
     * @param entries the stored rules; this method changes the list
     * @return true when a rule changed
     */
    static boolean upgradeDefaults(List<RedactEntry> entries) {
        List<RedactEntry> current = createDefaults();
        boolean changed = false;
        for (RedactEntry entry : entries) {
            java.util.Set<String> old = OLD_DEFAULTS.get(entry.getName());
            if (old == null || !old.contains(entry.getPattern())) {
                continue;
            }
            for (RedactEntry replacement : current) {
                if (replacement.getName().equals(entry.getName())) {
                    entry.setPattern(replacement.getPattern());
                    changed = true;
                }
            }
        }
        if (changed) {
            java.util.Set<String> names = new java.util.HashSet<>();
            entries.forEach(e -> names.add(e.getName()));
            current.stream().filter(e -> !names.contains(e.getName())).forEach(entries::add);
        }
        return changed;
    }

    /**
     * Creates a default set of redaction rules covering common credential and token patterns.
     *
     * @return list of default {@link RedactEntry} rules
     */
    public static List<RedactEntry> createDefaults() {
        List<RedactEntry> defaults = new ArrayList<>();
        defaults.add(
                new RedactEntry(
                        "Email Address",
                        "[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}",
                        false));
        defaults.add(
                new RedactEntry(
                        "Authorization Header",
                        "(?i)(Authorization[ \\t]*:[ \\t]*)((?:Basic|Bearer|Digest|Negotiate|NTLM|Token|ApiKey|Api-Key|Key|OAuth|Hawk|Splunk|SharedKey|AWS4-HMAC-SHA256|AWS)[ \\t]+)?[^\\r\\n]+",
                        true));
        defaults.add(
                new RedactEntry(
                        "Cookie Header", "(?i)(Cookie\\s*:\\s*)[^\\r\\n]+", true));
        defaults.add(
                new RedactEntry(
                        "Set-Cookie Header",
                        "(?i)(Set-Cookie\\s*:\\s*\\S+?\\s*=\\s*)[^\\r\\n;]+",
                        true));
        defaults.add(
                new RedactEntry(
                        "WWW-Authenticate Header",
                        "(?i)(WWW-Authenticate\\s*:\\s*)(\\S+\\s+realm=)\\S+(?:,?\\s*[a-z][-a-z]*=\\S+)*",
                        true));
        defaults.add(
                new RedactEntry(
                        "Proxy-Authorization Header",
                        "(?i)(Proxy-Authorization[ \\t]*:[ \\t]*)((?:Basic|Bearer|Digest|Negotiate|NTLM|Token|ApiKey|Api-Key|Key|OAuth|Hawk|Splunk|SharedKey|AWS4-HMAC-SHA256|AWS)[ \\t]+)?[^\\r\\n]+",
                        true));
        defaults.add(
                new RedactEntry(
                        "X-API-Key Header", "(?i)(X-Api-Key\\s*:\\s*)\\S+", true));
        defaults.add(
                new RedactEntry(
                        "Bearer Token",
                        "(?i)(Bearer\\s+)[A-Za-z0-9\\-._~+/]+=*",
                        true));
        defaults.add(
                new RedactEntry(
                        "Basic Auth Credentials",
                        "(?i)(Basic\\s+)[A-Za-z0-9+/]+=*",
                        true));
        defaults.add(
                new RedactEntry(
                        "JWT Token",
                        "ey[A-Za-z0-9_-]{10,}+\\.ey[A-Za-z0-9/\\\\_-]{10,}+\\.[A-Za-z0-9/\\\\_-]*+",
                        true));
        defaults.add(
                new RedactEntry(
                        "AWS Access Key",
                        "(?:A3T[A-Z0-9]|AKIA|ASIA|ABIA|ACCA)[A-Z2-7]{16}",
                        true));
        defaults.add(
                new RedactEntry(
                        "AWS Secret Key",
                        "(?i)(aws_secret_access_key\\s*[=:]\\s*)[A-Za-z0-9/+=]{40}",
                        true));
        defaults.add(new RedactEntry("GCP API Key", "AIza[\\w-]{35}", true));
        defaults.add(
                new RedactEntry(
                        "GitHub PAT",
                        "(?:ghp_[0-9a-zA-Z]{36}|github_pat_[0-9a-zA-Z_]{20,}|gh[ousr]_[0-9a-zA-Z]{36})",
                        true));
        defaults.add(new RedactEntry("GitLab PAT", "glpat-[0-9a-zA-Z\\-]{20}", true));
        defaults.add(new RedactEntry("Slack Token", "xox[bpars]-[0-9a-zA-Z-]+", true));
        defaults.add(
                new RedactEntry(
                        "Stripe Secret Key",
                        "(?:sk|rk)_(?:test|live)_[a-zA-Z0-9]{10,99}",
                        true));
        defaults.add(
                new RedactEntry(
                        "Private Key Header",
                        "-----BEGIN[ A-Z0-9_-]{0,100}PRIVATE KEY[^-]*-----[\\s\\S]*?-----END[^-]*-----",
                        true));
        defaults.add(
                new RedactEntry(
                        "Generic Secret Assignment",
                        "(?i)((?<![\\w.-])[\\w.-]{0,64}?(?:password|passwd|pwd|secret|token|session|api[_-]?key|access[_-]?key|private[_-]?key|client[_-]?key|auth[_-]?key|credential|(?<![a-z])(?:auth|pass)(?![a-z]))[\\w.-]{0,64}+[\"']?[ \\t]*(?:[=:]|%3D)[ \\t]*)(?![\\s\"'{\\[])[^\\s\"'&;<]{3,}[^\\s\"'&;<,}\\]]",
                        true));
        defaults.add(
                new RedactEntry(
                        "Access Token in URL",
                        "(?i)((?:access_token|api_key)\\s*[=:]\\s*['\"]?)[^&#\\s\"']{8,}",
                        true));
        defaults.add(
                new RedactEntry(
                        "Azure SAS Token",
                        "(?i)\\b((?:sv|st|se|sr|sp|sig)=)[A-Za-z0-9%\\-_.]+",
                        true));
        defaults.add(
                new RedactEntry(
                        "Google OAuth Refresh Token",
                        "1//[0-9A-Za-z\\-]{30,}",
                        true));
        defaults.add(
                new RedactEntry(
                        "X-CSRF-Token Header",
                        "(?i)(X-CSRF-Token\\s*:\\s*)\\S+",
                        true));
        defaults.add(
                new RedactEntry(
                        "X-XSRF-Token Header",
                        "(?i)(X-XSRF-Token\\s*:\\s*)\\S+",
                        true));
        defaults.add(
                new RedactEntry(
                        "Session ID Header Variant",
                        "(?i)(Session-?ID\\s*:\\s*)\\S+",
                        true));
        defaults.add(
                new RedactEntry(
                        "Credit Card Number",
                        "\\b[0-9]{4}[\\s\\-]?[0-9]{4}[\\s\\-]?[0-9]{4}[\\s\\-]?[0-9]{4}\\b",
                        false));
        defaults.add(
                new RedactEntry(
                        "IBAN",
                        "\\b[A-Z]{2}[0-9]{2}[A-Z0-9]{4}[0-9]{7}(?:[A-Z0-9]?){0,16}\\b",
                        false));
        defaults.add(
                new RedactEntry(
                        "Google API OAuth Token",
                        "ya29\\.[0-9A-Za-z\\-_]+",
                        true));
        defaults.add(
                new RedactEntry(
                        "Quoted Secret Assignment",
                        "(?i)((?<![\\w.-])[\\w.-]{0,64}?(?:password|passwd|pwd|secret|token|session|api[_-]?key|access[_-]?key|private[_-]?key|client[_-]?key|auth[_-]?key|credential|(?<![a-z])(?:auth|pass)(?![a-z]))[\\w.-]{0,64}+[\"']?[ \\t]*[=:][ \\t]*[\"'])(?:(?<=\")(?=[^\"\\r\\n])[^\"\\\\\\r\\n]*+(?:\\\\.[^\"\\\\\\r\\n]*+)*+|(?<=')(?=[^'\\r\\n])[^'\\\\\\r\\n]*+(?:\\\\.[^'\\\\\\r\\n]*+)*+)",
                        true));
        defaults.add(
                new RedactEntry(
                        "JSON Authorization Value",
                        "(?i)(\"(?:proxy-)?authorization\"\\s*:\\s*\")[^\"\\r\\n]+",
                        true));
        defaults.add(
                new RedactEntry(
                        "XML Secret Element",
                        "(?i)(<[\\w.:-]{0,40}?(?:password|passwd|pwd|secret|token|apikey|api_key|sessionid)[\\w.-]{0,40}+(?:\\s[^<>]{0,200})?>(?:<!\\[CDATA\\[)?)(?=\\s*+[^\\s<])[^<]+",
                        true));
        defaults.add(
                new RedactEntry(
                        "Multipart Secret Part",
                        "(?i)(Content-Disposition:[^\\r\\n]{0,200}?name=\"[^\"\\r\\n]{0,60}?(?:password|passwd|pwd|secret|token|api_?key|session)[^\\r\\n]{0,200}+(?:\\r?\\n[^\\r\\n]{1,200}+){0,4}?\\r?\\n\\r?\\n)[^\\r\\n]+",
                        true));
        defaults.add(
                new RedactEntry(
                        "URL User Info",
                        "(?i)((?<![a-z0-9+.-])[a-z][a-z0-9+.-]{0,20}://)[^/\\s:@\"'<>]{0,200}:[^/\\s@\"'<>]{1,200}(?=@)",
                        true));
        defaults.add(
                new RedactEntry(
                        "Secret URL Parameter",
                        "(?im)((?:[?&]|^)(?:[\\w-]{0,30}?(?:signature|token|secret|password)|code|sig|key|pwd|passwd|apikey|api_key|sessionid)=)[^&#\\s\"']+",
                        true));
        // A JSON document inside a JSON string has a backslash before each quote.
        defaults.add(
                new RedactEntry(
                        "Escaped Secret Assignment",
                        "(?i)(" + SECRET_NAME + "(\\\\++)[\"'][ \\t]*[=:][ \\t]*\\[?[ \\t]*\\2[\"'])(?:(?!(?<!\\\\)\\2[\"'])[^\r\n])++",
                        true));
        defaults.add(
                new RedactEntry(
                        "Secret Array Value",
                        "(?i)(" + SECRET_NAME + "[\"']?[ \\t]*[=:]\\s*\\[)(?:\\s*+(?:\"[^\"\\\\]*+(?:\\\\.[^\"\\\\]*+)*+\"|[^\"\\]\\[{}]++))++",
                        true));
        // A form or log value can contain spaces. Hide the text up to the next delimiter.
        defaults.add(
                new RedactEntry(
                        "Password With Spaces",
                        "(?i)((?<![\\w.-])[\\w.-]{0,64}?(?:password|passwd|pwd)[\\w.-]{0,64}+=)(?![\\s\"'{\\[])[^&;\"'<\r\n]+",
                        true));
        return defaults;
    }
}
