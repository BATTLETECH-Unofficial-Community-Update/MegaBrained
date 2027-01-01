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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import io.github.megabrained.converter.campaign.CampaignBuilder;
import io.github.megabrained.converter.campaign.ConversionOptions;
import io.github.megabrained.converter.campaign.ConversionResult;
import io.github.megabrained.converter.campaign.ConverterProcessLauncher;
import io.github.megabrained.converter.model.HbsExport;
import io.github.megabrained.converter.model.HbsExportLoader;
import io.github.megabrained.converter.report.TranslationReport;
import mekhq.MekHQ;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Full integration tests converting {@code schema/sample-hbs-export.json} against the real MekHQ {@code 0.51.01}
 * installation, verifying custom MTF validation, damage transfer, MekHQ support staff and ship crew generation,
 * fallback handling, child-process execution from a different working directory, and headless {@code CampaignFactory}
 * reload verification.
 */
class CampaignConversionIntegrationTest {

    private static Path mekhqDir() {
        String value = System.getProperty("megabrained.mekhqDir");
        assertNotNull(value, "megabrained.mekhqDir must be configured");
        return Path.of(value);
    }

    private static Path sampleExport() {
        String value = System.getProperty("megabrained.sampleExport");
        assertNotNull(value, "megabrained.sampleExport must be configured");
        return Path.of(value);
    }

    @Test
    void fullConversion_withMekHqSupportFill_reloadsCleanly(@TempDir Path tempDir) throws Exception {
        Path outDir = tempDir.resolve("out-full");
        ConversionOptions options = new ConversionOptions(
              sampleExport(), mekhqDir(), outDir, null, null, false, true, true);

        ConversionResult result = new CampaignBuilder().convert(options);

        assertTrue(result.verifiedOk(), () -> "Expected RESULT=OK but got: " + result.report().getVerification());
        assertTrue(Files.isRegularFile(result.campaignFile()));
        assertTrue(Files.isRegularFile(result.reportMarkdownFile()));
        assertTrue(Files.isRegularFile(result.reportJsonFile()));

        TranslationReport report = result.report();
        assertNotNull(report.getVerification());
        assertEquals("RESULT=OK", report.getVerification().statusText());
        // 4 Meks + 1 Bulldog Tank + 1 Leopard (2537) DropShip = 6 units
        assertEquals(6, report.getVerification().reloadedUnits());
        assertEquals("Detroit", report.getSystem().mekhqSystemId());
        assertFalse(report.getSystem().fallback());

        // Custom MTF generated for modified Centurion CN9-A
        Path mekfilesDir = outDir.resolve("userdata/data/mekfiles");
        assertTrue(Files.isDirectory(mekfilesDir));
        List<Path> mtfs;
        try (Stream<Path> s = Files.list(mekfilesDir)) {
            mtfs = s.filter(p -> p.getFileName().toString().endsWith(".mtf")).toList();
        }
        assertEquals(1, mtfs.size(), "Expected exactly 1 custom MTF for modified Centurion CN9-A");
        assertTrue(report.getUnits().stream().anyMatch(u -> "custom_mtf".equals(u.resolutionMode())));

        // Shadow Hawk SHD-2H damage transfer recorded
        assertTrue(report.getUnits().stream().anyMatch(
              u -> u.displayLabel().contains("Shadow Hawk") && u.damageNotes().contains("LA destroyed")));

        // Unpaired pilot Medusa reported
        assertEquals(List.of("Medusa"), report.getUnpairedPilots());

        // Unmapped homebrew faction reported
        assertTrue(report.getFactions().stream().anyMatch(
              f -> "CustomHomebrewSyndicate".equals(f.hbsFactionId()) && "unmapped".equals(f.status())));

        // MekHQ built-in support staff & DropShip/vehicle crew fill-in ran and populated missing roles
        TranslationReport.GeneratedSupportSummary support = report.getGeneratedSupport();
        assertNotNull(support);
        assertTrue(support.enabled());
        assertTrue(support.unitCrewGenerated() > 0, "Expected Leopard DropShip and Bulldog vehicle crew");
        assertTrue(support.mekTechsGenerated() > 0, "Expected shortfall MekTechs beyond 1 exported tech");
        assertTrue(support.mechanicsGenerated() > 0, "Expected Mechanic for Bulldog Medium Tank");
        assertTrue((support.administratorsGenerated() >= 1) && (support.administratorsGenerated() <= 15),
              () -> "Expected reasonable administrator count (1..15), got " + support.administratorsGenerated());
        assertTrue(support.astechPoolAdded() > 0, "Expected astech pool additions");
        assertTrue(support.medicPoolAdded() > 0, "Expected medic pool additions");
        // All 5 land combat units (4 Meks + 1 Bulldog Tank) get dedicated maintenance techs;
        // Leopard DropShip is self-maintained by its MultiCrewAssembler VESSEL_CREW engineer (unit.getTech() != null).
        assertEquals(5, support.unitsAssignedTech(),
              () -> "Expected all 5 land combat units (4 Meks + 1 Tank) assigned maintenance techs, got "
                    + support.unitsAssignedTech() + " (units=" + report.getUnits() + ")");
        // Total reloaded personnel = 5 HBS pilots + 2 HBS techs + generated fill-in crew/staff
        assertEquals(7 + support.persons().size(), report.getVerification().reloadedPersonnel());
    }

    @Test
    void conversionWithoutSupportFill_keepsOnlyHbsPersonnelAndReloads(@TempDir Path tempDir) throws Exception {
        Path outDir = tempDir.resolve("out-no-fill");
        ConversionOptions options = new ConversionOptions(
              sampleExport(), mekhqDir(), outDir, null, null, false, true, false);

        ConversionResult result = new CampaignBuilder().convert(options);

        assertTrue(result.verifiedOk(), () -> "Verification failed: " + result.report().getVerification());
        assertEquals("RESULT=OK", result.report().getVerification().statusText());
        assertEquals(6, result.report().getVerification().reloadedUnits());
        // Exactly 5 HBS pilots + 1 HBS MekTech + 1 HBS MedTech = 7 personnel
        assertEquals(7, result.report().getVerification().reloadedPersonnel());
        assertNotNull(result.report().getGeneratedSupport());
        assertFalse(result.report().getGeneratedSupport().enabled());
    }

    @Test
    void repeatedConversion_keepsEarlierSaveAndMekHqSettings(@TempDir Path tempDir) throws Exception {
        Path playedSave = tempDir.resolve("markham-s-marauders.cpnx.gz");
        Files.writeString(playedSave, "played for months");
        boolean writeCustomsBefore = MekHQ.getMHQOptions().getWriteCustomsToXML();
        try {
            MekHQ.getMHQOptions().setWriteCustomsToXML(true);

            ConversionResult result = new CampaignBuilder().convert(new ConversionOptions(
                  sampleExport(), mekhqDir(), tempDir, null, null, false, false, false));

            assertEquals("played for months", Files.readString(playedSave));
            assertEquals(tempDir.resolve("markham-s-marauders-2.cpnx.gz"), result.campaignFile());
            assertEquals("RESULT=UNVERIFIED", result.report().getVerification().statusText());
            assertTrue(MekHQ.getMHQOptions().getWriteCustomsToXML());
        } finally {
            MekHQ.getMHQOptions().setWriteCustomsToXML(writeCustomsBefore);
        }
    }

    @Test
    void hbsKills_countOneByOneInMekHq(@TempDir Path tempDir) throws Exception {
        HbsExport export = new HbsExportLoader().load(sampleExport()).export();
        int hbsKills = export.personnel().stream().mapToInt(p -> p.meksKilled() + p.othersKilled()).sum();
        assertTrue(hbsKills > export.personnel().size(), "The sample needs pilots with several kills");

        ConversionResult result = new CampaignBuilder().convert(new ConversionOptions(
              sampleExport(), mekhqDir(), tempDir, null, null, false, false, false));

        int mekhqKills;
        try (GZIPInputStream save = new GZIPInputStream(Files.newInputStream(result.campaignFile()))) {
            String xml = new String(save.readAllBytes(), StandardCharsets.UTF_8);
            mekhqKills = xml.split("<kill>", -1).length - 1;
        }
        assertEquals(hbsKills, mekhqKills);
    }

    @Test
    void unmappedModdedEquipmentInRefit_fallsBackCleanlyToStockAndReports(@TempDir Path tempDir) throws Exception {
        String rawJson = Files.readString(sampleExport(), StandardCharsets.UTF_8);
        String moddedJson = rawJson.replace(
              "\"Weapon_Autocannon_AC10_0-STOCK\"",
              "\"Weapon_Modded_SuperHyperLaser_999\"");
        moddedJson = moddedJson.replace("\"weaponSubType\": \"AC10\"", "\"weaponSubType\": \"SuperHyperLaser\"");
        Path moddedExport = tempDir.resolve("modded-export.json");
        Files.writeString(moddedExport, moddedJson, StandardCharsets.UTF_8);

        Path outDir = tempDir.resolve("out-fallback");
        ConversionOptions options = new ConversionOptions(
              moddedExport, mekhqDir(), outDir, null, null, false, true, false);

        ConversionResult result = new CampaignBuilder().convert(options);

        assertTrue(result.verifiedOk(), () -> "Fallback conversion should still verify cleanly: "
              + result.report().getVerification());
        assertTrue(result.report().getUnits().stream().anyMatch(u -> "fallback_stock".equals(u.resolutionMode())),
              "Expected modified Centurion with unmapped modded weapon to fall back to stock");
        assertTrue(result.report().getConverterWarnings().stream().anyMatch(
              w -> w.contains("Weapon_Modded_SuperHyperLaser_999")));
    }

    @Test
    void childProcessLauncher_runsFromExternalWorkingDirAndReturnsOk(@TempDir Path tempDir) throws Exception {
        Path outDir = tempDir.resolve("out-child");
        ConversionOptions options = new ConversionOptions(
              sampleExport(), mekhqDir(), outDir, null, null, false, true, true);

        ProcessBuilder pb = ConverterProcessLauncher.buildChildProcess(options);
        Process process = pb.start();
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
              new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append('\n');
            }
        }
        int exitCode = process.waitFor();
        assertEquals(0, exitCode, () -> "Child CLI process failed:\n" + output);
        assertTrue(output.toString().contains("RESULT=OK"), () -> "Missing RESULT=OK:\n" + output);
        assertFalse(output.toString().contains("RollingFileAppender"),
              () -> "Unexpected Log4j2 RollingFileAppender warning:\n" + output);
        assertFalse(output.toString().contains("bufferedIO"),
              () -> "Unexpected Log4j2 bufferedIO warning:\n" + output);
        assertFalse(output.toString().contains("XmlConfiguration"),
              () -> "Unexpected Log4j2 status chatter:\n" + output);
        assertTrue(Files.isRegularFile(outDir.resolve("markham-s-marauders.cpnx.gz")));
        assertTrue(Files.isRegularFile(outDir.resolve("translation-report.md")));
    }

    @Test
    void argoShipConversion_generatesBlkAndReloadsCleanlyInMekHq(@TempDir Path tempDir) throws Exception {
        String rawJson = Files.readString(sampleExport(), StandardCharsets.UTF_8);
        String argoJson = rawJson
              .replace("\"curDropship\": \"Leopard\"", "\"curDropship\": \"Argo\"")
              .replace("\"curDropshipDefId\": \"leopard\"", "\"curDropshipDefId\": \"argo\"")
              .replace("\"curDropshipName\": \"Leopard\"", "\"curDropshipName\": \"Argo\"");
        Path argoExport = tempDir.resolve("argo-export.json");
        Files.writeString(argoExport, argoJson, StandardCharsets.UTF_8);

        Path outDir = tempDir.resolve("out-argo");
        ConversionOptions options = new ConversionOptions(
              argoExport, mekhqDir(), outDir, null, null, false, true, true);

        ConversionResult result = new CampaignBuilder().convert(options);

        assertTrue(result.verifiedOk(), () -> "Argo reload verification failed: " + result.report().getVerification());
        TranslationReport report = result.report();
        assertNotNull(report.getShip());
        assertEquals("custom_argo_blk", report.getShip().status());
        assertNotNull(report.getShip().customBlkFile());
        assertTrue(Files.isRegularFile(outDir.resolve("userdata/data/mekfiles").resolve(
              report.getShip().customBlkFile())));
        assertEquals(6, report.getVerification().reloadedUnits());
        assertEquals(5, report.getPersonalities().size());
        // With blob vessel crew enabled, Argo should not spam dozens of individual vessel crewmen
        assertNotNull(report.getGeneratedSupport());
        assertTrue(report.getGeneratedSupport().unitCrewGenerated() <= 15,
              () -> "Expected compact vessel crew count with blob crew enabled, got "
                    + report.getGeneratedSupport().unitCrewGenerated());
    }
}
