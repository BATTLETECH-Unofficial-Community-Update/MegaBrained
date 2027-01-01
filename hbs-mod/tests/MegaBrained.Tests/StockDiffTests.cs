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

using System.Collections.Generic;
using Xunit;

namespace MegaBrained.Tests
{
    public sealed class StockDiffTests
    {
        private static List<UnitLocationEntry> CreateSampleLocations(float ctFront = 115f, float ctRear = 40f, float currentArmor = 115f)
        {
            return new List<UnitLocationEntry>
            {
                new UnitLocationEntry
                {
                    Location = "Head",
                    AssignedArmor = 45f,
                    CurrentArmor = 45f,
                    AssignedRearArmor = -1f,
                    CurrentRearArmor = -1f,
                    CurrentInternalStructure = 16f
                },
                new UnitLocationEntry
                {
                    Location = "CenterTorso",
                    AssignedArmor = ctFront,
                    CurrentArmor = currentArmor,
                    AssignedRearArmor = ctRear,
                    CurrentRearArmor = ctRear,
                    CurrentInternalStructure = 90f
                }
            };
        }

        private static List<UnitComponentEntry> CreateSampleInventory()
        {
            return new List<UnitComponentEntry>
            {
                new UnitComponentEntry
                {
                    ComponentDefId = "Weapon_Autocannon_AC5_0-STOCK",
                    MountedLocation = "LeftTorso",
                    DamageLevel = "Functional"
                },
                new UnitComponentEntry
                {
                    ComponentDefId = "Weapon_Laser_MediumLaser_0-STOCK",
                    MountedLocation = "RightArm",
                    DamageLevel = "Functional"
                }
            };
        }

        [Fact]
        public void CompareStockStatus_ReturnsUnknownWhenStockBaselineMissing()
        {
            string status = SnapshotHelpers.CompareStockStatus(
                CreateSampleLocations(),
                CreateSampleInventory(),
                null,
                null);

            Assert.Equal(UnitEntry.StockStatusUnknown, status);
        }

        [Fact]
        public void CompareStockStatus_ReturnsStockWhenCombatDamagedButNotRefitted()
        {
            List<UnitLocationEntry> damagedLive = CreateSampleLocations(ctFront: 115f, ctRear: 40f, currentArmor: 20f);
            List<UnitComponentEntry> damagedInv = CreateSampleInventory();
            damagedInv[0].DamageLevel = "Destroyed";

            string status = SnapshotHelpers.CompareStockStatus(
                damagedLive,
                damagedInv,
                CreateSampleLocations(),
                CreateSampleInventory());

            Assert.Equal(UnitEntry.StockStatusStock, status);
        }

        [Fact]
        public void CompareStockStatus_IgnoresInventoryOrder()
        {
            List<UnitComponentEntry> reordered = CreateSampleInventory();
            reordered.Reverse();

            string status = SnapshotHelpers.CompareStockStatus(
                CreateSampleLocations(),
                reordered,
                CreateSampleLocations(),
                CreateSampleInventory());

            Assert.Equal(UnitEntry.StockStatusStock, status);
        }

        [Fact]
        public void CompareStockStatus_DetectsAssignedArmorChange()
        {
            string frontChanged = SnapshotHelpers.CompareStockStatus(
                CreateSampleLocations(ctFront: 120f, ctRear: 40f),
                CreateSampleInventory(),
                CreateSampleLocations(ctFront: 115f, ctRear: 40f),
                CreateSampleInventory());

            string rearChanged = SnapshotHelpers.CompareStockStatus(
                CreateSampleLocations(ctFront: 115f, ctRear: 30f),
                CreateSampleInventory(),
                CreateSampleLocations(ctFront: 115f, ctRear: 40f),
                CreateSampleInventory());

            Assert.Equal(UnitEntry.StockStatusModified, frontChanged);
            Assert.Equal(UnitEntry.StockStatusModified, rearChanged);
        }

        [Fact]
        public void CompareStockStatus_DetectsWeaponSwapAndLocationMove()
        {
            List<UnitComponentEntry> swapped = CreateSampleInventory();
            swapped[1].ComponentDefId = "Weapon_Laser_LargeLaser_0-STOCK";

            List<UnitComponentEntry> moved = CreateSampleInventory();
            moved[1].MountedLocation = "LeftArm";

            Assert.Equal(
                UnitEntry.StockStatusModified,
                SnapshotHelpers.CompareStockStatus(CreateSampleLocations(), swapped, CreateSampleLocations(), CreateSampleInventory()));

            Assert.Equal(
                UnitEntry.StockStatusModified,
                SnapshotHelpers.CompareStockStatus(CreateSampleLocations(), moved, CreateSampleLocations(), CreateSampleInventory()));
        }

        [Theory]
        [InlineData(false, "mechdef_atlas_AS7-D", "chassisdef_atlas_AS7-D", new[] { "unit_mech", "unit_assault" }, "mech")]
        [InlineData(true, "vehicledef_BULLDOG", "vehiclechassisdef_BULLDOG", new[] { "unit_vehicle" }, "vehicle")]
        [InlineData(false, "mechdef_customunits_manticore", "chassisdef_manticore", new[] { "unit_vehicle", "unit_tracked" }, "vehicle")]
        [InlineData(false, "vehicledef_DEMOLISHER", "vehiclechassisdef_DEMOLISHER", new string[0], "vehicle")]
        [InlineData(true, "vehicledef_shilone", "vehiclechassisdef_shilone", new[] { "unit_fighter" }, "aerospace")]
        [InlineData(false, "mechdef_sabre_SB-27", "chassisdef_sabre_SB-27", new[] { "unit_aerospace" }, "aerospace")]
        public void DetectUnitKind_ClassifiesMechsVehiclesCustomUnitsAndAerospace(
            bool isNativeVehicle,
            string defId,
            string chassisId,
            string[] tags,
            string expectedKind)
        {
            Assert.Equal(expectedKind, SnapshotHelpers.DetectUnitKind(isNativeVehicle, defId, chassisId, tags));
        }
    }
}
