/*
 * Copyright (C) 2026-2027 MegaBrained Contributors
 *
 * This file is part of MegaBrained.
 *
 * MegaBrained is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * MegaBrained is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with MegaBrained. If not, see <https://www.gnu.org/licenses/>.
 *
 * MegaBrained is an unofficial community tool for BATTLETECH (Harebrained Schemes /
 * Paradox Interactive) created under Microsoft's "Game Content Usage Rules"
 * (https://www.xbox.com/en-US/developers/rules) and is not affiliated with or endorsed
 * by Microsoft Corporation, The Topps Company, Inc., Catalyst Game Labs,
 * Harebrained Schemes, or Paradox Interactive.
 */

using System;
using System.Collections.Generic;
using Xunit;

namespace MegaBrained.Tests
{
    public sealed class FilenameSanitizerTests
    {
        [Theory]
        [InlineData("Markham's Marauders", "markhams-marauders")]
        [InlineData("  Mad Dog / #42!  ", "mad-dog-42")]
        [InlineData("a..b___c---d", "a-b-c-d")]
        [InlineData("???", "export")]
        [InlineData("", "export")]
        [InlineData(null, "export")]
        public void SanitizeFileSystemSlug_StripsUnsafeCharactersAndNormalizes(string input, string expected)
        {
            Assert.Equal(expected, SnapshotHelpers.SanitizeFileSystemSlug(input));
        }

        [Theory]
        [InlineData("CON", "con-1")]
        [InlineData("prn", "prn-1")]
        [InlineData("AUX", "aux-1")]
        [InlineData("NUL", "nul-1")]
        [InlineData("COM1", "com1-1")]
        [InlineData("LPT9", "lpt9-1")]
        public void SanitizeFileSystemSlug_GuardsWindowsReservedDeviceNames(string input, string expected)
        {
            Assert.Equal(expected, SnapshotHelpers.SanitizeFileSystemSlug(input, "pilot"));
        }

        [Fact]
        public void BuildUniquePortraitFilename_DeduplicatesIdenticalCallsigns()
        {
            var used = new HashSet<string>(StringComparer.OrdinalIgnoreCase);

            string first = SnapshotHelpers.BuildUniquePortraitFilename("Glitch", "guid-1", used);
            string second = SnapshotHelpers.BuildUniquePortraitFilename("GLITCH", "guid-2", used);
            string third = SnapshotHelpers.BuildUniquePortraitFilename("Glitch!", "guid-3", used);
            string reserved = SnapshotHelpers.BuildUniquePortraitFilename("CON", "guid-4", used);
            string blankCallsign = SnapshotHelpers.BuildUniquePortraitFilename("  ", "pilot-guid-5", used);

            Assert.Equal("glitch.png", first);
            Assert.Equal("glitch-2.png", second);
            Assert.Equal("glitch-3.png", third);
            Assert.Equal("con-1.png", reserved);
            Assert.Equal("pilot-guid-5.png", blankCallsign);
        }

        [Fact]
        public void BuildDefaultExportFolderName_FormatsCompanyAndDay()
        {
            string name = SnapshotHelpers.BuildDefaultExportFolderName("Markham's Marauders", 142);
            Assert.Equal("markhams-marauders-day-142", name);

            string withTs = SnapshotHelpers.BuildDefaultExportFolderName(
                "Wolf's Dragoons",
                -5,
                new DateTime(2027, 1, 1, 4, 30, 15, DateTimeKind.Utc));
            Assert.Equal("wolfs-dragoons-day-0-20270101-043015", withTs);
        }
    }
}
