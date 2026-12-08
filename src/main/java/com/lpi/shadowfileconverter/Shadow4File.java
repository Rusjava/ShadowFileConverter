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

import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

import org.bytedeco.hdf5.global.hdf5;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.DoublePointer;
import org.bytedeco.javacpp.Loader;
import org.bytedeco.javacpp.LongPointer;

/**
 * Reads and writes SHADOW4 ray sets stored as HDF5 files.
 *
 * <p>The layout matches {@code shadow4.beam.s4_beam.S4Beam.write_h5}: the file
 * contains a {@code run001} group with a {@code begin} subgroup, and that
 * subgroup holds 18 one-dimensional {@code float64} datasets named
 * {@code " 1: X"} through {@code "18: Ez\u209A"}. No attributes are required;
 * {@code S4Beam.load_h5} reads the datasets by name.</p>
 *
 * <p>Output is written to a temporary file next to the destination and moved
 * into place only after {@link #commit()} and a successful {@link #close()}.
 * Rows are buffered so that each HDF5 write covers many rays.</p>
 *
 * <p>The lost-ray flag follows the SHADOW ray-set semantics shared by SHADOW3
 * and SHADOW4: a positive flag marks a good ray, a negative flag a lost ray.
 * Values that are not positive, such as the zero flag that some SHADOW3 sources
 * use for lost rays, are rewritten to the SHADOW4 lost value, so a generated file
 * never mixes ray arrays sized for good rays with ray arrays sized for all the
 * stored rays.</p>
 */
public class Shadow4File implements RayFile {

    /**
     * Number of columns in a SHADOW4 ray set.
     */
    static final int NCOL = 18;

    /**
     * Lost-ray flag used by SHADOW4 when a ray has to be marked as lost.
     */
    private static final double FLAG_LOST_VALUE = -1.0;

    /**
     * Dataset names used by {@code S4Beam.column_short_names_with_column_number()}.
     */
    private static final String[] COLUMN_NAMES = {
        " 1: X", " 2: Y", " 3: Z", " 4: X'", " 5: Z'", " 6: Z'",
        " 7: Ex\u209B", " 8: Ey\u209B", " 9: Ez\u209B",
        "10: Flag", "11: K", "12: Idx", "13: Opt. Path",
        "14: Phase\u209B", "15: Phase\u209A",
        "16: Ex\u209A", "17: Ey\u209A", "18: Ez\u209A"
    };

    private static final int BUFFER_RAYS = 8192;

    private static final byte[] HDF5_MAGIC = {
        (byte) 0x89, 'H', 'D', 'F', '\r', '\n', 0x1A, '\n'
    };

    static {
        Loader.load(hdf5.class);
    }

    private final boolean write;
    private final File file;
    private File targetFile;
    private File tempFile;
    private boolean committed;
    private int nrays;
    private int rayCounter;

    private long fileId = -1;
    private long runGroupId = -1;
    private long groupId = -1;
    private final long[] datasetIds = new long[NCOL];

    private double[][] writeBuffer;
    private double[] columnBuffer;
    private int writeCount;
    private long writeOffset;

    private double[][] readBuffer;
    private int readCount;
    private int readPos;

    /**
     * Opens a SHADOW4 HDF5 ray set.
     *
     * @param write false to read, true to write
     * @param ncol number of columns; must be 18
     * @param nrays number of rays to write, or the largest number to read
     * @param file file to open
     * @throws IOException on I/O failure
     * @throws ShadowFiles.FileIsCorruptedException when an input file is not a
     * valid SHADOW4 ray set
     */
    Shadow4File(boolean write, int ncol, int nrays, File file)
            throws IOException, ShadowFiles.FileIsCorruptedException {
        if (ncol != NCOL) {
            throw new IllegalArgumentException(
                    "A SHADOW4 ray set must have exactly " + NCOL + " columns");
        }
        if (nrays < 0) {
            throw new IllegalArgumentException("nrays must not be negative");
        }
        if (file == null) {
            throw new IllegalArgumentException("A file is required");
        }
        this.write = write;
        this.file = file;
        this.rayCounter = 0;
        if (write) {
            this.nrays = nrays;
            openForWriting();
        } else {
            openForReading(nrays);
        }
    }

    /**
     * Creates the temporary HDF5 file and its dataset hierarchy.
     *
     * @throws IOException when the file cannot be created
     */
    private void openForWriting() throws IOException {
        targetFile = file;
        tempFile = createTempFile(targetFile);
        long space = -1;
        long dcpl = -1;
        try {
            fileId = hdf5.H5Fcreate(tempFile.getAbsolutePath(), hdf5.H5F_ACC_TRUNC,
                    hdf5.H5P_DEFAULT, hdf5.H5P_DEFAULT);
            requireId(fileId, "create the HDF5 file");

            runGroupId = hdf5.H5Gcreate2(fileId, "run001", hdf5.H5P_DEFAULT,
                    hdf5.H5P_DEFAULT, hdf5.H5P_DEFAULT);
            requireId(runGroupId, "create the run001 group");

            groupId = hdf5.H5Gcreate2(runGroupId, "begin", hdf5.H5P_DEFAULT,
                    hdf5.H5P_DEFAULT, hdf5.H5P_DEFAULT);
            requireId(groupId, "create the begin group");

            space = hdf5.H5Screate_simple(1, new LongPointer(new long[]{nrays}), null);
            requireId(space, "create the dataset space");

            dcpl = hdf5.H5Pcreate(hdf5.H5P_CLS_DATASET_CREATE_ID_g());
            requireId(dcpl, "create the dataset properties");

            int bufferRows = Math.max(1, Math.min(nrays, BUFFER_RAYS));
            check(hdf5.H5Pset_chunk(dcpl, 1, new LongPointer(new long[]{bufferRows})),
                    "set the dataset chunk size");

            for (int column = 0; column < NCOL; column++) {
                datasetIds[column] = hdf5.H5Dcreate2(groupId, COLUMN_NAMES[column],
                        hdf5.H5T_NATIVE_DOUBLE_g(), space, hdf5.H5P_DEFAULT, dcpl,
                        hdf5.H5P_DEFAULT);
                requireId(datasetIds[column], "create dataset " + COLUMN_NAMES[column].trim());
            }

            writeHdf5Attributes(targetFile.getName());

            writeBuffer = new double[bufferRows][NCOL];
            columnBuffer = new double[bufferRows];
            writeCount = 0;
            writeOffset = 0;
        } catch (IOException | RuntimeException ex) {
            cleanupAfterFailedConstruction();
            throw ex;
        } finally {
            if (space >= 0) {
                hdf5.H5Sclose(space);
            }
            if (dcpl >= 0) {
                hdf5.H5Pclose(dcpl);
            }
        }
    }

    /**
     * Opens an input file and validates its dataset hierarchy.
     *
     * @param maxRays largest number of rays to expose
     * @throws IOException on I/O failure
     * @throws ShadowFiles.FileIsCorruptedException when the file is not a
     * valid SHADOW4 ray set
     */
    private void openForReading(int maxRays)
            throws IOException, ShadowFiles.FileIsCorruptedException {
        if (!looksLikeHdf5(file)) {
            throw new ShadowFiles.FileIsCorruptedException(0,
                    "The selected file is not an HDF5 file.");
        }

        fileId = hdf5.H5Fopen(file.getAbsolutePath(), hdf5.H5F_ACC_RDONLY,
                hdf5.H5P_DEFAULT);
        if (fileId < 0) {
            throw new ShadowFiles.FileIsCorruptedException(0,
                    "The HDF5 file could not be opened.");
        }

        try {
            groupId = openDataGroup(fileId);
            if (groupId < 0) {
                throw new ShadowFiles.FileIsCorruptedException(0,
                        "The file does not contain SHADOW4 ray data "
                        + "(expected the run001/begin group).");
            }

            long length = -1;
            for (int column = 0; column < NCOL; column++) {
                if (hdf5.H5Lexists(groupId, COLUMN_NAMES[column], hdf5.H5P_DEFAULT) <= 0) {
                    throw new ShadowFiles.FileIsCorruptedException(0,
                            "The SHADOW4 ray set does not contain column "
                            + (column + 1) + ".");
                }
                datasetIds[column] = hdf5.H5Dopen2(groupId, COLUMN_NAMES[column],
                        hdf5.H5P_DEFAULT);
                if (datasetIds[column] < 0) {
                    throw new ShadowFiles.FileIsCorruptedException(0,
                            "Column " + (column + 1) + " could not be opened.");
                }

                long space = hdf5.H5Dget_space(datasetIds[column]);
                if (space < 0) {
                    throw new ShadowFiles.FileIsCorruptedException(0,
                            "Column " + (column + 1) + " has no data space.");
                }
                try {
                    int dimensions = hdf5.H5Sget_simple_extent_ndims(space);
                    long[] sizes = new long[Math.max(1, dimensions)];
                    if (dimensions != 1
                            || hdf5.H5Sget_simple_extent_dims(space, sizes, (long[]) null) != 1) {
                        throw new ShadowFiles.FileIsCorruptedException(0,
                                "Column " + (column + 1) + " is not a one-dimensional array.");
                    }
                    if (length < 0) {
                        length = sizes[0];
                    } else if (sizes[0] != length) {
                        throw new ShadowFiles.FileIsCorruptedException(0,
                                "The SHADOW4 columns have different lengths.");
                    }
                } finally {
                    hdf5.H5Sclose(space);
                }
            }

            this.nrays = (int) Math.min(length, (long) maxRays);
            int blockRows = Math.max(1, Math.min(this.nrays, BUFFER_RAYS));
            readBuffer = new double[NCOL][blockRows];
            readCount = 0;
            readPos = 0;
        } catch (ShadowFiles.FileIsCorruptedException | RuntimeException ex) {
            releaseNativeResources(null);
            throw ex;
        }
    }

    /**
     * Finds the group that holds the ray datasets.
     *
     * @param file HDF5 file identifier
     * @return the group identifier, or -1 when no known layout is present
     */
    private static long openDataGroup(long file) {
        if (hdf5.H5Lexists(file, "run001/begin", hdf5.H5P_DEFAULT) > 0) {
            return hdf5.H5Gopen2(file, "run001/begin", hdf5.H5P_DEFAULT);
        }
        if (hdf5.H5Lexists(file, "begin", hdf5.H5P_DEFAULT) > 0) {
            return hdf5.H5Gopen2(file, "begin", hdf5.H5P_DEFAULT);
        }
        return -1;
    }

    @Override
    public int getNcol() {
        return NCOL;
    }

    @Override
    public int getNrays() {
        return nrays;
    }

    @Override
    public File getFile() {
        return file;
    }

    @Override
    public synchronized void commit() {
        this.committed = true;
    }

    @Override
    public synchronized void abort() {
        this.committed = false;
    }

    @Override
    public synchronized void write(double[] ray) throws IOException {
        if (ray == null || ray.length < NCOL) {
            throw new IllegalArgumentException(
                    "A SHADOW4 ray must contain at least " + NCOL + " values");
        }
        if (writeBuffer == null) {
            throw new IOException("The SHADOW4 file is not open for writing.");
        }
        System.arraycopy(ray, 0, writeBuffer[writeCount], 0, NCOL);
        writeBuffer[writeCount][9] = normalizeLostFlag(ray[9]);
        writeCount++;
        rayCounter++;
        if (writeCount == writeBuffer.length) {
            flush();
        }
    }

    /**
     * Writes the buffered rows to all 18 datasets.
     *
     * @throws IOException when a dataset cannot be written
     */
    private void flush() throws IOException {
        if (writeCount == 0) {
            return;
        }
        int count = writeCount;
        long offset = writeOffset;
        try {
            for (int column = 0; column < NCOL; column++) {
                for (int row = 0; row < count; row++) {
                    columnBuffer[row] = writeBuffer[row][column];
                }
                writeHyperslab(datasetIds[column], offset, columnBuffer, count);
            }
        } finally {
            writeOffset += count;
            writeCount = 0;
        }
    }

    /**
     * Writes a contiguous run of values into one dataset.
     *
     * @param dataset dataset identifier
     * @param offset first row to write
     * @param values source values
     * @param count number of values
     * @throws IOException when the write fails
     */
    private static void writeHyperslab(long dataset, long offset, double[] values, int count)
            throws IOException {
        long fileSpace = hdf5.H5Dget_space(dataset);
        requireId(fileSpace, "access a dataset");
        long memorySpace = -1;
        try {
            check(hdf5.H5Sselect_hyperslab(fileSpace, hdf5.H5S_SELECT_SET,
                    new LongPointer(new long[]{offset}), new LongPointer(new long[]{1}),
                    new LongPointer(new long[]{count}), new LongPointer(new long[]{1})),
                    "select a dataset region");
            memorySpace = hdf5.H5Screate_simple(1, new LongPointer(new long[]{count}), null);
            requireId(memorySpace, "create a memory space");
            DoublePointer pointer = new DoublePointer(count);
            try {
                pointer.put(values, 0, count);
                check(hdf5.H5Dwrite(dataset, hdf5.H5T_NATIVE_DOUBLE_g(), memorySpace,
                        fileSpace, hdf5.H5P_DEFAULT, pointer),
                        "write a dataset");
            } finally {
                pointer.close();
            }
        } finally {
            if (memorySpace >= 0) {
                hdf5.H5Sclose(memorySpace);
            }
            hdf5.H5Sclose(fileSpace);
        }
    }

    @Override
    public synchronized void read(double[] ray) throws EOFException, IOException,
            ShadowFiles.EndOfLineException, ShadowFiles.FileIsCorruptedException {
        if (ray == null || ray.length < NCOL) {
            throw new IllegalArgumentException(
                    "A ray buffer must hold at least " + NCOL + " values");
        }
        if (rayCounter >= nrays) {
            throw new EOFException();
        }
        if (readPos >= readCount) {
            loadBlock(rayCounter);
        }
        for (int column = 0; column < NCOL; column++) {
            ray[column] = readBuffer[column][readPos];
        }
        ray[9] = normalizeLostFlag(ray[9]);
        readPos++;
        rayCounter++;
    }

    /**
     * Reads a block of rows from every dataset into the row cache.
     *
     * @param start first row to read
     * @throws IOException on I/O failure
     * @throws ShadowFiles.FileIsCorruptedException when a dataset is unreadable
     */
    private void loadBlock(int start)
            throws IOException, ShadowFiles.FileIsCorruptedException {
        int count = Math.min(readBuffer[0].length, nrays - start);
        for (int column = 0; column < NCOL; column++) {
            try {
                readHyperslab(datasetIds[column], start, readBuffer[column], count);
            } catch (IOException ex) {
                throw new ShadowFiles.FileIsCorruptedException(rayCounter,
                        "The SHADOW4 ray data could not be read.", ex);
            }
        }
        readCount = count;
        readPos = 0;
    }

    /**
     * Reads a contiguous run of values from one dataset.
     *
     * @param dataset dataset identifier
     * @param offset first row to read
     * @param values destination values
     * @param count number of values
     * @throws IOException when the read fails
     */
    private static void readHyperslab(long dataset, long offset, double[] values, int count)
            throws IOException {
        long fileSpace = hdf5.H5Dget_space(dataset);
        requireId(fileSpace, "access a dataset");
        long memorySpace = -1;
        try {
            check(hdf5.H5Sselect_hyperslab(fileSpace, hdf5.H5S_SELECT_SET,
                    new LongPointer(new long[]{offset}), new LongPointer(new long[]{1}),
                    new LongPointer(new long[]{count}), new LongPointer(new long[]{1})),
                    "select a dataset region");
            memorySpace = hdf5.H5Screate_simple(1, new LongPointer(new long[]{count}), null);
            requireId(memorySpace, "create a memory space");
            DoublePointer pointer = new DoublePointer(count);
            try {
                check(hdf5.H5Dread(dataset, hdf5.H5T_NATIVE_DOUBLE_g(), memorySpace,
                        fileSpace, hdf5.H5P_DEFAULT, pointer),
                        "read a dataset");
                pointer.get(values, 0, count);
            } finally {
                pointer.close();
            }
        } finally {
            if (memorySpace >= 0) {
                hdf5.H5Sclose(memorySpace);
            }
            hdf5.H5Sclose(fileSpace);
        }
    }

    @Override
    public synchronized void close() throws IOException {
        IOException failure = null;
        if (write && writeBuffer != null) {
            try {
                flush();
            } catch (IOException ex) {
                failure = ex;
            }
        }

        failure = releaseNativeResources(failure);

        if (write && tempFile != null) {
            if (failure == null && committed) {
                try {
                    moveTempIntoPlace();
                } catch (IOException ex) {
                    failure = ex;
                }
            } else {
                try {
                    Files.deleteIfExists(tempFile.toPath());
                } catch (IOException ex) {
                    if (failure == null) {
                        failure = ex;
                    }
                }
            }
            tempFile = null;
        }

        if (failure != null) {
            throw failure;
        }
    }

    /**
     * Closes every open HDF5 object.
     *
     * @param failure an existing failure to report, or null
     * @return the first close failure, or the supplied failure
     */
    private IOException releaseNativeResources(IOException failure) {
        for (int column = 0; column < NCOL; column++) {
            if (datasetIds[column] >= 0) {
                if (hdf5.H5Dclose(datasetIds[column]) < 0 && failure == null) {
                    failure = new IOException("Could not close an HDF5 dataset.");
                }
                datasetIds[column] = -1;
            }
        }
        if (groupId >= 0) {
            if (hdf5.H5Gclose(groupId) < 0 && failure == null) {
                failure = new IOException("Could not close the HDF5 data group.");
            }
            groupId = -1;
        }
        if (runGroupId >= 0) {
            if (hdf5.H5Gclose(runGroupId) < 0 && failure == null) {
                failure = new IOException("Could not close the HDF5 run group.");
            }
            runGroupId = -1;
        }
        if (fileId >= 0) {
            if (hdf5.H5Fclose(fileId) < 0 && failure == null) {
                failure = new IOException("Could not close the HDF5 file.");
            }
            fileId = -1;
        }
        return failure;
    }

    /**
     * Releases resources if construction fails after the temporary file has
     * been created.
     */
    private void cleanupAfterFailedConstruction() {
        releaseNativeResources(null);
        if (tempFile != null) {
            try {
                Files.deleteIfExists(tempFile.toPath());
            } catch (IOException ignored) {
                // Nothing useful can be done while cleaning up.
            }
            tempFile = null;
        }
    }

    /**
     * Creates a temporary file next to the requested destination.
     *
     * @param target destination file
     * @return temporary file
     * @throws IOException when the file cannot be created
     */
    private static File createTempFile(File target) throws IOException {
        File absolute = target.getAbsoluteFile();
        File parent = absolute.getParentFile();
        if (parent == null) {
            parent = new File(".");
        }
        return File.createTempFile("sfc-" + absolute.getName() + "-", ".tmp", parent);
    }

    /**
     * Moves the completed temporary file to its destination.
     *
     * @throws IOException when the move fails
     */
    private void moveTempIntoPlace() throws IOException {
        Path source = tempFile.toPath();
        Path target = targetFile.toPath();
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Ensures that a lost-ray flag follows the SHADOW ray-set semantics.
     *
     * <p>A positive flag marks a good ray, a negative flag a lost ray; the
     * SHADOW4 lost value is negative. Flags that are not positive, such as the
     * zero flag that some SHADOW3 sources use for lost rays, are rewritten to
     * the SHADOW4 lost value, so a ray set written to or read from SHADOW4 never
     * carries an ambiguous flag that makes the good-ray and all-ray views
     * disagree.</p>
     *
     * @param flag raw lost-ray flag of the ray
     * @return the normalized flag
     */
    private static double normalizeLostFlag(double flag) {
        if (flag > 0.0) {
            return flag;
        }
        if (flag < 0.0) {
            return flag;
        }
        return FLAG_LOST_VALUE;
    }

    /**
     * Checks for the HDF5 signature at the start of the file.
     *
     * @param file file to inspect
     * @return true when the file starts with an HDF5 superblock
     * @throws IOException when the file cannot be read
     */
    private static boolean looksLikeHdf5(File file) throws IOException {
        try (FileChannel channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)) {
            ByteBuffer buffer = ByteBuffer.allocate(HDF5_MAGIC.length);
            long[] offsets = {0, 512, 1024};
            for (long offset : offsets) {
                if (offset + HDF5_MAGIC.length > channel.size()) {
                    break;
                }
                buffer.clear();
                if (channel.read(buffer, offset) != HDF5_MAGIC.length) {
                    continue;
                }
                boolean matches = true;
                for (int i = 0; i < HDF5_MAGIC.length; i++) {
                    if (buffer.get(i) != HDF5_MAGIC[i]) {
                        matches = false;
                        break;
                    }
                }
                if (matches) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * Ensures that an HDF5 call returned a valid object identifier.
     *
     * @param id returned identifier
     * @param action description used in the error message
     * @throws IOException when the identifier is invalid
     */
    private static void requireId(long id, String action) throws IOException {
        if (id < 0) {
            throw new IOException("Could not " + action + " in the HDF5 file.");
        }
    }

    /**
     * Ensures that an HDF5 call succeeded.
     *
     * @param result returned status
     * @param action description used in the error message
     * @throws IOException when the status is negative
     */
    private static void check(int result, String action) throws IOException {
        if (result < 0) {
            throw new IOException("Could not " + action + " in the HDF5 file.");
        }
    }

    /**
     * Writes a fixed-length string attribute to an HDF5 object.
     *
     * <p>The attribute is stored with a scalar dataspace and a string datatype
     * sized to the value, matching how {@code S4Beam.write_h5} stores its
     * string attributes.</p>
     *
     * @param locId identifier of the file, group, or dataset that receives the
     *        attribute
     * @param name attribute name
     * @param value attribute value
     * @throws IOException when the attribute cannot be written
     */
    private static void writeStringAttribute(long locId, String name, String value)
            throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        long stringType = hdf5.H5Tcopy(hdf5.H5T_C_S1_g());
        requireId(stringType, "copy the string type");
        long scalar = -1;
        long attribute = -1;
        BytePointer buffer = null;
        try {
            check(hdf5.H5Tset_size(stringType, bytes.length + 1), "size the string type");
            check(hdf5.H5Tset_strpad(stringType, hdf5.H5T_STR_NULLPAD),
                    "pad the string type");
            scalar = hdf5.H5Screate(hdf5.H5S_SCALAR);
            requireId(scalar, "create a scalar space for attribute " + name);
            attribute = hdf5.H5Acreate2(locId, name, stringType, scalar,
                    hdf5.H5P_DEFAULT, hdf5.H5P_DEFAULT);
            requireId(attribute, "create attribute " + name);
            buffer = new BytePointer(bytes.length + 1);
            buffer.put(bytes, 0, bytes.length);
            check(hdf5.H5Awrite(attribute, stringType, buffer), "write attribute " + name);
        } finally {
            if (buffer != null) {
                buffer.close();
            }
            if (attribute >= 0) {
                hdf5.H5Aclose(attribute);
            }
            if (scalar >= 0) {
                hdf5.H5Sclose(scalar);
            }
            hdf5.H5Tclose(stringType);
        }
    }

    /**
     * Writes a scalar double attribute to an HDF5 object.
     *
     * @param locId identifier of the file, group, or dataset that receives the
     *        attribute
     * @param name attribute name
     * @param value attribute value
     * @throws IOException when the attribute cannot be written
     */
    private static void writeDoubleAttribute(long locId, String name, double value)
            throws IOException {
        long scalar = hdf5.H5Screate(hdf5.H5S_SCALAR);
        requireId(scalar, "create a scalar space for attribute " + name);
        long attribute = -1;
        DoublePointer buffer = null;
        try {
            attribute = hdf5.H5Acreate2(locId, name, hdf5.H5T_NATIVE_DOUBLE_g(), scalar,
                    hdf5.H5P_DEFAULT, hdf5.H5P_DEFAULT);
            requireId(attribute, "create attribute " + name);
            buffer = new DoublePointer(1);
            buffer.put(0, value);
            check(hdf5.H5Awrite(attribute, hdf5.H5T_NATIVE_DOUBLE_g(), buffer),
                    "write attribute " + name);
        } finally {
            if (buffer != null) {
                buffer.close();
            }
            if (attribute >= 0) {
                hdf5.H5Aclose(attribute);
            }
            hdf5.H5Sclose(scalar);
        }
    }

    /**
     * Writes the HDF5 attributes that {@code S4Beam.write_h5} adds to a ray set.
     *
     * <p>SHADOW4 relies on these attributes to recognise a beam and to choose
     * what to plot. The root file receives {@code default}, {@code file_name},
     * {@code file_time}, {@code creator}, {@code HDF5_Version} and
     * {@code h5py_version}; the {@code run001} group receives
     * {@code NX_class} and {@code default}; the {@code begin} group receives
     * {@code NX_class}, {@code signal} and {@code axes}; and each of the 18
     * datasets receives a {@code long_name} attribute.</p>
     *
     * @param filename destination file name recorded in the {@code file_name}
     *        attribute
     * @throws IOException when an attribute cannot be written
     */
    private void writeHdf5Attributes(String filename) throws IOException {
        writeStringAttribute(fileId, "default", "entry");
        writeStringAttribute(fileId, "file_name", filename);
        writeDoubleAttribute(fileId, "file_time", System.currentTimeMillis() / 1000.0);
        writeStringAttribute(fileId, "creator", "shadowfileconverter");
        writeStringAttribute(fileId, "HDF5_Version", "1.14.3");
        writeStringAttribute(fileId, "h5py_version", "3.14.0");

        writeStringAttribute(runGroupId, "NX_class", "NXentry");
        writeStringAttribute(runGroupId, "default", "begin");

        writeStringAttribute(groupId, "NX_class", "NXdata");
        writeStringAttribute(groupId, "signal", "col03 z");
        writeStringAttribute(groupId, "axes", "col01 x");

        for (int column = 0; column < NCOL; column++) {
            writeStringAttribute(datasetIds[column], "long_name", "column " + (column + 1));
        }
    }
}
