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
using System.Collections.Generic;
using Xunit;

namespace MegaBrained.Tests
{
    public sealed class ModSettingsTests
    {
        [Fact]
        public void Defaults_AreValidAndNormalized()
        {
            var settings = new ModSettings();
            settings.Normalize();

            Assert.True(settings.ShowOptionsMenuButton);
            Assert.Equal("EXPORT TO MEKHQ", settings.MenuButtonLabel);
            Assert.True(settings.EnableHotkey);
            Assert.Equal("Ctrl+Shift+E", settings.Hotkey);
            Assert.Equal(string.Empty, settings.ExportDirectory);
            Assert.False(settings.IncludeGraveyard);
            Assert.True(settings.ExportPortraits);
            Assert.Equal(256, settings.PortraitSize);
            Assert.Equal(5.0f, settings.PortraitTimeoutSeconds);
            Assert.False(settings.DebugLogging);
        }

        [Fact]
        public void ParseJson_AppliesModJsonSettingsAndClampsValues()
        {
            ModSettings loaded = ModSettings.ParseJson(
                "{\"IncludeGraveyard\": true, \"PortraitSize\": 100, \"PortraitTimeoutSeconds\": 120.0, \"MenuButtonLabel\": \"  EXPORT NOW  \"}",
                message => throw new InvalidOperationException(message));

            Assert.True(loaded.IncludeGraveyard);
            Assert.Equal(128, loaded.PortraitSize);
            Assert.Equal(60.0f, loaded.PortraitTimeoutSeconds);
            Assert.Equal("EXPORT NOW", loaded.MenuButtonLabel);
        }

        [Fact]
        public void ResolveExportRoot_DefaultsToDocumentsAndKeepsAnAbsoluteFolder()
        {
            string expected = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments), "MegaBrained");
            string absolute = Path.Combine(Path.GetTempPath(), "my-exports");

            Assert.Equal(Path.GetFullPath(expected), new ModSettings().ResolveExportRoot());
            Assert.Equal(
                Path.GetFullPath(Path.Combine(expected, "old")),
                new ModSettings { ExportDirectory = "old" }.ResolveExportRoot());
            Assert.Equal(Path.GetFullPath(absolute), new ModSettings { ExportDirectory = absolute }.ResolveExportRoot());
        }

        [Fact]
        public void ParseJson_ToleratesMalformedJsonWithWarning()
        {
            var warnings = new List<string>();
            ModSettings parsed = ModSettings.ParseJson("{ not valid json", warnings.Add);

            Assert.Single(warnings);
            Assert.Equal(ModSettings.DefaultMenuButtonLabel, parsed.MenuButtonLabel);
            Assert.Equal(ModSettings.DefaultPortraitSize, parsed.PortraitSize);
        }

        [Theory]
        [InlineData("Ctrl+Shift+E", true, true, false, "E")]
        [InlineData("control + alt + f9", true, false, true, "f9")]
        [InlineData("Shift+5", false, true, false, "Alpha5")]
        [InlineData("F10", false, false, false, "F10")]
        public void TryParseHotkey_ParsesValidBindings(
            string text,
            bool ctrl,
            bool shift,
            bool alt,
            string expectedKey)
        {
            Assert.True(ModSettings.TryParseHotkey(text, out HotkeyBinding binding));
            Assert.Equal(ctrl, binding.RequireCtrl);
            Assert.Equal(shift, binding.RequireShift);
            Assert.Equal(alt, binding.RequireAlt);
            Assert.Equal(expectedKey, binding.KeyName);
        }

        [Theory]
        [InlineData("")]
        [InlineData("   ")]
        [InlineData("Ctrl+Shift")]
        [InlineData("Ctrl+E+F")]
        public void TryParseHotkey_RejectsInvalidBindings(string text)
        {
            Assert.False(ModSettings.TryParseHotkey(text, out HotkeyBinding binding));
            Assert.Null(binding);
        }
    }
}
