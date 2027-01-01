# MegaMek / MekHQ 2026 Java Code Style & Contribution Requirements

Distilled directly from `MegaMek/mekhq` and `MegaMek/megamek` (`v0.51.01.17` and late-2026 `main` commits through December 2026), `.editorconfig`, `config/checkstyle/checkstyle.xml`, `MekHQ/build.gradle`, and `.github/PULL_REQUEST_TEMPLATE.md`.

MegaBrained is a standalone tool. Its code is not submitted to MegaMek, and this project follows MegaMek's rules so that the converter reads like the code it works with. MegaMek has its own policy on AI-assisted contributions: read its current contributing guide before offering anything from here upstream.

All Java code in `mekhq-converter/` **must** conform to these rules and pass `./gradlew check` (Checkstyle + Spotless + JUnit tests) with zero errors.

## 1. Language, Build, and Dependencies

- **Java version:** Java 21 (`JavaLanguageVersion.of(21)`). Use modern Java 21 idioms cleanly (`record`, pattern-matching `instanceof`, `switch` expressions, `java.nio.file.Path`/`Files`).
- **Build tool:** Gradle 9 (`gradlew` / `gradlew.bat`, Gradle `9.9.0`).
- **Tests:** JUnit Jupiter 6 (`org.junit.jupiter:junit-jupiter:6.0.3`), Mockito 5 (`5.23.0`), `@TempDir` for filesystem tests.
- **Logging:** Use `megamek.logging.MMLogger` (`private static final MMLogger LOGGER = MMLogger.create(MyClass.class);`). Never use `System.out.println` for logging (only for deliberate CLI stdout user output in the CLI entry point).
- **Paths:** Always use `java.nio.file.Path` / `Files`; zero OS-specific shell or path assumptions.

## 2. Mandatory License & Attribution Header

Every `.java` file (main and test) must begin with the GPLv3 + BattleTech IP notice + MegaMek attribution header:

```java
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
```

## 3. Checkstyle Rules (`checkstyle.xml`, `maxErrors = 0`)

Adapted directly from `MegaMek/mekhq/config/checkstyle/checkstyle.xml` (Checkstyle `13.4.0`):

1. **License Header Required:** Every file must contain `license` or `copyright`.
2. **ForbiddenWords (`Mek` terminology):**
   - Never use `mech`, `mechs`, `mechwarrior`, `battlemech`, `aerotech`, `protomech`, `omnimech`, `'mech`, etc. in Java identifiers, comments, Javadoc, or string literals. Always use **`Mek`**, **`MekWarrior`**, **`BattleMek`**, **`OmniMek`**, **`ProtoMek`**, **`AeroSpace`**.
   - **External HBS JSON interop exception:** Where a Java constant or `@JsonProperty` *must* spell an HBS BattleTech JSON key or def ID verbatim (e.g., `@JsonProperty("mechsKilled")`, `"mech"`, `"MechDef"`, `"mechdef_"`), isolate it to the schema DTO / interop mapping lines and wrap those exact lines with MekHQ's official inline suppression comment:
     ```java
     // CHECKSTYLE IGNORE ForbiddenWords FOR 1 LINES
     @JsonProperty("mechsKilled") int meksKilled,
     ```
     Never suppress an entire file unless unavoidable.
3. **Jakarta Nullability Only (`JakartaNullability`):**
   - Use **only** `jakarta.annotation.Nullable` and `jakarta.annotation.Nonnull` (`jakarta.annotation:jakarta.annotation-api:3.0.0`).
   - Never import or use `javax.annotation.*`, `org.jetbrains.annotations.*`, `@NotNull`, or `@NonNull`.
   - Place type-use / return nullability annotations cleanly (`public @Nullable String foo(@Nullable Path path)` matching 2026 MekHQ commits).

## 4. Spotless & `.editorconfig` Formatting

- **Encoding / Line endings:** UTF-8, LF (`\n`), final trailing newline, no trailing whitespace.
- **Indentation:** 4 spaces; **6-space continuation indent** for wrapped Java lines (matches `.editorconfig`).
- **Line length:** 120 characters max.
- **Braces:** Always use braces on `if`, `else`, `for`, `while`, `do`; opening brace at end of line; `else`, `catch`, `finally` on same line as `}`.
- **Import order (enforced by Spotless):**
  1. Static imports (`import static ...`)
  2. Blank line
  3. `java.*` and `javax.*` imports (alphabetical)
  4. Blank line
  5. All other imports (`com.*`, `io.*`, `jakarta.*`, `megamek.*`, `mekhq.*`, `org.*`, alphabetical)
  - No unused imports; no wildcard imports unless >10 from same package (prefer explicit imports).
- **Grouped conditions:** Put parentheses around each part of a mixed condition: `(a != null) && (b > (c + 1))`. Checkstyle doesn't check this or the line length.
- **Formatter fences:** `@formatter:off` / `@formatter:on` supported.

## 5. Javadoc & Coding Practices (2026 MekHQ PR Checklist)

- **Text the player reads:** Keep it in `src/main/resources/megabrained/messages.properties` and read it with `Messages.getString(key, values...)`. Log messages and exception details stay in the code. `MessagesTest` fails on a key that is missing or unused.
- **Logging:** Pass values to `LOGGER` as `{}` arguments and exceptions as the last argument. Code that runs before MekHQ is on the classpath (the window and the command line) uses `java.util.logging`.
- **Deprecated APIs:** Don't call MegaMek or MekHQ methods marked `@Deprecated`; use the replacement their Javadoc names.
- **Javadoc literals:** Always wrap literals in `{@code ...}` (e.g. `{@code true}`, `{@code false}`, `{@code null}`), never bare or quoted.
- **Javadoc tags:** Blank line after description; use `@throws` (never `@exception`); document public classes, methods, and non-obvious package-private helpers.
- **Portraits (Dec 2026 MekHQ convention):** User portraits belong under `<userDir>/data/images/portraits/<Category>/` with `<category>` ending in `/` (e.g. `"MegaBrained/<CampaignSlug>/"`), never relying on stock portrait directories inside the install tree that get wiped on upgrade.
- **Null safety & immutability:** Prefer `record` DTOs, `final` utility classes with private constructors, `Objects.requireNonNull`, defensive copies where appropriate, and deterministic output ordering (sorted maps/lists so diffs and tests are reproducible).
