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
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for conversion helpers that do not need the JavaFX toolkit.
 */
class ConversionTaskTest {

    @TempDir
    Path directory;

    @Test
    void identicalPathsAreDetected() throws Exception {
        File file = directory.resolve("rays.txt").toFile();

        assertTrue(ConversionTask.isSameFile(file, file));
    }

    @Test
    void differentPathsAreNotReportedAsTheSameFile() throws Exception {
        File first = directory.resolve("first.txt").toFile();
        File second = directory.resolve("second.txt").toFile();

        assertFalse(ConversionTask.isSameFile(first, second));
        assertFalse(ConversionTask.isSameFile(null, first));
        assertFalse(ConversionTask.isSameFile(first, null));
    }

    @Test
    void columnProjectionIsOnlyOfferedForTextDestinations() {
        assertTrue(ConversionDirection.SHADOW3_TO_TEXT.supportsColumnProjection());
        assertTrue(ConversionDirection.SHADOW4_TO_TEXT.supportsColumnProjection());
        assertFalse(ConversionDirection.TEXT_TO_SHADOW3.supportsColumnProjection());
        assertFalse(ConversionDirection.TEXT_TO_SHADOW4.supportsColumnProjection());
    }

    @Test
    void textToShadow4RequiresEighteenColumns() {
        assertThrows(IllegalArgumentException.class,
                () -> ConversionTask.validateSourceColumns(
                        ConversionDirection.TEXT_TO_SHADOW4, Shadow4File.NCOL - 1));
        assertDoesNotThrow(() -> ConversionTask.validateSourceColumns(
                ConversionDirection.TEXT_TO_SHADOW4, Shadow4File.NCOL));
        assertDoesNotThrow(() -> ConversionTask.validateSourceColumns(
                ConversionDirection.TEXT_TO_SHADOW3, 3));
    }

    @Test
    void shadow4ToTextAppliesColumnProjection() throws Exception {
        double[][] rays = {
            {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18},
            {21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38}
        };
        File source = directory.resolve("source.h5").toFile();
        try (Shadow4File writer = new Shadow4File(true, Shadow4File.NCOL,
                rays.length, source)) {
            for (double[] ray : rays) {
                writer.write(ray);
            }
            writer.commit();
        }

        File destination = directory.resolve("projected.txt").toFile();
        int processed = ConversionTask.convert(ConversionDirection.SHADOW4_TO_TEXT,
                2, 4, 100, source, destination, "", (done, total) -> {
                }, () -> false);

        assertEquals(rays.length, processed);
        try (ShadowFiles reader = new ShadowFiles(false, false,
                ShadowFiles.MAX_NCOL, 100, destination)) {
            assertEquals(3, reader.getNcol());
            assertEquals(rays.length, reader.getNrays());
            double[] buffer = new double[3];
            for (double[] expected : rays) {
                reader.read(buffer);
                assertArrayEquals(new double[]{expected[1], expected[2], expected[3]},
                        buffer);
            }
        }
    }

    @Test
    void textToShadow4WritesAReadableRaySet() throws Exception {
        double[][] rays = {
            {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18},
            {-1, -2, -3, -4, -5, -6, -7, -8, -9, -10, -11, -12, -13, -14, -15, -16, -17, -18}
        };
        File source = directory.resolve("source.txt").toFile();
        try (ShadowFiles writer = new ShadowFiles(true, false, Shadow4File.NCOL,
                rays.length, source)) {
            for (double[] ray : rays) {
                writer.write(ray);
            }
            writer.commit();
        }

        File destination = directory.resolve("converted.h5").toFile();
        int processed = ConversionTask.convert(ConversionDirection.TEXT_TO_SHADOW4,
                1, Shadow4File.NCOL, 100, source, destination, "", (done, total) -> {
                }, () -> false);

        assertEquals(rays.length, processed);
        try (Shadow4File reader = new Shadow4File(false, Shadow4File.NCOL, 100,
                destination)) {
            assertEquals(Shadow4File.NCOL, reader.getNcol());
            assertEquals(rays.length, reader.getNrays());
            double[] buffer = new double[Shadow4File.NCOL];
            for (double[] expected : rays) {
                reader.read(buffer);
                assertArrayEquals(expected, buffer);
            }
        }
    }

    @Test
    void textToShadow4RejectsTextWithFewerColumns() throws Exception {
        File source = directory.resolve("short.txt").toFile();
        try (ShadowFiles writer = new ShadowFiles(true, false, 17, 1, source)) {
            double[] ray = new double[17];
            writer.write(ray);
            writer.commit();
        }

        File destination = directory.resolve("rejected.h5").toFile();
        assertThrows(IllegalArgumentException.class,
                () -> ConversionTask.convert(ConversionDirection.TEXT_TO_SHADOW4,
                        1, 17, 100, source, destination, "", (done, total) -> {
                        }, () -> false));
        assertFalse(destination.exists());
    }

    @Test
    void cancellingLeavesTheDestinationUntouched() throws Exception {
        double[][] rays = {{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18}};
        File source = directory.resolve("cancel-source.h5").toFile();
        try (Shadow4File writer = new Shadow4File(true, Shadow4File.NCOL,
                rays.length, source)) {
            for (double[] ray : rays) {
                writer.write(ray);
            }
            writer.commit();
        }

        File destination = directory.resolve("cancelled.txt").toFile();
        int processed = ConversionTask.convert(ConversionDirection.SHADOW4_TO_TEXT,
                1, Shadow4File.NCOL, 100, source, destination, "", (done, total) -> {
                }, () -> true);

        assertEquals(0, processed);
        assertFalse(destination.exists());
    }
}
