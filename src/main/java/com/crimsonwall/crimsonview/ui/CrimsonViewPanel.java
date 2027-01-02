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

import javax.swing.text.DefaultStyledDocument;
import javax.swing.text.BadLocationException;
import java.awt.GraphicsEnvironment;
import com.crimsonwall.crimsonview.ExtensionCrimsonView;
import com.crimsonwall.crimsonview.db.AnnotationTable;
import com.crimsonwall.crimsonview.redact.RedactConfig;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JColorChooser;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.JToggleButton;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.Border;
import javax.swing.event.AncestorEvent;
import javax.swing.event.AncestorListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;
import javax.swing.text.LabelView;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import javax.swing.text.StyledEditorKit;
import javax.swing.text.View;
import javax.swing.text.ViewFactory;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.parosproxy.paros.Constant;
import org.parosproxy.paros.control.Control;
import org.parosproxy.paros.extension.AbstractPanel;
import org.parosproxy.paros.extension.ExtensionLoader;
import org.parosproxy.paros.model.Model;
import org.parosproxy.paros.network.HttpBody;
import org.parosproxy.paros.network.HttpHeaderField;
import org.parosproxy.paros.network.HttpMessage;
import org.parosproxy.paros.network.HttpRequestHeader;
import org.parosproxy.paros.network.HttpResponseHeader;
import org.zaproxy.zap.network.HttpRequestBody;
import org.zaproxy.zap.network.HttpResponseBody;

/**
 * Main display panel for CrimsonView.
 *
 * <p>Shows request and response panes side-by-side (horizontal) or stacked (vertical) in a
 * {@link JSplitPane}. Includes annotation/redaction tools with undo/redo, highlighter-based find,
 * theme-aware styling, export actions, and off-screen screenshot rendering.
 */
public final class CrimsonViewPanel extends AbstractPanel {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = LogManager.getLogger(CrimsonViewPanel.class);

    // Dark palette
    private static final Color COLOR_BG = new Color(40, 44, 52);
    private static final Color COLOR_TOOLBAR_BG = new Color(50, 54, 62);
    private static final Color COLOR_STATUS_BG = new Color(33, 37, 43);
    private static final Color COLOR_STATUS_FG = new Color(180, 188, 200);
    private static final Color COLOR_SECTION_BAR = new Color(55, 59, 67);
    private static final Color COLOR_SECTION_FG = new Color(240, 113, 120);
    private static final Color COLOR_BUTTON_BG = new Color(62, 68, 79);
    private static final Color COLOR_BUTTON_FG = new Color(232, 236, 242);
    private static final Color COLOR_FIELD_BG = new Color(43, 47, 54);
    private static final Color COLOR_FIELD_FG = new Color(232, 236, 242);
    private static final Color COLOR_BORDER_DARK = new Color(28, 31, 37);
    private static final Color COLOR_ACCENT = new Color(190, 72, 86);

    // Light palette
    private static final Color COLOR_BG_LIGHT = new Color(255, 255, 255);
    private static final Color COLOR_TOOLBAR_BG_LIGHT = new Color(243, 243, 247);
    private static final Color COLOR_STATUS_BG_LIGHT = new Color(236, 236, 242);
    private static final Color COLOR_STATUS_FG_LIGHT = new Color(55, 60, 70);
    private static final Color COLOR_SECTION_BAR_LIGHT = new Color(230, 230, 238);
    private static final Color COLOR_SECTION_FG_LIGHT = new Color(170, 32, 52);
    private static final Color COLOR_BUTTON_BG_LIGHT = new Color(255, 255, 255);
    private static final Color COLOR_BUTTON_FG_LIGHT = new Color(32, 36, 44);
    private static final Color COLOR_FIELD_BG_LIGHT = new Color(255, 255, 255);
    private static final Color COLOR_FIELD_FG_LIGHT = new Color(32, 36, 44);
    private static final Color COLOR_BORDER_LIGHT = new Color(198, 200, 210);
    private static final Color COLOR_ACCENT_LIGHT = new Color(170, 32, 52);

    private static final int MAX_STATUS_URI_LENGTH = 500;
    private static final int MAX_SCREENSHOT_HEIGHT = 16384;
    private static final int NO_WRAP_WIDTH = 100_000;
    private static final int MAX_SINGLE_PANE_HEIGHT = 16352;
    private static final int MAX_VERTICAL_PANE_HEIGHT = 8192;

    private static final Color COLOR_LABEL_DARK = new Color(220, 20, 60);
    private static final Color COLOR_LABEL_LIGHT = new Color(180, 20, 40);
    private static final Color COLOR_DIVIDER_DARK = new Color(60, 64, 72);
    private static final Color COLOR_DIVIDER_LIGHT = new Color(200, 200, 200);
    private static final Color LIGHT_COLOR_KEY = new Color(180, 20, 40);
    private static final Color LIGHT_COLOR_STRING = new Color(0, 0, 128);
    private static final Color LIGHT_COLOR_NUMBER = new Color(120, 60, 20);
    private static final Color LIGHT_COLOR_BOOL_NULL = new Color(120, 40, 120);
    private static final Color LIGHT_COLOR_PUNCT = new Color(80, 80, 80);
    private static final Color LIGHT_COLOR_OFFSET = new Color(120, 120, 120);
    private static final Color LIGHT_COLOR_REDACTED = new Color(40, 80, 180);
    private static final Color LIGHT_COLOR_STATUS_5XX = new Color(140, 30, 90);

    private static ImageIcon iconVertical;
    private static ImageIcon iconHorizontal;

    private final transient ExtensionCrimsonView extension;
    private transient HttpMessageRenderer renderer;

    private JTextPane requestPane;
    private JTextPane responsePane;
    private JScrollPane requestScrollPane;
    private JScrollPane responseScrollPane;
    private JPanel requestPanel;
    private JPanel responsePanel;
    private JPanel requestHeaderPanel;
    private JPanel responseHeaderPanel;
    private JLabel requestLabel;
    private JLabel responseLabel;
    private JLabel requestMetaLabel;
    private JLabel responseMetaLabel;
    private JLabel statusLabel;
    private JSplitPane splitPane;
    private JPanel contentArea;
    private JPanel toolbar;
    private JPanel toolbarLeft;
    private JPanel toolbarRight;
    private boolean toolbarNarrow;
    private JPanel findBar;
    private JPanel statusBar;
    private JLabel statusInfoLabel;
    private Timer statusResetTimer;
    private Timer findDebounceTimer;
    private JButton toggleButton;
    private JButton resetButton;
    private JButton redactButton;
    private JButton redactAllButton;
    private JButton copyButton;
    private JTextField findField;
    private JCheckBox findMatchCaseCheckBox;
    private JCheckBox findRegexCheckBox;
    private JLabel findCountLabel;

    private volatile transient HttpMessage currentMessage;
    private volatile boolean horizontal;
    private Timer dividerSaveTimer;

    // Annotation / redaction state
    private final transient AnnotationStore annotationStore = new AnnotationStore();
    private final transient ManualRedactStore manualRedactStore = new ManualRedactStore();
    // The anchor column in the database holds this many characters.
    private static final int MAX_ANCHOR_LENGTH = 20_000;
    private transient boolean lastFocusedIsRequest = true;
    private transient boolean currentLightMode = false;
    private transient boolean appliedWordWrap = true;
    private transient Color annotationColor = Color.YELLOW;
    private transient AnnotationMode annotationMode = AnnotationMode.NONE;
    private transient int calloutCounter = 0;

    private enum AnnotationMode { NONE, PENCIL, HIGHLIGHTER, CALLOUT }

    private JToggleButton selectButton;
    private JToggleButton pencilButton;
    private JToggleButton highlighterButton;
    private JToggleButton calloutButton;
    private JToggleButton wordWrapButton;
    private JButton colorButton;
    private JButton themeButton;
    private JButton undoButton;
    private JButton redoButton;
    private JButton exportButton;
    private JLabel fontLabel;
    private JToggleButton findButton;

    private final List<AbstractButton> styledButtons = new ArrayList<>();
    private final List<JCheckBox> styledCheckBoxes = new ArrayList<>();
    private final List<JTextField> styledFields = new ArrayList<>();
    private final List<JLabel> themedLabels = new ArrayList<>();

    // Search
    private static final class SearchMatch {
        final JTextPane pane;
        final int start;
        final int end;

        SearchMatch(JTextPane pane, int start, int end) {
            this.pane = pane;
            this.start = start;
            this.end = end;
        }
    }

    private final transient List<SearchMatch> searchMatches = new ArrayList<>();
    private final transient List<Object> searchHighlightTags = new ArrayList<>();
    private int currentSearchIndex = -1;
    private String lastSearchQuery = "";
    private boolean lastSearchCase;
    private boolean lastSearchRegex;

    // Undo / redo
    private static final int MAX_UNDO = 50;

    private static final class UndoState {
        final int historyId;
        final List<TextAnnotation> reqAnnotations;
        final List<TextAnnotation> respAnnotations;
        final List<ManualRedactStore.ManualRedaction> reqRedactions;
        final List<ManualRedactStore.ManualRedaction> respRedactions;

        UndoState(
                int historyId,
                List<TextAnnotation> reqAnnotations,
                List<TextAnnotation> respAnnotations,
                List<ManualRedactStore.ManualRedaction> reqRedactions,
                List<ManualRedactStore.ManualRedaction> respRedactions) {
            this.historyId = historyId;
            this.reqAnnotations = reqAnnotations;
            this.respAnnotations = respAnnotations;
            this.reqRedactions = reqRedactions;
            this.respRedactions = respRedactions;
        }
    }

    private final transient Deque<UndoState> undoStack = new ArrayDeque<>();
    private final transient Deque<UndoState> redoStack = new ArrayDeque<>();

    // Instance-scoped screenshot executor (recreated per panel lifecycle)
    private volatile ExecutorService screenshotExecutor;

    // Pending render for hidden panel
    private volatile HttpMessage pendingMessage;
    private volatile boolean pendingClear;
    private final transient Object apiRenderLock = new Object();

    public CrimsonViewPanel(ExtensionCrimsonView extension) {
        this.extension = extension;
        this.horizontal = LayoutPrefs.loadHorizontal();
        this.annotationColor = new Color(extension.getRedactConfig().getAnnotationColor());
        this.currentLightMode = extension.getRedactConfig().isLightModeEnabled();
        this.renderer = createRenderer(extension.getRedactConfig(), currentLightMode);
        initialize();
        setIcon(ExtensionCrimsonView.getIcon());
    }

    private void initialize() {
        setLayout(new BorderLayout());
        setName(Constant.messages.getString("crimsonview.panel.title"));

        toolbar = createToolbar();
        add(toolbar, BorderLayout.NORTH);

        findBar = createFindBar();
        requestPanel = createHalfPanel("crimsonview.panel.request.label", true);
        responsePanel = createHalfPanel("crimsonview.panel.response.label", false);
        splitPane = buildSplitPane();
        statusBar = createStatusBar();

        contentArea = new JPanel(new BorderLayout());
        contentArea.add(findBar, BorderLayout.NORTH);
        contentArea.add(splitPane, BorderLayout.CENTER);
        contentArea.add(statusBar, BorderLayout.SOUTH);
        add(contentArea, BorderLayout.CENTER);

        appliedWordWrap = extension.getRedactConfig().isWordWrap();
        applyWordWrap(appliedWordWrap, false);

        updateToggleIcon();
        updateUIColors();
        showEmptyState();
        updateActionStates();
        SwingUtilities.invokeLater(this::reflowToolbar);

        splitPane.addAncestorListener(
                new AncestorListener() {
                    @Override
                    public void ancestorAdded(AncestorEvent event) {
                        SwingUtilities.invokeLater(
                                () -> {
                                    applyDividerRatio();
                                    renderPendingIfShowing();
                                });
                    }

                    @Override
                    public void ancestorRemoved(AncestorEvent event) {}

                    @Override
                    public void ancestorMoved(AncestorEvent event) {}
                });
        installKeyBindings();
    }

    private void installKeyBindings() {
        // A server with no display has no keyboard. The toolkit call throws there.
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }
        int mask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        getInputMap(JPanel.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_F, mask), "toggleFindBar");
        getActionMap()
                .put(
                        "toggleFindBar",
                        new javax.swing.AbstractAction() {
                            @Override
                            public void actionPerformed(java.awt.event.ActionEvent e) {
                                toggleFindBar();
                            }
                        });
        getInputMap(JPanel.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, mask), "undoAction");
        getActionMap()
                .put(
                        "undoAction",
                        new javax.swing.AbstractAction() {
                            @Override
                            public void actionPerformed(java.awt.event.ActionEvent e) {
                                undo();
                            }
                        });
        getInputMap(JPanel.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(
                        KeyStroke.getKeyStroke(
                                KeyEvent.VK_Z, mask | java.awt.event.InputEvent.SHIFT_DOWN_MASK),
                        "redoAction");
        getInputMap(JPanel.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_Y, mask), "redoAction");
        getActionMap()
                .put(
                        "redoAction",
                        new javax.swing.AbstractAction() {
                            @Override
                            public void actionPerformed(java.awt.event.ActionEvent e) {
                                redo();
                            }
                        });
        getInputMap(JPanel.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(
                        KeyStroke.getKeyStroke(
                                KeyEvent.VK_S, mask | java.awt.event.InputEvent.SHIFT_DOWN_MASK),
                        "previewScreenshot");
        getActionMap()
                .put(
                        "previewScreenshot",
                        new javax.swing.AbstractAction() {
                            @Override
                            public void actionPerformed(java.awt.event.ActionEvent e) {
                                previewScreenshot();
                            }
                        });
        getInputMap(JPanel.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancelMode");
        getActionMap()
                .put(
                        "cancelMode",
                        new javax.swing.AbstractAction() {
                            @Override
                            public void actionPerformed(java.awt.event.ActionEvent e) {
                                if (findBar.isVisible()) {
                                    closeFindBar();
                                } else {
                                    setAnnotationMode(AnnotationMode.NONE);
                                    setStatus(
                                            Constant.messages.getString("crimsonview.status.ready"));
                                }
                            }
                        });
    }

    // Theme / styling

    private boolean isLightModeEnabled() {
        return extension.getRedactConfig().isLightModeEnabled();
    }

    private Color getBgColor() {
        return isLightModeEnabled() ? COLOR_BG_LIGHT : COLOR_BG;
    }

    private Color getToolbarBgColor() {
        return isLightModeEnabled() ? COLOR_TOOLBAR_BG_LIGHT : COLOR_TOOLBAR_BG;
    }

    private Color getStatusBgColor() {
        return isLightModeEnabled() ? COLOR_STATUS_BG_LIGHT : COLOR_STATUS_BG;
    }

    private Color getStatusFgColor() {
        return isLightModeEnabled() ? COLOR_STATUS_FG_LIGHT : COLOR_STATUS_FG;
    }

    private Color getSectionBarColor() {
        return isLightModeEnabled() ? COLOR_SECTION_BAR_LIGHT : COLOR_SECTION_BAR;
    }

    private Color getSectionFgColor() {
        return isLightModeEnabled() ? COLOR_SECTION_FG_LIGHT : COLOR_SECTION_FG;
    }

    private Color getButtonBgColor() {
        return isLightModeEnabled() ? COLOR_BUTTON_BG_LIGHT : COLOR_BUTTON_BG;
    }

    private Color getButtonFgColor() {
        return isLightModeEnabled() ? COLOR_BUTTON_FG_LIGHT : COLOR_BUTTON_FG;
    }

    private Color getFieldBgColor() {
        return isLightModeEnabled() ? COLOR_FIELD_BG_LIGHT : COLOR_FIELD_BG;
    }

    private Color getFieldFgColor() {
        return isLightModeEnabled() ? COLOR_FIELD_FG_LIGHT : COLOR_FIELD_FG;
    }

    private Color getBorderColor() {
        return isLightModeEnabled() ? COLOR_BORDER_LIGHT : COLOR_BORDER_DARK;
    }

    private Color getAccentColor() {
        return isLightModeEnabled() ? COLOR_ACCENT_LIGHT : COLOR_ACCENT;
    }

    private JButton createToolbarButton(String textKey, String tooltipKey) {
        JButton button = new JButton(Constant.messages.getString(textKey));
        button.setToolTipText(Constant.messages.getString(tooltipKey));
        button.setFocusPainted(true);
        styledButtons.add(button);
        return button;
    }

    private JToggleButton createToolbarToggle(String textKey, String tooltipKey) {
        JToggleButton button = new JToggleButton(Constant.messages.getString(textKey));
        button.setToolTipText(Constant.messages.getString(tooltipKey));
        button.setFocusPainted(true);
        styledButtons.add(button);
        button.addItemListener(e -> updateButtonStyles());
        return button;
    }

    private JPanel createToolbar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(true);
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, getBorderColor()));

        JPanel left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.X_AXIS));
        left.setOpaque(false);
        left.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        toolbarLeft = left;

        ButtonGroup toolGroup = new ButtonGroup();
        selectButton =
                createToolbarToggle("crimsonview.button.select", "crimsonview.button.select.tooltip");
        selectButton.setSelected(true);
        pencilButton =
                createToolbarToggle("crimsonview.button.pencil", "crimsonview.button.pencil.tooltip");
        highlighterButton =
                createToolbarToggle(
                        "crimsonview.button.highlighter", "crimsonview.button.highlighter.tooltip");
        calloutButton =
                createToolbarToggle("crimsonview.button.callout", "crimsonview.button.callout.tooltip");
        toolGroup.add(selectButton);
        toolGroup.add(pencilButton);
        toolGroup.add(highlighterButton);
        toolGroup.add(calloutButton);
        selectButton.addActionListener(e -> setAnnotationMode(AnnotationMode.NONE));
        pencilButton.addActionListener(e -> setAnnotationMode(AnnotationMode.PENCIL));
        highlighterButton.addActionListener(e -> setAnnotationMode(AnnotationMode.HIGHLIGHTER));
        calloutButton.addActionListener(e -> setAnnotationMode(AnnotationMode.CALLOUT));

        left.add(selectButton);
        left.add(Box.createHorizontalStrut(2));
        left.add(pencilButton);
        left.add(Box.createHorizontalStrut(2));
        left.add(highlighterButton);
        left.add(Box.createHorizontalStrut(2));
        left.add(calloutButton);
        left.add(Box.createHorizontalStrut(4));

        colorButton = new JButton();
        colorButton.setToolTipText(
                Constant.messages.getString("crimsonview.button.annotationcolor.tooltip"));
        colorButton
                .getAccessibleContext()
                .setAccessibleName(
                        Constant.messages.getString("crimsonview.button.annotationcolor.tooltip"));
        colorButton.setFocusPainted(true);
        updateColorButtonIcon(colorButton, annotationColor);
        colorButton.addActionListener(
                e -> {
                    Color chosen =
                            JColorChooser.showDialog(
                                    (Component) CrimsonViewPanel.this,
                                    Constant.messages.getString(
                                            "crimsonview.button.annotationcolor.tooltip"),
                                    annotationColor);
                    if (chosen != null) {
                        annotationColor =
                                new Color(chosen.getRed(), chosen.getGreen(), chosen.getBlue());
                        updateColorButtonIcon(colorButton, annotationColor);
                        RedactConfig cfg = extension.getRedactConfig();
                        cfg.setAnnotationColor(annotationColor.getRGB());
                        saveConfigAsync(cfg);
                    }
                });
        styledButtons.add(colorButton);
        left.add(colorButton);
        left.add(Box.createHorizontalStrut(4));
        left.add(createToolbarSeparator());

        undoButton = createToolbarButton("crimsonview.button.undo", "crimsonview.button.undo.tooltip");
        undoButton.addActionListener(e -> undo());
        redoButton = createToolbarButton("crimsonview.button.redo", "crimsonview.button.redo.tooltip");
        redoButton.addActionListener(e -> redo());
        left.add(undoButton);
        left.add(Box.createHorizontalStrut(2));
        left.add(redoButton);
        left.add(Box.createHorizontalStrut(4));
        left.add(createToolbarSeparator());

        resetButton =
                createToolbarButton("crimsonview.button.reset", "crimsonview.button.resetannotations.tooltip");
        resetButton.addActionListener(e -> resetAnnotations());
        left.add(resetButton);
        left.add(Box.createHorizontalStrut(6));

        redactButton =
                createToolbarButton("crimsonview.button.redact", "crimsonview.button.redact.tooltip");
        redactButton.addActionListener(e -> redactSelection());
        left.add(redactButton);
        left.add(Box.createHorizontalStrut(2));
        redactAllButton =
                createToolbarButton("crimsonview.button.redactall", "crimsonview.button.redactall.tooltip");
        redactAllButton.addActionListener(e -> redactAllOccurrences());
        left.add(redactAllButton);

        bar.add(left, BorderLayout.WEST);

        JPanel right = new JPanel();
        right.setLayout(new BoxLayout(right, BoxLayout.X_AXIS));
        right.setOpaque(false);
        right.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        toolbarRight = right;

        copyButton = createToolbarButton("crimsonview.button.copy", "crimsonview.button.copy.tooltip");
        copyButton.addActionListener(e -> copyFocusedPaneToClipboard());
        right.add(copyButton);
        right.add(Box.createHorizontalStrut(4));

        findButton =
                createToolbarToggle("crimsonview.button.find", "crimsonview.button.find.tooltip");
        findButton.setSelected(false);
        findButton.addActionListener(e -> toggleFindBar());
        right.add(findButton);
        right.add(Box.createHorizontalStrut(4));

        themeButton = createToolbarButton("crimsonview.button.theme.dark", "crimsonview.button.theme.tooltip");
        themeButton.addActionListener(e -> toggleDisplayTheme());
        right.add(themeButton);
        right.add(Box.createHorizontalStrut(4));

        toggleButton = new JButton();
        toggleButton.setToolTipText(Constant.messages.getString("crimsonview.button.toggle.tooltip"));
        toggleButton
                .getAccessibleContext()
                .setAccessibleName(
                        Constant.messages.getString("crimsonview.button.toggle.tooltip"));
        toggleButton.setFocusPainted(true);
        toggleButton.addActionListener(e -> toggleLayout());
        styledButtons.add(toggleButton);
        right.add(toggleButton);
        right.add(Box.createHorizontalStrut(4));
        right.add(createToolbarSeparator());

        JButton zoomOutButton = new JButton("−");
        zoomOutButton.setToolTipText(Constant.messages.getString("crimsonview.button.zoom.out.tooltip"));
        zoomOutButton
                .getAccessibleContext()
                .setAccessibleName(
                        Constant.messages.getString("crimsonview.button.zoom.out.tooltip"));
        zoomOutButton.setFocusPainted(true);
        zoomOutButton.addActionListener(
                e -> {
                    RedactConfig cfg = extension.getRedactConfig();
                    if (cfg.getFontSize() > RedactConfig.MIN_FONT_SIZE) {
                        cfg.setFontSize(cfg.getFontSize() - 1);
                        saveConfigAsync(cfg);
                        refresh();
                    }
                });
        styledButtons.add(zoomOutButton);
        right.add(zoomOutButton);
        right.add(Box.createHorizontalStrut(2));

        fontLabel = new JLabel();
        fontLabel.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
        themedLabels.add(fontLabel);
        right.add(fontLabel);

        JButton zoomInButton = new JButton("+");
        zoomInButton.setToolTipText(Constant.messages.getString("crimsonview.button.zoom.in.tooltip"));
        zoomInButton
                .getAccessibleContext()
                .setAccessibleName(
                        Constant.messages.getString("crimsonview.button.zoom.in.tooltip"));
        zoomInButton.setFocusPainted(true);
        zoomInButton.addActionListener(
                e -> {
                    RedactConfig cfg = extension.getRedactConfig();
                    if (cfg.getFontSize() < RedactConfig.MAX_FONT_SIZE) {
                        cfg.setFontSize(cfg.getFontSize() + 1);
                        saveConfigAsync(cfg);
                        refresh();
                    }
                });
        styledButtons.add(zoomInButton);
        right.add(zoomInButton);
        right.add(Box.createHorizontalStrut(4));

        wordWrapButton =
                createToolbarToggle("crimsonview.button.wrap", "crimsonview.button.wordwrap.tooltip");
        wordWrapButton.setSelected(extension.getRedactConfig().isWordWrap());
        wordWrapButton.addActionListener(
                e -> {
                    boolean wrap = wordWrapButton.isSelected();
                    RedactConfig cfg = extension.getRedactConfig();
                    cfg.setWordWrap(wrap);
                    saveConfigAsync(cfg);
                    applyWordWrap(wrap, true);
                });
        right.add(wordWrapButton);
        right.add(Box.createHorizontalStrut(4));

        exportButton = createToolbarButton("crimsonview.button.export", "crimsonview.button.export.tooltip");
        exportButton.addActionListener(e -> showExportMenu());
        right.add(exportButton);

        bar.add(right, BorderLayout.EAST);
        bar.addComponentListener(
                new java.awt.event.ComponentAdapter() {
                    @Override
                    public void componentResized(java.awt.event.ComponentEvent e) {
                        reflowToolbar();
                    }

                    @Override
                    public void componentShown(java.awt.event.ComponentEvent e) {
                        reflowToolbar();
                    }
                });
        return bar;
    }

    private void reflowToolbar() {
        if (toolbar == null || toolbarLeft == null || toolbarRight == null) {
            return;
        }
        int width = toolbar.getWidth();
        int needed =
                toolbarLeft.getPreferredSize().width + toolbarRight.getPreferredSize().width + 24;
        boolean narrow = width > 0 && width < needed;
        if (narrow == toolbarNarrow) {
            return;
        }
        toolbarNarrow = narrow;
        toolbar.remove(toolbarLeft);
        toolbar.remove(toolbarRight);
        if (narrow) {
            toolbar.add(toolbarLeft, BorderLayout.NORTH);
            toolbar.add(toolbarRight, BorderLayout.SOUTH);
        } else {
            toolbar.add(toolbarLeft, BorderLayout.WEST);
            toolbar.add(toolbarRight, BorderLayout.EAST);
        }
        toolbar.revalidate();
        toolbar.repaint();
    }

    private JSeparator createToolbarSeparator() {
        JSeparator sep = new JSeparator(SwingConstants.VERTICAL);
        sep.setPreferredSize(new Dimension(1, 22));
        sep.setMaximumSize(new Dimension(1, 22));
        sep.setForeground(getBorderColor());
        sep.setBackground(getBorderColor());
        return sep;
    }

    private JPanel createFindBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(true);
        bar.setBorder(BorderFactory.createMatteBorder(1, 0, 1, 0, getBorderColor()));
        bar.setVisible(false);

        JPanel inner = new JPanel();
        inner.setLayout(new BoxLayout(inner, BoxLayout.X_AXIS));
        inner.setOpaque(false);
        inner.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 6));

        JLabel label = new JLabel(Constant.messages.getString("crimsonview.find.label"));
        label.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 6));
        themedLabels.add(label);
        inner.add(label);

        findField = new JTextField(30);
        findField.setMaximumSize(new Dimension(360, 26));
        findDebounceTimer = new Timer(180, e -> performSearch(false));
        findDebounceTimer.setRepeats(false);
        findField.addActionListener(
                e -> {
                    if (findDebounceTimer != null) {
                        findDebounceTimer.stop();
                    }
                    performSearch(
                            (e.getModifiers() & java.awt.event.ActionEvent.SHIFT_MASK) != 0);
                });
        findField
                .getDocument()
                .addDocumentListener(
                        new javax.swing.event.DocumentListener() {
                            @Override
                            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                                restartFindDebounce();
                            }

                            @Override
                            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                                restartFindDebounce();
                            }

                            @Override
                            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                                restartFindDebounce();
                            }
                        });
        findField.addKeyListener(
                new java.awt.event.KeyAdapter() {
                    @Override
                    public void keyPressed(KeyEvent e) {
                        if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                            closeFindBar();
                        }
                    }
                });
        styledFields.add(findField);
        inner.add(findField);
        inner.add(Box.createHorizontalStrut(4));

        JButton nextButton = new JButton(Constant.messages.getString("crimsonview.find.next"));
        nextButton.setFocusPainted(true);
        nextButton.addActionListener(e -> performSearch(false));
        styledButtons.add(nextButton);
        inner.add(nextButton);
        inner.add(Box.createHorizontalStrut(2));

        JButton prevButton = new JButton(Constant.messages.getString("crimsonview.find.prev"));
        prevButton.setFocusPainted(true);
        prevButton.addActionListener(e -> performSearch(true));
        styledButtons.add(prevButton);
        inner.add(prevButton);
        inner.add(Box.createHorizontalStrut(8));

        findMatchCaseCheckBox =
                new JCheckBox(Constant.messages.getString("crimsonview.find.matchcase"));
        findMatchCaseCheckBox.setOpaque(false);
        findMatchCaseCheckBox.addActionListener(e -> performSearch(false));
        styledCheckBoxes.add(findMatchCaseCheckBox);
        inner.add(findMatchCaseCheckBox);
        inner.add(Box.createHorizontalStrut(6));

        findRegexCheckBox = new JCheckBox(Constant.messages.getString("crimsonview.find.regex"));
        findRegexCheckBox.setOpaque(false);
        findRegexCheckBox.addActionListener(e -> performSearch(false));
        styledCheckBoxes.add(findRegexCheckBox);
        inner.add(findRegexCheckBox);
        inner.add(Box.createHorizontalStrut(8));

        findCountLabel = new JLabel(" ");
        themedLabels.add(findCountLabel);
        inner.add(findCountLabel);
        inner.add(Box.createHorizontalStrut(8));

        JButton closeButton = new JButton(Constant.messages.getString("crimsonview.find.close"));
        closeButton.setFocusPainted(true);
        closeButton.addActionListener(e -> closeFindBar());
        styledButtons.add(closeButton);
        inner.add(closeButton);

        bar.add(inner, BorderLayout.WEST);
        return bar;
    }

    private void updateButtonStyles() {
        Color bg = getButtonBgColor();
        Color fg = getButtonFgColor();
        Color borderColor = getBorderColor();
        Color accent = getAccentColor();
        Border normalBorder =
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(borderColor),
                        BorderFactory.createEmptyBorder(3, 9, 3, 9));
        Border selectedBorder =
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(accent),
                        BorderFactory.createEmptyBorder(3, 9, 3, 9));
        for (AbstractButton button : styledButtons) {
            boolean selected = button instanceof JToggleButton && button.isSelected();
            button.setOpaque(true);
            button.setContentAreaFilled(true);
            button.setBackground(selected ? accent : bg);
            Color foreground = selected ? Color.WHITE : fg;
            if (!button.isEnabled()) {
                foreground =
                        new Color(
                                foreground.getRed(),
                                foreground.getGreen(),
                                foreground.getBlue(),
                                110);
            }
            button.setForeground(foreground);
            button.setBorder(selected ? selectedBorder : normalBorder);
            // FlatLaf paints a grey button white. Give it the colours of the panel. Other looks
            // ignore this.
            button.putClientProperty(
                    "FlatLaf.style",
                    isLightModeEnabled()
                            ? "disabledBackground: #f3f3f7; disabledText: #969aa4"
                            : "disabledBackground: #32363e; disabledText: #7d8592");
        }
        for (JCheckBox cb : styledCheckBoxes) {
            cb.setForeground(fg);
        }
        for (JTextField field : styledFields) {
            field.setBackground(getFieldBgColor());
            field.setForeground(getFieldFgColor());
            field.setCaretColor(getFieldFgColor());
            field.setBorder(
                    BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(borderColor),
                            BorderFactory.createEmptyBorder(2, 4, 2, 4)));
        }
        for (JLabel label : themedLabels) {
            if (label == statusLabel) {
                label.setForeground(getStatusFgColor());
            } else if (label == requestLabel || label == responseLabel) {
                label.setForeground(getSectionFgColor());
            } else {
                label.setForeground(getButtonFgColor());
            }
        }
        if (fontLabel != null) {
            fontLabel.setText(extension.getRedactConfig().getFontSize() + "pt");
            fontLabel.setForeground(getButtonFgColor());
        }
        if (themeButton != null) {
            themeButton.setText(
                    Constant.messages.getString(
                            isLightModeEnabled()
                                    ? "crimsonview.button.theme.light"
                                    : "crimsonview.button.theme.dark"));
        }
        updateColorButtonIcon(colorButton, annotationColor);
    }

    private void updateColorButtonIcon(JButton button, Color color) {
        if (button == null || color == null) {
            return;
        }
        BufferedImage img = new BufferedImage(18, 18, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setColor(color);
            g.fillRect(1, 1, 16, 16);
            g.setColor(getBorderColor());
            g.drawRect(0, 0, 17, 17);
        } finally {
            g.dispose();
        }
        button.setIcon(new ImageIcon(img));
        button.setToolTipText(
                Constant.messages.getString("crimsonview.button.annotationcolor.tooltip")
                        + " ("
                        + String.format("#%06X", color.getRGB() & 0xFFFFFF)
                        + ")");
    }

    private void updateUIColors() {
        Color bg = getBgColor();
        Color toolbarBg = getToolbarBgColor();
        Color statusBg = getStatusBgColor();
        Color sectionBar = getSectionBarColor();
        Color caret = isLightModeEnabled() ? Color.BLACK : Color.WHITE;

        setBackground(bg);
        if (toolbar != null) {
            toolbar.setBackground(toolbarBg);
            toolbar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, getBorderColor()));
        }
        if (contentArea != null) {
            contentArea.setBackground(bg);
        }
        if (findBar != null) {
            findBar.setBackground(toolbarBg);
            findBar.setBorder(BorderFactory.createMatteBorder(1, 0, 1, 0, getBorderColor()));
        }
        if (statusBar != null) {
            statusBar.setBackground(statusBg);
            statusBar.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, getBorderColor()));
        }
        if (statusLabel != null) {
            statusLabel.setForeground(getStatusFgColor());
        }
        if (requestPanel != null) {
            requestPanel.setBackground(bg);
            requestHeaderPanel.setBackground(sectionBar);
            requestHeaderPanel.setBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, getBorderColor()));
            requestLabel.setForeground(getSectionFgColor());
            requestLabel.setBackground(sectionBar);
            requestMetaLabel.setForeground(getStatusFgColor());
            requestMetaLabel.setBackground(sectionBar);
        }
        if (responsePanel != null) {
            responsePanel.setBackground(bg);
            responseHeaderPanel.setBackground(sectionBar);
            responseHeaderPanel.setBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, getBorderColor()));
            responseLabel.setForeground(getSectionFgColor());
            responseLabel.setBackground(sectionBar);
            responseMetaLabel.setForeground(getStatusFgColor());
            responseMetaLabel.setBackground(sectionBar);
        }
        for (JTextPane pane : new JTextPane[] {requestPane, responsePane}) {
            if (pane == null) {
                continue;
            }
            pane.setBackground(bg);
            pane.setCaretColor(caret);
            pane.setSelectionColor(new Color(88, 122, 178));
            pane.setSelectedTextColor(Color.WHITE);
        }
        for (JScrollPane sp : new JScrollPane[] {requestScrollPane, responseScrollPane}) {
            if (sp == null) {
                continue;
            }
            sp.setBackground(bg);
            sp.getViewport().setBackground(bg);
            sp.setBorder(BorderFactory.createEmptyBorder());
        }
        if (splitPane != null) {
            splitPane.setBackground(bg);
            splitPane.setBorder(BorderFactory.createEmptyBorder());
        }
        if (toolbar != null) {
            for (Component c : toolbar.getComponents()) {
                if (c instanceof Container) {
                    themeContainer((Container) c, toolbarBg);
                }
            }
        }
        updateButtonStyles();
        revalidate();
        repaint();
    }

    private void themeContainer(Container container, Color bg) {
        container.setBackground(bg);
        for (Component c : container.getComponents()) {
            if (c instanceof JSeparator) {
                ((JSeparator) c).setForeground(getBorderColor());
                ((JSeparator) c).setBackground(getBorderColor());
            } else if (c instanceof Container) {
                themeContainer((Container) c, bg);
            }
        }
    }

    // Panes & split layout

    private JPanel createHalfPanel(String titleKey, boolean isRequest) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(getBgColor());

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(getSectionBarColor());
        header.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, getBorderColor()));
        if (isRequest) {
            requestHeaderPanel = header;
        } else {
            responseHeaderPanel = header;
        }

        JLabel label = new JLabel(Constant.messages.getString(titleKey));
        label.setFont(label.getFont().deriveFont(Font.BOLD, 11.0f));
        label.setForeground(getSectionFgColor());
        label.setOpaque(true);
        label.setBackground(getSectionBarColor());
        label.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 4));
        if (isRequest) {
            requestLabel = label;
        } else {
            responseLabel = label;
        }
        header.add(label, BorderLayout.WEST);

        JLabel meta = new JLabel(" ");
        meta.setFont(meta.getFont().deriveFont(10.5f));
        meta.setForeground(getStatusFgColor());
        meta.setOpaque(true);
        meta.setBackground(getSectionBarColor());
        meta.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 8));
        if (isRequest) {
            requestMetaLabel = meta;
        } else {
            responseMetaLabel = meta;
        }
        header.add(meta, BorderLayout.EAST);
        panel.add(header, BorderLayout.NORTH);

        JTextPane pane = createTextPane(isRequest);
        if (isRequest) {
            requestPane = pane;
        } else {
            responsePane = pane;
        }
        JScrollPane scrollPane = new JScrollPane(pane);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setViewportBorder(BorderFactory.createEmptyBorder());
        scrollPane.getVerticalScrollBar().setUI(new FlatScrollBarUI());
        scrollPane.getHorizontalScrollBar().setUI(new FlatScrollBarUI());
        if (isRequest) {
            requestScrollPane = scrollPane;
        } else {
            responseScrollPane = scrollPane;
        }
        panel.add(scrollPane, BorderLayout.CENTER);
        return panel;
    }

    private JTextPane createTextPane(boolean isRequestPane) {
        JTextPane pane = new JTextPane();
        pane.setEditable(false);
        pane.setBackground(getBgColor());
        pane.setCaretColor(isLightModeEnabled() ? Color.BLACK : Color.WHITE);
        addContextMenu(pane, isRequestPane);
        addAnnotationListener(pane, isRequestPane);
        pane.addCaretListener(e -> updateActionStates());
        pane.addFocusListener(
                new FocusAdapter() {
                    @Override
                    public void focusGained(FocusEvent e) {
                        lastFocusedIsRequest = isRequestPane;
                    }
                });
        return pane;
    }

    private JSplitPane buildSplitPane() {
        JSplitPane pane =
                new JSplitPane(
                        horizontal ? JSplitPane.HORIZONTAL_SPLIT : JSplitPane.VERTICAL_SPLIT);
        pane.setResizeWeight(0.5);
        pane.setDividerSize(8);
        pane.setBorder(BorderFactory.createEmptyBorder());
        pane.setTopComponent(requestPanel);
        pane.setBottomComponent(responsePanel);
        pane.setUI(
                new javax.swing.plaf.basic.BasicSplitPaneUI() {
                    @Override
                    public javax.swing.plaf.basic.BasicSplitPaneDivider createDefaultDivider() {
                        return new javax.swing.plaf.basic.BasicSplitPaneDivider(this) {
                            @Override
                            public void paint(java.awt.Graphics g) {
                                g.setColor(getSectionBarColor());
                                g.fillRect(0, 0, getWidth(), getHeight());
                                g.setColor(getAccentColor());
                                int cx = getWidth() / 2;
                                int cy = getHeight() / 2;
                                if (horizontal) {
                                    g.drawLine(cx, Math.max(0, cy - 12), cx, cy + 12);
                                } else {
                                    g.drawLine(Math.max(0, cx - 12), cy, cx + 12, cy);
                                }
                            }
                        };
                    }
                });

        dividerSaveTimer =
                new Timer(
                        400,
                        e -> {
                            int divisor =
                                    horizontal ? splitPane.getWidth() : splitPane.getHeight();
                            if (divisor > 0) {
                                double ratio =
                                        (double) splitPane.getDividerLocation() / divisor;
                                CompletableFuture.runAsync(
                                        () -> LayoutPrefs.saveDividerRatio(ratio));
                            }
                        });
        dividerSaveTimer.setRepeats(false);
        pane.addPropertyChangeListener(
                JSplitPane.DIVIDER_LOCATION_PROPERTY,
                evt -> {
                    if (dividerSaveTimer != null) {
                        dividerSaveTimer.restart();
                    }
                });
        return pane;
    }

    private void applyDividerRatio() {
        double saved = LayoutPrefs.loadDividerRatio();
        int size = horizontal ? splitPane.getWidth() : splitPane.getHeight();
        if (size <= 0) {
            SwingUtilities.invokeLater(this::applyDividerRatio);
            return;
        }
        if (saved > 0.0 && saved < 1.0) {
            splitPane.setDividerLocation((int) (size * saved));
        } else {
            splitPane.setDividerLocation(0.5);
        }
    }

    private void toggleLayout() {
        horizontal = !horizontal;
        CompletableFuture.runAsync(() -> LayoutPrefs.saveHorizontal(horizontal));
        if (dividerSaveTimer != null) {
            dividerSaveTimer.stop();
        }
        if (splitPane != null) {
            contentArea.remove(splitPane);
        }
        splitPane = buildSplitPane();
        contentArea.add(splitPane, BorderLayout.CENTER);
        updateToggleIcon();
        contentArea.revalidate();
        contentArea.repaint();
        SwingUtilities.invokeLater(this::applyDividerRatio);
    }

    private void updateToggleIcon() {
        toggleButton.setIcon(horizontal ? getHorizontalIcon() : getVerticalIcon());
    }

    private static synchronized ImageIcon getVerticalIcon() {
        if (iconVertical == null) {
            URL url = ExtensionCrimsonView.class.getResource("crimsonview-toggle-v.png");
            if (url != null) {
                iconVertical = new ImageIcon(url);
            }
        }
        return iconVertical;
    }

    private static synchronized ImageIcon getHorizontalIcon() {
        if (iconHorizontal == null) {
            URL url = ExtensionCrimsonView.class.getResource("crimsonview-toggle-h.png");
            if (url != null) {
                iconHorizontal = new ImageIcon(url);
            }
        }
        return iconHorizontal;
    }

    private void toggleDisplayTheme() {
        RedactConfig cfg = extension.getRedactConfig();
        cfg.setLightModeEnabled(!cfg.isLightModeEnabled());
        saveConfigAsync(cfg);
        refresh();
    }

    private void saveConfigAsync(RedactConfig cfg) {
        CompletableFuture.runAsync(cfg::save);
    }

    // Word wrap / rendering

    private static StyledEditorKit createWrappingEditorKit() {
        return new StyledEditorKit() {
            @Override
            public ViewFactory getViewFactory() {
                return new ViewFactory() {
                    @Override
                    public View create(javax.swing.text.Element elem) {
                        String kind = elem.getName();
                        if (kind != null) {
                            switch (kind) {
                                case AbstractDocument.ContentElementName:
                                    return new LabelView(elem) {
                                        @Override
                                        public float getMinimumSpan(int axis) {
                                            return axis == View.X_AXIS
                                                    ? 0f
                                                    : super.getMinimumSpan(axis);
                                        }

                                        @Override
                                        public int getBreakWeight(int axis, float len, float shape) {
                                            return axis == View.X_AXIS
                                                    ? View.ExcellentBreakWeight
                                                    : super.getBreakWeight(axis, len, shape);
                                        }

                                        @Override
                                        public View breakView(
                                                int axis, int p0, float pos, float len) {
                                            return super.breakView(axis, p0, pos, len);
                                        }
                                    };
                                case AbstractDocument.ParagraphElementName:
                                    return new javax.swing.text.ParagraphView(elem) {
                                        @Override
                                        protected javax.swing.SizeRequirements
                                                calculateMinorAxisRequirements(
                                                        int axis,
                                                        javax.swing.SizeRequirements r) {
                                            if (r == null) {
                                                r = new javax.swing.SizeRequirements();
                                            }
                                            float pref = layoutPool.getPreferredSpan(axis);
                                            float min = layoutPool.getMinimumSpan(axis);
                                            r.minimum = Math.max((int) min, 0);
                                            r.preferred = Math.max((int) pref, 0);
                                            r.maximum = Integer.MAX_VALUE;
                                            r.alignment = 0.5f;
                                            return r;
                                        }
                                    };
                                case AbstractDocument.SectionElementName:
                                    return new javax.swing.text.BoxView(elem, View.Y_AXIS);
                                case StyleConstants.ComponentElementName:
                                    return new javax.swing.text.ComponentView(elem);
                                case StyleConstants.IconElementName:
                                    return new javax.swing.text.IconView(elem);
                                default:
                                    break;
                            }
                        }
                        return new LabelView(elem);
                    }
                };
            }
        };
    }

    private void applyWordWrap(boolean wrap, boolean rerender) {
        appliedWordWrap = wrap;
        StyledEditorKit kit = wrap ? createWrappingEditorKit() : new StyledEditorKit();
        requestPane.setEditorKit(kit);
        responsePane.setEditorKit(wrap ? createWrappingEditorKit() : new StyledEditorKit());
        if (wordWrapButton != null && wordWrapButton.isSelected() != wrap) {
            wordWrapButton.setSelected(wrap);
        }
        if (rerender) {
            refresh();
        }
    }

    private HttpMessageRenderer createRenderer(RedactConfig config, boolean lightMode) {
        HttpMessageRenderer r;
        if (lightMode) {
            r =
                    new HttpMessageRenderer() {
                        @Override
                        public void initAttributes() {
                            initAttr(attrAccent, LIGHT_COLOR_NUMBER);
                            initAttr(attrKeyword, LIGHT_COLOR_KEY);
                            initAttr(attrLiteral, LIGHT_COLOR_STRING);
                            initAttr(attrPunct, LIGHT_COLOR_PUNCT);
                            initAttr(attrStatus2xx, LIGHT_COLOR_STRING);
                            initAttr(attrStatus3xx, LIGHT_COLOR_NUMBER);
                            initAttr(attrStatus4xx, LIGHT_COLOR_KEY);
                            initAttr(attrStatus5xx, LIGHT_COLOR_STATUS_5XX);
                            initAttr(attrBoolNull, LIGHT_COLOR_BOOL_NULL);
                            initAttr(attrOffset, LIGHT_COLOR_OFFSET);
                            initAttr(attrRedacted, LIGHT_COLOR_REDACTED);
                            initAttrBold(attrBoldMethod, LIGHT_COLOR_NUMBER);
                            initAttr(attrUrlNavy, new Color(0, 0, 128));
                        }
                    };
        } else {
            r = new HttpMessageRenderer();
        }
        r.setRedactConfig(config);
        r.initAttributes();
        return r;
    }

    private HttpMessageRenderer buildScreenshotRenderer(
            RedactConfig displayConfig, boolean lightMode) {
        RedactConfig screenshotConfig = displayConfig.copy();
        screenshotConfig.setEnabled(displayConfig.isRedactScreenshots());
        return createRenderer(screenshotConfig, lightMode);
    }

    /** Renders the given HTTP message into the request and response panes. */
    public void displayMessage(HttpMessage msg) {
        if (msg == null) {
            clearDisplay();
            return;
        }
        boolean sameMessage = (msg == currentMessage);
        Point reqViewPos = null;
        Point respViewPos = null;
        if (sameMessage) {
            reqViewPos = requestScrollPane.getViewport().getViewPosition();
            respViewPos = responseScrollPane.getViewport().getViewPosition();
        }
        pendingMessage = msg;
        if (!isShowing() && !sameMessage) {
            return;
        }
        if (!sameMessage) {
            undoStack.clear();
            redoStack.clear();
            updateUndoButtons();
        }
        pendingClear = false;
        currentMessage = msg;
        renderCurrentMessage(reqViewPos, respViewPos);
    }

    @Override
    public void tabSelected() {
        super.tabSelected();
        renderPendingNow();
        SwingUtilities.invokeLater(this::renderPendingNow);
    }

    private void renderPendingIfShowing() {
        if (isShowing()) {
            renderPendingNow();
        }
    }

    private void renderPendingNow() {
        if (pendingClear) {
            pendingClear = false;
            pendingMessage = null;
            clearDisplayNow();
        } else if (pendingMessage != null && pendingMessage != currentMessage) {
            HttpMessage msg = pendingMessage;
            pendingMessage = null;
            undoStack.clear();
            redoStack.clear();
            updateUndoButtons();
            currentMessage = msg;
            renderCurrentMessage(null, null);
        }
    }

    private void renderCurrentMessage(Point reqViewPos, Point respViewPos) {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        try {
            RedactConfig cfg = extension.getRedactConfig();
            if (cfg.isWordWrap() != appliedWordWrap) {
                appliedWordWrap = cfg.isWordWrap();
                StyledEditorKit kit =
                        appliedWordWrap ? createWrappingEditorKit() : new StyledEditorKit();
                requestPane.setEditorKit(kit);
                responsePane.setEditorKit(
                        appliedWordWrap ? createWrappingEditorKit() : new StyledEditorKit());
                if (wordWrapButton != null) {
                    wordWrapButton.setSelected(appliedWordWrap);
                }
            }

            clearSearchHighlights();
            requestPane.getHighlighter().removeAllHighlights();
            responsePane.getHighlighter().removeAllHighlights();

            StyledDocument reqDoc = requestPane.getStyledDocument();
            StyledDocument respDoc = responsePane.getStyledDocument();
            renderer.renderRequest(reqDoc, msg.getRequestHeader(), (HttpBody) msg.getRequestBody());
            renderer.renderResponse(
                    respDoc, msg.getResponseHeader(), (HttpBody) msg.getResponseBody());

            int historyId = getHistoryId(msg);
            if (historyId >= 0) {
                loadPersistentIfNeeded(historyId);
                applyStoredOverlays(requestPane, msg, true, cfg, renderer, false);
                applyStoredOverlays(responsePane, msg, false, cfg, renderer, false);
                calloutCounter = maxCalloutNumber(historyId);
            }

            updateMetaLabels(msg);
            updateStatusInfo(msg);
            setStatus(Constant.messages.getString("crimsonview.status.ready"));

            if (reqViewPos != null) {
                requestScrollPane.getViewport().setViewPosition(reqViewPos);
                responseScrollPane.getViewport().setViewPosition(respViewPos);
            } else {
                requestPane.setCaretPosition(0);
                responsePane.setCaretPosition(0);
                requestScrollPane.getViewport().setViewPosition(new Point(0, 0));
                responseScrollPane.getViewport().setViewPosition(new Point(0, 0));
            }
        } catch (Exception e) {
            LOGGER.warn("Error rendering HTTP message", e);
            setStatus(
                    Constant.messages.getString("crimsonview.status.rendererror")
                            + " "
                            + e.getMessage());
        }
        updateActionStates();
    }

    private void setStatus(String text) {
        if (statusLabel == null) {
            return;
        }
        statusLabel.setText(text != null ? text : "");
        if (statusResetTimer != null) {
            statusResetTimer.stop();
        }
        statusResetTimer =
                new Timer(
                        5000,
                        e -> {
                            if (statusLabel != null) {
                                statusLabel.setText(
                                        Constant.messages.getString("crimsonview.status.ready"));
                            }
                        });
        statusResetTimer.setRepeats(false);
        statusResetTimer.start();
    }

    private void updateStatusInfo(HttpMessage msg) {
        if (statusInfoLabel == null) {
            return;
        }
        try {
            String method = msg.getRequestHeader().getMethod();
            String uri = msg.getRequestHeader().getURI().toString();
            if (uri.length() > 90) {
                uri = uri.substring(0, 90) + "…";
            }
            int id = getHistoryId(msg);
            String history = id >= 0 ? "  #" + id : "";
            String redaction =
                    Constant.messages.getString(
                            extension.getRedactConfig().isEnabled()
                                    ? "crimsonview.status.redaction.on"
                                    : "crimsonview.status.redaction.off");
            statusInfoLabel.setText(
                    (method != null ? method : "GET")
                            + " "
                            + uri
                            + history
                            + "  ·  "
                            + redaction);
        } catch (Exception e) {
            statusInfoLabel.setText(" ");
        }
    }

    private void updateMetaLabels(HttpMessage msg) {
        try {
            String method = msg.getRequestHeader().getMethod();
            String uri = msg.getRequestHeader().getURI().toString();
            if (uri.length() > 80) {
                uri = uri.substring(0, 80) + "…";
            }
            requestMetaLabel.setText((method != null ? method : "GET") + "  " + uri);
        } catch (Exception e) {
            requestMetaLabel.setText(" ");
        }
        try {
            int status = msg.getResponseHeader().getStatusCode();
            String reason = msg.getResponseHeader().getReasonPhrase();
            long size = msg.getResponseBody() != null ? msg.getResponseBody().length() : 0;
            responseMetaLabel.setText(
                    status
                            + " "
                            + (reason != null ? reason : "")
                            + "  ·  "
                            + formatSize(size));
        } catch (Exception e) {
            responseMetaLabel.setText(" ");
        }
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    /** Clears pending display state for the next render. */
    public void clearDisplay() {
        pendingClear = true;
        pendingMessage = null;
        if (isShowing()) {
            pendingClear = false;
            clearDisplayNow();
        } else {
            currentMessage = null;
        }
    }

    private void clearDisplayNow() {
        currentMessage = null;
        clearSearchHighlights();
        if (requestPane != null && responsePane != null) {
            requestPane.getHighlighter().removeAllHighlights();
            responsePane.getHighlighter().removeAllHighlights();
            showEmptyState();
            requestMetaLabel.setText(" ");
            responseMetaLabel.setText(" ");
        }
        if (statusInfoLabel != null) {
            statusInfoLabel.setText(
                    Constant.messages.getString("crimsonview.panel.empty.short"));
        }
        setStatus(Constant.messages.getString("crimsonview.status.cleared"));
        updateActionStates();
    }

    private void showEmptyState() {
        if (requestPane == null || responsePane == null) {
            return;
        }
        String message = Constant.messages.getString("crimsonview.panel.empty");
        renderer.clearDocument(requestPane.getStyledDocument());
        renderer.clearDocument(responsePane.getStyledDocument());
        renderer.appendText(
                requestPane.getStyledDocument(), message, renderer.getAttrOffset());
        renderer.appendText(
                responsePane.getStyledDocument(), message, renderer.getAttrOffset());
        try {
            requestPane.setCaretPosition(0);
            responsePane.setCaretPosition(0);
        } catch (Exception ignored) {
        }
    }

    /** Stops background timers and clears the display. Called during extension unload. */
    public void cleanup() {
        clearDisplayNow();
        if (dividerSaveTimer != null) {
            dividerSaveTimer.stop();
        }
        ExecutorService exec = screenshotExecutor;
        if (exec != null) {
            exec.shutdown();
            try {
                if (!exec.awaitTermination(2, TimeUnit.SECONDS)) {
                    exec.shutdownNow();
                }
            } catch (InterruptedException e) {
                exec.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    private ExecutorService getScreenshotExecutor() {
        ExecutorService exec = screenshotExecutor;
        if (exec == null || exec.isShutdown()) {
            synchronized (this) {
                exec = screenshotExecutor;
                if (exec == null || exec.isShutdown()) {
                    exec =
                            new ThreadPoolExecutor(
                                    1,
                                    1,
                                    0L,
                                    TimeUnit.MILLISECONDS,
                                    new LinkedBlockingQueue<>(4),
                                    r -> {
                                        Thread t = new Thread(r, "crimsonview-screenshot-render");
                                        t.setDaemon(true);
                                        return t;
                                    },
                                    new ThreadPoolExecutor.DiscardOldestPolicy());
                    screenshotExecutor = exec;
                }
            }
        }
        return exec;
    }

    /** Displays the given message and focuses the CrimsonView tab in ZAP's work panel. */
    public void displayMessageAndFocus(HttpMessage msg) {
        setTabFocus();
        displayMessage(msg);
    }

    private static int getHistoryId(HttpMessage msg) {
        try {
            if (msg.getHistoryRef() != null) {
                return msg.getHistoryRef().getHistoryId();
            }
        } catch (Exception e) {
            LOGGER.debug("Failed to get history ID", e);
        }
        return -1;
    }

    // Persistence

    /**
     * Adds the stored rows that memory does not hold. The method reads the database on each call,
     * because a store can drop one pane from memory. It is synchronized because the API thread and
     * the Swing thread call it.
     */
    private synchronized void loadPersistentIfNeeded(int historyId) {
        AnnotationTable table = extension.getAnnotationTable();
        RedactConfig cfg = extension.getRedactConfig();
        if (table == null || !cfg.isPersistentAnnotations()) {
            return;
        }
        List<Object[]> rows = table.selectByHistoryId(historyId);
        for (Object[] row : rows) {
            boolean isRequest = (Boolean) row[0];
            String type = (String) row[1];
            int startPos = (Integer) row[2];
            int length = (Integer) row[3];
            int colorRgb = (Integer) row[4];
            String label = row.length > 5 ? (String) row[5] : null;
            String anchor = row.length > 6 ? (String) row[6] : null;
            if ("MANUAL_REDACT".equals(type)) {
                boolean known =
                        manualRedactStore.getRedactions(historyId, isRequest).stream()
                                .anyMatch(
                                        r ->
                                                r.getStart() == startPos
                                                        && r.getLength() == length
                                                        && Objects.equals(
                                                                r.getOriginalText(), anchor));
                if (!known) {
                    manualRedactStore.addRedaction(historyId, isRequest, startPos, length, anchor);
                }
            } else {
                TextAnnotation.Type annType;
                try {
                    annType = TextAnnotation.Type.valueOf(type);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                boolean known =
                        annotationStore.getAnnotations(historyId, isRequest).stream()
                                .anyMatch(
                                        x ->
                                                x.getType() == annType
                                                        && x.getStart() == startPos
                                                        && x.getLength() == length
                                                        && Objects.equals(x.getAnchorText(), anchor)
                                                        && Objects.equals(x.getLabel(), label));
                if (!known) {
                    annotationStore.addAnnotation(
                            historyId,
                            isRequest,
                            new TextAnnotation(
                                    startPos,
                                    length,
                                    annType,
                                    new Color(colorRgb, true),
                                    label,
                                    anchor));
                }
            }
        }
    }

    private synchronized void persistMessageState(int historyId) {
        if (historyId < 0) {
            return;
        }
        AnnotationTable table = extension.getAnnotationTable();
        RedactConfig cfg = extension.getRedactConfig();
        if (table == null || !cfg.isPersistentAnnotations()) {
            return;
        }
        table.deleteByHistoryId(historyId);
        for (boolean isRequest : new boolean[] {true, false}) {
            for (TextAnnotation ann : annotationStore.getAnnotations(historyId, isRequest)) {
                table.insert(
                        historyId,
                        isRequest,
                        ann.getType().name(),
                        ann.getStart(),
                        ann.getLength(),
                        ann.getColor().getRGB(),
                        ann.getLabel(),
                        ann.getAnchorText());
            }
            for (ManualRedactStore.ManualRedaction r :
                    manualRedactStore.getRedactions(historyId, isRequest)) {
                table.insert(
                        historyId,
                        isRequest,
                        "MANUAL_REDACT",
                        r.getStart(),
                        r.getLength(),
                        0,
                        null,
                        r.getOriginalText());
            }
        }
    }

    /** Flushes all in-memory annotations and manual redactions to the session database. */
    public void flushAnnotationsToDb(AnnotationTable table) {
        if (table == null || !extension.getRedactConfig().isPersistentAnnotations()) {
            return;
        }
        Set<Integer> allIds = new HashSet<>();
        allIds.addAll(annotationStore.getHistoryIds());
        allIds.addAll(manualRedactStore.getHistoryIds());
        // Do not delete rows of other ids. The store can drop old entries from memory.
        // A reset already deletes its rows when the user makes it.
        for (int id : allIds) {
            // A store can drop one pane from memory. Read it again, then write this id at once.
            synchronized (this) {
                loadPersistentIfNeeded(id);
                persistMessageState(id);
            }
        }
    }

    /** Loads annotations/redactions for a history ID from the database. */
    public void loadAnnotationsFromDb(int historyId, AnnotationTable table) {
        if (table == null || !extension.getRedactConfig().isPersistentAnnotations()) {
            return;
        }
        loadPersistentIfNeeded(historyId);
    }

    /** Clears all in-memory annotation and manual redaction stores. Called on session change. */
    public void clearInMemoryStores() {
        annotationStore.clearAll();
        manualRedactStore.clearAll();
        undoStack.clear();
        redoStack.clear();
        updateUndoButtons();
    }

    /** Re-renders the current message after a configuration change. */
    public void refresh() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            RedactConfig cfg = extension.getRedactConfig();
            currentLightMode = cfg.isLightModeEnabled();
            renderer = createRenderer(cfg, currentLightMode);
            updateUIColors();
            showEmptyState();
            updateActionStates();
            return;
        }
        RedactConfig cfg = extension.getRedactConfig();
        currentLightMode = cfg.isLightModeEnabled();
        renderer = createRenderer(cfg, currentLightMode);
        updateUIColors();
        Point reqPos = requestScrollPane.getViewport().getViewPosition();
        Point respPos = responseScrollPane.getViewport().getViewPosition();
        renderCurrentMessage(reqPos, respPos);
    }

    // Annotations, manual redaction, undo/redo

    private void setAnnotationMode(AnnotationMode mode) {
        annotationMode = mode;
        if (selectButton != null) {
            selectButton.setSelected(mode == AnnotationMode.NONE);
        }
        if (pencilButton != null) {
            pencilButton.setSelected(mode == AnnotationMode.PENCIL);
        }
        if (highlighterButton != null) {
            highlighterButton.setSelected(mode == AnnotationMode.HIGHLIGHTER);
        }
        if (calloutButton != null) {
            calloutButton.setSelected(mode == AnnotationMode.CALLOUT);
        }
        java.awt.Cursor cursor =
                (mode == AnnotationMode.NONE)
                        ? java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.TEXT_CURSOR)
                        : java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.CROSSHAIR_CURSOR);
        if (requestPane != null) {
            requestPane.setCursor(cursor);
        }
        if (responsePane != null) {
            responsePane.setCursor(cursor);
        }
        updateButtonStyles();
        if (statusLabel != null) {
            if (mode == AnnotationMode.NONE) {
                setStatus(Constant.messages.getString("crimsonview.status.ready"));
            } else {
                setStatus(
                        Constant.messages.getString("crimsonview.status.mode")
                                + " "
                                + Constant.messages.getString(
                                        mode == AnnotationMode.PENCIL
                                                ? "crimsonview.button.pencil"
                                                : mode == AnnotationMode.HIGHLIGHTER
                                                        ? "crimsonview.button.highlighter"
                                                        : "crimsonview.button.callout"));
            }
        }
    }

    private void addAnnotationListener(JTextPane pane, boolean isRequestPane) {
        pane.addMouseListener(
                new MouseAdapter() {
                    @Override
                    public void mouseReleased(MouseEvent e) {
                        if (annotationMode == AnnotationMode.NONE) {
                            return;
                        }
                        if (e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1) {
                            return;
                        }
                        handleAnnotationSelection(pane, isRequestPane);
                    }
                });
    }

    private void handleAnnotationSelection(JTextPane pane, boolean isRequest) {
        int selStart = pane.getSelectionStart();
        int selEnd = pane.getSelectionEnd();
        if (selStart == selEnd) {
            return;
        }
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        int historyId = getHistoryId(msg);
        if (historyId < 0) {
            setStatus(Constant.messages.getString("crimsonview.status.cannotannotate"));
            return;
        }
        int start = Math.min(selStart, selEnd);
        int length = Math.abs(selEnd - selStart);
        String selectedText = pane.getSelectedText();
        if (selectedText == null) {
            try {
                selectedText = pane.getStyledDocument().getText(start, length);
            } catch (Exception ignored) {
            }
        }

        pushUndo(historyId);
        TextAnnotation.Type type;
        String label = null;
        if (annotationMode == AnnotationMode.PENCIL) {
            type = TextAnnotation.Type.UNDERLINE;
        } else if (annotationMode == AnnotationMode.CALLOUT) {
            type = TextAnnotation.Type.CALLOUT;
            calloutCounter = Math.max(calloutCounter, maxCalloutNumber(historyId)) + 1;
            label = toCircledNumber(calloutCounter);
        } else {
            type = TextAnnotation.Type.HIGHLIGHT;
        }

        TextAnnotation annotation =
                new TextAnnotation(start, length, type, annotationColor, label, selectedText);
        annotationStore.addAnnotation(historyId, isRequest, annotation);
        AnnotationRenderer.applyToPane(pane, List.of(annotation));
        persistMessageState(historyId);
        updateUndoButtons();
        pane.setCaretPosition(start);
    }

    private int maxCalloutNumber(int historyId) {
        int max = 0;
        for (boolean req : new boolean[] {true, false}) {
            for (TextAnnotation ann : annotationStore.getAnnotations(historyId, req)) {
                if (ann.getType() == TextAnnotation.Type.CALLOUT && ann.getLabel() != null) {
                    String l = ann.getLabel();
                    if (!l.isEmpty()) {
                        int code = l.codePointAt(0);
                        if (code >= 0x2460 && code <= 0x2473) {
                            max = Math.max(max, code - 0x2460 + 1);
                        } else {
                            try {
                                max = Math.max(max, Integer.parseInt(l));
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    }
                }
            }
        }
        return max;
    }

    private static String toCircledNumber(int n) {
        if (n >= 1 && n <= 20) {
            return new String(new int[] {0x2460 + n - 1}, 0, 1);
        }
        return String.valueOf(n);
    }

    private void resetAnnotations() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        int historyId = getHistoryId(msg);
        if (historyId < 0) {
            return;
        }
        int choice =
                JOptionPane.showConfirmDialog(
                        (Component) this,
                        Constant.messages.getString("crimsonview.confirm.reset.body"),
                        Constant.messages.getString("crimsonview.confirm.reset.title"),
                        JOptionPane.OK_CANCEL_OPTION,
                        JOptionPane.QUESTION_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }
        pushUndo(historyId);
        removeAllMarks(historyId);
        calloutCounter = 0;
        updateUndoButtons();
        renderCurrentMessage(
                requestScrollPane.getViewport().getViewPosition(),
                responseScrollPane.getViewport().getViewPosition());
        setStatus(
                Constant.messages.getString("crimsonview.status.annotationscleared"));
    }

    /**
     * Removes the marks from memory and from the database. It is one locked step, so a load on the
     * API thread cannot add a removed row again.
     */
    private synchronized void removeAllMarks(int historyId) {
        annotationStore.clearAnnotations(historyId, true);
        annotationStore.clearAnnotations(historyId, false);
        manualRedactStore.clearRedactions(historyId, true);
        manualRedactStore.clearRedactions(historyId, false);
        AnnotationTable table = extension.getAnnotationTable();
        if (table != null && extension.getRedactConfig().isPersistentAnnotations()) {
            table.deleteByHistoryId(historyId);
        }
    }

    /** Puts a stored state in memory and in the database, as one locked step. */
    private synchronized void replaceMarks(int historyId, UndoState state) {
        annotationStore.setAnnotations(historyId, true, state.reqAnnotations);
        annotationStore.setAnnotations(historyId, false, state.respAnnotations);
        manualRedactStore.setRedactions(historyId, true, state.reqRedactions);
        manualRedactStore.setRedactions(historyId, false, state.respRedactions);
        persistMessageState(historyId);
    }

    private UndoState captureState(int historyId) {
        return new UndoState(
                historyId,
                annotationStore.getAnnotations(historyId, true),
                annotationStore.getAnnotations(historyId, false),
                manualRedactStore.getRedactions(historyId, true),
                manualRedactStore.getRedactions(historyId, false));
    }

    private void pushUndo(int historyId) {
        undoStack.push(captureState(historyId));
        while (undoStack.size() > MAX_UNDO) {
            undoStack.removeLast();
        }
        redoStack.clear();
        updateUndoButtons();
    }

    private void restoreState(int historyId, UndoState state) {
        replaceMarks(historyId, state);
        updateUndoButtons();
        renderCurrentMessage(
                requestScrollPane.getViewport().getViewPosition(),
                responseScrollPane.getViewport().getViewPosition());
    }

    private void undo() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        int id = getHistoryId(msg);
        if (id < 0 || undoStack.isEmpty()) {
            return;
        }
        if (undoStack.peek().historyId != id) {
            undoStack.clear();
            updateUndoButtons();
            return;
        }
        UndoState current = captureState(id);
        UndoState previous = undoStack.pop();
        redoStack.push(current);
        restoreState(id, previous);
    }

    private void redo() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        int id = getHistoryId(msg);
        if (id < 0 || redoStack.isEmpty()) {
            return;
        }
        if (redoStack.peek().historyId != id) {
            redoStack.clear();
            updateUndoButtons();
            return;
        }
        UndoState current = captureState(id);
        UndoState next = redoStack.pop();
        undoStack.push(current);
        restoreState(id, next);
    }

    private void updateUndoButtons() {
        updateActionStates();
    }

    private void redactSelection() {
        boolean isRequest = lastFocusedIsRequest;
        JTextPane pane = isRequest ? requestPane : responsePane;
        int selStart = pane.getSelectionStart();
        int selEnd = pane.getSelectionEnd();
        if (selStart == selEnd) {
            return;
        }
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        int historyId = getHistoryId(msg);
        if (historyId < 0) {
            setStatus(Constant.messages.getString("crimsonview.status.cannotannotate"));
            return;
        }
        String selectedText = pane.getSelectedText();
        if (selectedText == null) {
            try {
                selectedText =
                        pane.getStyledDocument()
                                .getText(
                                        Math.min(selStart, selEnd),
                                        Math.abs(selEnd - selStart));
            } catch (Exception e) {
                return;
            }
        }
        if (selectedText.length() > MAX_ANCHOR_LENGTH) {
            setStatus(Constant.messages.getString("crimsonview.status.selectiontoolong"));
            return;
        }
        String replacementText = extension.getRedactConfig().getReplacementText();
        int replacementLen = replacementText.length();
        List<ManualRedactStore.ManualRedaction> existing =
                manualRedactStore.getRedactions(historyId, isRequest);
        int origStart = toOriginalPosition(Math.min(selStart, selEnd), existing, replacementLen);
        int origEnd = toOriginalPosition(Math.max(selStart, selEnd), existing, replacementLen);
        int originalLength = origEnd - origStart;
        if (originalLength <= 0) {
            return;
        }
        pushUndo(historyId);
        manualRedactStore.addRedaction(
                historyId, isRequest, origStart, originalLength, selectedText);
        persistMessageState(historyId);
        updateUndoButtons();
        renderCurrentMessage(
                requestScrollPane.getViewport().getViewPosition(),
                responseScrollPane.getViewport().getViewPosition());
        setStatus(Constant.messages.getString("crimsonview.status.redacted"));
    }

    private void redactAllOccurrences() {
        boolean isRequest = lastFocusedIsRequest;
        JTextPane pane = isRequest ? requestPane : responsePane;
        int selStart = pane.getSelectionStart();
        int selEnd = pane.getSelectionEnd();
        if (selStart == selEnd) {
            return;
        }
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        int historyId = getHistoryId(msg);
        if (historyId < 0) {
            setStatus(Constant.messages.getString("crimsonview.status.cannotannotate"));
            return;
        }
        String selectedText;
        String fullText;
        try {
            selectedText = pane.getSelectedText();
            if (selectedText == null || selectedText.isEmpty()) {
                return;
            }
            fullText =
                    pane.getStyledDocument()
                            .getText(0, pane.getStyledDocument().getLength());
        } catch (Exception e) {
            return;
        }
        if (selectedText.length() > MAX_ANCHOR_LENGTH) {
            setStatus(Constant.messages.getString("crimsonview.status.selectiontoolong"));
            return;
        }
        List<Integer> positions = new ArrayList<>();
        int pos = 0;
        while ((pos = fullText.indexOf(selectedText, pos)) != -1) {
            positions.add(pos);
            pos += Math.max(1, selectedText.length());
        }
        if (positions.isEmpty()) {
            return;
        }
        String replacementText = extension.getRedactConfig().getReplacementText();
        int replacementLen = replacementText.length();
        List<ManualRedactStore.ManualRedaction> existing =
                manualRedactStore.getRedactions(historyId, isRequest);
        pushUndo(historyId);
        int added = 0;
        for (int matchPos : positions) {
            int origPos = toOriginalPosition(matchPos, existing, replacementLen);
            manualRedactStore.addRedaction(
                    historyId, isRequest, origPos, selectedText.length(), selectedText);
            added++;
        }
        persistMessageState(historyId);
        updateUndoButtons();
        renderCurrentMessage(
                requestScrollPane.getViewport().getViewPosition(),
                responseScrollPane.getViewport().getViewPosition());
        setStatus(
                String.format(
                        Constant.messages.getString("crimsonview.status.redactedalloccurrences"),
                        added));
    }

    private static int toOriginalPosition(
            int modPos,
            List<ManualRedactStore.ManualRedaction> existingRedactions,
            int replacementLen) {
        if (existingRedactions == null || existingRedactions.isEmpty()) {
            return modPos;
        }
        List<ManualRedactStore.ManualRedaction> sorted = new ArrayList<>(existingRedactions);
        sorted.sort((a, b) -> Integer.compare(a.getStart(), b.getStart()));
        int cumulativeShift = 0;
        for (ManualRedactStore.ManualRedaction r : sorted) {
            int origStart = r.getStart();
            int origLen = r.getLength();
            int modRedactionStart = origStart + cumulativeShift;
            int modRedactionEnd = modRedactionStart + replacementLen;
            if (modPos >= modRedactionEnd) {
                cumulativeShift += (replacementLen - origLen);
            } else if (modPos >= modRedactionStart) {
                return origStart + origLen;
            } else {
                return modPos - cumulativeShift;
            }
        }
        return modPos - cumulativeShift;
    }

    private List<TextAnnotation> screenshotAnnotations(List<TextAnnotation> annotations) {
        RedactConfig cfg = extension.getRedactConfig();
        Color pencilColor = new Color(cfg.getPencilScreenshotColor());
        Color highlightColor = new Color(cfg.getHighlightScreenshotColor());
        List<TextAnnotation> result = new ArrayList<>(annotations.size());
        for (TextAnnotation ann : annotations) {
            Color color =
                    (ann.getType() == TextAnnotation.Type.UNDERLINE) ? pencilColor : highlightColor;
            result.add(ann.withColor(color));
        }
        return result;
    }

    private void applyStoredOverlays(
            JTextPane pane,
            HttpMessage msg,
            boolean isRequest,
            RedactConfig cfg,
            HttpMessageRenderer rendererToUse,
            boolean forScreenshot) {
        applyStoredOverlays(
                pane, msg, isRequest, cfg, rendererToUse, forScreenshot, getHistoryId(msg));
    }

    private void applyStoredOverlays(
            JTextPane pane,
            HttpMessage msg,
            boolean isRequest,
            RedactConfig cfg,
            HttpMessageRenderer rendererToUse,
            boolean forScreenshot,
            int historyId) {
        if (historyId < 0) {
            return;
        }
        List<TextAnnotation> anns = annotationStore.getAnnotations(historyId, isRequest);
        if (!anns.isEmpty()) {
            AnnotationRenderer.applyToPane(
                    pane, forScreenshot ? screenshotAnnotations(anns) : anns);
        }
        List<ManualRedactStore.ManualRedaction> reds =
                manualRedactStore.getRedactions(historyId, isRequest);
        if (!reds.isEmpty()) {
            ManualRedactStore.applyToDocument(
                    pane.getStyledDocument(),
                    reds,
                    rendererToUse.getAttrRedacted(),
                    cfg.getReplacementText(),
                    renderRulesView(msg, isRequest, rendererToUse.getRedactConfig()));
        }
    }

    /**
     * Renders one pane with all active rules applied. A recorded selection can come from such a
     * view, even when the current render has no automatic redaction.
     */
    private static StyledDocument renderRulesView(
            HttpMessage msg, boolean isRequest, RedactConfig rules) {
        if (rules == null) {
            return null;
        }
        RedactConfig enabled = rules.copy();
        enabled.setEnabled(true);
        HttpMessageRenderer view = new HttpMessageRenderer();
        view.setRedactConfig(enabled);
        view.initAttributes();
        StyledDocument doc = new DefaultStyledDocument();
        if (isRequest) {
            view.renderRequest(doc, msg.getRequestHeader(), (HttpBody) msg.getRequestBody());
        } else {
            view.renderResponse(doc, msg.getResponseHeader(), (HttpBody) msg.getResponseBody());
        }
        return doc;
    }

    // Find

    private void restartFindDebounce() {
        if (findDebounceTimer != null && findBar != null && findBar.isVisible()) {
            findDebounceTimer.restart();
        }
    }

    private void toggleFindBar() {
        if (findBar.isVisible()) {
            closeFindBar();
        } else {
            findBar.setVisible(true);
            if (findButton != null) {
                findButton.setSelected(true);
                updateButtonStyles();
            }
            findField.requestFocusInWindow();
            findField.selectAll();
            contentArea.revalidate();
        }
    }

    private void closeFindBar() {
        if (findDebounceTimer != null) {
            findDebounceTimer.stop();
        }
        findBar.setVisible(false);
        if (findButton != null) {
            findButton.setSelected(false);
            updateButtonStyles();
        }
        clearSearchHighlights();
        contentArea.revalidate();
    }

    private void performSearch(boolean backwards) {
        String query = findField.getText();
        if (query == null || query.isEmpty()) {
            clearSearchHighlights();
            return;
        }
        boolean matchCase = findMatchCaseCheckBox.isSelected();
        boolean regex = findRegexCheckBox.isSelected();
        boolean newSearch =
                !query.equals(lastSearchQuery)
                        || matchCase != lastSearchCase
                        || regex != lastSearchRegex
                        || searchMatches.isEmpty();
        lastSearchQuery = query;
        lastSearchCase = matchCase;
        lastSearchRegex = regex;

        Pattern pattern;
        try {
            int flags = matchCase ? 0 : (Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            pattern = Pattern.compile(regex ? query : Pattern.quote(query), flags);
        } catch (PatternSyntaxException e) {
            clearSearchHighlights();
            findCountLabel.setText(Constant.messages.getString("crimsonview.find.invalid"));
            return;
        }

        if (newSearch) {
            rebuildSearchMatches(pattern);
            currentSearchIndex = chooseInitialMatchIndex(backwards ? -1 : 1);
        } else if (!searchMatches.isEmpty()) {
            currentSearchIndex =
                    Math.floorMod(currentSearchIndex + (backwards ? -1 : 1), searchMatches.size());
        }
        if (searchMatches.isEmpty()) {
            findCountLabel.setText(Constant.messages.getString("crimsonview.find.nomatch"));
            return;
        }
        highlightSearchMatches();
        focusCurrentMatch();
        findCountLabel.setText((currentSearchIndex + 1) + "/" + searchMatches.size());
    }

    private void rebuildSearchMatches(Pattern pattern) {
        clearSearchHighlights();
        try {
            collectMatchesInPane(requestPane, pattern);
            collectMatchesInPane(responsePane, pattern);
        } catch (Exception e) {
            LOGGER.debug("Search failed", e);
        }
        currentSearchIndex = 0;
    }

    private void collectMatchesInPane(JTextPane pane, Pattern pattern) {
        String text;
        try {
            text = pane.getStyledDocument().getText(0, pane.getStyledDocument().getLength());
        } catch (Exception e) {
            return;
        }
        Matcher matcher = pattern.matcher(text);
        int guard = 0;
        while (matcher.find() && guard++ < 5000) {
            if (matcher.end() > matcher.start()) {
                searchMatches.add(new SearchMatch(pane, matcher.start(), matcher.end()));
            }
        }
    }

    private int chooseInitialMatchIndex(int direction) {
        if (searchMatches.isEmpty()) {
            return 0;
        }
        JTextPane active = lastFocusedIsRequest ? requestPane : responsePane;
        int caret = active.getCaretPosition();
        if (direction >= 0) {
            for (int i = 0; i < searchMatches.size(); i++) {
                SearchMatch m = searchMatches.get(i);
                if (m.pane == active && m.start >= caret) {
                    return i;
                }
            }
            return 0;
        }
        for (int i = searchMatches.size() - 1; i >= 0; i--) {
            SearchMatch m = searchMatches.get(i);
            if (m.pane == active && m.start < caret) {
                return i;
            }
        }
        return searchMatches.size() - 1;
    }

    private void highlightSearchMatches() {
        clearSearchHighlightTags();
        Highlighter.HighlightPainter normalPainter =
                new DefaultHighlighter.DefaultHighlightPainter(new Color(255, 200, 0, 120));
        Highlighter.HighlightPainter currentPainter =
                new DefaultHighlighter.DefaultHighlightPainter(new Color(255, 120, 0, 170));
        for (int i = 0; i < searchMatches.size(); i++) {
            SearchMatch m = searchMatches.get(i);
            try {
                Object tag =
                        m.pane.getHighlighter()
                                .addHighlight(
                                        m.start,
                                        m.end,
                                        i == currentSearchIndex ? currentPainter : normalPainter);
                searchHighlightTags.add(tag);
            } catch (Exception ignored) {
            }
        }
    }

    private void clearSearchHighlightTags() {
        for (Object tag : searchHighlightTags) {
            try {
                if (tag != null) {
                    requestPane.getHighlighter().removeHighlight(tag);
                    responsePane.getHighlighter().removeHighlight(tag);
                }
            } catch (Exception ignored) {
            }
        }
        searchHighlightTags.clear();
    }

    private void clearSearchHighlights() {
        clearSearchHighlightTags();
        searchMatches.clear();
        currentSearchIndex = -1;
        if (findCountLabel != null) {
            findCountLabel.setText(" ");
        }
    }

    private void focusCurrentMatch() {
        if (currentSearchIndex < 0 || currentSearchIndex >= searchMatches.size()) {
            return;
        }
        SearchMatch m = searchMatches.get(currentSearchIndex);
        m.pane.setCaretPosition(m.start);
        try {
            java.awt.geom.Rectangle2D r = m.pane.modelToView2D(m.start);
            if (r != null) {
                m.pane.scrollRectToVisible(r.getBounds());
            }
        } catch (Exception ignored) {
        }
        lastFocusedIsRequest = (m.pane == requestPane);
    }

    // Context menu & actions

    private void showDecodedResult(String result, String title) {
        if (result == null) {
            return;
        }
        javax.swing.JTextArea textArea = new javax.swing.JTextArea(result, 16, 72);
        textArea.setEditable(false);
        textArea.setLineWrap(true);
        textArea.setWrapStyleWord(false);
        textArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        javax.swing.JScrollPane scrollPane = new javax.swing.JScrollPane(textArea);
        Object[] options = {
            Constant.messages.getString("crimsonview.button.copy"),
            Constant.messages.getString("crimsonview.button.close")
        };
        int choice =
                JOptionPane.showOptionDialog(
                        (Component) this,
                        scrollPane,
                        title,
                        JOptionPane.DEFAULT_OPTION,
                        JOptionPane.PLAIN_MESSAGE,
                        null,
                        options,
                        options[0]);
        if (choice == 0) {
            Toolkit.getDefaultToolkit()
                    .getSystemClipboard()
                    .setContents(new StringSelection(result), null);
            setStatus(Constant.messages.getString("crimsonview.status.copied"));
        }
    }

    private void addContextMenu(JTextPane textPane, boolean isRequestPane) {
        final JPopupMenu popup = new JPopupMenu();

        JMenuItem copyItem =
                new JMenuItem(Constant.messages.getString("crimsonview.button.copy"));
        copyItem.addActionListener(e -> copyPaneToClipboard(textPane, true));
        popup.add(copyItem);

        JMenuItem redactItem =
                new JMenuItem(Constant.messages.getString("crimsonview.button.redact"));
        redactItem.addActionListener(
                e -> {
                    lastFocusedIsRequest = isRequestPane;
                    redactSelection();
                });
        popup.add(redactItem);
        popup.addSeparator();

        JMenuItem markdownItem =
                new JMenuItem(Constant.messages.getString("crimsonview.button.copymarkdown"));
        markdownItem.setToolTipText(
                Constant.messages.getString("crimsonview.button.copymarkdown.tooltip"));
        markdownItem.addActionListener(e -> copyAsMarkdown(isRequestPane));
        popup.add(markdownItem);

        JMenuItem combinedMarkdownItem =
                new JMenuItem(
                        Constant.messages.getString("crimsonview.button.copymarkdown.both"));
        combinedMarkdownItem.setToolTipText(
                Constant.messages.getString("crimsonview.button.copymarkdown.both.tooltip"));
        combinedMarkdownItem.addActionListener(e -> copyAsCombinedMarkdown());
        popup.add(combinedMarkdownItem);

        JMenuItem htmlItem =
                new JMenuItem(Constant.messages.getString("crimsonview.button.copyhtml"));
        htmlItem.setToolTipText(
                Constant.messages.getString("crimsonview.button.copyhtml.tooltip"));
        htmlItem.addActionListener(e -> copyAsHtml(isRequestPane));
        popup.add(htmlItem);

        popup.addSeparator();

        JMenuItem decodeJwtItem =
                new JMenuItem(Constant.messages.getString("crimsonview.button.decodejwt"));
        decodeJwtItem.addActionListener(
                e -> {
                    String sel = textPane.getSelectedText();
                    if (sel != null && !sel.isEmpty()) {
                        showDecodedResult(
                                SelectionDecoder.decodeJwt(sel),
                                Constant.messages.getString("crimsonview.dialog.decoded.jwt"));
                    }
                });
        popup.add(decodeJwtItem);

        JMenuItem decodeBase64Item =
                new JMenuItem(Constant.messages.getString("crimsonview.button.decodebase64"));
        decodeBase64Item.addActionListener(
                e -> {
                    String sel = textPane.getSelectedText();
                    if (sel != null && !sel.isEmpty()) {
                        showDecodedResult(
                                SelectionDecoder.decodeBase64(sel),
                                Constant.messages.getString("crimsonview.dialog.decoded.base64"));
                    }
                });
        popup.add(decodeBase64Item);

        JMenuItem decodeUrlItem =
                new JMenuItem(Constant.messages.getString("crimsonview.button.decodeurl"));
        decodeUrlItem.addActionListener(
                e -> {
                    String sel = textPane.getSelectedText();
                    if (sel != null && !sel.isEmpty()) {
                        showDecodedResult(
                                SelectionDecoder.decodeUrl(sel),
                                Constant.messages.getString("crimsonview.dialog.decoded.url"));
                    }
                });
        popup.add(decodeUrlItem);

        JMenuItem curlItem = null;
        JMenuItem resendItem = null;
        if (isRequestPane) {
            popup.addSeparator();
            curlItem =
                    new JMenuItem(Constant.messages.getString("crimsonview.button.copycurl"));
            curlItem.setToolTipText(
                    Constant.messages.getString("crimsonview.button.copycurl.tooltip"));
            curlItem.addActionListener(
                    e -> {
                        String curl = buildCurlCommand();
                        if (curl != null) {
                            Toolkit.getDefaultToolkit()
                                    .getSystemClipboard()
                                    .setContents(new StringSelection(curl), null);
                            setStatus(
                                    Constant.messages.getString("crimsonview.status.curlcopied"));
                        }
                    });
            popup.add(curlItem);

            resendItem =
                    new JMenuItem(Constant.messages.getString("crimsonview.button.resend"));
            resendItem.setToolTipText(
                    Constant.messages.getString("crimsonview.button.resend.tooltip"));
            resendItem.addActionListener(e -> openInRequestEditor());
            popup.add(resendItem);
        }

        popup.addSeparator();

        String screenshotSingleKey =
                isRequestPane
                        ? "crimsonview.button.copyscreenshot.request"
                        : "crimsonview.button.copyscreenshot.response";
        JMenuItem screenshotSingleItem =
                new JMenuItem(Constant.messages.getString(screenshotSingleKey));
        screenshotSingleItem.addActionListener(
                e -> copySinglePaneScreenshotToClipboard(isRequestPane));
        popup.add(screenshotSingleItem);

        JMenuItem screenshotBothItem =
                new JMenuItem(Constant.messages.getString("crimsonview.button.copyscreenshot.both"));
        screenshotBothItem.addActionListener(e -> copyBothPanesScreenshotToClipboard());
        popup.add(screenshotBothItem);

        JMenuItem copyCurrentViewItem =
                new JMenuItem(Constant.messages.getString("crimsonview.button.copycurrentview"));
        copyCurrentViewItem.setToolTipText(
                Constant.messages.getString("crimsonview.button.copycurrentview.tooltip"));
        copyCurrentViewItem.addActionListener(e -> copyCurrentViewToClipboard());
        popup.add(copyCurrentViewItem);

        JMenuItem previewScreenshotItem =
                new JMenuItem(
                        Constant.messages.getString("crimsonview.button.previewscreenshot"));
        previewScreenshotItem.setToolTipText(
                Constant.messages.getString("crimsonview.button.previewscreenshot.tooltip"));
        previewScreenshotItem.addActionListener(e -> previewScreenshot());
        popup.add(previewScreenshotItem);

        JMenuItem saveScreenshotItem =
                new JMenuItem(Constant.messages.getString("crimsonview.button.savescreenshot"));
        saveScreenshotItem.addActionListener(e -> takeScreenshot());
        popup.add(saveScreenshotItem);

        final JMenuItem finalCurlItem = curlItem;
        final JMenuItem finalResendItem = resendItem;

        textPane.addMouseListener(
                new MouseAdapter() {
                    @Override
                    public void mousePressed(MouseEvent e) {
                        showPopup(e);
                    }

                    @Override
                    public void mouseReleased(MouseEvent e) {
                        showPopup(e);
                    }

                    private void showPopup(MouseEvent e) {
                        if (e.isPopupTrigger()) {
                            boolean hasMessage = (currentMessage != null);
                            boolean hasSelection =
                                    (textPane.getSelectedText() != null
                                            && !textPane.getSelectedText().isEmpty());
                            redactItem.setEnabled(hasSelection && hasMessage);
                            markdownItem.setEnabled(hasMessage);
                            combinedMarkdownItem.setEnabled(hasMessage);
                            htmlItem.setEnabled(hasMessage);
                            decodeJwtItem.setEnabled(hasSelection);
                            decodeBase64Item.setEnabled(hasSelection);
                            decodeUrlItem.setEnabled(hasSelection);
                            if (finalCurlItem != null) {
                                finalCurlItem.setEnabled(hasMessage);
                            }
                            if (finalResendItem != null) {
                                finalResendItem.setEnabled(hasMessage);
                            }
                            screenshotSingleItem.setEnabled(hasMessage);
                            screenshotBothItem.setEnabled(hasMessage);
                            copyCurrentViewItem.setEnabled(hasMessage);
                            previewScreenshotItem.setEnabled(hasMessage);
                            saveScreenshotItem.setEnabled(hasMessage);
                            popup.show(e.getComponent(), e.getX(), e.getY());
                        }
                    }
                });
    }

    private void showExportMenu() {
        JPopupMenu menu = new JPopupMenu();
        boolean hasMessage = currentMessage != null;
        JMenuItem preview =
                new JMenuItem(Constant.messages.getString("crimsonview.button.previewscreenshot"));
        preview.setToolTipText(
                Constant.messages.getString("crimsonview.button.previewscreenshot.tooltip"));
        preview.setEnabled(hasMessage);
        preview.addActionListener(e -> previewScreenshot());
        menu.add(preview);
        menu.addSeparator();

        JMenuItem copyImage =
                new JMenuItem(Constant.messages.getString("crimsonview.button.copyscreenshot.both"));
        copyImage.setEnabled(hasMessage);
        copyImage.addActionListener(e -> copyBothPanesScreenshotToClipboard());
        menu.add(copyImage);

        JMenuItem copyView =
                new JMenuItem(Constant.messages.getString("crimsonview.button.copycurrentview"));
        copyView.setEnabled(hasMessage);
        copyView.addActionListener(e -> copyCurrentViewToClipboard());
        menu.add(copyView);

        JMenuItem savePng =
                new JMenuItem(Constant.messages.getString("crimsonview.button.savescreenshot"));
        savePng.setEnabled(hasMessage);
        savePng.addActionListener(e -> takeScreenshot());
        menu.add(savePng);

        menu.addSeparator();
        JMenuItem copyMarkdown =
                new JMenuItem(Constant.messages.getString("crimsonview.button.copymarkdown.both"));
        copyMarkdown.setEnabled(hasMessage);
        copyMarkdown.addActionListener(e -> copyAsCombinedMarkdown());
        menu.add(copyMarkdown);

        JMenuItem copyHtml =
                new JMenuItem(Constant.messages.getString("crimsonview.button.copyhtmlboth"));
        copyHtml.setEnabled(hasMessage);
        copyHtml.addActionListener(e -> copyBothAsHtml());
        menu.add(copyHtml);

        JMenuItem copyCurl =
                new JMenuItem(Constant.messages.getString("crimsonview.button.copycurl"));
        copyCurl.setEnabled(hasMessage);
        copyCurl.addActionListener(
                e -> {
                    String curl = buildCurlCommand();
                    if (curl != null) {
                        Toolkit.getDefaultToolkit()
                                .getSystemClipboard()
                                .setContents(new StringSelection(curl), null);
                        setStatus(
                                Constant.messages.getString("crimsonview.status.curlcopied"));
                    }
                });
        menu.add(copyCurl);

        menu.show(exportButton, 0, exportButton.getHeight());
    }

    private void copyFocusedPaneToClipboard() {
        JTextPane pane = lastFocusedIsRequest ? requestPane : responsePane;
        copyPaneToClipboard(pane, true);
    }

    private void copyPaneToClipboard(JTextPane pane, boolean announce) {
        String selected = pane.getSelectedText();
        try {
            if (selected != null && !selected.isEmpty()) {
                Toolkit.getDefaultToolkit()
                        .getSystemClipboard()
                        .setContents(new StringSelection(selected), null);
                if (announce) {
                    setStatus(Constant.messages.getString("crimsonview.status.copied"));
                }
            } else {
                String allText = pane.getText();
                if (allText != null && !allText.isEmpty()) {
                    Toolkit.getDefaultToolkit()
                            .getSystemClipboard()
                            .setContents(new StringSelection(allText), null);
                    if (announce) {
                        setStatus(
                                Constant.messages.getString("crimsonview.status.copiedall"));
                    }
                }
            }
        } catch (Exception ex) {
            LOGGER.info("Failed to copy text to clipboard", ex);
        }
    }

    private void openInRequestEditor() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        try {
            Control control = Control.getSingleton();
            ExtensionLoader loader = (control != null) ? control.getExtensionLoader() : null;
            Object extRequester =
                    (loader != null) ? loader.getExtension("ExtensionRequester") : null;
            if (extRequester == null && loader != null) {
                extRequester = loader.getExtension("ExtensionManualRequestEditor");
            }
            if (extRequester == null) {
                setStatus(
                        Constant.messages.getString("crimsonview.status.norequester"));
                return;
            }
            HttpMessage clone = msg.cloneRequest();
            Method displayMethod = null;
            for (Method m : extRequester.getClass().getMethods()) {
                if (m.getName().equals("displayMessage")
                        && m.getParameterCount() == 1
                        && org.zaproxy.zap.extension.httppanel.Message.class.isAssignableFrom(
                                m.getParameterTypes()[0])) {
                    displayMethod = m;
                    break;
                }
            }
            if (displayMethod == null) {
                setStatus(
                        Constant.messages.getString("crimsonview.status.resendfailed"));
                return;
            }
            displayMethod.invoke(extRequester, clone);
            setStatus(
                    Constant.messages.getString("crimsonview.status.resendopened"));
        } catch (Exception e) {
            LOGGER.debug("Failed to open request editor", e);
            setStatus(
                    Constant.messages.getString("crimsonview.status.resendfailed"));
        }
    }

    // Exports

    private String redactPlain(String text, RedactConfig config) {
        if (text == null) {
            return null;
        }
        return BodyBeautifier.redactBodyPlain(text, config);
    }

    private String redactLine(String line, RedactConfig config) {
        return redactPlain(line, config);
    }

    private boolean hasManualRedactions(HttpMessage msg, boolean isRequest) {
        int id = getHistoryId(msg);
        return id >= 0 && !manualRedactStore.getRedactions(id, isRequest).isEmpty();
    }

    private boolean hasAnnotationsOrManual(HttpMessage msg, boolean isRequest) {
        int id = getHistoryId(msg);
        if (id < 0) {
            return false;
        }
        return !annotationStore.getAnnotations(id, isRequest).isEmpty()
                || !manualRedactStore.getRedactions(id, isRequest).isEmpty();
    }

    private String buildCurlCommand() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return null;
        }
        try {
            RedactConfig config = extension.getRedactConfig();
            if (hasManualRedactions(msg, true)) {
                String liveText = requestPane.getText();
                return curlFromRequestText(liveText, config);
            }
            HttpRequestHeader header = msg.getRequestHeader();
            if (header == null) {
                return null;
            }
            String method = header.getMethod();
            String uri;
            try {
                uri = header.getURI().toString();
            } catch (Exception e) {
                return null;
            }
            List<String> headerLines = new ArrayList<>();
            List<HttpHeaderField> headers = header.getHeaders();
            if (headers != null) {
                for (HttpHeaderField field : headers) {
                    String name = field.getName();
                    if (name == null) {
                        continue;
                    }
                    String lower = name.toLowerCase(Locale.ROOT);
                    if (lower.equals("host") || lower.equals("content-length")) {
                        continue;
                    }
                    String value = field.getValue() != null ? field.getValue() : "";
                    headerLines.add(redactLine(name + ": " + value, config));
                }
            }
            HttpRequestBody body = msg.getRequestBody();
            String bodyStr = "";
            if (body != null && body.length() > 0) {
                bodyStr = BodyBeautifier.redactForExport(body.toString(), config, 100_000);
            }
            return formatCurl(
                    method != null ? method : "GET",
                    redactPlain(uri, config),
                    headerLines,
                    bodyStr);
        } catch (Exception e) {
            LOGGER.debug("Failed to build cURL", e);
            return null;
        }
    }

    private String curlFromRequestText(String liveRequestText, RedactConfig config) {
        String normalised = liveRequestText.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalised.split("\n", -1);
        if (lines.length == 0 || lines[0].trim().isEmpty()) {
            return null;
        }
        String[] requestLine = lines[0].trim().split("\\s+", 3);
        String method = requestLine.length > 0 ? requestLine[0] : "GET";
        String uri = requestLine.length > 1 ? requestLine[1] : "/";
        List<String> headers = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        boolean inHeaders = true;
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            if (inHeaders && line.isEmpty()) {
                inHeaders = false;
                continue;
            }
            if (inHeaders) {
                String lower = line.toLowerCase(Locale.ROOT);
                if (lower.startsWith("host:") || lower.startsWith("content-length:")) {
                    continue;
                }
                headers.add(line);
            } else {
                if (body.length() > 0) {
                    body.append('\n');
                }
                body.append(line);
            }
        }
        return formatCurl(
                method, redactPlain(uri, config), headers, redactPlain(body.toString(), config));
    }

    private String formatCurl(String method, String uri, List<String> headerLines, String body) {
        // -g stops curl from reading [ ] in the URL as a range.
        StringBuilder sb = new StringBuilder("curl -g");
        boolean hasBody = body != null && !body.isEmpty();
        boolean needMethod = !method.equalsIgnoreCase("GET") || hasBody;
        if (needMethod) {
            sb.append(" -X ").append(shellQuote(method));
        }
        for (String line : headerLines) {
            sb.append(" -H ").append(shellQuote(line));
        }
        if (hasBody) {
            sb.append(" --data-raw ").append(shellQuote(body));
        }
        sb.append(" ").append(shellQuote(uri != null ? uri : "/"));
        return sb.toString();
    }

    private static String shellQuote(String s) {
        if (s == null) {
            return "''";
        }
        return "'" + s.replace("'", "'\\''") + "'";
    }

    private void copyAsMarkdown(boolean isRequest) {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        try {
            String markdown;
            if (hasAnnotationsOrManual(msg, isRequest)) {
                JTextPane pane = isRequest ? requestPane : responsePane;
                String title =
                        isRequest
                                ? Constant.messages.getString("crimsonview.panel.request.label")
                                : Constant.messages.getString("crimsonview.panel.response.label");
                markdown = buildAnnotatedMarkdown(pane, title);
            } else {
                markdown = isRequest ? buildRequestMarkdown(msg) : buildResponseMarkdown(msg);
            }
            if (markdown != null && !markdown.isEmpty()) {
                Toolkit.getDefaultToolkit()
                        .getSystemClipboard()
                        .setContents(new StringSelection(markdown), null);
                setStatus(
                        Constant.messages.getString("crimsonview.status.markdowncopied"));
            }
        } catch (Exception e) {
            setStatus(
                    Constant.messages.getString("crimsonview.status.markdownfailed"));
        }
    }

    private String buildCombinedMarkdown(HttpMessage msg) {
        if (msg == null) {
            return null;
        }
        try {
            boolean annotated =
                    hasAnnotationsOrManual(msg, true) || hasAnnotationsOrManual(msg, false);
            StringBuilder sb = new StringBuilder();
            if (annotated) {
                sb.append(
                        buildAnnotatedMarkdown(
                                requestPane,
                                Constant.messages.getString("crimsonview.panel.request.label")));
                sb.append('\n');
                sb.append(
                        buildAnnotatedMarkdown(
                                responsePane,
                                Constant.messages.getString("crimsonview.panel.response.label")));
            } else {
                sb.append("# ")
                        .append(Constant.messages.getString("crimsonview.export.message"))
                        .append("\n\n");
                String req = buildRequestMarkdown(msg);
                if (req != null) {
                    sb.append(req);
                }
                String resp = buildResponseMarkdown(msg);
                if (resp != null) {
                    sb.append(resp);
                }
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private void copyAsCombinedMarkdown() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        try {
            String markdown = buildCombinedMarkdown(msg);
            if (markdown != null && !markdown.isEmpty()) {
                Toolkit.getDefaultToolkit()
                        .getSystemClipboard()
                        .setContents(new StringSelection(markdown), null);
                setStatus(
                        Constant.messages.getString("crimsonview.status.markdowncopied"));
            }
        } catch (Exception e) {
            setStatus(
                    Constant.messages.getString("crimsonview.status.markdownfailed"));
        }
    }

    private void copyAsHtml(boolean isRequest) {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        try {
            JTextPane pane = isRequest ? requestPane : responsePane;
            String title =
                    isRequest
                            ? Constant.messages.getString("crimsonview.panel.request.label")
                            : Constant.messages.getString("crimsonview.panel.response.label");
            String html = buildAnnotatedHtml(pane, title, isRequest);
            if (!html.isEmpty()) {
                setHtmlClipboard(html);
                setStatus(Constant.messages.getString("crimsonview.status.htmlcopied"));
            }
        } catch (Exception e) {
            setStatus(Constant.messages.getString("crimsonview.status.htmlfailed"));
        }
    }

    private void copyBothAsHtml() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        try {
            String req =
                    buildAnnotatedHtml(
                            requestPane,
                            Constant.messages.getString("crimsonview.panel.request.label"),
                            true);
            String resp =
                    buildAnnotatedHtml(
                            responsePane,
                            Constant.messages.getString("crimsonview.panel.response.label"),
                            false);
            String html = "<html><body>\n" + req + "\n" + resp + "\n</body></html>\n";
            setHtmlClipboard(html);
            setStatus(Constant.messages.getString("crimsonview.status.htmlcopied"));
        } catch (Exception e) {
            setStatus(Constant.messages.getString("crimsonview.status.htmlfailed"));
        }
    }

    private void setHtmlClipboard(String html) {
        DataFlavor htmlFlavor;
        try {
            htmlFlavor = new DataFlavor("text/html; class=java.lang.String; charset=UTF-8");
        } catch (Exception e) {
            htmlFlavor = null;
        }
        final DataFlavor finalHtmlFlavor = htmlFlavor;
        Transferable transferable =
                new Transferable() {
                    private final DataFlavor[] flavors =
                            (finalHtmlFlavor != null)
                                    ? new DataFlavor[] {finalHtmlFlavor, DataFlavor.stringFlavor}
                                    : new DataFlavor[] {DataFlavor.stringFlavor};

                    @Override
                    public DataFlavor[] getTransferDataFlavors() {
                        return flavors.clone();
                    }

                    @Override
                    public boolean isDataFlavorSupported(DataFlavor flavor) {
                        if (finalHtmlFlavor != null && flavors[0].equals(flavor)) {
                            return true;
                        }
                        return DataFlavor.stringFlavor.equals(flavor);
                    }

                    @Override
                    public Object getTransferData(DataFlavor flavor)
                            throws UnsupportedFlavorException, IOException {
                        if (isDataFlavorSupported(flavor)) {
                            return html;
                        }
                        throw new UnsupportedFlavorException(flavor);
                    }
                };
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(transferable, null);
    }

    private String buildAnnotatedHtml(JTextPane pane, String sectionTitle, boolean isRequest) {
        StyledDocument doc = pane.getStyledDocument();
        int docLen = doc.getLength();
        if (docLen == 0) {
            return "";
        }
        boolean light = isLightModeEnabled();
        String bgColorHtml =
                String.format(
                        "#%02x%02x%02x",
                        getBgColor().getRed(),
                        getBgColor().getGreen(),
                        getBgColor().getBlue());
        int fontSize = extension.getRedactConfig().getFontSize();
        String defaultFg = light ? "#32323c" : "#abb2bf";

        Map<Integer, String> calloutLabels = new HashMap<>();
        HttpMessage msg = currentMessage;
        int historyId = (msg != null) ? getHistoryId(msg) : -1;
        if (historyId >= 0) {
            for (TextAnnotation ann : annotationStore.getAnnotations(historyId, isRequest)) {
                if (ann.getType() == TextAnnotation.Type.CALLOUT && ann.getLabel() != null) {
                    calloutLabels.put(ann.getStart(), ann.getLabel());
                }
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("<div class=\"crimsonview-section\">\n");
        sb.append("<h2>").append(escapeHtml(sectionTitle)).append("</h2>\n");
        sb.append("<pre style=\"font-family: Monospaced, monospace; font-size: ")
                .append(fontSize)
                .append("px; background: ")
                .append(bgColorHtml)
                .append("; color: ")
                .append(defaultFg)
                .append("; padding: 8px; border-radius: 4px; overflow-x: auto;\">\n");

        int pos = 0;
        while (pos < docLen) {
            javax.swing.text.Element run = doc.getCharacterElement(pos);
            int runEnd = Math.min(run.getEndOffset(), docLen);
            AttributeSet attrs = run.getAttributes();
            Color fg = StyleConstants.getForeground(attrs);
            Color bg = StyleConstants.getBackground(attrs);
            boolean underline = StyleConstants.isUnderline(attrs);
            boolean bold = StyleConstants.isBold(attrs);

            String text;
            try {
                text = doc.getText(pos, runEnd - pos);
            } catch (Exception e) {
                break;
            }

            String label = calloutLabels.get(pos);
            if (label != null) {
                sb.append(
                                "<sup style=\"background: #c94f5e; color: white; border-radius: 8px; padding: 1px 4px;\">")
                        .append(escapeHtml(label))
                        .append("</sup>");
            }

            StringBuilder style = new StringBuilder();
            if (fg != null) {
                style.append("color: rgb(")
                        .append(fg.getRed())
                        .append(",")
                        .append(fg.getGreen())
                        .append(",")
                        .append(fg.getBlue())
                        .append(");");
            }
            if (hasHighlight(attrs, getBgColor())) {
                style.append(" background: rgba(")
                        .append(bg.getRed())
                        .append(",")
                        .append(bg.getGreen())
                        .append(",")
                        .append(bg.getBlue())
                        .append(",")
                        .append(bg.getAlpha() / 255.0)
                        .append(");");
            }
            if (underline) {
                style.append(" text-decoration: underline;");
            }
            if (bold) {
                style.append(" font-weight: bold;");
            }

            sb.append("<span style=\"").append(style).append("\">");
            sb.append(escapeHtml(text));
            sb.append("</span>");

            pos = runEnd;
        }
        sb.append("\n</pre>\n</div>\n");
        return sb.toString();
    }

    /**
     * Returns true when the run has a highlight colour. A run with no background attribute
     * reports black, so check that the attribute exists.
     */
    static boolean hasHighlight(AttributeSet attrs, Color paneColor) {
        if (!attrs.isDefined(StyleConstants.Background)) {
            return false;
        }
        Color bg = StyleConstants.getBackground(attrs);
        return !bg.equals(paneColor) && !bg.equals(Color.WHITE) && bg.getAlpha() > 0;
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private String buildRequestMarkdown(HttpMessage msg) {
        if (msg == null) {
            return null;
        }
        try {
            HttpRequestHeader header = msg.getRequestHeader();
            HttpRequestBody httpRequestBody = msg.getRequestBody();
            StringBuilder sb = new StringBuilder();
            sb.append("## ")
                    .append(Constant.messages.getString("crimsonview.panel.request.label"))
                    .append("\n\n```http\n");

            String method = header.getMethod();
            String uri;
            try {
                uri = header.getURI().toString();
            } catch (Exception e) {
                uri = "/";
            }
            String version = header.getVersion();
            RedactConfig config = extension.getRedactConfig();

            sb.append((method != null) ? method : "GET")
                    .append(" ")
                    .append(redactPlain((uri != null) ? uri : "/", config))
                    .append(" ")
                    .append((version != null) ? version : "HTTP/1.1")
                    .append("\n");

            List<HttpHeaderField> headers = header.getHeaders();
            if (headers != null) {
                for (HttpHeaderField field : headers) {
                    String name = field.getName();
                    String value = field.getValue();
                    if (name != null && value != null) {
                        sb.append(redactLine(name + ": " + value, config)).append("\n");
                    }
                }
            }
            sb.append("```\n");

            if (httpRequestBody != null && httpRequestBody.length() > 0) {
                String contentType = header.getHeader("Content-Type");
                String pretty = prettyPrintBody(contentType, (HttpBody) httpRequestBody);
                String bodyStr = BodyBeautifier.redactForExport(pretty, config, 100_000);
                if (pretty.length() > 100_000) {
                    bodyStr = bodyStr + "\n...[truncated]";
                }
                appendMarkdownBody(sb, contentType, bodyStr);
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private String buildResponseMarkdown(HttpMessage msg) {
        if (msg == null) {
            return null;
        }
        try {
            HttpResponseHeader header = msg.getResponseHeader();
            HttpResponseBody httpResponseBody = msg.getResponseBody();
            StringBuilder sb = new StringBuilder();
            sb.append("## ")
                    .append(Constant.messages.getString("crimsonview.panel.response.label"))
                    .append("\n\n```http\n");

            String version = header.getVersion();
            int statusCode = header.getStatusCode();
            String reason = header.getReasonPhrase();
            RedactConfig config = extension.getRedactConfig();

            sb.append((version != null) ? version : "HTTP/1.1")
                    .append(" ")
                    .append(statusCode)
                    .append(" ")
                    .append((reason != null) ? redactPlain(reason, config) : "")
                    .append("\n");

            List<HttpHeaderField> headers = header.getHeaders();
            if (headers != null) {
                for (HttpHeaderField field : headers) {
                    String name = field.getName();
                    String value = field.getValue();
                    if (name != null && value != null) {
                        sb.append(redactLine(name + ": " + value, config)).append("\n");
                    }
                }
            }
            sb.append("```\n");

            if (httpResponseBody != null && httpResponseBody.length() > 0) {
                String contentType = header.getHeader("Content-Type");
                String pretty = prettyPrintBody(contentType, (HttpBody) httpResponseBody);
                String bodyStr = BodyBeautifier.redactForExport(pretty, config, 100_000);
                if (pretty.length() > 100_000) {
                    bodyStr = bodyStr + "\n...[truncated]";
                }
                appendMarkdownBody(sb, contentType, bodyStr);
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private void appendMarkdownBody(StringBuilder sb, String contentType, String bodyStr) {
        String lang = detectBodyLanguage(contentType, bodyStr);
        if (lang != null) {
            sb.append("```").append(lang).append("\n");
        } else {
            sb.append("```\n");
        }
        sb.append(bodyStr).append("\n```\n");
    }

    private String detectBodyLanguage(String contentType, String bodyStr) {
        if (contentType == null) {
            if (bodyStr != null) {
                String trimmed = bodyStr.trim();
                if (trimmed.startsWith("{")) {
                    return "json";
                }
                if (trimmed.startsWith("<")) {
                    return "xml";
                }
                if (trimmed.startsWith("[")) {
                    return "json";
                }
            }
            return null;
        }
        String lower = contentType.toLowerCase(Locale.ROOT);
        if (lower.contains("application/json") || lower.contains("text/json")) {
            return "json";
        }
        if (lower.contains("application/xml")
                || lower.contains("text/xml")
                || (lower.contains("application/") && lower.contains("+xml"))) {
            return "xml";
        }
        if (lower.contains("text/html")) {
            return "html";
        }
        if (bodyStr != null && bodyStr.trim().startsWith("{")) {
            return "json";
        }
        return null;
    }

    private String buildAnnotatedMarkdown(JTextPane pane, String sectionTitle) {
        StyledDocument doc = pane.getStyledDocument();
        int docLen = doc.getLength();
        if (docLen == 0) {
            return "";
        }
        List<int[]> segments = new ArrayList<>();
        int pos = 0;
        int currentType = -1;
        int segStart = 0;
        while (pos < docLen) {
            javax.swing.text.Element run = doc.getCharacterElement(pos);
            int runEnd = Math.min(run.getEndOffset(), docLen);
            AttributeSet attrs = run.getAttributes();
            boolean isUnderline = StyleConstants.isUnderline(attrs);
            int type = isUnderline ? 1 : (hasHighlight(attrs, getBgColor()) ? 2 : 0);
            if (type != currentType) {
                if (currentType >= 0) {
                    segments.add(new int[] {segStart, pos, currentType});
                }
                segStart = pos;
                currentType = type;
            }
            pos = runEnd;
        }
        if (currentType >= 0) {
            segments.add(new int[] {segStart, docLen, currentType});
        }

        StringBuilder sb = new StringBuilder();
        sb.append("## ").append(sectionTitle).append("\n\n");
        boolean inCodeBlock = false;
        for (int[] seg : segments) {
            String text;
            try {
                text = doc.getText(seg[0], seg[1] - seg[0]);
            } catch (Exception e) {
                continue;
            }
            int type = seg[2];
            if (type == 0) {
                if (!inCodeBlock) {
                    sb.append("\n```\n");
                    inCodeBlock = true;
                }
                sb.append(text);
            } else {
                if (inCodeBlock) {
                    sb.append("\n```\n");
                    inCodeBlock = false;
                }
                String normalised = text.replace("\r\n", "\n").replace('\r', '\n');
                String[] paragraphs = normalised.split("\n\\s*\n");
                boolean firstPara = true;
                for (String para : paragraphs) {
                    if (para.isEmpty()) {
                        continue;
                    }
                    if (!firstPara) {
                        sb.append("\n\n");
                    }
                    firstPara = false;
                    para = para.replace("\n", "  \n");
                    if (type == 1) {
                        sb.append("[").append(para).append("]{.underline}");
                    } else {
                        sb.append("**")
                                .append(para.replace("*", "\\*").replace("_", "\\_"))
                                .append("**");
                    }
                }
            }
        }
        if (inCodeBlock) {
            sb.append("\n```\n");
        }
        sb.append("\n");
        return sb.toString();
    }

    /**
     * Builds the caption from the first line of the rendered pane. That line has all redactions,
     * so the caption cannot show more than the pane.
     */
    static String buildCaption(StyledDocument doc, boolean isRequest, Instant timestamp) {
        String line = "";
        try {
            String text = doc.getText(0, Math.min(doc.getLength(), 2_000));
            int end = text.indexOf('\n');
            line = end < 0 ? text : text.substring(0, end);
        } catch (BadLocationException ignored) {
            // The caption then shows the time only.
        }
        // Remove the protocol version. The caption does not show it.
        line =
                isRequest
                        ? line.replaceFirst(" HTTP/[0-9.]+$", "")
                        : line.replaceFirst("^HTTP/[0-9.]+ ", "");
        StringBuilder sb = new StringBuilder(line);
        sb.append("  |  ").append(timestamp.toString());
        if (sb.length() > 200) {
            sb.setLength(200);
        }
        return sb.toString();
    }

    private static void drawCaption(
            Graphics2D g2d,
            boolean lightMode,
            Font baseFont,
            int captionHeight,
            String captionText,
            int x,
            int y,
            int maxWidth) {
        if (captionHeight <= 0 || captionText == null) {
            return;
        }
        Font captionFont =
                (baseFont != null)
                        ? baseFont.deriveFont(Font.PLAIN, 10.0f)
                        : new Font(Font.MONOSPACED, Font.PLAIN, 10);
        g2d.setColor(lightMode ? new Color(120, 120, 120) : new Color(160, 168, 180));
        g2d.setFont(captionFont);
        FontMetrics fm = g2d.getFontMetrics();
        String text = captionText;
        if (maxWidth > 0 && fm.stringWidth(text) > maxWidth) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < text.length(); i++) {
                if (fm.stringWidth(sb.toString() + text.charAt(i) + "…") > maxWidth) {
                    break;
                }
                sb.append(text.charAt(i));
            }
            text = sb + "…";
        }
        g2d.drawString(text, x, y);
    }

    private String prettyPrintBody(String contentType, HttpBody body) {
        if (body == null || body.length() == 0) {
            return "";
        }
        try {
            String charset = BodyBeautifier.extractCharset(contentType);
            String bodyStr = BodyBeautifier.bytesToString(body.getBytes(), charset);
            if (contentType == null) {
                return bodyStr;
            }
            String lower = contentType.toLowerCase(Locale.ROOT);
            if ((lower.contains("application/json") || lower.contains("text/json"))
                    && bodyStr.length() <= 300000) {
                return BodyBeautifier.prettyPrintJson(bodyStr);
            }
            if ((lower.contains("application/xml")
                            || lower.contains("text/xml")
                            || (lower.contains("application/") && lower.contains("+xml")))
                    && bodyStr.length() <= 50000) {
                return BodyBeautifier.prettyPrintXml(bodyStr);
            }
            return bodyStr;
        } catch (Exception e) {
            return body.toString();
        }
    }

    // Screenshot support

    /**
     * Renders the message identified by a history id to a PNG file without touching the live
     * display. Safe to call from API threads (serialized and uses the explicit history id).
     */
    public void renderMessageScreenshotToFile(int historyId, File outputFile) throws IOException {
        synchronized (apiRenderLock) {
            org.parosproxy.paros.db.RecordHistory record;
            try {
                record = Model.getSingleton().getDb().getTableHistory().read(historyId);
            } catch (org.parosproxy.paros.db.DatabaseException e) {
                throw new IOException("Failed to read history id " + historyId, e);
            }
            if (record == null) {
                throw new IOException("No history message for id " + historyId);
            }
            HttpMessage msg = record.getHttpMessage();
            if (msg == null) {
                throw new IOException("History message " + historyId + " is empty");
            }
            File parent = outputFile.getAbsoluteFile().getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("Could not create output directory " + parent);
            }
            // The user can have stored redactions for a message that was not opened.
            loadPersistentIfNeeded(historyId);
            BufferedImage image = renderScreenshot(msg, historyId);
            if (image == null) {
                throw new IOException("Failed to render screenshot for history id " + historyId);
            }
            boolean written = ImageIO.write(image, "png", outputFile);
            if (!written) {
                throw new IOException("No appropriate writer found for PNG format");
            }
        }
    }

    private void previewScreenshot() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        final int historyId = getHistoryId(msg);
        setStatus(Constant.messages.getString("crimsonview.status.screenshotrendering"));
        try {
            getScreenshotExecutor()
                    .execute(
                            () -> {
                                try {
                                    BufferedImage image =
                                            renderScreenshotFromWorker(msg, historyId);
                                    if (image == null) {
                                        throw new IOException("Render returned null");
                                    }
                                    SwingUtilities.invokeLater(
                                            () -> showScreenshotPreview(msg, historyId, image));
                                } catch (Exception e) {
                                    LOGGER.error("Failed to render screenshot preview", e);
                                    SwingUtilities.invokeLater(
                                            () ->
                                                    setStatus(
                                                            Constant.messages.getString(
                                                                    "crimsonview.status.screenshotfailed")));
                                }
                            });
        } catch (Exception e) {
            setStatus(Constant.messages.getString("crimsonview.status.screenshotfailed"));
        }
    }

    private void showScreenshotPreview(HttpMessage msg, int historyId, BufferedImage image) {
        int maxW = 900;
        int maxH = 520;
        double scale =
                Math.min(
                        1.0,
                        Math.min(
                                maxW / (double) Math.max(1, image.getWidth()),
                                maxH / (double) Math.max(1, image.getHeight())));
        java.awt.Image previewImage =
                (scale >= 0.999)
                        ? image
                        : image.getScaledInstance(
                                Math.max(1, (int) Math.round(image.getWidth() * scale)),
                                Math.max(1, (int) Math.round(image.getHeight() * scale)),
                                java.awt.Image.SCALE_SMOOTH);
        JLabel previewLabel = new JLabel(new ImageIcon(previewImage));
        previewLabel.setBorder(BorderFactory.createLineBorder(getBorderColor()));
        JScrollPane scroll = new JScrollPane(previewLabel);
        scroll.setPreferredSize(
                new Dimension(
                        Math.min(maxW + 24, Math.max(240, previewLabel.getPreferredSize().width + 24)),
                        Math.min(maxH + 24, Math.max(160, previewLabel.getPreferredSize().height + 24))));
        scroll.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

        RedactConfig cfg = extension.getRedactConfig();
        int annotationCount =
                historyId >= 0
                        ? annotationStore.getAnnotations(historyId, true).size()
                                + annotationStore.getAnnotations(historyId, false).size()
                        : 0;
        String info =
                String.format(
                        Constant.messages.getString("crimsonview.dialog.preview.info"),
                        image.getWidth(),
                        image.getHeight(),
                        Constant.messages.getString(
                                cfg.isLightModeScreenshots()
                                        ? "crimsonview.dialog.preview.light"
                                        : "crimsonview.dialog.preview.dark"),
                        Constant.messages.getString(
                                cfg.isRedactScreenshots()
                                        ? "crimsonview.status.redaction.on"
                                        : "crimsonview.status.redaction.off"),
                        annotationCount);
        JLabel infoLabel = new JLabel(info);
        infoLabel.setBorder(BorderFactory.createEmptyBorder(8, 8, 4, 8));

        JPanel buttons = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 6, 6));
        JButton copyButtonDialog =
                new JButton(Constant.messages.getString("crimsonview.button.copy"));
        JButton saveButtonDialog =
                new JButton(Constant.messages.getString("crimsonview.button.savescreenshot"));
        JButton closeButtonDialog =
                new JButton(Constant.messages.getString("crimsonview.button.close"));
        buttons.add(copyButtonDialog);
        buttons.add(saveButtonDialog);
        buttons.add(closeButtonDialog);

        JPanel content = new JPanel(new BorderLayout());
        content.add(infoLabel, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);

        java.awt.Window owner = SwingUtilities.getWindowAncestor(this);
        javax.swing.JDialog dialog =
                (owner instanceof java.awt.Frame)
                        ? new javax.swing.JDialog(
                                (java.awt.Frame) owner,
                                Constant.messages.getString("crimsonview.dialog.preview.title"),
                                true)
                        : (owner instanceof java.awt.Dialog)
                                ? new javax.swing.JDialog(
                                        (java.awt.Dialog) owner,
                                        Constant.messages.getString(
                                                "crimsonview.dialog.preview.title"),
                                        true)
                                : new javax.swing.JDialog(
                                        (java.awt.Frame) null,
                                        Constant.messages.getString(
                                                "crimsonview.dialog.preview.title"),
                                        true);
        copyButtonDialog.addActionListener(
                e -> {
                    copyImageToClipboard(image);
                    setStatus(Constant.messages.getString("crimsonview.status.screenshotcopied"));
                    dialog.dispose();
                });
        saveButtonDialog.addActionListener(
                e -> {
                    savePreviewImage(image, dialog);
                });
        closeButtonDialog.addActionListener(e -> dialog.dispose());
        dialog.setContentPane(content);
        dialog.pack();
        dialog.setLocationRelativeTo((Component) this);
        dialog.setVisible(true);
    }

    private void savePreviewImage(BufferedImage image, javax.swing.JDialog parent) {
        File lastDir = ScreenshotPrefs.loadDirectory();
        JFileChooser chooser = new JFileChooser(lastDir);
        chooser.setDialogTitle(
                Constant.messages.getString("crimsonview.screenshot.dialog.title"));
        chooser.setSelectedFile(new File(lastDir, "screenshot.png"));
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File selected = chooser.getSelectedFile();
        if (!selected.getName().toLowerCase(Locale.ROOT).endsWith(".png")) {
            selected = new File(selected.getParentFile(), selected.getName() + ".png");
        }
        try {
            selected = selected.getCanonicalFile();
        } catch (IOException e) {
            setStatus(Constant.messages.getString("crimsonview.status.invalidpath"));
            return;
        }
        if (selected.exists()) {
            int overwrite =
                    JOptionPane.showConfirmDialog(
                            (Component) parent,
                            Constant.messages.getString("crimsonview.confirm.overwrite.body")
                                    + "\n"
                                    + selected.getAbsolutePath(),
                            Constant.messages.getString("crimsonview.confirm.overwrite.title"),
                            JOptionPane.YES_NO_OPTION,
                            JOptionPane.WARNING_MESSAGE);
            if (overwrite != JOptionPane.YES_OPTION) {
                return;
            }
        }
        final File target = selected;
        CompletableFuture.runAsync(() -> ScreenshotPrefs.saveDirectory(target.getParentFile()));
        setStatus(Constant.messages.getString("crimsonview.status.screenshotrendering"));
        try {
            getScreenshotExecutor()
                    .execute(
                            () -> {
                                try {
                                    boolean written = ImageIO.write(image, "png", target);
                                    if (!written) {
                                        throw new IOException(
                                                "No appropriate writer found for PNG format");
                                    }
                                    SwingUtilities.invokeLater(
                                            () ->
                                                    setStatus(
                                                            String.format(
                                                                    Constant.messages.getString(
                                                                            "crimsonview.status.screenshotsaved"),
                                                                    target.getName())));
                                } catch (Exception ex) {
                                    LOGGER.error("Failed to save screenshot", ex);
                                    SwingUtilities.invokeLater(
                                            () ->
                                                    setStatus(
                                                            Constant.messages.getString(
                                                                    "crimsonview.status.screenshotfailed")));
                                }
                            });
        } catch (Exception ex) {
            setStatus(Constant.messages.getString("crimsonview.status.screenshotfailed"));
        }
        parent.dispose();
    }

    private void takeScreenshot() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        String defaultName = "message.png";
        try {
            if (msg.getHistoryRef() != null) {
                defaultName = msg.getHistoryRef().getHistoryId() + ".png";
            }
        } catch (Exception e) {
            LOGGER.info("Failed to get history reference for screenshot filename", e);
        }
        File lastDir = ScreenshotPrefs.loadDirectory();
        JFileChooser chooser = new JFileChooser(lastDir);
        chooser.setDialogTitle(
                Constant.messages.getString("crimsonview.screenshot.dialog.title"));
        chooser.setSelectedFile(new File(lastDir, defaultName));
        int result = chooser.showSaveDialog((Component) this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File selectedFile = chooser.getSelectedFile();
        if (!selectedFile.getName().toLowerCase(Locale.ROOT).endsWith(".png")) {
            selectedFile =
                    new File(selectedFile.getParentFile(), selectedFile.getName() + ".png");
        }
        try {
            selectedFile = selectedFile.getCanonicalFile();
        } catch (IOException e) {
            setStatus(Constant.messages.getString("crimsonview.status.invalidpath"));
            return;
        }
        if (selectedFile.exists()) {
            int overwrite =
                    JOptionPane.showConfirmDialog(
                            (Component) this,
                            Constant.messages.getString("crimsonview.confirm.overwrite.body")
                                    + "\n"
                                    + selectedFile.getAbsolutePath(),
                            Constant.messages.getString("crimsonview.confirm.overwrite.title"),
                            JOptionPane.YES_NO_OPTION,
                            JOptionPane.WARNING_MESSAGE);
            if (overwrite != JOptionPane.YES_OPTION) {
                return;
            }
        }
        final File outputFile = selectedFile;
        CompletableFuture.runAsync(() -> ScreenshotPrefs.saveDirectory(outputFile.getParentFile()));
        final int historyId = getHistoryId(msg);
        setStatus(
                Constant.messages.getString("crimsonview.status.screenshotrendering"));
        try {
            getScreenshotExecutor()
                    .execute(
                            () -> {
                                try {
                                    BufferedImage image =
                                            renderScreenshotFromWorker(msg, historyId);
                                    if (image == null) {
                                        throw new IOException("Render returned null");
                                    }
                                    boolean written = ImageIO.write(image, "png", outputFile);
                                    if (!written) {
                                        throw new IOException(
                                                "No appropriate writer found for PNG format");
                                    }
                                    SwingUtilities.invokeLater(
                                            () ->
                                                    setStatus(
                                                            String.format(
                                                                    Constant.messages.getString(
                                                                            "crimsonview.status.screenshotsaved"),
                                                                    outputFile.getName())));
                                } catch (Exception e) {
                                    LOGGER.error("Failed to save screenshot", e);
                                    SwingUtilities.invokeLater(
                                            () ->
                                                    setStatus(
                                                            Constant.messages.getString(
                                                                    "crimsonview.status.screenshotfailed")));
                                }
                            });
        } catch (Exception e) {
            setStatus(
                    Constant.messages.getString("crimsonview.status.screenshotfailed"));
        }
    }

    private void copySinglePaneScreenshotToClipboard(boolean isRequest) {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        final int historyId = getHistoryId(msg);
        setStatus(
                Constant.messages.getString("crimsonview.status.screenshotrendering"));
        try {
            getScreenshotExecutor()
                    .execute(
                            () -> {
                                try {
                                    BufferedImage image =
                                            renderSinglePaneFromWorker(
                                                    msg, isRequest, historyId);
                                    if (image == null) {
                                        throw new IOException("Render returned null");
                                    }
                                    copyImageToClipboard(image);
                                    SwingUtilities.invokeLater(
                                            () ->
                                                    setStatus(
                                                            Constant.messages.getString(
                                                                    "crimsonview.status.screenshotcopied")));
                                } catch (Exception e) {
                                    LOGGER.error("Failed to copy screenshot to clipboard", e);
                                    SwingUtilities.invokeLater(
                                            () ->
                                                    setStatus(
                                                            Constant.messages.getString(
                                                                    "crimsonview.status.screenshotfailed")));
                                }
                            });
        } catch (Exception e) {
            setStatus(
                    Constant.messages.getString("crimsonview.status.screenshotfailed"));
        }
    }

    private void copyBothPanesScreenshotToClipboard() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        final int historyId = getHistoryId(msg);
        setStatus(
                Constant.messages.getString("crimsonview.status.screenshotrendering"));
        try {
            getScreenshotExecutor()
                    .execute(
                            () -> {
                                try {
                                    BufferedImage image =
                                            renderScreenshotFromWorker(msg, historyId);
                                    if (image == null) {
                                        throw new IOException("Render returned null");
                                    }
                                    copyImageToClipboard(image);
                                    SwingUtilities.invokeLater(
                                            () ->
                                                    setStatus(
                                                            Constant.messages.getString(
                                                                    "crimsonview.status.screenshotcopied")));
                                } catch (Exception e) {
                                    LOGGER.error("Failed to copy screenshot to clipboard", e);
                                    SwingUtilities.invokeLater(
                                            () ->
                                                    setStatus(
                                                            Constant.messages.getString(
                                                                    "crimsonview.status.screenshotfailed")));
                                }
                            });
        } catch (Exception e) {
            setStatus(
                    Constant.messages.getString("crimsonview.status.screenshotfailed"));
        }
    }

    private void copyCurrentViewToClipboard() {
        HttpMessage msg = currentMessage;
        if (msg == null) {
            return;
        }
        setStatus(
                Constant.messages.getString("crimsonview.status.screenshotrendering"));
        try {
            getScreenshotExecutor()
                    .execute(
                            () -> {
                                try {
                                    final BufferedImage[] holder = new BufferedImage[1];
                                    SwingUtilities.invokeAndWait(
                                            () -> holder[0] = captureCurrentView());
                                    BufferedImage image = holder[0];
                                    if (image != null) {
                                        copyImageToClipboard(image);
                                        SwingUtilities.invokeLater(
                                                () ->
                                                        setStatus(
                                                                Constant.messages.getString(
                                                                        "crimsonview.status.screenshotcopied")));
                                    } else {
                                        SwingUtilities.invokeLater(
                                                () ->
                                                        setStatus(
                                                                Constant.messages.getString(
                                                                        "crimsonview.status.screenshotfailed")));
                                    }
                                } catch (Exception e) {
                                    LOGGER.error("Failed to capture current view", e);
                                    SwingUtilities.invokeLater(
                                            () ->
                                                    setStatus(
                                                            Constant.messages.getString(
                                                                    "crimsonview.status.screenshotfailed")));
                                }
                            });
        } catch (Exception e) {
            setStatus(
                    Constant.messages.getString("crimsonview.status.screenshotfailed"));
        }
    }

    private BufferedImage renderScreenshotFromWorker(HttpMessage msg, int historyId)
            throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            return renderScreenshot(msg, historyId);
        }
        final BufferedImage[] out = new BufferedImage[1];
        final Throwable[] failure = new Throwable[1];
        SwingUtilities.invokeAndWait(
                () -> {
                    try {
                        out[0] = renderScreenshot(msg, historyId);
                    } catch (Throwable t) {
                        failure[0] = t;
                    }
                });
        if (failure[0] != null) {
            if (failure[0] instanceof Exception) {
                throw (Exception) failure[0];
            }
            throw new IOException(failure[0]);
        }
        return out[0];
    }

    private BufferedImage renderSinglePaneFromWorker(
            HttpMessage msg, boolean isRequest, int historyId) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            return renderSinglePaneScreenshot(msg, isRequest, historyId);
        }
        final BufferedImage[] out = new BufferedImage[1];
        final Throwable[] failure = new Throwable[1];
        SwingUtilities.invokeAndWait(
                () -> {
                    try {
                        out[0] = renderSinglePaneScreenshot(msg, isRequest, historyId);
                    } catch (Throwable t) {
                        failure[0] = t;
                    }
                });
        if (failure[0] != null) {
            if (failure[0] instanceof Exception) {
                throw (Exception) failure[0];
            }
            throw new IOException(failure[0]);
        }
        return out[0];
    }

    /** Returns the configuration for a capture of the current view. */
    static RedactConfig captureConfig(RedactConfig config) {
        RedactConfig copy = config.copy();
        copy.setEnabled(config.isEnabled() || config.isRedactScreenshots());
        return copy;
    }

    private BufferedImage captureCurrentView() {
        HttpMessage msg = currentMessage;
        if (msg == null || !splitPane.isDisplayable()) {
            return null;
        }
        JViewport reqViewport = requestScrollPane.getViewport();
        JViewport respViewport = responseScrollPane.getViewport();
        int reqViewW = reqViewport.getWidth();
        int reqViewH = reqViewport.getHeight();
        int respViewW = respViewport.getWidth();
        int respViewH = respViewport.getHeight();
        if (reqViewW <= 0 || reqViewH <= 0 || respViewW <= 0 || respViewH <= 0) {
            return null;
        }
        Point reqViewPos = reqViewport.getViewPosition();
        Point respViewPos = respViewport.getViewPosition();

        RedactConfig cfg = extension.getRedactConfig();
        boolean lightMode = cfg.isLightModeEnabled();
        boolean wrap = cfg.isWordWrap();
        // The image leaves ZAP, so screenshot redaction applies here too.
        HttpMessageRenderer captureRenderer = createRenderer(captureConfig(cfg), lightMode);
        Color bgColor = lightMode ? Color.WHITE : COLOR_BG;
        Color caretColor = lightMode ? Color.BLACK : Color.WHITE;

        JTextPane offReq = buildOffscreenPane(bgColor, caretColor);
        JTextPane offResp = buildOffscreenPane(bgColor, caretColor);
        captureRenderer.renderRequest(
                offReq.getStyledDocument(),
                msg.getRequestHeader(),
                (HttpBody) msg.getRequestBody());
        captureRenderer.renderResponse(
                offResp.getStyledDocument(),
                msg.getResponseHeader(),
                (HttpBody) msg.getResponseBody());
        int historyId = getHistoryId(msg);
        applyStoredOverlays(offReq, msg, true, cfg, captureRenderer, false, historyId);
        applyStoredOverlays(offResp, msg, false, cfg, captureRenderer, false, historyId);

        if (wrap) {
            sizePane(offReq, reqViewW);
            sizePane(offResp, respViewW);
        } else {
            sizePane(offReq, NO_WRAP_WIDTH);
            sizePane(offResp, NO_WRAP_WIDTH);
        }

        int labelHeight = 24;
        int dividerThickness = 4;
        Color labelColor = lightMode ? COLOR_LABEL_LIGHT : COLOR_LABEL_DARK;
        Color dividerColor = lightMode ? COLOR_DIVIDER_LIGHT : COLOR_DIVIDER_DARK;
        int imageWidth;
        int imageHeight;
        if (horizontal) {
            imageWidth = reqViewW + dividerThickness + respViewW;
            imageHeight = labelHeight + Math.max(reqViewH, respViewH);
        } else {
            imageWidth = Math.max(reqViewW, respViewW);
            imageHeight = labelHeight + reqViewH + dividerThickness + labelHeight + respViewH;
        }
        BufferedImage image =
                new BufferedImage(imageWidth, imageHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = image.createGraphics();
        try {
            g2d.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2d.setRenderingHint(
                    RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2d.setColor(bgColor);
            g2d.fillRect(0, 0, imageWidth, imageHeight);

            Font labelFont = g2d.getFont().deriveFont(Font.BOLD, 12.0f);
            String reqLabel = Constant.messages.getString("crimsonview.panel.request.label");
            String respLabel = Constant.messages.getString("crimsonview.panel.response.label");
            if (horizontal) {
                g2d.setColor(labelColor);
                g2d.setFont(labelFont);
                g2d.drawString(reqLabel, 4, 16);
                paintOffscreenViewport(
                        g2d, offReq, reqViewPos, reqViewW, reqViewH, 0, labelHeight, wrap);
                g2d.setColor(dividerColor);
                g2d.fillRect(reqViewW, 0, dividerThickness, imageHeight);
                int respX = reqViewW + dividerThickness;
                g2d.setColor(labelColor);
                g2d.setFont(labelFont);
                g2d.drawString(respLabel, respX + 4, 16);
                paintOffscreenViewport(
                        g2d, offResp, respViewPos, respViewW, respViewH, respX, labelHeight, wrap);
            } else {
                int y = 0;
                g2d.setColor(labelColor);
                g2d.setFont(labelFont);
                g2d.drawString(reqLabel, 4, 16);
                y += labelHeight;
                paintOffscreenViewport(g2d, offReq, reqViewPos, reqViewW, reqViewH, 0, y, wrap);
                y += reqViewH;
                g2d.setColor(dividerColor);
                g2d.fillRect(0, y, imageWidth, dividerThickness);
                y += dividerThickness;
                g2d.setColor(labelColor);
                g2d.setFont(labelFont);
                g2d.drawString(respLabel, 4, y + 16);
                y += labelHeight;
                paintOffscreenViewport(g2d, offResp, respViewPos, respViewW, respViewH, 0, y, wrap);
            }
        } finally {
            g2d.dispose();
            offReq.removeNotify();
            offResp.removeNotify();
        }
        int maxWidth = cfg.getScreenshotMaxWidth();
        if (image.getWidth() > maxWidth) {
            double scale = (double) maxWidth / image.getWidth();
            int newH = Math.max(1, (int) Math.round(image.getHeight() * scale));
            BufferedImage scaled =
                    new BufferedImage(maxWidth, newH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D sg = scaled.createGraphics();
            try {
                sg.setRenderingHint(
                        RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                sg.drawImage(image, 0, 0, maxWidth, newH, null);
            } finally {
                sg.dispose();
            }
            return scaled;
        }
        return image;
    }

    private static void paintOffscreenViewport(
            Graphics2D g2d,
            JTextPane offPane,
            Point viewPosition,
            int viewWidth,
            int viewHeight,
            int targetX,
            int targetY,
            boolean wrap) {
        if (wrap) {
            sizePane(offPane, viewWidth);
            offPane.setBounds(
                    0, 0, viewWidth, Math.max(viewHeight, offPane.getPreferredSize().height));
        } else {
            sizePane(offPane, NO_WRAP_WIDTH);
            offPane.setBounds(
                    0,
                    0,
                    NO_WRAP_WIDTH,
                    Math.max(viewHeight, offPane.getPreferredSize().height));
        }
        offPane.doLayout();
        Graphics2D g = (Graphics2D) g2d.create();
        try {
            g.translate(targetX - viewPosition.x, targetY - viewPosition.y);
            g.setClip(viewPosition.x, viewPosition.y, viewWidth, viewHeight);
            offPane.printAll(g);
        } finally {
            g.dispose();
        }
    }

    private void copyImageToClipboard(final BufferedImage image) {
        Transferable transferable =
                new Transferable() {
                    @Override
                    public DataFlavor[] getTransferDataFlavors() {
                        return new DataFlavor[] {DataFlavor.imageFlavor};
                    }

                    @Override
                    public boolean isDataFlavorSupported(DataFlavor flavor) {
                        return flavor.equals(DataFlavor.imageFlavor);
                    }

                    @Override
                    public Object getTransferData(DataFlavor flavor)
                            throws UnsupportedFlavorException, IOException {
                        if (isDataFlavorSupported(flavor)) {
                            return image;
                        }
                        throw new UnsupportedFlavorException(flavor);
                    }
                };
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(transferable, null);
    }

    private BufferedImage renderScreenshot(HttpMessage msg, int historyId) {
        RedactConfig displayConfig = extension.getRedactConfig();
        boolean lightMode = displayConfig.isLightModeScreenshots();
        boolean optimizeSpace = displayConfig.isOptimizeScreenshotSpace();
        boolean truncateLines = displayConfig.isScreenshotTruncateLines();
        int maxWidth = displayConfig.getScreenshotMaxWidth();

        RedactConfig screenshotConfig = displayConfig.copy();
        screenshotConfig.setEnabled(displayConfig.isRedactScreenshots());
        HttpMessageRenderer screenshotRenderer = createRenderer(screenshotConfig, lightMode);
        Color bgColor = lightMode ? Color.WHITE : COLOR_BG;
        Color caretColor = lightMode ? Color.BLACK : Color.WHITE;

        int padding = 8;
        int headerHeight = 24;
        int captionHeight = displayConfig.isScreenshotCaption() ? 18 : 0;
        int sectionHeader = headerHeight + captionHeight;
        int dividerWidth = 4;

        int contentWidth;
        int reqWidth;
        int respWidth;
        if (horizontal) {
            contentWidth = Math.max(80, maxWidth - padding * 2 - dividerWidth);
            reqWidth = contentWidth / 2;
            respWidth = contentWidth - reqWidth;
        } else {
            contentWidth = Math.max(80, maxWidth - padding * 2);
            reqWidth = contentWidth;
            respWidth = contentWidth;
        }

        JTextPane offReq = buildOffscreenPane(bgColor, caretColor);
        JTextPane offResp = buildOffscreenPane(bgColor, caretColor);
        try {
            if (!truncateLines) {
                sizePane(offReq, reqWidth);
                sizePane(offResp, respWidth);
            } else {
                sizePane(offReq, NO_WRAP_WIDTH);
                sizePane(offResp, NO_WRAP_WIDTH);
            }
            screenshotRenderer.renderRequest(
                    offReq.getStyledDocument(),
                    msg.getRequestHeader(),
                    (HttpBody) msg.getRequestBody());
            screenshotRenderer.renderResponse(
                    offResp.getStyledDocument(),
                    msg.getResponseHeader(),
                    (HttpBody) msg.getResponseBody());
            applyStoredOverlays(
                    offReq, msg, true, screenshotConfig, screenshotRenderer, true, historyId);
            applyStoredOverlays(
                    offResp, msg, false, screenshotConfig, screenshotRenderer, true, historyId);

            if (horizontal && optimizeSpace) {
                int minWidth = Math.min(300, contentWidth);
                int reqOptimal =
                        Math.max(
                                Math.min(offReq.getPreferredSize().width, contentWidth), minWidth);
                reqWidth = Math.min(reqOptimal, contentWidth - 40);
                if (reqWidth < 40) {
                    reqWidth = contentWidth / 2;
                }
                respWidth = contentWidth - reqWidth;
                sizePane(offReq, truncateLines ? NO_WRAP_WIDTH : reqWidth);
                sizePane(offResp, truncateLines ? NO_WRAP_WIDTH : respWidth);
            } else if (!horizontal && optimizeSpace) {
                int minWidth = Math.min(300, contentWidth);
                int reqPreferred = offReq.getPreferredSize().width;
                int respPreferred = offResp.getPreferredSize().width;
                reqWidth =
                        Math.min(
                                Math.max(Math.min(reqPreferred, contentWidth), minWidth),
                                contentWidth);
                respWidth =
                        Math.min(
                                Math.max(Math.min(respPreferred, contentWidth), minWidth),
                                contentWidth);
                sizePane(offReq, truncateLines ? NO_WRAP_WIDTH : reqWidth);
                sizePane(offResp, truncateLines ? NO_WRAP_WIDTH : respWidth);
            }

            if (truncateLines) {
                sizePane(offReq, NO_WRAP_WIDTH);
                sizePane(offResp, NO_WRAP_WIDTH);
            } else {
                sizePane(offReq, reqWidth);
                sizePane(offResp, respWidth);
            }

            int reqHeight =
                    Math.min(
                            offReq.getPreferredSize().height,
                            (horizontal ? MAX_SCREENSHOT_HEIGHT : MAX_VERTICAL_PANE_HEIGHT)
                                    - sectionHeader
                                    - padding * 2);
            int respHeight =
                    Math.min(
                            offResp.getPreferredSize().height,
                            (horizontal ? MAX_SCREENSHOT_HEIGHT : MAX_VERTICAL_PANE_HEIGHT)
                                    - sectionHeader
                                    - padding * 2);
            reqHeight = Math.max(reqHeight, 20);
            respHeight = Math.max(respHeight, 20);

            int imageWidth;
            int naturalHeight;
            if (horizontal) {
                imageWidth =
                        optimizeSpace
                                ? Math.min(
                                        maxWidth,
                                        reqWidth + respWidth + dividerWidth + padding * 2)
                                : maxWidth;
                naturalHeight = padding + sectionHeader + Math.max(reqHeight, respHeight) + padding;
            } else {
                imageWidth =
                        optimizeSpace
                                ? Math.min(maxWidth, Math.max(reqWidth, respWidth) + padding * 2)
                                : maxWidth;
                naturalHeight =
                        padding
                                + sectionHeader
                                + reqHeight
                                + padding
                                + sectionHeader
                                + respHeight
                                + padding;
            }
            // The pane heights are already capped, so compare them with the full heights.
            boolean clipped =
                    naturalHeight > MAX_SCREENSHOT_HEIGHT
                            || offReq.getPreferredSize().height > reqHeight
                            || offResp.getPreferredSize().height > respHeight;
            int imageHeight = Math.min(naturalHeight, MAX_SCREENSHOT_HEIGHT);
            imageWidth = Math.max(1, imageWidth);

            BufferedImage image =
                    new BufferedImage(imageWidth, imageHeight, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2d = image.createGraphics();
            try {
                Color labelColor = lightMode ? COLOR_LABEL_LIGHT : COLOR_LABEL_DARK;
                Color dividerColor = lightMode ? COLOR_DIVIDER_LIGHT : COLOR_DIVIDER_DARK;
                Font baseFont = g2d.getFont();
                Font labelFont =
                        (baseFont != null)
                                ? baseFont.deriveFont(Font.BOLD, 12.0f)
                                : new Font(Font.MONOSPACED, Font.BOLD, 12);
                int labelBaseline = padding + 16;
                int textInset = 4;
                g2d.setColor(bgColor);
                g2d.fillRect(0, 0, imageWidth, imageHeight);

                String reqLabel =
                        Constant.messages.getString("crimsonview.panel.request.label");
                String respLabel =
                        Constant.messages.getString("crimsonview.panel.response.label");
                Instant timestamp = Instant.now();

                if (horizontal) {
                    g2d.setColor(labelColor);
                    g2d.setFont(labelFont);
                    g2d.drawString(reqLabel, padding + textInset, labelBaseline);
                    drawCaption(
                            g2d,
                            lightMode,
                            baseFont,
                            captionHeight,
                            buildCaption(offReq.getStyledDocument(), true, timestamp),
                            padding + textInset,
                            padding + headerHeight + 14,
                            reqWidth - textInset * 2);
                    paintScreenshotPane(
                            g2d,
                            offReq,
                            padding,
                            padding + sectionHeader,
                            reqWidth,
                            reqHeight,
                            truncateLines);

                    g2d.setColor(dividerColor);
                    g2d.fillRect(
                            padding + reqWidth,
                            padding,
                            dividerWidth,
                            Math.max(1, imageHeight - padding * 2));

                    int respX = padding + reqWidth + dividerWidth;
                    g2d.setColor(labelColor);
                    g2d.setFont(labelFont);
                    g2d.drawString(respLabel, respX + textInset, labelBaseline);
                    drawCaption(
                            g2d,
                            lightMode,
                            baseFont,
                            captionHeight,
                            buildCaption(offResp.getStyledDocument(), false, timestamp),
                            respX + textInset,
                            padding + headerHeight + 14,
                            respWidth - textInset * 2);
                    paintScreenshotPane(
                            g2d,
                            offResp,
                            respX,
                            padding + sectionHeader,
                            respWidth,
                            respHeight,
                            truncateLines);
                } else {
                    int y = padding;
                    g2d.setColor(labelColor);
                    g2d.setFont(labelFont);
                    g2d.drawString(reqLabel, padding + textInset, y + 16);
                    drawCaption(
                            g2d,
                            lightMode,
                            baseFont,
                            captionHeight,
                            buildCaption(offReq.getStyledDocument(), true, timestamp),
                            padding + textInset,
                            y + headerHeight + 14,
                            imageWidth - padding * 2 - textInset * 2);
                    y += sectionHeader;
                    paintScreenshotPane(
                            g2d, offReq, padding, y, reqWidth, reqHeight, truncateLines);
                    y += reqHeight + padding;
                    g2d.setColor(labelColor);
                    g2d.setFont(labelFont);
                    g2d.drawString(respLabel, padding + textInset, y + 16);
                    drawCaption(
                            g2d,
                            lightMode,
                            baseFont,
                            captionHeight,
                            buildCaption(offResp.getStyledDocument(), false, timestamp),
                            padding + textInset,
                            y + headerHeight + 14,
                            imageWidth - padding * 2 - textInset * 2);
                    y += sectionHeader;
                    paintScreenshotPane(
                            g2d, offResp, padding, y, respWidth, respHeight, truncateLines);
                }
                if (clipped) {
                    String note = Constant.messages.getString("crimsonview.screenshot.truncated");
                    g2d.setFont(
                            baseFont != null ? baseFont.deriveFont(Font.BOLD, 11f) : labelFont);
                    FontMetrics fm = g2d.getFontMetrics();
                    int w = fm.stringWidth(note) + 12;
                    int x = Math.max(0, imageWidth - w - 6);
                    int y = Math.max(0, imageHeight - 20);
                    g2d.setColor(lightMode ? new Color(255, 240, 200) : new Color(70, 55, 30));
                    g2d.fillRect(x, y, w, 18);
                    g2d.setColor(lightMode ? new Color(110, 70, 0) : new Color(255, 220, 150));
                    g2d.drawString(note, x + 6, y + 13);
                }
            } finally {
                g2d.dispose();
            }
            return image;
        } catch (Exception e) {
            LOGGER.error("Failed to render screenshot", e);
            return null;
        } finally {
            offReq.removeNotify();
            offResp.removeNotify();
        }
    }

    private static void paintScreenshotPane(
            Graphics2D g2d,
            JTextPane pane,
            int x,
            int y,
            int width,
            int height,
            boolean truncateLines) {
        pane.setBounds(0, 0, truncateLines ? NO_WRAP_WIDTH : width, height);
        if (!truncateLines) {
            pane.invalidate();
            sizePane(pane, width);
        }
        pane.doLayout();
        Graphics2D g = (Graphics2D) g2d.create();
        try {
            g.translate(x, y);
            if (truncateLines) {
                Shape prevClip = g.getClip();
                g.clipRect(0, 0, width, height);
                pane.paint(g);
                g.setClip(prevClip);
            } else {
                pane.paint(g);
            }
        } finally {
            g.dispose();
        }
    }

    private BufferedImage renderSinglePaneScreenshot(
            HttpMessage msg, boolean isRequest, int historyId) {
        RedactConfig displayConfig = extension.getRedactConfig();
        boolean lightMode = displayConfig.isLightModeScreenshots();
        boolean optimizeSpace = displayConfig.isOptimizeScreenshotSpace();
        boolean truncateLines = displayConfig.isScreenshotTruncateLines();
        int maxWidth = displayConfig.getScreenshotMaxWidth();

        RedactConfig screenshotConfig = displayConfig.copy();
        screenshotConfig.setEnabled(displayConfig.isRedactScreenshots());
        HttpMessageRenderer screenshotRenderer = createRenderer(screenshotConfig, lightMode);
        Color bgColor = lightMode ? Color.WHITE : COLOR_BG;
        Color caretColor = lightMode ? Color.BLACK : Color.WHITE;

        JTextPane offPane = buildOffscreenPane(bgColor, caretColor);
        StyledDocument doc = offPane.getStyledDocument();
        if (isRequest) {
            screenshotRenderer.renderRequest(
                    doc, msg.getRequestHeader(), (HttpBody) msg.getRequestBody());
        } else {
            screenshotRenderer.renderResponse(
                    doc, msg.getResponseHeader(), (HttpBody) msg.getResponseBody());
        }
        applyStoredOverlays(
                offPane, msg, isRequest, screenshotConfig, screenshotRenderer, true, historyId);

        int padding = 8;
        int headerHeight = 24;
        int captionHeight = displayConfig.isScreenshotCaption() ? 18 : 0;
        int totalHeader = headerHeight + captionHeight;
        int contentWidth = Math.max(80, maxWidth - padding * 2);

        sizePane(offPane, truncateLines ? NO_WRAP_WIDTH : contentWidth);
        int paneWidth = contentWidth;
        if (optimizeSpace) {
            int minWidth = Math.min(300, contentWidth);
            paneWidth =
                    Math.min(
                            Math.max(
                                    Math.min(offPane.getPreferredSize().width, contentWidth),
                                    minWidth),
                            contentWidth);
        }
        sizePane(offPane, truncateLines ? NO_WRAP_WIDTH : paneWidth);
        int paneHeight = Math.min(offPane.getPreferredSize().height, MAX_SINGLE_PANE_HEIGHT);
        paneHeight = Math.max(20, paneHeight);
        int imageWidth = paneWidth + padding * 2;
        boolean clipped =
                padding + totalHeader + paneHeight + padding > MAX_SCREENSHOT_HEIGHT
                        || offPane.getPreferredSize().height > paneHeight;
        int imageHeight =
                Math.min(padding + totalHeader + paneHeight + padding, MAX_SCREENSHOT_HEIGHT);

        BufferedImage image =
                new BufferedImage(imageWidth, imageHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = image.createGraphics();
        try {
            g2d.setColor(bgColor);
            g2d.fillRect(0, 0, imageWidth, imageHeight);
            String label =
                    isRequest
                            ? Constant.messages.getString("crimsonview.panel.request.label")
                            : Constant.messages.getString("crimsonview.panel.response.label");
            Color labelColor = lightMode ? COLOR_LABEL_LIGHT : COLOR_LABEL_DARK;
            Font baseFont = g2d.getFont();
            Font labelFont =
                    (baseFont != null)
                            ? baseFont.deriveFont(Font.BOLD, 12.0f)
                            : new Font(Font.MONOSPACED, Font.BOLD, 12);
            g2d.setColor(labelColor);
            g2d.setFont(labelFont);
            g2d.drawString(label, padding + 4, padding + 16);
            drawCaption(
                    g2d,
                    lightMode,
                    baseFont,
                    captionHeight,
                    buildCaption(offPane.getStyledDocument(), isRequest, Instant.now()),
                    padding + 4,
                    padding + headerHeight + 14,
                    paneWidth - 8);
            paintScreenshotPane(
                    g2d,
                    offPane,
                    padding,
                    padding + totalHeader,
                    paneWidth,
                    paneHeight,
                    truncateLines);
            if (clipped) {
                String note = Constant.messages.getString("crimsonview.screenshot.truncated");
                g2d.setFont(baseFont != null ? baseFont.deriveFont(Font.BOLD, 11f) : labelFont);
                FontMetrics fm = g2d.getFontMetrics();
                int w = fm.stringWidth(note) + 12;
                int x = Math.max(0, imageWidth - w - 6);
                int y = Math.max(0, imageHeight - 20);
                g2d.setColor(lightMode ? new Color(255, 240, 200) : new Color(70, 55, 30));
                g2d.fillRect(x, y, w, 18);
                g2d.setColor(lightMode ? new Color(110, 70, 0) : new Color(255, 220, 150));
                g2d.drawString(note, x + 6, y + 13);
            }
        } finally {
            g2d.dispose();
            offPane.removeNotify();
        }
        return image;
    }

    private static JTextPane buildOffscreenPane(Color bg, Color caret) {
        JTextPane pane = new JTextPane();
        StyledEditorKit kit =
                new StyledEditorKit() {
                    @Override
                    public ViewFactory getViewFactory() {
                        ViewFactory svf = super.getViewFactory();
                        return elem -> {
                            View v = svf.create(elem);
                            if (v instanceof LabelView) {
                                return new LabelView(elem) {
                                    @Override
                                    public int getBreakWeight(int axis, float pos, float len) {
                                        if (axis == View.X_AXIS) {
                                            return View.ExcellentBreakWeight;
                                        }
                                        return super.getBreakWeight(axis, pos, len);
                                    }

                                    @Override
                                    public View breakView(
                                            int axis, int offset, float pos, float len) {
                                        return super.breakView(axis, offset, pos, len);
                                    }
                                };
                            }
                            return v;
                        };
                    }
                };
        pane.setEditorKit(kit);
        pane.setEditable(false);
        pane.setBackground(bg);
        pane.setCaretColor(caret);
        pane.addNotify();
        return pane;
    }

    private static void sizePane(JTextPane pane, int width) {
        pane.setSize(0, 0);
        pane.getUI().getRootView(pane).setSize(0, 0);
        pane.setSize(width, Integer.MAX_VALUE);
        View root = pane.getUI().getRootView(pane);
        root.setSize(width, Integer.MAX_VALUE);
        root.preferenceChanged(null, true, true);
    }

    /** Minimal themed scrollbar without arrow buttons. */
    private final class FlatScrollBarUI extends javax.swing.plaf.basic.BasicScrollBarUI {
        @Override
        protected void configureScrollBarColors() {
            thumbColor = getButtonBgColor();
            trackColor = getBgColor();
        }

        @Override
        protected javax.swing.JButton createDecreaseButton(int orientation) {
            return zeroButton();
        }

        @Override
        protected javax.swing.JButton createIncreaseButton(int orientation) {
            return zeroButton();
        }

        private javax.swing.JButton zeroButton() {
            javax.swing.JButton b = new javax.swing.JButton();
            Dimension zero = new Dimension(0, 0);
            b.setPreferredSize(zero);
            b.setMinimumSize(zero);
            b.setMaximumSize(zero);
            return b;
        }

        @Override
        protected void paintTrack(
                java.awt.Graphics g,
                javax.swing.JComponent c,
                java.awt.Rectangle bounds) {
            g.setColor(getBgColor());
            g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
        }

        @Override
        protected void paintThumb(
                java.awt.Graphics g,
                javax.swing.JComponent c,
                java.awt.Rectangle bounds) {
            if (bounds.isEmpty() || !scrollbar.isEnabled()) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(
                        RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getButtonBgColor());
                g2.fillRoundRect(
                        bounds.x + 2,
                        bounds.y + 2,
                        Math.max(1, bounds.width - 4),
                        Math.max(1, bounds.height - 4),
                        8,
                        8);
            } finally {
                g2.dispose();
            }
        }
    }

    private JPanel createStatusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(true);
        bar.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, getBorderColor()));
        statusLabel = new JLabel(Constant.messages.getString("crimsonview.status.ready"));
        statusLabel.setForeground(getStatusFgColor());
        statusLabel.setFont(statusLabel.getFont().deriveFont(11.0f));
        statusLabel.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 6));
        themedLabels.add(statusLabel);
        bar.add(statusLabel, BorderLayout.WEST);

        statusInfoLabel =
                new JLabel(Constant.messages.getString("crimsonview.panel.empty.short"));
        statusInfoLabel.setForeground(getStatusFgColor());
        statusInfoLabel.setFont(statusInfoLabel.getFont().deriveFont(11.0f));
        statusInfoLabel.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 8));
        themedLabels.add(statusInfoLabel);
        bar.add(statusInfoLabel, BorderLayout.EAST);
        return bar;
    }

    private void updateActionStates() {
        HttpMessage msg = currentMessage;
        boolean hasMessage = msg != null;
        int historyId = hasMessage ? getHistoryId(msg) : -1;
        boolean hasHistory = historyId >= 0;
        boolean hasSelection = hasTextSelection();
        boolean hasOverlays =
                hasHistory
                        && (hasAnnotationsOrManual(msg, true) || hasAnnotationsOrManual(msg, false));
        if (resetButton != null) {
            resetButton.setEnabled(hasOverlays);
        }
        if (redactButton != null) {
            redactButton.setEnabled(hasMessage && hasHistory && hasSelection);
        }
        if (redactAllButton != null) {
            redactAllButton.setEnabled(hasMessage && hasHistory && hasSelection);
        }
        if (copyButton != null) {
            copyButton.setEnabled(hasMessage);
        }
        if (exportButton != null) {
            exportButton.setEnabled(hasMessage);
        }
        if (undoButton != null) {
            undoButton.setEnabled(!undoStack.isEmpty());
        }
        if (redoButton != null) {
            redoButton.setEnabled(!redoStack.isEmpty());
        }
        if (selectButton != null) {
            selectButton.setEnabled(true);
        }
        if (pencilButton != null) {
            pencilButton.setEnabled(hasHistory);
        }
        if (highlighterButton != null) {
            highlighterButton.setEnabled(hasHistory);
        }
        if (calloutButton != null) {
            calloutButton.setEnabled(hasHistory);
        }
        if (colorButton != null) {
            colorButton.setEnabled(hasHistory);
        }
        updateButtonStyles();
    }

    private boolean hasTextSelection() {
        for (JTextPane pane : new JTextPane[] {requestPane, responsePane}) {
            if (pane != null) {
                String selected = pane.getSelectedText();
                if (selected != null && !selected.isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    // Screenshot directory preference

    private static final class ScreenshotPrefs {
        private static final String CONFIG_DIR = "crimsonhttp";
        private static final String CONFIG_FILE = "screenshot-prefs.xml";
        private static final String KEY_DIR = "screenshot.lastDirectory";

        private ScreenshotPrefs() {}

        static synchronized File loadDirectory() {
            File configFile =
                    new File(new File(Constant.getZapHome(), CONFIG_DIR), CONFIG_FILE);
            if (!configFile.exists()) {
                return new File(System.getProperty("user.home"));
            }
            try {
                org.zaproxy.zap.utils.ZapXmlConfiguration config =
                        new org.zaproxy.zap.utils.ZapXmlConfiguration(configFile);
                String path = config.getString(KEY_DIR, null);
                if (path != null) {
                    File dir = new File(path);
                    if (dir.isDirectory()) {
                        return dir;
                    }
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to load screenshot directory preference", e);
            }
            return new File(System.getProperty("user.home"));
        }

        static synchronized void saveDirectory(File dir) {
            if (dir == null) {
                return;
            }
            try {
                File configFile =
                        new File(new File(Constant.getZapHome(), CONFIG_DIR), CONFIG_FILE);
                File parent = configFile.getParentFile();
                if (parent != null) {
                    parent.mkdirs();
                }
                org.zaproxy.zap.utils.ZapXmlConfiguration config =
                        configFile.exists()
                                ? new org.zaproxy.zap.utils.ZapXmlConfiguration(configFile)
                                : new org.zaproxy.zap.utils.ZapXmlConfiguration();
                config.setProperty(KEY_DIR, dir.getAbsolutePath());
                File tmp = File.createTempFile(configFile.getName(), ".tmp", parent);
                try {
                    config.save(tmp);
                    try {
                        java.nio.file.Files.move(
                                tmp.toPath(),
                                configFile.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                                java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                    } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                        java.nio.file.Files.move(
                                tmp.toPath(),
                                configFile.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                } finally {
                    if (tmp.exists()) {
                        tmp.delete();
                    }
                }
            } catch (Exception e) {
                LOGGER.error("Failed to save screenshot directory preference", e);
            }
        }
    }
}
