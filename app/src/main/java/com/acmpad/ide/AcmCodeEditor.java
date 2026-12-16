package com.acmpad.ide;

import android.content.Context;
import android.view.KeyEvent;

import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.SelectionMovement;

/**
 * Sora does not indent on Enter and does not pair braces, so both are done here. IMEs reach the
 * editor either through {@code commitText} or through a hardware-style Enter key event, so both
 * paths are handled.
 */
public final class AcmCodeEditor extends CodeEditor {

    private boolean transforming;

    public AcmCodeEditor(Context context) {
        super(context);
    }

    @Override public void commitText(CharSequence text) {
        if (!transforming && handle(text)) return;
        transforming = true;
        try { super.commitText(text); } finally { transforming = false; }
    }

    @Override public void commitText(CharSequence text, boolean applyAutoIndent) {
        if (!transforming && handle(text)) return;
        transforming = true;
        try { super.commitText(text, applyAutoIndent); } finally { transforming = false; }
    }

    @Override public void commitText(CharSequence text, boolean applyAutoIndent, boolean deleteSelection) {
        if (!transforming && handle(text)) return;
        transforming = true;
        try { super.commitText(text, applyAutoIndent, deleteSelection); } finally { transforming = false; }
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_ENTER && !event.isShiftPressed()) {
            if (!transforming && newline()) return true;
        }
        if (navigate(keyCode, event)) return true;
        return super.onKeyDown(keyCode, event);
    }

    /**
     * Arrow keys only moved the caret, so Ctrl/Shift combinations never produced a selection.
     * Movement goes through the editor's own model, which knows word boundaries:
     * Ctrl+Left/Right jumps by word, Shift extends, Ctrl+Shift selects by word.
     */
    private boolean navigate(int keyCode, KeyEvent event) {
        boolean shift = event.isShiftPressed();
        boolean ctrl = event.isCtrlPressed();
        if (!shift && !ctrl) return false;
        SelectionMovement movement;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                movement = ctrl ? SelectionMovement.PREVIOUS_WORD_BOUNDARY : SelectionMovement.LEFT;
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                movement = ctrl ? SelectionMovement.NEXT_WORD_BOUNDARY : SelectionMovement.RIGHT;
                break;
            case KeyEvent.KEYCODE_DPAD_UP:
                movement = SelectionMovement.UP;
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                movement = SelectionMovement.DOWN;
                break;
            case KeyEvent.KEYCODE_MOVE_HOME:
                movement = ctrl ? SelectionMovement.TEXT_START : SelectionMovement.LINE_START;
                break;
            case KeyEvent.KEYCODE_MOVE_END:
                movement = ctrl ? SelectionMovement.TEXT_END : SelectionMovement.LINE_END;
                break;
            default:
                return false;
        }
        moveOrExtendSelection(movement, shift);
        return true;
    }

    private boolean handle(CharSequence raw) {
        if (raw == null) return false;
        String text = raw.toString();
        if (text.equals("\n")) return newline();
        if (text.length() != 1) return false;
        char c = text.charAt(0);
        switch (c) {
            case '{': return pair('{', '}');
            case '(': return pair('(', ')');
            case '[': return pair('[', ']');
            case '"': return quote('"');
            case '\'': return quote('\'');
            case '}': return skipOver('}');
            case ')': return skipOver(')');
            case ']': return skipOver(']');
            default: return false;
        }
    }

    /**
     * Inserts a symbol tapped on the bottom bar. Single characters go through the same rules as
     * keyboard input, so tapping a bracket or quote behaves exactly like typing it; longer tokens
     * are inserted verbatim.
     */
    public void insertSymbol(String symbol) {
        if (symbol == null || symbol.isEmpty()) return;
        if (symbol.length() == 1 && handle(symbol)) return;
        insertRaw(symbol);
    }

    /** Replaces the selection (or inserts at the caret) and leaves the caret after the text. */
    private boolean insertRaw(String text) {
        Cursor cursor = getCursor();
        Content content = getText();
        int startLine = cursor.getLeftLine();
        if (startLine < 0 || startLine >= content.getLineCount()) return false;
        int startColumn = cursor.getLeftColumn();
        int endLine = cursor.getRightLine();
        int endColumn = cursor.getRightColumn();
        transforming = true;
        try {
            content.replace(startLine, startColumn, endLine, endColumn, text);
            int line = startLine;
            int column = startColumn;
            for (int i = 0; i < text.length(); i++) {
                if (text.charAt(i) == '\n') { line++; column = 0; } else column++;
            }
            setSelection(line, column);
        } catch (Exception ignored) {
            return false;
        } finally {
            transforming = false;
        }
        ensureSelectionVisible();
        return true;
    }

    /** Enter keeps the current indentation and adds a level when the line opens a block. */
    private boolean newline() {
        Cursor cursor = getCursor();
        Content content = getText();
        int line = cursor.getLeftLine();
        if (line < 0 || line >= content.getLineCount()) return false;
        int column = cursor.getLeftColumn();
        transforming = true;
        try {
            if (cursor.isSelected()) {
                content.replace(cursor.getLeftLine(), cursor.getLeftColumn(), cursor.getRightLine(), cursor.getRightColumn(), "");
                // The caret moved after deleting the selection; re-read it before indenting.
                line = cursor.getLeftLine();
                column = cursor.getLeftColumn();
            }
            String lineText = content.getLineString(line);
            AutoIndent.Edit edit = AutoIndent.newline(lineText, column);
            content.replace(line, column, line, column, edit.text);
            setSelection(line + 1, edit.caret);
        } catch (Exception ignored) {
            return false;
        } finally {
            transforming = false;
        }
        ensureSelectionVisible();
        return true;
    }

    /** Inserts "()" / "{}" / "[]" and parks the caret inside, wrapping the selection when there is one. */
    private boolean pair(char open, char close) {
        Cursor cursor = getCursor();
        Content content = getText();
        if (cursor.getLeftLine() < 0 || cursor.getLeftLine() >= content.getLineCount()) return false;
        transforming = true;
        try {
            if (cursor.isSelected()) {
                String selected = content.subSequence(cursor.getLeft(), cursor.getRight()).toString();
                int line = cursor.getLeftLine();
                int column = cursor.getLeftColumn();
                content.replace(cursor.getLeftLine(), cursor.getLeftColumn(), cursor.getRightLine(), cursor.getRightColumn(),
                        open + selected + close);
                setSelection(line, column + 1);
            } else {
                int line = cursor.getLeftLine();
                int column = cursor.getLeftColumn();
                content.replace(line, column, line, column, "" + open + close);
                setSelection(line, column + 1);
            }
        } catch (Exception ignored) {
            return false;
        } finally {
            transforming = false;
        }
        ensureSelectionVisible();
        return true;
    }

    /**
     * Quotes need a guard the brackets do not: closing a literal must not produce a second quote.
     * When the same quote already appeared an odd number of times earlier on the line, the caret is
     * inside a literal and only one character is inserted; otherwise the pair is opened.
     */
    private boolean quote(char q) {
        Cursor cursor = getCursor();
        Content content = getText();
        int line = cursor.getLeftLine();
        if (line < 0 || line >= content.getLineCount()) return false;
        if (cursor.isSelected()) return pair(q, q);
        int column = cursor.getLeftColumn();
        String lineText = content.getLineString(line);
        if (column < lineText.length() && lineText.charAt(column) == q) return skipOver(q);
        if (AutoIndent.opensLiteral(lineText, column, q)) return false;
        return pair(q, q);
    }

    /** Typing the closing character in front of the auto-inserted one just steps over it. */
    private boolean skipOver(char closing) {
        Cursor cursor = getCursor();
        if (cursor.isSelected()) return false;
        int line = cursor.getLeftLine();
        if (line < 0 || line >= getText().getLineCount()) return false;
        int column = cursor.getLeftColumn();
        String lineText = getText().getLineString(line);
        if (column >= lineText.length() || lineText.charAt(column) != closing) return false;
        setSelection(line, column + 1);
        ensureSelectionVisible();
        return true;
    }
}
