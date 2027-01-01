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
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

import io.github.megabrained.converter.Messages;
import io.github.megabrained.converter.TextHelper;
import io.github.megabrained.converter.model.PilotInfo;
import io.github.megabrained.converter.report.TranslationReport;
import jakarta.annotation.Nullable;
import megamek.common.options.IOption;
import megamek.common.options.PilotOptions;
import megamek.logging.MMLogger;
import mekhq.campaign.Campaign;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.generator.DefaultSpecialAbilityGenerator;

/**
 * Applies data-driven HBS ability and trait mappings onto MekHQ {@link Person} special pilot abilities (SPAs),
 * summarizes repeated stat-scaling passive traits once in the report, and optionally invokes MekHQ's native
 * {@link DefaultSpecialAbilityGenerator} for experienced pilots who ended up with zero mapped SPAs.
 */
public final class AbilityMapper {
    private static final MMLogger LOGGER = MMLogger.create(AbilityMapper.class);
    private static final String PASSIVE_RATIONALE =
          Messages.getString("AbilityMapper.statScalingPassiveTraitFoldedInto");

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
     * Maps all unlocked HBS abilities and traits on {@code pilot} onto {@code person}, logging mapped and unmapped
     * abilities per pilot and deduplicating skipped stat-scaling passive traits once across the report.
     *
     * @param person target MekHQ person
     * @param pilot  source HBS pilot record
     * @param report translation report
     *
     * @return number of MekHQ SPAs successfully applied from HBS abilities
     */
    public int applyAbilities(Person person, PilotInfo pilot, TranslationReport report) {
        int appliedCount = 0;
        for (String hbsId : pilot.abilityDefNames()) {
            if ((hbsId == null) || hbsId.isBlank()) {
                continue;
            }
            AbilityMapTable.AbilityRule rule = table.abilities().get(hbsId);
            if (rule == null) {
                if (matchesSkipPrefix(hbsId)) {
                    report.recordSkippedPassiveTrait(hbsId, pilot.callsign(), PASSIVE_RATIONALE);
                } else {
                    report.addAbility(new TranslationReport.AbilityDecision(
                          pilot.callsign(),
                          hbsId,
                          "unmapped",
                          null,
                          Messages.getString("AbilityMapper.noEntryInMapsAbilitiesJson")));
                    report.addWarning(Messages.getString("AbilityMapper.unmappedAbilityTraitOnPilot",
                          hbsId, pilot.callsign()));
                }
                continue;
            }

            if ("skip".equalsIgnoreCase(rule.policy())) {
                String rationale = TextHelper.nonBlank(
                      rule.rationale(), Messages.getString("AbilityMapper.skippedPerMapsAbilitiesJson"));
                if (rule.isPassiveSkip()) {
                    report.recordSkippedPassiveTrait(hbsId, pilot.callsign(), rationale);
                } else {
                    report.addAbility(new TranslationReport.AbilityDecision(
                          pilot.callsign(),
                          hbsId,
                          "skipped",
                          null,
                          rationale));
                }
                continue;
            }

            String spaKey = rule.spaKey();
            if ((spaKey == null) || spaKey.isBlank()) {
                report.addAbility(new TranslationReport.AbilityDecision(
                      pilot.callsign(),
                      hbsId,
                      "unmapped",
                      null,
                      Messages.getString("AbilityMapper.mappingRuleHadPolicyMapBut")));
                continue;
            }

            String group = TextHelper.nonBlank(rule.optionGroup(), PilotOptions.LVL3_ADVANTAGES);
            boolean applied = acquireVerifiedSpa(person, group, spaKey, rule.choiceValue());
            if (applied) {
                appliedCount++;
                report.addAbility(new TranslationReport.AbilityDecision(
                      pilot.callsign(),
                      hbsId,
                      "mapped",
                      spaKey,
                      TextHelper.nonBlank(
                            rule.rationale(), Messages.getString("AbilityMapper.mappedViaMapsAbilitiesJson"))));
            } else {
                String msg = Messages.getString("AbilityMapper.spaKeyWasNotFoundIn", spaKey, group);
                LOGGER.warn(msg);
                report.addAbility(new TranslationReport.AbilityDecision(
                      pilot.callsign(),
                      hbsId,
                      "unmapped",
                      spaKey,
                      msg));
                report.addWarning(Messages.getString("AbilityMapper.warningForPilot", msg, pilot.callsign()));
            }
        }
        return appliedCount;
    }

    /**
     * When a pilot had no HBS-mapped SPAs, delegates to MekHQ's native {@link DefaultSpecialAbilityGenerator} using
     * the pilot's computed experience level so experienced HBS pilots receive MekHQ's standard SPA roll chance.
     *
     * @param campaign parent campaign (with {@code USE_ABILITIES} enabled)
     * @param person   target MekHQ person
     * @param pilot    source HBS pilot record
     * @param report   translation report
     *
     * @return number of SPAs added by MekHQ's generator
     */
    public int applyMekHqFallbackSpas(
          Campaign campaign, Person person, PilotInfo pilot, TranslationReport report) {
        int expLevel = person.getExperienceLevel(
              campaign.getCampaignOptions(),
              campaign.getPlayerForce().isClanForce(),
              campaign.getLocalDate(),
              false,
              false);
        if (expLevel < 0) {
            return 0;
        }

        Set<String> before = collectActiveAdvantages(person);
        DefaultSpecialAbilityGenerator spaGenerator = new DefaultSpecialAbilityGenerator();
        spaGenerator.setSkillPreferences(campaign.getRandomSkillPreferences());
        spaGenerator.generateSpecialAbilities(campaign, person, expLevel);
        Set<String> after = collectActiveAdvantages(person);

        int added = 0;
        for (String spaKey : after) {
            if (!before.contains(spaKey)) {
                added++;
                report.addAbility(new TranslationReport.AbilityDecision(
                      pilot.callsign(),
                      Messages.getString("AbilityMapper.mekhqGenerator"),
                      "mekhq_generated",
                      spaKey,
                      Messages.getString("AbilityMapper.rolledByMekhqDefaultspecialabilitygeneratorExplevel",
                      expLevel)));
            }
        }
        return added;
    }

    private static Set<String> collectActiveAdvantages(Person person) {
        Set<String> active = new LinkedHashSet<>();
        for (Enumeration<IOption> e = person.getOptions().getOptions(PilotOptions.LVL3_ADVANTAGES);
              e.hasMoreElements(); ) {
            IOption option = e.nextElement();
            if (option.booleanValue()) {
                active.add(option.getName());
            }
        }
        return active;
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
            value = TextHelper.nonBlank(choiceValue, "Medium");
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
}
