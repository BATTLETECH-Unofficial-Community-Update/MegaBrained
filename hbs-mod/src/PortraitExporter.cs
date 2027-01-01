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
using System.IO;
using System.Reflection;
using BattleTech;
using BattleTech.Data;
using BattleTech.Portraits;
using UnityEngine;

namespace MegaBrained
{
    internal sealed class PortraitExportSummary
    {
        public int RenderedCount { get; set; }

        public int SpriteFallbackCount { get; set; }

        public int UnavailableCount { get; set; }
    }

    /// <summary>
    /// Asynchronously captures pilot portraits via HBS's <see cref="PortraitManager"/> (with a per-pilot
    /// timeout) and falls back to GPU-safe <see cref="RenderTexture"/> readback of stock sprite/texture
    /// icons so non-readable textures never block export.
    /// </summary>
    internal static class PortraitExporter
    {
        private const BindingFlags AnyInstance = BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic;

        // Internal properties on BattleTech.Data.DataManager in both Retail 1.9.1 and UCU7.
        private static readonly PropertyInfo PortraitManagerProp = typeof(DataManager).GetProperty("PortraitManager", AnyInstance);
        private static readonly PropertyInfo SpriteCacheProp = typeof(DataManager).GetProperty("SpriteCache", AnyInstance);
        private static readonly PropertyInfo TextureManagerProp = typeof(DataManager).GetProperty("TextureManager", AnyInstance);

        public static IEnumerator ExportPortraitsCoroutine(
            SimGameState sim,
            HbsExportSnapshot snapshot,
            IReadOnlyList<PortraitCaptureTarget> targets,
            string exportDirectory,
            ModSettings settings,
            PortraitExportSummary summary)
        {
            if (targets == null || targets.Count == 0)
            {
                yield break;
            }

            string portraitsDir = Path.Combine(exportDirectory, "portraits");
            Directory.CreateDirectory(portraitsDir);

            DataManager dataManager = sim?.DataManager;
            PortraitManager portraitManager = GetDataManagerProperty<PortraitManager>(dataManager, PortraitManagerProp);
            if (portraitManager == null)
            {
                try
                {
#pragma warning disable CS0618 // Required for Retail BattleTech 1.9.1 (Unity 2018) compatibility.
                    portraitManager = UnityEngine.Object.FindObjectOfType<PortraitManager>();
#pragma warning restore CS0618
                }
                catch
                {
                    portraitManager = null;
                }
            }

            PortraitManager.PortraitSizes requestedSize = SelectPortraitSize(settings.PortraitSize);
            float timeoutSeconds = settings.PortraitTimeoutSeconds;
            var usedFilenames = new HashSet<string>(StringComparer.OrdinalIgnoreCase);

            foreach (PortraitCaptureTarget target in targets)
            {
                if (target?.Entry == null)
                {
                    continue;
                }

                PortraitInfo portraitInfo = target.Entry.Portrait ?? (target.Entry.Portrait = new PortraitInfo());
                string filename = SnapshotHelpers.BuildUniquePortraitFilename(target.Entry.Callsign, target.Entry.Guid, usedFilenames);
                string outputPath = Path.Combine(portraitsDir, filename);
                string relativePath = "portraits/" + filename;

                PilotDef pilotDef = target.PilotDef;
                PortraitSettings portraitSettings = pilotDef?.PortraitSettings;

                string renderFailure = null;
                bool exported = false;

                // 1. Primary path: procedural 3D PortraitManager capture.
                if (portraitSettings != null && portraitManager != null)
                {
                    Texture2D renderedTexture = null;
                    bool done = false;

                    try
                    {
                        string settingsKey = portraitSettings.Description?.Id;
                        if (!string.IsNullOrEmpty(settingsKey)
                            && portraitManager.TryGetValue(settingsKey, out RenderedPortraitResult cached)
                            && cached != null
                            && cached[requestedSize] != null)
                        {
                            renderedTexture = cached[requestedSize];
                            done = true;
                        }
                        else
                        {
                            portraitManager.GeneratePortraitTexture(
                                portraitSettings,
                                result =>
                                {
                                    if (result != null)
                                    {
                                        renderedTexture = result[requestedSize];
                                    }

                                    done = true;
                                },
                                error =>
                                {
                                    renderFailure = string.IsNullOrWhiteSpace(error) ? "PortraitManager failed." : error;
                                    done = true;
                                },
                                requestedSize);
                        }
                    }
                    catch (Exception ex)
                    {
                        renderFailure = "PortraitManager threw exception: " + ex.Message;
                        done = true;
                    }

                    float startTime = Time.realtimeSinceStartup;
                    while (!done && (Time.realtimeSinceStartup - startTime) < timeoutSeconds)
                    {
                        yield return null;
                    }

                    if (!done)
                    {
                        renderFailure = $"Portrait render timed out after {timeoutSeconds:0.0}s.";
                    }

                    if (renderedTexture != null)
                    {
                        if (TryWriteTexturePng(renderedTexture, null, outputPath, out string ioError))
                        {
                            portraitInfo.RenderedFile = relativePath;
                            portraitInfo.RenderStatus = PortraitInfo.StatusRendered;
                            portraitInfo.RenderError = null;
                            summary.RenderedCount++;
                            exported = true;
                        }
                        else
                        {
                            renderFailure = ioError;
                        }
                    }
                }
                else if (portraitSettings != null && portraitManager == null)
                {
                    renderFailure = "PortraitManager instance is unavailable in the current scene.";
                }

                // 2. Fallback path: stock Sprite / Texture2D icon via GPU-safe RenderTexture readback.
                if (!exported)
                {
                    if (TryExportSpriteFallback(pilotDef, portraitInfo.IconId, dataManager, outputPath, out string fallbackError))
                    {
                        portraitInfo.RenderedFile = relativePath;
                        portraitInfo.RenderStatus = PortraitInfo.StatusSpriteFallback;
                        portraitInfo.RenderError = renderFailure;
                        summary.SpriteFallbackCount++;
                        exported = true;
                    }
                    else
                    {
                        string combinedError = CombineErrors(renderFailure, fallbackError);
                        portraitInfo.RenderedFile = null;
                        portraitInfo.RenderStatus = PortraitInfo.StatusUnavailable;
                        portraitInfo.RenderError = combinedError;
                        summary.UnavailableCount++;
                        snapshot.Warnings.Add($"Portrait unavailable for '{target.Entry.Callsign}': {combinedError}");
                    }
                }

                // Yield once between pilots to keep frame times smooth during large rosters.
                yield return null;
            }
        }

        private static PortraitManager.PortraitSizes SelectPortraitSize(int pixelSize)
        {
            if (pixelSize <= 64)
            {
                return PortraitManager.PortraitSizes.VERYSMALL;
            }

            if (pixelSize <= 128)
            {
                return PortraitManager.PortraitSizes.SMALL;
            }

            if (pixelSize <= 256)
            {
                return PortraitManager.PortraitSizes.MEDIUM;
            }

            return PortraitManager.PortraitSizes.LARGE;
        }

        private static bool TryExportSpriteFallback(
            PilotDef pilotDef,
            string iconId,
            DataManager dataManager,
            string outputPath,
            out string error)
        {
            error = null;

            Sprite sprite = null;
            SpriteCache spriteCache = GetDataManagerProperty<SpriteCache>(dataManager, SpriteCacheProp);
            try
            {
                if (!string.IsNullOrEmpty(iconId) && spriteCache != null && spriteCache.Contains(iconId))
                {
                    sprite = spriteCache.GetSprite(iconId);
                }

                if (sprite == null && pilotDef != null && dataManager != null)
                {
                    sprite = pilotDef.GetPortraitSprite(dataManager);
                }
            }
            catch (Exception ex)
            {
                error = "Sprite lookup failed: " + ex.Message;
            }

            if (sprite != null && sprite.texture != null)
            {
                Rect rect = sprite.textureRect;
                return TryWriteTexturePng(sprite.texture, rect, outputPath, out error);
            }

            TextureManager textureManager = GetDataManagerProperty<TextureManager>(dataManager, TextureManagerProp);
            try
            {
                if (!string.IsNullOrEmpty(iconId) && textureManager != null && textureManager.Contains(iconId))
                {
                    Texture2D tex = textureManager.GetLoadedTexture(iconId);
                    if (tex != null)
                    {
                        return TryWriteTexturePng(tex, null, outputPath, out error);
                    }
                }
            }
            catch (Exception ex)
            {
                error = "Texture fallback failed: " + ex.Message;
                return false;
            }

            if (string.IsNullOrEmpty(error))
            {
                error = string.IsNullOrEmpty(iconId)
                    ? "Pilot has neither PortraitSettings nor a stock Icon sprite."
                    : $"Sprite/texture '{iconId}' is not loaded in DataManager.";
            }

            return false;
        }

        /// <summary>
        /// Performs GPU-safe texture readback (<c>RenderTexture.GetTemporary</c> + <c>Graphics.Blit</c> +
        /// <c>Texture2D.ReadPixels</c> + <c>ImageConversion.EncodeToPNG</c>) so both readable and
        /// non-readable/compressed textures export cleanly without throwing.
        /// </summary>
        internal static bool TryWriteTexturePng(Texture sourceTexture, Rect? cropRect, string outputPath, out string error)
        {
            error = null;
            if (sourceTexture == null || sourceTexture.width <= 0 || sourceTexture.height <= 0)
            {
                error = "Source texture is null or empty.";
                return false;
            }

            RenderTexture previousActive = RenderTexture.active;
            RenderTexture tempRt = null;
            Texture2D readable = null;

            try
            {
                int srcWidth = sourceTexture.width;
                int srcHeight = sourceTexture.height;

                tempRt = RenderTexture.GetTemporary(
                    srcWidth,
                    srcHeight,
                    0,
                    RenderTextureFormat.ARGB32,
                    RenderTextureReadWrite.sRGB);

                Graphics.Blit(sourceTexture, tempRt);
                RenderTexture.active = tempRt;

                int x = 0;
                int y = 0;
                int width = srcWidth;
                int height = srcHeight;

                if (cropRect.HasValue && cropRect.Value.width > 0f && cropRect.Value.height > 0f)
                {
                    Rect r = cropRect.Value;
                    x = Mathf.Clamp(Mathf.RoundToInt(r.x), 0, srcWidth - 1);
                    y = Mathf.Clamp(Mathf.RoundToInt(r.y), 0, srcHeight - 1);
                    width = Mathf.Clamp(Mathf.RoundToInt(r.width), 1, srcWidth - x);
                    height = Mathf.Clamp(Mathf.RoundToInt(r.height), 1, srcHeight - y);
                }

                readable = new Texture2D(width, height, TextureFormat.RGBA32, mipChain: false);
                readable.ReadPixels(new Rect(x, y, width, height), 0, 0);
                readable.Apply(updateMipmaps: false, makeNoLongerReadable: false);

                byte[] pngBytes = ImageConversion.EncodeToPNG(readable);
                if (pngBytes == null || pngBytes.Length == 0)
                {
                    error = "ImageConversion.EncodeToPNG returned empty bytes.";
                    return false;
                }

                File.WriteAllBytes(outputPath, pngBytes);
                return true;
            }
            catch (Exception ex)
            {
                error = "PNG readback failed: " + ex.Message;
                return false;
            }
            finally
            {
                RenderTexture.active = previousActive;
                if (tempRt != null)
                {
                    RenderTexture.ReleaseTemporary(tempRt);
                }

                if (readable != null)
                {
                    UnityEngine.Object.Destroy(readable);
                }
            }
        }

        private static T GetDataManagerProperty<T>(DataManager dataManager, PropertyInfo property)
            where T : class
        {
            if (dataManager == null || property == null)
            {
                return null;
            }

            try
            {
                return property.GetValue(dataManager, null) as T;
            }
            catch (Exception ex)
            {
                ModEntry.LogDebug($"Unable to read DataManager.{property.Name}: {ex.Message}");
                return null;
            }
        }

        private static string CombineErrors(string primary, string fallback)
        {
            if (string.IsNullOrWhiteSpace(primary))
            {
                return fallback ?? "No portrait source available.";
            }

            if (string.IsNullOrWhiteSpace(fallback))
            {
                return primary;
            }

            return primary + " | Fallback: " + fallback;
        }
    }
}
