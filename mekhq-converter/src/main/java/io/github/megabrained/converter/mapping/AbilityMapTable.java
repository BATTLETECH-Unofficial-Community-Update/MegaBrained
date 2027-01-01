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
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.annotation.Nullable;

/**
 * Data-driven HBS ability and trait mapping table loaded from {@code maps/abilities.json}.
 *
 * @param abilities    exact mapping rules keyed by HBS ability or trait definition ID
 * @param skipPrefixes ID prefixes that are intentionally skipped as base-skill stat scaling
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AbilityMapTable(
      Map<String, AbilityRule> abilities,
      @Nullable List<String> skipPrefixes) {

    public AbilityMapTable {
        abilities = (abilities == null) ? Map.of() : Map.copyOf(abilities);
        skipPrefixes = (skipPrefixes == null) ? List.of() : List.copyOf(skipPrefixes);
    }

    /**
     * Rule describing how an HBS ability or trait translates to a MekHQ SPA.
     *
     * @param policy      {@code "map"} or {@code "skip"}
     * @param hbsName     human-readable HBS ability display name
     * @param spaKey      MekHQ {@code defaultspa.xml} lookup name, or {@code null} when skipped
     * @param optionGroup {@code PilotOptions} group key, or {@code null} (defaults to {@code lvl3Advantages})
     * @param choiceValue optional value for choice-type SPAs (e.g. {@code range_master}), or {@code null}
     * @param rationale   explanation logged in the translation report
     * @param passive     optional flag indicating whether a {@code "skip"} rule represents a stat-scaling or universal
     *                    passive trait that should be summarized once in the report (defaults to {@code true})
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AbilityRule(
          String policy,
          @Nullable String hbsName,
          @Nullable String spaKey,
          @Nullable String optionGroup,
          @Nullable String choiceValue,
          @Nullable String rationale,
          @Nullable Boolean passive) {

        public boolean isPassiveSkip() {
            return (passive == null) || passive;
        }
    }
}
