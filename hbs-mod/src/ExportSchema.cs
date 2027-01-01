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
using Newtonsoft.Json;

namespace MegaBrained
{
    /// <summary>
    /// Root payload for the <c>hbs-export/v1</c> campaign snapshot contract.
    /// </summary>
    public sealed class HbsExportSnapshot
    {
        public const string CurrentSchemaVersion = "hbs-export/v1";

        [JsonProperty("schemaVersion")]
        public string SchemaVersion { get; set; } = CurrentSchemaVersion;

        [JsonProperty("exportedAtUtc")]
        public string ExportedAtUtc { get; set; } = string.Empty;

        [JsonProperty("source")]
        public SourceInfo Source { get; set; } = new SourceInfo();

        [JsonProperty("company")]
        public CompanyInfo Company { get; set; } = new CompanyInfo();

        [JsonProperty("location")]
        public LocationInfo Location { get; set; } = new LocationInfo();

        [JsonProperty("ship")]
        public ShipInfo Ship { get; set; } = new ShipInfo();

        [JsonProperty("reputation")]
        public List<ReputationEntry> Reputation { get; set; } = new List<ReputationEntry>();

        [JsonProperty("personnel")]
        public List<PersonnelEntry> Personnel { get; set; } = new List<PersonnelEntry>();

        [JsonProperty("techs")]
        public TechsInfo Techs { get; set; } = new TechsInfo();

        [JsonProperty("units")]
        public List<UnitEntry> Units { get; set; } = new List<UnitEntry>();

        [JsonProperty("lastDropPairing")]
        public List<DropPairingEntry> LastDropPairing { get; set; } = new List<DropPairingEntry>();

        [JsonProperty("warnings")]
        public List<string> Warnings { get; set; } = new List<string>();
    }

    public sealed class SourceInfo
    {
        [JsonProperty("gameVersion")]
        public string GameVersion { get; set; }

        [JsonProperty("runtimeKind")]
        public string RuntimeKind { get; set; } = "unknown";

        [JsonProperty("exporterVersion")]
        public string ExporterVersion { get; set; } = string.Empty;

        [JsonProperty("simGameMode")]
        public string SimGameMode { get; set; } = "INVALID_UNSET";

        [JsonProperty("instanceGuid")]
        public string InstanceGuid { get; set; }

        [JsonProperty("saveName")]
        public string SaveName { get; set; }

        [JsonProperty("difficulty")]
        public DifficultyInfo Difficulty { get; set; } = new DifficultyInfo();

        [JsonProperty("mods")]
        public List<ModInfo> Mods { get; set; } = new List<ModInfo>();
    }

    public sealed class DifficultyInfo
    {
        [JsonProperty("isIronman")]
        public bool IsIronman { get; set; }

        [JsonProperty("settings")]
        public Dictionary<string, object> Settings { get; set; } = new Dictionary<string, object>();
    }

    public sealed class ModInfo
    {
        [JsonProperty("name")]
        public string Name { get; set; } = string.Empty;

        [JsonProperty("version")]
        public string Version { get; set; }
    }

    public sealed class CompanyInfo
    {
        [JsonProperty("name")]
        public string Name { get; set; } = string.Empty;

        [JsonProperty("factionId")]
        public string FactionId { get; set; }

        [JsonProperty("campaignStartDate")]
        public string CampaignStartDate { get; set; } = "3025-01-01";

        [JsonProperty("daysPassed")]
        public int DaysPassed { get; set; }

        [JsonProperty("currentDate")]
        public string CurrentDate { get; set; } = "3025-01-01";

        [JsonProperty("funds")]
        public int Funds { get; set; }

        [JsonProperty("morale")]
        public int Morale { get; set; }

        [JsonProperty("mechTechSkill")]
        public int MechTechSkill { get; set; }

        [JsonProperty("medTechSkill")]
        public int MedTechSkill { get; set; }

        [JsonProperty("reputation")]
        public int Reputation { get; set; }

        [JsonProperty("companyTags")]
        public List<string> CompanyTags { get; set; } = new List<string>();

        [JsonProperty("heraldry")]
        public HeraldryInfo Heraldry { get; set; }
    }

    public sealed class HeraldryInfo
    {
        [JsonProperty("id")]
        public string Id { get; set; }

        [JsonProperty("name")]
        public string Name { get; set; }

        [JsonProperty("textureLogoId")]
        public string TextureLogoId { get; set; }

        [JsonProperty("primaryColor")]
        public string PrimaryColor { get; set; }

        [JsonProperty("secondaryColor")]
        public string SecondaryColor { get; set; }

        [JsonProperty("tertiaryColor")]
        public string TertiaryColor { get; set; }
    }

    public sealed class LocationInfo
    {
        [JsonProperty("currentSystemId")]
        public string CurrentSystemId { get; set; }

        [JsonProperty("currentSystemName")]
        public string CurrentSystemName { get; set; }

        [JsonProperty("targetSystemId")]
        public string TargetSystemId { get; set; }

        [JsonProperty("targetSystemName")]
        public string TargetSystemName { get; set; }

        [JsonProperty("visitedSystemIds")]
        public List<string> VisitedSystemIds { get; set; } = new List<string>();

        [JsonProperty("visitedSystemNames")]
        public List<string> VisitedSystemNames { get; set; } = new List<string>();
    }

    public sealed class ShipInfo
    {
        [JsonProperty("curDropship")]
        public string CurDropship { get; set; }

        [JsonProperty("curDropshipDefId")]
        public string CurDropshipDefId { get; set; }

        [JsonProperty("curDropshipName")]
        public string CurDropshipName { get; set; }

        [JsonProperty("purchasedUpgrades")]
        public List<string> PurchasedUpgrades { get; set; } = new List<string>();

        [JsonProperty("shipLoanMonths")]
        public int ShipLoanMonths { get; set; }

        [JsonProperty("shipLoanMonthlyPayment")]
        public int ShipLoanMonthlyPayment { get; set; }

        [JsonProperty("spriteFile", NullValueHandling = NullValueHandling.Ignore)]
        public string SpriteFile { get; set; }

        [JsonProperty("fluffFile", NullValueHandling = NullValueHandling.Ignore)]
        public string FluffFile { get; set; }
    }

    public sealed class ReputationEntry
    {
        [JsonProperty("factionId")]
        public string FactionId { get; set; } = string.Empty;

        [JsonProperty("rawValue")]
        public int RawValue { get; set; }

        [JsonProperty("hbsBand")]
        public string HbsBand { get; set; }
    }

    public sealed class PersonnelEntry
    {
        [JsonProperty("guid")]
        public string Guid { get; set; } = string.Empty;

        [JsonProperty("descriptionId")]
        public string DescriptionId { get; set; }

        [JsonProperty("isCommander")]
        public bool IsCommander { get; set; }

        [JsonProperty("isDeceased")]
        public bool IsDeceased { get; set; }

        [JsonProperty("firstName")]
        public string FirstName { get; set; }

        [JsonProperty("lastName")]
        public string LastName { get; set; }

        [JsonProperty("callsign")]
        public string Callsign { get; set; } = string.Empty;

        [JsonProperty("gender")]
        public string Gender { get; set; }

        [JsonProperty("factionId")]
        public string FactionId { get; set; }

        [JsonProperty("age")]
        public int? Age { get; set; }

        [JsonProperty("biography")]
        public string Biography { get; set; }

        [JsonProperty("dateOfHireDay")]
        public int? DateOfHireDay { get; set; }

        [JsonProperty("baseGunnery")]
        public int BaseGunnery { get; set; }

        [JsonProperty("bonusGunnery")]
        public int BonusGunnery { get; set; }

        [JsonProperty("effectiveGunnery")]
        public int EffectiveGunnery { get; set; }

        [JsonProperty("basePiloting")]
        public int BasePiloting { get; set; }

        [JsonProperty("bonusPiloting")]
        public int BonusPiloting { get; set; }

        [JsonProperty("effectivePiloting")]
        public int EffectivePiloting { get; set; }

        [JsonProperty("baseGuts")]
        public int BaseGuts { get; set; }

        [JsonProperty("bonusGuts")]
        public int BonusGuts { get; set; }

        [JsonProperty("effectiveGuts")]
        public int EffectiveGuts { get; set; }

        [JsonProperty("baseTactics")]
        public int BaseTactics { get; set; }

        [JsonProperty("bonusTactics")]
        public int BonusTactics { get; set; }

        [JsonProperty("effectiveTactics")]
        public int EffectiveTactics { get; set; }

        [JsonProperty("experienceSpent")]
        public int ExperienceSpent { get; set; }

        [JsonProperty("experienceUnspent")]
        public int ExperienceUnspent { get; set; }

        [JsonProperty("injuries")]
        public int Injuries { get; set; }

        [JsonProperty("health")]
        public int Health { get; set; }

        [JsonProperty("bonusHealth")]
        public int BonusHealth { get; set; }

        [JsonProperty("lethalInjury")]
        public bool LethalInjury { get; set; }

        [JsonProperty("timeoutRemaining")]
        public int TimeoutRemaining { get; set; }

        [JsonProperty("mechsKilled")]
        public int MechsKilled { get; set; }

        [JsonProperty("othersKilled")]
        public int OthersKilled { get; set; }

        [JsonProperty("abilityDefNames")]
        public List<string> AbilityDefNames { get; set; } = new List<string>();

        [JsonProperty("pilotTags")]
        public List<string> PilotTags { get; set; } = new List<string>();

        [JsonProperty("portrait")]
        public PortraitInfo Portrait { get; set; }
    }

    public sealed class PortraitInfo
    {
        public const string StatusRendered = "rendered";
        public const string StatusSpriteFallback = "sprite_fallback";
        public const string StatusUnavailable = "unavailable";

        [JsonProperty("iconId")]
        public string IconId { get; set; }

        [JsonProperty("portraitSettingsId")]
        public string PortraitSettingsId { get; set; }

        [JsonProperty("renderedFile")]
        public string RenderedFile { get; set; }

        [JsonProperty("renderStatus")]
        public string RenderStatus { get; set; } = StatusUnavailable;

        [JsonProperty("renderError")]
        public string RenderError { get; set; }
    }

    public sealed class TechsInfo
    {
        [JsonProperty("mechTechs")]
        public List<TechEntry> MechTechs { get; set; } = new List<TechEntry>();

        [JsonProperty("medTechs")]
        public List<TechEntry> MedTechs { get; set; } = new List<TechEntry>();
    }

    public sealed class TechEntry
    {
        [JsonProperty("id")]
        public string Id { get; set; } = string.Empty;

        [JsonProperty("name")]
        public string Name { get; set; } = string.Empty;

        [JsonProperty("details")]
        public string Details { get; set; }

        [JsonProperty("skill")]
        public int Skill { get; set; }
    }

    public sealed class UnitEntry
    {
        public const string ReadyStateActive = "active";
        public const string ReadyStateReadying = "readying";

        public const string KindMech = "mech";
        public const string KindVehicle = "vehicle";
        public const string KindAerospace = "aerospace";

        public const string StockStatusStock = "stock";
        public const string StockStatusModified = "modified";
        public const string StockStatusUnknown = "unknown";

        [JsonProperty("guid")]
        public string Guid { get; set; } = string.Empty;

        [JsonProperty("baySlot")]
        public int BaySlot { get; set; }

        [JsonProperty("readyState")]
        public string ReadyState { get; set; } = ReadyStateActive;

        [JsonProperty("unitKind")]
        public string UnitKind { get; set; } = KindMech;

        [JsonProperty("defId")]
        public string DefId { get; set; }

        [JsonProperty("chassisId")]
        public string ChassisId { get; set; }

        [JsonProperty("uiName")]
        public string UiName { get; set; }

        [JsonProperty("name")]
        public string Name { get; set; }

        [JsonProperty("unitRole")]
        public string UnitRole { get; set; }

        [JsonProperty("tonnage")]
        public float Tonnage { get; set; }

        [JsonProperty("initialTonnage")]
        public float InitialTonnage { get; set; }

        [JsonProperty("weightClass")]
        public string WeightClass { get; set; }

        [JsonProperty("topSpeed")]
        public float TopSpeed { get; set; }

        [JsonProperty("walkVelocity")]
        public float WalkVelocity { get; set; }

        [JsonProperty("sprintVelocity")]
        public float SprintVelocity { get; set; }

        [JsonProperty("maxJumpjets")]
        public int MaxJumpjets { get; set; }

        [JsonProperty("chassisHeatsinks")]
        public int ChassisHeatsinks { get; set; }

        [JsonProperty("stockDiffStatus")]
        public string StockDiffStatus { get; set; } = StockStatusUnknown;

        [JsonProperty("tags")]
        public List<string> Tags { get; set; } = new List<string>();

        [JsonProperty("locations")]
        public List<UnitLocationEntry> Locations { get; set; } = new List<UnitLocationEntry>();

        [JsonProperty("inventory")]
        public List<UnitComponentEntry> Inventory { get; set; } = new List<UnitComponentEntry>();
    }

    public sealed class UnitLocationEntry
    {
        [JsonProperty("location")]
        public string Location { get; set; } = string.Empty;

        [JsonProperty("currentArmor")]
        public float CurrentArmor { get; set; }

        [JsonProperty("assignedArmor")]
        public float AssignedArmor { get; set; }

        [JsonProperty("maxArmor")]
        public float? MaxArmor { get; set; }

        [JsonProperty("currentRearArmor")]
        public float? CurrentRearArmor { get; set; }

        [JsonProperty("assignedRearArmor")]
        public float? AssignedRearArmor { get; set; }

        [JsonProperty("maxRearArmor")]
        public float? MaxRearArmor { get; set; }

        [JsonProperty("currentInternalStructure")]
        public float CurrentInternalStructure { get; set; }

        [JsonProperty("maxInternalStructure")]
        public float? MaxInternalStructure { get; set; }

        [JsonProperty("damageLevel")]
        public string DamageLevel { get; set; } = "Functional";
    }

    public sealed class UnitComponentEntry
    {
        [JsonProperty("componentDefId")]
        public string ComponentDefId { get; set; } = string.Empty;

        [JsonProperty("componentDefType")]
        public string ComponentDefType { get; set; } = string.Empty;

        [JsonProperty("uiName")]
        public string UiName { get; set; }

        [JsonProperty("mountedLocation")]
        public string MountedLocation { get; set; } = string.Empty;

        [JsonProperty("damageLevel")]
        public string DamageLevel { get; set; } = "Functional";

        [JsonProperty("hardpointSlot")]
        public int HardpointSlot { get; set; } = -1;

        [JsonProperty("isFixed")]
        public bool IsFixed { get; set; }

        [JsonProperty("tonnage")]
        public float? Tonnage { get; set; }

        [JsonProperty("inventorySize")]
        public int? InventorySize { get; set; }

        [JsonProperty("category")]
        public string Category { get; set; }

        [JsonProperty("weaponSubType")]
        public string WeaponSubType { get; set; }

        [JsonProperty("ammoCapacity")]
        public int? AmmoCapacity { get; set; }

        [JsonProperty("ammoCategoryId")]
        public string AmmoCategoryId { get; set; }
    }

    public sealed class DropPairingEntry
    {
        [JsonProperty("slotIndex")]
        public int SlotIndex { get; set; }

        [JsonProperty("unitGuid")]
        public string UnitGuid { get; set; }

        [JsonProperty("pilotGuid")]
        public string PilotGuid { get; set; }
    }
}
