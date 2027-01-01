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

import java.util.Enumeration;
import java.util.Objects;

import io.github.megabrained.converter.model.PilotInfo;
import io.github.megabrained.converter.report.TranslationReport;
import jakarta.annotation.Nullable;
import megamek.common.options.IOption;
import megamek.common.options.PilotOptions;
import megamek.logging.MMLogger;
import mekhq.campaign.personnel.Person;

/**
 * Applies data-driven HBS ability and trait mappings onto MekHQ {@link Person} special pilot abilities (SPAs).
 */
public final class AbilityMapper {
    private static final MMLogger LOGGER = MMLogger.create(AbilityMapper.class);

    private final AbilityMapTable table;

    /**
     * Creates a mapper backed by the given ability table.
     *
     * @param table loaded ability mapping table
     */
    public AbilityMapper(AbilityMapTable table) {
        this.table = Objects.requireNonNull(table, "table");
    }

    /**
     * Maps all unlocked HBS abilities and traits on {@code pilot} onto {@code person}, logging every applied,
     * skipped, or unmapped entry into {@code report}.
     *
     * @param person target MekHQ person
     * @param pilot  source HBS pilot record
     * @param report translation report
     */
    public void applyAbilities(Person person, PilotInfo pilot, TranslationReport report) {
        for (String hbsId : pilot.abilityDefNames()) {
            if ((hbsId == null) || hbsId.isBlank()) {
                continue;
            }
            AbilityMapTable.AbilityRule rule = table.abilities().get(hbsId);
            if (rule == null) {
                if (matchesSkipPrefix(hbsId)) {
                    report.addAbility(new TranslationReport.AbilityDecision(
                          pilot.callsign(),
                          hbsId,
                          "skipped",
                          null,
                          "Stat-scaling passive trait folded into base MekHQ combat skills."));
                } else {
                    report.addAbility(new TranslationReport.AbilityDecision(
                          pilot.callsign(),
                          hbsId,
                          "unmapped",
                          null,
                          "No entry in maps/abilities.json."));
                    report.addWarning("Unmapped ability/trait '" + hbsId + "' on pilot " + pilot.callsign());
                }
                continue;
            }

            if ("skip".equalsIgnoreCase(rule.policy())) {
                report.addAbility(new TranslationReport.AbilityDecision(
                      pilot.callsign(),
                      hbsId,
                      "skipped",
                      null,
                      nonBlank(rule.rationale(), "Skipped per maps/abilities.json.")));
                continue;
            }

            String spaKey = rule.spaKey();
            if ((spaKey == null) || spaKey.isBlank()) {
                report.addAbility(new TranslationReport.AbilityDecision(
                      pilot.callsign(),
                      hbsId,
                      "unmapped",
                      null,
                      "Mapping rule had policy='map' but no spaKey."));
                continue;
            }

            String group = nonBlank(rule.optionGroup(), PilotOptions.LVL3_ADVANTAGES);
            boolean applied = acquireVerifiedSpa(person, group, spaKey, rule.choiceValue());
            if (applied) {
                report.addAbility(new TranslationReport.AbilityDecision(
                      pilot.callsign(),
                      hbsId,
                      "mapped",
                      spaKey,
                      nonBlank(rule.rationale(), "Mapped via maps/abilities.json.")));
            } else {
                String msg = "SPA key '" + spaKey + "' was not found in PersonnelOptions group '" + group + "'";
                LOGGER.warn(msg);
                report.addAbility(new TranslationReport.AbilityDecision(
                      pilot.callsign(),
                      hbsId,
                      "unmapped",
                      spaKey,
                      msg));
                report.addWarning(msg + " (pilot " + pilot.callsign() + ")");
            }
        }
    }

    private boolean matchesSkipPrefix(String hbsId) {
        for (String prefix : table.skipPrefixes()) {
            if (hbsId.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean acquireVerifiedSpa(
          Person person, String group, String spaKey, @Nullable String choiceValue) {
        IOption option = findOption(person, group, spaKey);
        if (option == null) {
            return false;
        }
        Object value;
        if (option.getType() == IOption.BOOLEAN) {
            value = Boolean.TRUE;
        } else if ((option.getType() == IOption.CHOICE) || (option.getType() == IOption.STRING)) {
            value = nonBlank(choiceValue, "Medium");
        } else {
            return false;
        }
        person.getOptions().acquireAbility(group, spaKey, value);
        return true;
    }

    private static @Nullable IOption findOption(Person person, String group, String spaKey) {
        for (Enumeration<IOption> e = person.getOptions().getOptions(group); e.hasMoreElements(); ) {
            IOption option = e.nextElement();
            if (option.getName().equals(spaKey)) {
                return option;
            }
        }
        return null;
    }

    private static String nonBlank(@Nullable String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }
}
