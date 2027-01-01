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
package io.github.megabrained.converter.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.annotation.Nullable;

/**
 * Pilot / MekWarrior entry from an HBS BattleTech export.
 *
 * @param guid              stable HBS pilot GUID
 * @param descriptionId     pilot description def ID
 * @param isCommander       {@code true} if this is the player commander
 * @param isDeceased        {@code true} if this pilot is in the memorial wall / graveyard
 * @param firstName         given name, or {@code null}
 * @param lastName          surname, or {@code null}
 * @param callsign          callsign
 * @param gender            gender string, or {@code null}
 * @param factionId         origin faction ID, or {@code null}
 * @param age               pilot age in years, or {@code null}
 * @param biography         biography text, or {@code null}
 * @param dateOfHireDay     campaign day offset of hire, or {@code null}
 * @param effectiveGunnery  effective Gunnery stat (1..10)
 * @param effectivePiloting effective Piloting stat (1..10)
 * @param effectiveGuts     effective Guts stat (1..10)
 * @param effectiveTactics  effective Tactics stat (1..10)
 * @param experienceUnspent unspent XP in HBS
 * @param injuries          current injury hits
 * @param meksKilled        number of BattleMeks destroyed
 * @param othersKilled      number of non-Mek units destroyed
 * @param abilityDefNames   unlocked ability and trait def IDs
 * @param pilotTags         HBS pilot tags
 * @param portrait          rendered portrait metadata, or {@code null}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PilotInfo(
      String guid,
      @Nullable String descriptionId,
      boolean isCommander,
      boolean isDeceased,
      @Nullable String firstName,
      @Nullable String lastName,
      String callsign,
      @Nullable String gender,
      @Nullable String factionId,
      @Nullable Integer age,
      @Nullable String biography,
      @Nullable Integer dateOfHireDay,
      int effectiveGunnery,
      int effectivePiloting,
      int effectiveGuts,
      int effectiveTactics,
      int experienceUnspent,
      int injuries,
      // CHECKSTYLE IGNORE ForbiddenWords FOR 1 LINES
      @JsonProperty("mechsKilled") int meksKilled,
      int othersKilled,
      @Nullable List<String> abilityDefNames,
      @Nullable List<String> pilotTags,
      @Nullable PortraitInfo portrait) {

    public PilotInfo {
        abilityDefNames = (abilityDefNames == null) ? List.of() : List.copyOf(abilityDefNames);
        pilotTags = (pilotTags == null) ? List.of() : List.copyOf(pilotTags);
    }

    /**
     * Portrait metadata captured by the in-game exporter.
     *
     * @param renderedFile       relative path to rendered PNG file, or {@code null}
     * @param renderStatus       render status ({@code "rendered"}, {@code "sprite_fallback"}, or {@code "unavailable"})
     * @param renderError        error detail if rendering failed, or {@code null}
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PortraitInfo(
          @Nullable String renderedFile,
          @Nullable String renderStatus,
          @Nullable String renderError) {
    }
}
