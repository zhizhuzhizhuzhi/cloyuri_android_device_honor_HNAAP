#!/usr/bin/env python3
"""HNAAP home-gesture smoothness overrides for CloyuriLauncher Quickstep.

Trace evidence (185 Hz panel, ~140 Hz touch): the window only moved when a MOVE
event arrived, so frames alternated 5.4 / 5.4 / 10.8 ms (judder).  Release also
captured a task screenshot even when ending at HOME, which missed deadlines.

1. OtherActivityInputConsumer: while dragging, a Choreographer callback applies
   the displacement every vsync, interpolated/extrapolated from the touch
   samples (bounded lead, fades out when the finger is still).
   Release, interruption, reverse and continuation paths are untouched: the
   final exact displacement is still applied by finishTouchTracking().
2. AbsSwipeUpHandler: skip the screenshot capture when the gesture ends at HOME.
"""
from pathlib import Path
import difflib
import sys

root, out = map(Path, sys.argv[1:3])
base = 'packages/apps/CloyuriLauncher/quickstep/src/com/android/quickstep/'


def patch(rel, edits, name):
    original = (root / (base + rel)).read_text()
    changed = original
    for anchor, replacement in edits:
        assert changed.count(anchor) == 1, 'Review upstream change for %s: %r' % (name, anchor[:60])
        changed = changed.replace(anchor, replacement)
    path = out / name
    if not path.exists() or path.read_text() != changed:
        path.write_text(changed)
    (out / (name + '.honor-home-gesture.patch')).write_text(''.join(difflib.unified_diff(
        original.splitlines(True), changed.splitlines(True),
        fromfile='a/' + base + rel, tofile='b/' + base + rel)))


SMOOTH_CODE = '''
    // HNAAP: apply the drag once per vsync instead of once per (140 Hz) touch event.
    private static final long SMOOTH_LEAD_FULL_NS = 8_000_000L;
    private static final long SMOOTH_LEAD_END_NS = 24_000_000L;
    private boolean mSmoothPosted;
    private boolean mSmoothHasSample;
    private boolean mSmoothHasVelocity;
    private long mSmoothTimeNs;
    private float mSmoothDisp;
    private float mSmoothVelPxPerNs;
    private final Choreographer.FrameCallback mSmoothCallback = frameTimeNs -> {
        mSmoothPosted = false;
        if (!mSmoothHasSample || mInteractionHandler == null || !mPassedWindowMoveSlop) {
            return;
        }
        long age = Math.max(0L, frameTimeNs - mSmoothTimeNs);
        float lead;
        if (age <= SMOOTH_LEAD_FULL_NS) {
            lead = age;
        } else if (age < SMOOTH_LEAD_END_NS) {
            lead = SMOOTH_LEAD_FULL_NS * (SMOOTH_LEAD_END_NS - age)
                    / (float) (SMOOTH_LEAD_END_NS - SMOOTH_LEAD_FULL_NS);
        } else {
            lead = 0f;
        }
        mInteractionHandler.updateDisplacement(mSmoothDisp + mSmoothVelPxPerNs * lead);
        postSmoothFrame();
    };

    private void postSmoothFrame() {
        if (!mSmoothPosted) {
            mSmoothPosted = true;
            Choreographer.getInstance().postFrameCallback(mSmoothCallback);
        }
    }

    private void addSmoothSample(long timeNs, float disp) {
        if (mSmoothHasSample) {
            long dt = timeNs - mSmoothTimeNs;
            if (dt >= 1_000_000L) {
                float v = (disp - mSmoothDisp) / dt;
                mSmoothVelPxPerNs = mSmoothHasVelocity ? 0.5f * mSmoothVelPxPerNs + 0.5f * v : v;
                mSmoothHasVelocity = true;
            } else if (dt < 0) {
                return;
            }
        }
        mSmoothTimeNs = timeNs;
        mSmoothDisp = disp;
        mSmoothHasSample = true;
    }

    private void submitSmoothedDisplacement(MotionEvent ev, float displacement) {
        int pointer = ev.findPointerIndex(mActivePointerId);
        if (pointer >= 0) {
            for (int h = 0; h < ev.getHistorySize(); h++) {
                addSmoothSample(ev.getHistoricalEventTimeNanos(h),
                        displacementAt(ev.getHistoricalX(pointer, h), ev.getHistoricalY(pointer, h))
                                - mStartDisplacement);
            }
        }
        boolean first = !mSmoothHasSample;
        addSmoothSample(ev.getEventTimeNanos(), displacement);
        if (first && mInteractionHandler != null) {
            mInteractionHandler.updateDisplacement(displacement);
        }
        postSmoothFrame();
    }

    private void clearDisplacementSmoothing() {
        if (mSmoothPosted) {
            Choreographer.getInstance().removeFrameCallback(mSmoothCallback);
            mSmoothPosted = false;
        }
        mSmoothHasSample = false;
        mSmoothHasVelocity = false;
        mSmoothVelPxPerNs = 0f;
    }
'''

patch('inputconsumers/OtherActivityInputConsumer.java', [
    ('    private boolean mContactCallbackPosted;\n',
     SMOOTH_CODE + '\n    private boolean mContactCallbackPosted;\n'),
    ('''                    if (mPassedWindowMoveSlop) {
                        // Move
                        mInteractionHandler.updateDisplacement(displacement - mStartDisplacement);
                    }
''', '''                    if (mPassedWindowMoveSlop) {
                        // Move
                        submitSmoothedDisplacement(ev, displacement - mStartDisplacement);
                    }
'''),
    ('''    private void finishTouchTracking(MotionEvent ev) {
        TraceHelper.INSTANCE.beginSection(UP_EVT);
''', '''    private void finishTouchTracking(MotionEvent ev) {
        clearDisplacementSmoothing();
        TraceHelper.INSTANCE.beginSection(UP_EVT);
'''),
    ('''    private void cleanupAfterGesture() {
        clearOpeningContact();
''', '''    private void cleanupAfterGesture() {
        clearDisplacementSmoothing();
        clearOpeningContact();
'''),
    ('''    public void onConsumerAboutToBeSwitched() {
        discardPendingOpeningRelease();
        clearOpeningContact();
''', '''    public void onConsumerAboutToBeSwitched() {
        discardPendingOpeningRelease();
        clearDisplacementSmoothing();
        clearOpeningContact();
'''),
], 'OtherActivityInputConsumer.java')

patch('AbsSwipeUpHandler.java', [
    ('''    protected void switchToScreenshot() {
        if (!hasTargets()) {''', '''    protected void switchToScreenshot() {
        if (mGestureState.getEndTarget() == HOME && "HNAAP".equals(android.os.Build.DEVICE)) {
            // The screenshot is not used when ending at HOME; capturing it competes with the
            // release animation for GPU/SurfaceFlinger time and caused missed deadlines.
            setScreenshotCapturedState();
            return;
        }
        if (!hasTargets()) {'''),
], 'AbsSwipeUpHandler.java')
