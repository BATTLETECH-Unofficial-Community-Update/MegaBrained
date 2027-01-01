/*
 * Copyright (C) 2026-2027 MegaBrained Contributors. All Rights Reserved.
 *
 * This file is part of MegaBrained, a BattleTech campaign exporter targeting
 * MegaMek and MekHQ (https://megamek.org). MegaMek and MekHQ are
 * Copyright (C) The MegaMek Team and licensed under GPLv3.
 *
 * MegaBrained is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License (GPL),
 * version 3 or (at your option) any later version,
 * as published by the Free Software Foundation.
 *
 * MegaBrained is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * A copy of the GPL should have been included with this project;
 * if not, see <https://www.gnu.org/licenses/>.
 *
 * NOTICE: MegaBrained is a community project creating free software for the
 * BattleTech community and integrating with MegaMek/MekHQ.
 *
 * MechWarrior, BattleMech, `Mech and AeroTech are registered trademarks
 * of The Topps Company, Inc. All Rights Reserved.
 *
 * Catalyst Game Labs and the Catalyst Game Labs logo are trademarks of
 * InMediaRes Productions, LLC.
 *
 * MechWarrior Copyright Microsoft Corporation. MegaBrained was created under
 * Microsoft's "Game Content Usage Rules"
 * <https://www.xbox.com/en-US/developers/rules> and it is not endorsed by or
 * affiliated with Microsoft.
 */
package io.github.megabrained.converter.mapping;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.Nullable;
import megamek.logging.MMLogger;

/**
 * Container holding all data-driven JSON mapping tables with optional user directory overrides.
 *
 * @param skills    skill and attribute mapping table
 * @param abilities SPA / ability mapping table
 * @param factions  faction code and reputation scaling table
 * @param units     unit definition and DropShip mapping table
 * @param equipment weapon, ammo, and gear mapping table
 * @param systems   planetary system override table
 */
public record MappingTables(
      SkillMapTable skills,
      AbilityMapTable abilities,
      FactionMapTable factions,
      UnitMapTable units,
      EquipmentMapTable equipment,
      SystemMapTable systems) {

    private static final MMLogger LOGGER = MMLogger.create(MappingTables.class);

    /**
     * Loads the bundled mapping tables from classpath {@code /maps/*.json}. A file of the same name in
     * {@code overrideDir} replaces or adds the entries it lists; entries it leaves out keep their bundled values.
     *
     * @param overrideDir optional directory containing custom mapping JSON files, or {@code null}
     *
     * @return loaded mapping tables
     *
     * @throws IOException if any mapping file cannot be read or parsed
     */
    public static MappingTables load(@Nullable Path overrideDir) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        SkillMapTable skills = readTable(mapper, overrideDir, "skills.json", SkillMapTable.class);
        AbilityMapTable abilities = readTable(mapper, overrideDir, "abilities.json", AbilityMapTable.class);
        FactionMapTable factions = readTable(mapper, overrideDir, "factions.json", FactionMapTable.class);
        UnitMapTable units = readTable(mapper, overrideDir, "units.json", UnitMapTable.class);
        EquipmentMapTable equipment = readTable(mapper, overrideDir, "equipment.json", EquipmentMapTable.class);
        SystemMapTable systems = readTable(mapper, overrideDir, "systems.json", SystemMapTable.class);
        return new MappingTables(skills, abilities, factions, units, equipment, systems);
    }

    private static <T> T readTable(ObjectMapper mapper, @Nullable Path overrideDir, String fileName, Class<T> type)
          throws IOException {
        String resourcePath = "/maps/" + fileName;
        JsonNode table;
        try (InputStream is = MappingTables.class.getResourceAsStream(resourcePath)) {
            if (is == null) {
                throw new IOException("Bundled mapping resource not found: " + resourcePath);
            }
            table = mapper.readTree(is);
        }
        if (overrideDir != null) {
            Path overrideFile = overrideDir.resolve(fileName);
            if (Files.isRegularFile(overrideFile)) {
                LOGGER.info("Loading custom mapping table override: {}", overrideFile);
                table = merge(table, mapper.readTree(overrideFile.toFile()));
            }
        }
        return mapper.treeToValue(table, type);
    }

    private static JsonNode merge(JsonNode bundled, JsonNode override) {
        if (!(bundled instanceof ObjectNode merged) || !override.isObject()) {
            return override;
        }
        for (Map.Entry<String, JsonNode> entry : override.properties()) {
            JsonNode current = merged.get(entry.getKey());
            merged.set(entry.getKey(), (current == null) ? entry.getValue() : merge(current, entry.getValue()));
        }
        return merged;
    }

    /**
     * Faction code and reputation scaling table loaded from {@code maps/factions.json}.
     *
     * @param reputationScale linear scale from HBS reputation to MekHQ regard (default {@code 0.6})
     * @param factions        HBS faction ID to MekHQ faction code map
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FactionMapTable(double reputationScale, Map<String, String> factions) {
        public FactionMapTable {
            reputationScale = (reputationScale == 0.0) ? 0.6 : reputationScale;
            factions = (factions == null) ? Map.of() : Map.copyOf(factions);
        }
    }

    /**
     * Unit and DropShip name mapping table loaded from {@code maps/units.json}.
     *
     * @param byDefId     HBS unit def ID to MegaMek unit full name
     * @param byChassisId HBS chassis def ID to MegaMek unit full name
     * @param byUiName    HBS UI name overrides to MegaMek unit full name
     * @param dropships   HBS DropShip type to MegaMek DropShip full name
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UnitMapTable(
          Map<String, String> byDefId,
          Map<String, String> byChassisId,
          Map<String, String> byUiName,
          Map<String, String> dropships) {
        public UnitMapTable {
            byDefId = (byDefId == null) ? Map.of() : Map.copyOf(byDefId);
            byChassisId = (byChassisId == null) ? Map.of() : Map.copyOf(byChassisId);
            byUiName = (byUiName == null) ? Map.of() : Map.copyOf(byUiName);
            dropships = (dropships == null) ? Map.of() : Map.copyOf(dropships);
        }
    }

    /**
     * Equipment mapping table loaded from {@code maps/equipment.json}.
     *
     * @param byComponentDefId      exact HBS componentDefId to MegaMek MTF name
     * @param byWeaponPrefix        normalized HBS weapon prefix to MegaMek MTF name
     * @param byWeaponSubType       HBS weaponSubType fallback to MegaMek MTF name
     * @param byAmmoCategory        HBS ammoCategoryId fallback to MegaMek MTF ammo name
     * @param ignoreUpgradePrefixes HBS upgrade prefixes safely skipped during MTF generation
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EquipmentMapTable(
          Map<String, String> byComponentDefId,
          Map<String, String> byWeaponPrefix,
          Map<String, String> byWeaponSubType,
          Map<String, String> byAmmoCategory,
          @Nullable List<String> ignoreUpgradePrefixes) {
        public EquipmentMapTable {
            byComponentDefId = (byComponentDefId == null) ? Map.of() : Map.copyOf(byComponentDefId);
            byWeaponPrefix = (byWeaponPrefix == null) ? Map.of() : Map.copyOf(byWeaponPrefix);
            byWeaponSubType = (byWeaponSubType == null) ? Map.of() : Map.copyOf(byWeaponSubType);
            byAmmoCategory = (byAmmoCategory == null) ? Map.of() : Map.copyOf(byAmmoCategory);
            ignoreUpgradePrefixes = (ignoreUpgradePrefixes == null) ? List.of() : List.copyOf(ignoreUpgradePrefixes);
        }
    }

    /**
     * Star system mapping overrides loaded from {@code maps/systems.json}.
     *
     * @param systems          HBS system ID/name to MekHQ system ID/name overrides
     * @param fallbackSystemId fallback MekHQ system ID when unmatched
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SystemMapTable(Map<String, String> systems, @Nullable String fallbackSystemId) {
        public SystemMapTable {
            systems = (systems == null) ? Map.of() : Map.copyOf(systems);
            fallbackSystemId = ((fallbackSystemId == null) || fallbackSystemId.isBlank())
                  ? "Galatea" : fallbackSystemId;
        }
    }
}
