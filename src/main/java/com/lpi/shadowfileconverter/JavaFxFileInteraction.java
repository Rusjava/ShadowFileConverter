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

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/**
 * JavaFX implementation of {@link FileInteraction}.
 */
final class JavaFxFileInteraction implements FileInteraction {

    private final Window owner;

    /**
     * Creates a file interaction whose dialogs belong to the supplied window.
     *
     * @param owner owner window, or null for an unowned dialog
     */
    JavaFxFileInteraction(Window owner) {
        this.owner = owner;
    }

    @Override
    public File chooseFile(boolean save, String title, File initial) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        if (initial != null) {
            if (initial.isDirectory()) {
                chooser.setInitialDirectory(initial);
            } else {
                File parent = initial.getParentFile();
                if (parent != null && parent.isDirectory()) {
                    chooser.setInitialDirectory(parent);
                }
                chooser.setInitialFileName(initial.getName());
            }
        }
        return save ? chooser.showSaveDialog(owner) : chooser.showOpenDialog(owner);
    }

    /**
     * Asks whether an existing destination file may be replaced.
     *
     * <p>The JavaFX save dialog already presents its own overwrite confirmation,
     * so callers that use {@link #chooseFile} with {@code save = true} must not
     * call this method as well. It remains available for callers that obtained
     * the destination by other means.</p>
     *
     * @param file existing destination file
     * @return true when the user agrees to overwrite it
     */
    @Override
    public boolean confirmOverwrite(File file) {
        ButtonType yes = new ButtonType("Yes", ButtonBar.ButtonData.YES);
        ButtonType no = new ButtonType("No", ButtonBar.ButtonData.NO);
        Alert alert = new Alert(Alert.AlertType.WARNING,
                "The file already exists. Overwrite?", yes, no);
        alert.initOwner(owner);
        alert.setTitle("Warning");
        alert.setHeaderText(null);
        return alert.showAndWait().orElse(no) == yes;
    }
}
