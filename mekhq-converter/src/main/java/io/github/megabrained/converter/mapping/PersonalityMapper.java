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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.zip.CRC32;

import io.github.megabrained.converter.Messages;
import io.github.megabrained.converter.model.PilotInfo;
import io.github.megabrained.converter.report.TranslationReport;
import jakarta.annotation.Nullable;
import mekhq.campaign.personnel.ATOWTraits;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.randomEvents.personalities.Aggression;
import mekhq.campaign.randomEvents.personalities.Ambition;
import mekhq.campaign.randomEvents.personalities.Greed;
import mekhq.campaign.randomEvents.personalities.PersonalityController;
import mekhq.campaign.randomEvents.personalities.PersonalityQuirk;
import mekhq.campaign.randomEvents.personalities.PersonalityTraitType;
import mekhq.campaign.randomEvents.personalities.Reasoning;
import mekhq.campaign.randomEvents.personalities.Social;

/**
 * Translates HBS BattleTech pilot personality and background tags ({@code pilot_*}, {@code commander_career_*}) into
 * MekHQ {@link PersonalityController} traits ({@link Aggression}, {@link Ambition}, {@link Greed}, {@link Social},
 * {@link PersonalityQuirk}) and ATOW background traits, then deterministically fills remaining slots up to MekHQ's
 * standard two-trait profile so imported MekWarriors match MekHQ-generated personnel richness.
 */
public final class PersonalityMapper {
    private static final int TARGET_TRAIT_COUNT = 2;
    private static final int REASONING_ROLL_BOUND = 8346;

    private PersonalityMapper() {
    }

    /**
     * Populates MekHQ personality traits, description, interviewer notes, reasoning score, and ATOW background trait
     * hints onto {@code person} from {@code pilot}'s exported tags.
     *
     * @param person target MekHQ person
     * @param pilot  source HBS pilot record
     * @param report translation report
     */
    public static void applyPersonality(Person person, PilotInfo pilot, TranslationReport report) {
        Objects.requireNonNull(person, "person");
        Objects.requireNonNull(pilot, "pilot");
        Objects.requireNonNull(report, "report");

        Random rng = seededRandom(pilot);
        Set<String> normalizedTags = new LinkedHashSet<>();
        for (String tag : pilot.pilotTags()) {
            if ((tag != null) && !tag.isBlank()) {
                normalizedTags.add(tag.trim().toLowerCase(Locale.ROOT));
            }
        }

        List<String> mappedLabels = new ArrayList<>();
        List<String> generatedLabels = new ArrayList<>();
        List<String> atowNotes = new ArrayList<>();

        int assignedCount = 0;

        // 1. Direct HBS personality tags (high priority)
        assignedCount = applyTagMappings(person, normalizedTags, rng, mappedLabels, assignedCount);

        // 2. Subtle ATOW background traits from HBS origin tags
        applyAtowBackgroundTags(person, normalizedTags, atowNotes);

        // 3. Fill remaining personality slots up to MekHQ's standard 2-trait baseline without overwriting tag mappings
        List<PersonalityTraitType> openCategories = collectOpenCategories(person);
        while ((assignedCount < TARGET_TRAIT_COUNT) && !openCategories.isEmpty()) {
            PersonalityTraitType chosen = openCategories.remove(rng.nextInt(openCategories.size()));
            String label = assignMinorTrait(person, chosen, rng);
            if (label != null) {
                generatedLabels.add(label);
                assignedCount++;
            }
        }

        // 4. Reasoning / performance exam score and MekHQ narrative text (matching PersonalityController)
        Reasoning reasoning = PersonalityController.generateReasoning(rng.nextInt(REASONING_ROLL_BOUND));
        person.setReasoning(reasoning);
        person.setPerformanceExamScore(reasoning.getExamScore());
        PersonalityController.writePersonalityDescription(person);
        PersonalityController.writeInterviewersNotes(person);

        String combinedLabels = PersonalityController.getPersonalityLabels(person);
        report.addPersonality(new TranslationReport.PersonalityDecision(
              pilot.callsign(),
              combinedLabels.isBlank() ? "-" : combinedLabels,
              mappedLabels,
              generatedLabels,
              String.join("; ", atowNotes)));
    }

    private static int applyTagMappings(
          Person person,
          Set<String> tags,
          Random rng,
          List<String> mappedLabels,
          int initialCount) {
        int count = initialCount;

        // Priority pass 1: explicit personality/temperament tags
        if ((count < TARGET_TRAIT_COUNT) && person.getAggression().isNone()) {
            Aggression mapped = mapPrimaryAggression(tags);
            if (mapped != null) {
                setAggression(person, mapped, rng);
                mappedLabels.add(mapped.getLabel());
                count++;
            }
        }
        if ((count < TARGET_TRAIT_COUNT) && person.getPersonalityQuirk().isNone()) {
            PersonalityQuirk mapped = mapQuirk(tags);
            if (mapped != null) {
                setQuirk(person, mapped, rng);
                mappedLabels.add(mapped.getLabel());
                count++;
            }
        }
        if ((count < TARGET_TRAIT_COUNT) && person.getSocial().isNone()) {
            Social mapped = mapSocial(tags);
            if (mapped != null) {
                setSocial(person, mapped, rng);
                mappedLabels.add(mapped.getLabel());
                count++;
            }
        }
        if ((count < TARGET_TRAIT_COUNT) && person.getAmbition().isNone()) {
            Ambition mapped = mapPrimaryAmbition(tags);
            if (mapped != null) {
                setAmbition(person, mapped, rng);
                mappedLabels.add(mapped.getLabel());
                count++;
            }
        }
        if ((count < TARGET_TRAIT_COUNT) && person.getGreed().isNone()) {
            Greed mapped = mapGreed(tags);
            if (mapped != null) {
                setGreed(person, mapped, rng);
                mappedLabels.add(mapped.getLabel());
                count++;
            }
        }

        // Priority pass 2: background / career tags only if still under target count
        if ((count < TARGET_TRAIT_COUNT) && person.getAmbition().isNone()) {
            Ambition career = mapBackgroundAmbition(tags);
            if (career != null) {
                setAmbition(person, career, rng);
                mappedLabels.add(career.getLabel());
                count++;
            }
        }
        if ((count < TARGET_TRAIT_COUNT) && person.getAggression().isNone() && tags.contains("pilot_military")) {
            setAggression(person, Aggression.RESOLUTE, rng);
            mappedLabels.add(Aggression.RESOLUTE.getLabel());
            count++;
        }
        if ((count < TARGET_TRAIT_COUNT) && person.getGreed().isNone() && tags.contains("pilot_spacer")) {
            setGreed(person, Greed.SAVVY, rng);
            mappedLabels.add(Greed.SAVVY.getLabel());
            count++;
        }

        return count;
    }

    private static @Nullable Aggression mapPrimaryAggression(Set<String> tags) {
        if (tags.contains("pilot_reckless")) {
            return Aggression.RECKLESS;
        }
        if (tags.contains("pilot_brave")) {
            return Aggression.COURAGEOUS;
        }
        if (tags.contains("pilot_cautious")) {
            return Aggression.VIGILANT;
        }
        if (tags.contains("pilot_gladiator")) {
            return Aggression.DARING;
        }
        if (tags.contains("pilot_assassin")) {
            return Aggression.DECISIVE;
        }
        if (tags.contains("pilot_hotblooded") || tags.contains("pilot_aggressive")) {
            return Aggression.HOT_HEADED;
        }
        if (tags.contains("pilot_pacifist")) {
            return Aggression.PACIFISTIC;
        }
        return null;
    }

    private static @Nullable PersonalityQuirk mapQuirk(Set<String> tags) {
        if (tags.contains("pilot_klutz")) {
            return PersonalityQuirk.CLUMSY;
        }
        if (tags.contains("pilot_drunk")) {
            return PersonalityQuirk.HEDONIST;
        }
        if (tags.contains("pilot_bookish")) {
            return PersonalityQuirk.RECORD_KEEPER;
        }
        if (tags.contains("pilot_tech")) {
            return PersonalityQuirk.PICKY_ABOUT_GEAR;
        }
        if (tags.contains("pilot_disgraced")) {
            return PersonalityQuirk.REGRETS;
        }
        if (tags.contains("pilot_jinxed")) {
            return PersonalityQuirk.NIGHTMARES;
        }
        return null;
    }

    private static @Nullable Social mapSocial(Set<String> tags) {
        if (tags.contains("pilot_honest")) {
            return Social.SINCERE;
        }
        if (tags.contains("pilot_naive")) {
            return Social.AUTHENTIC;
        }
        if (tags.contains("pilot_dishonest")) {
            return Social.UNTRUSTWORTHY;
        }
        if (tags.contains("pilot_cynical")) {
            return Social.CALLOUS;
        }
        if (tags.contains("pilot_mentor")) {
            return Social.ENCOURAGING;
        }
        if (tags.contains("pilot_lucky")) {
            return Social.FRIENDLY;
        }
        return null;
    }

    private static @Nullable Ambition mapPrimaryAmbition(Set<String> tags) {
        if (tags.contains("pilot_dependable")) {
            return Ambition.DILIGENT;
        }
        if (tags.contains("pilot_command")) {
            return Ambition.STRATEGIC;
        }
        if (tags.contains("pilot_assassin")) {
            return Ambition.RUTHLESS;
        }
        if (tags.contains("pilot_rebellious")) {
            return Ambition.UNSCRUPULOUS;
        }
        if (tags.contains("pilot_athletic")) {
            return Ambition.ENERGETIC;
        }
        if (tags.contains("pilot_noble")) {
            return Ambition.AMBITIOUS;
        }
        return null;
    }

    private static @Nullable Ambition mapBackgroundAmbition(Set<String> tags) {
        if (tags.contains("commander_career_bounty_hunter")) {
            return Ambition.DRIVEN;
        }
        if (tags.contains("commander_career_soldier")) {
            return Ambition.FOCUSED;
        }
        if (tags.contains("commander_career_merchant")) {
            return Ambition.OPPORTUNISTIC;
        }
        if (tags.contains("commander_career_raider") || tags.contains("commander_career_pirate")) {
            return Ambition.RUTHLESS;
        }
        if (tags.contains("commander_player")) {
            return Ambition.STRATEGIC;
        }
        return null;
    }

    private static @Nullable Greed mapGreed(Set<String> tags) {
        if (tags.contains("pilot_criminal")) {
            return Greed.UNPRINCIPLED;
        }
        if (tags.contains("pilot_merchant")) {
            return Greed.SHREWD;
        }
        if (tags.contains("pilot_wealthy")) {
            return Greed.ENTERPRISING;
        }
        if (tags.contains("pilot_mercenary")) {
            return Greed.MERCENARY;
        }
        return null;
    }

    private static void applyAtowBackgroundTags(Person person, Set<String> tags, List<String> notes) {
        if (tags.contains("pilot_noble")) {
            int conn = Math.clamp(2L, ATOWTraits.CONNECTIONS.getMinimum(), ATOWTraits.CONNECTIONS.getMaximum());
            int wealth = Math.clamp(2L, ATOWTraits.WEALTH.getMinimum(), ATOWTraits.WEALTH.getMaximum());
            person.setConnections(conn);
            person.setWealth(wealth);
            notes.add(Messages.getString("PersonalityMapper.nobleConnectionsWealth", conn, wealth));
        } else if (tags.contains("pilot_merchant")) {
            int conn = Math.clamp(1L, ATOWTraits.CONNECTIONS.getMinimum(), ATOWTraits.CONNECTIONS.getMaximum());
            int wealth = Math.clamp(1L, ATOWTraits.WEALTH.getMinimum(), ATOWTraits.WEALTH.getMaximum());
            person.setConnections(conn);
            person.setWealth(wealth);
            notes.add(Messages.getString("PersonalityMapper.merchantConnectionsWealth", conn, wealth));
        }

        if (tags.contains("pilot_gladiator")) {
            int fame = Math.clamp(2L, ATOWTraits.FAME.getMinimum(), ATOWTraits.FAME.getMaximum());
            person.setFame(fame);
            notes.add(Messages.getString("PersonalityMapper.gladiatorFame", fame));
        }

        if (tags.contains("pilot_lucky")) {
            int newEdge = Math.min(5, person.getEdge() + 1);
            person.setEdge(newEdge);
            person.setCurrentEdge(newEdge);
            notes.add(Messages.getString("PersonalityMapper.luckyEdge1", newEdge));
        }

        if (tags.contains("pilot_jinxed")) {
            int unlucky = Math.clamp(1L, ATOWTraits.UNLUCKY.getMinimum(), ATOWTraits.UNLUCKY.getMaximum());
            person.setUnlucky(unlucky);
            notes.add(Messages.getString("PersonalityMapper.jinxedUnlucky", unlucky));
        }
    }

    private static List<PersonalityTraitType> collectOpenCategories(Person person) {
        List<PersonalityTraitType> open = new ArrayList<>();
        if (person.getAggression().isNone()) {
            open.add(PersonalityTraitType.AGGRESSION);
        }
        if (person.getAmbition().isNone()) {
            open.add(PersonalityTraitType.AMBITION);
        }
        if (person.getGreed().isNone()) {
            open.add(PersonalityTraitType.GREED);
        }
        if (person.getSocial().isNone()) {
            open.add(PersonalityTraitType.SOCIAL);
        }
        return open;
    }

    private static @Nullable String assignMinorTrait(Person person, PersonalityTraitType type, Random rng) {
        return switch (type) {
            case AGGRESSION -> {
                Aggression[] all = Aggression.values();
                int upper = Math.max(2, Math.min(Aggression.MAJOR_TRAITS_START_INDEX, all.length));
                Aggression pick = all[1 + rng.nextInt(upper - 1)];
                setAggression(person, pick, rng);
                yield pick.getLabel();
            }
            case AMBITION -> {
                Ambition[] all = Ambition.values();
                int upper = Math.max(2, Math.min(Ambition.MAJOR_TRAITS_START_INDEX, all.length));
                Ambition pick = all[1 + rng.nextInt(upper - 1)];
                setAmbition(person, pick, rng);
                yield pick.getLabel();
            }
            case GREED -> {
                Greed[] all = Greed.values();
                int upper = Math.max(2, Math.min(Greed.MAJOR_TRAITS_START_INDEX, all.length));
                Greed pick = all[1 + rng.nextInt(upper - 1)];
                setGreed(person, pick, rng);
                yield pick.getLabel();
            }
            case SOCIAL -> {
                Social[] all = Social.values();
                int upper = Math.max(2, Math.min(Social.MAJOR_TRAITS_START_INDEX, all.length));
                Social pick = all[1 + rng.nextInt(upper - 1)];
                setSocial(person, pick, rng);
                yield pick.getLabel();
            }
            default -> null;
        };
    }

    private static void setAggression(Person person, Aggression value, Random rng) {
        person.setAggression(value);
        person.setAggressionDescriptionIndex(rng.nextInt(Math.max(1, Aggression.MAXIMUM_VARIATIONS)));
    }

    private static void setAmbition(Person person, Ambition value, Random rng) {
        person.setAmbition(value);
        person.setAmbitionDescriptionIndex(rng.nextInt(Math.max(1, Ambition.MAXIMUM_VARIATIONS)));
    }

    private static void setGreed(Person person, Greed value, Random rng) {
        person.setGreed(value);
        person.setGreedDescriptionIndex(rng.nextInt(Math.max(1, Greed.MAXIMUM_VARIATIONS)));
    }

    private static void setSocial(Person person, Social value, Random rng) {
        person.setSocial(value);
        person.setSocialDescriptionIndex(rng.nextInt(Math.max(1, Social.MAXIMUM_VARIATIONS)));
    }

    private static void setQuirk(Person person, PersonalityQuirk value, Random rng) {
        person.setPersonalityQuirk(value);
        person.setPersonalityQuirkDescriptionIndex(rng.nextInt(Math.max(1, PersonalityQuirk.MAXIMUM_VARIATIONS)));
    }

    private static Random seededRandom(PilotInfo pilot) {
        String key = ((pilot.guid() != null) && !pilot.guid().isBlank()) ? pilot.guid() : pilot.callsign();
        CRC32 crc = new CRC32();
        crc.update(key.getBytes(StandardCharsets.UTF_8));
        return new Random(crc.getValue());
    }
}
