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

import java.io.File;
import java.io.IOException;

/**
 * Creates the {@link RayFile} implementation for a format.
 */
public final class RayFiles {

    private RayFiles() {
    }

    /**
     * Opens a ray set for reading.
     *
     * @param format source format
     * @param maxNcol largest accepted column count
     * @param maxRays largest accepted ray count
     * @param file source file
     * @return the reader
     * @throws IOException on I/O failure
     * @throws ShadowFiles.EndOfLineException when a text header is incomplete
     * @throws ShadowFiles.FileIsCorruptedException when the file is malformed
     * @throws ShadowFiles.FileNotOpenedException when an interactive dialog is
     * cancelled
     */
    public static RayFile openForReading(RayFormat format, int maxNcol, int maxRays, File file)
            throws IOException, ShadowFiles.EndOfLineException,
            ShadowFiles.FileIsCorruptedException, ShadowFiles.FileNotOpenedException {
        switch (format) {
            case SHADOW3_BINARY:
                return new ShadowFiles(false, true, maxNcol, maxRays, file);
            case TEXT:
                return new ShadowFiles(false, false, maxNcol, maxRays, file);
            case SHADOW4_HDF5:
                return new Shadow4File(false, ShadowFiles.MAX_NCOL, maxRays, file);
            default:
                throw new IllegalArgumentException("Unsupported source format: " + format);
        }
    }

    /**
     * Opens a ray set for writing. The output is written to a temporary file
     * and only moved into place by {@link RayFile#commit()}.
     *
     * @param format destination format
     * @param ncol number of columns
     * @param nrays number of rays
     * @param file destination file
     * @return the writer
     * @throws IOException on I/O failure
     */
    public static RayFile openForWriting(RayFormat format, int ncol, int nrays, File file)
            throws IOException, ShadowFiles.EndOfLineException,
            ShadowFiles.FileIsCorruptedException, ShadowFiles.FileNotOpenedException {
        switch (format) {
            case SHADOW3_BINARY:
                return new ShadowFiles(true, true, ncol, nrays, file);
            case TEXT:
                return new ShadowFiles(true, false, ncol, nrays, file);
            case SHADOW4_HDF5:
                return new Shadow4File(true, ncol, nrays, file);
            default:
                throw new IllegalArgumentException("Unsupported destination format: " + format);
        }
    }
}
