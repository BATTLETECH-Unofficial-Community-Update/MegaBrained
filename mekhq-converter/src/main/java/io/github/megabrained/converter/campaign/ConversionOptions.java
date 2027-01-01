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
package io.github.megabrained.converter.campaign;

import java.nio.file.Path;
import java.util.Objects;

import jakarta.annotation.Nullable;

/**
 * Immutable options controlling an HBS-to-MekHQ campaign conversion run.
 *
 * @param inputFile       path to {@code hbs-export.json}
 * @param mekhqDir        path to the MekHQ installation directory
 * @param outputDir       destination directory for {@code .cpnx.gz}, {@code userdata/}, and reports
 * @param userDir         optional MegaMek user data directory to copy portraits and custom MTFs into, or {@code null}
 * @param mapsDir         optional directory containing JSON mapping overrides, or {@code null}
 * @param includeDeceased  {@code true} to include memorial-wall (deceased) pilots as KIA personnel
 * @param verify           {@code true} to run headless {@code CampaignFactory} reload verification
 * @param fillSupportStaff {@code true} to run MekHQ's built-in {@code MultiCrewAssembler} and
 *                         {@code SupportPersonnelGenerator} to fill missing ship/vehicle crew and company support staff
 */
public record ConversionOptions(
      Path inputFile,
      Path mekhqDir,
      Path outputDir,
      @Nullable Path userDir,
      @Nullable Path mapsDir,
      boolean includeDeceased,
      boolean verify,
      boolean fillSupportStaff) {

    public ConversionOptions {
        inputFile = Objects.requireNonNull(inputFile, "inputFile").toAbsolutePath().normalize();
        mekhqDir = Objects.requireNonNull(mekhqDir, "mekhqDir").toAbsolutePath().normalize();
        outputDir = Objects.requireNonNull(outputDir, "outputDir").toAbsolutePath().normalize();
        userDir = (userDir == null) ? null : userDir.toAbsolutePath().normalize();
        mapsDir = (mapsDir == null) ? null : mapsDir.toAbsolutePath().normalize();
    }
}
