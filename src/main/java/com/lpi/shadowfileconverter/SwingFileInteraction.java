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
import java.lang.reflect.InvocationTargetException;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Swing implementation of {@link FileInteraction}.
 */
public final class SwingFileInteraction implements FileInteraction {

    /**
     * Creates a Swing file interaction.
     */
    public SwingFileInteraction() {
    }

    @Override
    public File chooseFile(boolean save, String title, File initial) {
        File[] result = new File[1];
        invokeAndWait(() -> {
            JFileChooser chooser = new JFileChooser(initial);
            chooser.setDialogTitle(title);
            int answer = save ? chooser.showSaveDialog(null) : chooser.showOpenDialog(null);
            if (answer == JFileChooser.APPROVE_OPTION) {
                result[0] = chooser.getSelectedFile();
            }
        });
        return result[0];
    }

    @Override
    public boolean confirmOverwrite(File file) {
        boolean[] answer = new boolean[1];
        invokeAndWait(() -> answer[0] = JOptionPane.showConfirmDialog(null,
                "The file already exists. Overwrite?", "Warning",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION);
        return answer[0];
    }

    /**
     * Runs a task on the event dispatch thread and waits for it to finish.
     *
     * @param runnable task to run
     */
    static void invokeAndWait(Runnable runnable) {
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run();
            return;
        }
        try {
            SwingUtilities.invokeAndWait(runnable);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while showing a dialog", ex);
        } catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException("Could not show a dialog", cause);
        }
    }
}
