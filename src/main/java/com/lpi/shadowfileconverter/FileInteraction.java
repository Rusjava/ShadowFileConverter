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

/**
 * Asks the user for files and overwrite confirmation without depending on a
 * particular user-interface toolkit.
 *
 * <p>The conversion core uses this interface when it has to prompt for a file.
 * Swing and JavaFX provide their own implementations, while headless code can
 * pass a file directly and use the non-interactive constructor.</p>
 */
public interface FileInteraction {

    /**
     * Shows a file chooser.
     *
     * @param save true for a save dialog, false for an open dialog
     * @param title dialog title
     * @param initial initial file or directory, or null for the toolkit default
     * @return the selected file, or null when the user cancels
     */
    File chooseFile(boolean save, String title, File initial);

    /**
     * Asks whether an existing destination file may be replaced.
     *
     * @param file existing destination file
     * @return true when the user agrees to overwrite it
     */
    boolean confirmOverwrite(File file);
}
