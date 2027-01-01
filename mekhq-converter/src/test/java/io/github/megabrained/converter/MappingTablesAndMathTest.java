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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;

import io.github.megabrained.converter.campaign.MekHqBootstrap;
import io.github.megabrained.converter.mapping.AbilityMapTable;
import io.github.megabrained.converter.mapping.FactionMapper;
import io.github.megabrained.converter.mapping.MappingTables;
import io.github.megabrained.converter.mapping.SkillMapper;
import io.github.megabrained.converter.model.ReputationEntry;
import io.github.megabrained.converter.model.UnitInfo;
import io.github.megabrained.converter.report.TranslationReport;
import io.github.megabrained.converter.unit.CustomMtfBuilder;
import io.github.megabrained.converter.unit.DamageApplier;
import io.github.megabrained.converter.unit.UnitResolver;
import megamek.common.equipment.EquipmentType;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.options.IOption;
import megamek.common.options.PilotOptions;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.SpecialAbility;
import mekhq.campaign.personnel.skills.SkillType;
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
