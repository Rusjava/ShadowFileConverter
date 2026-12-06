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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests for the bundled help resources and the page extraction logic.
 */
class HelpViewerTest {

    @Test
    void helpResourcesArePackaged() throws Exception {
        assertFalse(HelpViewer.readResource(HelpViewer.HELP_RESOURCE).isBlank(),
                "The help HTML resource must be packaged");
        assertFalse(HelpViewer.readResource(HelpViewer.CSS_RESOURCE).isBlank(),
                "The help stylesheet must be packaged");
    }

    @Test
    void bundledPagesAreContiguousAndNonEmpty() throws Exception {
        List<HelpViewer.HelpPage> pages = HelpViewer.loadPages();

        assertTrue(pages.size() >= 5, "The help should contain several sections");
        for (int i = 0; i < pages.size(); i++) {
            HelpViewer.HelpPage page = pages.get(i);
            assertEquals(i, page.id(), "Page ids must be contiguous");
            assertFalse(HelpViewer.plainText(page.html()).isBlank(),
                    "Page i" + i + " must contain text");
            assertNotEquals("Section", HelpViewer.headingOf(page.html()),
                    "Page i" + i + " must have a heading");
        }
    }

    @Test
    void nestedDivsDoNotEndThePageEarly() {
        String html = "<div id=\"i0\"><h2>One</h2><div class=\"note\">Nested</div><p>Body</p></div>"
                + "<div id=\"i1\" class=\"page\"><h2>Two</h2></div>";

        List<HelpViewer.HelpPage> pages = HelpViewer.extractPages(html);

        assertEquals(2, pages.size());
        assertTrue(pages.get(0).html().contains("Nested"));
        assertTrue(pages.get(0).html().contains("Body"));
        assertFalse(pages.get(0).html().contains("Two"));
        assertTrue(pages.get(1).html().contains("Two"));
    }

    @Test
    void gapsInPageIdsAreRejected() {
        String html = "<div id=\"i0\">A</div><div id=\"i2\">C</div>";

        assertThrows(IllegalStateException.class, () -> HelpViewer.extractPages(html));
    }

    @Test
    void unclosedPageIsRejected() {
        assertThrows(IllegalStateException.class,
                () -> HelpViewer.extractPages("<div id=\"i0\">A"));
    }

    @Test
    void documentWithoutPagesIsRejected() {
        assertThrows(IllegalStateException.class,
                () -> HelpViewer.extractPages("<html><body>nothing</body></html>"));
    }

    @Test
    void pageDocumentInlinesTheStylesheet() {
        String document = HelpViewer.pageDocument("<div id=\"i0\">Page</div>", ".page { color: red; }");

        assertTrue(document.contains("<style type=\"text/css\">"));
        assertTrue(document.contains(".page { color: red; }"));
        assertTrue(document.contains("<div id=\"i0\">Page</div>"));
    }

    @Test
    void searchIgnoresCaseAndHonoursTheStartOffset() {
        String text = "The Ray and the ray";

        assertEquals(4, HelpViewer.indexOfIgnoreCase(text, "ray", 0));
        assertEquals(16, HelpViewer.indexOfIgnoreCase(text, "RAY", 5));
        assertEquals(-1, HelpViewer.indexOfIgnoreCase(text, "shadow", 0));
    }

    @Test
    void plainTextStripsTagsAndDecodesEntities() {
        assertEquals("A & B <value>", HelpViewer.plainText("<h2>A &amp; B &lt;value&gt;</h2>"));
    }
}
