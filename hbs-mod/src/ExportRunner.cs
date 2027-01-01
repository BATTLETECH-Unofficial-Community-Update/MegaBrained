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
using System.IO;
using System.Text;
using BattleTech;
using BattleTech.UI;
using Newtonsoft.Json;
using UnityEngine;

namespace MegaBrained
{
    /// <summary>
    /// Coordinates interactive and headless campaign exports: confirmation dialog, asynchronous
    /// portrait capture coroutine, atomic JSON writing, and completion summary popup.
    /// </summary>
    internal sealed class ExportRunner : MonoBehaviour
    {
        private const string HostObjectName = "MegaBrained_RuntimeHost";
        private static readonly UTF8Encoding Utf8NoBom = new UTF8Encoding(encoderShouldEmitUTF8Identifier: false);

        private static ExportRunner _instance;
        private bool _isExporting;

        public static bool IsExporting => _instance != null && _instance._isExporting;

        public static ExportRunner EnsureHost()
        {
            if (_instance != null)
            {
                return _instance;
            }

            GameObject existing = GameObject.Find(HostObjectName);
            if (existing != null)
            {
                _instance = existing.GetComponent<ExportRunner>() ?? existing.AddComponent<ExportRunner>();
                if (existing.GetComponent<HotkeyAndAutoTrigger>() == null)
                {
                    existing.AddComponent<HotkeyAndAutoTrigger>();
                }

                return _instance;
            }

            var host = new GameObject(HostObjectName);
            DontDestroyOnLoad(host);
            _instance = host.AddComponent<ExportRunner>();
            host.AddComponent<HotkeyAndAutoTrigger>();
            ModEntry.LogDebug("Created persistent MegaBrained runtime host.");
            return _instance;
        }

        /// <summary>
        /// Opens a <see cref="GenericPopupBuilder"/> confirmation dialog (with an editable export folder
        /// label) and begins an asynchronous export when the player confirms.
        /// </summary>
        public static void RequestInteractiveExport(SimGameState sim)
        {
            if (sim == null)
            {
                ModEntry.LogWarning("Cannot export: no active SimGameState.");
                return;
            }

            ExportRunner runner = EnsureHost();
            if (runner._isExporting)
            {
                ShowPopup(
                    "EXPORT IN PROGRESS",
                    "A MegaBrained campaign export is already running. Please wait for it to finish.",
                    "OK");
                return;
            }

            string companyName = sim.Player1sMercUnitHeraldryDef?.Description?.Name ?? "Campaign";
            string defaultFolder = SnapshotHelpers.BuildDefaultExportFolderName(companyName, sim.DaysPassed);
            string baseRoot = ResolveInteractiveExportRoot(ModEntry.Settings);

            string body =
                $"Export '{companyName}' (Day {sim.DaysPassed}) to an hbs-export/v1 snapshot for MekHQ.\n\n"
                + $"Destination root:\n{baseRoot}\n\n"
                + "Enter a folder name below (or leave the default) and select Confirm to export.";

            try
            {
                GenericPopupBuilder.Create("EXPORT TO MEKHQ", body)
                    .CancelOnEscape()
                    .AddFader(null)
                    .AddButton("Cancel")
                    .AddInput(
                        string.Empty,
                        inputValue =>
                        {
                            string folderName = SnapshotHelpers.SanitizeFileSystemSlug(
                                string.IsNullOrWhiteSpace(inputValue) ? defaultFolder : inputValue,
                                fallback: defaultFolder,
                                maxLength: 64);
                            string exportDir = Path.Combine(baseRoot, folderName);
                            string jsonPath = Path.Combine(exportDir, "hbs-export.json");
                            runner.StartExport(sim, exportDir, jsonPath, showPopups: true);
                        },
                        defaultFolder,
                        obscure: false,
                        alphanumeric: false)
                    .SetInputCharacterLimit(64)
                    .Render();
            }
            catch (Exception ex)
            {
                ModEntry.LogError("Failed to display confirmation popup; falling back to direct export: " + ex);
                string exportDir = Path.Combine(baseRoot, defaultFolder);
                runner.StartExport(sim, exportDir, Path.Combine(exportDir, "hbs-export.json"), showPopups: true);
            }
        }

        /// <summary>
        /// Triggers a non-interactive export (no blocking modal dialogs) to <paramref name="targetPath"/>.
        /// If <paramref name="targetPath"/> ends with <c>.json</c>, writes directly to that file and places
        /// portraits beside it; otherwise treats it as an output directory containing <c>hbs-export.json</c>.
        /// </summary>
        public static void RequestHeadlessExport(SimGameState sim, string targetPath)
        {
            if (sim == null)
            {
                ModEntry.LogWarning("Headless export skipped: SimGameState is null.");
                return;
            }

            if (string.IsNullOrWhiteSpace(targetPath))
            {
                ModEntry.LogWarning("Headless export skipped: target path is empty.");
                return;
            }

            ExportRunner runner = EnsureHost();
            if (runner._isExporting)
            {
                ModEntry.LogWarning("Headless export skipped: another export is already in progress.");
                return;
            }

            string expanded = Environment.ExpandEnvironmentVariables(targetPath.Trim());
            string exportDir;
            string jsonPath;

            if (expanded.EndsWith(".json", StringComparison.OrdinalIgnoreCase))
            {
                jsonPath = Path.GetFullPath(expanded);
                exportDir = Path.GetDirectoryName(jsonPath) ?? Directory.GetCurrentDirectory();
            }
            else
            {
                exportDir = Path.GetFullPath(expanded);
                jsonPath = Path.Combine(exportDir, "hbs-export.json");
            }

            runner.StartExport(sim, exportDir, jsonPath, showPopups: false);
        }

        private void StartExport(SimGameState sim, string exportDir, string jsonPath, bool showPopups)
        {
            if (_isExporting)
            {
                return;
            }

            _isExporting = true;
            StartCoroutine(RunExportCoroutine(sim, exportDir, jsonPath, showPopups));
        }

        private IEnumerator RunExportCoroutine(SimGameState sim, string exportDir, string jsonPath, bool showPopups)
        {
            ModSettings settings = ModEntry.Settings ?? new ModSettings();
            var portraitSummary = new PortraitExportSummary();
            SnapshotBuildResult buildResult = null;
            Exception fatalError = null;

            ModEntry.LogInfo($"Starting campaign export to '{jsonPath}' (interactive={showPopups})...");

            try
            {
                Directory.CreateDirectory(exportDir);
                buildResult = SimGameSnapshotBuilder.Build(sim, settings);
            }
            catch (Exception ex)
            {
                fatalError = ex;
            }

            if (fatalError == null && buildResult != null)
            {
                try
                {
                    ShipArtExporter.ExportShipArt(buildResult.Snapshot, exportDir);
                }
                catch (Exception ex)
                {
                    ModEntry.LogWarning("Ship artwork export skipped due to error: " + ex.Message);
                }
            }

            if (fatalError == null && buildResult != null && settings.ExportPortraits)
            {
                yield return StartCoroutine(
                    PortraitExporter.ExportPortraitsCoroutine(
                        sim,
                        buildResult.Snapshot,
                        buildResult.PortraitTargets,
                        exportDir,
                        settings,
                        portraitSummary));
            }
            else if (fatalError == null && buildResult != null)
            {
                portraitSummary.UnavailableCount = buildResult.Snapshot.Personnel.Count;
            }

            if (fatalError == null && buildResult != null)
            {
                try
                {
                    string json = JsonConvert.SerializeObject(buildResult.Snapshot, Formatting.Indented);
                    string tempPath = jsonPath + ".tmp";
                    File.WriteAllText(tempPath, json, Utf8NoBom);
                    if (File.Exists(jsonPath))
                    {
                        File.Delete(jsonPath);
                    }

                    File.Move(tempPath, jsonPath);
                }
                catch (Exception ex)
                {
                    fatalError = ex;
                }
            }

            _isExporting = false;

            if (fatalError != null)
            {
                ModEntry.LogError("Campaign export failed: " + fatalError);
                if (showPopups)
                {
                    ShowPopup(
                        "MEKHQ EXPORT FAILED",
                        $"MegaBrained could not complete the export:\n\n{fatalError.Message}\n\nSee the ModTek log for details.",
                        "OK");
                }

                yield break;
            }

            HbsExportSnapshot snap = buildResult.Snapshot;
            int pilotCount = snap.Personnel.Count;
            int unitCount = snap.Units.Count;
            int warningCount = snap.Warnings.Count;

            ModEntry.LogInfo(
                $"Export complete: '{jsonPath}' (pilots={pilotCount}, units={unitCount}, "
                + $"portraits={portraitSummary.RenderedCount} rendered / {portraitSummary.SpriteFallbackCount} fallback / "
                + $"{portraitSummary.UnavailableCount} unavailable, warnings={warningCount})");

            if (showPopups)
            {
                var sb = new StringBuilder();
                sb.AppendLine($"Saved campaign snapshot for '{snap.Company.Name}' (Day {snap.Company.DaysPassed}).");
                sb.AppendLine();
                sb.AppendLine($"Output folder:\n{exportDir}");
                sb.AppendLine();
                sb.AppendLine($"Personnel exported: {pilotCount}");
                sb.AppendLine($"Units exported: {unitCount}");
                sb.AppendLine(
                    $"Portraits: {portraitSummary.RenderedCount} rendered, "
                    + $"{portraitSummary.SpriteFallbackCount} sprite fallback, "
                    + $"{portraitSummary.UnavailableCount} unavailable");

                if (warningCount > 0)
                {
                    sb.AppendLine();
                    sb.AppendLine($"Warnings ({warningCount}):");
                    int maxShow = Math.Min(3, warningCount);
                    for (int i = 0; i < maxShow; i++)
                    {
                        sb.AppendLine(" - " + snap.Warnings[i]);
                    }

                    if (warningCount > maxShow)
                    {
                        sb.AppendLine($" ...and {warningCount - maxShow} more (see warnings in hbs-export.json).");
                    }
                }

                ShowPopup("MEKHQ EXPORT COMPLETE", sb.ToString().TrimEnd(), "OK");
            }
        }

        private static string ResolveInteractiveExportRoot(ModSettings settings)
        {
            if (settings != null && !string.IsNullOrWhiteSpace(settings.ExportDirectory))
            {
                string expanded = Environment.ExpandEnvironmentVariables(settings.ExportDirectory.Trim());
                if (Path.IsPathRooted(expanded))
                {
                    return Path.GetFullPath(expanded);
                }

                string modDir = string.IsNullOrWhiteSpace(ModEntry.ModDirectory)
                    ? Directory.GetCurrentDirectory()
                    : ModEntry.ModDirectory;
                return Path.GetFullPath(Path.Combine(modDir, expanded));
            }

            string defaultBase = string.IsNullOrWhiteSpace(ModEntry.ModDirectory)
                ? Directory.GetCurrentDirectory()
                : ModEntry.ModDirectory;
            return Path.GetFullPath(Path.Combine(defaultBase, "exports"));
        }

        private static void ShowPopup(string title, string body, string buttonLabel)
        {
            try
            {
                GenericPopupBuilder.Create(title, body)
                    .AddButton(buttonLabel)
                    .CancelOnEscape()
                    .AddFader(null)
                    .Render();
            }
            catch (Exception ex)
            {
                ModEntry.LogWarning($"Unable to display popup '{title}': {ex.Message}");
            }
        }
    }
}
