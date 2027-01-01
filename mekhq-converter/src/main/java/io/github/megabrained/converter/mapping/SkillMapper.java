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

import java.util.Objects;

import io.github.megabrained.converter.Messages;
import io.github.megabrained.converter.model.PilotInfo;
import io.github.megabrained.converter.report.TranslationReport;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.personnel.skills.enums.SkillAttribute;

/**
 * Translates HBS BattleTech pilot, technician, and medical skills into MekHQ {@link SkillType} levels, ATOW
 * attributes, Edge, and Toughness.
 */
public final class SkillMapper {
    private static final int MIN_HBS_SKILL = 1;
    private static final int MAX_HBS_SKILL = 10;

    private final SkillMapTable table;

    /**
     * Creates a mapper using the provided skill table.
     *
     * @param table loaded skill mapping table
     */
    public SkillMapper(SkillMapTable table) {
        this.table = Objects.requireNonNull(table, "table");
    }

    /**
     * Applies Gunnery, Piloting, Guts, and Tactics mappings to a MekHQ {@link Person}.
     *
     * @param person        target MekHQ person
     * @param pilot         source HBS pilot record
     * @param isVehicleCrew {@code true} if the pilot crews a ground vehicle rather than a BattleMek
     * @param report        report to record the conversion decision into
     */
    public void applyPilotSkills(Person person, PilotInfo pilot, boolean isVehicleCrew, TranslationReport report) {
        int hbsGunnery = clampSkill(pilot.effectiveGunnery());
        int hbsPiloting = clampSkill(pilot.effectivePiloting());
        int hbsGuts = clampSkill(pilot.effectiveGuts());
        int hbsTactics = clampSkill(pilot.effectiveTactics());

        SkillMapTable.CombatSkillEntry gunEntry = lookupGunnery(hbsGunnery);
        SkillMapTable.CombatSkillEntry pilotEntry = lookupPiloting(hbsPiloting);
        SkillMapTable.GutsEntry gutsEntry = lookupGuts(hbsGuts);
        SkillMapTable.TacticsEntry tacticsEntry = lookupTactics(hbsTactics);

        String gunSkill = isVehicleCrew ? SkillType.S_GUN_VEE : SkillType.S_GUN_MEK;
        String pilotSkill = isVehicleCrew ? SkillType.S_PILOT_GVEE : SkillType.S_PILOT_MEK;

        person.addSkill(gunSkill, gunEntry.mekhqLevel(), 0);
        person.addSkill(pilotSkill, pilotEntry.mekhqLevel(), 0);

        if (tacticsEntry.tacticsLevel() > 0) {
            person.addSkill(SkillType.S_TACTICS, tacticsEntry.tacticsLevel(), 0);
        }
        int leadershipLevel = pilot.isCommander()
              ? Math.max(2, tacticsEntry.leadershipLevel())
              : tacticsEntry.leadershipLevel();
        if (leadershipLevel > 0) {
            person.addSkill(SkillType.S_LEADER, leadershipLevel, 0);
        }

        int willpower = Math.max(gutsEntry.willpower(), tacticsEntry.willpower());
        person.setAttributeScore(SkillAttribute.BODY, gutsEntry.body());
        person.setAttributeScore(SkillAttribute.WILLPOWER, willpower);
        person.setAttributeScore(SkillAttribute.INTELLIGENCE, tacticsEntry.intelligence());
        person.setEdge(gutsEntry.edge());
        person.setCurrentEdge(gutsEntry.edge());
        person.setToughness(gutsEntry.toughness());

        String skillsSummary = Messages.getString("SkillMapper.skillsSummary",
              gunSkill, gunEntry.mekhqLevel(), gunEntry.tabletopTarget(),
              pilotSkill, pilotEntry.mekhqLevel(), pilotEntry.tabletopTarget(),
              tacticsEntry.tacticsLevel(),
              leadershipLevel);
        String attrsSummary = Messages.getString("SkillMapper.attributesSummary",
              gutsEntry.body(), willpower, tacticsEntry.intelligence(),
              gutsEntry.edge(), gutsEntry.toughness());

        String roleLabel = isVehicleCrew ? PersonnelRole.VEHICLE_CREW_GROUND.name() : PersonnelRole.MEKWARRIOR.name();
        String notes = "";
        if (pilot.isCommander()) {
            notes = Messages.getString("SkillMapper.commander");
        } else if (pilot.isDeceased()) {
            notes = Messages.getString("SkillMapper.deceasedKia");
        }
        report.addSkill(new TranslationReport.SkillDecision(
              pilot.callsign(),
              roleLabel,
              hbsGunnery,
              hbsPiloting,
              hbsGuts,
              hbsTactics,
              skillsSummary,
              attrsSummary,
              notes));
    }

    /**
     * Applies bay technician skill ({@code Tech/Mek}) to a MekHQ {@link Person}.
     *
     * @param person   target MekHQ technician
     * @param hbsSkill HBS tech skill rating
     *
     * @return MekHQ {@code Tech/Mek} level assigned
     */
    public int applyMekTechSkill(Person person, int hbsSkill) {
        int level = table.techSkill().get(clampSkill(hbsSkill));
        person.addSkill(SkillType.S_TECH_MEK, level, 0);
        return level;
    }

    /**
     * Applies medical skills ({@code Surgery/Any} and {@code MedTech/Any}) to a MekHQ {@link Person}.
     *
     * @param person   target MekHQ doctor or medic
     * @param hbsSkill HBS medical skill rating
     * @param isDoctor {@code true} to grant {@code Surgery/Any} (Doctor), {@code false} for {@code MedTech/Any} only
     *
     * @return MekHQ medical skill level assigned
     */
    public int applyMedTechSkill(Person person, int hbsSkill, boolean isDoctor) {
        int level = table.medSkill().get(clampSkill(hbsSkill));
        if (isDoctor) {
            person.addSkill(SkillType.S_SURGERY, level, 0);
        }
        person.addSkill(SkillType.S_MEDTECH, level, 0);
        return level;
    }

    /**
     * Looks up the Gunnery entry for an HBS skill score (1..10).
     *
     * @param hbsGunnery HBS Gunnery score
     *
     * @return combat skill mapping entry
     */
    public SkillMapTable.CombatSkillEntry lookupGunnery(int hbsGunnery) {
        return table.gunnery().get(clampSkill(hbsGunnery));
    }

    /**
     * Looks up the Piloting entry for an HBS skill score (1..10).
     *
     * @param hbsPiloting HBS Piloting score
     *
     * @return combat skill mapping entry
     */
    public SkillMapTable.CombatSkillEntry lookupPiloting(int hbsPiloting) {
        return table.piloting().get(clampSkill(hbsPiloting));
    }

    /**
     * Looks up the Guts entry for an HBS skill score (1..10).
     *
     * @param hbsGuts HBS Guts score
     *
     * @return guts attribute/edge/toughness entry
     */
    public SkillMapTable.GutsEntry lookupGuts(int hbsGuts) {
        return table.guts().get(clampSkill(hbsGuts));
    }

    /**
     * Looks up the Tactics entry for an HBS skill score (1..10).
     *
     * @param hbsTactics HBS Tactics score
     *
     * @return tactics attribute/command entry
     */
    public SkillMapTable.TacticsEntry lookupTactics(int hbsTactics) {
        return table.tactics().get(clampSkill(hbsTactics));
    }

    private static int clampSkill(int hbsValue) {
        return Math.clamp(hbsValue, MIN_HBS_SKILL, MAX_HBS_SKILL);
    }
}
