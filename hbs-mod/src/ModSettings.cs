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
using Newtonsoft.Json;

namespace MegaBrained
{
    /// <summary>
    /// Parsed hotkey binding (modifier flags plus key token matching <c>UnityEngine.KeyCode</c>).
    /// </summary>
    public sealed class HotkeyBinding
    {
        public bool RequireCtrl { get; set; }

        public bool RequireShift { get; set; }

        public bool RequireAlt { get; set; }

        public string KeyName { get; set; } = "E";
    }

    /// <summary>
    /// ModTek settings for MegaBrained, read from the <c>Settings</c> block of <c>mod.json</c>.
    /// </summary>
    public sealed class ModSettings
    {
        public const string DefaultMenuButtonLabel = "EXPORT TO MEKHQ";
        public const string DefaultHotkey = "Ctrl+Shift+E";
        public const int DefaultPortraitSize = 256;
        public const float DefaultPortraitTimeoutSeconds = 5.0f;

        public bool ShowOptionsMenuButton { get; set; } = true;

        public string MenuButtonLabel { get; set; } = DefaultMenuButtonLabel;

        public bool EnableHotkey { get; set; } = true;

        public string Hotkey { get; set; } = DefaultHotkey;

        public string ExportDirectory { get; set; } = string.Empty;

        public bool IncludeGraveyard { get; set; }

        public bool ExportPortraits { get; set; } = true;

        public int PortraitSize { get; set; } = DefaultPortraitSize;

        public float PortraitTimeoutSeconds { get; set; } = DefaultPortraitTimeoutSeconds;

        public bool DebugLogging { get; set; }

        /// <summary>
        /// Reads settings from the JSON that ModTek passes to the mod. Broken JSON is reported through
        /// <paramref name="logWarning"/> and leaves the defaults in place.
        /// </summary>
        public static ModSettings ParseJson(string json, Action<string> logWarning)
        {
            var settings = new ModSettings();
            if (!string.IsNullOrWhiteSpace(json))
            {
                try
                {
                    JsonConvert.PopulateObject(json, settings);
                }
                catch (JsonException ex)
                {
                    logWarning("Failed to parse the mod.json Settings block: " + ex.Message);
                }
            }

            settings.Normalize();
            return settings;
        }

        /// <summary>
        /// The folder that holds one folder per export: Documents/MegaBrained, or <see cref="ExportDirectory"/>. The default is not
        /// inside the mod's own folder, which mod managers and the UCU launcher delete when they update the mod.
        /// </summary>
        public string ResolveExportRoot()
        {
            string documents = Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments);

            // Path.Combine keeps an absolute ExportDirectory as it is.
            return Path.GetFullPath(Path.Combine(
                documents, "MegaBrained", Environment.ExpandEnvironmentVariables(ExportDirectory)));
        }

        public void Normalize()
        {
            if (string.IsNullOrWhiteSpace(MenuButtonLabel))
            {
                MenuButtonLabel = DefaultMenuButtonLabel;
            }
            else
            {
                MenuButtonLabel = MenuButtonLabel.Trim();
            }

            if (string.IsNullOrWhiteSpace(Hotkey))
            {
                Hotkey = DefaultHotkey;
            }
            else
            {
                Hotkey = Hotkey.Trim();
            }

            ExportDirectory = ExportDirectory?.Trim() ?? string.Empty;

            if (PortraitSize <= 64)
            {
                PortraitSize = 64;
            }
            else if (PortraitSize <= 128)
            {
                PortraitSize = 128;
            }
            else if (PortraitSize <= 256)
            {
                PortraitSize = 256;
            }
            else
            {
                PortraitSize = 512;
            }

            if (PortraitTimeoutSeconds < 0.5f || float.IsNaN(PortraitTimeoutSeconds) || float.IsInfinity(PortraitTimeoutSeconds))
            {
                PortraitTimeoutSeconds = DefaultPortraitTimeoutSeconds;
            }
            else if (PortraitTimeoutSeconds > 60.0f)
            {
                PortraitTimeoutSeconds = 60.0f;
            }
        }

        /// <summary>
        /// Parses a human-readable hotkey string such as <c>Ctrl+Shift+E</c> or <c>Alt+F9</c>.
        /// </summary>
        public static bool TryParseHotkey(string hotkeyText, out HotkeyBinding binding)
        {
            binding = null;
            if (string.IsNullOrWhiteSpace(hotkeyText))
            {
                return false;
            }

            string[] parts = hotkeyText.Split(new[] { '+' }, StringSplitOptions.RemoveEmptyEntries);
            if (parts.Length == 0)
            {
                return false;
            }

            bool ctrl = false;
            bool shift = false;
            bool alt = false;
            string keyName = null;

            foreach (string rawPart in parts)
            {
                string token = rawPart.Trim();
                if (token.Length == 0)
                {
                    continue;
                }

                if (token.Equals("Ctrl", StringComparison.OrdinalIgnoreCase)
                    || token.Equals("Control", StringComparison.OrdinalIgnoreCase))
                {
                    ctrl = true;
                }
                else if (token.Equals("Shift", StringComparison.OrdinalIgnoreCase))
                {
                    shift = true;
                }
                else if (token.Equals("Alt", StringComparison.OrdinalIgnoreCase))
                {
                    alt = true;
                }
                else
                {
                    if (keyName != null)
                    {
                        return false;
                    }

                    keyName = NormalizeKeyToken(token);
                }
            }

            if (string.IsNullOrEmpty(keyName))
            {
                return false;
            }

            binding = new HotkeyBinding
            {
                RequireCtrl = ctrl,
                RequireShift = shift,
                RequireAlt = alt,
                KeyName = keyName
            };
            return true;
        }

        private static string NormalizeKeyToken(string token)
        {
            if (token.Length == 1)
            {
                char ch = token[0];
                if (ch >= 'a' && ch <= 'z')
                {
                    return char.ToUpperInvariant(ch).ToString();
                }

                if (ch >= '0' && ch <= '9')
                {
                    return "Alpha" + ch;
                }
            }

            return token;
        }
    }
}
