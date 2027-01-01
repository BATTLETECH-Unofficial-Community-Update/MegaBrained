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
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.annotation.Nullable;

/**
 * Source runtime, save, difficulty, and mod-list metadata from an HBS BattleTech export.
 *
 * @param gameVersion     game version string, or {@code null}
 * @param runtimeKind     runtime flavor ({@code "retail"}, {@code "ucu7"}, or {@code "unknown"})
 * @param exporterVersion MegaBrained exporter version string
 * @param simGameMode     SimGame mode (e.g., {@code "CAREER"} or {@code "KAMEA_CAMPAIGN"})
 * @param instanceGuid    campaign instance GUID, or {@code null}
 * @param saveName        save display name, or {@code null}
 * @param difficulty      difficulty snapshot, or {@code null}
 * @param mods            active ModTek mods
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SourceInfo(
      @Nullable String gameVersion,
      @Nullable String runtimeKind,
      @Nullable String exporterVersion,
      @Nullable String simGameMode,
      @Nullable String instanceGuid,
      @Nullable String saveName,
      @Nullable DifficultyInfo difficulty,
      @Nullable List<ModEntry> mods) {

    public SourceInfo {
        mods = (mods == null) ? List.of() : List.copyOf(mods);
    }

    /**
     * Difficulty settings snapshot from HBS BattleTech.
     *
     * @param isIronman whether ironman mode is enabled
     * @param settings  key-value difficulty settings
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DifficultyInfo(boolean isIronman, @Nullable Map<String, Object> settings) {
        public DifficultyInfo {
            settings = (settings == null) ? Map.of() : Map.copyOf(settings);
        }
    }

    /**
     * Active mod entry recorded by the exporter.
     *
     * @param name    mod name
     * @param version mod version, or {@code null}
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ModEntry(String name, @Nullable String version) {
    }
}
