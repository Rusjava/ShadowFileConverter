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

import org.bytedeco.hdf5.global.hdf5;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.DoublePointer;
import org.bytedeco.javacpp.Loader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for the SHADOW4 HDF5 reader and writer.
 */
class Shadow4FileTest {

    @TempDir
    Path directory;

    private static final String[] DATASET_NAMES = {
        " 1: X", " 2: Y", " 3: Z", " 4: X'", " 5: Z'", " 6: Z'",
        " 7: Ex\u209B", " 8: Ey\u209B", " 9: Ez\u209B",
        "10: Flag", "11: K", "12: Idx", "13: Opt. Path",
        "14: Phase\u209B", "15: Phase\u209A",
        "16: Ex\u209A", "17: Ey\u209A", "18: Ez\u209A"
    };

    @Test
    void hdf5RoundTripPreservesEveryValue() throws Exception {
        double[][] rays = {
            {0.0, -1.0 / 3.0, Double.MIN_VALUE, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0,
                10.0, 11.0, 12.0, 13.0, 14.0, 15.0, 16.0, 17.0, 18.0},
            {1.5, 1.0E-300, Double.MAX_VALUE, -4.0, -5.0, -6.0, -7.0, -8.0, -9.0,
                -10.0, -11.0, -12.0, -13.0, -14.0, -15.0, -16.0, -17.0, -18.0}
        };
        File file = directory.resolve("rays.h5").toFile();
        write(file, rays, true);

        try (Shadow4File reader = new Shadow4File(false, Shadow4File.NCOL, 100, file)) {
            assertEquals(Shadow4File.NCOL, reader.getNcol());
            assertEquals(rays.length, reader.getNrays());

            double[] buffer = new double[Shadow4File.NCOL];
            for (double[] expected : rays) {
                reader.read(buffer);
                assertArrayEquals(expected, buffer);
            }
            assertThrows(EOFException.class, () -> reader.read(buffer));
        }
    }

    @Test
    void lostRayFlagIsNormalizedToShadow4Semantics() throws Exception {
        double[][] rays = {
            {0.0, -1.0 / 3.0, Double.MIN_VALUE, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0,
                10.0, 11.0, 12.0, 13.0, 14.0, 15.0, 16.0, 17.0, 18.0},
            {1.5, 1.0E-300, Double.MAX_VALUE, -4.0, -5.0, -6.0, -7.0, -8.0, -9.0,
                -10.0, -11.0, -12.0, -13.0, -14.0, -15.0, -16.0, -17.0, -18.0}
        };
        double[][] expected = {
            {0.0, -1.0 / 3.0, Double.MIN_VALUE, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0,
                10.0, 11.0, 12.0, 13.0, 14.0, 15.0, 16.0, 17.0, 18.0},
            {1.5, 1.0E-300, Double.MAX_VALUE, -4.0, -5.0, -6.0, -7.0, -8.0, -9.0,
                -10.0, -11.0, -12.0, -13.0, -14.0, -15.0, -16.0, -17.0, -18.0}
        };
        // The first ray is lost with the zero-based flag that some SHADOW3 sources
        // use for lost rays; it must come out as the SHADOW4 lost value. The second
        // ray is lost with a negative flag and must be preserved.
        rays[0][9] = 0.0;
        rays[1][9] = -1.0;
        expected[0][9] = -1.0;
        expected[1][9] = -1.0;

        File file = directory.resolve("flags.h5").toFile();
        write(file, rays, true);

        try (Shadow4File reader = new Shadow4File(false, Shadow4File.NCOL, rays.length, file)) {
            assertEquals(rays.length, reader.getNrays());
            double[] buffer = new double[Shadow4File.NCOL];
            for (double[] exp : expected) {
                reader.read(buffer);
                assertArrayEquals(exp, buffer);
            }
        }
    }

    @Test
    void multipleBufferFlushesPreserveAllRows() throws Exception {
        int count = 20005;
        double[][] rays = new double[count][Shadow4File.NCOL];
        for (int row = 0; row < count; row++) {
            for (int column = 0; column < Shadow4File.NCOL; column++) {
                rays[row][column] = row * 0.25 - column;
            }
            rays[row][9] = 1.0; // a good ray: positive flag, not the lost value
        }
        File file = directory.resolve("many.h5").toFile();
        write(file, rays, true);

        try (Shadow4File reader = new Shadow4File(false, Shadow4File.NCOL, count, file)) {
            assertEquals(count, reader.getNrays());
            double[] buffer = new double[Shadow4File.NCOL];
            for (double[] expected : rays) {
                reader.read(buffer);
                assertArrayEquals(expected, buffer);
            }
        }
    }

    @Test
    void readsContiguousDatasetsLikeShadow4() throws Exception {
        File file = directory.resolve("contiguous.h5").toFile();
        int rows = 3;
        Loader.load(hdf5.class);

        long h5 = hdf5.H5Fcreate(file.getAbsolutePath(), hdf5.H5F_ACC_TRUNC,
                hdf5.H5P_DEFAULT, hdf5.H5P_DEFAULT);
        assertTrue(h5 >= 0);
        try {
            long run = hdf5.H5Gcreate2(h5, "run001", hdf5.H5P_DEFAULT,
                    hdf5.H5P_DEFAULT, hdf5.H5P_DEFAULT);
            long begin = hdf5.H5Gcreate2(run, "begin", hdf5.H5P_DEFAULT,
                    hdf5.H5P_DEFAULT, hdf5.H5P_DEFAULT);
            long space = hdf5.H5Screate_simple(1, new long[]{rows}, (long[]) null);
            try {
                for (int column = 0; column < Shadow4File.NCOL; column++) {
                    double[] values = new double[rows];
                    for (int row = 0; row < rows; row++) {
                        values[row] = column * 100.0 + row;
                    }
                    // No creation property list: h5py writes contiguous datasets.
                    long dataset = hdf5.H5Dcreate2(begin, DATASET_NAMES[column],
                            hdf5.H5T_NATIVE_DOUBLE_g(), space, hdf5.H5P_DEFAULT,
                            hdf5.H5P_DEFAULT, hdf5.H5P_DEFAULT);
                    assertTrue(dataset >= 0, DATASET_NAMES[column]);
                    DoublePointer pointer = new DoublePointer(rows);
                    try {
                        pointer.put(values, 0, rows);
                        assertEquals(0, hdf5.H5Dwrite(dataset,
                                hdf5.H5T_NATIVE_DOUBLE_g(), hdf5.H5S_ALL,
                                hdf5.H5S_ALL, hdf5.H5P_DEFAULT, pointer));
                    } finally {
                        pointer.close();
                    }
                    hdf5.H5Dclose(dataset);
                }
            } finally {
                hdf5.H5Sclose(space);
                hdf5.H5Gclose(begin);
                hdf5.H5Gclose(run);
            }
        } finally {
            hdf5.H5Fclose(h5);
        }

        try (Shadow4File reader = new Shadow4File(false, Shadow4File.NCOL, 100, file)) {
            assertEquals(rows, reader.getNrays());
            double[] buffer = new double[Shadow4File.NCOL];
            for (int row = 0; row < rows; row++) {
                reader.read(buffer);
                for (int column = 0; column < Shadow4File.NCOL; column++) {
                    assertEquals(column * 100.0 + row, buffer[column]);
                }
            }
        }
    }

    @Test
    void hdf5UsesTheShadow4GroupAndDatasetNames() throws Exception {
        double[][] rays = new double[4][Shadow4File.NCOL];
        File file = directory.resolve("structure.h5").toFile();
        write(file, rays, true);

        Loader.load(hdf5.class);
        long h5 = hdf5.H5Fopen(file.getAbsolutePath(), hdf5.H5F_ACC_RDONLY, hdf5.H5P_DEFAULT);
        assertTrue(h5 >= 0, "The generated file must be a valid HDF5 file");
        try {
            assertTrue(hdf5.H5Lexists(h5, "run001/begin", hdf5.H5P_DEFAULT) > 0);
            for (String name : DATASET_NAMES) {
                String path = "run001/begin/" + name;
                assertTrue(hdf5.H5Lexists(h5, path, hdf5.H5P_DEFAULT) > 0,
                        "Missing dataset " + name);
                long dataset = hdf5.H5Dopen2(h5, path, hdf5.H5P_DEFAULT);
                assertTrue(dataset >= 0, "Dataset " + name + " must open");
                long space = hdf5.H5Dget_space(dataset);
                assertEquals(1, hdf5.H5Sget_simple_extent_ndims(space));
                long[] dimensions = new long[1];
                assertEquals(1, hdf5.H5Sget_simple_extent_dims(space, dimensions,
                        (long[]) null));
                assertEquals(rays.length, dimensions[0]);
                hdf5.H5Sclose(space);
                hdf5.H5Dclose(dataset);
            }
        } finally {
            hdf5.H5Fclose(h5);
        }
    }

    @Test
    void maximumRayCountLimitsReading() throws Exception {
        double[][] rays = new double[10][Shadow4File.NCOL];
        File file = directory.resolve("limited.h5").toFile();
        write(file, rays, true);

        try (Shadow4File reader = new Shadow4File(false, Shadow4File.NCOL, 4, file)) {
            assertEquals(4, reader.getNrays());
            double[] buffer = new double[Shadow4File.NCOL];
            for (int i = 0; i < 4; i++) {
                reader.read(buffer);
            }
            assertThrows(EOFException.class, () -> reader.read(buffer));
        }
    }

    @Test
    void emptyRaySetRoundTrips() throws Exception {
        File file = directory.resolve("empty.h5").toFile();
        write(file, new double[0][Shadow4File.NCOL], true);

        try (Shadow4File reader = new Shadow4File(false, Shadow4File.NCOL, 10, file)) {
            assertEquals(0, reader.getNrays());
            assertThrows(EOFException.class,
                    () -> reader.read(new double[Shadow4File.NCOL]));
        }
    }

    @Test
    void abortingLeavesTheDestinationUntouched() throws Exception {
        File file = directory.resolve("aborted.h5").toFile();
        write(file, new double[][]{new double[Shadow4File.NCOL]}, false);

        assertFalse(file.exists(), "An aborted conversion must not create the destination");
        try (Stream<Path> entries = Files.list(directory)) {
            assertTrue(entries.findAny().isEmpty(), "Temporary files must be removed");
        }
    }

    @Test
    void nonHdf5InputIsReportedAsCorruption() throws Exception {
        File file = directory.resolve("not-hdf5.h5").toFile();
        Files.writeString(file.toPath(), "this is not HDF5\n", StandardCharsets.UTF_8);

        assertThrows(ShadowFiles.FileIsCorruptedException.class,
                () -> new Shadow4File(false, Shadow4File.NCOL, 10, file));
    }

    @Test
    void wrongColumnCountIsRejected() {
        File file = directory.resolve("never.h5").toFile();
        assertThrows(IllegalArgumentException.class,
                () -> new Shadow4File(true, Shadow4File.NCOL - 1, 1, file));
    }

    @Test
    void generatedFileCarriesShadow4Attributes() throws Exception {
        double[][] rays = new double[3][Shadow4File.NCOL];
        File file = directory.resolve("attributes.h5").toFile();
        write(file, rays, true);

        Loader.load(hdf5.class);
        long h5 = hdf5.H5Fopen(file.getAbsolutePath(), hdf5.H5F_ACC_RDONLY, hdf5.H5P_DEFAULT);
        assertTrue(h5 >= 0, "The generated file must be a valid HDF5 file");
        try {
            // Root file attributes.
            assertEquals("entry", readStringAttribute(h5, "default"));
            assertTrue(hdf5.H5Aexists(h5, "file_name") > 0);
            assertTrue(hdf5.H5Aexists(h5, "creator") > 0);

            // run001 group attributes.
            long run = hdf5.H5Gopen2(h5, "run001", hdf5.H5P_DEFAULT);
            assertTrue(run >= 0);
            try {
                assertEquals("NXentry", readStringAttribute(run, "NX_class"));
                assertEquals("begin", readStringAttribute(run, "default"));
            } finally {
                hdf5.H5Gclose(run);
            }

            // begin group and dataset attributes.
            long begin = hdf5.H5Gopen2(h5, "run001/begin", hdf5.H5P_DEFAULT);
            assertTrue(begin >= 0);
            try {
                assertEquals("NXdata", readStringAttribute(begin, "NX_class"));
                assertEquals("col03 z", readStringAttribute(begin, "signal"));
                assertEquals("col01 x", readStringAttribute(begin, "axes"));

                for (int column = 0; column < Shadow4File.NCOL; column++) {
                    long dataset = hdf5.H5Dopen2(begin, DATASET_NAMES[column],
                            hdf5.H5P_DEFAULT);
                    assertTrue(dataset >= 0, DATASET_NAMES[column]);
                    try {
                        assertEquals("column " + (column + 1),
                                readStringAttribute(dataset, "long_name"));
                    } finally {
                        hdf5.H5Dclose(dataset);
                    }
                }
            } finally {
                hdf5.H5Gclose(begin);
            }
        } finally {
            hdf5.H5Fclose(h5);
        }
    }

    /**
     * Reads a fixed-length string attribute from an HDF5 object.
     *
     * @param locId file, group, or dataset identifier
     * @param name attribute name
     * @return the attribute value without trailing null padding
     * @throws Exception when the attribute cannot be read
     */
    private static String readStringAttribute(long locId, String name) throws Exception {
        long attribute = hdf5.H5Aopen(locId, name, hdf5.H5P_DEFAULT);
        assertTrue(attribute >= 0, "Attribute " + name + " must exist");
        long type = hdf5.H5Aget_type(attribute);
        try {
            long size = hdf5.H5Tget_size(type);
            BytePointer buffer = new BytePointer(size);
            try {
                assertEquals(0, hdf5.H5Aread(attribute, type, buffer));
                String value = buffer.getString();
                int terminator = value.indexOf('\u0000');
                return terminator >= 0 ? value.substring(0, terminator) : value;
            } finally {
                buffer.close();
            }
        } finally {
            hdf5.H5Tclose(type);
            hdf5.H5Aclose(attribute);
        }
    }

    /**
     * Writes the supplied rays with the non-interactive constructor.
     *
     * @param file destination file
     * @param rays data to write
     * @param commit whether the output should be moved into place
     * @throws Exception when writing fails
     */
    private static void write(File file, double[][] rays, boolean commit) throws Exception {
        try (Shadow4File writer = new Shadow4File(true, Shadow4File.NCOL, rays.length, file)) {
            for (double[] ray : rays) {
                writer.write(ray);
            }
            if (commit) {
                writer.commit();
            }
        }
    }
}
