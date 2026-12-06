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

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.io.IOException;
import java.io.EOFException;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.text.NumberFormat;
import java.text.ParseException;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JLabel;
import javax.swing.JFormattedTextField;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.SwingWorker;
import javax.swing.border.TitledBorder;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JScrollPane;
import javax.swing.JEditorPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.event.ItemEvent;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.CancellationException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.text.DefaultFormatterFactory;
import javax.swing.text.NumberFormatter;
import javax.swing.text.BadLocationException;
import javax.swing.text.html.HTMLDocument;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.FormSubmitEvent;

import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.io.IOAccess; // Import the updated IO access controls
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.PolyglotAccess;
import org.graalvm.polyglot.Source;

/*
 * The program converts binary Shadow ray files to text files and
 * texts ray files to binary Shadow files
 *
 * @author Ruslan Feshchenko
 * @version 3.0
 */
public class ShadowFileConverterJForme extends javax.swing.JFrame {

    private boolean direction;
    private int maxNrays, bCol = 1, eCol = ShadowFiles.MAX_NCOL;
    private File rFile = null, wFile = null;
    private SwingWorker<Integer, Void> worker;
    private boolean working = false;
    JFormattedTextField maxRayNumberBox, beginColumn, endColumn;
    String pyscript = "";

    /**
     * Creates new form ShadowFileConverterJForme
     */
    public ShadowFileConverterJForme() {
        this.maxNrays = 100000;
        this.direction = false;
        this.maxRayNumberBox = createIntegerField(100000, 1, 10000000);
        this.beginColumn = createIntegerField(1, 1, ShadowFiles.MAX_NCOL);
        this.endColumn = createIntegerField(18, 1, ShadowFiles.MAX_NCOL);

        initComponents();
        ButtonGroup LFGroup = new ButtonGroup();
        LFGroup.add(DefaultJRadioButtonMenuItem);
        LFGroup.add(SystemJRadioButtonMenuItem);
        LFGroup.add(NimbusJRadioButtonMenuItem);
        UIManager.addPropertyChangeListener(e -> SwingUtilities.updateComponentTreeUI(this));
    }

    /**
     * Creates a text field that only accepts whole numbers inside a range.
     *
     * @param value initial value
     * @param min smallest accepted value
     * @param max largest accepted value
     * @return the configured text field
     */
    private static JFormattedTextField createIntegerField(int value, int min, int max) {
        DefaultFormatterFactory factory = new DefaultFormatterFactory(
                createIntegerFormatter(min, max),
                createIntegerFormatter(min, max),
                createIntegerFormatter(min, max));
        return new JFormattedTextField(factory, Integer.valueOf(value));
    }

    /**
     * Creates a whole-number formatter bounded by the supplied range.
     *
     * @param min smallest accepted value
     * @param max largest accepted value
     * @return the configured formatter
     */
    private static NumberFormatter createIntegerFormatter(int min, int max) {
        NumberFormatter formatter = new NumberFormatter(NumberFormat.getIntegerInstance(Locale.ROOT));
        formatter.setValueClass(Integer.class);
        formatter.setMinimum(Integer.valueOf(min));
        formatter.setMaximum(Integer.valueOf(max));
        formatter.setAllowsInvalid(true);
        formatter.setCommitsOnValidEdit(false);
        return formatter;
    }

    /**
     * Pushes the text currently displayed in a formatted field into its value.
     * Invalid text is discarded and replaced by the last valid value.
     *
     * @param field field to commit
     */
    private static void commitField(JFormattedTextField field) {
        try {
            field.commitEdit();
        } catch (ParseException ex) {
            field.setValue(field.getValue());
        }
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        UpperjPanel = new javax.swing.JPanel();
        ActionSelectionjComboBox = new javax.swing.JComboBox();
        actionJButton = new javax.swing.JButton();
        ProgressbarJPanel = new javax.swing.JPanel();
        jProgressBar = new javax.swing.JProgressBar();
        jMenuBar = new javax.swing.JMenuBar();
        OptionsjMenu = new javax.swing.JMenu();
        ParametersJMenuItem = new javax.swing.JMenuItem();
        LookAndFeelJMenu = new javax.swing.JMenu();
        DefaultJRadioButtonMenuItem = new javax.swing.JRadioButtonMenuItem();
        SystemJRadioButtonMenuItem = new javax.swing.JRadioButtonMenuItem();
        NimbusJRadioButtonMenuItem = new javax.swing.JRadioButtonMenuItem();
        jSeparator1 = new javax.swing.JPopupMenu.Separator();
        ScriptJMenuItem = new javax.swing.JMenuItem();
        HelpjMenu = new javax.swing.JMenu();
        HelpJMenuItem = new javax.swing.JMenuItem();
        AboutjMenuItem = new javax.swing.JMenuItem();

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
        setTitle("Shadow file conversion");
        setResizable(false);

        UpperjPanel.setBorder(javax.swing.BorderFactory.createEtchedBorder());

        ActionSelectionjComboBox.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "Shadow binary -> text", "Text -> Shadow binary" }));
        ActionSelectionjComboBox.setToolTipText("");
        ActionSelectionjComboBox.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ActionSelectionjComboBoxActionPerformed(evt);
            }
        });

        actionJButton.setText("Start");
        actionJButton.setToolTipText("");
        actionJButton.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                actionJButtonActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout UpperjPanelLayout = new javax.swing.GroupLayout(UpperjPanel);
        UpperjPanel.setLayout(UpperjPanelLayout);
        UpperjPanelLayout.setHorizontalGroup(
            UpperjPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(UpperjPanelLayout.createSequentialGroup()
                .addContainerGap()
                .addComponent(ActionSelectionjComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, 257, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 15, Short.MAX_VALUE)
                .addComponent(actionJButton)
                .addContainerGap())
        );
        UpperjPanelLayout.setVerticalGroup(
            UpperjPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(UpperjPanelLayout.createSequentialGroup()
                .addContainerGap()
                .addGroup(UpperjPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(ActionSelectionjComboBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(actionJButton))
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );

        ProgressbarJPanel.setBorder(javax.swing.BorderFactory.createTitledBorder(null, "Conversion progress", javax.swing.border.TitledBorder.CENTER, javax.swing.border.TitledBorder.DEFAULT_POSITION));

        javax.swing.GroupLayout ProgressbarJPanelLayout = new javax.swing.GroupLayout(ProgressbarJPanel);
        ProgressbarJPanel.setLayout(ProgressbarJPanelLayout);
        ProgressbarJPanelLayout.setHorizontalGroup(
            ProgressbarJPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(ProgressbarJPanelLayout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jProgressBar, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
        );
        ProgressbarJPanelLayout.setVerticalGroup(
            ProgressbarJPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, ProgressbarJPanelLayout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jProgressBar, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap())
        );

        OptionsjMenu.setText("Options");
        OptionsjMenu.setToolTipText("");

        ParametersJMenuItem.setText("Parameters...");
        ParametersJMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ParametersJMenuItemActionPerformed(evt);
            }
        });
        OptionsjMenu.add(ParametersJMenuItem);

        LookAndFeelJMenu.setText("Look&Feel");

        DefaultJRadioButtonMenuItem.setSelected(true);
        DefaultJRadioButtonMenuItem.setText("Default");
        DefaultJRadioButtonMenuItem.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                DefaultJRadioButtonMenuItemItemStateChanged(evt);
            }
        });
        LookAndFeelJMenu.add(DefaultJRadioButtonMenuItem);

        SystemJRadioButtonMenuItem.setText("System");
        SystemJRadioButtonMenuItem.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                SystemJRadioButtonMenuItemItemStateChanged(evt);
            }
        });
        LookAndFeelJMenu.add(SystemJRadioButtonMenuItem);

        NimbusJRadioButtonMenuItem.setText("Nimbus");
        NimbusJRadioButtonMenuItem.setToolTipText("");
        NimbusJRadioButtonMenuItem.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                NimbusJRadioButtonMenuItemItemStateChanged(evt);
            }
        });
        LookAndFeelJMenu.add(NimbusJRadioButtonMenuItem);

        OptionsjMenu.add(LookAndFeelJMenu);
        OptionsjMenu.add(jSeparator1);

        ScriptJMenuItem.setText("Script...");
        ScriptJMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ScriptJMenuItemActionPerformed(evt);
            }
        });
        OptionsjMenu.add(ScriptJMenuItem);

        jMenuBar.add(OptionsjMenu);

        HelpjMenu.setText("Help");

        HelpJMenuItem.setText("Help topics...");
        HelpJMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                HelpJMenuItemActionPerformed(evt);
            }
        });
        HelpjMenu.add(HelpJMenuItem);

        AboutjMenuItem.setText("About...");
        AboutjMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                AboutjMenuItemActionPerformed(evt);
            }
        });
        HelpjMenu.add(AboutjMenuItem);

        jMenuBar.add(HelpjMenu);

        setJMenuBar(jMenuBar);

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(UpperjPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(ProgressbarJPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addComponent(UpperjPanel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(ProgressbarJPanel, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void ActionSelectionjComboBoxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ActionSelectionjComboBoxActionPerformed
        // TODO add your handling code here:
        direction = (ActionSelectionjComboBox.getSelectedIndex() == 1);
    }//GEN-LAST:event_ActionSelectionjComboBoxActionPerformed

    /**
     * Main action
     */
    private void actionJButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_actionJButtonActionPerformed
        // TODO add your handling code here:
        if (working) {
            //Cancel Swingworker
            if (worker != null) {
                worker.cancel(true);
            }
            return;
        }
        // Snapshot the UI settings so they cannot change during the conversion
        final boolean conversionDirection = direction;
        final int firstColumn = bCol;
        final int lastColumn = eCol;
        final int maxRays = maxNrays;

        working = true;
        jProgressBar.setValue(0);
        jProgressBar.setStringPainted(true);
        actionJButton.setText("Stop");
        ActionSelectionjComboBox.setEnabled(false);
        OptionsjMenu.setEnabled(false);
        ((TitledBorder) ProgressbarJPanel.getBorder()).setTitle("Conversion progress");
        ProgressbarJPanel.repaint();

        /*
         * Create a new instance of Swingworker
         */
        worker = new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() throws Exception {
                Integer processedRays = 0;
                /*
                 * Open source and sink files and doing conversion
                 */
                try (ShadowFiles shadowFileRead = new ShadowFiles(false, !conversionDirection, ShadowFiles.MAX_NCOL, maxRays, rFile)) {
                    int nrays = shadowFileRead.getNrays();
                    int ncols = shadowFileRead.getNcol();
                    int minCol = Math.max(1, Math.min(firstColumn, ncols));
                    int maxCol = Math.max(minCol, Math.min(lastColumn, ncols));
                    int outNcol = conversionDirection ? ncols : maxCol - minCol + 1;
                    rFile = shadowFileRead.getFile();

                    try (ShadowFiles shadowFileWrite = new ShadowFiles(true, conversionDirection, outNcol, nrays, wFile)) {
                        wFile = shadowFileWrite.getFile();
                        if (isSameFile(shadowFileRead.getFile(), shadowFileWrite.getFile())) {
                            showError("Error", "The source and destination files must be different.");
                            return processedRays;
                        }
                        double[] ray = new double[ncols];
                        double[] truncray = conversionDirection ? null : new double[outNcol];

                        Context context = null;
                        Source script = null;
                        try {
                            if (pyscript != null && !pyscript.isBlank()) {
                                try {
                                    // Build the Python engine only when a script is configured
                                    context = Context.newBuilder("python")
                                            .allowIO(IOAccess.ALL)
                                            .allowHostAccess(HostAccess.ALL)
                                            .allowPolyglotAccess(PolyglotAccess.ALL)
                                            .allowHostClassLookup(s -> true)
                                            .build();
                                    script = Source.newBuilder("python", pyscript, "shadow-script.py").build();
                                } catch (Exception ex) {
                                    showError("Python error", "Could not start the Python engine:\n"
                                            + (ex.getMessage() == null ? ex.toString() : ex.getMessage()));
                                    return processedRays;
                                }
                            }

                            int lastProgress = -1;
                            for (int i = 0; i < nrays; i++) {
                                // If canceled, return
                                if (isCancelled()) {
                                    return processedRays;
                                }
                                shadowFileRead.read(ray);

                                /*
                                 * Apply the Python script. The current ray is exposed
                                 * to Python as the Java double[] 'ray'; in-place
                                 * modifications are visible to the converter.
                                 */
                                if (script != null) {
                                    context.getBindings("python").putMember("ray", ray);
                                    try {
                                        context.eval(script);
                                    } catch (PolyglotException ex) {
                                        showScriptError(ex);
                                        return processedRays;
                                    }
                                }

                                if (conversionDirection) {
                                    shadowFileWrite.write(ray);
                                } else {
                                    for (int k = 0; k < outNcol; k++) {
                                        truncray[k] = ray[minCol - 1 + k];
                                    }
                                    shadowFileWrite.write(truncray);
                                }
                                int progress = (int) (100L * (i + 1) / nrays);
                                if (progress != lastProgress) {
                                    setProgressBar(progress);
                                    lastProgress = progress;
                                }
                                processedRays++;
                            }
                            // The output is complete, so move the temporary file into place
                            shadowFileWrite.commit();
                        } finally {
                            if (context != null) {
                                context.close();
                            }
                        }
                    }
                    /*
                     * Processing various exception
                     */
                } catch (EOFException e) {
                    showError("Error", "The end of file has been reached!");
                } catch (IOException e) {
                    showError("Error", "I/O error during file conversion:\n"
                            + (e.getMessage() == null ? e.toString() : e.getMessage()));
                } catch (ShadowFiles.EndOfLineException e) {
                    showError("Error", "The number of columns is less than specified on line "
                            + e.rayNumber + " !");
                } catch (ShadowFiles.FileIsCorruptedException e) {
                    showError("Error", "The file is corrupted! (line: " + e.rayNumber + ")");
                } catch (ShadowFiles.FileNotOpenedException e) {
                    // The user cancelled the file dialog.
                } catch (IllegalArgumentException e) {
                    showError("Error", e.getMessage());
                }
                return processedRays;
            }

            @Override
            protected void done() {
                Integer nProcessedrays = null;
                //Getting the number of rays processed
                try {
                    nProcessedrays = get();
                } catch (InterruptedException | CancellationException ex) {

                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    showError("Conversion error", cause == null ? ex.toString()
                            : (cause.getMessage() == null ? cause.toString() : cause.getMessage()));
                }
                working = false;
                actionJButton.setText("Start");
                ActionSelectionjComboBox.setEnabled(true);
                OptionsjMenu.setEnabled(true);
                ScriptJMenuItem.setEnabled(true);
                //Reporting the number of rays processed or if it was interrupted
                TitledBorder border = (TitledBorder) ProgressbarJPanel.getBorder();
                if (nProcessedrays != null) {
                    border.setTitle("Number of rays processed: " + nProcessedrays.toString());
                } else {
                    border.setTitle("Processing interrupted!");
                }
                ProgressbarJPanel.repaint();
            }

            protected void setProgressBar(final int status) {
                javax.swing.SwingUtilities.invokeLater(() -> jProgressBar.setValue(status));
            }
        };
        try {
            worker.execute();
        } catch (RuntimeException ex) {
            working = false;
            actionJButton.setText("Start");
            ActionSelectionjComboBox.setEnabled(true);
            OptionsjMenu.setEnabled(true);
            showError("Error", "Could not start the conversion:\n" + ex.getMessage());
        }
    }//GEN-LAST:event_actionJButtonActionPerformed

    /**
     * Shows an error dialog on the event dispatch thread.
     *
     * @param title dialog title
     * @param message dialog message
     */
    private static void showError(String title, String message) {
        try {
            ShadowFiles.safeInvokeAndWait(() -> JOptionPane.showMessageDialog(null, message, title,
                    JOptionPane.ERROR_MESSAGE));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (InvocationTargetException ex) {
            Logger.getLogger(ShadowFileConverterJForme.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    /**
     * Reports a Python script failure with its source location when available.
     *
     * @param ex the polyglot exception thrown by the script
     */
    private static void showScriptError(PolyglotException ex) {
        StringBuilder message = new StringBuilder();
        if (ex.isGuestException()) {
            message.append("Python error: ");
        } else if (ex.isHostException()) {
            message.append("Java exception raised from Python: ");
        } else {
            message.append("Python engine error: ");
        }
        message.append(ex.getMessage() == null ? ex.toString() : ex.getMessage());
        if (ex.getSourceLocation() != null) {
            message.append('\n').append(ex.getSourceLocation());
        }
        showError("Script error", message.toString());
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
    private static boolean isSameFile(File first, File second) throws IOException {
        if (first == null || second == null) {
            return false;
        }
        if (first.exists() && second.exists()) {
            return Files.isSameFile(first.toPath(), second.toPath());
        }
        return first.getCanonicalFile().equals(second.getCanonicalFile());
    }

    private void AboutjMenuItemActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_AboutjMenuItemActionPerformed
        // TODO add your handling code here:
        JOptionPane.showMessageDialog(null,
                "<html>Shadow file conversion. <br>Version: 3.0 <br>Date: December 2026. <br>Author: Ruslan Feshchenko</html>",
                "About ShadowFileConverter", 1);
    }//GEN-LAST:event_AboutjMenuItemActionPerformed

    /**
     * Changing the maximal number of rays
     */
    private void ParametersJMenuItemActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ParametersJMenuItemActionPerformed
        // TODO add your handling code here:
        //Creating JPanels for beginning and ending column numbers
        JPanel outerpanel = new JPanel();
        outerpanel.setBorder(BorderFactory.createTitledBorder(null,
                "Exported columns", TitledBorder.LEFT, TitledBorder.ABOVE_TOP));
        JPanel panel = new JPanel(new GridLayout(2, 2, 5, 5));
        panel.add(new JLabel("First column:"));
        panel.add(beginColumn);
        panel.add(new JLabel("Last column:"));
        panel.add(endColumn);
        outerpanel.add(panel);
        beginColumn.setEnabled(!direction);
        endColumn.setEnabled(!direction);

        //Showing JOptionPane
        Object[] message = {
            "Maximal number of rays:", maxRayNumberBox,
            outerpanel
        };
        int option = JOptionPane.showConfirmDialog(null, message, "ShadowFileConverter parameters",
                JOptionPane.OK_CANCEL_OPTION);
        //Reading values and checking if eCol >= bCol
        if (option == JOptionPane.OK_OPTION) {
            commitField(maxRayNumberBox);
            commitField(beginColumn);
            commitField(endColumn);
            maxNrays = (Integer) maxRayNumberBox.getValue();
            bCol = (Integer) beginColumn.getValue();
            eCol = (Integer) endColumn.getValue();
            eCol = (eCol < bCol) ? bCol : eCol;
            endColumn.setValue(eCol);
        }
    }//GEN-LAST:event_ParametersJMenuItemActionPerformed

    private void ScriptJMenuItemActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ScriptJMenuItemActionPerformed
        // Setting up the scripting area and line wraps. The current ray is
        // available to the script as the Java double[] named 'ray'.
        String initialScript = (pyscript == null || pyscript.isBlank())
                ? "# 'ray' is a Java double[] containing all columns of the current ray.\n"
                + "# Modify it in place, for example:\n"
                + "# ray[0] = ray[0] * 2.0\n"
                : pyscript;
        JTextArea scriptArea = new JTextArea(initialScript, 20, 60);
        scriptArea.setLineWrap(false);
        scriptArea.setWrapStyleWord(true);

        //Creating a scroll pane for the scriptarea and a label
        JScrollPane scrollPane = new JScrollPane();
        scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scrollPane.getViewport().add(scriptArea, BorderLayout.CENTER);
        Object[] message = {new JLabel("Type a Python3 script:", SwingConstants.CENTER), scrollPane};

        //Showing help and reading the result
        int option = JOptionPane.showConfirmDialog(null, message, "Script", JOptionPane.OK_CANCEL_OPTION);
        if (option == JOptionPane.OK_OPTION) {
            //Saving the script
            pyscript = scriptArea.getText();
        }
    }//GEN-LAST:event_ScriptJMenuItemActionPerformed
    /*
     * Displaying help from a html resource file
     */
    private void HelpJMenuItemActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_HelpJMenuItemActionPerformed
        // Creating JEditorPane to display the help file
        JEditorPane textArea = new JEditorPane();
        textArea.setPreferredSize(new Dimension(600, 400));
        textArea.setEditable(false);
        int PART_NUMBER = 5;
        int[] currentPart = {0};
        String[] strParts = new String[PART_NUMBER];
        String lastTag = "</div>";
        String firstTagBegin = "<div id=\"i";
        String firstTagEnd = "\">";
        StringBuilder builder = new StringBuilder();

        //Registering PropertyChangeListerner to perform some actions when a document has loaded
        textArea.addPropertyChangeListener(pevt -> {
            if (pevt.getPropertyName().equals("page")) {
                //Getting the HTML document 
                HTMLDocument doc = (HTMLDocument) textArea.getDocument();
                try {
                    //Hiding all changeble parts except the first part
                    doc.setInnerHTML(doc.getElement("i0").getParentElement(), strParts[currentPart[0]]);
                } catch (BadLocationException | IOException ex) {
                    Logger.getLogger(ShadowFileConverterJForme.class.getName()).log(Level.SEVERE, null, ex);
                }
                //Disabling automatic handling of form submission events
                ((HTMLEditorKit) textArea.getEditorKit()).setAutoFormSubmission(false);
            }
        });

        //Registering a new hypertext link listerner for form submit events
        textArea.addHyperlinkListener(hevt -> {
            if (hevt instanceof FormSubmitEvent) {
                //Determining which button was pressed and incrementing or decrementing the index
                int prevInd = currentPart[0];
                currentPart[0] = ((FormSubmitEvent) hevt).getData().equals("back=Back")
                        ? (--currentPart[0] + PART_NUMBER) % PART_NUMBER : ++currentPart[0] % PART_NUMBER;
                HTMLDocument doc = (HTMLDocument) textArea.getDocument();
                //Changing content based on the updated index
                try {
                    doc.setInnerHTML(doc.getElement("i" + prevInd).getParentElement(), strParts[currentPart[0]]);
                } catch (BadLocationException | IOException ex) {
                    Logger.getLogger(ShadowFileConverterJForme.class.getName()).log(Level.SEVERE, null, ex);
                }
            }
        });

        //Reading the help file into a stringbuilder
        try (BufferedReader stream = new BufferedReader(new InputStreamReader(ShadowFileConverterJForme.class.
                getResourceAsStream("/shadowfileconverterhelp/shadowfileconverterhelp.html")))) {
            for (String line = stream.readLine(); line != null; line = stream.readLine()) {
                builder.append(line).append("\n");
            }
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(null, "Error in the help file!", "Error",
                    JOptionPane.ERROR_MESSAGE);
        }

        //Reading the HTML help file
        try {
            textArea.setPage(ShadowFileConverterJForme.class.
                    getResource("/shadowfileconverterhelp/shadowfileconverterhelp.html"));
        } catch (IOException e) {
            JOptionPane.showMessageDialog(null, "Error in the help file!", "Error",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        //Separating strings with changeble parts of the HTML
        for (int i = 0; i < PART_NUMBER - 1; i++) {
            int ind = builder.indexOf(firstTagBegin + i + firstTagEnd);
            strParts[i] = builder.substring(ind, builder.indexOf(lastTag, ind) + 6);
        }
        strParts[PART_NUMBER - 1] = builder.substring(builder.indexOf(firstTagBegin + (PART_NUMBER - 1) + firstTagEnd),
                builder.indexOf(lastTag, builder.indexOf(firstTagBegin + (PART_NUMBER - 1) + firstTagEnd)) + 6);

        //Creating a scroll pane and label
        JScrollPane scrollPane = new JScrollPane();
        scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPane.getViewport().add(textArea, BorderLayout.CENTER);
        Object[] message = {new JLabel("Program description", SwingConstants.CENTER), scrollPane};
        //Showing help
        JOptionPane.showMessageDialog(null, message, "Help", JOptionPane.INFORMATION_MESSAGE);
    }//GEN-LAST:event_HelpJMenuItemActionPerformed

    private void DefaultJRadioButtonMenuItemItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_DefaultJRadioButtonMenuItemItemStateChanged
        // TODO add your handling code here:
        if (evt.getStateChange() == ItemEvent.SELECTED) {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (ClassNotFoundException | InstantiationException | IllegalAccessException | UnsupportedLookAndFeelException ex) {
                Logger.getLogger(ShadowFileConverterJForme.class.getName()).log(Level.SEVERE, null, ex);
            }
        }
    }//GEN-LAST:event_DefaultJRadioButtonMenuItemItemStateChanged

    private void SystemJRadioButtonMenuItemItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_SystemJRadioButtonMenuItemItemStateChanged
        // TODO add your handling code here:
        if (evt.getStateChange() == ItemEvent.SELECTED) {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ClassNotFoundException | InstantiationException | IllegalAccessException | UnsupportedLookAndFeelException ex) {
                Logger.getLogger(ShadowFileConverterJForme.class.getName()).log(Level.SEVERE, null, ex);
            }
        }
    }//GEN-LAST:event_SystemJRadioButtonMenuItemItemStateChanged

    private void NimbusJRadioButtonMenuItemItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_NimbusJRadioButtonMenuItemItemStateChanged
        // TODO add your handling code here:
        if (evt.getStateChange() == ItemEvent.SELECTED) {
            try {
                UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
            } catch (ClassNotFoundException | InstantiationException | IllegalAccessException | UnsupportedLookAndFeelException ex) {
                Logger.getLogger(ShadowFileConverterJForme.class.getName()).log(Level.SEVERE, null, ex);
            }
        }
    }//GEN-LAST:event_NimbusJRadioButtonMenuItemItemStateChanged

    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {
        /* Set the Nimbus look and feel */
        //<editor-fold defaultstate="collapsed" desc=" Look and feel setting code (optional) ">
        /* If Nimbus (introduced in Java SE 6) is not available, stay with the default look and feel.
         * For details see http://download.oracle.com/javase/tutorial/uiswing/lookandfeel/plaf.html 
         */
 /*try {
         for (javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
         if ("Nimbus".equals(info.getName())) {
         javax.swing.UIManager.setLookAndFeel(info.getClassName());
         break;
         }
         }
         } catch (ClassNotFoundException ex) {
         java.util.logging.Logger.getLogger(ShadowFileConverterJForme.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
         } catch (InstantiationException ex) {
         java.util.logging.Logger.getLogger(ShadowFileConverterJForme.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
         } catch (IllegalAccessException ex) {
         java.util.logging.Logger.getLogger(ShadowFileConverterJForme.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
         } catch (javax.swing.UnsupportedLookAndFeelException ex) {
         java.util.logging.Logger.getLogger(ShadowFileConverterJForme.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
         }*/
        //</editor-fold>
        try {
            javax.swing.UIManager.setLookAndFeel(javax.swing.UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (ClassNotFoundException | InstantiationException | IllegalAccessException | UnsupportedLookAndFeelException e) {

        }
        Locale.setDefault(new Locale("en", "US"));
        /* Create and display the form */
        java.awt.EventQueue.invokeLater(() -> new ShadowFileConverterJForme().setVisible(true));
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JMenuItem AboutjMenuItem;
    private javax.swing.JComboBox ActionSelectionjComboBox;
    private javax.swing.JRadioButtonMenuItem DefaultJRadioButtonMenuItem;
    private javax.swing.JMenuItem HelpJMenuItem;
    private javax.swing.JMenu HelpjMenu;
    private javax.swing.JMenu LookAndFeelJMenu;
    private javax.swing.JRadioButtonMenuItem NimbusJRadioButtonMenuItem;
    private javax.swing.JMenu OptionsjMenu;
    private javax.swing.JMenuItem ParametersJMenuItem;
    private javax.swing.JPanel ProgressbarJPanel;
    private javax.swing.JMenuItem ScriptJMenuItem;
    private javax.swing.JRadioButtonMenuItem SystemJRadioButtonMenuItem;
    private javax.swing.JPanel UpperjPanel;
    private javax.swing.JButton actionJButton;
    private javax.swing.JMenuBar jMenuBar;
    private javax.swing.JProgressBar jProgressBar;
    private javax.swing.JPopupMenu.Separator jSeparator1;
    // End of variables declaration//GEN-END:variables

}
