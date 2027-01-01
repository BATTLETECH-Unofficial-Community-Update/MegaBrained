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

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Data-driven skill and attribute conversion table loaded from {@code maps/skills.json}.
 *
 * @param skillNames  canonical MekHQ skill type names
 * @param baseTargets MekHQ base target numbers per skill
 * @param gunnery     HBS Gunnery 1..10 mapping
 * @param piloting    HBS Piloting 1..10 mapping
 * @param guts        HBS Guts 1..10 ATOW attribute / Edge / Toughness mapping
 * @param tactics     HBS Tactics 1..10 ATOW attribute / Tactics / Leadership mapping
 * @param techSkill   HBS tech skill 1..10 to MekHQ Tech/Mek level mapping
 * @param medSkill    HBS medical skill 1..10 to MekHQ Surgery/MedTech level mapping
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SkillMapTable(
      Map<String, String> skillNames,
      Map<String, Integer> baseTargets,
      Map<Integer, CombatSkillEntry> gunnery,
      Map<Integer, CombatSkillEntry> piloting,
      Map<Integer, GutsEntry> guts,
      Map<Integer, TacticsEntry> tactics,
      Map<Integer, Integer> techSkill,
      Map<Integer, Integer> medSkill) {

    /**
     * Tabletop target number and MekHQ skill level for a single HBS skill rank.
     *
     * @param tabletopTarget target number (e.g., 4 for Regular Gunnery)
     * @param mekhqLevel     MekHQ level ({@code baseTarget - tabletopTarget})
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CombatSkillEntry(int tabletopTarget, int mekhqLevel) {
    }

    /**
     * ATOW attributes, Edge, and Toughness derived from HBS Guts.
     *
     * @param body      ATOW Body attribute (3..7)
     * @param willpower ATOW Willpower attribute (3..7)
     * @param edge      Edge score (1..4)
     * @param toughness Toughness modifier (0..2)
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GutsEntry(int body, int willpower, int edge, int toughness) {
    }

    /**
     * ATOW attributes and command skills derived from HBS Tactics.
     *
     * @param intelligence    ATOW Intelligence attribute (3..7)
     * @param willpower       ATOW Willpower attribute (3..7)
     * @param tacticsLevel    MekHQ Tactics/Any level
     * @param leadershipLevel MekHQ Leadership level
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TacticsEntry(int intelligence, int willpower, int tacticsLevel, int leadershipLevel) {
    }
}
