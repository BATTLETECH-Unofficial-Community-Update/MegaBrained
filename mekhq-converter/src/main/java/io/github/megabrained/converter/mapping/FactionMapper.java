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

import java.util.List;
import java.util.Objects;
import java.util.Set;

import io.github.megabrained.converter.model.ReputationEntry;
import io.github.megabrained.converter.report.TranslationReport;
import jakarta.annotation.Nullable;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.factionStanding.FactionStandingUtilities;
import mekhq.campaign.universe.factionStanding.FactionStandings;

/**
 * Translates HBS faction identifiers and reputation values into MekHQ faction codes and {@link FactionStandings}.
 */
public final class FactionMapper {
    private static final double MIN_HBS_REP = -100.0;
    private static final double MAX_HBS_REP = 100.0;

    // HBS internal contract-template placeholders that are not real BattleTech factions
    private static final Set<String> INTERNAL_HBS_FACTIONS = Set.of(
          "Owner",
          "Employer",
          "Target",
          "TargetsAlly",
          "EmployersAlly",
          "HostileToAll",
          "NeutralToAll",
          "SelfEmployed",
          "INVALID_UNSET");

    private final MappingTables.FactionMapTable table;

    /**
     * Creates a faction mapper using the supplied faction table.
     *
     * @param table loaded faction mapping table
     */
    public FactionMapper(MappingTables.FactionMapTable table) {
        this.table = Objects.requireNonNull(table, "table");
    }

    /**
     * Resolves an HBS faction identifier to a verified MekHQ faction code, or {@code null} if unmapped.
     *
     * @param hbsFactionId HBS faction ID (e.g., {@code "Davion"})
     *
     * @return MekHQ faction short code (e.g., {@code "FS"}), or {@code null}
     */
    public @Nullable String resolveFactionCode(@Nullable String hbsFactionId) {
        if ((hbsFactionId == null) || hbsFactionId.isBlank()) {
            return null;
        }
        String mapped = table.factions().get(hbsFactionId);
        if (mapped == null) {
            for (var entry : table.factions().entrySet()) {
                if (entry.getKey().equalsIgnoreCase(hbsFactionId)) {
                    mapped = entry.getValue();
                    break;
                }
            }
        }
        if (mapped != null) {
            return mapped;
        }
        // Allow pass-through if the HBS ID is already a valid MegaMek faction code
        if (isKnownMekHqFaction(hbsFactionId)) {
            return hbsFactionId;
        }
        return null;
    }

    /**
     * Rescales an HBS reputation value ({@code -100..+100}) to MekHQ Regard ({@code -60.0..+60.0}).
     *
     * @param hbsRawValue raw HBS reputation value
     *
     * @return scaled MekHQ regard value
     */
    public double scaleReputation(int hbsRawValue) {
        double clamped = Math.clamp((double) hbsRawValue, MIN_HBS_REP, MAX_HBS_REP);
        return Math.round(clamped * table.reputationScale() * 10.0) / 10.0;
    }

    /**
     * Applies all HBS faction reputation entries to MekHQ {@link FactionStandings}.
     *
     * @param standings           target campaign faction standings
     * @param campaignFactionCode campaign's main faction code (e.g., {@code "MERC"})
     * @param entries             exported HBS reputation entries
     * @param gameYear            current campaign year
     * @param report              translation report
     */
    public void applyStandings(
          FactionStandings standings,
          String campaignFactionCode,
          List<ReputationEntry> entries,
          int gameYear,
          TranslationReport report) {
        for (ReputationEntry entry : entries) {
            if ((entry.factionId() == null)
                  || INTERNAL_HBS_FACTIONS.contains(entry.factionId())
                  || entry.factionId().startsWith("SelfEmployed_")) {
                continue;
            }
            String code = resolveFactionCode(entry.factionId());
            if ((code == null) || !isKnownMekHqFaction(code)) {
                if (entry.rawValue() == 0) {
                    report.incrementSkippedNeutralUnmappedFactions();
                    continue;
                }
                report.addFaction(new TranslationReport.FactionDecision(
                      entry.factionId(),
                      code,
                      entry.rawValue(),
                      null,
                      "unmapped",
                      "No matching MekHQ faction code in maps/factions.json or mm-data."));
                report.addWarning("Unmapped faction reputation: " + entry.factionId()
                      + " (raw=" + entry.rawValue() + ")");
                continue;
            }

            double regard = scaleReputation(entry.rawValue());
            standings.setRegardForFaction(campaignFactionCode, code, regard, gameYear, false);
            String storedCode = resolveStoredStandingCode(code, gameYear);
            double stored = standings.getRegardForFaction(storedCode, false);

            StringBuilder notes = new StringBuilder();
            if (entry.hbsBand() != null) {
                notes.append("HBS band: ").append(entry.hbsBand());
            }
            if (!storedCode.equals(code)) {
                if (!notes.isEmpty()) {
                    notes.append("; ");
                }
                notes.append("stored under ").append(storedCode);
            }
            if (Math.abs(stored - regard) > 0.05) {
                if (!notes.isEmpty()) {
                    notes.append("; ");
                }
                notes.append("clamped by MekHQ from ").append(regard);
            }
            report.addFaction(new TranslationReport.FactionDecision(
                  entry.factionId(),
                  code,
                  entry.rawValue(),
                  stored,
                  "mapped",
                  notes.toString()));
        }
    }

    /**
     * Resolves an HBS pilot origin faction to a MekHQ {@link Faction}, defaulting to {@code MERC}.
     *
     * @param hbsFactionId HBS faction ID, or {@code null}
     *
     * @return resolved MekHQ {@link Faction}
     */
    public Faction resolveOriginFaction(@Nullable String hbsFactionId) {
        String code = resolveFactionCode(hbsFactionId);
        if ((code != null) && isKnownMekHqFaction(code)) {
            return Factions.getInstance().getFaction(code);
        }
        return Factions.getInstance().getDefaultFaction();
    }

    private static String resolveStoredStandingCode(String factionCode, int gameYear) {
        if (Faction.isPirateOrBanditCaste(factionCode)) {
            return FactionStandingUtilities.PIRACY_SUCCESS_INDEX_FACTION_CODE;
        }
        if (Faction.MERCENARY_FACTION_CODE.equals(factionCode)) {
            return Faction.getActiveMercenaryOrganization(gameYear).getShortName();
        }
        return factionCode;
    }

    private static boolean isKnownMekHqFaction(String code) {
        return Factions.getInstance().getFactionList().contains(code);
    }
}
