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

import com.crimsonwall.crimsonview.ExtensionCrimsonView;
import com.crimsonwall.crimsonview.redact.RedactConfig;
import com.crimsonwall.crimsonview.redact.RedactEntry;
import com.crimsonwall.crimsonview.redact.RedactStorage;
import com.crimsonwall.crimsonview.redact.RegexDeadline;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import javax.swing.AbstractCellEditor;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultRowSorter;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JColorChooser;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.RowFilter;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableRowSorter;
import org.parosproxy.paros.Constant;
import org.parosproxy.paros.view.AbstractParamPanel;

/**
 * Options panel registered under Tools → Options → CrimsonView, organised into tabs with a
 * working copy of the redaction rules that is only applied on Save.
 */
public final class OptionsRedactPanel extends AbstractParamPanel {

    private static final long serialVersionUID = 1L;
    private static final int MAX_REGEX_RULES = 200;

    private static File lastImportExportDir;

    private final transient ExtensionCrimsonView extension;

    // General / display
    private JCheckBox lightModeEnabledCheckBox;
    private JCheckBox wordWrapCheckBox;
    private JSpinner fontSizeSpinner;

    // Redaction
    private JCheckBox enableCheckBox;
    private JTextField replacementField;

    // Screenshot
    private JCheckBox screenshotCheckBox;
    private JCheckBox lightModeCheckBox;
    private JCheckBox optimizeSpaceCheckBox;
    private JCheckBox truncateLinesCheckBox;
    private JCheckBox screenshotCaptionCheckBox;
    private JSpinner maxWidthSpinner;
    private JButton pencilColorButton;
    private JButton highlightColorButton;
    private Color pencilColor;
    private Color highlightColor;
    private ScreenshotPreviewPanel screenshotPreview;

    // Annotations
    private JCheckBox persistentAnnotationsCheckBox;

    // Rules
    private RedactTableModel tableModel;
    private JTable redactTable;
    private TableRowSorter<RedactTableModel> tableSorter;
    private JTextField filterField;
    private JTextField sampleField;
    private JTextArea testResult;

    public OptionsRedactPanel(ExtensionCrimsonView extension) {
        this.extension = extension;
        setName(Constant.messages.getString("crimsonview.options.title"));
        initComponents();
    }

    private void initComponents() {
        setLayout(new BorderLayout());
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab(
                Constant.messages.getString("crimsonview.options.tab.general"),
                scrollWrap(buildGeneralPanel()));
        tabs.addTab(
                Constant.messages.getString("crimsonview.options.tab.redaction"),
                scrollWrap(buildRedactionPanel()));
        tabs.addTab(
                Constant.messages.getString("crimsonview.options.tab.screenshot"),
                scrollWrap(buildScreenshotPanel()));
        tabs.addTab(
                Constant.messages.getString("crimsonview.options.tab.annotations"),
                scrollWrap(buildAnnotationsPanel()));
        tabs.addTab(
                Constant.messages.getString("crimsonview.options.tab.rules"),
                buildRulesPanel());
        tabs.addTab(
                Constant.messages.getString("crimsonview.options.tab.about"),
                scrollWrap(buildAboutPanel()));
        add(tabs, BorderLayout.CENTER);
    }

    private static JScrollPane scrollWrap(JPanel panel) {
        JScrollPane sp = new JScrollPane(panel);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getVerticalScrollBar().setUnitIncrement(16);
        sp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        return sp;
    }

    private JPanel buildGeneralPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        GridBagConstraints gc = baseConstraints();

        addSectionLabel(panel, gc, "crimsonview.options.general.display");
        lightModeEnabledCheckBox =
                new JCheckBox(Constant.messages.getString("crimsonview.options.lightmodeenabled"));
        lightModeEnabledCheckBox.setToolTipText(
                Constant.messages.getString("crimsonview.options.lightmodeenabled.tooltip"));
        addFullRow(panel, gc, lightModeEnabledCheckBox);

        wordWrapCheckBox =
                new JCheckBox(Constant.messages.getString("crimsonview.options.wordwrap"));
        wordWrapCheckBox.setToolTipText(
                Constant.messages.getString("crimsonview.options.wordwrap.tooltip"));
        addFullRow(panel, gc, wordWrapCheckBox);

        JLabel fontLabel = new JLabel(Constant.messages.getString("crimsonview.options.fontsize"));
        fontLabel.setToolTipText(
                Constant.messages.getString("crimsonview.options.fontsize.tooltip"));
        fontSizeSpinner =
                new JSpinner(
                        new SpinnerNumberModel(
                                RedactConfig.DEFAULT_FONT_SIZE,
                                RedactConfig.MIN_FONT_SIZE,
                                RedactConfig.MAX_FONT_SIZE,
                                1));
        fontSizeSpinner.setPreferredSize(new Dimension(90, 26));
        fontSizeSpinner.setToolTipText(
                Constant.messages.getString("crimsonview.options.fontsize.tooltip"));
        addLabeledRow(panel, gc, fontLabel, fontSizeSpinner);

        addSectionLabel(panel, gc, "crimsonview.options.general.workflow");
        JLabel hint =
                new JLabel(
                        "<html>"
                                + Constant.messages.getString("crimsonview.options.general.workflow.hint")
                                + "</html>");
        addFullRow(panel, gc, hint);

        JButton resetAllButton =
                new JButton(Constant.messages.getString("crimsonview.options.resetall"));
        resetAllButton.setToolTipText(
                Constant.messages.getString("crimsonview.options.resetall.tooltip"));
        resetAllButton.addActionListener(e -> resetSettingsToDefaults());
        JPanel resetWrap = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
        resetWrap.add(resetAllButton);
        addFullRow(panel, gc, resetWrap);
        addVerticalFiller(panel, gc);
        return panel;
    }

    private void resetSettingsToDefaults() {
        int choice =
                JOptionPane.showConfirmDialog(
                        (Component) this,
                        Constant.messages.getString("crimsonview.options.resetall.confirm"),
                        Constant.messages.getString("crimsonview.options.resetall"),
                        JOptionPane.OK_CANCEL_OPTION,
                        JOptionPane.QUESTION_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }
        RedactConfig defaults = new RedactConfig();
        lightModeEnabledCheckBox.setSelected(defaults.isLightModeEnabled());
        wordWrapCheckBox.setSelected(defaults.isWordWrap());
        fontSizeSpinner.setValue(defaults.getFontSize());
        enableCheckBox.setSelected(defaults.isEnabled());
        replacementField.setText(defaults.getReplacementText());
        screenshotCheckBox.setSelected(defaults.isRedactScreenshots());
        lightModeCheckBox.setSelected(defaults.isLightModeScreenshots());
        optimizeSpaceCheckBox.setSelected(defaults.isOptimizeScreenshotSpace());
        truncateLinesCheckBox.setSelected(defaults.isScreenshotTruncateLines());
        screenshotCaptionCheckBox.setSelected(defaults.isScreenshotCaption());
        maxWidthSpinner.setValue(defaults.getScreenshotMaxWidth());
        pencilColor = new Color(defaults.getPencilScreenshotColor());
        highlightColor = new Color(defaults.getHighlightScreenshotColor());
        updateColorButton(pencilColorButton, pencilColor);
        updateColorButton(highlightColorButton, highlightColor);
        persistentAnnotationsCheckBox.setSelected(defaults.isPersistentAnnotations());
        if (screenshotPreview != null) {
            screenshotPreview.repaint();
        }
    }

    private JPanel buildRedactionPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        GridBagConstraints gc = baseConstraints();

        addSectionLabel(panel, gc, "crimsonview.options.redaction.display");
        enableCheckBox =
                new JCheckBox(Constant.messages.getString("crimsonview.options.enable"));
        enableCheckBox.setToolTipText(
                Constant.messages.getString("crimsonview.options.enable.tooltip"));
        addFullRow(panel, gc, enableCheckBox);

        JLabel explanation =
                new JLabel(
                        "<html>"
                                + Constant.messages.getString("crimsonview.options.enable.explanation")
                                + "</html>");
        addFullRow(panel, gc, explanation);

        JLabel replacementLabel =
                new JLabel(Constant.messages.getString("crimsonview.options.replacement"));
        replacementField = new JTextField(24);
        replacementField.setToolTipText(
                Constant.messages.getString("crimsonview.options.replacement.tooltip"));
        addLabeledRow(panel, gc, replacementLabel, replacementField);

        addSectionLabel(panel, gc, "crimsonview.options.redaction.ruleshint");
        JLabel rulesHint =
                new JLabel(
                        "<html>"
                                + Constant.messages.getString("crimsonview.options.redaction.ruleshint.body")
                                + "</html>");
        addFullRow(panel, gc, rulesHint);
        addVerticalFiller(panel, gc);
        return panel;
    }

    private JPanel buildScreenshotPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        GridBagConstraints gc = baseConstraints();

        addSectionLabel(panel, gc, "crimsonview.options.screenshot.section");
        screenshotCheckBox =
                new JCheckBox(Constant.messages.getString("crimsonview.options.screenshot"));
        screenshotCheckBox.setToolTipText(
                Constant.messages.getString("crimsonview.options.screenshot.tooltip"));
        addFullRow(panel, gc, screenshotCheckBox);

        lightModeCheckBox =
                new JCheckBox(Constant.messages.getString("crimsonview.options.lightmode"));
        lightModeCheckBox.setToolTipText(
                Constant.messages.getString("crimsonview.options.lightmode.tooltip"));
        addFullRow(panel, gc, lightModeCheckBox);

        optimizeSpaceCheckBox =
                new JCheckBox(Constant.messages.getString("crimsonview.options.optimizespace"));
        optimizeSpaceCheckBox.setToolTipText(
                Constant.messages.getString("crimsonview.options.optimizespace.tooltip"));
        addFullRow(panel, gc, optimizeSpaceCheckBox);

        truncateLinesCheckBox =
                new JCheckBox(Constant.messages.getString("crimsonview.options.truncatelines"));
        truncateLinesCheckBox.setToolTipText(
                Constant.messages.getString("crimsonview.options.truncatelines.tooltip"));
        addFullRow(panel, gc, truncateLinesCheckBox);

        screenshotCaptionCheckBox =
                new JCheckBox(Constant.messages.getString("crimsonview.options.screenshotcaption"));
        screenshotCaptionCheckBox.setToolTipText(
                Constant.messages.getString("crimsonview.options.screenshotcaption.tooltip"));
        addFullRow(panel, gc, screenshotCaptionCheckBox);

        JLabel maxWidthLabel =
                new JLabel(Constant.messages.getString("crimsonview.options.maxwidth"));
        maxWidthLabel.setToolTipText(
                Constant.messages.getString("crimsonview.options.maxwidth.tooltip"));
        maxWidthSpinner =
                new JSpinner(
                        new SpinnerNumberModel(
                                RedactConfig.DEFAULT_SCREENSHOT_MAX_WIDTH,
                                RedactConfig.MIN_SCREENSHOT_MAX_WIDTH,
                                RedactConfig.MAX_SCREENSHOT_MAX_WIDTH,
                                50));
        maxWidthSpinner.setPreferredSize(new Dimension(100, 26));
        maxWidthSpinner.setToolTipText(
                Constant.messages.getString("crimsonview.options.maxwidth.tooltip"));
        addLabeledRow(panel, gc, maxWidthLabel, maxWidthSpinner);

        addSectionLabel(panel, gc, "crimsonview.options.screenshot.annotations");
        JLabel pencilColorLabel =
                new JLabel(Constant.messages.getString("crimsonview.options.pencilcolor"));
        pencilColorLabel.setToolTipText(
                Constant.messages.getString("crimsonview.options.pencilcolor.tooltip"));
        pencilColorButton = new JButton();
        pencilColorButton.setToolTipText(
                Constant.messages.getString("crimsonview.options.pencilcolor.tooltip"));
        pencilColorButton.addActionListener(
                e -> {
                    Color chosen =
                            JColorChooser.showDialog(
                                    (Component) OptionsRedactPanel.this,
                                    Constant.messages.getString("crimsonview.options.pencilcolor"),
                                    pencilColor);
                    if (chosen != null) {
                        pencilColor = new Color(chosen.getRed(), chosen.getGreen(), chosen.getBlue());
                        updateColorButton(pencilColorButton, pencilColor);
                        if (screenshotPreview != null) {
                            screenshotPreview.repaint();
                        }
                    }
                });
        pencilColorLabel.setLabelFor(pencilColorButton);
        addLabeledRow(panel, gc, pencilColorLabel, pencilColorButton);

        JLabel highlightColorLabel =
                new JLabel(Constant.messages.getString("crimsonview.options.highlightcolor"));
        highlightColorLabel.setToolTipText(
                Constant.messages.getString("crimsonview.options.highlightcolor.tooltip"));
        highlightColorButton = new JButton();
        highlightColorButton.setToolTipText(
                Constant.messages.getString("crimsonview.options.highlightcolor.tooltip"));
        highlightColorButton.addActionListener(
                e -> {
                    Color chosen =
                            JColorChooser.showDialog(
                                    (Component) OptionsRedactPanel.this,
                                    Constant.messages.getString(
                                            "crimsonview.options.highlightcolor"),
                                    highlightColor);
                    if (chosen != null) {
                        highlightColor =
                                new Color(chosen.getRed(), chosen.getGreen(), chosen.getBlue());
                        updateColorButton(highlightColorButton, highlightColor);
                        if (screenshotPreview != null) {
                            screenshotPreview.repaint();
                        }
                    }
                });
        highlightColorLabel.setLabelFor(highlightColorButton);
        addLabeledRow(panel, gc, highlightColorLabel, highlightColorButton);

        addSectionLabel(panel, gc, "crimsonview.options.screenshot.preview");
        screenshotPreview = new ScreenshotPreviewPanel();
        addFullRow(panel, gc, screenshotPreview);
        lightModeCheckBox.addActionListener(e -> screenshotPreview.repaint());
        screenshotCheckBox.addActionListener(e -> screenshotPreview.repaint());
        screenshotCaptionCheckBox.addActionListener(e -> screenshotPreview.repaint());

        addVerticalFiller(panel, gc);
        return panel;
    }

    private JPanel buildAnnotationsPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        GridBagConstraints gc = baseConstraints();
        addSectionLabel(panel, gc, "crimsonview.options.tab.annotations");
        persistentAnnotationsCheckBox =
                new JCheckBox(
                        Constant.messages.getString("crimsonview.options.persistentannotations"));
        persistentAnnotationsCheckBox.setToolTipText(
                Constant.messages.getString(
                        "crimsonview.options.persistentannotations.tooltip"));
        addFullRow(panel, gc, persistentAnnotationsCheckBox);
        JLabel explanation =
                new JLabel(
                        "<html>"
                                + Constant.messages.getString(
                                        "crimsonview.options.persistentannotations.explanation")
                                + "</html>");
        addFullRow(panel, gc, explanation);
        addVerticalFiller(panel, gc);
        return panel;
    }

    private JPanel buildAboutPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        GridBagConstraints gc = baseConstraints();
        addSectionLabel(panel, gc, "crimsonview.options.tab.about");
        JLabel about =
                new JLabel(
                        "<html><b>CrimsonView</b><br>"
                                + Constant.messages.getString("crimsonview.options.about.body")
                                + "</html>");
        addFullRow(panel, gc, about);
        addVerticalFiller(panel, gc);
        return panel;
    }

    private JPanel buildRulesPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new BorderLayout());
        JPanel filterPanel = new JPanel(new BorderLayout(4, 0));
        filterPanel.add(
                new JLabel(Constant.messages.getString("crimsonview.options.rules.filter")),
                BorderLayout.WEST);
        filterField = new JTextField();
        filterField
                .getDocument()
                .addDocumentListener(
                        new DocumentListener() {
                            @Override
                            public void insertUpdate(DocumentEvent e) {
                                applyFilter();
                            }

                            @Override
                            public void removeUpdate(DocumentEvent e) {
                                applyFilter();
                            }

                            @Override
                            public void changedUpdate(DocumentEvent e) {
                                applyFilter();
                            }
                        });
        filterPanel.add(filterField, BorderLayout.CENTER);
        top.add(filterPanel, BorderLayout.NORTH);
        top.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));

        JPanel tablePanel = new JPanel(new BorderLayout());
        tableModel = new RedactTableModel();
        redactTable = new JTable(tableModel);
        redactTable.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        redactTable.setRowHeight(24);
        redactTable.setAutoCreateRowSorter(false);
        tableSorter = new TableRowSorter<>(tableModel);
        redactTable.setRowSorter(tableSorter);

        redactTable.getColumnModel().getColumn(0).setMaxWidth(42);
        redactTable.getColumnModel().getColumn(0).setPreferredWidth(36);
        redactTable.getColumnModel().getColumn(0).setCellRenderer(new CheckboxRenderer());
        redactTable.getColumnModel().getColumn(0).setCellEditor(new CheckboxEditor());
        redactTable.getColumnModel().getColumn(1).setPreferredWidth(170);
        redactTable.getColumnModel().getColumn(2).setPreferredWidth(460);
        redactTable.getColumnModel().getColumn(2).setCellRenderer(new PatternRenderer());
        redactTable.getColumnModel().getColumn(3).setPreferredWidth(120);
        redactTable.setDefaultEditor(String.class, new TextCellEditor());
        redactTable.setDefaultRenderer(String.class, new TextCellRenderer());
        redactTable
                .getSelectionModel()
                .addListSelectionListener(e -> updateTestForSelection());

        JScrollPane tableScroll = new JScrollPane(redactTable);
        tableScroll.setPreferredSize(new Dimension(760, 320));
        tablePanel.add(tableScroll, BorderLayout.CENTER);
        top.add(tablePanel, BorderLayout.CENTER);
        panel.add(top, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 6));
        bottom.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));

        JPanel toolbar = new JPanel();
        toolbar.setLayout(new BoxLayout(toolbar, BoxLayout.X_AXIS));
        JButton addButton =
                new JButton(
                        Constant.messages.getString("crimsonview.options.regex.button.add"));
        addButton.setToolTipText(
                Constant.messages.getString("crimsonview.options.regex.button.add.tooltip"));
        addButton.addActionListener(
                e -> {
                    RedactEntry entry = showRuleDialog(null);
                    if (entry != null) {
                        tableModel.addEntry(entry);
                    }
                });
        toolbar.add(addButton);
        toolbar.add(Box.createHorizontalStrut(4));

        JButton editButton =
                new JButton(
                        Constant.messages.getString("crimsonview.options.regex.button.edit"));
        editButton.addActionListener(
                e -> {
                    int row = selectedModelRow();
                    if (row < 0) {
                        return;
                    }
                    RedactEntry existing = tableModel.getEntries().get(row);
                    RedactEntry edited = showRuleDialog(existing);
                    if (edited != null) {
                        tableModel.replaceEntry(row, edited);
                    }
                });
        toolbar.add(editButton);
        toolbar.add(Box.createHorizontalStrut(4));

        JButton removeButton =
                new JButton(
                        Constant.messages.getString("crimsonview.options.regex.button.remove"));
        removeButton.setToolTipText(
                Constant.messages.getString("crimsonview.options.regex.button.remove.tooltip"));
        removeButton.addActionListener(
                e -> {
                    int row = selectedModelRow();
                    if (row < 0) {
                        return;
                    }
                    RedactEntry entry = tableModel.getEntries().get(row);
                    int choice =
                            JOptionPane.showConfirmDialog(
                                    (Component) OptionsRedactPanel.this,
                                    Constant.messages.getString(
                                                    "crimsonview.options.regex.confirm.remove")
                                            + " '"
                                            + entry.getName()
                                            + "'?",
                                    Constant.messages.getString(
                                            "crimsonview.options.regex.dialog.error"),
                                    JOptionPane.OK_CANCEL_OPTION,
                                    JOptionPane.QUESTION_MESSAGE);
                    if (choice == JOptionPane.OK_OPTION) {
                        tableModel.removeEntry(row);
                    }
                });
        toolbar.add(removeButton);
        toolbar.add(Box.createHorizontalStrut(8));

        JButton enableAllButton =
                new JButton(
                        Constant.messages.getString("crimsonview.options.regex.button.enableall"));
        enableAllButton.setToolTipText(
                Constant.messages.getString(
                        "crimsonview.options.regex.button.enableall.tooltip"));
        enableAllButton.addActionListener(e -> setAllEnabled(true));
        toolbar.add(enableAllButton);
        toolbar.add(Box.createHorizontalStrut(4));

        JButton disableAllButton =
                new JButton(
                        Constant.messages.getString(
                                "crimsonview.options.regex.button.disableall"));
        disableAllButton.addActionListener(e -> setAllEnabled(false));
        toolbar.add(disableAllButton);
        toolbar.add(Box.createHorizontalStrut(8));

        JButton importButton =
                new JButton(
                        Constant.messages.getString("crimsonview.options.regex.button.import"));
        importButton.setToolTipText(
                Constant.messages.getString("crimsonview.options.regex.button.import.tooltip"));
        importButton.addActionListener(e -> importRules());
        toolbar.add(importButton);
        toolbar.add(Box.createHorizontalStrut(4));

        JButton exportButton =
                new JButton(
                        Constant.messages.getString("crimsonview.options.regex.button.export"));
        exportButton.setToolTipText(
                Constant.messages.getString("crimsonview.options.regex.button.export.tooltip"));
        exportButton.addActionListener(e -> exportRules());
        toolbar.add(exportButton);
        toolbar.add(Box.createHorizontalStrut(8));

        JButton resetDefaultsButton =
                new JButton(
                        Constant.messages.getString("crimsonview.options.regex.button.defaults"));
        resetDefaultsButton.addActionListener(
                e -> {
                    int choice =
                            JOptionPane.showConfirmDialog(
                                    (Component) OptionsRedactPanel.this,
                                    Constant.messages.getString(
                                            "crimsonview.options.regex.confirm.defaults"),
                                    Constant.messages.getString(
                                            "crimsonview.options.regex.button.defaults"),
                                    JOptionPane.OK_CANCEL_OPTION,
                                    JOptionPane.QUESTION_MESSAGE);
                    if (choice == JOptionPane.OK_OPTION) {
                        List<RedactEntry> defaults = new ArrayList<>();
                        for (RedactEntry entry : RedactStorage.createDefaults()) {
                            defaults.add(new RedactEntry(entry));
                        }
                        tableModel.setEntries(defaults);
                    }
                });
        toolbar.add(resetDefaultsButton);
        bottom.add(toolbar, BorderLayout.NORTH);

        JPanel testPanel = new JPanel(new GridBagLayout());
        testPanel.setBorder(
                BorderFactory.createTitledBorder(
                        Constant.messages.getString("crimsonview.options.regex.test.title")));
        GridBagConstraints tc = new GridBagConstraints();
        tc.insets = new Insets(3, 3, 3, 3);
        tc.fill = GridBagConstraints.HORIZONTAL;
        tc.gridx = 0;
        tc.gridy = 0;
        tc.weightx = 0;
        JLabel sampleLabel =
                new JLabel(Constant.messages.getString("crimsonview.options.regex.test.sample"));
        testPanel.add(sampleLabel, tc);

        sampleField = new JTextField(40);
        tc.gridx = 1;
        tc.weightx = 1.0;
        sampleLabel.setLabelFor(sampleField);
        testPanel.add(sampleField, tc);

        JButton testButton =
                new JButton(Constant.messages.getString("crimsonview.options.regex.test.button"));
        tc.gridx = 2;
        tc.weightx = 0;
        testPanel.add(testButton, tc);

        testResult = new JTextArea(3, 40);
        testResult.setEditable(false);
        testResult.setLineWrap(true);
        testResult.setWrapStyleWord(false);
        testResult.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
        JScrollPane resultScroll = new JScrollPane(testResult);
        tc.gridx = 0;
        tc.gridy = 1;
        tc.gridwidth = 3;
        tc.weightx = 1.0;
        tc.fill = GridBagConstraints.BOTH;
        testPanel.add(resultScroll, tc);

        testButton.addActionListener(e -> runTest());
        bottom.add(testPanel, BorderLayout.CENTER);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private void applyFilter() {
        String text = filterField != null ? filterField.getText().trim() : "";
        if (tableSorter == null) {
            return;
        }
        if (text.isEmpty()) {
            tableSorter.setRowFilter(null);
        } else {
            final String needle = text.toLowerCase(Locale.ROOT);
            tableSorter.setRowFilter(
                    new RowFilter<RedactTableModel, Integer>() {
                        @Override
                        public boolean include(
                                Entry<? extends RedactTableModel, ? extends Integer> entry) {
                            RedactTableModel model = entry.getModel();
                            RedactEntry rule = model.getEntries().get(entry.getIdentifier());
                            return rule.getName().toLowerCase(Locale.ROOT).contains(needle)
                                    || (rule.getPattern() != null
                                            && rule.getPattern()
                                                    .toLowerCase(Locale.ROOT)
                                                    .contains(needle));
                        }
                    });
        }
    }

    private int selectedModelRow() {
        int viewRow = redactTable.getSelectedRow();
        if (viewRow < 0) {
            return -1;
        }
        return redactTable.convertRowIndexToModel(viewRow);
    }

    private void setAllEnabled(boolean enabled) {
        for (RedactEntry entry : tableModel.getEntries()) {
            entry.setEnabled(enabled);
        }
        tableModel.fireTableDataChanged();
    }

    private void updateTestForSelection() {
        if (testResult != null) {
            testResult.setText("");
        }
    }

    private void runTest() {
        int row = selectedModelRow();
        if (row < 0) {
            testResult.setText(
                    Constant.messages.getString("crimsonview.options.regex.test.noselection"));
            return;
        }
        RedactEntry entry = tableModel.getEntries().get(row);
        String error = entry.getValidationError();
        if (error != null) {
            testResult.setText(
                    Constant.messages.getString("crimsonview.options.regex.dialog.invalid")
                            + " "
                            + error);
            return;
        }
        String sample = sampleField.getText();
        String replacement =
                (entry.getReplacement() != null && !entry.getReplacement().isEmpty())
                        ? entry.getReplacement()
                        : replacementField.getText().trim();
        if (replacement.isEmpty()) {
            replacement = "[redacted]";
        }
        try {
            Pattern pattern = entry.getCompiledPattern();
            if (pattern == null) {
                testResult.setText(
                        Constant.messages.getString("crimsonview.options.regex.dialog.invalid"));
                return;
            }
            Matcher matcher = pattern.matcher(RegexDeadline.wrap(sample, 250));
            if (!matcher.find()) {
                testResult.setText(
                        Constant.messages.getString("crimsonview.options.regex.test.nomatch"));
                return;
            }
            String replaced =
                    pattern.matcher(RegexDeadline.wrap(sample, 250))
                            .replaceAll(Matcher.quoteReplacement(replacement));
            testResult.setText(
                    Constant.messages.getString("crimsonview.options.regex.test.match")
                            + "\n"
                            + replaced);
        } catch (RegexDeadline.TimeoutException e) {
            testResult.setText(
                    Constant.messages.getString("crimsonview.options.regex.test.timeout"));
        } catch (Exception e) {
            testResult.setText(
                    Constant.messages.getString("crimsonview.options.regex.dialog.error")
                            + ": "
                            + e.getMessage());
        }
    }

    private RedactEntry showRuleDialog(RedactEntry existing) {
        JTextField nameField = new JTextField(existing != null ? existing.getName() : "", 24);
        JTextField regexField = new JTextField(existing != null ? existing.getPattern() : "", 48);
        JTextField replacementField =
                new JTextField(
                        existing != null && existing.getReplacement() != null
                                ? existing.getReplacement()
                                : "",
                        20);
        JCheckBox enabledBox =
                new JCheckBox(
                        Constant.messages.getString("crimsonview.options.regex.col.enabled"),
                        existing == null || existing.isEnabled());

        JPanel dialogPanel = new JPanel(new GridBagLayout());
        GridBagConstraints dc = new GridBagConstraints();
        dc.insets = new Insets(4, 4, 4, 4);
        dc.fill = GridBagConstraints.HORIZONTAL;
        dc.anchor = GridBagConstraints.WEST;

        addDialogRow(dialogPanel, dc, 0, "crimsonview.options.regex.dialog.name", nameField);
        addDialogRow(dialogPanel, dc, 1, "crimsonview.options.regex.dialog.regex", regexField);
        addDialogRow(
                dialogPanel,
                dc,
                2,
                "crimsonview.options.regex.dialog.replacement",
                replacementField);
        dc.gridx = 0;
        dc.gridy = 3;
        dc.gridwidth = 2;
        dialogPanel.add(enabledBox, dc);

        while (true) {
            int result =
                    JOptionPane.showConfirmDialog(
                            (Component) this,
                            dialogPanel,
                            Constant.messages.getString(
                                    existing == null
                                            ? "crimsonview.options.regex.dialog.title"
                                            : "crimsonview.options.regex.dialog.edit.title"),
                            JOptionPane.OK_CANCEL_OPTION,
                            JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) {
                return null;
            }
            String name = nameField.getText().trim();
            String regex = regexField.getText().trim();
            String replacement = replacementField.getText().trim();
            if (name.isEmpty() || regex.isEmpty()) {
                JOptionPane.showMessageDialog(
                        (Component) this,
                        Constant.messages.getString(
                                "crimsonview.options.regex.dialog.required"),
                        Constant.messages.getString("crimsonview.options.regex.dialog.error"),
                        JOptionPane.WARNING_MESSAGE);
                continue;
            }
            if (regex.length() > RedactEntry.MAX_PATTERN_LENGTH) {
                JOptionPane.showMessageDialog(
                        (Component) this,
                        Constant.messages.getString(
                                        "crimsonview.options.regex.dialog.toolong")
                                + " "
                                + RedactEntry.MAX_PATTERN_LENGTH,
                        Constant.messages.getString("crimsonview.options.regex.dialog.error"),
                        JOptionPane.WARNING_MESSAGE);
                continue;
            }
            try {
                Pattern.compile(regex);
            } catch (PatternSyntaxException ex) {
                JOptionPane.showMessageDialog(
                        (Component) this,
                        Constant.messages.getString(
                                        "crimsonview.options.regex.dialog.invalid")
                                + " "
                                + ex.getMessage(),
                        Constant.messages.getString("crimsonview.options.regex.dialog.error"),
                        JOptionPane.ERROR_MESSAGE);
                continue;
            }
            return new RedactEntry(
                    name, regex, enabledBox.isSelected(), replacement.isEmpty() ? null : replacement);
        }
    }

    private static void addDialogRow(
            JPanel panel, GridBagConstraints dc, int row, String labelKey, JTextField field) {
        dc.gridx = 0;
        dc.gridy = row;
        dc.gridwidth = 1;
        dc.weightx = 0;
        JLabel label = new JLabel(Constant.messages.getString(labelKey));
        label.setLabelFor(field);
        panel.add(label, dc);
        dc.gridx = 1;
        dc.weightx = 1.0;
        panel.add(field, dc);
    }

    private void importRules() {
        JFileChooser chooser = new JFileChooser(lastImportExportDir);
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("XML Files", "xml"));
        if (chooser.showOpenDialog((Component) this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File selected = chooser.getSelectedFile();
        lastImportExportDir = selected.getParentFile();
        try {
            List<RedactEntry> imported = RedactStorage.loadFromFile(selected);
            int added = 0;
            int invalid = 0;
            int skippedLimit = 0;
            for (RedactEntry entry : imported) {
                if (entry.getValidationError() != null) {
                    invalid++;
                    continue;
                }
                if (tableModel.getEntries().size() >= MAX_REGEX_RULES) {
                    skippedLimit++;
                    continue;
                }
                tableModel.addEntry(new RedactEntry(entry));
                added++;
            }
            JOptionPane.showMessageDialog(
                    (Component) this,
                    Constant.messages.getString("crimsonview.options.regex.import.summary")
                            + " "
                            + added
                            + " / "
                            + imported.size()
                            + " ("
                            + Constant.messages.getString("crimsonview.options.regex.import.invalid")
                            + ": "
                            + invalid
                            + ", "
                            + Constant.messages.getString("crimsonview.options.regex.import.limit")
                            + ": "
                            + skippedLimit
                            + ")",
                    Constant.messages.getString("crimsonview.options.regex.button.import"),
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(
                    (Component) this,
                    Constant.messages.getString("crimsonview.options.regex.dialog.error")
                            + ": "
                            + ex.getMessage(),
                    Constant.messages.getString("crimsonview.options.regex.dialog.error"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void exportRules() {
        JFileChooser chooser = new JFileChooser(lastImportExportDir);
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("XML Files", "xml"));
        if (chooser.showSaveDialog((Component) this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File selected = chooser.getSelectedFile();
        if (!selected.getName().toLowerCase(Locale.ROOT).endsWith(".xml")) {
            selected = new File(selected.getParentFile(), selected.getName() + ".xml");
        }
        lastImportExportDir = selected.getParentFile();
        try {
            RedactStorage.saveToFile(tableModel.getEntries(), selected);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(
                    (Component) this,
                    Constant.messages.getString("crimsonview.options.regex.dialog.error")
                            + ": "
                            + ex.getMessage(),
                    Constant.messages.getString("crimsonview.options.regex.dialog.error"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    // Helpers for layout

    private static GridBagConstraints baseConstraints() {
        GridBagConstraints gc = new GridBagConstraints();
        gc.gridx = 0;
        gc.gridy = 0;
        gc.gridwidth = 2;
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.anchor = GridBagConstraints.NORTHWEST;
        gc.weightx = 1.0;
        gc.insets = new Insets(4, 4, 4, 4);
        return gc;
    }

    private static void addSectionLabel(JPanel panel, GridBagConstraints gc, String key) {
        gc.gridx = 0;
        gc.gridwidth = 2;
        gc.weightx = 1.0;
        gc.insets = new Insets(12, 4, 4, 4);
        JLabel label = new JLabel(Constant.messages.getString(key));
        label.setFont(label.getFont().deriveFont(java.awt.Font.BOLD, 12.5f));
        panel.add(label, gc);
        gc.gridy++;
        gc.insets = new Insets(4, 4, 4, 4);
    }

    private static void addFullRow(JPanel panel, GridBagConstraints gc, Component comp) {
        gc.gridx = 0;
        gc.gridwidth = 2;
        gc.weightx = 1.0;
        panel.add(comp, gc);
        gc.gridy++;
    }

    private static void addLabeledRow(
            JPanel panel, GridBagConstraints gc, JLabel label, Component field) {
        gc.gridx = 0;
        gc.gridwidth = 1;
        gc.weightx = 0;
        panel.add(label, gc);
        gc.gridx = 1;
        gc.weightx = 1.0;
        label.setLabelFor(field);
        panel.add(field, gc);
        gc.gridx = 0;
        gc.gridwidth = 2;
        gc.weightx = 1.0;
        gc.gridy++;
    }

    private static void addVerticalFiller(JPanel panel, GridBagConstraints gc) {
        gc.gridx = 0;
        gc.gridwidth = 2;
        gc.weighty = 1.0;
        gc.fill = GridBagConstraints.BOTH;
        panel.add(new JPanel(), gc);
        gc.weighty = 0;
    }

    private static void updateColorButton(JButton button, Color color) {
        BufferedImage img = new BufferedImage(24, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setColor(color);
            g.fillRect(1, 1, 22, 14);
            g.setColor(Color.DARK_GRAY);
            g.drawRect(0, 0, 23, 15);
        } finally {
            g.dispose();
        }
        button.setIcon(new ImageIcon(img));
        button.setText(String.format("#%06X", color.getRGB() & 0xFFFFFF));
    }

    @Override
    public void initParam(Object obj) {
        RedactConfig config = extension.getRedactConfig();
        lightModeEnabledCheckBox.setSelected(config.isLightModeEnabled());
        wordWrapCheckBox.setSelected(config.isWordWrap());
        fontSizeSpinner.setValue(config.getFontSize());

        enableCheckBox.setSelected(config.isEnabled());
        replacementField.setText(config.getReplacementText());

        screenshotCheckBox.setSelected(config.isRedactScreenshots());
        lightModeCheckBox.setSelected(config.isLightModeScreenshots());
        optimizeSpaceCheckBox.setSelected(config.isOptimizeScreenshotSpace());
        truncateLinesCheckBox.setSelected(config.isScreenshotTruncateLines());
        screenshotCaptionCheckBox.setSelected(config.isScreenshotCaption());
        maxWidthSpinner.setValue(config.getScreenshotMaxWidth());

        pencilColor = new Color(config.getPencilScreenshotColor() & 0xFFFFFF);
        highlightColor = new Color(config.getHighlightScreenshotColor() & 0xFFFFFF);
        updateColorButton(pencilColorButton, pencilColor);
        updateColorButton(highlightColorButton, highlightColor);

        persistentAnnotationsCheckBox.setSelected(config.isPersistentAnnotations());

        List<RedactEntry> copies = new ArrayList<>();
        for (RedactEntry entry : config.getEntries()) {
            copies.add(new RedactEntry(entry));
        }
        tableModel.setEntries(copies);
        if (filterField != null) {
            filterField.setText("");
        }
        if (screenshotPreview != null) {
            screenshotPreview.repaint();
        }
    }

    @Override
    public void saveParam(Object obj) throws Exception {
        RedactConfig config = extension.getRedactConfig();
        config.setLightModeEnabled(lightModeEnabledCheckBox.isSelected());
        config.setWordWrap(wordWrapCheckBox.isSelected());
        config.setFontSize(intFromSpinner(fontSizeSpinner, "crimsonview.options.fontsize.invalid"));

        config.setEnabled(enableCheckBox.isSelected());
        String replacement = replacementField.getText().trim();
        config.setReplacementText(replacement.isEmpty() ? "[redacted]" : replacement);

        config.setRedactScreenshots(screenshotCheckBox.isSelected());
        config.setLightModeScreenshots(lightModeCheckBox.isSelected());
        config.setOptimizeScreenshotSpace(optimizeSpaceCheckBox.isSelected());
        config.setScreenshotTruncateLines(truncateLinesCheckBox.isSelected());
        config.setScreenshotCaption(screenshotCaptionCheckBox.isSelected());
        config.setScreenshotMaxWidth(
                intFromSpinner(maxWidthSpinner, "crimsonview.options.maxwidth.invalid"));

        config.setPencilScreenshotColor(pencilColor.getRGB() & 0xFFFFFF);
        config.setHighlightScreenshotColor(highlightColor.getRGB() & 0xFFFFFF);
        config.setPersistentAnnotations(persistentAnnotationsCheckBox.isSelected());

        List<RedactEntry> saved = new ArrayList<>();
        for (RedactEntry entry : tableModel.getEntries()) {
            saved.add(new RedactEntry(entry));
        }
        config.setEntries(saved);
        config.save();
        config.saveEntries();
        SwingUtilities.invokeLater(() -> extension.refreshCurrentMessage());
    }

    private static int intFromSpinner(JSpinner spinner, String errorKey) {
        try {
            spinner.commitEdit();
        } catch (java.text.ParseException e) {
            throw new IllegalArgumentException(Constant.messages.getString(errorKey));
        }
        Object value = spinner.getValue();
        if (!(value instanceof Number)) {
            throw new IllegalArgumentException(Constant.messages.getString(errorKey));
        }
        return ((Number) value).intValue();
    }

    @Override
    public String getHelpIndex() {
        return null;
    }

    // Inner classes

    private class RedactTableModel extends AbstractTableModel {

        private static final long serialVersionUID = 1L;

        private final String[] columnNames = {
            Constant.messages.getString("crimsonview.options.regex.col.enabled"),
            Constant.messages.getString("crimsonview.options.regex.col.name"),
            Constant.messages.getString("crimsonview.options.regex.col.regex"),
            Constant.messages.getString("crimsonview.options.regex.col.replacement")
        };

        private List<RedactEntry> entries = new ArrayList<>();

        @Override
        public int getRowCount() {
            return entries.size();
        }

        @Override
        public int getColumnCount() {
            return columnNames.length;
        }

        @Override
        public String getColumnName(int column) {
            return columnNames[column];
        }

        @Override
        public Class<?> getColumnClass(int columnIndex) {
            return columnIndex == 0 ? Boolean.class : String.class;
        }

        @Override
        public boolean isCellEditable(int rowIndex, int columnIndex) {
            return true;
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            RedactEntry entry = entries.get(rowIndex);
            switch (columnIndex) {
                case 0:
                    return Boolean.valueOf(entry.isEnabled());
                case 1:
                    return entry.getName();
                case 2:
                    return entry.getPattern();
                case 3:
                    return entry.getReplacement() != null ? entry.getReplacement() : "";
                default:
                    return null;
            }
        }

        @Override
        public void setValueAt(Object value, int rowIndex, int columnIndex) {
            RedactEntry entry = entries.get(rowIndex);
            switch (columnIndex) {
                case 0:
                    entry.setEnabled(Boolean.TRUE.equals(value));
                    break;
                case 1:
                    entry.setName(value != null ? value.toString() : "");
                    break;
                case 2:
                    String newPattern = (String) value;
                    if (newPattern != null && !newPattern.isEmpty()) {
                        if (newPattern.length() > RedactEntry.MAX_PATTERN_LENGTH) {
                            showInvalidPattern(
                                    Constant.messages.getString(
                                                    "crimsonview.options.regex.dialog.toolong")
                                            + " "
                                            + RedactEntry.MAX_PATTERN_LENGTH);
                            fireTableCellUpdated(rowIndex, columnIndex);
                            return;
                        }
                        try {
                            Pattern.compile(newPattern);
                        } catch (PatternSyntaxException ex) {
                            showInvalidPattern(ex.getMessage());
                            fireTableCellUpdated(rowIndex, columnIndex);
                            return;
                        }
                    }
                    entry.setPattern(newPattern);
                    break;
                case 3:
                    String text = (String) value;
                    entry.setReplacement((text != null && !text.isEmpty()) ? text : null);
                    break;
                default:
                    break;
            }
            fireTableCellUpdated(rowIndex, columnIndex);
        }

        private void showInvalidPattern(String message) {
            JOptionPane.showMessageDialog(
                    (Component) OptionsRedactPanel.this,
                    Constant.messages.getString("crimsonview.options.regex.dialog.invalid")
                            + " "
                            + message,
                    Constant.messages.getString("crimsonview.options.regex.dialog.error"),
                    JOptionPane.ERROR_MESSAGE);
        }

        public void addEntry(RedactEntry entry) {
            if (entries.size() >= MAX_REGEX_RULES) {
                JOptionPane.showMessageDialog(
                        (Component) OptionsRedactPanel.this,
                        Constant.messages.getString("crimsonview.options.regex.limit")
                                + " ("
                                + MAX_REGEX_RULES
                                + ")",
                        Constant.messages.getString("crimsonview.options.regex.dialog.error"),
                        JOptionPane.WARNING_MESSAGE);
                return;
            }
            entries.add(entry);
            fireTableRowsInserted(entries.size() - 1, entries.size() - 1);
        }

        public void replaceEntry(int row, RedactEntry entry) {
            entries.set(row, entry);
            fireTableRowsUpdated(row, row);
        }

        public void removeEntry(int row) {
            entries.remove(row);
            fireTableRowsDeleted(row, row);
        }

        public List<RedactEntry> getEntries() {
            return entries;
        }

        public void setEntries(List<RedactEntry> entries) {
            this.entries = new ArrayList<>(entries);
            fireTableDataChanged();
        }
    }

    private static class TextCellEditor extends AbstractCellEditor implements TableCellEditor {
        private static final long serialVersionUID = 1L;
        private final JTextField field = new JTextField();

        @Override
        public Component getTableCellEditorComponent(
                JTable table, Object value, boolean isSelected, int row, int column) {
            field.setText(value != null ? value.toString() : "");
            return field;
        }

        @Override
        public Object getCellEditorValue() {
            return field.getText();
        }
    }

    private static class TextCellRenderer extends DefaultTableCellRenderer {
        private static final long serialVersionUID = 1L;

        @Override
        public Component getTableCellRendererComponent(
                JTable table,
                Object value,
                boolean isSelected,
                boolean hasFocus,
                int row,
                int column) {
            Component c =
                    super.getTableCellRendererComponent(
                            table, value, isSelected, hasFocus, row, column);
            setToolTipText(value != null ? value.toString() : null);
            return c;
        }
    }

    private static class PatternRenderer extends DefaultTableCellRenderer {
        private static final long serialVersionUID = 1L;

        @Override
        public Component getTableCellRendererComponent(
                JTable table,
                Object value,
                boolean isSelected,
                boolean hasFocus,
                int row,
                int column) {
            Component c =
                    super.getTableCellRendererComponent(
                            table, value, isSelected, hasFocus, row, column);
            c.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12));
            setToolTipText(value != null ? value.toString() : null);
            return c;
        }
    }

    private static class CheckboxRenderer extends JCheckBox implements TableCellRenderer {
        private static final long serialVersionUID = 1L;

        CheckboxRenderer() {
            setHorizontalAlignment(CENTER);
        }

        @Override
        public Component getTableCellRendererComponent(
                JTable table,
                Object value,
                boolean isSelected,
                boolean hasFocus,
                int row,
                int column) {
            setSelected(value != null && (Boolean) value);
            setBackground(isSelected ? table.getSelectionBackground() : table.getBackground());
            return this;
        }
    }

    private static class CheckboxEditor extends AbstractCellEditor implements TableCellEditor {
        private static final long serialVersionUID = 1L;
        private final JCheckBox checkbox = new JCheckBox();

        CheckboxEditor() {
            checkbox.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        }

        @Override
        public Component getTableCellEditorComponent(
                JTable table, Object value, boolean isSelected, int row, int column) {
            checkbox.setSelected(value != null && (Boolean) value);
            return checkbox;
        }

        @Override
        public Object getCellEditorValue() {
            return Boolean.valueOf(checkbox.isSelected());
        }
    }

    /** Small schematic preview of screenshot theme, caption, redaction and annotation colours. */
    private final class ScreenshotPreviewPanel extends JPanel {
        private static final long serialVersionUID = 1L;

        ScreenshotPreviewPanel() {
            setPreferredSize(new Dimension(520, 150));
            setBorder(BorderFactory.createLineBorder(new Color(160, 160, 160)));
            setToolTipText(Constant.messages.getString("crimsonview.options.screenshot.preview.tooltip"));
        }

        @Override
        protected void paintComponent(java.awt.Graphics g) {
            super.paintComponent(g);
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            try {
                boolean light = lightModeCheckBox == null || lightModeCheckBox.isSelected();
                boolean redact = screenshotCheckBox != null && screenshotCheckBox.isSelected();
                boolean caption = screenshotCaptionCheckBox != null && screenshotCaptionCheckBox.isSelected();
                Color bg = light ? Color.WHITE : new Color(40, 44, 52);
                Color fg = light ? new Color(60, 65, 75) : new Color(205, 210, 220);
                Color key = light ? new Color(180, 20, 40) : new Color(224, 108, 117);
                Color str = light ? new Color(0, 0, 128) : new Color(152, 195, 127);
                int w = getWidth();
                int h = getHeight();
                g2.setColor(bg);
                g2.fillRect(0, 0, w, h);
                g2.setColor(light ? new Color(200, 200, 200) : new Color(70, 74, 84));
                g2.drawLine(w / 2, 26, w / 2, h - 8);

                g2.setFont(getFont().deriveFont(java.awt.Font.BOLD, 11f));
                g2.setColor(light ? new Color(180, 20, 40) : new Color(240, 113, 120));
                g2.drawString("Request", 10, 16);
                g2.drawString("Response", w / 2 + 10, 16);
                int y = 32;
                if (caption) {
                    g2.setColor(new Color(130, 130, 130));
                    g2.setFont(getFont().deriveFont(java.awt.Font.PLAIN, 9f));
                    g2.drawString("GET /api/users  |  2026-12-29T12:00:00Z", 10, y);
                    g2.drawString("200 OK  |  2026-12-29T12:00:00Z", w / 2 + 10, y);
                    y += 15;
                }
                g2.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 11));
                g2.setColor(key);
                g2.drawString("GET", 10, y);
                g2.setColor(fg);
                g2.drawString(" https://example.com/api/users", 40, y);
                g2.setColor(str);
                g2.drawString("Authorization: ", 10, y + 15);
                g2.setColor(fg);
                g2.drawString(redact ? "[redacted]" : "Bearer eyJ...", 105, y + 15);
                g2.drawString("Content-Type: application/json", 10, y + 30);

                g2.setColor(key);
                g2.drawString("HTTP/1.1 ", w / 2 + 10, y);
                g2.setColor(str);
                g2.drawString("200 OK", w / 2 + 68, y);
                g2.setColor(fg);
                g2.drawString("{", w / 2 + 10, y + 15);
                g2.drawString("  \"token\": \"" + (redact ? "[redacted]" : "eyJ...") + "\"", w / 2 + 10, y + 30);
                g2.drawString("}", w / 2 + 10, y + 45);

                Color hl = (highlightColor != null) ? highlightColor : new Color(0xFFFF00);
                Color pc = (pencilColor != null) ? pencilColor : new Color(0x00FF00);
                int hx = w / 2 + 86;
                int hy = y + 21;
                g2.setColor(new Color(hl.getRed(), hl.getGreen(), hl.getBlue(), 120));
                g2.fillRect(hx, hy, 62, 12);
                g2.setColor(pc);
                g2.drawLine(10, y + 48, 130, y + 48);

                g2.setColor(new Color(150, 150, 150));
                g2.drawString("highlight", hx, hy + 26);
                g2.drawString("pencil", 10, y + 61);
            } finally {
                g2.dispose();
            }
        }
    }
}
