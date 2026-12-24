package com.sis.flkb;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.os.Bundle;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Injects text and focus movement into the currently focused field of other apps.
 * Enabled by the user in Accessibility settings; no data is collected or sent.
 */
public class TypeAccessibilityService extends AccessibilityService {

    static TypeAccessibilityService instance;

    private AccessibilityNodeInfo cachedEditable;
    private String cachedPackage;

    static boolean isRunning() {
        return instance != null;
    }

    static boolean hasTarget() {
        TypeAccessibilityService s = instance;
        if (s == null) return false;
        AccessibilityNodeInfo node = s.findFocusedEditable();
        if (node == null) return false;
        node.recycle();
        return true;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            setServiceInfo(info);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Keep a handle to the field the user last focused so voice injection can
        // still land there after the speech recognizer UI takes and releases focus.
        if (event == null) return;
        int type = event.getEventType();
        if (type == AccessibilityEvent.TYPE_VIEW_FOCUSED
                || type == AccessibilityEvent.TYPE_VIEW_CLICKED
                || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            AccessibilityNodeInfo found = findFocusedEditable(false);
            if (found != null) rememberEditable(found);
        }
    }

    private void rememberEditable(AccessibilityNodeInfo node) {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            String pkg = root == null ? null : String.valueOf(root.getPackageName());
            if (root != null) root.recycle();
            if (pkg == null || "null".equals(pkg)) return;
            AccessibilityNodeInfo copy = AccessibilityNodeInfo.obtain(node);
            if (cachedEditable != null) cachedEditable.recycle();
            cachedEditable = copy;
            cachedPackage = pkg;
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        if (cachedEditable != null) {
            try { cachedEditable.recycle(); } catch (Throwable ignored) {}
            cachedEditable = null;
        }
        cachedPackage = null;
        if (instance == this) instance = null;
        super.onDestroy();
    }

    static void typeText(String text) {
        TypeAccessibilityService s = instance;
        if (s == null || text == null) return;
        AccessibilityNodeInfo node = s.findFocusedEditable();
        if (node == null) return;
        try {
            CharSequence existing = node.getText();
            String before = existing == null ? "" : existing.toString();
            int start = selStart(node, before.length());
            int end = selEnd(node, before.length());
            if (start < 0) start = before.length();
            if (end < 0) end = before.length();
            if (start > end) { int t = start; start = end; end = t; }
            String after = before.substring(0, start) + text + before.substring(end);
            Bundle args = new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, after);
            boolean ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            if (ok) {
                Bundle sel = new Bundle();
                int cursor = start + text.length();
                sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor);
                sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor);
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel);
            }
        } catch (Throwable ignored) {
        } finally {
            node.recycle();
        }
    }

    static void backspace() {
        TypeAccessibilityService s = instance;
        if (s == null) return;
        AccessibilityNodeInfo node = s.findFocusedEditable();
        if (node == null) return;
        try {
            CharSequence existing = node.getText();
            String before = existing == null ? "" : existing.toString();
            int start = selStart(node, before.length());
            int end = selEnd(node, before.length());
            if (start < 0) start = before.length();
            if (end < 0) end = before.length();
            if (start > end) { int t = start; start = end; end = t; }
            String after;
            int cursor;
            if (start != end) {
                after = before.substring(0, start) + before.substring(end);
                cursor = start;
            } else if (start > 0) {
                after = before.substring(0, start - 1) + before.substring(end);
                cursor = start - 1;
            } else {
                return;
            }
            Bundle args = new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, after);
            boolean ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            if (ok) {
                Bundle sel = new Bundle();
                sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor);
                sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor);
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel);
            }
        } catch (Throwable ignored) {
        } finally {
            node.recycle();
        }
    }

    static void enter() {
        TypeAccessibilityService s = instance;
        if (s == null) return;
        AccessibilityNodeInfo node = s.findFocusedEditable();
        if (node != null) {
            try {
                // Try IME enter action first
                if ((node.getActionList() != null)) {
                    // ACTION_IME_ENTER = 0x10000000 (API 30) - use raw value safely
                    boolean did = node.performAction(0x10000000);
                    if (did) return;
                }
            } catch (Throwable ignored) {
            } finally {
                node.recycle();
            }
        }
        // fallback: newline
        typeText("\n");
    }

    static void moveFocus(int direction) {
        TypeAccessibilityService s = instance;
        if (s == null) return;
        // Try moving focus from current focused node
        AccessibilityNodeInfo focused = s.findFocusedAny();
        if (focused != null) {
            try {
                AccessibilityNodeInfo next = focused.focusSearch(direction);
                if (next != null) {
                    boolean ok = next.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
                    if (!ok) next.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    next.recycle();
                    return;
                }
            } catch (Throwable ignored) {
            } finally {
                focused.recycle();
            }
        }
        // fallback: scroll
        s.scroll(direction);
    }

    static void moveCursor(int keyCode) {
        TypeAccessibilityService s = instance;
        if (s == null) return;
        AccessibilityNodeInfo node = s.findFocusedEditable();
        if (node == null) {
            // no editable field: treat as focus move
            int dir = View.FOCUS_DOWN;
            if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) dir = View.FOCUS_LEFT;
            else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) dir = View.FOCUS_RIGHT;
            else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) dir = View.FOCUS_UP;
            else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) dir = View.FOCUS_DOWN;
            moveFocus(dir);
            return;
        }
        try {
            CharSequence existing = node.getText();
            String text = existing == null ? "" : existing.toString();
            int start = selStart(node, text.length());
            int end = selEnd(node, text.length());
            if (start < 0) start = text.length();
            if (end < 0) end = text.length();
            int cursor = end;
            if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) cursor = Math.max(0, start - (start == end ? 1 : 0));
            else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) cursor = Math.min(text.length(), end + (start == end ? 1 : 0));
            else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP || keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) {
                // move to previous/next focusable field on up/down for form navigation
                node.recycle();
                moveFocus(keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : View.FOCUS_DOWN);
                return;
            }
            Bundle sel = new Bundle();
            sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor);
            sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor);
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel);
        } catch (Throwable ignored) {
        } finally {
            try { node.recycle(); } catch (Throwable ignored) {}
        }
    }

    static void tab() {
        TypeAccessibilityService s = instance;
        if (s == null) return;
        // Prefer moving to next focusable field (form navigation)
        AccessibilityNodeInfo focused = s.findFocusedAny();
        if (focused != null) {
            try {
                AccessibilityNodeInfo next = focused.focusSearch(View.FOCUS_FORWARD);
                if (next == null) next = focused.focusSearch(View.FOCUS_DOWN);
                if (next == null) next = focused.focusSearch(View.FOCUS_RIGHT);
                if (next != null) {
                    boolean ok = next.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
                    if (!ok) ok = next.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    next.recycle();
                    if (ok) return;
                }
            } catch (Throwable ignored) {
            } finally {
                focused.recycle();
            }
        }
        // fallback: insert tab char
        typeText("\t");
    }

    private void scroll(int direction) {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return;
            AccessibilityNodeInfo scrollable = findScrollable(root);
            if (scrollable != null) {
                int action;
                if (direction == View.FOCUS_UP || direction == View.FOCUS_LEFT) {
                    action = AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
                } else {
                    action = AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
                }
                scrollable.performAction(action);
                scrollable.recycle();
            }
            root.recycle();
        } catch (Throwable ignored) {
        }
    }

    private AccessibilityNodeInfo findFocusedEditable() {
        return findFocusedEditable(true);
    }

    private AccessibilityNodeInfo findFocusedEditable(boolean useCache) {
        AccessibilityNodeInfo root = null;
        try {
            root = getRootInActiveWindow();
            if (root == null) return useCache ? cachedEditableNode() : null;
            AccessibilityNodeInfo node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (node == null) node = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
            if (node != null && node.isEditable()) {
                root.recycle();
                rememberEditable(node);
                return node;
            }
            if (node != null) node.recycle();
            // deep search for focused editable
            AccessibilityNodeInfo found = findEditableFocused(root);
            root.recycle();
            if (found != null) rememberEditable(found);
            return found != null ? found : (useCache ? cachedEditableNode() : null);
        } catch (Throwable t) {
            if (root != null) try { root.recycle(); } catch (Throwable ignored) {}
            return useCache ? cachedEditableNode() : null;
        }
    }

    /** Returns a refreshed copy of the last focused editable in the same app. */
    private AccessibilityNodeInfo cachedEditableNode() {
        if (cachedEditable == null || cachedPackage == null) return null;
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            String pkg = root == null ? null : String.valueOf(root.getPackageName());
            if (root != null) root.recycle();
            if (pkg == null || !pkg.equals(cachedPackage)) return null;
            if (!cachedEditable.refresh() || !cachedEditable.isEditable()) return null;
            if (!cachedEditable.isFocused()) cachedEditable.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            return AccessibilityNodeInfo.obtain(cachedEditable);
        } catch (Throwable t) {
            return null;
        }
    }

    private AccessibilityNodeInfo findFocusedAny() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return null;
            AccessibilityNodeInfo node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (node == null) node = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
            root.recycle();
            return node;
        } catch (Throwable t) {
            return null;
        }
    }

    private AccessibilityNodeInfo findEditableFocused(AccessibilityNodeInfo node) {
        if (node == null) return null;
        try {
            if (node.isEditable() && (node.isFocused() || node.isAccessibilityFocused())) {
                return AccessibilityNodeInfo.obtain(node);
            }
        } catch (Throwable ignored) {
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            AccessibilityNodeInfo found = findEditableFocused(child);
            if (found != null) {
                child.recycle();
                return found;
            }
            child.recycle();
        }
        return null;
    }

    private AccessibilityNodeInfo findScrollable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isScrollable()) return AccessibilityNodeInfo.obtain(node);
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            AccessibilityNodeInfo found = findScrollable(child);
            if (found != null) { child.recycle(); return found; }
            child.recycle();
        }
        return null;
    }

    private static int selStart(AccessibilityNodeInfo node, int def) {
        try {
            int v = node.getTextSelectionStart();
            return v >= 0 ? v : def;
        } catch (Throwable t) { return def; }
    }

    private static int selEnd(AccessibilityNodeInfo node, int def) {
        try {
            int v = node.getTextSelectionEnd();
            return v >= 0 ? v : def;
        } catch (Throwable t) { return def; }
    }
}
