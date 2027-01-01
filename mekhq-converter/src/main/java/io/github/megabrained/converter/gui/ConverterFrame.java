/*
 * Copyright (C) 2026-2027 MegaBrained Contributors. All Rights Reserved.
 *
 * This file is part of MegaBrained, a BattleTech campaign exporter targeting
 * MegaMek and MekHQ (https://megamek.org). MegaMek and MekHQ are
 * Copyright (C) The MegaMek Team and licensed under GPLv3.
 *
 * MegaBrained is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License (GPL),
 * version 3 or (at your option) any later version,
 * as published by the Free Software Foundation.
 *
 * MegaBrained is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * A copy of the GPL should have been included with this project;
 * if not, see <https://www.gnu.org/licenses/>.
 *
 * NOTICE: MegaBrained is a community project creating free software for the
 * BattleTech community and integrating with MegaMek/MekHQ.
 *
 * MechWarrior, BattleMech, `Mech and AeroTech are registered trademarks
 * of The Topps Company, Inc. All Rights Reserved.
 *
 * Catalyst Game Labs and the Catalyst Game Labs logo are trademarks of
 * InMediaRes Productions, LLC.
 *
 * MechWarrior Copyright Microsoft Corporation. MegaBrained was created under
 * Microsoft's "Game Content Usage Rules"
 * <https://www.xbox.com/en-US/developers/rules> and it is not endorsed by or
 * affiliated with Microsoft.
 */
package io.github.megabrained.converter.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;

import io.github.megabrained.converter.CliArgs;
import io.github.megabrained.converter.campaign.ConversionOptions;
import io.github.megabrained.converter.campaign.ConverterProcessLauncher;
import jakarta.annotation.Nullable;

/**
 * Desktop Swing window for configuring, running, and reviewing HBS BattleTech to MekHQ campaign conversions.
 */
public final class ConverterFrame extends JFrame {
    private static final Logger LOGGER = Logger.getLogger(ConverterFrame.class.getName());

    private static final String REPORT_FILE_NAME = "translation-report.md";

    private static final Color COLOR_OK = new Color(0x4CAF50);
    private static final Color COLOR_WARN = new Color(0xF0AD4E);
    private static final Color COLOR_ERROR = new Color(0xE05A5A);

    private final ConverterPreferences preferences;

    private final JTextField inputField = new JTextField();
    private final JTextField mekhqField = new JTextField();
    private final JTextField outputField = new JTextField();
    private final JTextField userDirField = new JTextField();
    private final JTextField mapsDirField = new JTextField();

    private final JLabel mekhqStatusLabel = new JLabel(" ");
    private final JLabel userDirStatusLabel = new JLabel(" ");
    private final JCheckBox fillSupportCheckbox = new JCheckBox(
          "Generate missing support staff & ship crew (MekHQ generator)", true);
    private final JCheckBox verifyCheckbox = new JCheckBox(
          "Verify generated campaign via MekHQ reload", true);
    private final JCheckBox includeDeceasedCheckbox = new JCheckBox(
          "Include deceased (graveyard) pilots", false);

    private final JButton convertButton = new JButton("Convert Campaign");
    private final JButton openOutputButton = new JButton("Open Output Folder");
    private final JButton openReportButton = new JButton("Open Translation Report");
    private final JProgressBar progressBar = new JProgressBar();
    private final JLabel bannerLabel = new JLabel(
          "Ready. Choose an HBS export file and MekHQ folder (hover any field or option for help).");

    private final JTabbedPane outputTabs = new JTabbedPane();
    private final JTextArea reportArea = new JTextArea();
    private final JTextArea logArea = new JTextArea();

    private @Nullable Path lastOutputDir;
    private @Nullable Path lastReportMarkdown;
    private @Nullable Path lastConfiguredMekHqUserDir;
    private @Nullable String autoFilledOutputText;
    private @Nullable String autoFilledUserDirText;
    private boolean updatingOutputProgrammatically;
    private boolean updatingUserDirProgrammatically;
    private volatile @Nullable Process activeProcess;

    /**
     * Constructs and populates the converter window.
     *
     * @param initialArgs optional CLI prefill values
     * @param preferences persistence helper for last-used paths
     */
    public ConverterFrame(CliArgs initialArgs, ConverterPreferences preferences) {
        super("MegaBrained — HBS BattleTech to MekHQ Converter");
        this.preferences = preferences;

        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(860, 680));
        setPreferredSize(new Dimension(960, 760));
        applyWindowIcon();
        configureTooltips();

        buildLayout();
        populateInitialState(initialArgs);
        wireListeners();
        onMekHqDirChanged(false);

        pack();
        setLocationRelativeTo(null);
    }

    private void buildLayout() {
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel topPanel = new JPanel(new BorderLayout(8, 8));
        topPanel.add(buildFormPanel(), BorderLayout.CENTER);
        topPanel.add(buildActionPanel(), BorderLayout.SOUTH);

        reportArea.setEditable(false);
        reportArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        reportArea.setLineWrap(true);
        reportArea.setWrapStyleWord(true);
        reportArea.setText("Run a conversion to view the generated translation report here.");

        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        outputTabs.addTab("Translation Report", new JScrollPane(reportArea));
        outputTabs.addTab("Conversion Log", new JScrollPane(logArea));
        outputTabs.setToolTipTextAt(0, ConverterTooltips.TAB_REPORT);
        outputTabs.setToolTipTextAt(1, ConverterTooltips.TAB_LOG);

        root.add(topPanel, BorderLayout.NORTH);
        root.add(outputTabs, BorderLayout.CENTER);
        setContentPane(root);
    }

    private JPanel buildFormPanel() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createTitledBorder("Conversion Settings"));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 6, 4, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        int row = 0;
        addFileRow(form, gbc, row++, "HBS Export (hbs-export.json):", inputField,
              "Browse...", ConverterTooltips.INPUT_EXPORT, () -> browseFile(inputField, true));

        addFileRow(form, gbc, row++, "MekHQ Install Folder:", mekhqField,
              "Browse...", ConverterTooltips.MEKHQ_INSTALL, () -> browseDirectory(mekhqField));

        gbc.gridx = 1;
        gbc.gridy = row++;
        gbc.gridwidth = 2;
        gbc.weightx = 1.0;
        mekhqStatusLabel.setFont(mekhqStatusLabel.getFont().deriveFont(Font.ITALIC, 11.5f));
        mekhqStatusLabel.setToolTipText(ConverterTooltips.MEKHQ_STATUS);
        form.add(mekhqStatusLabel, gbc);
        gbc.gridwidth = 1;

        addFileRow(form, gbc, row++, "Output Folder:", outputField,
              "Browse...", ConverterTooltips.OUTPUT_DIR, () -> browseDirectory(outputField));

        addFileRow(form, gbc, row++, "MegaMek User Data (Optional):", userDirField,
              "Browse...", ConverterTooltips.MEGAMEK_USER_DATA, () -> browseDirectory(userDirField));

        gbc.gridx = 1;
        gbc.gridy = row++;
        gbc.gridwidth = 2;
        gbc.weightx = 1.0;
        userDirStatusLabel.setFont(userDirStatusLabel.getFont().deriveFont(Font.ITALIC, 11.5f));
        userDirStatusLabel.setToolTipText(ConverterTooltips.USER_DIR_STATUS);
        form.add(userDirStatusLabel, gbc);
        gbc.gridwidth = 1;

        addFileRow(form, gbc, row++, "Custom Mapping Tables (Optional):", mapsDirField,
              "Browse...", ConverterTooltips.CUSTOM_MAPPING_TABLES, () -> browseDirectory(mapsDirField));

        fillSupportCheckbox.setToolTipText(ConverterTooltips.FILL_SUPPORT_STAFF);
        verifyCheckbox.setToolTipText(ConverterTooltips.VERIFY_RELOAD);
        includeDeceasedCheckbox.setToolTipText(ConverterTooltips.INCLUDE_DECEASED);

        JPanel checks = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 2));
        checks.add(fillSupportCheckbox);
        checks.add(verifyCheckbox);
        checks.add(includeDeceasedCheckbox);

        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.gridwidth = 3;
        gbc.weightx = 1.0;
        form.add(checks, gbc);

        return form;
    }

    private void addFileRow(
          JPanel panel,
          GridBagConstraints gbc,
          int row,
          String labelText,
          JTextField field,
          String buttonText,
          @Nullable String tooltipHtml,
          Runnable onBrowse) {
        JLabel label = new JLabel(labelText);
        label.setLabelFor(field);
        label.setToolTipText(tooltipHtml);
        field.setToolTipText(tooltipHtml);

        gbc.gridy = row;
        gbc.gridx = 0;
        gbc.weightx = 0.0;
        panel.add(label, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        panel.add(field, gbc);

        gbc.gridx = 2;
        gbc.weightx = 0.0;
        JButton browse = new JButton(buttonText);
        browse.setToolTipText(tooltipHtml);
        browse.addActionListener(e -> onBrowse.run());
        panel.add(browse, gbc);
    }

    private JPanel buildActionPanel() {
        JPanel container = new JPanel(new BorderLayout(8, 6));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        convertButton.setFont(convertButton.getFont().deriveFont(Font.BOLD));
        convertButton.setToolTipText(ConverterTooltips.CONVERT_BUTTON);
        openOutputButton.setEnabled(false);
        openOutputButton.setToolTipText(ConverterTooltips.OPEN_OUTPUT_BUTTON);
        openReportButton.setEnabled(false);
        openReportButton.setToolTipText(ConverterTooltips.OPEN_REPORT_BUTTON);
        buttons.add(convertButton);
        buttons.add(openOutputButton);
        buttons.add(openReportButton);

        progressBar.setPreferredSize(new Dimension(180, 18));
        progressBar.setStringPainted(false);
        progressBar.setVisible(false);

        JPanel topRow = new JPanel(new BorderLayout(8, 0));
        topRow.add(buttons, BorderLayout.WEST);
        topRow.add(progressBar, BorderLayout.EAST);

        bannerLabel.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        bannerLabel.setFont(bannerLabel.getFont().deriveFont(Font.BOLD));
        bannerLabel.setToolTipText(ConverterTooltips.BANNER_STATUS);

        container.add(topRow, BorderLayout.NORTH);
        container.add(bannerLabel, BorderLayout.SOUTH);
        return container;
    }

    private void populateInitialState(CliArgs initialArgs) {
        ConverterFormValidator.FormState saved = preferences.load();

        String inputText = (initialArgs.initialInput() != null)
              ? initialArgs.initialInput().toString() : nonNull(saved.inputPath());
        Path detectedMekhq = ConverterFormValidator.detectDefaultMekHqDir(
              initialArgs.initialMekhq(),
              saved.mekhqPath(),
              System.getenv("MEKHQ_HOME"),
              Path.of(""),
              ConverterProcessLauncher.locateConverterDir());
        String mekhqText = (detectedMekhq != null) ? detectedMekhq.toString() : "";
        Path parsedSavedInput = ConverterFormValidator.parseUserPath(inputText);
        Path parsedSavedOutput = ConverterFormValidator.parseUserPath(saved.outputPath());
        String outputText;
        if (initialArgs.initialOutput() != null) {
            outputText = initialArgs.initialOutput().toString();
        } else if ((detectedMekhq != null)
              && ((parsedSavedOutput == null)
                    || ConverterFormValidator.isLegacyAutoOutputDir(parsedSavedOutput, parsedSavedInput))) {
            Path suggestedOutput = ConverterFormValidator.suggestOutputDir(detectedMekhq, null);
            outputText = (suggestedOutput != null) ? suggestedOutput.toString() : "";
            autoFilledOutputText = outputText.isBlank() ? null : outputText;
        } else {
            outputText = nonNull(saved.outputPath());
            Path defaultForDetected = ConverterFormValidator.suggestOutputDir(detectedMekhq, null);
            if ((parsedSavedOutput != null) && (defaultForDetected != null)
                  && parsedSavedOutput.toAbsolutePath().normalize().equals(defaultForDetected)) {
                autoFilledOutputText = outputText;
            }
        }
        String userDirText = (initialArgs.initialUserDir() != null)
              ? initialArgs.initialUserDir().toString() : nonNull(saved.userDirPath());
        Path configuredUserDir = ConverterFormValidator.detectConfiguredMekHqUserDir(detectedMekhq);
        lastConfiguredMekHqUserDir = configuredUserDir;
        if (userDirText.isBlank() && (configuredUserDir != null)) {
            userDirText = configuredUserDir.toString();
            autoFilledUserDirText = userDirText;
        }
        String mapsDirText = (initialArgs.initialMapsDir() != null)
              ? initialArgs.initialMapsDir().toString() : nonNull(saved.mapsDirPath());

        inputField.setText(inputText);
        mekhqField.setText(mekhqText);
        setOutputFieldText(outputText);
        setUserDirFieldText(userDirText);
        mapsDirField.setText(mapsDirText);

        includeDeceasedCheckbox.setSelected(initialArgs.includeDeceased() || saved.includeDeceased());
        verifyCheckbox.setSelected(initialArgs.verify() && saved.verify());
        fillSupportCheckbox.setSelected(initialArgs.fillSupportStaff() && saved.fillSupportStaff());
    }

    private void wireListeners() {
        mekhqField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                onMekHqDirChanged(true);
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                onMekHqDirChanged(true);
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                onMekHqDirChanged(true);
            }
        });

        outputField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                onOutputEdited();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                onOutputEdited();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                onOutputEdited();
            }
        });

        userDirField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                onUserDirEdited();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                onUserDirEdited();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                onUserDirEdited();
            }
        });

        convertButton.addActionListener(e -> startConversion());
        openOutputButton.addActionListener(e -> openDesktopPath(lastOutputDir));
        openReportButton.addActionListener(e -> openDesktopPath(lastReportMarkdown));
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                Process running = activeProcess;
                if ((running != null) && running.isAlive()) {
                    running.destroyForcibly();
                }
            }
        });
    }

    private void onMekHqDirChanged(boolean allowAutoFill) {
        Path validMekHqDir = refreshMekHqStatus();
        Path configuredUserDir = ConverterFormValidator.detectConfiguredMekHqUserDir(validMekHqDir);
        lastConfiguredMekHqUserDir = configuredUserDir;

        if (allowAutoFill) {
            if (validMekHqDir != null) {
                String currentOutput = outputField.getText().trim();
                boolean outputWasAutoFilled = (autoFilledOutputText != null)
                      && currentOutput.equals(autoFilledOutputText);
                if (currentOutput.isEmpty() || outputWasAutoFilled) {
                    Path suggestedOut = ConverterFormValidator.suggestOutputDir(validMekHqDir, null);
                    if (suggestedOut != null) {
                        String nextOut = suggestedOut.toString();
                        autoFilledOutputText = nextOut;
                        setOutputFieldText(nextOut);
                    }
                }
            }

            String current = userDirField.getText().trim();
            boolean wasAutoFilled = (autoFilledUserDirText != null) && current.equals(autoFilledUserDirText);
            if ((current.isEmpty() || wasAutoFilled) && (configuredUserDir != null)) {
                String next = configuredUserDir.toString();
                autoFilledUserDirText = next;
                setUserDirFieldText(next);
            } else if (wasAutoFilled && (configuredUserDir == null)) {
                autoFilledUserDirText = null;
                setUserDirFieldText("");
            }
        }
        refreshUserDirStatus();
    }

    private void onOutputEdited() {
        if (updatingOutputProgrammatically) {
            return;
        }
        String current = outputField.getText().trim();
        if ((autoFilledOutputText != null) && !current.equals(autoFilledOutputText)) {
            autoFilledOutputText = null;
        }
    }

    private void setOutputFieldText(String text) {
        updatingOutputProgrammatically = true;
        try {
            outputField.setText(text);
        } finally {
            updatingOutputProgrammatically = false;
        }
    }

    private void onUserDirEdited() {
        if (updatingUserDirProgrammatically) {
            return;
        }
        String current = userDirField.getText().trim();
        if ((autoFilledUserDirText != null) && !current.equals(autoFilledUserDirText)) {
            autoFilledUserDirText = null;
        }
        refreshUserDirStatus();
    }

    private void setUserDirFieldText(String text) {
        updatingUserDirProgrammatically = true;
        try {
            userDirField.setText(text);
        } finally {
            updatingUserDirProgrammatically = false;
        }
    }

    private @Nullable Path refreshMekHqStatus() {
        String raw = mekhqField.getText().trim();
        if (raw.isEmpty()) {
            mekhqStatusLabel.setText("Choose the folder containing MekHQ.jar, MegaMek.jar, and data/.");
            mekhqStatusLabel.setForeground(COLOR_WARN);
            return null;
        }
        Path parsedPath = ConverterFormValidator.parseUserPath(raw);
        if (parsedPath == null) {
            mekhqStatusLabel.setText("Invalid path syntax.");
            mekhqStatusLabel.setForeground(COLOR_ERROR);
            return null;
        }
        String err = ConverterProcessLauncher.validateMekHqDir(parsedPath);
        if (err == null) {
            mekhqStatusLabel.setText("Valid MekHQ installation (MekHQ.jar & MegaMek.jar found).");
            mekhqStatusLabel.setForeground(COLOR_OK);
            return parsedPath;
        } else {
            mekhqStatusLabel.setText(err);
            mekhqStatusLabel.setForeground(COLOR_ERROR);
            return null;
        }
    }

    private void refreshUserDirStatus() {
        String raw = userDirField.getText().trim();
        Path configured = lastConfiguredMekHqUserDir;

        if (raw.isEmpty()) {
            if (configured != null) {
                userDirStatusLabel.setText("MekHQ clientsettings.xml uses " + configured
                      + " (cleared — files will be staged in <Output>/userdata/ only).");
            } else {
                userDirStatusLabel.setText(
                      "No User Files Directory configured in MekHQ clientsettings.xml — files stage in <Output>/userdata/.");
            }
            userDirStatusLabel.setForeground(mutedLabelColor());
            return;
        }

        Path parsed = ConverterFormValidator.parseUserPath(raw);
        if (parsed == null) {
            userDirStatusLabel.setText("Invalid MegaMek User Data path syntax.");
            userDirStatusLabel.setForeground(COLOR_ERROR);
            return;
        }
        if (Files.exists(parsed) && !Files.isDirectory(parsed)) {
            userDirStatusLabel.setText("Path exists and is not a folder.");
            userDirStatusLabel.setForeground(COLOR_ERROR);
            return;
        }
        if ((configured != null) && parsed.equals(configured)) {
            userDirStatusLabel.setText(
                  "Detected from MekHQ clientsettings.xml (UserDir) — portraits, custom units & fluff auto-install here.");
            userDirStatusLabel.setForeground(COLOR_OK);
        } else if (configured != null) {
            userDirStatusLabel.setText(
                  "Using selected folder (MekHQ clientsettings.xml is currently set to: " + configured + ").");
            userDirStatusLabel.setForeground(COLOR_WARN);
        } else {
            userDirStatusLabel.setText(
                  "Custom folder set (MekHQ clientsettings.xml has no UserDir yet — point Client Settings here in MekHQ).");
            userDirStatusLabel.setForeground(COLOR_WARN);
        }
    }

    private static Color mutedLabelColor() {
        Color disabled = UIManager.getColor("Label.disabledForeground");
        return (disabled != null) ? disabled : Color.GRAY;
    }

    private void browseFile(JTextField targetField, boolean autoSuggestOutput) {
        JFileChooser chooser = createChooser(targetField.getText());
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setFileFilter(new FileNameExtensionFilter("HBS Export JSON (*.json)", "json"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File selected = chooser.getSelectedFile();
            targetField.setText(selected.getAbsolutePath());
            if (autoSuggestOutput && outputField.getText().isBlank()) {
                Path validMekHq = ConverterFormValidator.parseUserPath(mekhqField.getText());
                if ((validMekHq != null) && (ConverterProcessLauncher.validateMekHqDir(validMekHq) != null)) {
                    validMekHq = null;
                }
                Path suggested = ConverterFormValidator.suggestOutputDir(validMekHq, selected.toPath());
                if (suggested != null) {
                    autoFilledOutputText = suggested.toString();
                    setOutputFieldText(autoFilledOutputText);
                }
            }
        }
    }

    private void browseDirectory(JTextField targetField) {
        JFileChooser chooser = createChooser(targetField.getText());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            targetField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private static JFileChooser createChooser(String currentText) {
        JFileChooser chooser = new JFileChooser();
        if ((currentText != null) && !currentText.isBlank()) {
            File current = new File(currentText.trim());
            if (current.isDirectory()) {
                chooser.setCurrentDirectory(current);
            } else if ((current.getParentFile() != null) && current.getParentFile().isDirectory()) {
                chooser.setCurrentDirectory(current.getParentFile());
            }
        }
        return chooser;
    }

    private ConverterFormValidator.FormState readFormState() {
        return new ConverterFormValidator.FormState(
              inputField.getText(),
              mekhqField.getText(),
              outputField.getText(),
              userDirField.getText(),
              mapsDirField.getText(),
              includeDeceasedCheckbox.isSelected(),
              verifyCheckbox.isSelected(),
              fillSupportCheckbox.isSelected());
    }

    private void startConversion() {
        ConverterFormValidator.FormState state = readFormState();
        ConverterFormValidator.ValidationResult validation = ConverterFormValidator.validate(state);
        onMekHqDirChanged(false);

        if (!validation.valid() || (validation.options() == null)) {
            String message = String.join("\n", validation.errors());
            bannerLabel.setText("Fix validation errors before converting.");
            bannerLabel.setForeground(COLOR_ERROR);
            JOptionPane.showMessageDialog(this, message, "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        preferences.save(state);
        ConversionOptions options = validation.options();

        convertButton.setEnabled(false);
        openOutputButton.setEnabled(false);
        openReportButton.setEnabled(false);
        progressBar.setVisible(true);
        progressBar.setIndeterminate(true);
        bannerLabel.setText("Converting campaign using MekHQ " + options.mekhqDir().getFileName() + "...");
        bannerLabel.setForeground(COLOR_WARN);
        logArea.setText("");
        reportArea.setText("Conversion in progress...");
        outputTabs.setSelectedIndex(1);

        new ConversionWorker(options).execute();
    }

    private void openDesktopPath(@Nullable Path target) {
        if ((target == null) || !Files.exists(target)) {
            return;
        }
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            JOptionPane.showMessageDialog(this,
                  "Desktop open is not supported on this platform.\nPath: " + target,
                  "Path Location",
                  JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            Desktop.getDesktop().open(target.toFile());
        } catch (IOException ex) {
            LOGGER.log(Level.WARNING, "Unable to open path in desktop shell: " + target, ex);
            JOptionPane.showMessageDialog(this,
                  "Could not open: " + target + "\n" + ex.getMessage(),
                  "Open Failed",
                  JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void configureTooltips() {
        ToolTipManager manager = ToolTipManager.sharedInstance();
        manager.setInitialDelay(ConverterTooltips.TOOLTIP_INITIAL_DELAY_MS);
        manager.setDismissDelay(ConverterTooltips.TOOLTIP_DISMISS_DELAY_MS);
    }

    private void applyWindowIcon() {
        URL iconUrl = ConverterFrame.class.getResource("/icons/megabrained.png");
        if (iconUrl == null) {
            return;
        }
        try {
            Image icon = ImageIO.read(iconUrl);
            if (icon != null) {
                setIconImage(icon);
            }
        } catch (IOException ex) {
            LOGGER.log(Level.FINE, "Unable to load application icon", ex);
        }
    }

    private static String nonNull(@Nullable String value) {
        return (value == null) ? "" : value;
    }

    private record WorkerOutcome(
          int exitCode,
          @Nullable String reportMarkdown,
          @Nullable String errorMessage) {
    }

    private final class ConversionWorker extends SwingWorker<WorkerOutcome, String> {
        private final ConversionOptions options;

        ConversionWorker(ConversionOptions options) {
            this.options = options;
        }

        @Override
        protected WorkerOutcome doInBackground() {
            try {
                // A failed run must not show the report that an earlier run left in the same folder
                Path reportFile = options.outputDir().resolve(REPORT_FILE_NAME);
                Files.deleteIfExists(reportFile);

                ProcessBuilder pb = ConverterProcessLauncher.buildChildProcess(options);
                publish("Launching conversion in working directory: " + options.mekhqDir());
                Process process = pb.start();
                activeProcess = process;
                try {
                    try (BufferedReader reader = new BufferedReader(
                          new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            publish(line);
                        }
                    }
                    int exitCode = process.waitFor();
                    String reportText = Files.isRegularFile(reportFile)
                          ? Files.readString(reportFile, StandardCharsets.UTF_8) : null;
                    return new WorkerOutcome(exitCode, reportText, null);
                } finally {
                    activeProcess = null;
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                LOGGER.log(Level.WARNING, "Background conversion worker was interrupted", ex);
                return new WorkerOutcome(1, null, "Conversion interrupted.");
            } catch (Exception ex) {
                LOGGER.log(Level.SEVERE, "Background conversion worker failed", ex);
                return new WorkerOutcome(1, null, ex.getClass().getSimpleName() + ": " + ex.getMessage());
            }
        }

        @Override
        protected void process(List<String> chunks) {
            for (String line : chunks) {
                logArea.append(line);
                logArea.append("\n");
            }
            logArea.setCaretPosition(logArea.getDocument().getLength());
        }

        @Override
        protected void done() {
            convertButton.setEnabled(true);
            progressBar.setIndeterminate(false);
            progressBar.setVisible(false);

            try {
                WorkerOutcome outcome = get();
                lastOutputDir = options.outputDir();
                Path mdPath = options.outputDir().resolve(REPORT_FILE_NAME);
                lastReportMarkdown = Files.isRegularFile(mdPath) ? mdPath : null;

                openOutputButton.setEnabled(Files.isDirectory(lastOutputDir));
                openReportButton.setEnabled(lastReportMarkdown != null);

                if (outcome.reportMarkdown() != null) {
                    reportArea.setText(outcome.reportMarkdown());
                    reportArea.setCaretPosition(0);
                    outputTabs.setSelectedIndex(0);
                } else if (outcome.errorMessage() != null) {
                    reportArea.setText("Conversion failed: " + outcome.errorMessage());
                }

                if (outcome.exitCode() == 0) {
                    String result = options.verify() ? "Conversion succeeded and verified" : "Conversion finished, not verified";
                    boolean hasWarnings = (outcome.reportMarkdown() != null)
                          && outcome.reportMarkdown().contains("## Warnings & Unmapped Items");
                    if (hasWarnings) {
                        bannerLabel.setText(result + ", with warnings. Review the report below.");
                        bannerLabel.setForeground(COLOR_WARN);
                    } else {
                        bannerLabel.setText(result + ".");
                        bannerLabel.setForeground(options.verify() ? COLOR_OK : COLOR_WARN);
                    }
                } else {
                    String err = (outcome.errorMessage() != null)
                          ? outcome.errorMessage() : ("Converter exited with code " + outcome.exitCode());
                    bannerLabel.setText("Conversion failed: " + err);
                    bannerLabel.setForeground(COLOR_ERROR);
                }
            } catch (Exception ex) {
                LOGGER.log(Level.SEVERE, "Failed to retrieve conversion worker outcome", ex);
                bannerLabel.setText("Conversion failed: " + ex.getMessage());
                bannerLabel.setForeground(COLOR_ERROR);
            }
        }
    }
}
