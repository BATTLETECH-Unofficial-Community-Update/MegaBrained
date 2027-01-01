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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import io.github.megabrained.converter.campaign.MekHqBootstrap;
import io.github.megabrained.converter.mapping.MappingTables;
import io.github.megabrained.converter.model.UnitInfo;
import io.github.megabrained.converter.unit.CustomMtfBuilder;
import io.github.megabrained.converter.unit.DamageApplier;
import io.github.megabrained.converter.unit.UnitResolver;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.Mounted;
import megamek.common.loaders.EntityLoadingException;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.units.Mek;
import megamek.common.units.QuadMek;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Rebuilds stock Meks as HBS refits with {@link CustomMtfBuilder} and checks that the Mek's own traits survive, and
 * that {@link DamageApplier} destroys the component HBS named.
 */
class RefitAndDamageTest {
    private static final UnitInfo.InventoryItem AUTOCANNON = item(
          "Weapon_Autocannon_AC10_0-STOCK", "Weapon", "AC/10", "RightTorso", "Destroyed", "AC10", null);
    private static final UnitInfo.InventoryItem AUTOCANNON_AMMO = item(
          "Ammo_AmmunitionBox_Generic_AC10", "AmmunitionBox", "AC/10 Ammo", "RightTorso", "Functional", null, "AC10");
    private static final UnitInfo.InventoryItem DOUBLE_HEAT_SINK = item(
          "Gear_HeatSink_Generic_Double", "HeatSink", "DHS", "LeftTorso", "Functional", null, null);

    private static CustomMtfBuilder builder;
    private static UnitResolver resolver;

    @TempDir
    private Path userData;

    @BeforeAll
    static void bootstrapMekHq() throws Exception {
        MekHqBootstrap.ensureInitialized(Path.of(System.getProperty("megabrained.mekhqDir")));
        MappingTables tables = MappingTables.load(null);
        builder = new CustomMtfBuilder(tables.equipment());
        resolver = new UnitResolver(tables.units());
    }

    @Test
    void everyKindOfStockMek_keepsItsLegsTechBaseStructureAndArmor() {
        int checkedQuads = 0;
        int checkedClan = 0;
        int checkedEndoSteel = 0;
        List<String> problems = new ArrayList<>();

        for (MekSummary summary : MekSummaryCache.getInstance().getAllMeks()) {
            if (!"Mek".equals(summary.getUnitType()) || (summary.getYear() > 3060)) {
                continue;
            }
            Mek stock = loadStandardMek(summary);
            if (stock == null) {
                continue;
            }
            boolean hasEndoSteel = stock.getStructureType() != EquipmentType.T_STRUCTURE_STANDARD;
            boolean isWanted = ((stock instanceof QuadMek) && (checkedQuads < 30))
                  || (stock.isClan() && (checkedClan < 60))
                  || (hasEndoSteel && (checkedEndoSteel < 90));
            if (!isWanted) {
                continue;
            }
            checkedQuads += (stock instanceof QuadMek) ? 1 : 0;
            checkedClan += stock.isClan() ? 1 : 0;
            checkedEndoSteel += hasEndoSteel ? 1 : 0;

            for (List<UnitInfo.InventoryItem> inventory : List.of(
                  List.<UnitInfo.InventoryItem>of(), List.of(DOUBLE_HEAT_SINK))) {
                CustomMtfBuilder.BuildResult result = build(stock, inventory);
                Mek refit = result.mek();
                if (refit == null) {
                    problems.add(summary.getName() + ": " + result.errorMessage());
                } else if ((refit.getClass() != stock.getClass()) || (refit.isClan() != stock.isClan())
                      || (refit.getStructureType() != stock.getStructureType())
                      || (refit.getArmorType(Mek.LOC_CENTER_TORSO) != stock.getArmorType(Mek.LOC_CENTER_TORSO))
                      || (refit.getCockpitType() != stock.getCockpitType())
                      || (refit.getGyroType() != stock.getGyroType())
                      || (refit.getEngine().getRating() != stock.getEngine().getRating())) {
                    problems.add(summary.getName() + ": a stock trait changed");
                } else if (!refit.getFailedEquipment().hasNext()) {
                    continue;
                } else {
                    problems.add(summary.getName() + ": MegaMek dropped " + refit.getFailedEquipment().next());
                }
            }
        }

        assertTrue((checkedQuads >= 20) && (checkedClan >= 40) && (checkedEndoSteel >= 40),
              "Too few Meks checked: " + checkedQuads + ", " + checkedClan + ", " + checkedEndoSteel);
        assertEquals(List.of(), problems);
    }

    @Test
    void chassisWithoutStockUnit_buildsStandardBiped() {
        UnitInfo unit = unit("Homebrew", 55, List.of(AUTOCANNON, AUTOCANNON_AMMO));

        CustomMtfBuilder.BuildResult result = builder.buildAndValidate(unit, null, userData, null, 3025);

        assertTrue(result.success(), result.errorMessage());
        assertEquals("Homebrew", result.mek().getChassis());
        assertEquals(55.0, result.mek().getWeight());
        assertEquals(1, result.mek().getWeaponList().size());
    }

    @Test
    void refitWithFreeArms_keepsAllActuators() {
        Mek refit = build(loadByName("Centurion CN9-A"), List.of()).mek();

        assertNotNull(refit);
        assertTrue(refit.hasSystem(Mek.ACTUATOR_LOWER_ARM, Mek.LOC_LEFT_ARM));
        assertTrue(refit.hasSystem(Mek.ACTUATOR_HAND, Mek.LOC_LEFT_ARM));
    }

    @Test
    void heatSinkThatDoesNotFitInTheArm_leavesTheActuators() {
        UnitInfo.InventoryItem heatSink = item(
              "Gear_HeatSink_Generic_Double", "HeatSink", "DHS", "LeftArm", "Functional", null, null);
        UnitInfo.InventoryItem ammo = item(
              "Ammo_AmmunitionBox_Generic_AC10", "AmmunitionBox", "AC/10 Ammo", "LeftArm", "Functional", null, "AC10");

        CustomMtfBuilder.BuildResult result = build(
              loadByName("Centurion CN9-A"), List.of(heatSink, heatSink, ammo, ammo, heatSink));

        assertTrue(result.success(), result.errorMessage());
        assertTrue(result.mek().hasSystem(Mek.ACTUATOR_LOWER_ARM, Mek.LOC_LEFT_ARM));
        assertTrue(result.mek().hasSystem(Mek.ACTUATOR_HAND, Mek.LOC_LEFT_ARM));
    }

    @Test
    void overweightRefit_isReported() {
        Mek locust = loadByName("Locust LCT-1V");

        CustomMtfBuilder.BuildResult result = build(locust, List.of(AUTOCANNON));

        assertTrue(result.success(), result.errorMessage());
        assertEquals(1, result.warnings().size());
        assertTrue(result.warnings().getFirst().contains("20-ton limit"), result.warnings().getFirst());
    }

    @Test
    void differentRefitOfTheSameUnit_keepsTheEarlierFile() throws Exception {
        Mek centurion = loadByName("Centurion CN9-A");

        CustomMtfBuilder.BuildResult first = build(centurion, List.of(AUTOCANNON));
        String firstText = Files.readString(first.mtfFile());
        CustomMtfBuilder.BuildResult repeated = build(centurion, List.of(AUTOCANNON));
        CustomMtfBuilder.BuildResult changed = build(centurion, List.of(AUTOCANNON, AUTOCANNON_AMMO));

        assertEquals(first.mtfFile(), repeated.mtfFile());
        assertNotEquals(first.mtfFile(), changed.mtfFile());
        assertEquals(firstText, Files.readString(first.mtfFile()));
    }

    @Test
    void destroyedWeapon_isNotMistakenForItsAmmo() {
        // The ammo comes first, so a search by similar name alone finds it before the gun
        List<UnitInfo.InventoryItem> inventory = List.of(AUTOCANNON_AMMO, AUTOCANNON);
        Mek refit = build(loadByName("Centurion CN9-A"), inventory).mek();
        assertNotNull(refit);

        new DamageApplier(builder).applyDamage(refit, unit("Centurion", 50, inventory));

        assertTrue(refit.getWeaponList().getFirst().isDestroyed());
        for (Mounted<?> ammo : refit.getAmmo()) {
            assertFalse(ammo.isDestroyed(), ammo.getName());
        }
    }

    private CustomMtfBuilder.BuildResult build(Mek stock, List<UnitInfo.InventoryItem> inventory) {
        return builder.buildAndValidate(
              unit(stock.getChassis(), stock.getWeight(), inventory), stock, userData, null, 3050);
    }

    private static Mek loadByName(String name) {
        return loadStandardMek(MekSummaryCache.getInstance().getMek(name));
    }

    /**
     * Loads a Mek of a kind HBS can field, or returns {@code null} for superheavy, FrankenMek and patchwork designs.
     */
    private static Mek loadStandardMek(MekSummary summary) {
        try {
            Mek mek = (Mek) resolver.loadEntity(summary);
            boolean isUnusual = mek.isSuperHeavy() || mek.isFrankenMek() || mek.hasPatchworkArmor()
                  || mek.isIndustrial() || !mek.hasEngine();
            return isUnusual ? null : mek;
        } catch (EntityLoadingException ex) {
            return null;
        }
    }

    private static UnitInfo unit(String name, double tonnage, List<UnitInfo.InventoryItem> inventory) {
        return new UnitInfo(
              "SGRef_7", 0, "active", UnitInfo.KIND_MEK, null, null, name, name,
              tonnage, 0, 0, "modified", List.of(), List.of(), inventory);
    }

    private static UnitInfo.InventoryItem item(
          String defId, String type, String uiName, String location, String damage, String subType, String ammo) {
        return new UnitInfo.InventoryItem(
              defId, type, uiName, location, damage, subType, ammo);
    }
}
