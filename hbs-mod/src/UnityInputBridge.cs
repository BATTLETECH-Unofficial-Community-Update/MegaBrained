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
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace MegaBrained
{
    /// <summary>
    /// Cross-version bridge for <c>UnityEngine.Input</c> so a single compiled assembly works on both
    /// Retail BattleTech 1.9.1 (where <c>UnityEngine.Input</c> lives in <c>UnityEngine.CoreModule</c>)
    /// and UCU Unity 7 (where it moved to <c>UnityEngine.InputLegacyModule</c>).
    /// </summary>
    internal static class UnityInputBridge
    {
        private static bool _resolved;
        private static Func<KeyCode, bool> _getKey;
        private static Func<KeyCode, bool> _getKeyDown;

        private static bool _tmpInputResolved;
        private static Type _tmpInputFieldType;
        private static PropertyInfo _tmpIsFocusedProp;

        public static bool IsAvailable
        {
            get
            {
                EnsureResolved();
                return _getKey != null && _getKeyDown != null;
            }
        }

        public static bool GetKey(KeyCode key)
        {
            EnsureResolved();
            if (_getKey == null)
            {
                return false;
            }

            try
            {
                return _getKey(key);
            }
            catch
            {
                return false;
            }
        }

        public static bool GetKeyDown(KeyCode key)
        {
            EnsureResolved();
            if (_getKeyDown == null)
            {
                return false;
            }

            try
            {
                return _getKeyDown(key);
            }
            catch
            {
                return false;
            }
        }

        public static bool TryParseKeyCode(string keyName, out KeyCode keyCode)
        {
            if (string.IsNullOrWhiteSpace(keyName))
            {
                keyCode = KeyCode.None;
                return false;
            }

            try
            {
                keyCode = (KeyCode)Enum.Parse(typeof(KeyCode), keyName.Trim(), ignoreCase: true);
                return keyCode != KeyCode.None;
            }
            catch
            {
                keyCode = KeyCode.None;
                return false;
            }
        }

        public static bool IsHotkeyTriggered(HotkeyBinding binding, KeyCode keyCode)
        {
            if (binding == null || keyCode == KeyCode.None || !IsAvailable)
            {
                return false;
            }

            if (!GetKeyDown(keyCode))
            {
                return false;
            }

            bool ctrlDown = GetKey(KeyCode.LeftControl) || GetKey(KeyCode.RightControl);
            bool shiftDown = GetKey(KeyCode.LeftShift) || GetKey(KeyCode.RightShift);
            bool altDown = GetKey(KeyCode.LeftAlt) || GetKey(KeyCode.RightAlt);

            return ctrlDown == binding.RequireCtrl
                && shiftDown == binding.RequireShift
                && altDown == binding.RequireAlt;
        }

        /// <summary>
        /// Returns <c>true</c> while the player is typing into a uGUI <see cref="InputField"/> or
        /// TextMeshPro <c>TMP_InputField</c>, so hotkeys never hijack text entry.
        /// </summary>
        public static bool IsTextInputFocused()
        {
            try
            {
                EventSystem eventSystem = EventSystem.current;
                if (eventSystem == null)
                {
                    return false;
                }

                GameObject selected = eventSystem.currentSelectedGameObject;
                if (selected == null)
                {
                    return false;
                }

                InputField legacyInput = selected.GetComponent<InputField>();
                if (legacyInput != null && legacyInput.isFocused)
                {
                    return true;
                }

                EnsureTmpInputResolved();
                if (_tmpInputFieldType != null && _tmpIsFocusedProp != null)
                {
                    Component tmpInput = selected.GetComponent(_tmpInputFieldType);
                    if (tmpInput != null && _tmpIsFocusedProp.GetValue(tmpInput, null) is bool focused && focused)
                    {
                        return true;
                    }
                }
            }
            catch
            {
                // Ignore EventSystem edge cases during scene teardown.
            }

            return false;
        }

        private static void EnsureResolved()
        {
            if (_resolved)
            {
                return;
            }

            _resolved = true;
            Type inputType = Type.GetType("UnityEngine.Input, UnityEngine.InputLegacyModule", throwOnError: false)
                ?? Type.GetType("UnityEngine.Input, UnityEngine.CoreModule", throwOnError: false)
                ?? Type.GetType("UnityEngine.Input, UnityEngine", throwOnError: false);

            if (inputType == null)
            {
                foreach (Assembly asm in AppDomain.CurrentDomain.GetAssemblies())
                {
                    inputType = asm.GetType("UnityEngine.Input", throwOnError: false);
                    if (inputType != null)
                    {
                        break;
                    }
                }
            }

            if (inputType == null)
            {
                ModEntry.LogWarning("Unable to locate UnityEngine.Input; hotkey trigger will be inactive.");
                return;
            }

            MethodInfo getKeyMethod = inputType.GetMethod(
                "GetKey",
                BindingFlags.Public | BindingFlags.Static,
                binder: null,
                types: new[] { typeof(KeyCode) },
                modifiers: null);

            MethodInfo getKeyDownMethod = inputType.GetMethod(
                "GetKeyDown",
                BindingFlags.Public | BindingFlags.Static,
                binder: null,
                types: new[] { typeof(KeyCode) },
                modifiers: null);

            if (getKeyMethod != null)
            {
                _getKey = (Func<KeyCode, bool>)Delegate.CreateDelegate(typeof(Func<KeyCode, bool>), getKeyMethod);
            }

            if (getKeyDownMethod != null)
            {
                _getKeyDown = (Func<KeyCode, bool>)Delegate.CreateDelegate(typeof(Func<KeyCode, bool>), getKeyDownMethod);
            }
        }

        private static void EnsureTmpInputResolved()
        {
            if (_tmpInputResolved)
            {
                return;
            }

            _tmpInputResolved = true;
            _tmpInputFieldType = Type.GetType("TMPro.TMP_InputField, Unity.TextMeshPro", throwOnError: false);
            if (_tmpInputFieldType == null)
            {
                foreach (Assembly asm in AppDomain.CurrentDomain.GetAssemblies())
                {
                    _tmpInputFieldType = asm.GetType("TMPro.TMP_InputField", throwOnError: false);
                    if (_tmpInputFieldType != null)
                    {
                        break;
                    }
                }
            }

            if (_tmpInputFieldType != null)
            {
                _tmpIsFocusedProp = _tmpInputFieldType.GetProperty("isFocused", BindingFlags.Public | BindingFlags.Instance);
            }
        }
    }
}
