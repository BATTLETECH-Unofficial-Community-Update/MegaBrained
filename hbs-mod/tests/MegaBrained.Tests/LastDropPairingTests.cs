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
    public sealed class LastDropPairingTests
    {
        private static List<DropPairingEntry> Pair(string[] units, string[] pilots)
        {
            var knownUnits = new HashSet<string> { "u-1", "u-2", "u-3", "u-4" };
            var knownPilots = new Dictionary<string, string>
            {
                ["p-1"] = "p-1", ["p-2"] = "p-2", ["p-3"] = "p-3", ["p-4"] = "p-4"
            };
            var warnings = new List<string>();
            List<DropPairingEntry> pairs = SnapshotHelpers.BuildLastDropPairing(units, pilots, knownUnits, knownPilots, warnings);
            Assert.Empty(warnings);
            return pairs;
        }

        [Fact]
        public void BuildLastDropPairing_PairsMatchingSlotsAndPreservesOrder()
        {
            var units = new[] { "u-1", "u-2", "u-3", "u-4" };
            var pilots = new[] { "p-1", "p-2", "p-3", "p-4" };

            List<DropPairingEntry> pairs = Pair(units, pilots);

            Assert.Equal(4, pairs.Count);
            for (int i = 0; i < 4; i++)
            {
                Assert.Equal(i, pairs[i].SlotIndex);
                Assert.Equal($"u-{i + 1}", pairs[i].UnitGuid);
                Assert.Equal($"p-{i + 1}", pairs[i].PilotGuid);
            }
        }

        [Fact]
        public void BuildLastDropPairing_HandlesMismatchedLengthsAndSkipsEmptySlots()
        {
            var units = new[] { "u-1", "", "u-3" };
            var pilots = new[] { "p-1", "   ", null, "p-4" };

            List<DropPairingEntry> pairs = Pair(units, pilots);

            Assert.Equal(3, pairs.Count);
            Assert.Equal(0, pairs[0].SlotIndex);
            Assert.Equal("u-1", pairs[0].UnitGuid);
            Assert.Equal("p-1", pairs[0].PilotGuid);

            Assert.Equal(2, pairs[1].SlotIndex);
            Assert.Equal("u-3", pairs[1].UnitGuid);
            Assert.Null(pairs[1].PilotGuid);

            Assert.Equal(3, pairs[2].SlotIndex);
            Assert.Null(pairs[2].UnitGuid);
            Assert.Equal("p-4", pairs[2].PilotGuid);
        }

        [Fact]
        public void BuildLastDropPairing_ClearsMissingGuidsAndRecordsWarnings()
        {
            var units = new[] { "u-1", "u-scrapped", "u-gone" };
            var pilots = new[] { "p-1", "p-2", "p-kia" };
            var knownUnits = new HashSet<string>(StringComparer.Ordinal) { "u-1" };
            var knownPilots = new Dictionary<string, string> { ["p-1"] = "p-1", ["p-2"] = "p-2" };
            var warnings = new List<string>();

            List<DropPairingEntry> pairs = SnapshotHelpers.BuildLastDropPairing(
                units,
                pilots,
                knownUnits,
                knownPilots,
                warnings);

            Assert.Equal(2, pairs.Count);
            Assert.Equal("u-1", pairs[0].UnitGuid);
            Assert.Equal("p-1", pairs[0].PilotGuid);

            Assert.Equal(1, pairs[1].SlotIndex);
            Assert.Null(pairs[1].UnitGuid);
            Assert.Equal("p-2", pairs[1].PilotGuid);

            // Slot 2 had both unit and pilot missing -> dropped from pairings, both warned.
            Assert.Equal(3, warnings.Count);
        }

        [Fact]
        public void BuildLastDropPairing_ResolvesPilotDescriptionIdToCanonicalGuid()
        {
            // Mirrors HBS SimGameState.SaveLastLance: LastUsedMechs stores unit GUIDs while
            // LastUsedPilots stores PilotDef.Description.Id (e.g. "PilotGen_SGRef_1").
            var units = new[] { "SGRef_105", "SGRef_103", "SGRef_104" };
            var pilots = new[] { "commander", "PilotGen_SGRef_1", "PilotGen_SGRef_3" };
            var knownUnits = new HashSet<string>(StringComparer.Ordinal) { "SGRef_105", "SGRef_103", "SGRef_104" };
            var pilotIdToGuid = new Dictionary<string, string>(StringComparer.Ordinal)
            {
                ["commander"] = "commander",
                ["SGRef_2"] = "SGRef_2",
                ["PilotGen_SGRef_1"] = "SGRef_2",
                ["SGRef_4"] = "SGRef_4",
                ["PilotGen_SGRef_3"] = "SGRef_4"
            };
            var warnings = new List<string>();

            List<DropPairingEntry> pairs = SnapshotHelpers.BuildLastDropPairing(
                units,
                pilots,
                knownUnits,
                pilotIdToGuid,
                warnings);

            Assert.Empty(warnings);
            Assert.Equal(3, pairs.Count);
            Assert.Equal("commander", pairs[0].PilotGuid);
            Assert.Equal("SGRef_2", pairs[1].PilotGuid);
            Assert.Equal("SGRef_4", pairs[2].PilotGuid);
        }

        [Fact]
        public void BuildLastDropPairing_HandlesNullInputsSafely()
        {
            List<DropPairingEntry> pairs = Pair(null, null);
            Assert.Empty(pairs);
        }
    }
}
