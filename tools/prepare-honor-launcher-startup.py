#!/usr/bin/env python3
"""Preinflate the existing HNAAP task-view capacity before the first gesture."""
from pathlib import Path
import difflib
import sys

root, out = map(Path, sys.argv[1:3])
relative = 'packages/apps/CloyuriLauncher/quickstep/src/com/android/quickstep/views/RecentsView.java'
original = (root / relative).read_text()
anchor = '''        mTaskViewPool = new ViewPool<>(context, this, R.layout.task, 20 /* max size */,
                10 /* initial size */);'''
replacement = '''        // Fill the existing cache off the UI thread before HNAAP's first 185 Hz gesture.
        // Capacity stays 20, matching the steady-state cache after the first overview load.
        final int initialTaskViews = "HNAAP".equals(android.os.Build.DEVICE) ? 20 : 10;
        mTaskViewPool = new ViewPool<>(context, this, R.layout.task, 20 /* max size */,
                initialTaskViews);'''
assert original.count(anchor) == 1, 'Review updated RecentsView task pool constructor'
changed = original.replace(anchor, replacement)
path = out / 'RecentsView.java'
if not path.exists() or path.read_text() != changed:
    path.write_text(changed)
(out / 'honor-launcher-startup.patch').write_text(''.join(difflib.unified_diff(
    original.splitlines(True), changed.splitlines(True),
    fromfile='a/' + relative, tofile='b/' + relative)))
