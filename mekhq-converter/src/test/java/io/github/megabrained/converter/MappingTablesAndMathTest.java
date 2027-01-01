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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

import io.github.megabrained.converter.campaign.MekHqBootstrap;
import io.github.megabrained.converter.mapping.AbilityMapTable;
import io.github.megabrained.converter.mapping.AbilityMapper;
import io.github.megabrained.converter.mapping.FactionMapper;
import io.github.megabrained.converter.mapping.MappingTables;
import io.github.megabrained.converter.mapping.PersonalityMapper;
import io.github.megabrained.converter.mapping.SkillMapper;
import io.github.megabrained.converter.model.PilotInfo;
import io.github.megabrained.converter.model.ReputationEntry;
import io.github.megabrained.converter.model.ShipInfo;
import io.github.megabrained.converter.model.UnitInfo;
import io.github.megabrained.converter.report.TranslationReport;
import io.github.megabrained.converter.unit.ArgoArtStager;
import io.github.megabrained.converter.unit.ArgoDropshipBuilder;
import io.github.megabrained.converter.unit.CustomMtfBuilder;
import io.github.megabrained.converter.unit.DamageApplier;
import io.github.megabrained.converter.unit.UnitResolver;
import megamek.client.ui.tileset.MekTileset;
import megamek.client.ui.util.FluffImageHelper;
import megamek.common.bays.BattleArmorBay;
import megamek.common.bays.Bay;
import megamek.common.bays.HeavyVehicleBay;
import megamek.common.bays.MekBay;
import megamek.common.equipment.EquipmentType;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.options.IOption;
import megamek.common.options.PilotOptions;
import megamek.common.preference.ClientPreferences;
import mekhq.campaign.Campaign;
import mekhq.campaign.CampaignFactory;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.SpecialAbility;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.randomEvents.personalities.Aggression;
import mekhq.campaign.randomEvents.personalities.PersonalityController;
import mekhq.campaign.randomEvents.personalities.PersonalityQuirk;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.factionStanding.FactionStandings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Validates every bundled mapping table ({@code skills.json}, {@code abilities.json}, {@code factions.json},
 * {@code units.json}, {@code equipment.json}, {@code systems.json}) against live MekHQ {@code 0.51.01} registries and
 * verifies skill, armor, and damage conversion formulas.
 */
class MappingTablesAndMathTest {
    private static MappingTables tables;

    @BeforeAll
    static void bootstrapMekHq() throws Exception {
        String mekhqDir = System.getProperty("megabrained.mekhqDir");
        assertNotNull(mekhqDir, "megabrained.mekhqDir system property must be set by Gradle test task");
        MekHqBootstrap.ensureInitialized(Path.of(mekhqDir));
        tables = MappingTables.load(null);
    }

    @Test
    void skillMappingMath_matchesTabletopBaseTargetFormula() {
        SkillMapper mapper = new SkillMapper(tables.skills());

        // HBS 1/1 -> tabletop 6/7 -> MekHQ level 2/1 (baseTarget = 8)
        assertEquals(6, mapper.lookupGunnery(1).tabletopTarget());
        assertEquals(2, mapper.lookupGunnery(1).mekhqLevel());
        assertEquals(7, mapper.lookupPiloting(1).tabletopTarget());
        assertEquals(1, mapper.lookupPiloting(1).mekhqLevel());

        // HBS 4/4 (Regular) -> tabletop 4/5 -> MekHQ level 4/3
        assertEquals(4, mapper.lookupGunnery(4).tabletopTarget());
        assertEquals(4, mapper.lookupGunnery(4).mekhqLevel());
        assertEquals(5, mapper.lookupPiloting(4).tabletopTarget());
        assertEquals(3, mapper.lookupPiloting(4).mekhqLevel());

        // HBS 10/10 -> tabletop 1/2 -> MekHQ level 7/6
        assertEquals(1, mapper.lookupGunnery(10).tabletopTarget());
        assertEquals(7, mapper.lookupGunnery(10).mekhqLevel());
        assertEquals(2, mapper.lookupPiloting(10).tabletopTarget());
        assertEquals(6, mapper.lookupPiloting(10).mekhqLevel());

        // Every referenced skill name and baseTarget matches MekHQ SkillType
        for (Map.Entry<String, Integer> entry : tables.skills().baseTargets().entrySet()) {
            SkillType st = SkillType.getType(entry.getKey());
            assertNotNull(st, "SkillType not found in MekHQ: " + entry.getKey());
            assertEquals(entry.getValue(), st.getTarget(), "BaseTarget mismatch for " + entry.getKey());
        }
    }

    @Test
    void allMappedAbilities_existInDefaultSpaAndPersonnelOptions() {
        PersonnelOptions sampleOpts = new PersonnelOptions();
        List<String> missing = new ArrayList<>();

        for (Map.Entry<String, AbilityMapTable.AbilityRule> entry : tables.abilities().abilities().entrySet()) {
            AbilityMapTable.AbilityRule rule = entry.getValue();
            if (!"map".equalsIgnoreCase(rule.policy())) {
                continue;
            }
            String spaKey = rule.spaKey();
            assertNotNull(spaKey, "Mapped ability missing spaKey: " + entry.getKey());
            if (SpecialAbility.getAbility(spaKey) == null) {
                missing.add("SpecialAbility missing: " + spaKey + " (for " + entry.getKey() + ")");
            }
            String group = (rule.optionGroup() == null || rule.optionGroup().isBlank())
                  ? PilotOptions.LVL3_ADVANTAGES : rule.optionGroup();
            boolean foundOption = false;
            for (Enumeration<IOption> e = sampleOpts.getOptions(group); e.hasMoreElements(); ) {
                if (e.nextElement().getName().equals(spaKey)) {
                    foundOption = true;
                    break;
                }
            }
            if (!foundOption) {
                missing.add("PersonnelOptions missing: " + spaKey + " in group " + group);
            }
        }
        assertTrue(missing.isEmpty(), "Invalid SPA mappings: " + String.join(", ", missing));
    }

    @Test
    void allMappedFactions_existInMekHqFactions() {
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, String> entry : tables.factions().factions().entrySet()) {
            if (!Factions.getInstance().getFactionList().contains(entry.getValue())) {
                missing.add(entry.getKey() + " -> " + entry.getValue());
            }
        }
        assertTrue(missing.isEmpty(), "Unknown MekHQ faction codes in factions.json: " + missing);
    }

    @Test
    void allMappedUnitsAndDropShips_existInMekSummaryCache() {
        MekSummaryCache cache = MekSummaryCache.getInstance();
        List<String> missing = new ArrayList<>();

        checkUnitMap(cache, "byDefId", tables.units().byDefId(), missing);
        checkUnitMap(cache, "byChassisId", tables.units().byChassisId(), missing);
        checkUnitMap(cache, "byUiName", tables.units().byUiName(), missing);
        checkUnitMap(cache, "dropships", tables.units().dropships(), missing);

        assertTrue(missing.isEmpty(), "Unresolved units in maps/units.json: " + missing);
    }

    @Test
    void allMappedEquipment_existInEquipmentType() {
        List<String> missing = new ArrayList<>();

        checkEquipmentMap("byComponentDefId", tables.equipment().byComponentDefId(), missing);
        checkEquipmentMap("byWeaponPrefix", tables.equipment().byWeaponPrefix(), missing);
        checkEquipmentMap("byWeaponSubType", tables.equipment().byWeaponSubType(), missing);
        checkEquipmentMap("byAmmoCategory", tables.equipment().byAmmoCategory(), missing);

        assertTrue(missing.isEmpty(), "Unresolved equipment in maps/equipment.json: " + missing);
    }

    @Test
    void armorAndDamageScaling_handlesFiveTimesHbsScale() {
        assertEquals(47, CustomMtfBuilder.convertHbsArmorToTabletop(235));
        assertEquals(9, CustomMtfBuilder.convertHbsArmorToTabletop(45));
        assertEquals(32, CustomMtfBuilder.convertHbsArmorToTabletop(160));
        assertEquals(0, CustomMtfBuilder.convertHbsArmorToTabletop(0));

        assertEquals(12, DamageApplier.scaleProportional(23, 60, 115, false));
        assertEquals(0, DamageApplier.scaleProportional(23, 0, 115, false));
        assertEquals(1, DamageApplier.scaleProportional(10, 1, 100, true));
    }

    @Test
    void customMapsDir_partiallyOverridesBundledTables(@TempDir Path tempDir) throws Exception {
        String customSystems = """
              {
                "systems": { "starsystemdef_CustomWorld": "Detroit" },
                "fallbackSystemId": "Detroit"
              }
              """;
        Files.writeString(tempDir.resolve("systems.json"), customSystems);

        MappingTables overridden = MappingTables.load(tempDir);
        assertEquals("Detroit", overridden.systems().fallbackSystemId());
        assertEquals("Detroit", overridden.systems().systems().get("starsystemdef_CustomWorld"));
        // Unoverridden tables fall back cleanly to bundled defaults
        assertEquals("FS", overridden.factions().factions().get("Davion"));
    }

    @Test
    void partialSkillsOverride_keepsBundledValuesForTheRest(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("skills.json"),
              "{ \"gunnery\": { \"1\": { \"mekhqLevel\": 5 } } }");

        SkillMapper mapper = new SkillMapper(MappingTables.load(tempDir).skills());

        assertEquals(5, mapper.lookupGunnery(1).mekhqLevel());
        assertEquals(6, mapper.lookupGunnery(1).tabletopTarget());
        assertEquals(3, mapper.lookupGunnery(2).mekhqLevel());
        assertEquals(5, mapper.lookupGuts(5).body());
    }

    @Test
    void unitResolver_resolvesClanOmniMeksBattleArmorAndBtaVehicles() {
        UnitResolver resolver = new UnitResolver(tables.units());

        UnitInfo direWolf = stubUnit(UnitInfo.KIND_MEK, "mechdef_direwolf_DW-Prime",
              "chassisdef_direwolf_DW-Prime", "Dire Wolf DW-Prime", "Dire Wolf", 100);
        MekSummary dw = resolver.resolveSummary(direWolf);
        assertNotNull(dw, "Expected Dire Wolf DW-Prime to resolve via Clan reporting name");
        assertTrue(dw.getName().contains("Dire Wolf") && dw.getName().contains("Prime"),
              () -> "Unexpected match: " + dw.getName());

        UnitInfo adder = stubUnit(UnitInfo.KIND_MEK, "mechdef_adder_ADR-Prime",
              "chassisdef_adder_ADR-Prime", "Adder ADR-Prime", "Adder", 35);
        MekSummary adr = resolver.resolveSummary(adder);
        assertNotNull(adr, "Expected Adder ADR-Prime to resolve via Clan reporting name");
        assertTrue(adr.getName().contains("Adder") && adr.getName().contains("Prime"),
              () -> "Unexpected match: " + adr.getName());

        UnitInfo madCatMk2 = stubUnit(UnitInfo.KIND_MEK, "mechdef_madcatmkii_MCII-1",
              "chassisdef_madcatmkii_MCII-1", "Mad Cat Mk II 1", "Mad Cat Mk II", 90);
        MekSummary mcii = resolver.resolveSummary(madCatMk2);
        assertNotNull(mcii, "Expected Mad Cat Mk II 1 to resolve to stock Mad Cat Mk II");
        assertEquals("Mad Cat Mk II", mcii.getName());

        UnitInfo marauderIic = stubUnit(UnitInfo.KIND_MEK, "mechdef_marauderiic_MAD-IIC-2",
              "chassisdef_marauderiic_MAD-IIC-2", "Marauder IIC MAD-IIC-2", "Marauder IIC", 85);
        MekSummary miic = resolver.resolveSummary(marauderIic);
        assertNotNull(miic, "Expected Marauder IIC MAD-IIC-2 to resolve to Marauder IIC 2");
        assertEquals("Marauder IIC 2", miic.getName());

        UnitInfo elemental = stubUnit(UnitInfo.KIND_MEK, "mechdef_ba_elemental",
              "chassisdef_ba_elemental", "Elemental", "Elemental", 5);
        MekSummary ba = resolver.resolveSummary(elemental);
        assertNotNull(ba, "Expected BTA Elemental Battle Armor to resolve");
        assertTrue(ba.getName().contains("Elemental"), () -> "Unexpected match: " + ba.getName());

        UnitInfo scorpion = stubUnit(UnitInfo.KIND_VEHICLE, "vehicledef_SCORPION_MKII",
              "vehiclechassisdef_SCORPION_MKII", "Scorpion Mk.II", "Scorpion Mk.II", 25);
        MekSummary scorp = resolver.resolveSummary(scorpion);
        assertNotNull(scorp, "Expected BTA Scorpion Mk.II vehicle to resolve");
        assertTrue(scorp.getName().contains("Scorpion"), () -> "Unexpected match: " + scorp.getName());
    }

    @Test
    void factionMapper_ignoresInternalPlaceholdersAndSummarizesZeroRepUnmappedFactions() {
        FactionMapper mapper = new FactionMapper(tables.factions());
        FactionStandings standings = new FactionStandings();
        TranslationReport report = new TranslationReport();

        mapper.applyStandings(
              standings,
              "MERC",
              List.of(
                    new ReputationEntry("Davion", 25, "Liked"),
                    new ReputationEntry("Owner", 3, "Indifferent"),
                    new ReputationEntry("SelfEmployed_Yang", 100, "Honored"),
                    new ReputationEntry("UnmappedZeroModFaction", 0, "Indifferent"),
                    new ReputationEntry("UnmappedNonZeroModFaction", -15, "Indifferent")),
              3061,
              report);

        assertEquals(1, report.getSkippedNeutralUnmappedFactions());
        // Only Davion (mapped) and UnmappedNonZeroModFaction (unmapped) should appear in the table
        assertEquals(2, report.getFactions().size());
        assertEquals(1, report.getConverterWarnings().size());
        assertTrue(report.getConverterWarnings().getFirst().contains("UnmappedNonZeroModFaction"));
    }

    @Test
    void skippedStatScalingPassiveTraits_areReportedOnceAcrossAllPilots() {
        Campaign campaign = CampaignFactory.createCampaign();
        AbilityMapper mapper = new AbilityMapper(tables.abilities());
        TranslationReport report = new TranslationReport();

        PilotInfo p1 = stubPilot("p1", "Alpha", List.of(),
              List.of("TraitDefWeaponHit1", "TraitDefTac1", "TraitDefRefireReduceOne",
                    "AbilityDef_EmergencyVent", "AbilityDefG5"));
        PilotInfo p2 = stubPilot("p2", "Bravo", List.of(),
              List.of("TraitDefWeaponHit1", "TraitDefTac1", "TraitDefRefireReduceOne",
                    "AbilityDef_EmergencyVent"));

        Person person1 = new Person("Alpha", "One", campaign, "MERC");
        Person person2 = new Person("Bravo", "Two", campaign, "MERC");

        assertEquals(1, mapper.applyAbilities(person1, p1, report));
        assertEquals(0, mapper.applyAbilities(person2, p2, report));

        // Only the 1 mapped SPA appears in the per-pilot table; all 4 passive traits are deduplicated once
        assertEquals(1, report.getAbilities().size());
        assertEquals("multi_tasker", report.getAbilities().getFirst().spaKey());
        assertEquals(4, report.getSkippedPassiveTraits().size());
        for (TranslationReport.SkippedPassiveTrait skipped : report.getSkippedPassiveTraits()) {
            assertEquals(2, skipped.pilotCount(), "Expected pilotCount=2 for " + skipped.hbsId());
        }
        String markdown = report.renderMarkdown();
        assertTrue(markdown.contains("Skipped Stat-Scaling & Universal Passive Traits (4 unique)"));
    }

    @Test
    void personalityMapper_translatesHbsTagsAndFillsToMekHqBaseline() {
        Campaign campaign = CampaignFactory.createCampaign();
        TranslationReport report = new TranslationReport();

        PilotInfo tagged = stubPilot("guid-tagged", "Grampa",
              List.of("pilot_reckless", "pilot_klutz", "pilot_noble"), List.of());
        Person personTagged = new Person("Grampa", "Tex", campaign, "MERC");
        PersonalityMapper.applyPersonality(personTagged, tagged, report);

        assertEquals(Aggression.RECKLESS, personTagged.getAggression());
        assertEquals(PersonalityQuirk.CLUMSY, personTagged.getPersonalityQuirk());
        assertTrue(personTagged.getConnections() >= 2);
        assertTrue(personTagged.getWealth() >= 2);
        assertTrue(!PersonalityController.getPersonalityLabels(personTagged).isBlank());
        assertTrue((personTagged.getPersonalityDescription() != null)
              && !personTagged.getPersonalityDescription().isBlank());

        PilotInfo untagged = stubPilot("guid-untagged", "Rookie", List.of("pilot_innersphere"), List.of());
        Person personUntagged = new Person("Rookie", "Pilot", campaign, "MERC");
        PersonalityMapper.applyPersonality(personUntagged, untagged, report);

        assertTrue(!PersonalityController.getPersonalityLabels(personUntagged).isBlank());
        assertEquals(2, report.getPersonalities().size());
        assertEquals(2, report.getPersonalities().get(1).generatedFillIn().size());
    }

    @Test
    void argoDropshipBuilder_generatesConstructionLegalBlk(@TempDir Path tempDir) {
        ShipInfo argo = new ShipInfo(
              "Argo",
              "argo",
              "Argo",
              List.of("argoUpgrade_drive1", "argoUpgrade_mechBay3", "argoUpgrade_pod2",
                    "argoUpgrade_medBay2", "argoUpgrade_structure1"),
              0,
              0,
              null,
              null);

        Path outputUserData = tempDir.resolve("out/userdata");
        Path externalUserData = tempDir.resolve("ext-userdata");
        ArgoDropshipBuilder.BuildResult result = ArgoDropshipBuilder.buildAndValidate(
              argo, 16, 2, 1, 21, outputUserData, externalUserData);

        assertTrue(result.success(), () -> "Argo BLK generation failed: " + result.errorMessage());
        assertNotNull(result.dropship());
        assertNotNull(result.blkFile());
        assertTrue(Files.isRegularFile(result.blkFile()));
        assertTrue(Files.isRegularFile(externalUserData.resolve("data/mekfiles").resolve(result.fileName())));
        assertEquals(57_000.0, result.dropship().getWeight(), 0.01);
        assertEquals(3, result.dropship().getOriginalWalkMP());
        double mekCapacity = result.dropship().getTransportBays().stream()
              .filter(b -> b instanceof MekBay).mapToDouble(Bay::getCapacity).sum();
        double vehCapacity = result.dropship().getTransportBays().stream()
              .filter(b -> b instanceof HeavyVehicleBay).mapToDouble(Bay::getCapacity).sum();
        double baCapacity = result.dropship().getTransportBays().stream()
              .filter(b -> b instanceof BattleArmorBay).mapToDouble(Bay::getCapacity).sum();
        assertTrue(mekCapacity >= 18.0, "Expected >= 18 Mek bays, got " + mekCapacity);
        assertTrue(vehCapacity >= 4.0, "Expected >= 4 heavy vehicle bays, got " + vehCapacity);
        assertTrue(baCapacity >= 4.0, "Expected >= 4 Battle Armor bays, got " + baCapacity);
    }

    @Test
    void argoArtStager_builds84x72SpriteMergesMeksetAndResolvesInMegaMek(@TempDir Path tempDir) throws Exception {
        Path exportDir = tempDir.resolve("export");
        Path shipDir = exportDir.resolve("ship");
        Files.createDirectories(shipDir);

        // Synthetic wide horizontal transparent ship silhouette matching retail uixTxrIndc_argoThumbnail aspect
        BufferedImage rawSprite = new BufferedImage(262, 179, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = rawSprite.createGraphics();
        g.setColor(new Color(140, 150, 160, 255));
        g.fillRect(20, 60, 220, 60);
        g.setColor(new Color(20, 20, 20, 255));
        g.drawRect(20, 60, 220, 60);
        g.dispose();
        ImageIO.write(rawSprite, "png", shipDir.resolve("argo-sprite.png").toFile());

        BufferedImage rawFluff = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        Graphics2D fg = rawFluff.createGraphics();
        fg.setColor(new Color(180, 180, 190, 255));
        fg.fillOval(32, 32, 192, 192);
        fg.dispose();
        ImageIO.write(rawFluff, "png", shipDir.resolve("argo-fluff.png").toFile());

        ShipInfo argo = new ShipInfo(
              "Argo", "argo", "Argo", List.of("argoUpgrade_mechBay2"), 0, 0,
              "ship/argo-sprite.png", "ship/argo-fluff.png");

        Path outUserData = tempDir.resolve("out/userdata");
        Path extUserData = tempDir.resolve("ext-userdata");
        Path extMekset = extUserData.resolve("data/images/units/localclient_mekset.txt");
        Files.createDirectories(extMekset.getParent());
        Files.writeString(extMekset,
              "### Add new entries between this and end ###\nexact \"Atlas AS7-D\" \"meks/custom.png\"\n### End ###\n",
              StandardCharsets.UTF_8);

        ArgoDropshipBuilder.BuildResult argoBuild = ArgoDropshipBuilder.buildAndValidate(
              argo, 8, 0, 0, 10, outUserData, extUserData);
        assertTrue(argoBuild.success(), () -> "Argo BLK failed: " + argoBuild.errorMessage());

        ArgoArtStager.ArtStageResult art = ArgoArtStager.stageArgoArt(argo, exportDir, outUserData, extUserData);
        assertTrue(art.spriteStaged());
        assertTrue(art.fluffStaged());

        // Second run must be idempotent without duplicating the Argo line in localclient_mekset.txt
        ArgoArtStager.stageArgoArt(argo, exportDir, outUserData, extUserData);
        String mergedMekset = Files.readString(extMekset, StandardCharsets.UTF_8);
        assertTrue(mergedMekset.contains("exact \"Atlas AS7-D\" \"meks/custom.png\""));
        assertEquals(1, mergedMekset.split("dropships/argo\\.png", -1).length - 1);

        Path stagedSprite = outUserData.resolve("data/images/units/dropships/argo.png");
        BufferedImage loadedSprite = ImageIO.read(stagedSprite.toFile());
        assertEquals(ArgoArtStager.SPRITE_WIDTH, loadedSprite.getWidth());
        assertEquals(ArgoArtStager.SPRITE_HEIGHT, loadedSprite.getHeight());
        assertEquals(0, (loadedSprite.getRGB(0, 0) >>> 24) & 0xFF, "Corner pixels must remain transparent");

        // Verify live MegaMek MekTileset parses our localclient_mekset.txt and loads the 84x72 Argo sprite
        MekTileset tileset = new MekTileset(outUserData.resolve("data/images/units").toFile());
        tileset.loadFromFile("localclient_mekset.txt");
        MekTileset.MekEntry entry = tileset.entryFor(argoBuild.dropship(), -1);
        assertNotNull(entry);
        assertEquals("dropships/argo.png", entry.getImageFile());
        Image loadedImg = tileset.imageFor(argoBuild.dropship());
        assertNotNull(loadedImg, "MekTileset failed to load staged Argo sprite");

        // Verify live MegaMek FluffImageHelper resolves our staged Argo.png via userDir
        String prevUserDir = System.getProperty(ClientPreferences.USER_DIR_PROPERTY);
        System.setProperty(ClientPreferences.USER_DIR_PROPERTY, outUserData.toAbsolutePath().normalize().toString());
        try {
            String fluffPath = FluffImageHelper.getFluffImagePath(argoBuild.dropship());
            assertNotNull(fluffPath, "FluffImageHelper did not find staged Argo.png");
            assertTrue(fluffPath.endsWith("Argo.png"), () -> "Unexpected fluff path: " + fluffPath);
        } finally {
            MekHqBootstrap.restoreUserDir(prevUserDir);
        }
    }

    private static PilotInfo stubPilot(String guid, String callsign, List<String> tags, List<String> abilities) {
        return new PilotInfo(
              guid, "pilot_" + callsign, false, false, callsign, "Tester", callsign, "Male", "Davion",
              30, "", 0,
              4, 0, 4,
              4, 0, 4,
              4, 0, 4,
              4, 0, 4,
              0, 0, 0, 3, 0, false, 0, 0, 0,
              abilities, tags, null);
    }

    private static UnitInfo stubUnit(
          String kind, String defId, String chassisId, String uiName, String name, double tonnage) {
        return new UnitInfo(
              "guid-" + defId, 0, "active", kind, defId, chassisId, uiName, name, null,
              tonnage, 0, null, 0, 0, 0, 0, 0, "stock", List.of(), List.of(), List.of());
    }

    private static void checkUnitMap(
          MekSummaryCache cache, String section, Map<String, String> map, List<String> missing) {
        for (Map.Entry<String, String> entry : map.entrySet()) {
            if (cache.getMek(entry.getValue()) == null) {
                missing.add(section + "[" + entry.getKey() + "] -> '" + entry.getValue() + "'");
            }
        }
    }

    private static void checkEquipmentMap(String section, Map<String, String> map, List<String> missing) {
        for (Map.Entry<String, String> entry : map.entrySet()) {
            if (EquipmentType.get(entry.getValue()) == null) {
                missing.add(section + "[" + entry.getKey() + "] -> '" + entry.getValue() + "'");
            }
        }
    }
}
