#!/usr/bin/env python3
"""Enlarge only HNAAP's fingerprint backgrounds, preserving native hit bounds."""
from pathlib import Path
import difflib
import sys

root, out = map(Path, sys.argv[1:3])
sysui = 'frameworks/base/packages/SystemUI/src/com/android/systemui/'
settings = 'packages/apps/Settings/src/com/android/settings/biometrics/'

def patch(relative, filename, replacements):
    original = (root / relative).read_text()
    changed = original
    for before, after in replacements:
        assert changed.count(before) == 1, (relative, before)
        changed = changed.replace(before, after)
    path = out / filename
    if not path.exists() or path.read_text() != changed:
        path.write_text(changed)
    (out / (filename + '.patch')).write_text(''.join(difflib.unified_diff(
        original.splitlines(True), changed.splitlines(True),
        fromfile='a/' + relative, tofile='b/' + relative)))

patch(sysui + 'keyguard/ui/view/layout/sections/DefaultDeviceEntrySection.kt',
      'DefaultDeviceEntrySection.kt', [(
    '                    udfpsLocation.radius,\n',
    '                    // Visual white background only; native UDFPS bounds are unchanged.\n'
    '                    if (android.os.SystemProperties.get("ro.product.device") == "HNAAP")\n'
    '                        Math.round(udfpsLocation.radius * 1.5f).toFloat()\n'
    '                    else udfpsLocation.radius,\n')])

patch(sysui + 'biometrics/domain/interactor/UdfpsOverlayInteractor.kt',
      'UdfpsOverlayInteractor.kt', [(
    '                val nativePadding = (sensorWidth - iconSize) / 2\n',
    '                // Match the larger visual background while retaining the original glyph size.\n'
    '                val backgroundPadding =\n'
    '                    if (android.os.SystemProperties.get("ro.product.device") == "HNAAP")\n'
    '                        (Math.round(sensorWidth / 2f * 1.5f) * 2 - sensorWidth) / 2\n'
    '                    else 0\n'
    '                val nativePadding = (sensorWidth - iconSize) / 2 + backgroundPadding\n')])

patch(settings + 'fingerprint/UdfpsEnrollDrawable.java',
      'UdfpsEnrollDrawable.java', [(
    '                canvas.drawOval(mSensorRect, mBlueFill);',
    '                canvas.drawOval(visualBackgroundBounds(mSensorRect), mBlueFill);'), (
    '                canvas.drawOval(mSensorRect, mSensorOutlinePaint);',
    '                canvas.drawOval(visualBackgroundBounds(mSensorRect), mSensorOutlinePaint);'), (
    '    /** The [sensorRect] coordinates for the sensor area. */',
    '    // Display-only bounds. Enrollment targets, fingerprint glyph and sensor metadata stay native.\n'
    '    private RectF visualBackgroundBounds(RectF bounds) {\n'
    '        if (!"HNAAP".equals(android.os.SystemProperties.get("ro.product.device"))) return bounds;\n'
    '        RectF visual = new RectF(bounds);\n'
    '        visual.inset(-bounds.width() * 0.25f, -bounds.height() * 0.25f);\n'
    '        return visual;\n'
    '    }\n\n'
    '    /** The [sensorRect] coordinates for the sensor area. */')])

patch(settings + 'fingerprint2/ui/enrollment/modules/enrolling/udfps/ui/widget/UdfpsEnrollIconV2.kt',
      'UdfpsEnrollIconV2.kt', [(
    '    canvas.drawOval(currLocation, sensorOutlinePaint)',
    '    // Enlarge the white backing only; preserve the guided target and glyph geometry.\n'
    '    val backgroundLocation = RectF(currLocation)\n'
    '    if (android.os.SystemProperties.get("ro.product.device") == "HNAAP") {\n'
    '      backgroundLocation.inset(-currLocation.width() * 0.25f, -currLocation.height() * 0.25f)\n'
    '    }\n'
    '    canvas.drawOval(backgroundLocation, sensorOutlinePaint)')])
