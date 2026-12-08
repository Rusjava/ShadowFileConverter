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

import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;

/**
 * A ray set that can be read or written one ray at a time.
 *
 * <p>Implementations keep the output in a temporary file and move it into
 * place only after {@link #commit()} has been called. Closing an uncommitted
 * writer deletes the temporary output.</p>
 */
public interface RayFile extends Closeable {

    /**
     * Returns the number of columns in this ray set.
     *
     * @return the column count
     */
    int getNcol();

    /**
     * Returns the number of rays that will be read or were requested.
     *
     * @return the ray count
     */
    int getNrays();

    /**
     * Reads one ray.
     *
     * @param ray buffer with room for at least {@link #getNcol()} values
     * @throws EOFException when there are no more rays
     * @throws IOException on I/O failure
     * @throws ShadowFiles.EndOfLineException when a text line is too short
     * @throws ShadowFiles.FileIsCorruptedException when the file is malformed
     */
    void read(double[] ray) throws EOFException, IOException,
            ShadowFiles.EndOfLineException, ShadowFiles.FileIsCorruptedException;

    /**
     * Writes one ray.
     *
     * @param ray values to write
     * @throws IOException on I/O failure
     */
    void write(double[] ray) throws IOException;

    /**
     * Marks the generated file as complete.
     */
    void commit();

    /**
     * Discards the generated file.
     */
    void abort();

    /**
     * Returns the source or destination file.
     *
     * @return the file
     */
    File getFile();
}
