/*
 * Copyright (C) 2026 Ruslan Feshchenko
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.lpi.shadowfileconverter;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.EOFException;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for the conversion core. The non-interactive constructor is used so
 * that no Swing dialog is required.
 */
class ShadowFilesTest {

    @TempDir
    Path directory;

    private static final double[][] RAYS = {
        {0.0, -1.0 / 3.0, Double.MIN_VALUE},
        {1.5, 1.0E-300, Double.MAX_VALUE}
    };

    @Test
    void textRoundTripPreservesEveryValue() throws Exception {
        File file = directory.resolve("rays.txt").toFile();
        write(file, false, 3, RAYS, true);

        try (ShadowFiles reader = new ShadowFiles(false, false,
                ShadowFiles.MAX_NCOL, 100, file)) {
            assertEquals(3, reader.getNcol());
            assertEquals(RAYS.length, reader.getNrays());

            double[] buffer = new double[3];
            for (double[] expected : RAYS) {
                reader.read(buffer);
                assertArrayEquals(expected, buffer);
            }
            assertThrows(EOFException.class, () -> reader.read(buffer));
        }
    }

    @Test
    void binaryRoundTripWorksForNonStandardColumnCount() throws Exception {
        double[][] rays = {
            {1.0, 2.0, 3.0, 4.0, 5.0},
            {-6.0, 7.5, 8.25, 9.125, 10.0625}
        };
        File file = directory.resolve("rays.bin").toFile();
        write(file, true, 5, rays, true);

        try (ShadowFiles reader = new ShadowFiles(false, true,
                ShadowFiles.MAX_NCOL, 100, file)) {
            assertEquals(5, reader.getNcol());
            assertEquals(rays.length, reader.getNrays());

            double[] buffer = new double[5];
            for (double[] expected : rays) {
                reader.read(buffer);
                assertArrayEquals(expected, buffer);
            }
            assertThrows(EOFException.class, () -> reader.read(buffer));
        }
    }

    @Test
    void abortingLeavesTheDestinationUntouched() throws Exception {
        File file = directory.resolve("aborted.txt").toFile();
        write(file, false, 2, new double[][]{{1.0, 2.0}}, false);

        assertFalse(file.exists(), "An aborted conversion must not create the destination");
        try (Stream<Path> entries = Files.list(directory)) {
            assertTrue(entries.findAny().isEmpty(), "Temporary files must be removed");
        }
    }

    @Test
    void impossibleTextHeaderIsReportedAsCorruption() throws Exception {
        File file = directory.resolve("corrupt.txt").toFile();
        Files.writeString(file.toPath(), "19 1\n", StandardCharsets.UTF_8);

        assertThrows(ShadowFiles.FileIsCorruptedException.class,
                () -> new ShadowFiles(false, false, ShadowFiles.MAX_NCOL, 100, file));
    }

    @Test
    void nonNumericTextHeaderIsReportedAsCorruption() throws Exception {
        File file = directory.resolve("words.txt").toFile();
        Files.writeString(file.toPath(), "not a header\n1.0 2.0\n", StandardCharsets.UTF_8);

        assertThrows(ShadowFiles.FileIsCorruptedException.class,
                () -> new ShadowFiles(false, false, ShadowFiles.MAX_NCOL, 100, file));
    }

    @Test
    void invalidColumnCountIsRejected() {
        File file = directory.resolve("never.txt").toFile();
        assertThrows(IllegalArgumentException.class,
                () -> new ShadowFiles(true, false, 0, 1, file));
        assertThrows(IllegalArgumentException.class,
                () -> new ShadowFiles(true, false, ShadowFiles.MAX_NCOL + 1, 1, file));
    }

    @Test
    void shortRayIsRejected() throws Exception {
        File file = directory.resolve("short.txt").toFile();
        try (ShadowFiles writer = new ShadowFiles(true, false, 3, 1, file)) {
            assertThrows(IllegalArgumentException.class,
                    () -> writer.write(new double[]{1.0, 2.0}));
        }
    }

    @Test
    void interactiveConstructorUsesTheSuppliedInteraction() throws Exception {
        File destination = directory.resolve("interactive.txt").toFile();
        FileInteraction interaction = new FileInteraction() {
            @Override
            public File chooseFile(boolean save, String title, File initial) {
                return destination;
            }

            @Override
            public boolean confirmOverwrite(File file) {
                return true;
            }
        };

        try (ShadowFiles writer = new ShadowFiles(true, false, 2, 1, null, interaction)) {
            writer.write(new double[]{1.0, 2.0});
            writer.commit();
        }

        assertEquals("2 1", Files.readAllLines(destination.toPath()).get(0));
    }

    @Test
    void cancellingTheFileDialogCancelsOpening() {
        FileInteraction interaction = new FileInteraction() {
            @Override
            public File chooseFile(boolean save, String title, File initial) {
                return null;
            }

            @Override
            public boolean confirmOverwrite(File file) {
                return false;
            }
        };

        assertThrows(ShadowFiles.FileNotOpenedException.class,
                () -> new ShadowFiles(true, false, 2, 1, null, interaction));
    }

    /**
     * Writes the supplied rays with the non-interactive constructor.
     *
     * @param file destination file
     * @param binary whether to produce a binary file
     * @param ncol number of columns
     * @param rays data to write
     * @param commit whether the output should be moved into place
     * @throws Exception when writing fails
     */
    private static void write(File file, boolean binary, int ncol, double[][] rays, boolean commit)
            throws Exception {
        try (ShadowFiles writer = new ShadowFiles(true, binary, ncol, rays.length, file)) {
            for (double[] ray : rays) {
                writer.write(ray);
            }
            if (commit) {
                writer.commit();
            }
        }
    }
}
