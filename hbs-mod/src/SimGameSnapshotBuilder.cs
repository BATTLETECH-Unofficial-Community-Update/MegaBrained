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
using System.Collections;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using System.Reflection;
using BattleTech;
using BattleTech.Data;
using BattleTech.Portraits;
using BattleTech.Rendering.MechCustomization;
using BattleTech.Save;
using UnityEngine;

namespace MegaBrained
{
    /// <summary>
    /// Pairs an exported <see cref="PersonnelEntry"/> with its <see cref="PilotDef"/> so
    /// <see cref="PortraitExporter"/> can render portraits without re-querying <see cref="SimGameState"/>.
    /// </summary>
    internal sealed class PortraitCaptureTarget
    {
        public PersonnelEntry Entry { get; set; }

        public PilotDef PilotDef { get; set; }
    }

    internal sealed class SnapshotBuildResult
    {
        public HbsExportSnapshot Snapshot { get; set; }

        public List<PortraitCaptureTarget> PortraitTargets { get; set; } = new List<PortraitCaptureTarget>();
    }

    /// <summary>
    /// Read-only extractor converting a live <see cref="SimGameState"/> into an <c>hbs-export/v1</c>
    /// <see cref="HbsExportSnapshot"/>. Uses reflection for UCU Unity 7 extensions and private HBS fields
    /// so the same code runs cleanly on both Retail 1.9.1 and UCU Unity 7.
    /// </summary>
    internal static class SimGameSnapshotBuilder
    {
        private const BindingFlags AnyInstance = BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic;
        private const BindingFlags AnyStatic = BindingFlags.Static | BindingFlags.Public | BindingFlags.NonPublic;
        private const string ReputationPrefix = "Reputation.";

        private static readonly ChassisLocations[] StandardMechLocations =
        {
            ChassisLocations.Head,
            ChassisLocations.CenterTorso,
            ChassisLocations.LeftTorso,
            ChassisLocations.RightTorso,
            ChassisLocations.LeftArm,
            ChassisLocations.RightArm,
            ChassisLocations.LeftLeg,
            ChassisLocations.RightLeg
        };

        private static readonly VehicleChassisLocations[] StandardVehicleLocations =
        {
            VehicleChassisLocations.Front,
            VehicleChassisLocations.Left,
            VehicleChassisLocations.Right,
            VehicleChassisLocations.Rear,
            VehicleChassisLocations.Turret
        };

        // Cached reflection handles (null on Retail 1.9.1 for UCU-only members).
        private static readonly FieldInfo ActiveVehiclesField = typeof(SimGameState).GetField("ActiveVehicles", AnyInstance);
        private static readonly FieldInfo ReadyingVehiclesField = typeof(SimGameState).GetField("ReadyingVehicles", AnyInstance);
        private static readonly PropertyInfo CurDropshipDefProp = typeof(SimGameState).GetProperty("CurDropshipDef", AnyInstance);
        private static readonly PropertyInfo ShipLoanMonthsProp = typeof(SimGameState).GetProperty("ShipLoanMonths", AnyInstance);
        private static readonly PropertyInfo ShipLoanPaymentProp = typeof(SimGameState).GetProperty("ShipLoanPayment", AnyInstance);
        private static readonly FieldInfo LastUsedMechsField = typeof(SimGameState).GetField("LastUsedMechs", AnyInstance);
        private static readonly FieldInfo LastUsedPilotsField = typeof(SimGameState).GetField("LastUsedPilots", AnyInstance);
        private static readonly FieldInfo VisitedStarSystemsField = typeof(SimGameState).GetField("VisitedStarSystems", AnyInstance);
        private static readonly FieldInfo SimSaveField = typeof(SimGameState).GetField("save", AnyInstance);
        private static readonly FieldInfo PilotDefPortraitSettingsIdField = typeof(PilotDef).GetField("portraitSettingsID", AnyInstance);
        private static readonly PropertyInfo VersionInfoPortVersionProp = typeof(VersionInfo).GetProperty("PortVersion", AnyStatic);

        public static SnapshotBuildResult Build(SimGameState sim, ModSettings settings)
        {
            if (sim == null)
            {
                throw new ArgumentNullException(nameof(sim));
            }

            settings ??= new ModSettings();

            var snapshot = new HbsExportSnapshot
            {
                SchemaVersion = HbsExportSnapshot.CurrentSchemaVersion,
                ExportedAtUtc = DateTime.UtcNow.ToString("yyyy-MM-ddTHH:mm:ssZ", CultureInfo.InvariantCulture)
            };

            var result = new SnapshotBuildResult { Snapshot = snapshot };
            List<string> warnings = snapshot.Warnings;

            snapshot.Source = BuildSourceInfo(sim, warnings);
            snapshot.Company = BuildCompanyInfo(sim, warnings);
            snapshot.Location = BuildLocationInfo(sim);
            snapshot.Ship = BuildShipInfo(sim);
            snapshot.Reputation = BuildReputation(sim, warnings);
            snapshot.Personnel = BuildPersonnel(sim, settings, result.PortraitTargets, warnings);
            snapshot.Techs = BuildTechs(sim);
            snapshot.Units = BuildUnits(sim, warnings);
            snapshot.LastDropPairing = BuildLastDropPairing(sim, snapshot.Units, snapshot.Personnel, warnings);

            return result;
        }

        private static SourceInfo BuildSourceInfo(SimGameState sim, List<string> warnings)
        {
            bool isUcu7 = ActiveVehiclesField != null;
            string runtimeKind = isUcu7 ? "ucu7" : "retail";

            var source = new SourceInfo
            {
                GameVersion = ResolveGameVersion(isUcu7),
                RuntimeKind = runtimeKind,
                ExporterVersion = ModEntry.ModVersion,
                SimGameMode = sim.SimGameMode.ToString(),
                InstanceGuid = sim.InstanceGUID,
                SaveName = ReadSaveName(sim),
                Difficulty = BuildDifficultyInfo(sim, warnings),
                Mods = CollectLoadedMods(warnings)
            };

            return source;
        }

        private static string ResolveGameVersion(bool isUcu7)
        {
            try
            {
                if (isUcu7 && VersionInfoPortVersionProp != null)
                {
                    string portVersion = VersionInfoPortVersionProp.GetValue(null, null) as string;
                    if (!string.IsNullOrWhiteSpace(portVersion))
                    {
                        string buildNum = VersionInfo.BuildNumber;
                        if (!string.IsNullOrWhiteSpace(buildNum))
                        {
                            return $"UCU-{portVersion}-{buildNum}";
                        }

                        return $"UCU-{portVersion}";
                    }
                }

                string release = VersionInfo.GetReleaseVersion();
                if (!string.IsNullOrWhiteSpace(release))
                {
                    return release;
                }
            }
            catch
            {
                // Fall back to Application.version below.
            }

            try
            {
                return Application.version;
            }
            catch
            {
                return null;
            }
        }

        private static string ReadSaveName(SimGameState sim)
        {
            try
            {
                if (SimSaveField?.GetValue(sim) is GameInstanceSave save && !string.IsNullOrWhiteSpace(save.SaveNameOverride))
                {
                    return save.SaveNameOverride.Trim();
                }
            }
            catch
            {
                // Save name is optional metadata.
            }

            return null;
        }

        private static DifficultyInfo BuildDifficultyInfo(SimGameState sim, List<string> warnings)
        {
            var info = new DifficultyInfo();

            try
            {
                info.IsIronman = sim.Constants?.Story != null && sim.IsIronmanCampaign;
            }
            catch
            {
                info.IsIronman = false;
            }

            try
            {
                SimGameDifficulty diff = sim.DifficultySettings;
                if (diff != null && diff.Initialized)
                {
                    List<SimGameDifficulty.DifficultySetting> settingsList = diff.GetSettings();
                    if (settingsList != null)
                    {
                        foreach (SimGameDifficulty.DifficultySetting setting in settingsList)
                        {
                            if (setting == null || string.IsNullOrEmpty(setting.ID) || setting.Options == null || setting.Options.Count == 0)
                            {
                                continue;
                            }

                            int idx = diff.GetCurSettingIndex(setting.ID);
                            if (idx < 0 || idx >= setting.Options.Count)
                            {
                                continue;
                            }

                            SimGameDifficulty.DifficultyOption option = setting.Options[idx];
                            if (option == null)
                            {
                                continue;
                            }

                            string rawValue = !string.IsNullOrWhiteSpace(option.ID) ? option.ID : option.Name;
                            info.Settings[setting.ID] = SnapshotHelpers.ParseDifficultyValue(rawValue);
                        }
                    }
                }
            }
            catch (Exception ex)
            {
                warnings.Add("Unable to read full difficulty settings: " + ex.Message);
            }

            return info;
        }

        private static List<ModInfo> CollectLoadedMods(List<string> warnings)
        {
            var mods = new List<ModInfo>();
            var seenNames = new HashSet<string>(StringComparer.OrdinalIgnoreCase);

            try
            {
                // ModTek v4 exposes ModTek.Features.Manifest.Mods.ModDefsDatabase.ModsInLoadOrder().
                foreach (Assembly asm in AppDomain.CurrentDomain.GetAssemblies())
                {
                    Type dbType = asm.GetType("ModTek.Features.Manifest.Mods.ModDefsDatabase", throwOnError: false);
                    if (dbType == null)
                    {
                        continue;
                    }

                    MethodInfo modsInOrder = dbType.GetMethod("ModsInLoadOrder", AnyStatic);
                    if (modsInOrder != null && modsInOrder.Invoke(null, null) is IEnumerable orderedMods)
                    {
                        ExtractModInfosFromEnumerable(orderedMods, mods, seenNames);
                        if (mods.Count > 0)
                        {
                            return mods;
                        }
                    }

                    FieldInfo allModDefsField = dbType.GetField("allModDefs", AnyStatic)
                        ?? dbType.GetField("ModDefs", AnyStatic);
                    if (allModDefsField?.GetValue(null) is IDictionary dict)
                    {
                        ExtractModInfosFromEnumerable(dict.Values, mods, seenNames);
                        if (mods.Count > 0)
                        {
                            return mods;
                        }
                    }
                }

                // Fallback for older ModTek layouts (ModTek.ModTek.allModDefs).
                foreach (Assembly asm in AppDomain.CurrentDomain.GetAssemblies())
                {
                    Type modTekType = asm.GetType("ModTek.ModTek", throwOnError: false);
                    if (modTekType == null)
                    {
                        continue;
                    }

                    FieldInfo allModDefs = modTekType.GetField("allModDefs", AnyStatic);
                    if (allModDefs?.GetValue(null) is IDictionary dict)
                    {
                        ExtractModInfosFromEnumerable(dict.Values, mods, seenNames);
                        break;
                    }
                }
            }
            catch (Exception ex)
            {
                warnings.Add("Unable to enumerate loaded ModTek mods: " + ex.Message);
            }

            if (!seenNames.Contains("MegaBrained"))
            {
                mods.Add(new ModInfo { Name = "MegaBrained", Version = ModEntry.ModVersion });
            }

            return mods;
        }

        private static void ExtractModInfosFromEnumerable(IEnumerable items, List<ModInfo> target, HashSet<string> seenNames)
        {
            foreach (object item in items)
            {
                if (item == null)
                {
                    continue;
                }

                Type itemType = item.GetType();
                bool enabled = ReadOptionalBool(item, itemType, "Enabled", defaultValue: true);
                bool loadFail = ReadOptionalBool(item, itemType, "LoadFail", defaultValue: false);
                if (!enabled || loadFail)
                {
                    continue;
                }

                string name = ReadOptionalString(item, itemType, "Name");
                if (string.IsNullOrWhiteSpace(name) || !seenNames.Add(name))
                {
                    continue;
                }

                string version = ReadOptionalString(item, itemType, "Version");
                target.Add(new ModInfo
                {
                    Name = name,
                    Version = string.IsNullOrWhiteSpace(version) ? null : version
                });
            }
        }

        private static CompanyInfo BuildCompanyInfo(SimGameState sim, List<string> warnings)
        {
            DateTime startDate = SafeGetCampaignStartDate(sim);
            int daysPassed = Math.Max(0, sim.DaysPassed);
            DateTime currentDate = startDate.AddDays(daysPassed);

            string companyName = sim.Player1sMercUnitHeraldryDef?.Description?.Name;
            if (string.IsNullOrWhiteSpace(companyName))
            {
                companyName = "Unknown Company";
            }

            string factionId = null;
            try
            {
                factionId = FactionEnumeration.GetPlayer1sMercUnitFactionValue()?.Name;
            }
            catch
            {
                factionId = null;
            }

            if (string.IsNullOrWhiteSpace(factionId))
            {
                factionId = "MercenaryReviewBoard";
            }

            var company = new CompanyInfo
            {
                Name = companyName,
                FactionId = factionId,
                CampaignStartDate = startDate.ToString("yyyy-MM-dd", CultureInfo.InvariantCulture),
                DaysPassed = daysPassed,
                CurrentDate = currentDate.ToString("yyyy-MM-dd", CultureInfo.InvariantCulture),
                Funds = ReadCompanyStatInt(sim, SimGameState.COMPANYSTAT_FUNDS),
                Morale = ReadCompanyStatInt(sim, SimGameState.COMPANYSTAT_MORALE),
                MechTechSkill = ReadCompanyStatInt(sim, SimGameState.COMPANYSTAT_MECHTECH),
                MedTechSkill = ReadCompanyStatInt(sim, SimGameState.COMPANYSTAT_MEDTECH),
                Reputation = ReadCompanyReputation(sim),
                CompanyTags = CollectTags(sim.CompanyTags),
                Heraldry = BuildHeraldryInfo(sim.Player1sMercUnitHeraldryDef, sim.DataManager, warnings)
            };

            return company;
        }

        private static DateTime SafeGetCampaignStartDate(SimGameState sim)
        {
            try
            {
                return sim.GetCampaignStartDate();
            }
            catch
            {
                return new DateTime(3025, 1, 1);
            }
        }

        private static int ReadCompanyReputation(SimGameState sim)
        {
            try
            {
                FactionValue mrb = FactionEnumeration.GetMercenaryReviewBoardFactionValue();
                if (mrb != null && !mrb.IsInvalidUnset)
                {
                    return sim.GetRawReputation(mrb);
                }
            }
            catch
            {
                // Fall back to direct CompanyStats lookup.
            }

            if (sim.CompanyStats != null)
            {
                if (sim.CompanyStats.ContainsStatistic("Reputation.MercenaryReviewBoard"))
                {
                    return ReadCompanyStatInt(sim, "Reputation.MercenaryReviewBoard");
                }

                if (sim.CompanyStats.ContainsStatistic(SimGameState.COMPANYSTAT_REPUTATION))
                {
                    return ReadCompanyStatInt(sim, SimGameState.COMPANYSTAT_REPUTATION);
                }
            }

            return 0;
        }

        private static HeraldryInfo BuildHeraldryInfo(HeraldryDef heraldry, DataManager dataManager, List<string> warnings)
        {
            if (heraldry == null)
            {
                return null;
            }

            try
            {
                return new HeraldryInfo
                {
                    Id = heraldry.Description?.Id,
                    Name = heraldry.Description?.Name,
                    TextureLogoId = heraldry.textureLogoID,
                    PrimaryColor = ResolveSwatchHex(heraldry.PrimaryMechColor, heraldry.primaryMechColorID, dataManager),
                    SecondaryColor = ResolveSwatchHex(heraldry.SecondaryMechColor, heraldry.secondaryMechColorID, dataManager),
                    TertiaryColor = ResolveSwatchHex(heraldry.TertiaryMechColor, heraldry.tertiaryMechColorID, dataManager)
                };
            }
            catch (Exception ex)
            {
                warnings.Add("Unable to read company heraldry colors: " + ex.Message);
                return null;
            }
        }

        private static string ResolveSwatchHex(ColorSwatch swatch, string swatchId, DataManager dataManager)
        {
            ColorSwatch resolved = swatch;
            if ((resolved == null || resolved == HeraldryDef.ErrorSwatch)
                && !string.IsNullOrEmpty(swatchId)
                && dataManager != null
                && dataManager.ColorSwatches != null
                && dataManager.ColorSwatches.TryGet(swatchId, out ColorSwatch loaded))
            {
                resolved = loaded;
            }

            if (resolved == null)
            {
                return null;
            }

            if (resolved == HeraldryDef.ErrorSwatch && string.IsNullOrEmpty(swatchId))
            {
                return null;
            }

            Color c = resolved.paintLayer.paintColor;
            return SnapshotHelpers.ToHexRgb(c.r, c.g, c.b);
        }

        private static LocationInfo BuildLocationInfo(SimGameState sim)
        {
            var location = new LocationInfo
            {
                CurrentSystemId = sim.CurSystem?.ID,
                CurrentSystemName = sim.CurSystem?.Name,
                TargetSystemId = sim.TargetSystem?.ID,
                TargetSystemName = sim.TargetSystem?.Name
            };

            if (VisitedStarSystemsField?.GetValue(sim) is List<string> visited)
            {
                Dictionary<string, StarSystem> starDict = sim.StarSystemDictionary;
                var seen = new HashSet<string>(StringComparer.Ordinal);
                foreach (string sysId in visited)
                {
                    if (string.IsNullOrWhiteSpace(sysId) || !seen.Add(sysId))
                    {
                        continue;
                    }

                    location.VisitedSystemIds.Add(sysId);
                    string resolvedName = sysId;
                    if (starDict != null && starDict.TryGetValue(sysId, out StarSystem sys) && !string.IsNullOrWhiteSpace(sys?.Name))
                    {
                        resolvedName = sys.Name;
                    }

                    location.VisitedSystemNames.Add(resolvedName);
                }
            }

            return location;
        }

        private static ShipInfo BuildShipInfo(SimGameState sim)
        {
            string curDropship = sim.CurDropship.ToString();
            string defId = null;
            string defName = null;

            try
            {
                object dropshipDef = CurDropshipDefProp?.GetValue(sim, null);
                if (dropshipDef != null)
                {
                    object desc = dropshipDef.GetType().GetProperty("Description", AnyInstance)?.GetValue(dropshipDef, null);
                    if (desc != null)
                    {
                        defId = desc.GetType().GetProperty("Id", AnyInstance)?.GetValue(desc, null) as string;
                        defName = desc.GetType().GetProperty("Name", AnyInstance)?.GetValue(desc, null) as string;
                    }
                }
            }
            catch
            {
                // UCU DropshipDef metadata is optional on Retail 1.9.1.
            }

            int loanMonths = 0;
            int loanPayment = 0;
            try
            {
                if (ShipLoanMonthsProp?.GetValue(sim, null) is int lm)
                {
                    loanMonths = lm;
                }

                if (ShipLoanPaymentProp?.GetValue(sim, null) is int lp)
                {
                    loanPayment = lp;
                }
            }
            catch
            {
                // Ship loans are UCU-only.
            }

            var ship = new ShipInfo
            {
                CurDropship = curDropship,
                CurDropshipDefId = string.IsNullOrWhiteSpace(defId) ? null : defId,
                CurDropshipName = !string.IsNullOrWhiteSpace(defName) ? defName : curDropship,
                PurchasedUpgrades = sim.PurchasedArgoUpgrades != null
                    ? sim.PurchasedArgoUpgrades.Where(u => !string.IsNullOrWhiteSpace(u)).ToList()
                    : new List<string>(),
                ShipLoanMonths = loanMonths,
                ShipLoanMonthlyPayment = loanPayment
            };

            return ship;
        }

        private static List<ReputationEntry> BuildReputation(SimGameState sim, List<string> warnings)
        {
            var entries = new List<ReputationEntry>();
            if (sim.CompanyStats == null)
            {
                return entries;
            }

            try
            {
                foreach (KeyValuePair<string, Statistic> kvp in sim.CompanyStats)
                {
                    if (string.IsNullOrEmpty(kvp.Key)
                        || !kvp.Key.StartsWith(ReputationPrefix, StringComparison.Ordinal)
                        || kvp.Key.Length <= ReputationPrefix.Length
                        || kvp.Value == null)
                    {
                        continue;
                    }

                    string factionId = kvp.Key.Substring(ReputationPrefix.Length);
                    if (!TryReadStatAsInt(kvp.Value, out int rawValue))
                    {
                        continue;
                    }

                    entries.Add(new ReputationEntry
                    {
                        FactionId = factionId,
                        RawValue = rawValue,
                        HbsBand = SnapshotHelpers.ClassifyHbsReputationBand(rawValue)
                    });
                }

                entries.Sort((a, b) => string.CompareOrdinal(a.FactionId, b.FactionId));
            }
            catch (Exception ex)
            {
                warnings.Add("Unable to enumerate all faction reputation stats: " + ex.Message);
            }

            return entries;
        }

        private static List<PersonnelEntry> BuildPersonnel(
            SimGameState sim,
            ModSettings settings,
            List<PortraitCaptureTarget> portraitTargets,
            List<string> warnings)
        {
            var personnel = new List<PersonnelEntry>();
            var seenGuids = new HashSet<string>(StringComparer.Ordinal);

            if (sim.Commander != null)
            {
                AddPilot(sim.Commander, isCommander: true, isDeceased: false, personnel, portraitTargets, seenGuids, warnings);
            }

            if (sim.PilotRoster != null)
            {
                foreach (Pilot pilot in sim.PilotRoster)
                {
                    if (pilot == null)
                    {
                        continue;
                    }

                    AddPilot(pilot, isCommander: false, isDeceased: false, personnel, portraitTargets, seenGuids, warnings);
                }
            }

            if (settings.IncludeGraveyard && sim.Graveyard != null)
            {
                foreach (Pilot pilot in sim.Graveyard)
                {
                    if (pilot == null)
                    {
                        continue;
                    }

                    AddPilot(pilot, isCommander: false, isDeceased: true, personnel, portraitTargets, seenGuids, warnings);
                }
            }

            return personnel;
        }

        private static void AddPilot(
            Pilot pilot,
            bool isCommander,
            bool isDeceased,
            List<PersonnelEntry> personnel,
            List<PortraitCaptureTarget> portraitTargets,
            HashSet<string> seenGuids,
            List<string> warnings)
        {
            PilotDef def = pilot.pilotDef;
            string guid = pilot.GUID;
            if (string.IsNullOrWhiteSpace(guid))
            {
                guid = def?.GUID;
            }

            if (string.IsNullOrWhiteSpace(guid))
            {
                guid = def?.Description?.Id;
            }

            if (string.IsNullOrWhiteSpace(guid))
            {
                guid = "pilot-" + personnel.Count.ToString(CultureInfo.InvariantCulture);
            }

            if (!seenGuids.Add(guid))
            {
                return;
            }

            HumanDescriptionDef desc = def?.Description;
            StatCollection stats = pilot.StatCollection;

            int baseGunnery = def?.BaseGunnery ?? 0;
            int bonusGunnery = def?.BonusGunnery ?? 0;
            int effGunnery = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_GUNNERY, def != null ? def.SkillGunnery : baseGunnery + bonusGunnery);

            int basePiloting = def?.BasePiloting ?? 0;
            int bonusPiloting = def?.BonusPiloting ?? 0;
            int effPiloting = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_PILOTING, def != null ? def.SkillPiloting : basePiloting + bonusPiloting);

            int baseGuts = def?.BaseGuts ?? 0;
            int bonusGuts = def?.BonusGuts ?? 0;
            int effGuts = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_GUTS, def != null ? def.SkillGuts : baseGuts + bonusGuts);

            int baseTactics = def?.BaseTactics ?? 0;
            int bonusTactics = def?.BonusTactics ?? 0;
            int effTactics = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_TACTICS, def != null ? def.SkillTactics : baseTactics + bonusTactics);

            string factionId = null;
            try
            {
                FactionValue fv = desc?.FactionValue;
                if (fv != null && !fv.IsInvalidUnset)
                {
                    factionId = fv.Name;
                }
            }
            catch
            {
                factionId = null;
            }

            int? dateOfHire = null;
            if (stats != null && stats.ContainsStatistic(Pilot.PILOTSTAT_HIRE_DATE))
            {
                dateOfHire = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_HIRE_DATE, 0);
            }
            else if (pilot.HireDate > 0)
            {
                dateOfHire = pilot.HireDate;
            }
            else if (def != null)
            {
                dateOfHire = def.DateOfHire;
            }

            var abilities = new List<string>();
            var abilitySet = new HashSet<string>(StringComparer.Ordinal);
            if (def?.abilityDefNames != null)
            {
                foreach (string ab in def.abilityDefNames)
                {
                    if (!string.IsNullOrWhiteSpace(ab) && abilitySet.Add(ab))
                    {
                        abilities.Add(ab);
                    }
                }
            }

            if (pilot.Abilities != null)
            {
                foreach (Ability ability in pilot.Abilities)
                {
                    string abId = ability?.Def?.Description?.Id;
                    if (!string.IsNullOrWhiteSpace(abId) && abilitySet.Add(abId))
                    {
                        abilities.Add(abId);
                    }
                }
            }

            string portraitSettingsId = def?.PortraitSettings?.Description?.Id;
            if (string.IsNullOrWhiteSpace(portraitSettingsId) && def != null && PilotDefPortraitSettingsIdField != null)
            {
                portraitSettingsId = PilotDefPortraitSettingsIdField.GetValue(def) as string;
            }

            string callsign = desc?.Callsign;
            if (string.IsNullOrWhiteSpace(callsign))
            {
                callsign = desc?.Name;
            }

            if (string.IsNullOrWhiteSpace(callsign))
            {
                callsign = guid;
                warnings.Add($"Pilot '{guid}' had no callsign; fell back to GUID.");
            }

            var entry = new PersonnelEntry
            {
                Guid = guid,
                DescriptionId = desc?.Id,
                IsCommander = isCommander || (pilot.IsPlayerCharacter && !isDeceased),
                IsDeceased = isDeceased,
                FirstName = desc?.FirstName,
                LastName = desc?.LastName,
                Callsign = callsign,
                Gender = desc != null ? desc.Gender.ToString() : null,
                FactionId = factionId,
                Age = desc != null && desc.Age > 0 ? (int?)desc.Age : null,
                Biography = desc?.Details,
                DateOfHireDay = dateOfHire,
                BaseGunnery = baseGunnery,
                BonusGunnery = bonusGunnery,
                EffectiveGunnery = effGunnery,
                BasePiloting = basePiloting,
                BonusPiloting = bonusPiloting,
                EffectivePiloting = effPiloting,
                BaseGuts = baseGuts,
                BonusGuts = bonusGuts,
                EffectiveGuts = effGuts,
                BaseTactics = baseTactics,
                BonusTactics = bonusTactics,
                EffectiveTactics = effTactics,
                ExperienceSpent = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_SPENT_XP, def?.ExperienceSpent ?? 0),
                ExperienceUnspent = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_UNSPENT_XP, def?.ExperienceUnspent ?? 0),
                Injuries = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_INJURIES, def?.Injuries ?? 0),
                Health = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_HEALTH, def?.Health ?? 0),
                BonusHealth = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_BONUS_HEALTH, 0),
                LethalInjury = ReadStatBoolOrFallback(stats, Pilot.PILOTSTAT_LETHAL_INJURY, def?.LethalInjury ?? false),
                TimeoutRemaining = def?.TimeoutRemaining ?? 0,
                MechsKilled = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_MECHS_KILLED, def?.MechKills ?? 0),
                OthersKilled = ReadStatIntOrFallback(stats, Pilot.PILOTSTAT_OTHERS_KILLED, def?.OtherKills ?? 0),
                AbilityDefNames = abilities,
                PilotTags = CollectTags(def?.PilotTags),
                Portrait = new PortraitInfo
                {
                    IconId = string.IsNullOrWhiteSpace(desc?.Icon) ? null : desc.Icon,
                    PortraitSettingsId = string.IsNullOrWhiteSpace(portraitSettingsId) ? null : portraitSettingsId,
                    RenderedFile = null,
                    RenderStatus = PortraitInfo.StatusUnavailable,
                    RenderError = null
                }
            };

            personnel.Add(entry);
            portraitTargets.Add(new PortraitCaptureTarget
            {
                Entry = entry,
                PilotDef = def
            });
        }

        private static TechsInfo BuildTechs(SimGameState sim)
        {
            var info = new TechsInfo();

            if (sim.MechTechs != null)
            {
                foreach (TechDef tech in sim.MechTechs)
                {
                    if (tech == null)
                    {
                        continue;
                    }

                    info.MechTechs.Add(new TechEntry
                    {
                        Id = tech.Description?.Id ?? string.Empty,
                        Name = tech.Description?.Name ?? tech.Description?.DisplayName ?? string.Empty,
                        Details = tech.Description?.Details,
                        Skill = tech.Skill
                    });
                }
            }

            if (sim.MedTechs != null)
            {
                foreach (TechDef tech in sim.MedTechs)
                {
                    if (tech == null)
                    {
                        continue;
                    }

                    info.MedTechs.Add(new TechEntry
                    {
                        Id = tech.Description?.Id ?? string.Empty,
                        Name = tech.Description?.Name ?? tech.Description?.DisplayName ?? string.Empty,
                        Details = tech.Description?.Details,
                        Skill = tech.Skill
                    });
                }
            }

            return info;
        }

        private static List<UnitEntry> BuildUnits(SimGameState sim, List<string> warnings)
        {
            var units = new List<UnitEntry>();
            DataManager dataManager = sim.DataManager;

            AppendMechBays(sim.ActiveMechs, UnitEntry.ReadyStateActive, dataManager, units, warnings);
            AppendMechBays(sim.ReadyingMechs, UnitEntry.ReadyStateReadying, dataManager, units, warnings);

            // UCU Unity 7 vehicle bays (absent on Retail 1.9.1; accessed via reflection).
            AppendVehicleBays(ReadVehicleDictionary(sim, ActiveVehiclesField), UnitEntry.ReadyStateActive, dataManager, units, warnings);
            AppendVehicleBays(ReadVehicleDictionary(sim, ReadyingVehiclesField), UnitEntry.ReadyStateReadying, dataManager, units, warnings);

            return units;
        }

        private static Dictionary<int, VehicleDef> ReadVehicleDictionary(SimGameState sim, FieldInfo field)
        {
            if (field == null)
            {
                return null;
            }

            try
            {
                return field.GetValue(sim) as Dictionary<int, VehicleDef>;
            }
            catch
            {
                return null;
            }
        }

        private static void AppendMechBays(
            Dictionary<int, MechDef> bays,
            string readyState,
            DataManager dataManager,
            List<UnitEntry> units,
            List<string> warnings)
        {
            if (bays == null || bays.Count == 0)
            {
                return;
            }

            foreach (KeyValuePair<int, MechDef> kvp in bays.OrderBy(k => k.Key))
            {
                MechDef mech = kvp.Value;
                if (mech == null)
                {
                    continue;
                }

                try
                {
                    units.Add(BuildMechUnitEntry(kvp.Key, readyState, mech, dataManager));
                }
                catch (Exception ex)
                {
                    warnings.Add($"Failed to export mech in bay {kvp.Key} ({mech.Description?.Id ?? mech.GUID}): {ex.Message}");
                }
            }
        }

        private static UnitEntry BuildMechUnitEntry(int baySlot, string readyState, MechDef mech, DataManager dataManager)
        {
            ChassisDef chassis = mech.Chassis;
            if (chassis == null && dataManager != null && !string.IsNullOrEmpty(mech.ChassisID) && dataManager.ChassisDefs.TryGet(mech.ChassisID, out ChassisDef loadedChassis))
            {
                chassis = loadedChassis;
            }

            MovementCapabilitiesDef moveCap = ResolveMovementCap(chassis?.MovementCapDef, chassis?.MovementCapDefID, dataManager);

            List<string> tags = CollectTags(mech.MechTags, chassis?.ChassisTags);
            string defId = mech.Description?.Id;
            string chassisId = !string.IsNullOrWhiteSpace(mech.ChassisID) ? mech.ChassisID : chassis?.Description?.Id;
            string unitKind = SnapshotHelpers.DetectUnitKind(isNativeVehicleDef: false, defId, chassisId, tags);

            List<UnitLocationEntry> liveLocations = ExtractMechLocations(mech, chassis);
            List<UnitComponentEntry> liveInventory = ExtractMechInventory(mech.Inventory, dataManager);

            string stockDiffStatus = ComputeMechStockDiffStatus(defId, liveLocations, liveInventory, dataManager);

            string unitRole = mech.UnitRole != UnitRole.Undefined
                ? mech.UnitRole.ToString()
                : chassis?.StockRole;

            return new UnitEntry
            {
                Guid = !string.IsNullOrWhiteSpace(mech.GUID) ? mech.GUID : (defId ?? $"mech-bay-{baySlot}"),
                BaySlot = baySlot,
                ReadyState = readyState,
                UnitKind = unitKind,
                DefId = defId,
                ChassisId = chassisId,
                UiName = !string.IsNullOrWhiteSpace(mech.Description?.UIName) ? mech.Description.UIName : mech.Description?.Name,
                Name = mech.Description?.Name,
                UnitRole = unitRole,
                Tonnage = chassis?.Tonnage ?? 0f,
                InitialTonnage = chassis?.InitialTonnage ?? 0f,
                WeightClass = chassis != null ? chassis.weightClass.ToString() : null,
                TopSpeed = chassis?.TopSpeed ?? 0,
                WalkVelocity = moveCap?.WalkVelocity ?? 0f,
                SprintVelocity = moveCap?.SprintVelocity ?? 0f,
                MaxJumpjets = chassis?.MaxJumpjets ?? 0,
                ChassisHeatsinks = chassis?.Heatsinks ?? 0,
                StockDiffStatus = stockDiffStatus,
                Tags = tags,
                Locations = liveLocations,
                Inventory = liveInventory
            };
        }

        private static List<UnitLocationEntry> ExtractMechLocations(MechDef mech, ChassisDef chassis)
        {
            var list = new List<UnitLocationEntry>(StandardMechLocations.Length);
            foreach (ChassisLocations cl in StandardMechLocations)
            {
                LocationLoadoutDef loc = mech.GetLocationLoadoutDef(cl);
                if (loc == null)
                {
                    continue;
                }

                float? maxArmor = null;
                float? maxRearArmor = null;
                float? maxInternalStructure = null;
                if (chassis != null)
                {
                    LocationDef cLoc = chassis.GetLocationDef(cl);
                    maxArmor = cLoc.MaxArmor;
                    maxRearArmor = cLoc.MaxRearArmor;
                    maxInternalStructure = cLoc.InternalStructure;
                }

                list.Add(new UnitLocationEntry
                {
                    Location = cl.ToString(),
                    CurrentArmor = loc.CurrentArmor,
                    AssignedArmor = loc.AssignedArmor,
                    MaxArmor = maxArmor,
                    CurrentRearArmor = loc.CurrentRearArmor,
                    AssignedRearArmor = loc.AssignedRearArmor,
                    MaxRearArmor = maxRearArmor,
                    CurrentInternalStructure = loc.CurrentInternalStructure,
                    MaxInternalStructure = maxInternalStructure,
                    DamageLevel = loc.DamageLevel.ToString()
                });
            }

            return list;
        }

        private static List<UnitComponentEntry> ExtractMechInventory(MechComponentRef[] inventory, DataManager dataManager)
        {
            var list = new List<UnitComponentEntry>();
            if (inventory == null)
            {
                return list;
            }

            foreach (MechComponentRef item in inventory)
            {
                if (item == null || string.IsNullOrWhiteSpace(item.ComponentDefID))
                {
                    continue;
                }

                list.Add(BuildComponentEntry(item, item.MountedLocation.ToString(), dataManager));
            }

            return list;
        }

        private static string ComputeMechStockDiffStatus(
            string defId,
            List<UnitLocationEntry> liveLocations,
            List<UnitComponentEntry> liveInventory,
            DataManager dataManager)
        {
            if (string.IsNullOrWhiteSpace(defId) || dataManager?.MechDefs == null)
            {
                return UnitEntry.StockStatusUnknown;
            }

            if (!dataManager.MechDefs.TryGet(defId, out MechDef stock) || stock == null)
            {
                return UnitEntry.StockStatusUnknown;
            }

            List<UnitLocationEntry> stockLocations = ExtractMechLocations(stock, stock.Chassis);
            List<UnitComponentEntry> stockInventory = ExtractMechInventory(stock.Inventory, dataManager);
            return SnapshotHelpers.CompareStockStatus(liveLocations, liveInventory, stockLocations, stockInventory);
        }

        private static void AppendVehicleBays(
            Dictionary<int, VehicleDef> bays,
            string readyState,
            DataManager dataManager,
            List<UnitEntry> units,
            List<string> warnings)
        {
            if (bays == null || bays.Count == 0)
            {
                return;
            }

            foreach (KeyValuePair<int, VehicleDef> kvp in bays.OrderBy(k => k.Key))
            {
                VehicleDef vehicle = kvp.Value;
                if (vehicle == null)
                {
                    continue;
                }

                try
                {
                    units.Add(BuildVehicleUnitEntry(kvp.Key, readyState, vehicle, dataManager));
                }
                catch (Exception ex)
                {
                    warnings.Add($"Failed to export vehicle in bay {kvp.Key} ({vehicle.Description?.Id ?? vehicle.GUID}): {ex.Message}");
                }
            }
        }

        private static UnitEntry BuildVehicleUnitEntry(int baySlot, string readyState, VehicleDef vehicle, DataManager dataManager)
        {
            VehicleChassisDef chassis = vehicle.Chassis;
            if (chassis == null && dataManager != null && !string.IsNullOrEmpty(vehicle.ChassisID) && dataManager.VehicleChassisDefs.TryGet(vehicle.ChassisID, out VehicleChassisDef loadedChassis))
            {
                chassis = loadedChassis;
            }

            MovementCapabilitiesDef moveCap = ResolveMovementCap(chassis?.MovementCapDef, chassis?.MovementCapDefID, dataManager);

            List<string> tags = CollectTags(vehicle.VehicleTags);
            string defId = vehicle.Description?.Id;
            string chassisId = !string.IsNullOrWhiteSpace(vehicle.ChassisID) ? vehicle.ChassisID : chassis?.Description?.Id;
            string unitKind = SnapshotHelpers.DetectUnitKind(isNativeVehicleDef: true, defId, chassisId, tags);

            List<UnitLocationEntry> liveLocations = ExtractVehicleLocations(vehicle, chassis);
            List<UnitComponentEntry> liveInventory = ExtractVehicleInventory(vehicle.Inventory, dataManager);

            string stockDiffStatus = ComputeVehicleStockDiffStatus(defId, liveLocations, liveInventory, dataManager);

            return new UnitEntry
            {
                Guid = !string.IsNullOrWhiteSpace(vehicle.GUID) ? vehicle.GUID : (defId ?? $"vehicle-bay-{baySlot}"),
                BaySlot = baySlot,
                ReadyState = readyState,
                UnitKind = unitKind,
                DefId = defId,
                ChassisId = chassisId,
                UiName = !string.IsNullOrWhiteSpace(vehicle.Description?.UIName) ? vehicle.Description.UIName : vehicle.Description?.Name,
                Name = vehicle.Description?.Name,
                UnitRole = chassis != null ? chassis.movementType.ToString() : "Vehicle",
                Tonnage = chassis?.Tonnage ?? 0f,
                InitialTonnage = 0f,
                WeightClass = chassis != null ? chassis.weightClass.ToString() : null,
                TopSpeed = chassis?.TopSpeed ?? 0,
                WalkVelocity = moveCap?.WalkVelocity ?? 0f,
                SprintVelocity = moveCap?.SprintVelocity ?? 0f,
                MaxJumpjets = 0,
                ChassisHeatsinks = 0,
                StockDiffStatus = stockDiffStatus,
                Tags = tags,
                Locations = liveLocations,
                Inventory = liveInventory
            };
        }

        private static List<UnitLocationEntry> ExtractVehicleLocations(VehicleDef vehicle, VehicleChassisDef chassis)
        {
            var list = new List<UnitLocationEntry>(StandardVehicleLocations.Length);
            bool hasTurret = chassis == null || chassis.HasTurret;

            foreach (VehicleChassisLocations vcl in StandardVehicleLocations)
            {
                if (vcl == VehicleChassisLocations.Turret && !hasTurret)
                {
                    continue;
                }

                VehicleLocationLoadoutDef loc = vehicle.GetLocationLoadoutDef(vcl);
                float? maxArmor = null;
                float? maxInternalStructure = null;
                if (chassis != null)
                {
                    VehicleLocationDef cLoc = chassis.GetLocationDef(vcl);
                    maxArmor = cLoc.MaxArmor;
                    maxInternalStructure = cLoc.InternalStructure;
                }

                list.Add(new UnitLocationEntry
                {
                    Location = vcl.ToString(),
                    CurrentArmor = loc.CurrentArmor,
                    AssignedArmor = loc.AssignedArmor,
                    MaxArmor = maxArmor,
                    CurrentRearArmor = -1f,
                    AssignedRearArmor = -1f,
                    MaxRearArmor = -1f,
                    CurrentInternalStructure = loc.CurrentInternalStructure,
                    MaxInternalStructure = maxInternalStructure,
                    DamageLevel = loc.DamageLevel.ToString()
                });
            }

            return list;
        }

        private static List<UnitComponentEntry> ExtractVehicleInventory(IEnumerable<VehicleComponentRef> inventory, DataManager dataManager)
        {
            var list = new List<UnitComponentEntry>();
            if (inventory == null)
            {
                return list;
            }

            foreach (VehicleComponentRef item in inventory)
            {
                if (item == null || string.IsNullOrWhiteSpace(item.ComponentDefID))
                {
                    continue;
                }

                list.Add(BuildComponentEntry(item, item.MountedLocation.ToString(), dataManager));
            }

            return list;
        }

        private static string ComputeVehicleStockDiffStatus(
            string defId,
            List<UnitLocationEntry> liveLocations,
            List<UnitComponentEntry> liveInventory,
            DataManager dataManager)
        {
            if (string.IsNullOrWhiteSpace(defId) || dataManager?.VehicleDefs == null)
            {
                return UnitEntry.StockStatusUnknown;
            }

            if (!dataManager.VehicleDefs.TryGet(defId, out VehicleDef stock) || stock == null)
            {
                return UnitEntry.StockStatusUnknown;
            }

            List<UnitLocationEntry> stockLocations = ExtractVehicleLocations(stock, stock.Chassis);
            List<UnitComponentEntry> stockInventory = ExtractVehicleInventory(stock.Inventory, dataManager);
            return SnapshotHelpers.CompareStockStatus(liveLocations, liveInventory, stockLocations, stockInventory);
        }

        private static UnitComponentEntry BuildComponentEntry(BaseComponentRef item, string mountedLocation, DataManager dataManager)
        {
            MechComponentDef def = ResolveComponentDefReadOnly(item, dataManager);

            string uiName = !string.IsNullOrWhiteSpace(def?.Description?.UIName)
                ? def.Description.UIName
                : def?.Description?.Name;

            string category = null;
            string weaponSubType = null;
            int? ammoCapacity = null;
            string ammoCategoryId = null;

            if (def is WeaponDef weaponDef)
            {
                try
                {
                    category = weaponDef.WeaponCategoryValue?.Name;
                }
                catch
                {
                    category = null;
                }

                weaponSubType = weaponDef.WeaponSubType.ToString();
            }
            else if (def is AmmunitionBoxDef ammoBoxDef)
            {
                category = "Ammunition";
                ammoCapacity = ammoBoxDef.Capacity;
                ammoCategoryId = ResolveAmmoCategoryIdReadOnly(ammoBoxDef, dataManager);
            }
            else if (def != null)
            {
                category = def.ComponentSubType.ToString();
            }

            return new UnitComponentEntry
            {
                ComponentDefId = item.ComponentDefID,
                ComponentDefType = item.ComponentDefType.ToString(),
                UiName = uiName,
                MountedLocation = mountedLocation,
                DamageLevel = item.DamageLevel.ToString(),
                HardpointSlot = item.HardpointSlot,
                IsFixed = item.IsFixed,
                Tonnage = def != null ? (float?)def.Tonnage : null,
                InventorySize = def != null ? (int?)def.InventorySize : null,
                Category = category,
                WeaponSubType = weaponSubType,
                AmmoCapacity = ammoCapacity,
                AmmoCategoryId = ammoCategoryId
            };
        }

        private static MechComponentDef ResolveComponentDefReadOnly(BaseComponentRef item, DataManager dataManager)
        {
            if (item.Def != null)
            {
                return item.Def;
            }

            if (dataManager == null || string.IsNullOrEmpty(item.ComponentDefID))
            {
                return null;
            }

            try
            {
                switch (item.ComponentDefType)
                {
                    case ComponentType.Weapon:
                        return dataManager.WeaponDefs.TryGet(item.ComponentDefID, out WeaponDef w) ? w : null;
                    case ComponentType.AmmunitionBox:
                        return dataManager.AmmoBoxDefs.TryGet(item.ComponentDefID, out AmmunitionBoxDef a) ? a : null;
                    case ComponentType.HeatSink:
                        return dataManager.HeatSinkDefs.TryGet(item.ComponentDefID, out HeatSinkDef h) ? h : null;
                    case ComponentType.JumpJet:
                        return dataManager.JumpJetDefs.TryGet(item.ComponentDefID, out JumpJetDef j) ? j : null;
                    case ComponentType.Upgrade:
                        return dataManager.UpgradeDefs.TryGet(item.ComponentDefID, out UpgradeDef u) ? u : null;
                    default:
                        return null;
                }
            }
            catch
            {
                return null;
            }
        }

        private static string ResolveAmmoCategoryIdReadOnly(AmmunitionBoxDef ammoBoxDef, DataManager dataManager)
        {
            try
            {
                AmmunitionDef ammo = ammoBoxDef.Ammo;
                if (ammo == null && dataManager?.AmmoDefs != null && !string.IsNullOrEmpty(ammoBoxDef.AmmoID))
                {
                    dataManager.AmmoDefs.TryGet(ammoBoxDef.AmmoID, out ammo);
                }

                AmmoCategoryValue cat = ammo?.AmmoCategoryValue;
                if (cat != null && !cat.Is_NotSet)
                {
                    return cat.Name;
                }
            }
            catch
            {
                // Ignore unmapped ammo categories.
            }

            return null;
        }

        private static MovementCapabilitiesDef ResolveMovementCap(
            MovementCapabilitiesDef existing,
            string movementCapDefId,
            DataManager dataManager)
        {
            if (existing != null)
            {
                return existing;
            }

            if (dataManager?.MovementCapabilitiesDefs != null
                && !string.IsNullOrEmpty(movementCapDefId)
                && dataManager.MovementCapabilitiesDefs.TryGet(movementCapDefId, out MovementCapabilitiesDef loaded))
            {
                return loaded;
            }

            return null;
        }

        private static List<DropPairingEntry> BuildLastDropPairing(
            SimGameState sim,
            List<UnitEntry> units,
            List<PersonnelEntry> personnel,
            List<string> warnings)
        {
            List<string> lastMechs = LastUsedMechsField?.GetValue(sim) as List<string>;
            List<string> lastPilots = LastUsedPilotsField?.GetValue(sim) as List<string>;

            var knownUnits = new HashSet<string>(units.Select(u => u.Guid), StringComparer.Ordinal);
            var pilotIdToGuid = new Dictionary<string, string>(StringComparer.Ordinal);
            foreach (PersonnelEntry pilot in personnel)
            {
                if (pilot.IsDeceased)
                {
                    continue;
                }

                if (!string.IsNullOrWhiteSpace(pilot.Guid))
                {
                    pilotIdToGuid[pilot.Guid] = pilot.Guid;
                }

                if (!string.IsNullOrWhiteSpace(pilot.DescriptionId) && !pilotIdToGuid.ContainsKey(pilot.DescriptionId))
                {
                    pilotIdToGuid[pilot.DescriptionId] = pilot.Guid;
                }
            }

            return SnapshotHelpers.BuildLastDropPairing(
                lastMechs,
                lastPilots,
                knownUnits,
                knownPilotGuids: null,
                warnings: warnings,
                pilotIdToGuid: pilotIdToGuid);
        }

        private static List<string> CollectTags(params IEnumerable<string>[] sources)
        {
            var result = new List<string>();
            var seen = new HashSet<string>(StringComparer.Ordinal);

            foreach (IEnumerable<string> source in sources)
            {
                if (source == null)
                {
                    continue;
                }

                foreach (string tag in source)
                {
                    if (!string.IsNullOrWhiteSpace(tag) && seen.Add(tag))
                    {
                        result.Add(tag);
                    }
                }
            }

            return result;
        }

        private static int ReadCompanyStatInt(SimGameState sim, string statName)
        {
            return ReadStatIntOrFallback(sim.CompanyStats, statName, 0);
        }

        private static int ReadStatIntOrFallback(StatCollection stats, string statName, int fallback)
        {
            if (stats == null || string.IsNullOrEmpty(statName) || !stats.ContainsStatistic(statName))
            {
                return fallback;
            }

            Statistic stat = stats.GetStatistic(statName);
            return TryReadStatAsInt(stat, out int value) ? value : fallback;
        }

        private static bool ReadStatBoolOrFallback(StatCollection stats, string statName, bool fallback)
        {
            if (stats == null || string.IsNullOrEmpty(statName) || !stats.ContainsStatistic(statName))
            {
                return fallback;
            }

            try
            {
                return stats.GetValue<bool>(statName);
            }
            catch
            {
                return fallback;
            }
        }

        private static bool TryReadStatAsInt(Statistic stat, out int value)
        {
            value = 0;
            if (stat == null)
            {
                return false;
            }

            try
            {
                if (stat.ValueType() == typeof(int))
                {
                    value = stat.Value<int>();
                    return true;
                }

                if (stat.ValueType() == typeof(float))
                {
                    value = (int)Math.Round(stat.Value<float>());
                    return true;
                }

                string raw = stat.CurrentValue?.ToString();
                if (int.TryParse(raw, NumberStyles.Integer, CultureInfo.InvariantCulture, out int parsed))
                {
                    value = parsed;
                    return true;
                }
            }
            catch
            {
                // Ignore incompatible statistic types.
            }

            return false;
        }

        private static string ReadOptionalString(object obj, Type type, string memberName)
        {
            PropertyInfo prop = type.GetProperty(memberName, AnyInstance);
            if (prop != null && prop.PropertyType == typeof(string))
            {
                return prop.GetValue(obj, null) as string;
            }

            FieldInfo field = type.GetField(memberName, AnyInstance);
            if (field != null && field.FieldType == typeof(string))
            {
                return field.GetValue(obj) as string;
            }

            return null;
        }

        private static bool ReadOptionalBool(object obj, Type type, string memberName, bool defaultValue)
        {
            PropertyInfo prop = type.GetProperty(memberName, AnyInstance);
            if (prop != null && prop.PropertyType == typeof(bool) && prop.GetValue(obj, null) is bool pb)
            {
                return pb;
            }

            FieldInfo field = type.GetField(memberName, AnyInstance);
            if (field != null && field.FieldType == typeof(bool) && field.GetValue(obj) is bool fb)
            {
                return fb;
            }

            return defaultValue;
        }
    }
}
