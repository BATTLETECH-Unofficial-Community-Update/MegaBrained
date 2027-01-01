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
using UnityEngine;

namespace MegaBrained
{
    /// <summary>
    /// Extracts the local retail Argo textures from the running BattleTech client's Unity
    /// <c>Resources</c> into <c>&lt;exportDir&gt;/ship/</c> so the MekHQ converter can stage the
    /// player's own game art (unit hex sprite and TRO fluff image) without redistributing game
    /// assets in MegaBrained itself.
    /// </summary>
    internal static class ShipArtExporter
    {
        private const string ArgoSpriteResourcePath = "sprites/shipdiagram/uixTxrIndc_argoThumbnail";
        private const string ArgoFluffResourcePath = "textures/conversation/uixTxrConv_argo";

        public static void ExportShipArt(HbsExportSnapshot snapshot, string exportDirectory)
        {
            if (snapshot?.Ship == null || string.IsNullOrWhiteSpace(exportDirectory))
            {
                return;
            }

            if (!IsArgo(snapshot.Ship))
            {
                return;
            }

            string shipDir = Path.Combine(exportDirectory, "ship");
            try
            {
                Directory.CreateDirectory(shipDir);
            }
            catch (Exception ex)
            {
                ModEntry.LogWarning("Unable to create ship art export directory: " + ex.Message);
                return;
            }

            if (TryExportResourceTexture(ArgoSpriteResourcePath, Path.Combine(shipDir, "argo-sprite.png"), out string spriteErr))
            {
                snapshot.Ship.SpriteFile = "ship/argo-sprite.png";
            }
            else
            {
                ModEntry.LogDebug("Argo retail sprite texture unavailable: " + spriteErr);
            }

            if (TryExportResourceTexture(ArgoFluffResourcePath, Path.Combine(shipDir, "argo-fluff.png"), out string fluffErr))
            {
                snapshot.Ship.FluffFile = "ship/argo-fluff.png";
            }
            else
            {
                ModEntry.LogDebug("Argo retail fluff texture unavailable: " + fluffErr);
            }
        }

        private static bool IsArgo(ShipInfo ship)
        {
            return ContainsArgo(ship.CurDropship)
                || ContainsArgo(ship.CurDropshipDefId)
                || ContainsArgo(ship.CurDropshipName);
        }

        private static bool ContainsArgo(string value)
        {
            return !string.IsNullOrWhiteSpace(value)
                && value.IndexOf("argo", StringComparison.OrdinalIgnoreCase) >= 0;
        }

        private static bool TryExportResourceTexture(string resourcePath, string outputPath, out string error)
        {
            error = null;
            try
            {
                Texture2D texture = Resources.Load<Texture2D>(resourcePath);
                Rect? cropRect = null;

                if (texture == null)
                {
                    Sprite sprite = Resources.Load<Sprite>(resourcePath);
                    if (sprite != null && sprite.texture != null)
                    {
                        texture = sprite.texture;
                        cropRect = sprite.textureRect;
                    }
                }

                if (texture == null)
                {
                    error = $"Unity Resource '{resourcePath}' not found.";
                    return false;
                }

                return PortraitExporter.TryWriteTexturePng(texture, cropRect, outputPath, out error);
            }
            catch (Exception ex)
            {
                error = $"Failed reading resource '{resourcePath}': {ex.Message}";
                return false;
            }
        }
    }
}
