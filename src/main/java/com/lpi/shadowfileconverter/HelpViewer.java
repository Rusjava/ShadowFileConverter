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
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;

/**
 * A small, self-contained viewer for the bundled HTML help pages.
 *
 * <p>The help document is a single HTML file whose pages are marked with
 * {@code <div id="i0">}, {@code <div id="i1">} and so on. Pages are discovered
 * at run time, so adding or removing a section only requires editing the HTML.
 * The stylesheet is inlined into each rendered page because Swing's HTML
 * renderer does not load external stylesheets on its own.</p>
 *
 * <p>The viewer is deliberately independent of the main window: it can be used
 * from any component and fails gracefully when a resource is missing or
 * malformed.</p>
 */
public final class HelpViewer {

    static final String HELP_RESOURCE = "/shadowfileconverterhelp/shadowfileconverterhelp.html";
    static final String CSS_RESOURCE = "/shadowfileconverterhelp/shadowfileconverterhelp.css";

    private static final Pattern PAGE_START =
            Pattern.compile("<div\\b[^>]*?\\sid\\s*=\\s*\"i(\\d+)\"[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIV_TAG =
            Pattern.compile("<div\\b[^>]*>|</div\\s*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern HEADING =
            Pattern.compile("<h2\\b[^>]*>(.*?)</h2>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TAG = Pattern.compile("<[^>]+>");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Highlighter.HighlightPainter MATCH_PAINTER =
            new DefaultHighlighter.DefaultHighlightPainter(new Color(255, 235, 59));

    private final JDialog dialog;
    private final JEditorPane content;
    private final JLabel pageLabel;
    private final JButton previousButton;
    private final JButton nextButton;
    private final JComboBox<String> sectionBox;
    private final JTextField findField;
    private final JLabel findStatus;
    private final List<HelpPage> pages;
    private final String stylesheet;
    private int currentPage;
    private boolean syncingSectionBox;
    private String lastNeedle = "";

    /**
     * One page of the help document.
     *
     * @param id zero-based page number taken from {@code id="iN"}
     * @param html the complete page element, including its wrapper {@code div}
     */
    record HelpPage(int id, String html) {

        HelpPage {
            Objects.requireNonNull(html, "html");
        }
    }

    private HelpViewer(Window owner, List<HelpPage> pages, String stylesheet) {
        this.pages = pages;
        this.stylesheet = stylesheet;
        this.dialog = new JDialog(owner, "Shadow File Converter Help",
                Dialog.ModalityType.APPLICATION_MODAL);
        this.content = new JEditorPane();
        this.pageLabel = new JLabel();
        this.previousButton = new JButton("Previous");
        this.nextButton = new JButton("Next");
        this.sectionBox = new JComboBox<>(sectionTitles());
        this.findField = new JTextField(12);
        this.findStatus = new JLabel(" ");

        buildUi();
        showPage(0);

        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setMinimumSize(new Dimension(520, 360));
        dialog.setSize(760, 580);
        dialog.setLocationRelativeTo(owner);
    }

    /**
     * Loads and shows the bundled help in a modal dialog.
     *
     * @param parent component used to choose the dialog owner; may be null
     */
    public static void showHelp(Component parent) {
        try {
            String html = readResource(HELP_RESOURCE);
            String css = readResource(CSS_RESOURCE);
            List<HelpPage> pages = extractPages(html);
            Window owner = parent instanceof Window
                    ? (Window) parent
                    : (parent == null ? null : SwingUtilities.getWindowAncestor(parent));
            new HelpViewer(owner, pages, css).dialog.setVisible(true);
        } catch (IOException | RuntimeException ex) {
            JOptionPane.showMessageDialog(parent,
                    "The help file could not be loaded:\n" + messageOf(ex),
                    "Help", JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Reads a classpath resource as UTF-8 text.
     *
     * @param name absolute resource name
     * @return resource contents
     * @throws IOException when the resource is missing or cannot be read
     */
    static String readResource(String name) throws IOException {
        try (InputStream stream = HelpViewer.class.getResourceAsStream(name)) {
            if (stream == null) {
                throw new IOException("Resource not found: " + name);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Loads and parses the bundled help pages.
     *
     * @return pages in document order
     * @throws IOException when a resource cannot be read
     * @throws IllegalStateException when the help markup is malformed
     */
    static List<HelpPage> loadPages() throws IOException {
        return extractPages(readResource(HELP_RESOURCE));
    }

    /**
     * Extracts the help pages from the complete HTML document and verifies that
     * their ids form the contiguous sequence 0, 1, 2, ...
     *
     * @param html complete help document
     * @return pages in document order
     * @throws IllegalStateException when no pages exist, an id is out of
     * sequence, or a page is not closed
     */
    static List<HelpPage> extractPages(String html) {
        Objects.requireNonNull(html, "html");
        List<HelpPage> result = new ArrayList<>();
        Matcher start = PAGE_START.matcher(html);
        int expectedId = 0;
        while (start.find()) {
            int id = Integer.parseInt(start.group(1));
            if (id != expectedId) {
                throw new IllegalStateException(
                        "Expected help section i" + expectedId + " but found i" + id);
            }
            int end = findClosingDiv(html, start.end());
            if (end < 0) {
                throw new IllegalStateException("Help section i" + id + " is not closed");
            }
            result.add(new HelpPage(id, html.substring(start.start(), end)));
            expectedId++;
        }
        if (result.isEmpty()) {
            throw new IllegalStateException("The help document does not contain any sections");
        }
        return List.copyOf(result);
    }

    /**
     * Returns the first heading of a page as plain text, or "Section" when the
     * page has no heading.
     *
     * @param pageHtml page markup
     * @return heading text
     */
    static String headingOf(String pageHtml) {
        Matcher heading = HEADING.matcher(pageHtml);
        if (heading.find()) {
            String text = plainText(heading.group(1));
            if (!text.isEmpty()) {
                return text;
            }
        }
        return "Section";
    }

    /**
     * Converts the markup of a page to readable plain text. Used for section
     * titles and by tests.
     *
     * @param html markup
     * @return text without tags or entities
     */
    static String plainText(String html) {
        String text = TAG.matcher(html).replaceAll(" ");
        text = decodeEntities(text);
        return WHITESPACE.matcher(text).replaceAll(" ").trim();
    }

    /**
     * Wraps one page into a complete HTML document with the stylesheet inlined.
     *
     * @param pageHtml page markup
     * @param css stylesheet text
     * @return complete HTML document
     */
    static String pageDocument(String pageHtml, String css) {
        return "<html><head><title>Shadow File Converter Help</title>"
                + "<style type=\"text/css\">" + css + "</style></head><body>"
                + pageHtml + "</body></html>";
    }

    private void buildUi() {
        JPanel root = new JPanel(new BorderLayout(0, 8));
        root.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        top.add(new JLabel("Section:"));
        sectionBox.setToolTipText("Jump directly to a section");
        sectionBox.addActionListener(event -> {
            if (!syncingSectionBox) {
                int index = sectionBox.getSelectedIndex();
                if (index >= 0) {
                    showPage(index);
                }
            }
        });
        top.add(sectionBox);
        top.add(Box.createHorizontalStrut(12));
        top.add(new JLabel("Find:"));
        findField.setToolTipText("Text to find in the help pages");
        findField.addActionListener(event -> findNext());
        top.add(findField);
        JButton findButton = new JButton("Find Next");
        findButton.setToolTipText("Find the next occurrence (Enter or F3)");
        findButton.addActionListener(event -> findNext());
        top.add(findButton);
        top.add(findStatus);

        content.setContentType("text/html");
        content.setEditable(false);
        content.getAccessibleContext().setAccessibleName("Help content");
        JScrollPane scrollPane = new JScrollPane(content);
        scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);

        previousButton.setToolTipText("Previous section (Alt+Left)");
        previousButton.addActionListener(event -> showPage(currentPage - 1));
        nextButton.setToolTipText("Next section (Alt+Right)");
        nextButton.addActionListener(event -> showPage(currentPage + 1));

        JButton closeButton = new JButton("Close");
        closeButton.setToolTipText("Close help (Esc)");
        closeButton.addActionListener(event -> dialog.dispose());

        JPanel navigation = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        navigation.add(previousButton);
        navigation.add(nextButton);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.add(pageLabel);
        actions.add(closeButton);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(navigation, BorderLayout.WEST);
        bottom.add(actions, BorderLayout.EAST);

        root.add(top, BorderLayout.NORTH);
        root.add(scrollPane, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        dialog.setContentPane(root);

        bind(root, KeyStroke.getKeyStroke("alt LEFT"), "previous", () -> showPage(currentPage - 1));
        bind(root, KeyStroke.getKeyStroke("alt RIGHT"), "next", () -> showPage(currentPage + 1));
        bind(root, KeyStroke.getKeyStroke("control F"), "find", () -> {
            findField.requestFocusInWindow();
            findField.selectAll();
        });
        bind(root, KeyStroke.getKeyStroke("F3"), "findNext", this::findNext);
        bind(root, KeyStroke.getKeyStroke("ESCAPE"), "close", dialog::dispose);
    }

    private void showPage(int index) {
        if (pages.isEmpty()) {
            return;
        }
        currentPage = Math.max(0, Math.min(pages.size() - 1, index));
        content.getHighlighter().removeAllHighlights();
        findStatus.setText(" ");
        content.setText(pageDocument(pages.get(currentPage).html(), stylesheet));
        content.setCaretPosition(0);
        pageLabel.setText("Page " + (currentPage + 1) + " of " + pages.size());
        previousButton.setEnabled(currentPage > 0);
        nextButton.setEnabled(currentPage < pages.size() - 1);

        syncingSectionBox = true;
        sectionBox.setSelectedIndex(currentPage);
        syncingSectionBox = false;
    }

    /**
     * Finds the next occurrence of the text in the find field. The search starts
     * at the end of the current selection, continues through the following
     * sections, and finally wraps to the beginning of the starting section.
     */
    private void findNext() {
        String needle = findField.getText().trim();
        if (needle.isEmpty()) {
            findStatus.setText("Enter text to find");
            return;
        }
        boolean newSearch = !needle.equals(lastNeedle);
        lastNeedle = needle;

        int startPage = currentPage;
        int startOffset = newSearch ? 0 : content.getSelectionEnd();
        for (int step = 0; step < pages.size(); step++) {
            int pageIndex = (startPage + step) % pages.size();
            showPage(pageIndex);
            String text = documentText();
            int from = step == 0 ? Math.min(startOffset, text.length()) : 0;
            int index = indexOfIgnoreCase(text, needle, from);
            if (index >= 0) {
                highlightMatch(index, needle.length());
                return;
            }
        }

        // Wrap around to the beginning of the section where the search started.
        showPage(startPage);
        int index = indexOfIgnoreCase(documentText(), needle, 0);
        if (index >= 0) {
            highlightMatch(index, needle.length());
        } else {
            findStatus.setText("No match");
        }
    }

    private void highlightMatch(int index, int length) {
        Highlighter highlighter = content.getHighlighter();
        highlighter.removeAllHighlights();
        try {
            highlighter.addHighlight(index, index + length, MATCH_PAINTER);
            content.setCaretPosition(index);
            content.moveCaretPosition(index + length);
            findStatus.setText(" ");
        } catch (BadLocationException ex) {
            findStatus.setText("No match");
        }
    }

    private String documentText() {
        try {
            return content.getDocument().getText(0, content.getDocument().getLength());
        } catch (BadLocationException ex) {
            return "";
        }
    }

    /**
     * Finds text without regard to case.
     *
     * @param text text to search
     * @param needle text to find
     * @param from first index to inspect
     * @return index of the match, or -1
     */
    static int indexOfIgnoreCase(String text, String needle, int from) {
        String haystack = text.toLowerCase(Locale.ROOT);
        String loweredNeedle = needle.toLowerCase(Locale.ROOT);
        return haystack.indexOf(loweredNeedle, Math.max(0, from));
    }

    private String[] sectionTitles() {
        String[] titles = new String[pages.size()];
        for (int i = 0; i < pages.size(); i++) {
            titles[i] = (i + 1) + ". " + headingOf(pages.get(i).html());
        }
        return titles;
    }

    private static void bind(JComponent component, KeyStroke key, String name, Runnable action) {
        component.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, name);
        component.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                action.run();
            }
        });
    }

    /**
     * Finds the matching {@code </div>} for a div that starts before
     * {@code from}. Nested divs are counted, so notes and examples inside a
     * page are safe.
     *
     * @param html document text
     * @param from index just after the opening tag
     * @return index just after the matching closing tag, or -1
     */
    private static int findClosingDiv(String html, int from) {
        Matcher tag = DIV_TAG.matcher(html);
        tag.region(from, html.length());
        int depth = 1;
        while (tag.find()) {
            String text = tag.group();
            boolean closing = text.length() > 1 && text.charAt(1) == '/';
            if (closing) {
                depth--;
                if (depth == 0) {
                    return tag.end();
                }
            } else if (!text.endsWith("/>")) {
                depth++;
            }
        }
        return -1;
    }

    private static String decodeEntities(String text) {
        return text.replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&amp;", "&");
    }

    private static String messageOf(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.toString() : message;
    }
}
