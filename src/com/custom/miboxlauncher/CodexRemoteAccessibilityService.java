package com.custom.miboxlauncher;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight, passive-zero-overhead AccessibilityService that executes remote
 * navigation, tap/swipe touchpad gestures, back/home, and text input globally across all apps.
 */
public class CodexRemoteAccessibilityService extends AccessibilityService {

    private static volatile CodexRemoteAccessibilityService instance;

    public static CodexRemoteAccessibilityService getInstance() {
        return instance;
    }

    public static boolean isActive() {
        return instance != null;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Intentionally empty: zero background CPU overhead
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (instance == this) instance = null;
    }

    public boolean performBack() {
        return performGlobalAction(GLOBAL_ACTION_BACK);
    }

    public boolean performHome() {
        return performGlobalAction(GLOBAL_ACTION_HOME);
    }

    public boolean performRecents() {
        return performGlobalAction(GLOBAL_ACTION_RECENTS);
    }

    public void performTap(float normX, float normY) {
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        float x = Math.max(4f, Math.min(sw - 4f, normX * sw));
        float y = Math.max(4f, Math.min(sh - 4f, normY * sh));

        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(p, 0, 55);
        GestureDescription gd = new GestureDescription.Builder().addStroke(stroke).build();
        dispatchGesture(gd, null, null);
    }

    public void performSwipe(float x1Norm, float y1Norm, float x2Norm, float y2Norm, long durationMs) {
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        float x1 = Math.max(8f, Math.min(sw - 8f, x1Norm * sw));
        float y1 = Math.max(8f, Math.min(sh - 8f, y1Norm * sh));
        float x2 = Math.max(8f, Math.min(sw - 8f, x2Norm * sw));
        float y2 = Math.max(8f, Math.min(sh - 8f, y2Norm * sh));

        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        GestureDescription.StrokeDescription stroke =
            new GestureDescription.StrokeDescription(p, 0, Math.max(80, Math.min(500, durationMs)));
        GestureDescription gd = new GestureDescription.Builder().addStroke(stroke).build();
        dispatchGesture(gd, null, null);
    }

    public boolean performGlobalDpad(String dir) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;

        try {
            if ("OK".equals(dir)) {
                AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                if (focused == null) focused = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
                if (focused != null) {
                    if (focused.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true;
                    }
                    Rect r = new Rect();
                    focused.getBoundsInScreen(r);
                    if (!r.isEmpty()) {
                        int sw = getResources().getDisplayMetrics().widthPixels;
                        int sh = getResources().getDisplayMetrics().heightPixels;
                        performTap(r.exactCenterX() / sw, r.exactCenterY() / sh);
                        return true;
                    }
                }
                return false;
            }

            if ("LONG_OK".equals(dir)) {
                AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                if (focused != null) {
                    return focused.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK);
                }
                return false;
            }

            // Directional focus movement across interactive nodes in active window
            AccessibilityNodeInfo current = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (current == null) current = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);

            int focusDir = View.FOCUS_RIGHT;
            if ("LEFT".equals(dir)) focusDir = View.FOCUS_LEFT;
            else if ("UP".equals(dir)) focusDir = View.FOCUS_UP;
            else if ("DOWN".equals(dir)) focusDir = View.FOCUS_DOWN;

            if (current != null) {
                AccessibilityNodeInfo next = current.focusSearch(focusDir);
                if (next != null && next != current) {
                    if (next.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                        || next.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)) {
                        return true;
                    }
                }
            }

            // Geometric fallback: pick nearest focusable/clickable node in requested direction
            List<AccessibilityNodeInfo> candidates = new ArrayList<>();
            collectFocusableNodes(root, candidates);
            if (candidates.isEmpty()) return false;

            if (current == null) {
                return candidates.get(0).performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            }

            Rect curRect = new Rect();
            current.getBoundsInScreen(curRect);
            float cx = curRect.exactCenterX();
            float cy = curRect.exactCenterY();

            AccessibilityNodeInfo best = null;
            double bestScore = Double.MAX_VALUE;
            Rect r = new Rect();

            for (AccessibilityNodeInfo node : candidates) {
                if (node.equals(current)) continue;
                node.getBoundsInScreen(r);
                if (r.isEmpty()) continue;
                float nx = r.exactCenterX();
                float ny = r.exactCenterY();
                float dx = nx - cx;
                float dy = ny - cy;

                boolean valid;
                double primary, cross;
                if ("RIGHT".equals(dir)) {
                    valid = dx > 12f;
                    primary = dx;
                    cross = Math.abs(dy);
                } else if ("LEFT".equals(dir)) {
                    valid = dx < -12f;
                    primary = -dx;
                    cross = Math.abs(dy);
                } else if ("DOWN".equals(dir)) {
                    valid = dy > 12f;
                    primary = dy;
                    cross = Math.abs(dx);
                } else {
                    valid = dy < -12f;
                    primary = -dy;
                    cross = Math.abs(dx);
                }
                if (!valid) continue;

                double score = primary + cross * 2.4;
                if (score < bestScore) {
                    bestScore = score;
                    best = node;
                }
            }

            if (best != null) {
                return best.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    || best.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean inputText(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || text == null) return false;
        try {
            AccessibilityNodeInfo target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (target == null || !target.isEditable()) {
                target = findFirstEditable(root);
            }
            if (target != null) {
                target.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private void collectFocusableNodes(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out) {
        if (node == null || !node.isVisibleToUser()) return;
        if ((node.isFocusable() || node.isClickable()) && node.isEnabled()) {
            out.add(node);
        }
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            collectFocusableNodes(node.getChild(i), out);
        }
    }

    private AccessibilityNodeInfo findFirstEditable(AccessibilityNodeInfo node) {
        if (node == null || !node.isVisibleToUser()) return null;
        if (node.isEditable()) return node;
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo found = findFirstEditable(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }
}
