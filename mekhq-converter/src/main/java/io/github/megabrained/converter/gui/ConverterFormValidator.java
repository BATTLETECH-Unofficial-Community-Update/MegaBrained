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

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import io.github.megabrained.converter.campaign.ConversionOptions;
import io.github.megabrained.converter.campaign.ConverterProcessLauncher;
import jakarta.annotation.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Pure, headless-testable validation and path-suggestion logic backing {@link ConverterFrame}.
 */
public final class ConverterFormValidator {
    private static final Logger LOGGER = Logger.getLogger(ConverterFormValidator.class.getName());

    private ConverterFormValidator() {
    }

    /**
     * Snapshot of all editable form controls in the converter GUI.
     *
     * @param inputPath        path string to {@code hbs-export.json}
     * @param mekhqPath        path string to the MekHQ installation folder
     * @param outputPath       path string to the output folder
     * @param userDirPath      optional MegaMek user data folder path string
     * @param mapsDirPath      optional custom mapping tables folder path string
     * @param includeDeceased  whether deceased pilots are imported
     * @param verify           whether headless MekHQ reload verification is enabled
     * @param fillSupportStaff whether MekHQ built-in support staff and ship crew fill-in is enabled
     */
    public record FormState(
          @Nullable String inputPath,
          @Nullable String mekhqPath,
          @Nullable String outputPath,
          @Nullable String userDirPath,
          @Nullable String mapsDirPath,
          boolean includeDeceased,
          boolean verify,
          boolean fillSupportStaff) {
    }

    /**
     * Validation outcome for a {@link FormState}.
     *
     * @param valid              {@code true} if conversion can start
     * @param mekhqStatusOk      {@code true} if the selected MekHQ folder contains valid MekHQ/MegaMek JARs and data
     * @param mekhqStatusMessage concise status string for inline display beside the MekHQ folder picker
     * @param errors             blocking form validation errors
     * @param options            constructed {@link ConversionOptions} when {@code valid} is {@code true}, else
     *                           {@code null}
     */
    public record ValidationResult(
          boolean valid,
          boolean mekhqStatusOk,
          String mekhqStatusMessage,
          List<String> errors,
          @Nullable ConversionOptions options) {
    }

    /**
     * Validates the current GUI form state and constructs {@link ConversionOptions} when valid.
     *
     * @param state form state snapshot
     *
     * @return validation result
     */
    public static ValidationResult validate(FormState state) {
        List<String> errors = new ArrayList<>();

        Path inputFile = parseOptionalPath(state.inputPath(), "HBS export file", errors);
        if ((inputFile == null) && isBlank(state.inputPath())) {
            errors.add("Select an HBS export JSON file (hbs-export.json).");
        } else if ((inputFile != null) && !Files.isRegularFile(inputFile)) {
            errors.add("HBS export file does not exist: " + inputFile);
        }

        Path mekhqDir = parseOptionalPath(state.mekhqPath(), "MekHQ folder", errors);
        boolean mekhqOk;
        String mekhqStatus;
        if (mekhqDir == null) {
            mekhqOk = false;
            if (isBlank(state.mekhqPath())) {
                mekhqStatus = "Select a MekHQ installation folder.";
                errors.add(mekhqStatus);
            } else {
                mekhqStatus = "Invalid MekHQ folder path syntax.";
            }
        } else {
            String err = ConverterProcessLauncher.validateMekHqDir(mekhqDir);
            if (err == null) {
                mekhqOk = true;
                mekhqStatus = "Valid MekHQ installation (MekHQ.jar & MegaMek.jar found).";
            } else {
                mekhqOk = false;
                mekhqStatus = err;
                errors.add(err);
            }
        }

        Path outputDir = parseOptionalPath(state.outputPath(), "Output folder", errors);
        if ((outputDir == null) && isBlank(state.outputPath())) {
            errors.add("Select an output folder.");
        } else if ((outputDir != null) && Files.exists(outputDir) && !Files.isDirectory(outputDir)) {
            errors.add("Output path exists and is not a folder: " + outputDir);
        }

        Path userDir = parseOptionalPath(state.userDirPath(), "MegaMek user data folder", errors);
        if ((userDir != null) && Files.exists(userDir) && !Files.isDirectory(userDir)) {
            errors.add("MegaMek user data path is not a folder: " + userDir);
        }

        Path mapsDir = parseOptionalPath(state.mapsDirPath(), "Custom mapping tables folder", errors);
        if ((mapsDir != null) && !Files.isDirectory(mapsDir)) {
            errors.add("Custom mapping tables folder does not exist: " + mapsDir);
        }

        if (!errors.isEmpty()) {
            return new ValidationResult(false, mekhqOk, mekhqStatus, List.copyOf(errors), null);
        }

        ConversionOptions options = new ConversionOptions(
              inputFile,
              mekhqDir,
              outputDir,
              userDir,
              mapsDir,
              state.includeDeceased(),
              state.verify(),
              state.fillSupportStaff());
        return new ValidationResult(true, mekhqOk, mekhqStatus, List.of(), options);
    }

    /**
     * Suggests a clean default output folder under the selected MekHQ installation
     * ({@code <mekhqDir>/campaigns/megabrained}) so converted campaigns appear right inside MekHQ's Load Campaign
     * directory without cluttering existing saves. Falls back to {@code mekhq-output} beside {@code inputFile} only
     * when no MekHQ folder is available yet.
     *
     * @param mekhqDir  selected MekHQ installation directory, or {@code null}
     * @param inputFile selected export JSON file, or {@code null}
     *
     * @return suggested output folder path, or {@code null} if neither path is available
     */
    public static @Nullable Path suggestOutputDir(@Nullable Path mekhqDir, @Nullable Path inputFile) {
        if (mekhqDir != null) {
            return mekhqDir.toAbsolutePath().normalize().resolve("campaigns").resolve("megabrained");
        }
        if (inputFile != null) {
            Path normalized = inputFile.toAbsolutePath().normalize();
            Path parent = (normalized.getParent() != null) ? normalized.getParent() : Path.of(".");
            return parent.resolve("mekhq-output");
        }
        return null;
    }

    /**
     * Suggests a fallback output folder next to {@code inputFile} when no MekHQ folder is known yet.
     *
     * @param inputFile selected export JSON file
     *
     * @return suggested output folder path
     */
    public static Path suggestOutputDir(Path inputFile) {
        Path suggested = suggestOutputDir(null, inputFile);
        return (suggested != null) ? suggested : Path.of("mekhq-output").toAbsolutePath().normalize();
    }

    /**
     * Returns {@code true} if {@code outputDir} matches the legacy auto-suggested {@code mekhq-output} folder next to
     * {@code inputFile} from earlier builds (used to upgrade untouched saved defaults to
     * {@code <mekhqDir>/campaigns/megabrained} without overriding custom folders).
     *
     * @param outputDir candidate saved output directory, or {@code null}
     * @param inputFile saved input export JSON file, or {@code null}
     *
     * @return {@code true} when {@code outputDir} equals {@code <inputFile parent>/mekhq-output}
     */
    public static boolean isLegacyAutoOutputDir(@Nullable Path outputDir, @Nullable Path inputFile) {
        if ((outputDir == null) || (inputFile == null)) {
            return false;
        }
        Path legacy = suggestOutputDir(null, inputFile);
        return (legacy != null) && outputDir.toAbsolutePath().normalize().equals(legacy);
    }

    /**
     * Auto-detects a valid MekHQ installation directory from explicit CLI prefill, saved preference, {@code MEKHQ_HOME}
     * environment variable, the converter executable's own directory, or the current working directory.
     *
     * @param explicitPrefill optional CLI prefill path
     * @param savedPref       optional persisted preference string
     * @param envHome         optional {@code MEKHQ_HOME} env value
     * @param workingDir      current working directory
     *
     * @return first valid MekHQ path detected, or {@code null} if none is valid
     */
    public static @Nullable Path detectDefaultMekHqDir(
          @Nullable Path explicitPrefill,
          @Nullable String savedPref,
          @Nullable String envHome,
          Path workingDir) {
        return detectDefaultMekHqDir(explicitPrefill, savedPref, envHome, workingDir, null);
    }

    /**
     * Auto-detects a valid MekHQ installation directory, prioritizing explicit prefill, the folder containing the
     * converter executable (when dropped into a MekHQ install), saved preference, {@code MEKHQ_HOME}, and working dir.
     *
     * @param explicitPrefill optional CLI prefill path
     * @param savedPref       optional persisted preference string
     * @param envHome         optional {@code MEKHQ_HOME} env value
     * @param workingDir      current working directory
     * @param converterDir    directory containing the running converter executable/JAR, or {@code null}
     *
     * @return first valid MekHQ path detected, or {@code null} if none is valid
     */
    public static @Nullable Path detectDefaultMekHqDir(
          @Nullable Path explicitPrefill,
          @Nullable String savedPref,
          @Nullable String envHome,
          @Nullable Path workingDir,
          @Nullable Path converterDir) {
        List<Path> candidates = new ArrayList<>();
        if (explicitPrefill != null) {
            candidates.add(explicitPrefill);
        }
        if (converterDir != null) {
            candidates.add(converterDir);
        }
        Path saved = parseUserPath(savedPref);
        if (saved != null) {
            candidates.add(saved);
        }
        Path env = parseUserPath(envHome);
        if (env != null) {
            candidates.add(env);
        }
        if (workingDir != null) {
            candidates.add(workingDir);
        }
        for (Path candidate : candidates) {
            if (ConverterProcessLauncher.validateMekHqDir(candidate) == null) {
                return candidate.toAbsolutePath().normalize();
            }
        }
        return (explicitPrefill != null) ? explicitPrefill : saved;
    }

    /**
     * Reads MegaMek/MekHQ's configured {@code UserDir} preference from {@code <mekhqDir>/mmconf/clientsettings.xml}
     * ({@code <store name="ClientSettings"><preference name="UserDir" value="..."/></store>}).
     *
     * @param mekhqDir MekHQ installation directory, or {@code null}
     *
     * @return configured User Files Directory path, or {@code null} when unset, blank, or unreadable
     */
    public static @Nullable Path detectConfiguredMekHqUserDir(@Nullable Path mekhqDir) {
        if ((mekhqDir == null) || !Files.isDirectory(mekhqDir)) {
            return null;
        }
        Path settingsFile = mekhqDir.resolve("mmconf").resolve("clientsettings.xml");
        if (!Files.isRegularFile(settingsFile)) {
            return null;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);

            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(settingsFile.toFile());
            NodeList stores = doc.getElementsByTagName("store");
            for (int i = 0; i < stores.getLength(); i++) {
                Node storeNode = stores.item(i);
                if (!(storeNode instanceof Element storeEl)
                      || !"ClientSettings".equals(storeEl.getAttribute("name"))) {
                    continue;
                }
                NodeList prefs = storeEl.getElementsByTagName("preference");
                for (int j = 0; j < prefs.getLength(); j++) {
                    Node prefNode = prefs.item(j);
                    if (!(prefNode instanceof Element prefEl)
                          || !"UserDir".equals(prefEl.getAttribute("name"))) {
                        continue;
                    }
                    String rawValue = stripOuterQuotes(prefEl.getAttribute("value").trim());
                    if (rawValue.isEmpty()) {
                        return null;
                    }
                    Path rawPath = Path.of(rawValue);
                    Path resolved = rawPath.isAbsolute() ? rawPath : mekhqDir.resolve(rawPath);
                    return resolved.toAbsolutePath().normalize();
                }
            }
        } catch (Exception ex) {
            LOGGER.log(Level.FINE, "Unable to read UserDir from " + settingsFile + ": " + ex.getMessage(), ex);
        }
        return null;
    }

    /**
     * Parses a user-entered path string, trimming whitespace and optional surrounding quotes, returning {@code null}
     * if blank or syntactically invalid.
     *
     * @param raw user-entered path text
     *
     * @return normalized {@link Path}, or {@code null}
     */
    public static @Nullable Path parseUserPath(@Nullable String raw) {
        if (isBlank(raw)) {
            return null;
        }
        String trimmed = stripOuterQuotes(raw.trim());
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            return Path.of(trimmed).toAbsolutePath().normalize();
        } catch (InvalidPathException ex) {
            return null;
        }
    }

    private static @Nullable Path parseOptionalPath(@Nullable String raw, String fieldLabel, List<String> errors) {
        if (isBlank(raw)) {
            return null;
        }
        String trimmed = stripOuterQuotes(raw.trim());
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            return Path.of(trimmed).toAbsolutePath().normalize();
        } catch (InvalidPathException ex) {
            errors.add(fieldLabel + " path is invalid: " + ex.getMessage());
            return null;
        }
    }

    private static boolean isBlank(@Nullable String value) {
        return (value == null) || value.isBlank();
    }

    private static String stripOuterQuotes(String text) {
        if ((text.length() >= 2)
              && ((text.startsWith("\"") && text.endsWith("\""))
                    || (text.startsWith("'") && text.endsWith("'")))) {
            return text.substring(1, text.length() - 1).trim();
        }
        return text;
    }
}
