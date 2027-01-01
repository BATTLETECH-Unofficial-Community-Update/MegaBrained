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

using Xunit;

namespace MegaBrained.Tests
{
    public sealed class ReputationBandTests
    {
        [Theory]
        [InlineData(-100, "Loathed")]
        [InlineData(-81, "Loathed")]
        [InlineData(-80, "Loathed")]
        [InlineData(-79, "Hated")]
        [InlineData(-41, "Hated")]
        [InlineData(-40, "Hated")]
        [InlineData(-39, "Disliked")]
        [InlineData(-21, "Disliked")]
        [InlineData(-20, "Disliked")]
        [InlineData(-19, "Indifferent")]
        [InlineData(-1, "Indifferent")]
        [InlineData(0, "Indifferent")]
        [InlineData(1, "Indifferent")]
        [InlineData(19, "Indifferent")]
        [InlineData(20, "Liked")]
        [InlineData(21, "Liked")]
        [InlineData(39, "Liked")]
        [InlineData(40, "Friendly")]
        [InlineData(41, "Friendly")]
        [InlineData(79, "Friendly")]
        [InlineData(80, "Honored")]
        [InlineData(81, "Honored")]
        [InlineData(100, "Honored")]
        public void ClassifyHbsReputationBand_HandlesAllBoundaryValues(int rawValue, string expectedBand)
        {
            Assert.Equal(expectedBand, SnapshotHelpers.ClassifyHbsReputationBand(rawValue));
        }
    }
}
