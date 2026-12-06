/*
 * Copyright (C) 2015 Ruslan Feshchenko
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

import java.io.File;
import java.util.NoSuchElementException;
import java.util.InputMismatchException;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.DataOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.EOFException;
import java.io.Closeable;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import java.util.Scanner;
import javax.swing.SwingUtilities;

/*
 * General class for reading/writing Shadow files
 *
 * @author Ruslan Feshchenko
 * @version 3.0
 */
public class ShadowFiles implements Closeable {

    //The number of columns in a standad Shadow file
    static final int MAX_NCOL = 18;
    
    //parameters
    protected final boolean write;
    protected final boolean binary;
    protected File file = null;
    protected File targetFile = null;
    protected File tempFile = null;
    protected boolean committed = false;
    protected Object stream = null;
    protected int ncol;
    protected int nrays;
    protected int rayCounter;

    /**
     * Main constructor
     *
     * @param write false - open for reading, true - open for writing
     * @param binary false - open for text I/O, true - open for binary I/O
     * @param ncol number of columns
     * @param nrays number of rays
     * @param pFile default file
     * @throws java.io.FileNotFoundException
     * @throws com.lpi.shadowfileconverter.ShadowFiles.EndOfLineException thrown when
     * end of line is reached
     * @throws com.lpi.shadowfileconverter.ShadowFiles.FileIsCorruptedException thrown
     * when the integer column or ray number can not be interpreted
     * @throws com.lpi.shadowfileconverter.ShadowFiles.FileNotOpenedException thrown
     * when the user cancels file opening
     * @throws java.lang.InterruptedException
     * @throws java.lang.reflect.InvocationTargetException
     */
    public ShadowFiles(boolean write, boolean binary, int ncol, int nrays, File pFile) throws IOException,
            EndOfLineException, FileIsCorruptedException, FileNotOpenedException, InterruptedException, InvocationTargetException {
        this(write, binary, ncol, nrays, pFile, true);
    }

    /**
     * Constructor with an explicit interactive switch. When {@code interactive}
     * is false no Swing dialog is shown, which makes the class usable without a
     * graphical environment. The application always uses the public
     * five-argument constructor.
     *
     * @param write false - open for reading, true - open for writing
     * @param binary false - open for text I/O, true - open for binary I/O
     * @param ncol number of columns
     * @param nrays number of rays
     * @param pFile file to use; mandatory in non-interactive mode
     * @param interactive whether file choosers and overwrite prompts are shown
     * @throws java.io.FileNotFoundException
     * @throws com.lpi.shadowfileconverter.ShadowFiles.EndOfLineException thrown when
     * end of line is reached
     * @throws com.lpi.shadowfileconverter.ShadowFiles.FileIsCorruptedException thrown
     * when the integer column or ray number can not be interpreted
     * @throws com.lpi.shadowfileconverter.ShadowFiles.FileNotOpenedException thrown
     * when the user cancels file opening
     * @throws java.lang.InterruptedException
     * @throws java.lang.reflect.InvocationTargetException
     */
    ShadowFiles(boolean write, boolean binary, int ncol, int nrays, File pFile, boolean interactive)
            throws IOException, EndOfLineException, FileIsCorruptedException, FileNotOpenedException,
            InterruptedException, InvocationTargetException {
        if (ncol < 1 || ncol > MAX_NCOL) {
            throw new IllegalArgumentException("ncol must be between 1 and " + MAX_NCOL);
        }
        if (nrays < 0) {
            throw new IllegalArgumentException("nrays must not be negative");
        }
        if (!interactive && pFile == null) {
            throw new IllegalArgumentException("A file is required in non-interactive mode");
        }
        this.write = write;
        this.binary = binary;
        this.ncol = ncol;
        this.nrays = nrays;
        this.rayCounter = 0;
        this.file = pFile;
        boolean proceed;
        if (interactive) {
            if (write) {
                proceed = openWrite(binary
                        ? "Choose a binary file to save a ray set in"
                        : "Choose a text file to save a ray set in");
            } else {
                proceed = openRead(binary
                        ? "Choose a binary file with ray data"
                        : "Choose a text file with ray data");
            }
        } else {
            proceed = true;
        }
        if (write) {
            if (binary) {
                if (proceed) {
                    targetFile = file;
                    tempFile = createTempFile(targetFile);
                    try {
                        stream = new DataOutputStream(
                                new BufferedOutputStream(new FileOutputStream(tempFile, false)));
                        ((DataOutputStream) stream).writeInt(Integer.reverseBytes(12));
                        ((DataOutputStream) stream).writeInt(Integer.reverseBytes(ncol));
                        ((DataOutputStream) stream).writeInt(Integer.reverseBytes(nrays));
                        ((DataOutputStream) stream).writeInt(0);
                        ((DataOutputStream) stream).writeInt(Integer.reverseBytes(12));
                    } catch (IOException | RuntimeException ex) {
                        cleanupAfterFailedConstruction();
                        throw ex;
                    }
                } else {
                    throw new FileNotOpenedException();
                }
            } else {
                if (proceed) {
                    targetFile = file;
                    tempFile = createTempFile(targetFile);
                    try {
                        stream = new BufferedWriter(
                                Files.newBufferedWriter(tempFile.toPath(), StandardCharsets.UTF_8));
                        BufferedWriter writer = (BufferedWriter) stream;
                        writer.write(Integer.toString(ncol));
                        writer.write(' ');
                        writer.write(Integer.toString(nrays));
                        writer.newLine();
                    } catch (IOException | RuntimeException ex) {
                        cleanupAfterFailedConstruction();
                        throw ex;
                    }
                } else {
                    throw new FileNotOpenedException();
                }
            }
        } else {
            if (binary) {
                if (proceed) {
                    stream = new DataInputStream(new BufferedInputStream(new FileInputStream(file)));
                    try {
                        if (readLittleEndianInt() != 12) {
                            throw new FileIsCorruptedException(0);
                        }
                        int headerNcol = readLittleEndianInt();
                        int headerNrays = readLittleEndianInt();
                        int headerFlags = readLittleEndianInt();
                        if (readLittleEndianInt() != 12) {
                            throw new FileIsCorruptedException(0);
                        }
                        if ((headerFlags & 0xFF) != 0) {
                            throw new FileIsCorruptedException(0);
                        }
                        validateHeader(headerNcol, headerNrays, ncol);
                        this.ncol = headerNcol;
                        this.nrays = Math.min(headerNrays, nrays);
                    } catch (EOFException e) {
                        throw new FileIsCorruptedException(0);
                    }
                } else {
                    throw new FileNotOpenedException();
                }
            } else {
                if (proceed) {
                    stream = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8);
                    String line = ((BufferedReader) stream).readLine();
                    if (line == null) {
                        throw new EOFException();
                    }
                    Scanner header = new Scanner(line).useLocale(Locale.ROOT);
                    try {
                        int headerNcol = header.nextInt();
                        int headerNrays = header.nextInt();
                        validateHeader(headerNcol, headerNrays, ncol);
                        this.ncol = headerNcol;
                        this.nrays = Math.min(headerNrays, nrays);
                    } catch (InputMismatchException e) {
                        throw new FileIsCorruptedException(0);
                    } catch (NoSuchElementException e) {
                        throw new EndOfLineException(0);
                    }
                } else {
                    throw new FileNotOpenedException();
                }
            }
        }
    }

    /**
     * Validates the column and ray counts read from a file header.
     *
     * @param headerNcol number of columns declared by the file
     * @param headerNrays number of rays declared by the file
     * @param maxNcol largest number of columns accepted by the caller
     * @throws FileIsCorruptedException when a count is impossible
     */
    private static void validateHeader(int headerNcol, int headerNrays, int maxNcol)
            throws FileIsCorruptedException {
        if (headerNcol < 1 || headerNcol > maxNcol || headerNrays < 0) {
            throw new FileIsCorruptedException(0);
        }
    }

    /**
     * Reads a little-endian integer from the current binary stream.
     *
     * @return the integer
     * @throws IOException on I/O failure
     */
    private int readLittleEndianInt() throws IOException {
        return Integer.reverseBytes(((DataInputStream) stream).readInt());
    }

    /**
     * Reads and validates a Fortran77 record marker for one ray record.
     *
     * @return the marker, or -1 when the end of file is reached exactly at a
     * record boundary
     * @throws IOException on I/O failure
     * @throws FileIsCorruptedException when the marker is truncated or wrong
     */
    private int readRecordMarker() throws IOException, FileIsCorruptedException {
        byte[] tmp = new byte[4];
        int count = ((DataInputStream) stream).read(tmp, 0, 4);
        if (count < 0) {
            return -1;
        }
        if (count < 4) {
            throw new FileIsCorruptedException(rayCounter);
        }
        int marker = (tmp[0] & 0xFF)
                | ((tmp[1] & 0xFF) << 8)
                | ((tmp[2] & 0xFF) << 16)
                | ((tmp[3] & 0xFF) << 24);
        if (marker != ncol * 8) {
            throw new FileIsCorruptedException(rayCounter);
        }
        return marker;
    }

    /**
     * Constructor without default path
     *
     * @param write
     * @param binary
     * @param ncol
     * @param nrays
     * @throws IOException
     * @throws EndOfLineException
     * @throws FileIsCorruptedException
     * @throws FileNotOpenedException
     * @throws InterruptedException
     * @throws InvocationTargetException
     */
    public ShadowFiles(boolean write, boolean binary, int ncol, int nrays) throws IOException,
            EndOfLineException, FileIsCorruptedException, FileNotOpenedException, InterruptedException, InvocationTargetException {
        this(write, binary, ncol, nrays, null);
    }

    /**
     * Marks the generated file as complete. If this method is not called before
     * {@link #close()}, the temporary output file is removed instead of being
     * moved into place.
     */
    public synchronized void commit() {
        this.committed = true;
    }

    /**
     * Discards the generated file. The temporary output is removed by
     * {@link #close()}.
     */
    public synchronized void abort() {
        this.committed = false;
    }

    /**
     * Closes the I/O stream and either moves the temporary output into place or
     * deletes it.
     *
     * @throws IOException when closing or moving the output fails
     */
    @Override
    public void close() throws IOException {
        IOException failure = null;
        Object current = stream;
        stream = null;
        if (current != null) {
            try {
                if (write) {
                    if (binary) {
                        ((DataOutputStream) current).close();
                    } else {
                        ((BufferedWriter) current).close();
                    }
                } else {
                    if (binary) {
                        ((DataInputStream) current).close();
                    } else {
                        ((BufferedReader) current).close();
                    }
                }
            } catch (IOException ex) {
                failure = ex;
            }
        }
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
     * Creates a temporary file next to the requested destination so it can be
     * moved into place atomically after a successful conversion.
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
     * Releases resources if the constructor fails after the temporary output
     * file has been created.
     */
    private void cleanupAfterFailedConstruction() {
        Object current = stream;
        stream = null;
        if (current != null) {
            try {
                if (binary) {
                    ((DataOutputStream) current).close();
                } else {
                    ((BufferedWriter) current).close();
                }
            } catch (IOException ignored) {
                // Nothing useful can be done while cleaning up.
            }
        }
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
     * Synchronized method that writes binary data for one ray or the file heading
     *
     * @param rayData double array of 18 numbers representing 18 columns of ray
     * data
     * @throws java.io.IOException
     */
    public synchronized void write(double[] rayData) throws IOException {
        if (rayData == null || rayData.length < ncol) {
            throw new IllegalArgumentException("A ray must contain at least " + ncol + " values");
        }
        int nwrite = ncol;
        rayCounter++;
        if (binary) {
            ((DataOutputStream) stream).writeInt(Integer.reverseBytes(ncol * 8));
            for (int i = 0; i < nwrite; i++) {
                ((DataOutputStream) stream).
                        writeLong(Long.reverseBytes(Double.doubleToLongBits(rayData[i])));
            }
            ((DataOutputStream) stream).writeInt(Integer.reverseBytes(ncol * 8));
        } else {
            /*
             * Double.toString() is locale-independent and produces the shortest
             * representation that parses back to the same double exactly.
             */
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < nwrite; i++) {
                if (i > 0) {
                    line.append(' ');
                }
                line.append(Double.toString(rayData[i]));
            }
            BufferedWriter writer = (BufferedWriter) stream;
            writer.write(line.toString());
            writer.newLine();
        }
    }

    /**
     * Synchronized method that reads binary data of one ray or of the file heading
     *
     * @param rayData double array of 18 numbers representing 18 columns of ray
     * data
     * @throws java.io.EOFException when there are no more rays
     * @throws java.io.IOException
     * @throws com.lpi.shadowfileconverter.ShadowFiles.EndOfLineException thrown when
     * the number of columns is less then specified
     * @throws com.lpi.shadowfileconverter.ShadowFiles.FileIsCorruptedException thrown
     * when the record can not be interpreted
     */
    public synchronized void read(double[] rayData) throws EOFException, IOException, EndOfLineException, FileIsCorruptedException {
        if (rayData == null || rayData.length < ncol) {
            throw new IllegalArgumentException("A ray buffer must hold at least " + ncol + " values");
        }
        int nread = ncol;
        rayCounter++;
        if (binary) {
            /*
             * Read the leading Fortran77 record marker. A clean end of file is
             * reported as EOFException; a partial or wrong marker is corruption.
             */
            if (readRecordMarker() < 0) {
                throw new EOFException();
            }
            /*
             * Reading columns and throwing an exception if the end of file is reached
             */
            try {
                for (int i = 0; i < nread; i++) {
                    rayData[i] = Double.longBitsToDouble(Long.reverseBytes(((DataInputStream) stream).readLong()));
                }
            } catch (EOFException ex) {
                throw new EndOfLineException(rayCounter);
            }
            /*
             * Read and validate the trailing record marker.
             */
            if (readRecordMarker() < 0) {
                throw new FileIsCorruptedException(rayCounter);
            }
        } else {
            /*
             * Reading text file using Scanner class
             */
            String line = ((BufferedReader) stream).readLine();
            if (line == null) {
                throw new EOFException();
            }
            Scanner lineScanner = new Scanner(line).useLocale(Locale.ROOT);
            for (int i = 0; i < nread; i++) {
                try {
                    rayData[i] = lineScanner.nextDouble();
                } catch (InputMismatchException e) {
                    throw new FileIsCorruptedException(rayCounter);
                } catch (NoSuchElementException e) {
                    throw new EndOfLineException(rayCounter);
                }
            }
        }
    }

    public int getNcol() {
        return ncol;
    }

    public int getNrays() {
        return nrays;
    }

    /**
     * Opening file for writing
     *
     * @param title
     * @return
     * @throws InterruptedException
     * @throws InvocationTargetException
     */
    private boolean openWrite(String title) throws InterruptedException, InvocationTargetException {
        final int[] ans = new int[1];
        final JFileChooser fo = new JFileChooser(file);
        fo.setDialogTitle(title);
        safeInvokeAndWait(() -> ans[0] = fo.showSaveDialog(null));
        if (ans[0] == JFileChooser.APPROVE_OPTION) {
            file = fo.getSelectedFile();
            if (file.exists()) {
                safeInvokeAndWait(() -> ans[0] = JOptionPane.showConfirmDialog(null, "The file already exists. Overwrite?", "Warning",
                        JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE));
                if (ans[0] != JOptionPane.YES_OPTION) {
                    file = null;
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    /**
     * Opening file for reading
     *
     * @param title
     * @return
     * @throws InterruptedException
     * @throws InvocationTargetException
     */
    private boolean openRead(String title) throws InterruptedException, InvocationTargetException {
        final int[] ans = new int[1];
        final JFileChooser fo = new JFileChooser(file);
        fo.setDialogTitle(title);
        safeInvokeAndWait(() -> ans[0] = fo.showOpenDialog(null));
        if (ans[0] == JFileChooser.APPROVE_OPTION) {
            file = fo.getSelectedFile();
            return true;
        }
        return false;
    }

    /**
     * Returning the file
     *
     * @return
     */
    public File getFile() {
        return file;
    }

    /**
     * Class for exception when the number of columns is less than specified
     */
    public static class EndOfLineException extends Exception {

        /**
         * The current ray number
         */
        public int rayNumber;

        /**
         *
         * @param rayNumber current ray number
         */
        public EndOfLineException(int rayNumber) {
            super();
            this.rayNumber = rayNumber;
        }
    }

    /**
     * Class for exception when the text/binary file can not be read due to data
     * corruption
     */
    public static class FileIsCorruptedException extends Exception {

        /**
         * The current ray number
         */
        public int rayNumber;

        /**
         *
         * @param rayNumber current ray number
         */
        public FileIsCorruptedException(int rayNumber) {
            super();
            this.rayNumber = rayNumber;
        }
    }

    /**
     * Class for exception thrown when the user cancels file opening
     */
    public static class FileNotOpenedException extends Exception {

        /**
         * Empty constructor
         */
        public FileNotOpenedException() {
            super();
        }
    }

    /**
     * Invoke and wait but check that whether it is EDT
     *
     * @param fn a Runnable object
     * @throws java.lang.InterruptedException
     * @throws java.lang.reflect.InvocationTargetException
     */
    public static void safeInvokeAndWait(Runnable fn) throws InterruptedException, InvocationTargetException {
        if (SwingUtilities.isEventDispatchThread()) {
            fn.run();
        } else {
            SwingUtilities.invokeAndWait(fn);
        }
    }
}
