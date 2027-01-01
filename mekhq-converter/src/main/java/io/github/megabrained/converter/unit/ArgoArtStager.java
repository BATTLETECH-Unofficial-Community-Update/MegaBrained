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
package io.github.megabrained.converter.unit;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import javax.imageio.ImageIO;

import io.github.megabrained.converter.Messages;
import io.github.megabrained.converter.model.ShipInfo;
import jakarta.annotation.Nullable;
import megamek.logging.MMLogger;

/**
 * Stages player-exported retail HBS Argo artwork ({@code ship/argo-sprite.png} and {@code ship/argo-fluff.png}) into
 * MegaMek / MekHQ's user-data graphics directories:
 * <ul>
 *   <li>{@code data/images/units/dropships/argo.png} — 84&times;72 nose-up light-grayscale transparent PNG hex sprite
 *       formatted for MegaMek subtractive camo tinting</li>
 *   <li>{@code data/images/units/localclient_mekset.txt} — registers {@code chassis "Argo" "dropships/argo.png"}
 *       while preserving any existing user entries</li>
 *   <li>{@code data/images/fluff/DropShip/Argo.png} — TRO / Hangar fluff illustration loaded by MegaMek's
 *       {@code FluffImageHelper}</li>
 * </ul>
 */
public final class ArgoArtStager {
    private static final MMLogger LOGGER = MMLogger.create(ArgoArtStager.class);

    public static final int SPRITE_WIDTH = 84;
    public static final int SPRITE_HEIGHT = 72;
    private static final int SPRITE_INNER_MAX_WIDTH = 76;
    private static final int SPRITE_INNER_MAX_HEIGHT = 66;
    private static final int ALPHA_THRESHOLD = 8;
    private static final int OUTLINE_LUMA_CUTOFF = 45;

    private static final String MEKSET_ENTRY = "chassis \"Argo\" \"dropships/argo.png\"";
    private static final String MEKSET_END_MARKER = "### End ###";
    private static final String DEFAULT_MEKSET_HEADER = """
          # MegaMek local client unit image overrides (managed cleanly by MegaBrained)
          # Format: {chassis|exact} "<Unit Name>" "<relative image path>"

          ### Add new entries between this and end ###
          chassis "Argo" "dropships/argo.png"
          ### End ###
          """;

    private ArgoArtStager() {
    }

    /**
     * Stages locally exported retail Argo sprite and fluff PNGs (when present beside {@code hbs-export.json}) into
     * {@code outputUserDataDir} and optionally {@code externalUserDir}.
     *
     * @param ship              exported ship metadata
     * @param exportBaseDir     directory containing {@code hbs-export.json}
     * @param outputUserDataDir staged {@code <out>/userdata} directory
     * @param externalUserDir   optional MegaMek {@code --user-dir} directory, or {@code null}
     *
     * @return staging summary
     */
    public static ArtStageResult stageArgoArt(
          ShipInfo ship,
          Path exportBaseDir,
          Path outputUserDataDir,
          @Nullable Path externalUserDir) {
        Objects.requireNonNull(ship, "ship");
        Objects.requireNonNull(exportBaseDir, "exportBaseDir");
        Objects.requireNonNull(outputUserDataDir, "outputUserDataDir");

        List<String> notes = new ArrayList<>();
        boolean spriteStaged = false;
        boolean fluffStaged = false;

        Path spriteSource = resolveArtSource(exportBaseDir, ship.spriteFile(), "ship/argo-sprite.png");
        if (spriteSource != null) {
            try {
                BufferedImage raw = ImageIO.read(spriteSource.toFile());
                if (raw != null) {
                    BufferedImage formatted = formatMegaMekHexSprite(raw);
                    writeSpriteAndMekset(formatted, outputUserDataDir);
                    if (externalUserDir != null) {
                        writeSpriteAndMekset(formatted, externalUserDir);
                    }
                    spriteStaged = true;
                    notes.add(Messages.getString("ArgoArtStager.staged84x72RetailArgoHexSprite"));
                }
            } catch (IOException ex) {
                LOGGER.warn("Failed to stage Argo sprite from {}: {}", spriteSource, ex.getMessage());
                notes.add(Messages.getString("ArgoArtStager.argoSpriteStagingFailed", ex.getMessage()));
            }
        }

        Path fluffSource = resolveArtSource(exportBaseDir, ship.fluffFile(), "ship/argo-fluff.png");
        if (fluffSource != null) {
            try {
                copyFluffImage(fluffSource, outputUserDataDir);
                if (externalUserDir != null) {
                    copyFluffImage(fluffSource, externalUserDir);
                }
                fluffStaged = true;
                notes.add(Messages.getString("ArgoArtStager.stagedRetailArgoFluffArtFluff"));
            } catch (IOException ex) {
                LOGGER.warn("Failed to stage Argo fluff image from {}: {}", fluffSource, ex.getMessage());
                notes.add(Messages.getString("ArgoArtStager.argoFluffStagingFailed", ex.getMessage()));
            }
        }

        if (!spriteStaged && !fluffStaged) {
            notes.add(Messages.getString("ArgoArtStager.noExportedShipArtworkBesideHbs"));
        }

        return new ArtStageResult(spriteStaged, fluffStaged, List.copyOf(notes));
    }

    /**
     * Converts a transparent retail Argo diagram image into an exact {@code 84x72} nose-up, light-grayscale
     * transparent PNG calibrated for MegaMek's subtractive camo tinting.
     *
     * @param source raw source image (e.g., horizontal 262x179 {@code uixTxrIndc_argoThumbnail})
     *
     * @return formatted {@code 84x72} ARGB sprite
     */
    public static BufferedImage formatMegaMekHexSprite(BufferedImage source) {
        Objects.requireNonNull(source, "source");

        BufferedImage cropped = trimTransparentBounds(source);
        BufferedImage oriented = (cropped.getWidth() > cropped.getHeight())
              ? rotate90CounterClockwise(cropped)
              : cropped;

        double scale = Math.min(
              (double) SPRITE_INNER_MAX_WIDTH / oriented.getWidth(),
              (double) SPRITE_INNER_MAX_HEIGHT / oriented.getHeight());
        int targetW = Math.max(1, (int) Math.round(oriented.getWidth() * scale));
        int targetH = Math.max(1, (int) Math.round(oriented.getHeight() * scale));
        int offsetX = (SPRITE_WIDTH - targetW) / 2;
        int offsetY = (SPRITE_HEIGHT - targetH) / 2;

        BufferedImage canvas = new BufferedImage(SPRITE_WIDTH, SPRITE_HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(oriented, offsetX, offsetY, targetW, targetH, null);
        } finally {
            g.dispose();
        }

        // Convert to light neutral grayscale while keeping crisp dark outlines for MegaMek camo tinting
        for (int y = 0; y < SPRITE_HEIGHT; y++) {
            for (int x = 0; x < SPRITE_WIDTH; x++) {
                int argb = canvas.getRGB(x, y);
                int alpha = (argb >>> 24) & 0xFF;
                if (alpha == 0) {
                    continue;
                }
                int r = (argb >>> 16) & 0xFF;
                int gVal = (argb >>> 8) & 0xFF;
                int b = argb & 0xFF;
                int luma = (int) Math.round((0.299 * r) + (0.587 * gVal) + (0.114 * b));
                int calibrated = (luma < OUTLINE_LUMA_CUTOFF)
                      ? luma
                      : Math.min(248, (int) Math.round(58.0 + (luma * 0.76)));
                int outArgb = (alpha << 24) | (calibrated << 16) | (calibrated << 8) | calibrated;
                canvas.setRGB(x, y, outArgb);
            }
        }
        return canvas;
    }

    /**
     * Safely merges {@code chassis "Argo" "dropships/argo.png"} into {@code localclient_mekset.txt}, preserving any
     * existing user entries and avoiding duplicates across repeated runs.
     *
     * @param meksetFile path to {@code data/images/units/localclient_mekset.txt}
     *
     * @throws IOException if reading or writing fails
     */
    public static void mergeLocalClientMekset(Path meksetFile) throws IOException {
        Files.createDirectories(meksetFile.getParent());
        if (!Files.isRegularFile(meksetFile)) {
            Files.writeString(meksetFile, DEFAULT_MEKSET_HEADER, StandardCharsets.UTF_8);
            return;
        }

        String existing = Files.readString(meksetFile, StandardCharsets.UTF_8);
        String lower = existing.toLowerCase(Locale.ROOT);
        if (lower.contains("chassis \"argo\"") || lower.contains("dropships/argo.png")) {
            return;
        }

        int markerIdx = existing.indexOf(MEKSET_END_MARKER);
        String updated;
        if (markerIdx >= 0) {
            String prefix = existing.substring(0, markerIdx);
            if (!prefix.isEmpty() && !prefix.endsWith("\n")) {
                prefix = prefix + "\n";
            }
            updated = prefix + MEKSET_ENTRY + "\n" + existing.substring(markerIdx);
        } else {
            String sep = existing.endsWith("\n") || existing.isEmpty() ? "" : "\n";
            updated = existing + sep + MEKSET_ENTRY + "\n";
        }
        Files.writeString(meksetFile, updated, StandardCharsets.UTF_8);
    }

    private static void writeSpriteAndMekset(BufferedImage sprite, Path userDataRoot) throws IOException {
        Path unitsDir = userDataRoot.resolve("data").resolve("images").resolve("units");
        Path dropshipsDir = unitsDir.resolve("dropships");
        Files.createDirectories(dropshipsDir);
        ImageIO.write(sprite, "png", dropshipsDir.resolve("argo.png").toFile());
        mergeLocalClientMekset(unitsDir.resolve("localclient_mekset.txt"));
    }

    private static void copyFluffImage(Path fluffSource, Path userDataRoot) throws IOException {
        Path fluffDir = userDataRoot.resolve("data").resolve("images").resolve("fluff").resolve("DropShip");
        Files.createDirectories(fluffDir);
        Files.copy(fluffSource, fluffDir.resolve("Argo.png"), StandardCopyOption.REPLACE_EXISTING);
    }

    private static @Nullable Path resolveArtSource(
          Path exportBaseDir, @Nullable String explicitRelative, String defaultRelative) {
        if ((explicitRelative != null) && !explicitRelative.isBlank()) {
            Path raw = Path.of(explicitRelative.trim());
            Path resolved = raw.isAbsolute() ? raw.normalize() : exportBaseDir.resolve(raw).normalize();
            if (Files.isRegularFile(resolved)) {
                return resolved;
            }
        }
        Path fallback = exportBaseDir.resolve(defaultRelative).normalize();
        return Files.isRegularFile(fallback) ? fallback : null;
    }

    private static BufferedImage trimTransparentBounds(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        int minX = w;
        int minY = h;
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int alpha = (img.getRGB(x, y) >>> 24) & 0xFF;
                if (alpha > ALPHA_THRESHOLD) {
                    if (x < minX) {
                        minX = x;
                    }
                    if (x > maxX) {
                        maxX = x;
                    }
                    if (y < minY) {
                        minY = y;
                    }
                    if (y > maxY) {
                        maxY = y;
                    }
                }
            }
        }
        if ((maxX < minX) || (maxY < minY)) {
            return img;
        }
        return img.getSubimage(minX, minY, (maxX - minX) + 1, (maxY - minY) + 1);
    }

    private static BufferedImage rotate90CounterClockwise(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        BufferedImage rotated = new BufferedImage(h, w, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = rotated.createGraphics();
        try {
            AffineTransform tx = new AffineTransform();
            tx.translate(0, w);
            tx.rotate(-Math.PI / 2.0);
            g.drawImage(src, tx, null);
        } finally {
            g.dispose();
        }
        return rotated;
    }

    /**
     * Summary of Argo graphic staging results.
     *
     * @param spriteStaged {@code true} if the 84&times;72 unit sprite and {@code localclient_mekset.txt} were staged
     * @param fluffStaged  {@code true} if {@code data/images/fluff/DropShip/Argo.png} was staged
     * @param notes        human-readable summary notes for the translation report
     */
    public record ArtStageResult(boolean spriteStaged, boolean fluffStaged, List<String> notes) {
    }
}
