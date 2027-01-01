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
package io.github.megabrained.converter.mapping;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import io.github.megabrained.converter.model.LocationInfo;
import io.github.megabrained.converter.report.TranslationReport;
import jakarta.annotation.Nullable;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.Systems;

/**
 * Resolves HBS star system IDs and names to canonical MekHQ {@link PlanetarySystem} entries.
 */
public final class SystemMapper {
    private static final String STAR_SYSTEM_PREFIX = "starsystemdef_";

    private final MappingTables.SystemMapTable table;

    /**
     * Creates a system mapper using the supplied override table.
     *
     * @param table loaded system override table
     */
    public SystemMapper(MappingTables.SystemMapTable table) {
        this.table = Objects.requireNonNull(table, "table");
    }

    /**
     * Resolves the current HBS location to a MekHQ {@link PlanetarySystem}, recording the decision and any fallback
     * warning in {@code report}.
     *
     * @param location exported HBS location snapshot
     * @param date     current campaign date
     * @param systems  MekHQ {@link Systems} registry
     * @param report   translation report
     *
     * @return resolved {@link PlanetarySystem}
     */
    public PlanetarySystem resolve(
          LocationInfo location, LocalDate date, Systems systems, TranslationReport report) {
        List<String> candidates = buildCandidates(location);
        for (String candidate : candidates) {
            PlanetarySystem match = findSystem(candidate, date, systems);
            if (match != null) {
                report.setSystem(new TranslationReport.SystemDecision(
                      location.currentSystemId(),
                      location.currentSystemName(),
                      match.getId(),
                      match.getName(date),
                      false,
                      "Matched via '" + candidate + "'"));
                return match;
            }
        }

        String fallbackId = table.fallbackSystemId();
        PlanetarySystem fallback = findSystem(fallbackId, date, systems);
        if (fallback == null) {
            fallback = systems.getSystems().values().stream().findFirst().orElseThrow(
                  () -> new IllegalStateException("MekHQ Systems registry is empty; cannot resolve starting location"));
        }

        String warning = "Star system '" + location.currentSystemName()
              + "' (id=" + location.currentSystemId()
              + ") was not found in MekHQ planetary data; fell back to " + fallback.getName(date);
        report.addWarning(warning);
        report.setSystem(new TranslationReport.SystemDecision(
              location.currentSystemId(),
              location.currentSystemName(),
              fallback.getId(),
              fallback.getName(date),
              true,
              warning));
        return fallback;
    }

    private List<String> buildCandidates(LocationInfo location) {
        List<String> candidates = new ArrayList<>();
        if (location.currentSystemId() != null) {
            String override = table.systems().get(location.currentSystemId());
            if (override != null) {
                candidates.add(override);
            }
        }
        if (location.currentSystemName() != null) {
            String override = table.systems().get(location.currentSystemName());
            if (override != null) {
                candidates.add(override);
            }
            candidates.add(location.currentSystemName().trim());
        }
        if (location.currentSystemId() != null) {
            String stripped = location.currentSystemId().trim();
            if (stripped.toLowerCase(Locale.ROOT).startsWith(STAR_SYSTEM_PREFIX)) {
                stripped = stripped.substring(STAR_SYSTEM_PREFIX.length());
            }
            candidates.add(stripped);
            candidates.add(stripped.replace('_', ' '));
        }
        return candidates;
    }

    private static @Nullable PlanetarySystem findSystem(String candidate, LocalDate date, Systems systems) {
        if ((candidate == null) || candidate.isBlank()) {
            return null;
        }
        PlanetarySystem byId = systems.getSystemById(candidate);
        if (byId != null) {
            return byId;
        }
        PlanetarySystem byName = systems.getSystemByName(candidate, date);
        if (byName != null) {
            return byName;
        }
        String normalized = normalize(candidate);
        for (PlanetarySystem system : systems.getSystems().values()) {
            if (system == null) {
                continue;
            }
            if (normalize(system.getId()).equals(normalized)) {
                return system;
            }
            String nameAtDate = system.getName(date);
            if ((nameAtDate != null) && normalize(nameAtDate).equals(normalized)) {
                return system;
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
