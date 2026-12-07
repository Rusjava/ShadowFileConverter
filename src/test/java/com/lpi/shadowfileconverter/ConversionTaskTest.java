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

import static org.junit.jupiter.api.Assertions.assertFalse;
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
}
