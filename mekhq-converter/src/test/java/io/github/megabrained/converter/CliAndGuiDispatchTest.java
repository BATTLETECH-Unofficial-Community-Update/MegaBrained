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
package io.github.megabrained.converter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.prefs.Preferences;

import io.github.megabrained.converter.gui.ConverterFormValidator;
import io.github.megabrained.converter.gui.ConverterPreferences;
import io.github.megabrained.converter.gui.ConverterTooltips;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Headless-safe unit tests for CLI argument routing, GUI form validation, path detection, and preference persistence.
 */
class CliAndGuiDispatchTest {

    @Test
    void emptyArgs_launchesGuiMode() {
        CliArgs parsed = CliArgs.parse(new String[0], null);
        assertEquals(CliArgs.Mode.GUI, parsed.mode());
        assertNull(parsed.options());
        assertTrue(parsed.verify());
        assertTrue(parsed.fillSupportStaff());
    }

    @Test
    void explicitGuiFlag_launchesGuiWithPrefills(@TempDir Path tempDir) {
        Path input = tempDir.resolve("hbs-export.json");
        CliArgs parsed = CliArgs.parse(new String[] { "--gui", "--input", input.toString() }, null);
        assertEquals(CliArgs.Mode.GUI, parsed.mode());
        assertEquals(input.toAbsolutePath().normalize(), parsed.initialInput());
    }

    @Test
    void helpFlag_routesToHelpMode() {
        CliArgs parsed = CliArgs.parse(new String[] { "--help" }, null);
        assertEquals(CliArgs.Mode.HELP, parsed.mode());
        assertTrue(CliArgs.usageText().contains("--no-fill-support-staff"));
        assertTrue(CliArgs.usageText().contains("--gui"));
    }

    @Test
    void cliFlags_parseAllOptions(@TempDir Path tempDir) {
        Path input = tempDir.resolve("export.json");
        Path mekhq = tempDir.resolve("mekhq");
        Path out = tempDir.resolve("out");
        Path userDir = tempDir.resolve("userdata");
        Path mapsDir = tempDir.resolve("maps");

        CliArgs parsed = CliArgs.parse(new String[] {
            "--input", input.toString(),
            "--mekhq", mekhq.toString(),
            "--out", out.toString(),
            "--user-dir", userDir.toString(),
            "--maps-dir", mapsDir.toString(),
            "--include-deceased",
            "--no-verify",
            "--no-fill-support-staff"
        }, null);

        assertEquals(CliArgs.Mode.CLI, parsed.mode());
        assertNotNull(parsed.options());
        assertEquals(input.toAbsolutePath().normalize(), parsed.options().inputFile());
        assertEquals(mekhq.toAbsolutePath().normalize(), parsed.options().mekhqDir());
        assertEquals(out.toAbsolutePath().normalize(), parsed.options().outputDir());
        assertEquals(userDir.toAbsolutePath().normalize(), parsed.options().userDir());
        assertEquals(mapsDir.toAbsolutePath().normalize(), parsed.options().mapsDir());
        assertTrue(parsed.options().includeDeceased());
        assertFalse(parsed.options().verify());
        assertFalse(parsed.options().fillSupportStaff());
    }

    @Test
    void missingRequiredCliArgs_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
              () -> CliArgs.parse(new String[] { "--out", "out" }, null));
        assertThrows(IllegalArgumentException.class,
              () -> CliArgs.parse(new String[] { "--unknown-flag" }, null));
    }

    @Test
    void formValidator_checksMekHqLayoutAndConstructsOptions(@TempDir Path tempDir) throws Exception {
        Path exportFile = tempDir.resolve("hbs-export.json");
        Files.writeString(exportFile, "{}");

        Path fakeMekhq = tempDir.resolve("MekHQ-Fake");
        Files.createDirectories(fakeMekhq.resolve("data"));
        Files.writeString(fakeMekhq.resolve("MekHQ.jar"), "jar");
        Files.writeString(fakeMekhq.resolve("MegaMek.jar"), "jar");
        Files.writeString(fakeMekhq.resolve("MegaMekLab.jar"), "jar");

        Path outDir = ConverterFormValidator.suggestOutputDir(fakeMekhq, exportFile);
        assertEquals(fakeMekhq.resolve("campaigns").resolve("megabrained").toAbsolutePath().normalize(), outDir);
        Path legacyOutDir = ConverterFormValidator.suggestOutputDir(exportFile);
        assertEquals(tempDir.resolve("mekhq-output").toAbsolutePath().normalize(), legacyOutDir);
        assertTrue(ConverterFormValidator.isLegacyAutoOutputDir(legacyOutDir, exportFile));
        assertFalse(ConverterFormValidator.isLegacyAutoOutputDir(outDir, exportFile));
        assertFalse(ConverterFormValidator.isLegacyAutoOutputDir(tempDir.resolve("custom-out"), exportFile));

        ConverterFormValidator.FormState validState = new ConverterFormValidator.FormState(
              exportFile.toString(),
              fakeMekhq.toString(),
              outDir.toString(),
              "",
              "",
              false,
              true,
              true);

        ConverterFormValidator.ValidationResult result = ConverterFormValidator.validate(validState);
        assertTrue(result.valid());
        assertTrue(result.mekhqStatusOk());
        assertNotNull(result.options());
        assertTrue(result.options().fillSupportStaff());

        // Missing MekHQ.jar should fail validation cleanly
        Files.delete(fakeMekhq.resolve("MekHQ.jar"));
        ConverterFormValidator.ValidationResult invalid = ConverterFormValidator.validate(validState);
        assertFalse(invalid.valid());
        assertFalse(invalid.mekhqStatusOk());
        assertTrue(invalid.mekhqStatusMessage().contains("MekHQ.jar"));
    }

    @Test
    void formValidator_handlesQuotedAndInvalidPathsGracefully(@TempDir Path tempDir) throws Exception {
        Path exportFile = tempDir.resolve("hbs-export.json");
        Files.writeString(exportFile, "{}");

        Path fakeMekhq = tempDir.resolve("MekHQ-Quoted");
        Files.createDirectories(fakeMekhq.resolve("data"));
        Files.writeString(fakeMekhq.resolve("MekHQ.jar"), "jar");
        Files.writeString(fakeMekhq.resolve("MegaMek.jar"), "jar");
        Files.writeString(fakeMekhq.resolve("MegaMekLab.jar"), "jar");

        // Windows "Copy as path" wraps paths in double quotes
        ConverterFormValidator.FormState quoted = new ConverterFormValidator.FormState(
              "\"" + exportFile + "\"",
              "\"" + fakeMekhq + "\"",
              "\"" + tempDir.resolve("out") + "\"",
              "",
              "",
              false,
              true,
              true);
        ConverterFormValidator.ValidationResult quotedResult = ConverterFormValidator.validate(quoted);
        assertTrue(quotedResult.valid());
        assertNotNull(quotedResult.options());

        // NUL character is illegal in paths on all platforms (Windows, Linux, macOS)
        ConverterFormValidator.FormState badSyntax = new ConverterFormValidator.FormState(
              exportFile.toString(),
              "bad\0path",
              tempDir.resolve("out").toString(),
              "",
              "",
              false,
              true,
              true);
        ConverterFormValidator.ValidationResult badResult = ConverterFormValidator.validate(badSyntax);
        assertFalse(badResult.valid());
        assertFalse(badResult.mekhqStatusOk());
        assertFalse(badResult.errors().isEmpty());
    }

    @Test
    void detectDefaultMekHqDir_findsValidCandidate(@TempDir Path tempDir) throws Exception {
        Path validDir = tempDir.resolve("MekHQ-Install");
        Files.createDirectories(validDir.resolve("data"));
        Files.writeString(validDir.resolve("MekHQ.jar"), "jar");
        Files.writeString(validDir.resolve("MegaMek.jar"), "jar");
        Files.writeString(validDir.resolve("MegaMekLab.jar"), "jar");

        Path detected = ConverterFormValidator.detectDefaultMekHqDir(
              null, tempDir.resolve("missing").toString(), validDir.toString(), tempDir);
        assertEquals(validDir.toAbsolutePath().normalize(), detected);

        // Dropping MegaBrainedConverter.exe directly into a MekHQ folder should auto-detect that folder first
        Path droppedDir = tempDir.resolve("MekHQ-Dropped");
        Files.createDirectories(droppedDir.resolve("data"));
        Files.writeString(droppedDir.resolve("MekHQ.jar"), "jar");
        Files.writeString(droppedDir.resolve("MegaMek.jar"), "jar");
        Files.writeString(droppedDir.resolve("MegaMekLab.jar"), "jar");

        Path detectedFromExeDir = ConverterFormValidator.detectDefaultMekHqDir(
              null, validDir.toString(), validDir.toString(), tempDir, droppedDir);
        assertEquals(droppedDir.toAbsolutePath().normalize(), detectedFromExeDir);
    }

    @Test
    void preferences_roundTripsFormState() throws Exception {
        Preferences root = Preferences.userNodeForPackage(CliAndGuiDispatchTest.class)
              .node("test-" + UUID.randomUUID());
        try {
            ConverterPreferences store = new ConverterPreferences(root);
            ConverterFormValidator.FormState state = new ConverterFormValidator.FormState(
                  "C:/exports/hbs-export.json",
                  "C:/MekHQ",
                  "C:/out",
                  "C:/userdata",
                  "C:/maps",
                  true,
                  false,
                  true);
            store.save(state);

            ConverterFormValidator.FormState loaded = store.load();
            assertEquals(state, loaded);
        } finally {
            root.removeNode();
        }
    }

    @Test
    void tooltips_coverEveryControlAndDocumentOverrideFiles() {
        String[] allTooltips = {
            ConverterTooltips.INPUT_EXPORT,
            ConverterTooltips.MEKHQ_INSTALL,
            ConverterTooltips.MEKHQ_STATUS,
            ConverterTooltips.OUTPUT_DIR,
            ConverterTooltips.MEGAMEK_USER_DATA,
            ConverterTooltips.CUSTOM_MAPPING_TABLES,
            ConverterTooltips.FILL_SUPPORT_STAFF,
            ConverterTooltips.VERIFY_RELOAD,
            ConverterTooltips.INCLUDE_DECEASED,
            ConverterTooltips.CONVERT_BUTTON,
            ConverterTooltips.OPEN_OUTPUT_BUTTON,
            ConverterTooltips.OPEN_REPORT_BUTTON,
            ConverterTooltips.BANNER_STATUS,
            ConverterTooltips.TAB_REPORT,
            ConverterTooltips.TAB_LOG
        };
        for (String tip : allTooltips) {
            assertNotNull(tip);
            assertTrue(tip.startsWith("<html>") && tip.endsWith("</html>"), "Tooltip must be wrapped HTML: " + tip);
            assertTrue(tip.contains("width:"), "Tooltip must specify wrap width: " + tip);
        }

        // MegaMek User Data tooltip must explain destination paths and blank fallback
        assertTrue(ConverterTooltips.MEGAMEK_USER_DATA.contains("User Files Directory"));
        assertTrue(ConverterTooltips.MEGAMEK_USER_DATA.contains("portraits"));
        assertTrue(ConverterTooltips.MEGAMEK_USER_DATA.contains("mekfiles"));
        assertTrue(ConverterTooltips.MEGAMEK_USER_DATA.contains("When left blank"));

        // Custom Mapping Tables tooltip must enumerate all six overridable JSON tables
        for (String table : new String[] {
            "skills.json", "abilities.json", "factions.json", "units.json", "equipment.json", "systems.json"
        }) {
            assertTrue(ConverterTooltips.CUSTOM_MAPPING_TABLES.contains(table),
                  "Custom Mapping Tables tooltip missing " + table);
        }
        assertTrue(ConverterTooltips.CUSTOM_MAPPING_TABLES.contains("When left blank"));
        assertTrue(ConverterTooltips.TOOLTIP_DISMISS_DELAY_MS >= 15_000);
        assertNotNull(ConverterTooltips.USER_DIR_STATUS);
        assertTrue(ConverterTooltips.USER_DIR_STATUS.contains("clientsettings.xml"));
    }

    @Test
    void detectConfiguredMekHqUserDir_readsClientSettingsAndHandlesEmptyOrMissing(@TempDir Path tempDir)
          throws Exception {
        Path mekhqDir = tempDir.resolve("MekHQ-0.51");
        Path mmconf = mekhqDir.resolve("mmconf");
        Files.createDirectories(mmconf);

        // Missing clientsettings.xml -> null
        assertNull(ConverterFormValidator.detectConfiguredMekHqUserDir(mekhqDir));

        // Empty ClientSettings store (default MekHQ install) -> null
        Path settings = mmconf.resolve("clientsettings.xml");
        Files.writeString(settings, """
              <?xml version="1.0"?>
              <MegaMekSettings>
                  <store name="ClientSettings"/>
              </MegaMekSettings>
              """);
        assertNull(ConverterFormValidator.detectConfiguredMekHqUserDir(mekhqDir));

        // Absolute UserDir configured -> resolved normalized path
        Path sharedUserDir = tempDir.resolve("MegaMekUserData").toAbsolutePath().normalize();
        Files.writeString(settings, """
              <?xml version="1.0"?>
              <MegaMekSettings>
                  <store name="ClientSettings">
                      <preference name="UserDir" value="%s"/>
                  </store>
              </MegaMekSettings>
              """.formatted(sharedUserDir.toString().replace("\\", "/")));
        assertEquals(sharedUserDir, ConverterFormValidator.detectConfiguredMekHqUserDir(mekhqDir));

        // Relative UserDir configured -> resolved relative to mekhqDir
        Files.writeString(settings, """
              <?xml version="1.0"?>
              <MegaMekSettings>
                  <store name="ClientSettings">
                      <preference name="UserDir" value="../RelativeUserData"/>
                  </store>
              </MegaMekSettings>
              """);
        assertEquals(tempDir.resolve("RelativeUserData").toAbsolutePath().normalize(),
              ConverterFormValidator.detectConfiguredMekHqUserDir(mekhqDir));

        // Malformed XML -> fails gracefully without throwing
        Files.writeString(settings, "<MegaMekSettings><broken");
        assertNull(ConverterFormValidator.detectConfiguredMekHqUserDir(mekhqDir));
    }
}
