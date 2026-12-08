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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;

import javax.swing.SwingUtilities;

import org.graalvm.polyglot.PolyglotException;

/**
 * JavaFX user interface for the Shadow File Converter.
 *
 * <p>The window offers the conversion direction, a Start/Stop button, a
 * progress bar, and the Options and Help menus. Conversions run in a
 * {@link ConversionTask}; the bundled help is still displayed by the Swing
 * {@link HelpViewer}, which keeps the existing HTML viewer and its search
 * feature.</p>
 */
public final class ShadowFileConverterApp extends Application {

    static final String VERSION = "4.1";

    static final String PARAM_FILE_NAME = "param.ini";
    static final String PARAM_WORKING_DIRECTORY = "working_directory";

    private static final String TITLE = "Shadow file conversion";
    private static final String DEFAULT_SCRIPT =
            "# 'ray' is a Java double[] containing all columns of the current ray.\n"
            + "# Modify it in place, for example:\n"
            + "# ray[0] = ray[0] * 2.0\n";

    private Stage stage;
    private Parent root;
    private JavaFxFileInteraction files;
    private ComboBox<ConversionDirection> directionBox;
    private Button startButton;
    private ProgressBar progressBar;
    private Label statusLabel;
    private MenuItem parametersItem;
    private MenuItem scriptItem;
    private MenuItem workingDirectoryItem;

    private int maxNrays = 100000;
    private int firstColumn = 1;
    private int lastColumn = ShadowFiles.MAX_NCOL;
    private String script = "";
    private File lastSource;
    private File lastDestination;
    private static File workingDirectory;
    private Task<Integer> worker;
    private boolean working;

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        this.files = new JavaFxFileInteraction(primaryStage);
        ShadowFileConverterApp.workingDirectory = readWorkingDirectory();

        primaryStage.setTitle(TITLE);
        this.root = buildRoot();
        primaryStage.setScene(new Scene(root, 540, 210));
        primaryStage.setResizable(false);
        primaryStage.setOnCloseRequest(event -> {
            Task<Integer> current = worker;
            if (current != null) {
                current.cancel(true);
            }
        });
        primaryStage.show();
    }

    /**
     * Builds the main window content.
     *
     * @return the root node
     */
    private Parent buildRoot() {
        directionBox = new ComboBox<>(FXCollections.observableArrayList(
                ConversionDirection.values()));
        directionBox.getSelectionModel().selectFirst();
        directionBox.setPrefWidth(270);
        directionBox.setTooltip(new Tooltip("Choose the conversion direction"));

        startButton = new Button("Start");
        startButton.setDefaultButton(true);
        startButton.setOnAction(event -> handleStart());

        HBox controls = new HBox(10, directionBox, startButton);
        controls.setAlignment(Pos.CENTER_LEFT);

        progressBar = new ProgressBar(0);
        progressBar.setMaxWidth(Double.MAX_VALUE);
        progressBar.setPrefHeight(20);

        statusLabel = new Label("Ready");
        statusLabel.setWrapText(true);

        Label progressTitle = new Label("Conversion progress");
        progressTitle.setStyle("-fx-font-weight: bold;");

        VBox progressPanel = new VBox(6, progressTitle, progressBar, statusLabel);
        progressPanel.setPadding(new Insets(10));
        progressPanel.setStyle("-fx-border-color: #c7d0d9; -fx-border-radius: 4; "
                + "-fx-background-color: #f7f9fb; -fx-background-radius: 4;");

        VBox content = new VBox(12, controls, progressPanel);
        content.setPadding(new Insets(12));

        return new VBox(buildMenuBar(), content);
    }

    /**
     * Builds the menu bar.
     *
     * @return the configured menu bar
     */
    private MenuBar buildMenuBar() {
        workingDirectoryItem = new MenuItem("Working directory...");
        workingDirectoryItem.setOnAction(event -> showWorkingDirectory());

        parametersItem = new MenuItem("Parameters...");
        parametersItem.setOnAction(event -> showParameters());

        scriptItem = new MenuItem("Script...");
        scriptItem.setOnAction(event -> showScript());

        Menu options = new Menu("Options", null, workingDirectoryItem, parametersItem,
                new SeparatorMenuItem(), scriptItem);

        MenuItem help = new MenuItem("Help topics...");
        help.setOnAction(event -> showHelp());
        MenuItem about = new MenuItem("About...");
        about.setOnAction(event -> showAbout());
        Menu helpMenu = new Menu("Help", null, help, about);

        return new MenuBar(options, helpMenu);
    }

    /**
     * Starts a conversion or cancels the running one.
     */
    private void handleStart() {
        if (working) {
            Task<Integer> current = worker;
            if (current != null) {
                statusLabel.setText("Stopping...");
                current.cancel(true);
            }
            return;
        }

        ConversionDirection direction = directionBox.getValue();
        if (direction == null) {
            return;
        }

        File source = files.chooseFile(false, direction.sourceChooserTitle(),
                lastSource != null ? lastSource : workingDirectory);
        if (source == null) {
            return;
        }

        // The native save dialog already asks before replacing an existing
        // file, so no additional confirmation is shown here.
        File destination = files.chooseFile(true, direction.destinationChooserTitle(),
                lastDestination != null ? lastDestination : workingDirectory);
        if (destination == null) {
            return;
        }
        lastSource = source;
        lastDestination = destination;

        ConversionTask task = new ConversionTask(direction, firstColumn, lastColumn,
                maxNrays, source, destination, script);
        task.progressProperty().addListener((observable, oldValue, newValue) -> {
            double progress = newValue.doubleValue();
            if (progress >= 0) {
                progressBar.setProgress(progress);
            }
        });
        task.setOnSucceeded(event -> {
            progressBar.setProgress(1);
            statusLabel.setText("Number of rays processed: " + task.getValue());
            finishConversion();
        });
        task.setOnCancelled(event -> {
            statusLabel.setText("Processing interrupted!");
            finishConversion();
        });
        task.setOnFailed(event -> {
            statusLabel.setText("Conversion failed");
            showError("Conversion error", describeFailure(task.getException()));
            finishConversion();
        });

        worker = task;
        setWorking(true);
        statusLabel.setText("Converting...");
        progressBar.setProgress(0);

        Thread thread = new Thread(task, "shadow-file-conversion");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Updates the controls for the running or idle state.
     *
     * @param working whether a conversion is running
     */
    private void setWorking(boolean working) {
        this.working = working;
        startButton.setText(working ? "Stop" : "Start");
        directionBox.setDisable(working);
        parametersItem.setDisable(working);
        scriptItem.setDisable(working);
        workingDirectoryItem.setDisable(working);
    }

    /**
     * Returns the controls to their idle state.
     */
    private void finishConversion() {
        worker = null;
        setWorking(false);
    }

    /**
     * Shows the parameter dialog for the maximum ray count and exported
     * columns.
     */
    private void showParameters() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("ShadowFileConverter parameters");
        dialog.setResultConverter(button -> button);

        Spinner<Integer> maxRaysSpinner = integerSpinner(1, 10_000_000, maxNrays);
        Spinner<Integer> firstColumnSpinner = integerSpinner(1, ShadowFiles.MAX_NCOL, firstColumn);
        Spinner<Integer> lastColumnSpinner = integerSpinner(1, ShadowFiles.MAX_NCOL, lastColumn);

        ConversionDirection selected = directionBox.getValue();
        boolean projection = selected != null && selected.supportsColumnProjection();
        firstColumnSpinner.setDisable(!projection);
        lastColumnSpinner.setDisable(!projection);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));
        grid.add(new Label("Maximal number of rays:"), 0, 0);
        grid.add(maxRaysSpinner, 1, 0);

        Label columnsTitle = new Label("Exported columns");
        columnsTitle.setStyle("-fx-font-weight: bold;");
        grid.add(columnsTitle, 0, 1, 2, 1);
        grid.add(new Label("First column:"), 0, 2);
        grid.add(firstColumnSpinner, 1, 2);
        grid.add(new Label("Last column:"), 0, 3);
        grid.add(lastColumnSpinner, 1, 3);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        Optional<ButtonType> result = dialog.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            maxNrays = readSpinner(maxRaysSpinner, maxNrays);
            firstColumn = readSpinner(firstColumnSpinner, firstColumn);
            lastColumn = readSpinner(lastColumnSpinner, lastColumn);
            if (lastColumn < firstColumn) {
                lastColumn = firstColumn;
            }
        }
    }

    /**
     * Shows the Python script editor.
     */
    private void showScript() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("Script");
        dialog.setResultConverter(button -> button);

        TextArea editor = new TextArea(script.isBlank() ? DEFAULT_SCRIPT : script);
        editor.setFont(Font.font("Monospaced", 13));
        editor.setWrapText(false);
        editor.setPrefColumnCount(80);
        editor.setPrefRowCount(20);

        Label hint = new Label("Type a Python 3 script:");
        VBox content = new VBox(8, hint, editor);
        content.setPadding(new Insets(12));
        VBox.setVgrow(editor, Priority.ALWAYS);

        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefSize(780, 520);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        Optional<ButtonType> result = dialog.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            script = editor.getText();
        }
    }

    /**
     * Shows a dialog to select the working directory. The selected directory
     * is saved to {@value #PARAM_FILE_NAME} in the application directory.
     */
    private void showWorkingDirectory() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Select working directory");
        chooser.setInitialDirectory(workingDirectory);
        File dir = chooser.showDialog(stage);
        if (dir != null) {
            workingDirectory = dir;
            writeWorkingDirectory(workingDirectory);
            statusLabel.setText("Working directory set to: " + dir.getAbsolutePath());
        }
    }

    /**
     * Shows the about dialog.
     */
    private void showAbout() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.initOwner(stage);
        alert.setTitle("About ShadowFileConverter");
        alert.setHeaderText("Shadow File Converter");
        alert.setContentText("Version: " + VERSION + "\n"
                + "Date: December 2026\n"
                + "Author: Ruslan Feshchenko\n\n"
                + "Converts SHADOW ray sets between binary, HDF5, and text files.\n"
                + "Licensed under the GNU General Public License, version 3 or later.");
        alert.getDialogPane().setPrefWidth(440);
        alert.showAndWait();
    }

    /**
     * Opens the bundled help in its Swing viewer. The main window is disabled
     * until the help window closes so that the help behaves like a modal dialog
     * even though it is a separate Swing window.
     */
    private void showHelp() {
        root.setDisable(true);
        SwingUtilities.invokeLater(() -> {
            try {
                HelpViewer.showHelp(null);
            } finally {
                try {
                    Platform.runLater(() -> root.setDisable(false));
                } catch (IllegalStateException ex) {
                    // The JavaFX toolkit has already stopped.
                }
            }
        });
    }

    /**
     * Shows an error dialog.
     *
     * @param title dialog title
     * @param message dialog message
     */
    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.initOwner(stage);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.getDialogPane().setPrefWidth(520);
        alert.showAndWait();
    }

    /**
     * Creates an editable integer spinner.
     *
     * @param min smallest accepted value
     * @param max largest accepted value
     * @param value initial value
     * @return the configured spinner
     */
    private static Spinner<Integer> integerSpinner(int min, int max, int value) {
        Spinner<Integer> spinner = new Spinner<>(min, max, value);
        spinner.setEditable(true);
        spinner.setPrefWidth(140);
        return spinner;
    }

    /**
     * Reads and clamps the value typed into an integer spinner.
     *
     * @param spinner spinner to read
     * @param fallback value used when the text is not a number
     * @return the committed value
     */
    private static int readSpinner(Spinner<Integer> spinner, int fallback) {
        String text = spinner.getEditor().getText().trim();
        try {
            int value = Integer.parseInt(text);
            IntegerSpinnerValueFactory factory =
                    (IntegerSpinnerValueFactory) spinner.getValueFactory();
            int clamped = Math.max(factory.getMin(), Math.min(factory.getMax(), value));
            spinner.getValueFactory().setValue(clamped);
            return clamped;
        } catch (NumberFormatException ex) {
            spinner.getValueFactory().setValue(fallback);
            return fallback;
        }
    }

    /**
     * Converts a failed conversion into a user-readable message.
     *
     * @param throwable failure reported by the task
     * @return message for the error dialog
     */
    private static String describeFailure(Throwable throwable) {
        if (throwable == null) {
            return "Unknown error.";
        }
        if (throwable instanceof PolyglotException ex) {
            return scriptMessage(ex);
        }
        if (throwable instanceof EOFException) {
            return "The end of file has been reached!";
        }
        if (throwable instanceof IOException ex) {
            return "I/O error during file conversion:\n" + messageOf(ex);
        }
        if (throwable instanceof ShadowFiles.EndOfLineException ex) {
            return "The number of columns is less than specified on line " + ex.rayNumber + " !";
        }
        if (throwable instanceof ShadowFiles.FileIsCorruptedException ex) {
            String message = "The file is corrupted! (line: " + ex.rayNumber + ")";
            String reason = ex.getMessage();
            return reason == null || reason.isBlank() ? message : message + "\n" + reason;
        }
        if (throwable instanceof ShadowFiles.FileNotOpenedException) {
            return "The conversion was cancelled.";
        }
        return messageOf(throwable);
    }

    /**
     * Formats a Python failure with its source location when available.
     *
     * @param ex polyglot exception thrown by the script
     * @return message for the error dialog
     */
    private static String scriptMessage(PolyglotException ex) {
        StringBuilder message = new StringBuilder();
        if (ex.isGuestException()) {
            message.append("Python error: ");
        } else if (ex.isHostException()) {
            message.append("Java exception raised from Python: ");
        } else {
            message.append("Python engine error: ");
        }
        message.append(messageOf(ex));
        if (ex.getSourceLocation() != null) {
            message.append('\n').append(ex.getSourceLocation());
        }
        return message.toString();
    }

    /**
     * Returns a non-empty message for a throwable.
     *
     * @param throwable throwable to describe
     * @return its message or string representation
     */
    private static String messageOf(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.toString() : message;
    }

    /**
     * Reads the working directory from {@value #PARAM_FILE_NAME} in the application
     * directory. Returns {@code null} when the file or key is missing -- or when
     * this is the first run and no {@value #PARAM_FILE_NAME} has been saved yet.
     *
     * @return the saved working directory, or null
     */
    private static File readWorkingDirectory() {
        if (workingDirectory == null) {
            return null;
        }
        Path paramFile = Paths.get(workingDirectory.getParent(), PARAM_FILE_NAME);
        if (!Files.exists(paramFile)) {
            return null;
        }
        try {
            List<String> lines = Files.readAllLines(paramFile, StandardCharsets.UTF_8);
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int eq = trimmed.indexOf('=');
                if (eq < 0) {
                    continue;
                }
                String name = trimmed.substring(0, eq).trim();
                if (PARAM_WORKING_DIRECTORY.equals(name)) {
                    String value = trimmed.substring(eq + 1).trim();
                    return new File(value);
                }
            }
        } catch (IOException ex) {
            // ignore; fall through to null
        }
        return null;
    }

    /**
     * Writes the working directory to {@value #PARAM_FILE_NAME} in the application
     * directory.
     *
     * @param dir the directory to save
     */
    private static void writeWorkingDirectory(File dir) {
        Path paramFile = Paths.get(dir.getParent(), PARAM_FILE_NAME);
        String line = PARAM_WORKING_DIRECTORY + "=" + dir.getAbsolutePath();
        try {
            Files.write(paramFile, List.of(line), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException ex) {
            // ignore; the setting is non-critical
        }
    }

    /** Starts the JavaFX application. */
    public static void main(String[] args) {
        launch(args);
    }
}