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
package io.github.megabrained.converter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import io.github.megabrained.converter.model.PilotInfo;
import io.github.megabrained.converter.portrait.PortraitStager;
import io.github.megabrained.converter.report.TranslationReport;
import mekhq.campaign.personnel.Person;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests portrait file staging into MekHQ's Dec 2026 {@code userdata/data/images/portraits/<campaign-slug>/} layout.
 */
class PortraitStagerTest {

    @Test
    void stagePortrait_copiesToOutputAndUserDirAndSetsMekHqCategory(@TempDir Path tempDir) throws Exception {
        Path exportDir = tempDir.resolve("export");
        Path portraitsSrcDir = exportDir.resolve("portraits");
        Files.createDirectories(portraitsSrcDir);
        Path pngFile = portraitsSrcDir.resolve("pilot cmdr 01.png");
        Files.write(pngFile, new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A });

        Path outUserData = tempDir.resolve("out").resolve("userdata");
        Path extUserDir = tempDir.resolve("megamek-user");

        PortraitStager stager = new PortraitStager(exportDir, outUserData, extUserDir, "markhams-marauders");
        Person person = new Person("Elena", "Markham", null, "MERC");
        PilotInfo pilot = new PilotInfo(
              "pilot-cmdr-001", "cmdr", true, false, "Elena", "Markham", "Vanguard", "Female",
              "Davion", 33, "Bio", 0, 6, 0, 6, 5, 0, 5, 6, 0, 6, 8, 0, 8,
              0, 0, 0, 4, 0, false, 0, 0, 0, List.of(), List.of(),
              new PilotInfo.PortraitInfo("icon", "preset", "portraits/pilot cmdr 01.png", "rendered", null));

        TranslationReport report = new TranslationReport();
        stager.stagePortrait(person, pilot, report);

        assertEquals("markhams-marauders/", person.getPortrait().getCategory());
        assertEquals("pilot_cmdr_01.png", person.getPortrait().getFilename());

        assertTrue(Files.isRegularFile(outUserData.resolve("data/images/portraits/markhams-marauders/pilot_cmdr_01.png")));
        assertTrue(Files.isRegularFile(extUserDir.resolve("data/images/portraits/markhams-marauders/pilot_cmdr_01.png")));
        assertEquals(1, report.getPortraits().size());
        assertEquals("staged", report.getPortraits().getFirst().status());
    }
}
