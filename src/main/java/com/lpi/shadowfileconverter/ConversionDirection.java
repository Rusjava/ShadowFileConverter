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
 * Supported conversion directions.
 *
 * <p>The source and destination formats determine which {@link RayFile}
 * implementation is used. Column projection is only meaningful when the
 * destination is text, because both binary formats have a fixed column
 * layout.</p>
 */
enum ConversionDirection {

    SHADOW3_TO_TEXT("Shadow3 binary -> text",
            RayFormat.SHADOW3_BINARY, RayFormat.TEXT),
    TEXT_TO_SHADOW3("Text -> Shadow3 binary",
            RayFormat.TEXT, RayFormat.SHADOW3_BINARY),
    SHADOW4_TO_TEXT("Shadow4 HDF5 -> text",
            RayFormat.SHADOW4_HDF5, RayFormat.TEXT),
    TEXT_TO_SHADOW4("Text -> Shadow4 HDF5",
            RayFormat.TEXT, RayFormat.SHADOW4_HDF5);

    private final String label;
    private final RayFormat sourceFormat;
    private final RayFormat destinationFormat;

    ConversionDirection(String label, RayFormat sourceFormat, RayFormat destinationFormat) {
        this.label = label;
        this.sourceFormat = sourceFormat;
        this.destinationFormat = destinationFormat;
    }

    RayFormat getSourceFormat() {
        return sourceFormat;
    }

    RayFormat getDestinationFormat() {
        return destinationFormat;
    }

    /**
     * Reports whether the first/last column settings apply to this direction.
     *
     * @return true when the destination is a text file
     */
    boolean supportsColumnProjection() {
        return destinationFormat == RayFormat.TEXT;
    }

    /**
     * Returns the file chooser title for the source file.
     *
     * @return the title
     */
    String sourceChooserTitle() {
        if (sourceFormat == RayFormat.TEXT) {
            return "Choose a text file with ray data";
        }
        return "Choose a " + sourceFormat.getDescription() + " file with ray data";
    }

    /**
     * Returns the file chooser title for the destination file.
     *
     * @return the title
     */
    String destinationChooserTitle() {
        if (destinationFormat == RayFormat.TEXT) {
            return "Choose a text file to save a ray set in";
        }
        return "Choose a " + destinationFormat.getDescription()
                + " file to save a ray set in";
    }

    @Override
    public String toString() {
        return label;
    }
}
