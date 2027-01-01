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
using System.IO;
using System.Reflection;
using BattleTech;
using HarmonyLib;
using HBS;
using HBS.Logging;

namespace MegaBrained
{
    /// <summary>
    /// ModTek entry point and Harmony bootstrap for MegaBrained.
    /// </summary>
    public static class ModEntry
    {
        public const string HarmonyId = "io.github.megabrained.hbs";

        /// <summary>
        /// Version stamped on the assembly by the build, so exports always name the release that wrote them.
        /// </summary>
        public static readonly string ModVersion = typeof(ModEntry).Assembly.GetName().Version.ToString(3);

        private static readonly ILog Logger = HBS.Logging.Logger.GetLogger("MegaBrained", LogLevel.Log);

        public static ModSettings Settings { get; private set; } = new ModSettings();

        public static string ModDirectory { get; private set; } = string.Empty;

        /// <summary>
        /// ModTek entry point invoked when the mod assembly loads.
        /// </summary>
        public static void Init(string modDirectory, string settingsJSON)
        {
            ModDirectory = string.IsNullOrWhiteSpace(modDirectory)
                ? Directory.GetCurrentDirectory()
                : Path.GetFullPath(modDirectory);
            Settings = ModSettings.ParseJson(settingsJSON, LogWarning);

            try
            {
                var harmony = new Harmony(HarmonyId);
                PatchType(harmony, typeof(OptionsMenuPatch));
                PatchType(harmony, typeof(SimGameLifecyclePatch));

                LogInfo(
                    $"Initialized v{ModVersion} (MenuButton={Settings.ShowOptionsMenuButton}, "
                    + $"Hotkey={(Settings.EnableHotkey ? Settings.Hotkey : "disabled")}, "
                    + $"Portraits={Settings.ExportPortraits}@{Settings.PortraitSize}px, "
                    + $"IncludeGraveyard={Settings.IncludeGraveyard})");
            }
            catch (Exception ex)
            {
                LogError("Failed to initialize MegaBrained Harmony patches: " + ex);
            }
        }

        private static void PatchType(Harmony harmony, Type containerType)
        {
            foreach (Type nested in containerType.GetNestedTypes(BindingFlags.Public | BindingFlags.NonPublic))
            {
                if (nested.IsDefined(typeof(HarmonyPatch), inherit: false))
                {
                    harmony.CreateClassProcessor(nested).Patch();
                }
            }
        }

        /// <summary>
        /// Safely retrieves the active <see cref="GameInstance"/> without triggering singleton errors
        /// before <see cref="UnityGameInstance"/> has initialized (important on Retail 1.9.1).
        /// </summary>
        internal static GameInstance TryGetGameInstance()
        {
            return SceneSingletonBehavior<UnityGameInstance>.HasInstance ? UnityGameInstance.BattleTechGame : null;
        }

        internal static void LogDebug(string message)
        {
            if (Settings.DebugLogging)
            {
                Logger.Log("[MegaBrained] " + message);
            }
        }

        internal static void LogInfo(string message)
        {
            Logger.Log("[MegaBrained] " + message);
        }

        internal static void LogWarning(string message)
        {
            Logger.LogWarning("[MegaBrained] " + message);
        }

        internal static void LogError(string message)
        {
            Logger.LogError("[MegaBrained] " + message);
        }
    }
}
