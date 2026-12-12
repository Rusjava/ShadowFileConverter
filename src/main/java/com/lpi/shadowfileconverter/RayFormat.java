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

/**
 * Ray-set file formats understood by the converter.
 */
public enum RayFormat {

    /**
     * SHADOW3 binary file with Fortran 77 record markers.
     */
    SHADOW3_BINARY("Shadow3 binary"),

    /**
     * SHADOW4 HDF5 file written by {@code shadow4.beam.s4_beam.S4Beam.write_h5}.
     */
    SHADOW4_HDF5("Shadow4 HDF5"),

    /**
     * Plain text file with a column/ray header.
     */
    TEXT("text");

    private final String description;

    RayFormat(String description) {
        this.description = description;
    }

    /**
     * Returns a short description suitable for dialog titles.
     *
     * @return the description
     */
    String getDescription() {
        return description;
    }
}
