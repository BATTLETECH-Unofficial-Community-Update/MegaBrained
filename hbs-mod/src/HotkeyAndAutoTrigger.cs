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
using BattleTech;
using BattleTech.UI;
using HarmonyLib;
using UnityEngine;

namespace MegaBrained
{
    /// <summary>
    /// Ensures the persistent <see cref="ExportRunner"/> and <see cref="HotkeyAndAutoTrigger"/> host
    /// spawns as soon as a SimGame campaign finishes attaching its UI.
    /// </summary>
    internal static class SimGameLifecyclePatch
    {
        [HarmonyPatch(typeof(SimGameState), "_OnAttachUXComplete")]
        internal static class OnAttachUxCompletePatch
        {
            public static void Postfix(SimGameState __instance)
            {
                if (__instance == null)
                {
                    return;
                }

                try
                {
                    ExportRunner.EnsureHost();
                }
                catch (Exception ex)
                {
                    ModEntry.LogWarning("Unable to initialize MegaBrained host on SimGame attach: " + ex.Message);
                }
            }
        }
    }

    /// <summary>
    /// Runtime watcher supporting:
    /// <list type="bullet">
    ///   <item>Configurable in-game hotkey (default <c>Ctrl+Shift+E</c>) in SimGame outside combat and text fields.</item>
    ///   <item>One-shot automated headless export when <c>MEGABRAINED_EXPORT_OUT</c> or <c>HBS_EXPORT_OUT</c> is set.</item>
    /// </list>
    /// </summary>
    internal sealed class HotkeyAndAutoTrigger : MonoBehaviour
    {
        public const string PrimaryEnvVar = "MEGABRAINED_EXPORT_OUT";
        public const string LegacyEnvVar = "HBS_EXPORT_OUT";
        public const string DelaySecondsEnvVar = "MEGABRAINED_EXPORT_DELAY_SECONDS";
        public const string OnRoomEnvVar = "MEGABRAINED_EXPORT_ON_ROOM";
        public const string AfterCombatEnvVar = "MEGABRAINED_EXPORT_AFTER_COMBAT";

        private const int AutoExportSettleFrames = 15;

        private string _parsedHotkeySource;
        private HotkeyBinding _hotkeyBinding;
        private KeyCode _hotkeyKeyCode = KeyCode.None;

        private string _envAutoOut;
        private bool _envRequireAfterCombat;
        private string _envWantRoom;
        private float _envDelaySeconds;
        private bool _autoExportTriggered;
        private bool _sawCombat;
        private int _readyFrames;
        private float _readySince = -1f;

        private void Awake()
        {
            string autoOut = Environment.GetEnvironmentVariable(PrimaryEnvVar);
            if (string.IsNullOrWhiteSpace(autoOut))
            {
                autoOut = Environment.GetEnvironmentVariable(LegacyEnvVar);
            }

            _envAutoOut = string.IsNullOrWhiteSpace(autoOut) ? null : autoOut.Trim();
            if (_envAutoOut == null)
            {
                return;
            }

            string afterCombatRaw = Environment.GetEnvironmentVariable(AfterCombatEnvVar);
            _envRequireAfterCombat = !string.IsNullOrWhiteSpace(afterCombatRaw)
                && (string.Equals(afterCombatRaw.Trim(), "1", StringComparison.Ordinal)
                    || string.Equals(afterCombatRaw.Trim(), "true", StringComparison.OrdinalIgnoreCase));

            string wantRoom = Environment.GetEnvironmentVariable(OnRoomEnvVar);
            _envWantRoom = string.IsNullOrWhiteSpace(wantRoom) ? null : wantRoom.Trim();

            string delayRaw = Environment.GetEnvironmentVariable(DelaySecondsEnvVar);
            if (!string.IsNullOrWhiteSpace(delayRaw)
                && float.TryParse(
                    delayRaw.Trim(),
                    System.Globalization.NumberStyles.Float,
                    System.Globalization.CultureInfo.InvariantCulture,
                    out float parsedDelay)
                && parsedDelay > 0f)
            {
                _envDelaySeconds = parsedDelay;
            }
        }

        private void Update()
        {
            GameInstance game = ModEntry.TryGetGameInstance();
            SimGameState sim = game?.Simulation;

            if (game != null && game.Combat != null)
            {
                _sawCombat = true;
            }

            if (sim == null || game.Combat != null)
            {
                _readyFrames = 0;
                _readySince = -1f;
                return;
            }

            if (TryProcessAutoExport(sim))
            {
                return;
            }

            TryProcessHotkey(sim);
        }

        private bool TryProcessAutoExport(SimGameState sim)
        {
            if (_autoExportTriggered || _envAutoOut == null)
            {
                return false;
            }

            if (!sim.UXAttached || !sim.HasSimShipBeenSet || ExportRunner.IsExporting)
            {
                _readyFrames = 0;
                _readySince = -1f;
                return false;
            }

            if (_envRequireAfterCombat && !_sawCombat)
            {
                _readyFrames = 0;
                _readySince = -1f;
                return false;
            }

            if (_envWantRoom != null
                && !string.Equals(sim.CurRoomState.ToString(), _envWantRoom, StringComparison.OrdinalIgnoreCase))
            {
                _readyFrames = 0;
                _readySince = -1f;
                return false;
            }

            _readyFrames++;
            if (_readyFrames < AutoExportSettleFrames)
            {
                return false;
            }

            if (_readySince < 0f)
            {
                _readySince = Time.realtimeSinceStartup;
            }

            if ((Time.realtimeSinceStartup - _readySince) < _envDelaySeconds)
            {
                return false;
            }

            _autoExportTriggered = true;
            ModEntry.LogInfo($"Headless auto-export env var detected; exporting to '{_envAutoOut}'.");
            ExportRunner.RequestHeadlessExport(sim, _envAutoOut);
            return true;
        }

        private void TryProcessHotkey(SimGameState sim)
        {
            ModSettings settings = ModEntry.Settings;
            if (settings == null || !settings.EnableHotkey || ExportRunner.IsExporting)
            {
                return;
            }

            if (!sim.UXAttached || !sim.HasSimShipBeenSet)
            {
                return;
            }

            if (SimGameOptionsMenu.isUp)
            {
                return;
            }

            if (UnityInputBridge.IsTextInputFocused())
            {
                return;
            }

            EnsureHotkeyParsed(settings.Hotkey);
            if (_hotkeyBinding == null || _hotkeyKeyCode == KeyCode.None)
            {
                return;
            }

            if (UnityInputBridge.IsHotkeyTriggered(_hotkeyBinding, _hotkeyKeyCode))
            {
                ModEntry.LogDebug($"Hotkey '{settings.Hotkey}' triggered interactive export.");
                ExportRunner.RequestInteractiveExport(sim);
            }
        }

        private void EnsureHotkeyParsed(string hotkeyText)
        {
            if (string.Equals(_parsedHotkeySource, hotkeyText, StringComparison.Ordinal))
            {
                return;
            }

            _parsedHotkeySource = hotkeyText;
            _hotkeyBinding = null;
            _hotkeyKeyCode = KeyCode.None;

            if (!ModSettings.TryParseHotkey(hotkeyText, out HotkeyBinding parsed))
            {
                ModEntry.LogWarning($"Invalid Hotkey setting '{hotkeyText}'; hotkey disabled.");
                return;
            }

            if (!UnityInputBridge.TryParseKeyCode(parsed.KeyName, out KeyCode keyCode))
            {
                ModEntry.LogWarning($"Unknown Unity KeyCode '{parsed.KeyName}' in Hotkey '{hotkeyText}'; hotkey disabled.");
                return;
            }

            _hotkeyBinding = parsed;
            _hotkeyKeyCode = keyCode;
        }
    }
}
