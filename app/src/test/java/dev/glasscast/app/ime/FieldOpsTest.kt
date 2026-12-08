package dev.glasscast.app.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class FieldOpsTest {
    @Test fun typesAtCaretAndReplacesSelection() {
        assertEquals(FieldEdit("abXc", FieldSel.at(3)), FieldOps.type("abc", FieldSel.at(2), "X"))
        assertEquals(FieldEdit("aXc", FieldSel.at(2)), FieldOps.type("abc", FieldSel(2, 1), "X"))
    }

    @Test fun backspaceDeletesSelectionOrCharBefore() {
        assertEquals(FieldEdit("ac", FieldSel.at(1)), FieldOps.backspace("abc", FieldSel.at(2)))
        assertEquals(FieldEdit("c", FieldSel.at(0)), FieldOps.backspace("abc", FieldSel(2, 0)))
    }

    @Test fun selectionKeepsAnchorAndGrowsFromFocus() {
        val text = "how are you doing"
        val first = FieldOps.select(text, 11, 11, -1)
        assertEquals(FieldSel(11, 8), first)
        assertEquals(FieldSel(11, 4), FieldOps.select(text, first.anchor, first.focus, -1))
    }
}
