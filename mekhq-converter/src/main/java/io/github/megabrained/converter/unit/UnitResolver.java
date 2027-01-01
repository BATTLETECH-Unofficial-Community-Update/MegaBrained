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

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import io.github.megabrained.converter.mapping.MappingTables;
import io.github.megabrained.converter.model.UnitInfo;
import jakarta.annotation.Nullable;
import megamek.common.loaders.EntityLoadingException;
import megamek.common.loaders.MekFileParser;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.units.Entity;
import megamek.logging.MMLogger;

/**
 * Resolves HBS BattleTech unit definitions and DropShips to canonical MegaMek {@link MekSummary} and {@link Entity}
 * instances using {@code maps/units.json} and fuzzy normalization against {@link MekSummaryCache}.
 */
public final class UnitResolver {
    private static final MMLogger LOGGER = MMLogger.create(UnitResolver.class);

    // CHECKSTYLE IGNORE ForbiddenWords FOR 1 LINES
    private static final String PREFIX_MEKDEF = "mechdef_";
    private static final String PREFIX_CHASSISDEF = "chassisdef_";
    private static final String PREFIX_VEHICLEDEF = "vehicledef_";
    private static final String PREFIX_VEHICLECHASSISDEF = "vehiclechassisdef_";

    private final MappingTables.UnitMapTable table;

    /**
     * Creates a unit resolver backed by {@code maps/units.json}.
     *
     * @param table loaded unit mapping table
     */
    public UnitResolver(MappingTables.UnitMapTable table) {
        this.table = Objects.requireNonNull(table, "table");
    }

    /**
     * Resolves an HBS combat unit to a MegaMek {@link MekSummary}, or {@code null} when unmatched.
     *
     * @param unit exported HBS unit
     *
     * @return matching {@link MekSummary}, or {@code null}
     */
    public @Nullable MekSummary resolveSummary(UnitInfo unit) {
        MekSummaryCache cache = MekSummaryCache.getInstance();

        // 1. Direct lookup via maps/units.json
        String mappedName = lookupIgnoreCase(table.byDefId(), unit.defId());
        if (mappedName == null) {
            mappedName = lookupIgnoreCase(table.byChassisId(), unit.chassisId());
        }
        if (mappedName == null) {
            mappedName = lookupIgnoreCase(table.byUiName(), unit.uiName());
        }
        if (mappedName != null) {
            MekSummary exact = cache.getMek(mappedName);
            if (exact != null) {
                return exact;
            }
        }

        // 2. Direct lookup in MekSummaryCache by UI name
        if ((unit.uiName() != null) && !unit.uiName().isBlank()) {
            MekSummary direct = cache.getMek(unit.uiName().trim());
            if (direct != null) {
                return direct;
            }
        }

        // 3. Fuzzy normalization against all MegaMek summaries
        return fuzzyMatch(unit, cache);
    }

    /**
     * Resolves an HBS DropShip identifier ({@code "Leopard"}, {@code "Union"}, etc.) to a MegaMek {@link MekSummary},
     * or {@code null} when the ship has no canonical MegaMek equivalent (such as the Argo).
     *
     * @param curDropship     HBS {@code curDropship} value
     * @param curDropshipName HBS {@code curDropshipName} value
     *
     * @return matching DropShip {@link MekSummary}, or {@code null}
     */
    public @Nullable MekSummary resolveDropShip(@Nullable String curDropship, @Nullable String curDropshipName) {
        MekSummaryCache cache = MekSummaryCache.getInstance();
        String mapped = lookupIgnoreCase(table.dropships(), curDropship);
        if (mapped == null) {
            mapped = lookupIgnoreCase(table.dropships(), curDropshipName);
        }
        if (mapped != null) {
            return cache.getMek(mapped);
        }
        return null;
    }

    /**
     * Instantiates a fresh MegaMek {@link Entity} from a {@link MekSummary}.
     *
     * @param summary MegaMek unit summary
     *
     * @return loaded {@link Entity}
     *
     * @throws EntityLoadingException if MegaMek fails to parse the unit file
     */
    public Entity loadEntity(MekSummary summary) throws EntityLoadingException {
        Objects.requireNonNull(summary, "summary");
        Entity entity = new MekFileParser(summary.getSourceFile(), summary.getEntryName()).getEntity();
        if (entity == null) {
            throw new EntityLoadingException("MekFileParser returned null for " + summary.getName());
        }
        return entity;
    }

    private @Nullable MekSummary fuzzyMatch(UnitInfo unit, MekSummaryCache cache) {
        MekSummary[] all = cache.getAllMeks();
        if (all == null) {
            return null;
        }

        String normalizedUi = normalize(unit.uiName());
        String parsedDef = stripDefPrefix(unit.defId());
        String parsedChassis = stripDefPrefix(unit.chassisId());
        String normalizedDef = normalize(parsedDef);
        String normalizedChassis = normalize(parsedChassis);
        String rawVariant = extractRawVariant(parsedDef, parsedChassis);
        String variantToken = normalize(rawVariant);
        String variantTailToken = extractVariantTailToken(rawVariant);
        String chassisToken = extractChassisToken(parsedDef, parsedChassis, unit.name());

        MekSummary bestCandidate = null;
        int bestScore = 0;

        for (MekSummary ms : all) {
            if ((ms == null) || !matchesUnitKind(unit, ms)) {
                continue;
            }
            String msFullNorm = normalize(ms.getName());
            String msChassisNorm = normalize(ms.getChassis());
            String msClanChassisNorm = normalize(ms.getClanChassisName());
            String msPrimaryChassisNorm = normalize(stripParenthetical(ms.getChassis()));
            String msModelNorm = normalize(ms.getModel());

            boolean chassisExact = !chassisToken.isEmpty()
                  && (msChassisNorm.equals(chassisToken)
                  || msPrimaryChassisNorm.equals(chassisToken)
                  || (!msClanChassisNorm.isEmpty() && msClanChassisNorm.equals(chassisToken)));
            boolean chassisPrefix = !chassisToken.isEmpty()
                  && (msChassisNorm.startsWith(chassisToken)
                  || msPrimaryChassisNorm.startsWith(chassisToken)
                  || (!msClanChassisNorm.isEmpty() && msClanChassisNorm.startsWith(chassisToken)));

            boolean modelMatchesExact = !variantToken.isEmpty() && msModelNorm.equals(variantToken);
            boolean modelMatchesTail = !variantTailToken.isEmpty() && msModelNorm.equals(variantTailToken);
            boolean modelMatchesBaseDefault = msModelNorm.isEmpty()
                  && ("1".equals(variantToken) || "standard".equals(variantToken) || "1".equals(variantTailToken));

            int score = 0;
            if (!normalizedUi.isEmpty() && msFullNorm.equals(normalizedUi)) {
                score = 100;
            } else if (!normalizedDef.isEmpty() && msFullNorm.equals(normalizedDef)) {
                score = 95;
            } else if (!normalizedChassis.isEmpty() && msFullNorm.equals(normalizedChassis)) {
                score = 90;
            } else if (chassisExact && modelMatchesExact) {
                score = 88;
            } else if (chassisExact && modelMatchesTail) {
                score = 86;
            } else if (chassisExact && modelMatchesBaseDefault) {
                score = 85;
            } else if (chassisPrefix && (modelMatchesExact || modelMatchesTail)) {
                score = 80;
            } else if (isBattleArmor(unit) && chassisExact && ms.getName().contains("[Laser]")) {
                score = 78;
            } else if (isBattleArmor(unit) && chassisPrefix) {
                score = 70 - Math.min(20, ms.getName().length() / 4);
            } else if (unit.isVehicle() && !chassisToken.isEmpty() && msChassisNorm.contains(chassisToken)) {
                // Prefer shortest canonical tank variant (e.g. "Bulldog Medium Tank" over specialized variants)
                score = 60 - Math.min(20, ms.getName().length() / 4);
            }

            if (score > bestScore) {
                bestScore = score;
                bestCandidate = ms;
            }
        }

        if (bestCandidate != null) {
            LOGGER.info("Fuzzy-matched HBS unit '{}' -> MegaMek '{}' (score={})",
                  unit.displayLabel(), bestCandidate.getName(), bestScore);
        }
        return bestCandidate;
    }

    private static boolean matchesUnitKind(UnitInfo unit, MekSummary ms) {
        String unitType = ms.getUnitType();
        if (unitType == null) {
            return true;
        }
        if (isBattleArmor(unit)) {
            return "BattleArmor".equalsIgnoreCase(unitType);
        }
        if (unit.isMek()) {
            return "Mek".equalsIgnoreCase(unitType);
        }
        if (unit.isVehicle()) {
            return "Tank".equalsIgnoreCase(unitType)
                  || "VTOL".equalsIgnoreCase(unitType)
                  || "Naval".equalsIgnoreCase(unitType);
        }
        return true;
    }

    private static boolean isBattleArmor(UnitInfo unit) {
        String defLower = (unit.defId() == null) ? "" : unit.defId().toLowerCase(Locale.ROOT);
        if (defLower.contains("_ba_")) {
            return true;
        }
        for (String tag : unit.tags()) {
            if (tag != null) {
                String lower = tag.toLowerCase(Locale.ROOT);
                if (lower.contains("battlearmor") || lower.equals("unit_trooper") || lower.equals("unit_squad")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String stripDefPrefix(@Nullable String id) {
        if ((id == null) || id.isBlank()) {
            return "";
        }
        String lower = id.toLowerCase(Locale.ROOT);
        for (String prefix : List.of(PREFIX_MEKDEF, PREFIX_CHASSISDEF, PREFIX_VEHICLEDEF, PREFIX_VEHICLECHASSISDEF)) {
            if (lower.startsWith(prefix)) {
                return id.substring(prefix.length());
            }
        }
        return id;
    }

    private static String extractRawVariant(String parsedDef, String parsedChassis) {
        String src = !parsedDef.isEmpty() ? parsedDef : parsedChassis;
        int idx = src.indexOf('_');
        if ((idx > 0) && (idx < src.length() - 1)) {
            return src.substring(idx + 1);
        }
        return "";
    }

    private static String extractVariantTailToken(String rawVariant) {
        if (rawVariant.isEmpty()) {
            return "";
        }
        int lastDash = rawVariant.lastIndexOf('-');
        if ((lastDash > 0) && (lastDash < rawVariant.length() - 1)) {
            return normalize(rawVariant.substring(lastDash + 1));
        }
        return "";
    }

    private static String stripParenthetical(@Nullable String value) {
        if (value == null) {
            return "";
        }
        int idx = value.indexOf('(');
        return (idx > 0) ? value.substring(0, idx).trim() : value;
    }

    private static String extractChassisToken(String parsedDef, String parsedChassis, @Nullable String name) {
        String src = !parsedDef.isEmpty() ? parsedDef : parsedChassis;
        int idx = src.indexOf('_');
        if (idx > 0) {
            return normalize(src.substring(0, idx));
        }
        return normalize(name);
    }

    private static @Nullable String lookupIgnoreCase(Map<String, String> map, @Nullable String key) {
        if ((key == null) || key.isBlank()) {
            return null;
        }
        String exact = map.get(key);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, String> entry : map.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String normalize(@Nullable String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
