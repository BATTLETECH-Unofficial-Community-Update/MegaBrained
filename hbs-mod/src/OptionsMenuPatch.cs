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
using System.Reflection;
using BattleTech;
using BattleTech.UI;
using BattleTech.UI.TMProWrapper;
using HarmonyLib;
using UnityEngine;
using UnityEngine.Events;

namespace MegaBrained
{
    /// <summary>
    /// Injects an <c>EXPORT TO MEKHQ</c> button into <see cref="SimGameOptionsMenu"/> at runtime by
    /// cloning an existing <see cref="HBSDOTweenButton"/> (zero prefab edits). Active only while in
    /// SimGame outside combat.
    /// </summary>
    internal static class OptionsMenuPatch
    {
        private const string ExportButtonObjectName = "uixPrfBttn_BASE_textActionButton-megabrained-export";
        private const string UcuMultiplayerButtonName = "uixPrfBttn_BASE_textActionButton-multiplayer";
        private const BindingFlags AnyInstance = BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic;

        private static readonly FieldInfo SettingsButtonField = typeof(SimGameOptionsMenu).GetField("settings", AnyInstance);
        private static readonly FieldInfo SaveGameButtonField = typeof(SimGameOptionsMenu).GetField("saveGame", AnyInstance);
        private static readonly MethodInfo CloseMenuMethod = typeof(SimGameOptionsMenu).GetMethod("Close", AnyInstance);

        [HarmonyPatch(typeof(SimGameOptionsMenu), nameof(SimGameOptionsMenu.OnAddedToHierarchy))]
        internal static class OnAddedToHierarchyPatch
        {
            public static void Postfix(SimGameOptionsMenu __instance)
            {
                EnsureAndRefreshButton(__instance);
            }
        }

        [HarmonyPatch(typeof(SimGameOptionsMenu), "EnableLoadSaveButtonsIfWeCan")]
        internal static class EnableLoadSaveButtonsPatch
        {
            public static void Postfix(SimGameOptionsMenu __instance)
            {
                EnsureAndRefreshButton(__instance);
            }
        }

        private static void EnsureAndRefreshButton(SimGameOptionsMenu menu)
        {
            if (menu == null)
            {
                return;
            }

            try
            {
                ExportRunner.EnsureHost();

                HBSDOTweenButton template = GetTemplateButton(menu);
                if (template == null || template.transform.parent == null)
                {
                    return;
                }

                Transform parent = template.transform.parent;
                Transform existing = parent.Find(ExportButtonObjectName);
                HBSDOTweenButton exportButton;

                if (existing != null)
                {
                    exportButton = existing.GetComponent<HBSDOTweenButton>();
                }
                else
                {
                    GameObject clone = UnityEngine.Object.Instantiate(template.gameObject, parent);
                    clone.name = ExportButtonObjectName;

                    int targetSiblingIndex = template.transform.GetSiblingIndex() + 1;
                    Transform mpButton = parent.Find(UcuMultiplayerButtonName);
                    if (mpButton != null && mpButton.GetSiblingIndex() >= targetSiblingIndex)
                    {
                        targetSiblingIndex = mpButton.GetSiblingIndex() + 1;
                    }

                    clone.transform.SetSiblingIndex(targetSiblingIndex);

                    exportButton = clone.GetComponent<HBSDOTweenButton>();
                    if (exportButton == null)
                    {
                        UnityEngine.Object.Destroy(clone);
                        return;
                    }

                    exportButton.OnClicked = new UnityEvent();
                    SimGameOptionsMenu capturedMenu = menu;
                    exportButton.OnClicked.AddListener(() => HandleExportButtonClicked(capturedMenu));

                    SetButtonLabel(exportButton, ModEntry.Settings?.MenuButtonLabel ?? ModSettings.DefaultMenuButtonLabel);
                    ModEntry.LogDebug("Injected 'EXPORT TO MEKHQ' button into SimGameOptionsMenu.");
                }

                if (exportButton != null)
                {
                    GameInstance game = ModEntry.TryGetGameInstance();
                    bool show = (ModEntry.Settings?.ShowOptionsMenuButton ?? true)
                        && game != null
                        && game.Simulation != null
                        && game.Combat == null;

                    exportButton.gameObject.SetActive(show);
                    if (show)
                    {
                        exportButton.SetState(ExportRunner.IsExporting ? ButtonState.Disabled : ButtonState.Enabled, forced: true);
                    }
                }
            }
            catch (Exception ex)
            {
                ModEntry.LogError("Failed to inject/refresh options menu export button: " + ex);
            }
        }

        private static HBSDOTweenButton GetTemplateButton(SimGameOptionsMenu menu)
        {
            HBSDOTweenButton settingsBtn = SettingsButtonField?.GetValue(menu) as HBSDOTweenButton;
            if (settingsBtn != null)
            {
                return settingsBtn;
            }

            return SaveGameButtonField?.GetValue(menu) as HBSDOTweenButton;
        }

        private static void SetButtonLabel(HBSDOTweenButton button, string text)
        {
            LocalizableText[] labels = button.GetComponentsInChildren<LocalizableText>(includeInactive: true);
            LocalizableText target = null;

            foreach (LocalizableText candidate in labels)
            {
                if (candidate != null && candidate.name == "button_Text")
                {
                    target = candidate;
                    break;
                }
            }

            if (target == null && labels.Length > 0)
            {
                target = labels[0];
            }

            if (target != null)
            {
                target.SetAutoLocalize(false);
                target.SetText(text);
            }
        }

        private static void HandleExportButtonClicked(SimGameOptionsMenu menu)
        {
            GameInstance game = ModEntry.TryGetGameInstance();
            SimGameState sim = game?.Simulation;
            if (sim == null || game.Combat != null)
            {
                return;
            }

            try
            {
                if (CloseMenuMethod != null)
                {
                    CloseMenuMethod.Invoke(menu, new object[] { true });
                }
                else
                {
                    menu.Pool();
                }
            }
            catch
            {
                try
                {
                    menu.Pool();
                }
                catch
                {
                    // Ignore menu pooling errors.
                }
            }

            ExportRunner.RequestInteractiveExport(sim);
        }
    }
}
