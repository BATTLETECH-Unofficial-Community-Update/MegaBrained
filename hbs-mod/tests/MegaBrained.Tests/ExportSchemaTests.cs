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
using System.IO;
using System.Linq;
using Newtonsoft.Json;
using Newtonsoft.Json.Linq;
using Xunit;

namespace MegaBrained.Tests
{
    public sealed class ExportSchemaTests
    {
        private static string FindRepoSchemaPath(string fileName)
        {
            string dir = AppContext.BaseDirectory;
            for (int i = 0; i < 8 && !string.IsNullOrEmpty(dir); i++)
            {
                string candidate = Path.Combine(dir, "schema", fileName);
                if (File.Exists(candidate))
                {
                    return candidate;
                }

                dir = Directory.GetParent(dir)?.FullName;
            }

            throw new FileNotFoundException($"Could not locate schema/{fileName} above {AppContext.BaseDirectory}");
        }

        [Fact]
        public void SampleHbsExport_RoundTripsWithoutDataLoss()
        {
            string samplePath = FindRepoSchemaPath("sample-hbs-export.json");
            string originalJson = File.ReadAllText(samplePath);

            HbsExportSnapshot snapshot = JsonConvert.DeserializeObject<HbsExportSnapshot>(originalJson);

            Assert.NotNull(snapshot);
            Assert.Equal("hbs-export/v1", snapshot.SchemaVersion);
            Assert.Equal("ucu7", snapshot.Source.RuntimeKind);
            Assert.Equal("CAREER", snapshot.Source.SimGameMode);
            Assert.Equal("Markham's Marauders", snapshot.Company.Name);
            Assert.Equal(142, snapshot.Company.DaysPassed);
            Assert.Equal("#1F4E79", snapshot.Company.Heraldry.PrimaryColor);
            Assert.Equal("Detroit", snapshot.Location.CurrentSystemName);
            Assert.Equal("Leopard", snapshot.Ship.CurDropship);
            Assert.Equal(9, snapshot.Reputation.Count);
            Assert.Equal(5, snapshot.Personnel.Count);
            Assert.True(snapshot.Personnel[0].IsCommander);
            Assert.Single(snapshot.Techs.MechTechs);
            Assert.Single(snapshot.Techs.MedTechs);
            Assert.Equal(5, snapshot.Units.Count);
            Assert.Equal(4, snapshot.LastDropPairing.Count);

            string reserialized = JsonConvert.SerializeObject(snapshot, Formatting.Indented);
            JObject expectedObj = JObject.Parse(originalJson);
            JObject actualObj = JObject.Parse(reserialized);

            AssertJsonEquivalent(expectedObj, actualObj, "$");
        }

        private static void AssertJsonEquivalent(JToken expected, JToken actual, string path)
        {
            if (IsNumeric(expected) && IsNumeric(actual))
            {
                Assert.True(
                    Math.Abs(expected.Value<double>() - actual.Value<double>()) < 1e-4,
                    $"Numeric mismatch at {path}: expected {expected}, actual {actual}");
                return;
            }

            Assert.Equal(expected.Type, actual.Type);

            if (expected is JObject expObj && actual is JObject actObj)
            {
                var expProps = expObj.Properties().ToDictionary(p => p.Name, p => p.Value);
                var actProps = actObj.Properties().ToDictionary(p => p.Name, p => p.Value);

                Assert.Equal(expProps.Count, actProps.Count);
                foreach (KeyValuePair<string, JToken> kvp in expProps)
                {
                    Assert.True(actProps.ContainsKey(kvp.Key), $"Missing property '{kvp.Key}' at {path}");
                    AssertJsonEquivalent(kvp.Value, actProps[kvp.Key], path + "." + kvp.Key);
                }
            }
            else if (expected is JArray expArr && actual is JArray actArr)
            {
                Assert.Equal(expArr.Count, actArr.Count);
                for (int i = 0; i < expArr.Count; i++)
                {
                    AssertJsonEquivalent(expArr[i], actArr[i], $"{path}[{i}]");
                }
            }
            else
            {
                Assert.True(JToken.DeepEquals(expected, actual), $"Value mismatch at {path}: expected {expected}, actual {actual}");
            }
        }

        private static bool IsNumeric(JToken token)
        {
            return token.Type == JTokenType.Integer || token.Type == JTokenType.Float;
        }

        [Fact]
        public void SerializedSnapshot_SatisfiesSchemaRequiredPropertiesAndCamelCaseKeys()
        {
            string schemaPath = FindRepoSchemaPath("hbs-export-v1.schema.json");
            JObject schema = JObject.Parse(File.ReadAllText(schemaPath));

            var snapshot = new HbsExportSnapshot
            {
                ExportedAtUtc = "2027-01-01T04:00:00Z",
                Source = new SourceInfo
                {
                    GameVersion = "1.9.1-686R",
                    RuntimeKind = "retail",
                    ExporterVersion = "0.1.0",
                    SimGameMode = "CAREER",
                    InstanceGuid = "guid-1"
                },
                Company = new CompanyInfo
                {
                    Name = "Test Company",
                    CampaignStartDate = "3025-01-01",
                    DaysPassed = 10,
                    CurrentDate = "3025-01-11",
                    Funds = 500000,
                    Heraldry = new HeraldryInfo
                    {
                        Id = "heraldry_1",
                        Name = "Test Company",
                        PrimaryColor = SnapshotHelpers.ToHexRgb(0.12f, 0.31f, 0.47f)
                    }
                },
                Reputation = new List<ReputationEntry>
                {
                    new ReputationEntry
                    {
                        FactionId = "Davion",
                        RawValue = 45,
                        HbsBand = SnapshotHelpers.ClassifyHbsReputationBand(45)
                    }
                },
                Personnel = new List<PersonnelEntry>
                {
                    new PersonnelEntry
                    {
                        Guid = "p-1",
                        Callsign = "Vanguard",
                        IsCommander = true,
                        EffectiveGunnery = 5,
                        EffectivePiloting = 4,
                        EffectiveGuts = 4,
                        EffectiveTactics = 6,
                        Portrait = new PortraitInfo
                        {
                            RenderStatus = PortraitInfo.StatusRendered,
                            RenderedFile = "portraits/vanguard.png"
                        }
                    }
                },
                Units = new List<UnitEntry>
                {
                    new UnitEntry
                    {
                        Guid = "u-1",
                        BaySlot = 0,
                        ReadyState = UnitEntry.ReadyStateActive,
                        UnitKind = UnitEntry.KindMech,
                        StockDiffStatus = UnitEntry.StockStatusStock,
                        Locations = new List<UnitLocationEntry>
                        {
                            new UnitLocationEntry
                            {
                                Location = "CenterTorso",
                                CurrentArmor = 100,
                                AssignedArmor = 100,
                                CurrentInternalStructure = 80,
                                DamageLevel = "Functional"
                            }
                        },
                        Inventory = new List<UnitComponentEntry>
                        {
                            new UnitComponentEntry
                            {
                                ComponentDefId = "Weapon_Laser_MediumLaser_0-STOCK",
                                ComponentDefType = "Weapon",
                                MountedLocation = "CenterTorso",
                                DamageLevel = "Functional"
                            }
                        }
                    }
                },
                LastDropPairing = new List<DropPairingEntry>
                {
                    new DropPairingEntry { SlotIndex = 0, UnitGuid = "u-1", PilotGuid = "p-1" }
                }
            };

            JObject json = JObject.Parse(JsonConvert.SerializeObject(snapshot));

            AssertSchemaKeysMatch(schema, json, "$");
            AssertSchemaKeysMatch((JObject)schema["properties"]["source"], (JObject)json["source"], "$.source");
            AssertSchemaKeysMatch((JObject)schema["properties"]["company"], (JObject)json["company"], "$.company");
            AssertSchemaKeysMatch((JObject)schema["properties"]["company"]["properties"]["heraldry"], (JObject)json["company"]["heraldry"], "$.company.heraldry");
            AssertSchemaKeysMatch((JObject)schema["properties"]["location"], (JObject)json["location"], "$.location");
            AssertSchemaKeysMatch((JObject)schema["properties"]["ship"], (JObject)json["ship"], "$.ship");
            AssertSchemaKeysMatch((JObject)schema["properties"]["reputation"]["items"], (JObject)json["reputation"][0], "$.reputation[0]");
            AssertSchemaKeysMatch((JObject)schema["properties"]["personnel"]["items"], (JObject)json["personnel"][0], "$.personnel[0]");
            AssertSchemaKeysMatch((JObject)schema["properties"]["personnel"]["items"]["properties"]["portrait"], (JObject)json["personnel"][0]["portrait"], "$.personnel[0].portrait");
            AssertSchemaKeysMatch((JObject)schema["properties"]["techs"], (JObject)json["techs"], "$.techs");
            AssertSchemaKeysMatch((JObject)schema["properties"]["units"]["items"], (JObject)json["units"][0], "$.units[0]");
            AssertSchemaKeysMatch((JObject)schema["properties"]["units"]["items"]["properties"]["locations"]["items"], (JObject)json["units"][0]["locations"][0], "$.units[0].locations[0]");
            AssertSchemaKeysMatch((JObject)schema["properties"]["units"]["items"]["properties"]["inventory"]["items"], (JObject)json["units"][0]["inventory"][0], "$.units[0].inventory[0]");
            AssertSchemaKeysMatch((JObject)schema["properties"]["lastDropPairing"]["items"], (JObject)json["lastDropPairing"][0], "$.lastDropPairing[0]");
        }

        private static void AssertSchemaKeysMatch(JObject schemaNode, JObject instance, string path)
        {
            var allowed = new HashSet<string>(((JObject)schemaNode["properties"]).Properties().Select(p => p.Name));
            var actual = new HashSet<string>(instance.Properties().Select(p => p.Name));

            // Every serialized property must be defined in the JSON schema (no typos/PascalCase leaks).
            foreach (string key in actual)
            {
                Assert.True(allowed.Contains(key), $"Unexpected property '{key}' at {path} not present in hbs-export-v1.schema.json.");
            }

            // Every required property in the schema must be present in the serialized object.
            if (schemaNode["required"] is JArray required)
            {
                foreach (JToken req in required)
                {
                    string reqName = req.Value<string>();
                    Assert.True(actual.Contains(reqName), $"Required property '{reqName}' missing at {path}.");
                }
            }
        }

        [Fact]
        public void ToHexRgb_FormatsAndClampsCorrectly()
        {
            Assert.Equal("#000000", SnapshotHelpers.ToHexRgb(0f, 0f, 0f));
            Assert.Equal("#FFFFFF", SnapshotHelpers.ToHexRgb(1f, 1f, 1f));
            Assert.Equal("#FF0080", SnapshotHelpers.ToHexRgb(1.5f, -0.2f, 0.5f));
            Assert.Equal("#000000", SnapshotHelpers.ToHexRgb(float.NaN, 0f, 0f));
        }

        [Fact]
        public void ShipInfo_OptionalArtFields_RoundTripAndOmitWhenNull()
        {
            var withoutArt = new ShipInfo { CurDropship = "Leopard" };
            string jsonWithout = JsonConvert.SerializeObject(withoutArt);
            Assert.DoesNotContain("spriteFile", jsonWithout);
            Assert.DoesNotContain("fluffFile", jsonWithout);

            var withArt = new ShipInfo
            {
                CurDropship = "Argo",
                SpriteFile = "ship/argo-sprite.png",
                FluffFile = "ship/argo-fluff.png"
            };
            string jsonWith = JsonConvert.SerializeObject(withArt);
            ShipInfo roundTripped = JsonConvert.DeserializeObject<ShipInfo>(jsonWith);
            Assert.Equal("ship/argo-sprite.png", roundTripped.SpriteFile);
            Assert.Equal("ship/argo-fluff.png", roundTripped.FluffFile);
        }
    }
}
