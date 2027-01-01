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
package io.github.megabrained.converter.unit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import io.github.megabrained.converter.model.ShipInfo;
import jakarta.annotation.Nullable;
import megamek.common.loaders.EntityLoadingException;
import megamek.common.loaders.MekFileParser;
import megamek.common.units.Dropship;
import megamek.common.units.Entity;
import megamek.common.verifier.TestAero;
import megamek.common.verifier.TestSmallCraft;
import megamek.common.verifier.TestXMLOption;
import megamek.logging.MMLogger;

/**
 * Generates and construction-validates a MegaMek {@code .blk} DropShip file for the HBS BattleTech Star League
 * exploration vessel <em>Argo</em>, reflecting the player's purchased HBS ship upgrades (BattleMek bays, habitation
 * pods, drive upgrades, structural reinforcements, and MedBay) plus optional vehicle/Battle Armor transport capacity
 * for modded companies.
 */
public final class ArgoDropshipBuilder {
    private static final MMLogger LOGGER = MMLogger.create(ArgoDropshipBuilder.class);

    private static final double ARGO_TONNAGE = 57_000.0;
    private static final int ARGO_LAUNCH_YEAR = 2762;
    private static final int BASE_FUEL_POINTS = 6000;
    private static final int ARMOR_NOSE = 60;
    private static final int ARMOR_SIDE = 50;
    private static final int ARMOR_AFT = 60;
    private static final int SMALL_CRAFT_BAYS = 2;
    private static final int FIRST_CLASS_TONS_PER_BERTH = 10;
    private static final int CREW_TONS_PER_BERTH = 7;
    private static final int SOULS_PER_LIFEBOAT = 7;
    private static final double PROBE_CARGO_TONS = 100.0;

    private ArgoDropshipBuilder() {
    }

    /**
     * Returns {@code true} when {@code ship} represents the HBS BattleTech <em>Argo</em>.
     *
     * @param ship exported ship block
     *
     * @return {@code true} if the ship is the Argo
     */
    public static boolean isArgo(@Nullable ShipInfo ship) {
        if (ship == null) {
            return false;
        }
        return containsArgo(ship.curDropship())
              || containsArgo(ship.curDropshipDefId())
              || containsArgo(ship.curDropshipName());
    }

    /**
     * Builds, validates through {@link MekFileParser} and {@link TestSmallCraft}, and writes a custom Argo
     * {@code .blk} unit file into {@code outputUserDataDir/data/mekfiles/} (and {@code externalUserDir/data/mekfiles/}
     * when supplied).
     *
     * @param ship               exported HBS ship metadata and upgrades
     * @param activeMekCount     number of active BattleMeks in the company
     * @param activeVehicleCount number of active ground vehicles in the company
     * @param activeBaCount      number of active Battle Armor squads in the company
     * @param activePilotCount   number of active combat pilots in the company
     * @param outputUserDataDir  staged {@code <out>/userdata} directory
     * @param externalUserDir    optional MegaMek {@code --user-dir} directory, or {@code null}
     *
     * @return build result with the validated {@link Dropship} entity and written {@code .blk} file path
     */
    public static BuildResult buildAndValidate(
          ShipInfo ship,
          int activeMekCount,
          int activeVehicleCount,
          int activeBaCount,
          int activePilotCount,
          Path outputUserDataDir,
          @Nullable Path externalUserDir) {
        Objects.requireNonNull(ship, "ship");
        Objects.requireNonNull(outputUserDataDir, "outputUserDataDir");

        List<String> notes = new ArrayList<>();
        ArgoSpec spec = deriveSpec(ship, activeMekCount, activeVehicleCount, activeBaCount, activePilotCount);
        notes.add(String.format(Locale.ROOT,
              "Argo spec: 57,000t Spheroid, SafeThrust=%d, SI=%d, MekBays=%d, VehBays=%d, BABays=%d, "
                    + "SmallCraftBays=%d, PilotBerths=%d, MASH=%d",
              spec.safeThrust, spec.structuralIntegrity, spec.mekBays, spec.vehicleBays, spec.baBays,
              SMALL_CRAFT_BAYS, spec.pilotBerths, spec.mashTheaters));

        Path tempProbe = null;
        try {
            String model = buildModelName(spec);
            String fileName = "Argo " + model + ".blk";
            UUID deterministicUuid = UUID.nameUUIDFromBytes(("MegaBrained-Argo-" + model)
                  .getBytes(StandardCharsets.UTF_8));

            tempProbe = Files.createTempFile("megabrained-argo-probe-", ".blk");

            // Pass 1: parse a preliminary BLK to query exact MegaMek crew, gunner, officer, and weight-free HS rules
            CrewPlan initialCrew = new CrewPlan(40, 6, 3, spec.pilotBerths, 86, 10, 10,
                  (6 + spec.pilotBerths) * FIRST_CLASS_TONS_PER_BERTH, 34 * CREW_TONS_PER_BERTH);
            Dropship prelim = parseBlk(tempProbe, renderBlk(deterministicUuid, model, spec, initialCrew,
                  PROBE_CARGO_TONS, ship.purchasedUpgrades()));

            int freeHeatSinks = TestSmallCraft.weightFreeHeatSinks(prelim);
            int gunners = TestAero.requiredGunners(prelim);
            int baseCrew = TestSmallCraft.minimumBaseCrew(prelim);
            int bayPersonnel = prelim.getBayPersonnel();
            int totalCrew = baseCrew + gunners + bayPersonnel;
            prelim.setNCrew(totalCrew);
            int officers = TestSmallCraft.requiredOfficers(prelim);
            int enlistedCrew = Math.max(0, totalCrew - officers);
            int firstClassTons = (officers + spec.pilotBerths) * FIRST_CLASS_TONS_PER_BERTH;
            int crewTons = enlistedCrew * CREW_TONS_PER_BERTH;
            int totalSouls = totalCrew + spec.pilotBerths;
            int totalCraftNeeded = Math.max(2, (int) Math.ceil((double) totalSouls / SOULS_PER_LIFEBOAT));
            int lifeBoats = (totalCraftNeeded + 1) / 2;
            int escapePods = totalCraftNeeded - lifeBoats;

            CrewPlan exactCrew = new CrewPlan(totalCrew, officers, gunners, spec.pilotBerths, freeHeatSinks,
                  lifeBoats, escapePods, firstClassTons, crewTons);

            // Pass 2: compute exact remaining free tonnage for the Cargo Bay using MegaMek's own TestSmallCraft
            Dropship pass2 = parseBlk(tempProbe, renderBlk(deterministicUuid, model, spec, exactCrew,
                  PROBE_CARGO_TONS, ship.purchasedUpgrades()));
            TestXMLOption aeroOption = new TestXMLOption();
            TestSmallCraft test2 = new TestSmallCraft(pass2, aeroOption, null);
            double nonCargoWeight = test2.calculateWeightExact() - PROBE_CARGO_TONS;
            double remainingCargo = Math.floor((ARGO_TONNAGE - nonCargoWeight) * 2.0) / 2.0;
            if (remainingCargo < 0.0) {
                return BuildResult.failure(
                      String.format(Locale.ROOT,
                            "Argo configuration exceeded 57,000t hull mass (non-cargo weight=%.1ft)", nonCargoWeight),
                      notes);
            }

            // Pass 3: emit final BLK, parse back through MekFileParser, and verify construction legality
            String finalBlk = renderBlk(deterministicUuid, model, spec, exactCrew, remainingCargo,
                  ship.purchasedUpgrades());
            Path mekfilesDir = outputUserDataDir.resolve("data").resolve("mekfiles");
            Files.createDirectories(mekfilesDir);
            Path blkPath = mekfilesDir.resolve(fileName);
            Files.writeString(blkPath, finalBlk, StandardCharsets.UTF_8);

            Dropship verified = parseBlk(blkPath, finalBlk);
            TestSmallCraft finalTest = new TestSmallCraft(verified, aeroOption, null);
            StringBuffer verifyErrors = new StringBuffer();
            boolean legal = finalTest.correctEntity(verifyErrors);
            if (!legal) {
                Files.deleteIfExists(blkPath);
                return BuildResult.failure(
                      "TestSmallCraft rejected generated Argo BLK '" + fileName + "': "
                            + verifyErrors.toString().trim(),
                      notes);
            }

            if (externalUserDir != null) {
                Path extMekfiles = externalUserDir.resolve("data").resolve("mekfiles");
                Files.createDirectories(extMekfiles);
                Files.writeString(extMekfiles.resolve(fileName), finalBlk, StandardCharsets.UTF_8);
            }

            notes.add(String.format(Locale.ROOT,
                  "Validated via MekFileParser + TestSmallCraft (crew=%d, officers=%d, gunners=%d, "
                        + "cargo=%.1ft, lifeboats=%d, escapePods=%d)",
                  totalCrew, officers, gunners, remainingCargo, lifeBoats, escapePods));
            LOGGER.info("Generated and verified custom Argo DropShip BLK '{}' ({} crew, {} cargo tons)",
                  fileName, totalCrew, remainingCargo);
            return BuildResult.success(verified, blkPath, fileName, notes);
        } catch (IOException | EntityLoadingException ex) {
            LOGGER.warn("Failed to generate custom Argo BLK: {}", ex.getMessage(), ex);
            return BuildResult.failure(ex.getClass().getSimpleName() + ": " + ex.getMessage(), notes);
        } finally {
            if (tempProbe != null) {
                try {
                    Files.deleteIfExists(tempProbe);
                } catch (IOException ignored) {
                    // Best-effort temp file cleanup
                }
            }
        }
    }

    private static Dropship parseBlk(Path blkPath, String content) throws IOException, EntityLoadingException {
        Files.writeString(blkPath, content, StandardCharsets.UTF_8);
        Entity entity = new MekFileParser(blkPath.toFile()).getEntity();
        if (!(entity instanceof Dropship ds)) {
            throw new IllegalStateException("MekFileParser returned non-Dropship entity for " + blkPath.getFileName());
        }
        return ds;
    }

    private static ArgoSpec deriveSpec(
          ShipInfo ship, int activeMekCount, int activeVehicleCount, int activeBaCount, int activePilotCount) {
        List<String> lowerUpgrades = ship.purchasedUpgrades().stream()
              .filter(Objects::nonNull)
              .map(u -> u.toLowerCase(Locale.ROOT))
              .toList();

        int mekBays = 6;
        if (hasAny(lowerUpgrades, "mechbay3", "mekbay3")) {
            mekBays = 18;
        } else if (hasAny(lowerUpgrades, "mechbay2", "mekbay2")) {
            mekBays = 12;
        }
        if (activeMekCount > mekBays) {
            mekBays = ((activeMekCount + 5) / 6) * 6;
        }

        int vehicleBays = (activeVehicleCount > 0) ? Math.max(4, ((activeVehicleCount + 3) / 4) * 4) : 0;
        int baBays = (activeBaCount > 0) ? Math.max(4, ((activeBaCount + 3) / 4) * 4) : 0;

        int pilotBerths = 12;
        if (hasAny(lowerUpgrades, "pod3")) {
            pilotBerths = 24;
        } else if (hasAny(lowerUpgrades, "pod2")) {
            pilotBerths = 18;
        }
        pilotBerths = Math.max(pilotBerths, Math.max(12, activePilotCount));

        int safeThrust = hasAny(lowerUpgrades, "drive1", "drive2") ? 3 : 2;

        int structuralIntegrity = 20;
        if (hasAny(lowerUpgrades, "structure2")) {
            structuralIntegrity = 30;
        } else if (hasAny(lowerUpgrades, "structure1")) {
            structuralIntegrity = 25;
        }

        int mashTheaters = 0;
        if (hasAny(lowerUpgrades, "hospital", "medbay3")) {
            mashTheaters = 15;
        } else if (hasAny(lowerUpgrades, "medbay2")) {
            mashTheaters = 10;
        } else if (hasAny(lowerUpgrades, "medbay1")) {
            mashTheaters = 5;
        }

        return new ArgoSpec(mekBays, vehicleBays, baBays, pilotBerths, safeThrust, structuralIntegrity, mashTheaters);
    }

    private static String buildModelName(ArgoSpec spec) {
        StringBuilder sb = new StringBuilder("(HBS-").append(spec.mekBays).append('M');
        if (spec.vehicleBays > 0) {
            sb.append('-').append(spec.vehicleBays).append('V');
        }
        if (spec.baBays > 0) {
            sb.append('-').append(spec.baBays).append("BA");
        }
        sb.append("-T").append(spec.safeThrust).append(')');
        return sb.toString();
    }

    private static String renderBlk(
          UUID uuid,
          String model,
          ArgoSpec spec,
          CrewPlan crew,
          double cargoTons,
          List<String> purchasedUpgrades) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Generated by MegaBrained (hbs2mekhq) from HBS BattleTech Argo ship data\n");
        sb.append("<UUID>\n").append(uuid).append("\n</UUID>\n\n");
        sb.append("<UnitType>\nDropship\n</UnitType>\n\n");
        sb.append("<Name>\nArgo\n</Name>\n\n");
        sb.append("<Model>\n").append(model).append("\n</Model>\n\n");
        sb.append("<year>\n").append(ARGO_LAUNCH_YEAR).append("\n</year>\n\n");
        sb.append("<type>\nIS Level 2\n</type>\n\n");
        sb.append("<role>\nNone\n</role>\n\n");
        sb.append("<quirks>\nlarge_dropper\nunstreamlined\n</quirks>\n\n");
        sb.append("<motion_type>\nSpheroid\n</motion_type>\n\n");

        int bayNum = 1;
        sb.append("<transporters>\n");
        int mekDoors = Math.max(1, spec.mekBays / 6);
        sb.append(String.format(Locale.ROOT, "mekbay:%.1f:%d:%d::-1:0\n", (double) spec.mekBays, mekDoors, bayNum++));
        if (spec.vehicleBays > 0) {
            int vehDoors = Math.max(1, spec.vehicleBays / 4);
            sb.append(String.format(Locale.ROOT, "heavyvehiclebay:%.1f:%d:%d::-1:0\n",
                  (double) spec.vehicleBays, vehDoors, bayNum++));
        }
        if (spec.baBays > 0) {
            sb.append(String.format(Locale.ROOT, "battlearmorbay:%.1f:1:%d::-1:2\n",
                  (double) spec.baBays, bayNum++));
        }
        sb.append(String.format(Locale.ROOT, "smallcraftbay:%.1f:2:%d::-1:0\n",
              (double) SMALL_CRAFT_BAYS, bayNum++));
        sb.append(String.format(Locale.ROOT, "1stclassquarters:%.1f:0:-1::-1:0\n", (double) crew.firstClassTons));
        sb.append("2ndclassquarters:0.0:0:-1::-1:0\n");
        sb.append(String.format(Locale.ROOT, "crewquarters:%.1f:0:-1::-1:0\n", (double) crew.crewTons));
        if (cargoTons > 0.0) {
            sb.append(String.format(Locale.ROOT, "cargobay:%.1f:2:%d::-1:0\n", cargoTons, bayNum));
        }
        sb.append("</transporters>\n\n");

        sb.append("<SafeThrust>\n").append(spec.safeThrust).append("\n</SafeThrust>\n\n");
        sb.append("<heatsinks>\n").append(crew.heatSinks).append("\n</heatsinks>\n\n");
        sb.append("<sink_type>\n0\n</sink_type>\n\n");
        sb.append("<fuel>\n").append(BASE_FUEL_POINTS).append("\n</fuel>\n\n");
        sb.append("<engine_type>\n1\n</engine_type>\n\n");
        sb.append("<armor_type>\n41\n</armor_type>\n\n");
        sb.append("<armor_tech_rating>\n0\n</armor_tech_rating>\n\n");
        sb.append("<armor_tech_level>\n1\n</armor_tech_level>\n\n");
        sb.append("<armor>\n")
              .append(ARMOR_NOSE).append('\n')
              .append(ARMOR_SIDE).append('\n')
              .append(ARMOR_SIDE).append('\n')
              .append(ARMOR_AFT).append("\n</armor>\n\n");

        sb.append("<Nose Equipment>\n(B) Medium Laser\nMedium Laser\n</Nose Equipment>\n\n");
        sb.append("<Left Side Equipment>\n(B) Large Laser\nMedium Laser\nMedium Laser\n</Left Side Equipment>\n\n");
        sb.append("<Right Side Equipment>\n(B) Large Laser\nMedium Laser\nMedium Laser\n</Right Side Equipment>\n\n");
        sb.append("<Aft Equipment>\n(B) Medium Laser\nMedium Laser\n</Aft Equipment>\n\n");

        sb.append("<Hull Equipment>\n");
        if (spec.mashTheaters > 0) {
            sb.append(String.format(Locale.ROOT, "MASH Equipment:SIZE:%.1f\n", (double) spec.mashTheaters));
        }
        sb.append("</Hull Equipment>\n\n");

        sb.append("<structural_integrity>\n").append(spec.structuralIntegrity)
              .append("\n</structural_integrity>\n\n");

        sb.append("<overview>\n<p>The Argo is a unique Star League-era 57,000-ton deep-space exploration and "
              + "colonization mobile base converted into a mercenary operations carrier. Unable to enter planetary "
              + "atmospheres due to its massive unstreamlined hull and rotating habitation pods, the Argo operates "
              + "from orbit while shuttles and docked lances ferry combat forces to the surface.</p>\n</overview>\n\n");

        sb.append("<capabilities>\n<p>Configured from HBS BattleTech ship upgrades with ")
              .append(spec.mekBays).append(" BattleMek bays");
        if (spec.vehicleBays > 0) {
            sb.append(", ").append(spec.vehicleBays).append(" heavy vehicle bays");
        }
        if (spec.baBays > 0) {
            sb.append(", ").append(spec.baBays).append(" Battle Armor bays");
        }
        sb.append(", ").append(SMALL_CRAFT_BAYS).append(" small craft bays, ")
              .append(spec.pilotBerths).append(" first-class pilot berths");
        if (spec.mashTheaters > 0) {
            sb.append(", and a ").append(spec.mashTheaters).append("-theater MASH medical bay");
        }
        if (!purchasedUpgrades.isEmpty()) {
            sb.append(". Exported HBS upgrades: ").append(String.join(", ", purchasedUpgrades));
        }
        sb.append(".</p>\n</capabilities>\n\n");

        sb.append("<manufacturer>\nBoeing Interstellar\n</manufacturer>\n\n");
        sb.append("<source>\nHBS BattleTech (MegaBrained Export)\n</source>\n\n");
        sb.append(String.format(Locale.ROOT, "<tonnage>\n%.1f\n</tonnage>\n\n", ARGO_TONNAGE));
        sb.append("<designtype>\n1\n</designtype>\n\n");
        sb.append("<crew>\n").append(crew.totalCrew).append("\n</crew>\n\n");
        sb.append("<officers>\n").append(crew.officers).append("\n</officers>\n\n");
        sb.append("<gunners>\n").append(crew.gunners).append("\n</gunners>\n\n");
        sb.append("<passengers>\n").append(crew.passengers).append("\n</passengers>\n\n");
        sb.append("<marines>\n0\n</marines>\n\n");
        sb.append("<battlearmor>\n0\n</battlearmor>\n\n");
        sb.append("<otherpassenger>\n0\n</otherpassenger>\n\n");
        sb.append("<life_boat>\n").append(crew.lifeBoats).append("\n</life_boat>\n\n");
        sb.append("<escape_pod>\n").append(crew.escapePods).append("\n</escape_pod>\n");
        return sb.toString();
    }

    private static boolean containsArgo(@Nullable String value) {
        return (value != null) && value.toLowerCase(Locale.ROOT).contains("argo");
    }

    private static boolean hasAny(List<String> lowerUpgrades, String... substrings) {
        for (String u : lowerUpgrades) {
            for (String token : substrings) {
                if (u.contains(token)) {
                    return true;
                }
            }
        }
        return false;
    }

    private record ArgoSpec(
          int mekBays,
          int vehicleBays,
          int baBays,
          int pilotBerths,
          int safeThrust,
          int structuralIntegrity,
          int mashTheaters) {
    }

    private record CrewPlan(
          int totalCrew,
          int officers,
          int gunners,
          int passengers,
          int heatSinks,
          int lifeBoats,
          int escapePods,
          int firstClassTons,
          int crewTons) {
    }

    /**
     * Outcome of building and construction-verifying a custom Argo {@code .blk} file.
     *
     * @param success      {@code true} if the generated BLK parsed and passed {@link TestSmallCraft} verification
     * @param dropship     verified {@link Dropship} entity, or {@code null} on failure
     * @param blkFile      path to the staged {@code .blk} file, or {@code null} on failure
     * @param fileName     filename of the generated {@code .blk}, or {@code null} on failure
     * @param errorMessage diagnostic failure message when {@code success == false}
     * @param notes        build summary notes
     */
    public record BuildResult(
          boolean success,
          @Nullable Dropship dropship,
          @Nullable Path blkFile,
          @Nullable String fileName,
          @Nullable String errorMessage,
          List<String> notes) {

        static BuildResult success(Dropship dropship, Path blkFile, String fileName, List<String> notes) {
            return new BuildResult(true, dropship, blkFile, fileName, null, List.copyOf(notes));
        }

        static BuildResult failure(String errorMessage, List<String> notes) {
            return new BuildResult(false, null, null, null, errorMessage, List.copyOf(notes));
        }
    }
}
