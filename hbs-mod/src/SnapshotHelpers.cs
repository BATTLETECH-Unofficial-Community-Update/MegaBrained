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
using System.Globalization;
using System.Linq;
using System.Text;

namespace MegaBrained
{
    /// <summary>
    /// Pure-C# helper functions for snapshot normalization, stock comparison, reputation
    /// classification, pairing reconstruction, and safe filesystem naming.
    /// </summary>
    public static class SnapshotHelpers
    {
        private const float ArmorComparisonEpsilon = 0.05f;

        private static readonly HashSet<string> WindowsReservedNames = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
        {
            "CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
        };

        private static readonly HashSet<string> AerospaceTags = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
        {
            "unit_aerospace",
            "unit_fighter",
            "unit_asf",
            "unit_conventional_fighter",
            "unit_aerospace_fighter"
        };

        private static readonly HashSet<string> VehicleTags = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
        {
            "unit_vehicle",
            "unit_tank",
            "unit_wheeled",
            "unit_tracked",
            "unit_hover",
            "unit_vtol",
            "unit_naval",
            "unit_apc",
            "unit_custom_vehicle",
            "fake_vehicle_chassis",
            "unit_vehicle_playable"
        };

        /// <summary>
        /// Maps a raw HBS faction reputation value to the standard HBS reputation band name.
        /// Thresholds: Loathed &lt;= -80, Hated &lt;= -40, Disliked &lt;= -20,
        /// Indifferent -19..19, Liked &gt;= 20, Friendly &gt;= 40, Honored &gt;= 80.
        /// </summary>
        public static string ClassifyHbsReputationBand(int rawValue)
        {
            if (rawValue <= -80)
            {
                return "Loathed";
            }

            if (rawValue <= -40)
            {
                return "Hated";
            }

            if (rawValue <= -20)
            {
                return "Disliked";
            }

            if (rawValue >= 80)
            {
                return "Honored";
            }

            if (rawValue >= 40)
            {
                return "Friendly";
            }

            if (rawValue >= 20)
            {
                return "Liked";
            }

            return "Indifferent";
        }

        /// <summary>
        /// Formats normalized RGB channels (0.0..1.0) into an uppercase <c>#RRGGBB</c> hex string.
        /// </summary>
        public static string ToHexRgb(float r, float g, float b)
        {
            int ri = ClampByte(r);
            int gi = ClampByte(g);
            int bi = ClampByte(b);
            return string.Format(CultureInfo.InvariantCulture, "#{0:X2}{1:X2}{2:X2}", ri, gi, bi);
        }

        private static int ClampByte(float channel)
        {
            if (float.IsNaN(channel) || channel <= 0f)
            {
                return 0;
            }

            if (channel >= 1f)
            {
                return 255;
            }

            return (int)Math.Round(channel * 255f, MidpointRounding.AwayFromZero);
        }

        /// <summary>
        /// Converts an arbitrary callsign, company name, or user input into a portable, lowercase
        /// filesystem slug safe on Windows, macOS, and Linux.
        /// </summary>
        public static string SanitizeFileSystemSlug(string raw, string fallback = "export", int maxLength = 64)
        {
            string safeFallback = string.IsNullOrWhiteSpace(fallback) ? "export" : fallback.Trim().ToLowerInvariant();
            if (string.IsNullOrWhiteSpace(raw))
            {
                return GuardReservedName(safeFallback, safeFallback);
            }

            var sb = new StringBuilder(raw.Length);
            bool lastWasDash = false;
            foreach (char ch in raw.Trim())
            {
                if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9'))
                {
                    sb.Append(ch);
                    lastWasDash = false;
                }
                else if (ch >= 'A' && ch <= 'Z')
                {
                    sb.Append(char.ToLowerInvariant(ch));
                    lastWasDash = false;
                }
                else if (ch == '-' || ch == '_' || char.IsWhiteSpace(ch) || ch == '.' || ch == '/' || ch == '\\')
                {
                    if (sb.Length > 0 && !lastWasDash)
                    {
                        sb.Append('-');
                        lastWasDash = true;
                    }
                }
            }

            string result = sb.ToString().Trim('-');
            if (result.Length == 0)
            {
                result = safeFallback;
            }

            if (maxLength > 0 && result.Length > maxLength)
            {
                result = result.Substring(0, maxLength).Trim('-');
                if (result.Length == 0)
                {
                    result = safeFallback;
                }
            }

            return GuardReservedName(result, safeFallback);
        }

        private static string GuardReservedName(string slug, string fallback)
        {
            if (WindowsReservedNames.Contains(slug))
            {
                return slug + "-1";
            }

            return string.IsNullOrEmpty(slug) ? fallback : slug;
        }

        /// <summary>
        /// Allocates a unique <c>.png</c> filename for a pilot portrait while resolving duplicate
        /// callsigns and Windows reserved names deterministically.
        /// </summary>
        public static string BuildUniquePortraitFilename(string callsign, string guid, ISet<string> usedFilenames)
        {
            string baseSlug = SanitizeFileSystemSlug(
                !string.IsNullOrWhiteSpace(callsign) ? callsign : guid,
                fallback: "pilot",
                maxLength: 48);

            string candidate = baseSlug + ".png";
            if (usedFilenames == null)
            {
                return candidate;
            }

            if (usedFilenames.Add(candidate))
            {
                return candidate;
            }

            int suffix = 2;
            while (true)
            {
                candidate = string.Format(CultureInfo.InvariantCulture, "{0}-{1}.png", baseSlug, suffix);
                if (usedFilenames.Add(candidate))
                {
                    return candidate;
                }

                suffix++;
            }
        }

        /// <summary>
        /// Builds the default export folder name for interactive exports (e.g. <c>markhams-marauders-day-142</c>).
        /// </summary>
        public static string BuildDefaultExportFolderName(string companyName, int daysPassed, DateTime? timestampUtc = null)
        {
            string slug = SanitizeFileSystemSlug(companyName, fallback: "campaign", maxLength: 40);
            int safeDays = Math.Max(0, daysPassed);
            if (timestampUtc.HasValue)
            {
                return string.Format(
                    CultureInfo.InvariantCulture,
                    "{0}-day-{1}-{2:yyyyMMdd-HHmmss}",
                    slug,
                    safeDays,
                    timestampUtc.Value);
            }

            return string.Format(CultureInfo.InvariantCulture, "{0}-day-{1}", slug, safeDays);
        }

        /// <summary>
        /// Classifies a unit as <c>mech</c>, <c>vehicle</c>, or <c>aerospace</c> using its
        /// native source kind, tags, and definition/chassis IDs (supporting UCU vehicles and CustomUnits).
        /// </summary>
        public static string DetectUnitKind(
            bool isNativeVehicleDef,
            string defId,
            string chassisId,
            IEnumerable<string> tags)
        {
            bool hasAerospaceTag = false;
            bool hasVehicleTag = false;

            if (tags != null)
            {
                foreach (string tag in tags)
                {
                    if (string.IsNullOrWhiteSpace(tag))
                    {
                        continue;
                    }

                    if (AerospaceTags.Contains(tag))
                    {
                        hasAerospaceTag = true;
                    }
                    else if (VehicleTags.Contains(tag))
                    {
                        hasVehicleTag = true;
                    }
                }
            }

            if (hasAerospaceTag || StartsWithOrdinalIgnoreCase(defId, "fighterdef_") || StartsWithOrdinalIgnoreCase(chassisId, "fighterchassisdef_"))
            {
                return UnitEntry.KindAerospace;
            }

            if (isNativeVehicleDef
                || hasVehicleTag
                || StartsWithOrdinalIgnoreCase(defId, "vehicledef_")
                || StartsWithOrdinalIgnoreCase(chassisId, "vehiclechassisdef_"))
            {
                return UnitEntry.KindVehicle;
            }

            return UnitEntry.KindMech;
        }

        /// <summary>
        /// Compares a live unit's assigned armor and installed inventory against a stock baseline
        /// definition, returning <c>stock</c>, <c>modified</c>, or <c>unknown</c>.
        /// Combat damage (<c>currentArmor</c>, <c>currentInternalStructure</c>, <c>damageLevel</c>)
        /// does NOT cause a stock unit to be marked modified; only refit differences in assigned
        /// armor or installed components do.
        /// </summary>
        public static string CompareStockStatus(
            IReadOnlyList<UnitLocationEntry> liveLocations,
            IReadOnlyList<UnitComponentEntry> liveInventory,
            IReadOnlyList<UnitLocationEntry> stockLocations,
            IReadOnlyList<UnitComponentEntry> stockInventory)
        {
            if (stockLocations == null && stockInventory == null)
            {
                return UnitEntry.StockStatusUnknown;
            }

            if (!LocationsMatchStock(liveLocations, stockLocations))
            {
                return UnitEntry.StockStatusModified;
            }

            if (!InventoryMatchesStock(liveInventory, stockInventory))
            {
                return UnitEntry.StockStatusModified;
            }

            return UnitEntry.StockStatusStock;
        }

        private static bool LocationsMatchStock(
            IReadOnlyList<UnitLocationEntry> liveLocations,
            IReadOnlyList<UnitLocationEntry> stockLocations)
        {
            if (liveLocations == null || stockLocations == null)
            {
                return (liveLocations == null || liveLocations.Count == 0)
                    && (stockLocations == null || stockLocations.Count == 0);
            }

            var stockByLoc = new Dictionary<string, UnitLocationEntry>(StringComparer.OrdinalIgnoreCase);
            foreach (UnitLocationEntry loc in stockLocations)
            {
                if (loc != null && !string.IsNullOrEmpty(loc.Location))
                {
                    stockByLoc[loc.Location] = loc;
                }
            }

            var liveByLoc = new Dictionary<string, UnitLocationEntry>(StringComparer.OrdinalIgnoreCase);
            foreach (UnitLocationEntry loc in liveLocations)
            {
                if (loc != null && !string.IsNullOrEmpty(loc.Location))
                {
                    liveByLoc[loc.Location] = loc;
                }
            }

            if (liveByLoc.Count != stockByLoc.Count)
            {
                return false;
            }

            foreach (KeyValuePair<string, UnitLocationEntry> kvp in liveByLoc)
            {
                if (!stockByLoc.TryGetValue(kvp.Key, out UnitLocationEntry stockLoc))
                {
                    return false;
                }

                if (Math.Abs(kvp.Value.AssignedArmor - stockLoc.AssignedArmor) > ArmorComparisonEpsilon)
                {
                    return false;
                }

                float liveRear = kvp.Value.AssignedRearArmor ?? -1f;
                float stockRear = stockLoc.AssignedRearArmor ?? -1f;
                if (liveRear >= 0f || stockRear >= 0f)
                {
                    if (Math.Abs(liveRear - stockRear) > ArmorComparisonEpsilon)
                    {
                        return false;
                    }
                }
            }

            return true;
        }

        private static bool InventoryMatchesStock(
            IReadOnlyList<UnitComponentEntry> liveInventory,
            IReadOnlyList<UnitComponentEntry> stockInventory)
        {
            Dictionary<string, int> liveBag = BuildComponentMultiset(liveInventory);
            Dictionary<string, int> stockBag = BuildComponentMultiset(stockInventory);

            if (liveBag.Count != stockBag.Count)
            {
                return false;
            }

            foreach (KeyValuePair<string, int> kvp in liveBag)
            {
                if (!stockBag.TryGetValue(kvp.Key, out int stockCount) || stockCount != kvp.Value)
                {
                    return false;
                }
            }

            return true;
        }

        private static Dictionary<string, int> BuildComponentMultiset(IReadOnlyList<UnitComponentEntry> inventory)
        {
            var counts = new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase);
            if (inventory == null)
            {
                return counts;
            }

            foreach (UnitComponentEntry item in inventory)
            {
                if (item == null || string.IsNullOrWhiteSpace(item.ComponentDefId))
                {
                    continue;
                }

                string key = (item.MountedLocation ?? string.Empty).Trim() + "|" + item.ComponentDefId.Trim();
                counts.TryGetValue(key, out int existing);
                counts[key] = existing + 1;
            }

            return counts;
        }

        /// <summary>
        /// Builds <c>lastDropPairing</c> entries from HBS's parallel <c>LastUsedMechs</c> and
        /// <c>LastUsedPilots</c> lists, handling mismatched lengths, blanks, and optional roster validation.
        /// Note that HBS <c>SimGameState.SaveLastLance</c> stores <c>Pilot.Description.Id</c> in
        /// <c>LastUsedPilots</c>, so <paramref name="pilotIdToGuid"/> maps both pilot GUIDs and
        /// description IDs to the canonical exported <see cref="PersonnelEntry.Guid"/>.
        /// </summary>
        public static List<DropPairingEntry> BuildLastDropPairing(
            IReadOnlyList<string> lastUsedUnitGuids,
            IReadOnlyList<string> lastUsedPilotIds,
            ISet<string> knownUnitGuids = null,
            ISet<string> knownPilotGuids = null,
            IList<string> warnings = null,
            IReadOnlyDictionary<string, string> pilotIdToGuid = null)
        {
            var result = new List<DropPairingEntry>();
            int unitCount = lastUsedUnitGuids?.Count ?? 0;
            int pilotCount = lastUsedPilotIds?.Count ?? 0;
            int maxCount = Math.Max(unitCount, pilotCount);

            for (int i = 0; i < maxCount; i++)
            {
                string unitGuid = i < unitCount ? NormalizeGuid(lastUsedUnitGuids[i]) : null;
                string rawPilotId = i < pilotCount ? NormalizeGuid(lastUsedPilotIds[i]) : null;
                string pilotGuid = rawPilotId;

                if (unitGuid != null && knownUnitGuids != null && !knownUnitGuids.Contains(unitGuid))
                {
                    warnings?.Add($"lastDropPairing slot {i}: unit GUID '{unitGuid}' is no longer in active/readying bays; clearing unit reference.");
                    unitGuid = null;
                }

                if (pilotGuid != null)
                {
                    if (pilotIdToGuid != null)
                    {
                        if (pilotIdToGuid.TryGetValue(pilotGuid, out string canonicalGuid))
                        {
                            pilotGuid = canonicalGuid;
                        }
                        else
                        {
                            warnings?.Add($"lastDropPairing slot {i}: pilot ID '{pilotGuid}' is no longer on the active roster; clearing pilot reference.");
                            pilotGuid = null;
                        }
                    }
                    else if (knownPilotGuids != null && !knownPilotGuids.Contains(pilotGuid))
                    {
                        warnings?.Add($"lastDropPairing slot {i}: pilot GUID '{pilotGuid}' is no longer on the active roster; clearing pilot reference.");
                        pilotGuid = null;
                    }
                }

                if (unitGuid == null && pilotGuid == null)
                {
                    continue;
                }

                result.Add(new DropPairingEntry
                {
                    SlotIndex = i,
                    UnitGuid = unitGuid,
                    PilotGuid = pilotGuid
                });
            }

            return result;
        }

        /// <summary>
        /// Parses an HBS difficulty option token into an integer or boolean when unambiguous,
        /// preserving the raw string otherwise.
        /// </summary>
        public static object ParseDifficultyValue(string rawValue)
        {
            if (string.IsNullOrWhiteSpace(rawValue))
            {
                return string.Empty;
            }

            string trimmed = rawValue.Trim();
            if (int.TryParse(trimmed, NumberStyles.Integer, CultureInfo.InvariantCulture, out int intVal))
            {
                return intVal;
            }

            if (bool.TryParse(trimmed, out bool boolVal))
            {
                return boolVal;
            }

            return trimmed;
        }

        private static string NormalizeGuid(string raw)
        {
            if (string.IsNullOrWhiteSpace(raw))
            {
                return null;
            }

            string trimmed = raw.Trim();
            return trimmed.Length == 0 ? null : trimmed;
        }

        private static bool StartsWithOrdinalIgnoreCase(string value, string prefix)
        {
            return !string.IsNullOrEmpty(value) && value.StartsWith(prefix, StringComparison.OrdinalIgnoreCase);
        }
    }
}
