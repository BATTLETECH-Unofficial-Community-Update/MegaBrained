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
package io.github.megabrained.converter.model;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Loads and validates {@code hbs-export/v1} JSON snapshots from disk.
 */
public final class HbsExportLoader {
    public static final String EXPECTED_SCHEMA_VERSION = "hbs-export/v1";

    private static final Set<String> KNOWN_ROOT_FIELDS = Set.of(
          "schemaVersion",
          "exportedAtUtc",
          "source",
          "company",
          "location",
          "ship",
          "reputation",
          "personnel",
          "techs",
          "units",
          "lastDropPairing",
          "warnings");

    private final ObjectMapper mapper;

    /**
     * Creates a new loader backed by a standard Jackson {@link ObjectMapper}.
     */
    public HbsExportLoader() {
        this(new ObjectMapper());
    }

    /**
     * Creates a new loader with the supplied {@link ObjectMapper}.
     *
     * @param mapper Jackson mapper
     */
    public HbsExportLoader(ObjectMapper mapper) {
        this.mapper = Objects.requireNonNull(mapper, "mapper");
    }

    /**
     * Reads and validates an HBS campaign export JSON file.
     *
     * @param inputFile path to {@code hbs-export.json}
     *
     * @return loaded export along with any unknown top-level fields observed
     *
     * @throws IOException              if the file cannot be read or parsed as JSON
     * @throws IllegalArgumentException if required fields or schema version are invalid
     */
    public LoadResult load(Path inputFile) throws IOException {
        Objects.requireNonNull(inputFile, "inputFile");
        if (!Files.isRegularFile(inputFile)) {
            throw new IOException("Export file does not exist: " + inputFile);
        }

        JsonNode root = mapper.readTree(inputFile.toFile());
        if ((root == null) || !root.isObject()) {
            throw new IllegalArgumentException("HBS export root must be a JSON object: " + inputFile);
        }

        List<String> unknownFields = new ArrayList<>();
        Iterator<String> fieldNames = root.fieldNames();
        while (fieldNames.hasNext()) {
            String field = fieldNames.next();
            if (!KNOWN_ROOT_FIELDS.contains(field)) {
                unknownFields.add(field);
            }
        }

        HbsExport export = mapper.treeToValue(root, HbsExport.class);
        if (!EXPECTED_SCHEMA_VERSION.equals(export.schemaVersion())) {
            throw new IllegalArgumentException(
                  "Unsupported schemaVersion '" + export.schemaVersion()
                        + "'; expected '" + EXPECTED_SCHEMA_VERSION + "'");
        }
        if (export.company() == null) {
            throw new IllegalArgumentException("HBS export is missing required 'company' object");
        }
        if (export.location() == null) {
            throw new IllegalArgumentException("HBS export is missing required 'location' object");
        }
        if (export.ship() == null) {
            throw new IllegalArgumentException("HBS export is missing required 'ship' object");
        }
        if (export.techs() == null) {
            throw new IllegalArgumentException("HBS export is missing required 'techs' object");
        }
        return new LoadResult(export, List.copyOf(unknownFields));
    }

    /**
     * Result of loading an HBS export file.
     *
     * @param export            validated export snapshot
     * @param unknownRootFields unknown top-level JSON keys preserved for reporting
     */
    public record LoadResult(HbsExport export, List<String> unknownRootFields) {
    }
}
