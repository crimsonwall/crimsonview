# Changelog

All notable changes to CrimsonView will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Fixed

- Grey buttons have the colours of the panel also with the ZAP look (FlatLaf). They were white.
- Annotations and manual redactions of a saved session load again when you open the session.
- Marks of a "Save as" copy do not stay when you open the original again.
- Marks that you make after "Snapshot session" are saved.

## [1.0.7] - 2026-12-31

### Changed

- The add-on display name now reads "Crimson View" (a space after "Crimson") everywhere it is shown: menus, tabs, dialogs, help and the options title.

### Fixed
- The options page shows no HTML source and fits the options window.
- The annotation table connects to the database that is already open when ZAP starts.
- Manual redaction works on the raw text. A selection that contains a replacement hides the whole
  secret. It also hides copies that an automatic rule changed. An unknown selection withholds the pane.
- Default rules cover escaped JSON, `%3D` separators, `pass` names, secret arrays and password
  values with spaces. Unchanged 1.0.6 default rules are upgraded.
- "Copy as Markdown" redacts the status reason phrase.
- Stored rows load again for a pane that memory dropped. They do not load twice.
- XML comments and CDATA sections show redactions without marker characters.
- Manual redaction finds a selection that holds an earlier replacement, also when the same text
  matches elsewhere.
- Manual redaction finds a secret that the JSON formatter shows with other white space. It no
  longer withholds the pane for a secret array.
- HTML tags and unquoted values show redactions without marker characters. A cut body does not
  show a part of a marker.
- The renderer no longer keeps hidden body texts after a render.
- A large body gets more time for each redaction rule, at most five seconds.
- Undo and reset change memory and the database in one locked step.

## [1.0.6] - 2026-12-30

### Fixed
- A redaction rule that cannot finish now withholds the text instead of showing the secret.
- The screenshot caption uses the redacted request line. Status reason phrases are redacted.
- Default rules cover more secret names, symbols, XML, multipart, URL user info and any
  Authorization scheme. Unchanged old default rules are upgraded.
- Screenshot redaction is on by default for new installs and applies to "Copy current view".
- Manual redaction covers every copy of the selected text. It withholds the pane when the text
  cannot be found.
- A 0x01 byte in a body no longer freezes ZAP.
- "Copy as HTML" and annotated Markdown no longer mark all text as highlighted.
- "Persist Session" keeps annotations and manual redactions. The annotation table connects.
- Cut screenshots and cut HTML bodies show a note. XML with redactions is formatted.
- Large JSON renders without highlighting. The API render works without a display and loads
  stored redactions.
- A rules file that cannot be read is kept. cURL exports use `-g`. The API does not overwrite a
  named output file.

### Added
- ZAP API surface for scripted report evidence: `GET /JSON/crimsonview/action/renderScreenshot/` renders a history message (with the configured redaction and light/dark theme settings) to a PNG file without touching the GUI (`historyId` required, optional absolute `outputFile`; defaults to `<zap home>/crimsonhttp/screenshots/<id>.png`), plus a `lastRendered` view. Panel gains the off-screen `renderMessageScreenshotToFile` entry point.
- JWT decoder now annotates the `exp` claim with the token's remaining validity in brackets (e.g. `7d 2h 15m`), or how long ago it expired

## [1.0.5] - 2026-12-29

### Fixed
- Redaction now covers the full displayed body (removed the 100,000-character redaction cap that left the remainder unredacted)
- Manual redactions and annotations are included consistently in Markdown, HTML, cURL, screenshot, and API exports; request URIs are redacted in cURL/Markdown
- JSON and XML redaction rendering no longer leaves sentinel artefacts/control characters; capture-group prefixes are preserved
- Regex matching is deadline-protected and no longer blocks or wedges a single-thread executor
- Persistent annotations are written through on change, deleted on reset, and no longer wiped on re-render
- Layout orientation toggle works correctly and stops old divider timers
- Default pencil/highlight colours are opaque; screenshot font size setting is honoured
- Annotation/redaction anchors are validated and re-anchored after re-render
- API endpoint creates output directories, validates parameters, returns structured JSON responses, and runs Swing work on the EDT
- Screenshot layout/size fixes for vertical optimize-space, small max widths, truncated panes, caption overflow, and clipping notice
- Word-wrap editor kit fixed and applied on startup; zoom/wrap/theme settings persist immediately
- Copy-as-HTML now exposes an HTML clipboard flavour; search uses highlighter overlays and is not exported as annotations

### Added
- Redesigned toolbar with grouped controls, Select mode, undo/redo, theme toggle, Find toggle, zoom readout, and Export menu
- Find bar moved to content header with match counter, regex option, current-match highlight, Esc close, and search across both panes
- Options dialog split into tabs with validation, spinners, monospace/filterable rules table, rule edit dialog, enable/disable all, reset defaults, import summary, and timeout-safe tester
- Callout number badges rendered in viewer/screenshots/HTML; annotation/redaction anchoring with session persistence of labels/anchors
- Per-pane header metadata (method/URI, status/size), overwrite confirmation for screenshots, and help/about options tab
- Automated tests for redaction, rendering, anchoring, regex timeouts, and decoders

## [1.0.4-beta] - 2026-05-30

### Added
- Light mode toggle for main display: switch between light and dark color schemes for the request/response viewer
- "Use light mode" checkbox in plugin options (disabled by default)
- Light mode uses the same color palette as screenshot light mode for consistency
- Dynamic UI color updates when toggling between light and dark modes

## [1.0.3-beta] - 2026-05-16

### Added
- Manual redaction: click-to-redact individual occurrences of selected text

## [1.0.2-beta] - 2026-05-16

### Added
- Pencil annotation mode: underline and color selected text
- Highlighter annotation mode: apply background highlight to selected text
- Annotation color picker button on the toolbar
- Reset annotations button to clear all annotations for the current message
- Annotations are stored per message and restored when navigating back
- Annotations are included in screenshots, copy current view, and markdown export
- Copy current view: captures exactly what is visible in both panes (including scroll position) using screenshot rendering settings (light mode support)
- Configurable pencil annotation color for screenshots (default: lime green)
- Configurable highlight annotation color for screenshots (default: yellow)
- Screenshot annotation color settings in plugin options dialog
- Annotation toolbar color persisted across sessions
- Dark themed toolbar and status bar with styled section labels
- Additional regular expressions for redaction rules (enhanced sensitive data detection)
- Enhanced redaction feature with configurable rules and patterns for preparing document-ready screenshots

### Fixed
- Text wrapping issues in message display
- Copy current view now uses screenshot renderer (respects light mode setting) instead of painting dark live panes
- Markdown export now produces pandoc-compatible output (removed HTML inside code fences)

## [1.0.1] - 2026-05-09

### Added
- Configurable screenshot max width (200–4096 px, default 1000 px), replacing the previous hardcoded 1200 px limit
- Option to truncate long lines in screenshots instead of wrapping them

## [1.0.0-beta] - 2026-04-24

### Added
- Initial release of CrimsonView for ZAP
- Beautiful syntax-highlighted HTTP request/response viewer
- Color-coded headers and status codes (2xx/3xx/4xx/5xx)
- Automatic JSON and XML pretty-printing
- Horizontal and vertical layout modes with resizable divider
- Persistent layout and divider position preferences
- 18 built-in redaction rules for sensitive data patterns:
  - Authorization headers (Bearer, Basic, Digest, Negotiate, NTLM)
  - Cookie and Set-Cookie headers
  - WWW-Authenticate and Proxy-Authorization headers
  - X-API-Key headers
  - Bearer tokens and JWT tokens
  - AWS access/secret keys
  - GCP API keys
  - GitHub/GitLab personal access tokens
  - Slack tokens
  - Stripe secret keys
  - Private key blocks
  - Generic password/secret assignments
- Custom regex pattern support for redaction rules
- Redaction rules management UI in ZAP options
- Copy as Markdown (formatted for pentest reports)
- Copy as cURL command (with redaction support)
- Screenshot capture (single pane or both panes)
- Screenshot light/dark mode option
- Screenshot space optimization option
- Screenshot redaction toggle
- Screenshot save to file with directory persistence
- Screenshot copy to clipboard
- Integration with ZAP's Request Editor for resend functionality
- ZAP 2.17.0+ compatibility

### Fixed
- Initial release - no prior issues

[1.0.0-beta]: https://github.com/crimsonwall/crimsonview/releases/tag/v1.0.0-beta
[1.0.1]: https://github.com/crimsonwall/crimsonview/releases/tag/v1.0.1
[1.0.2-beta]: https://github.com/crimsonwall/crimsonview/releases/tag/v1.0.2-beta
[1.0.3-beta]: https://github.com/crimsonwall/crimsonview/releases/tag/v1.0.3-beta
[1.0.4-beta]: https://github.com/crimsonwall/crimsonview/releases/tag/v1.0.4-beta
[1.0.5]: https://github.com/crimsonwall/crimsonview/releases/tag/v1.0.5
