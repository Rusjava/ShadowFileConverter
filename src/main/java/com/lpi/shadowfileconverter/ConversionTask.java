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
import java.nio.file.Files;
import java.util.function.BooleanSupplier;

import javafx.concurrent.Task;

import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.PolyglotAccess;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.io.IOAccess;

/**
 * Converts a ray set on a JavaFX background thread.
 *
 * <p>The task opens the source and destination files, applies the optional
 * Python script once per ray, projects the requested columns, and reports its
 * progress through {@link #updateProgress(double)}. Cancelling the task stops
 * the loop and leaves the destination untouched because
 * {@link RayFile#close()} removes an uncommitted temporary output.</p>
 */
final class ConversionTask extends Task<Integer> {

    private final ConversionDirection direction;
    private final int firstColumn;
    private final int lastColumn;
    private final int maxRays;
    private final File source;
    private final File destination;
    private final String scriptText;

    /**
     * Creates a conversion task.
     *
     * @param direction conversion direction
     * @param firstColumn first column to export
     * @param lastColumn last column to export
     * @param maxRays maximum number of rays to process
     * @param source source file
     * @param destination destination file
     * @param scriptText Python script, or blank for no scripting
     */
    ConversionTask(ConversionDirection direction, int firstColumn, int lastColumn,
            int maxRays, File source, File destination, String scriptText) {
        this.direction = direction;
        this.firstColumn = firstColumn;
        this.lastColumn = lastColumn;
        this.maxRays = maxRays;
        this.source = source;
        this.destination = destination;
        this.scriptText = scriptText;
    }

    @Override
    protected Integer call() throws Exception {
        int processedRays = convert(direction, firstColumn, lastColumn, maxRays,
                source, destination, scriptText, this::updateProgress, this::isCancelled);
        updateProgress(1, 1);
        return processedRays;
    }

    /**
     * Runs one conversion without the JavaFX task machinery.
     *
     * @param direction conversion direction
     * @param firstColumn first column to export
     * @param lastColumn last column to export
     * @param maxRays maximum number of rays to process
     * @param source source file
     * @param destination destination file
     * @param scriptText Python script, or blank for no scripting
     * @param progress progress callback
     * @param cancelled cancellation check
     * @return the number of processed rays
     * @throws Exception when the conversion fails
     */
    static int convert(ConversionDirection direction, int firstColumn, int lastColumn,
            int maxRays, File source, File destination, String scriptText,
            ProgressReporter progress, BooleanSupplier cancelled) throws Exception {
        int processedRays = 0;

        try (RayFile reader = RayFiles.openForReading(direction.getSourceFormat(),
                ShadowFiles.MAX_NCOL, maxRays, source)) {
            int nrays = reader.getNrays();
            int ncols = reader.getNcol();
            validateSourceColumns(direction, ncols);

            boolean project = direction.supportsColumnProjection();
            int minCol = Math.max(1, Math.min(firstColumn, ncols));
            int maxCol = Math.max(minCol, Math.min(lastColumn, ncols));
            int outNcol = project ? maxCol - minCol + 1
                    : (direction.getDestinationFormat() == RayFormat.SHADOW4_HDF5
                            ? Shadow4File.NCOL : ncols);

            if (isSameFile(source, destination)) {
                throw new IllegalArgumentException(
                        "The source and destination files must be different.");
            }

            try (RayFile writer = RayFiles.openForWriting(
                    direction.getDestinationFormat(), outNcol, nrays, destination)) {
                double[] ray = new double[ncols];
                double[] truncated = project ? new double[outNcol] : null;
                Context context = createContext(scriptText);
                try {
                    Source script = context == null ? null
                            : Source.newBuilder("python", scriptText, "shadow-script.py").build();
                    int lastProgress = -1;

                    for (int i = 0; i < nrays; i++) {
                        if (cancelled.getAsBoolean()) {
                            return processedRays;
                        }
                        reader.read(ray);

                        if (script != null) {
                            context.getBindings("python").putMember("ray", ray);
                            context.eval(script);
                        }

                        if (project) {
                            System.arraycopy(ray, minCol - 1, truncated, 0, outNcol);
                            writer.write(truncated);
                        } else {
                            writer.write(ray);
                        }

                        processedRays++;
                        int percent = (int) (100L * processedRays / nrays);
                        if (percent != lastProgress) {
                            progress.report(processedRays, nrays);
                            lastProgress = percent;
                        }
                    }

                    // The output is complete, so move the temporary file into place.
                    writer.commit();
                } finally {
                    if (context != null) {
                        context.close();
                    }
                }
            }
        }

        return processedRays;
    }

    /**
     * Rejects source files whose column count cannot be stored in the
     * destination format.
     *
     * <p>Text files can hold any number of columns, but a SHADOW4 HDF5 ray set
     * always has exactly 18 columns. Text-to-HDF5 conversion therefore needs a
     * source with exactly 18 columns.</p>
     *
     * @param direction conversion direction
     * @param ncols number of columns in the source
     */
    static void validateSourceColumns(ConversionDirection direction, int ncols) {
        if (direction.getDestinationFormat() == RayFormat.SHADOW4_HDF5
                && ncols != Shadow4File.NCOL) {
            throw new IllegalArgumentException("A SHADOW4 ray set requires exactly "
                    + Shadow4File.NCOL + " columns, but the source file has " + ncols + ".");
        }
    }

    /**
     * Builds the Python context when a script is configured.
     *
     * @param scriptText Python script, or blank for no scripting
     * @return a new context, or null when scripting is disabled
     */
    private static Context createContext(String scriptText) {
        if (scriptText == null || scriptText.isBlank()) {
            return null;
        }
        return Context.newBuilder("python")
                .allowIO(IOAccess.ALL)
                .allowHostAccess(HostAccess.ALL)
                .allowPolyglotAccess(PolyglotAccess.ALL)
                .allowHostClassLookup(className -> true)
                .build();
    }

    /**
     * Checks whether two paths refer to the same file, with a fallback for a
     * destination that does not exist yet.
     *
     * @param first first path
     * @param second second path
     * @return true when both paths designate the same file
     * @throws IOException when the paths cannot be resolved
     */
    static boolean isSameFile(File first, File second) throws IOException {
        if (first == null || second == null) {
            return false;
        }
        if (first.exists() && second.exists()) {
            return Files.isSameFile(first.toPath(), second.toPath());
        }
        return first.getCanonicalFile().equals(second.getCanonicalFile());
    }

    /**
     * Receives conversion progress without depending on the JavaFX toolkit.
     */
    @FunctionalInterface
    interface ProgressReporter {

        /**
         * Reports progress.
         *
         * @param done processed rays
         * @param total total rays
         */
        void report(int done, int total);
    }
}
