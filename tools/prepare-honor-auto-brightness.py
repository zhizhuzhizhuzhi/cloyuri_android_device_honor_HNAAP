#!/usr/bin/env python3
"""Port the matched HD217 stock lux curve, panel-code LUT, hysteresis, and perceptual slider mapping."""
from pathlib import Path
from bisect import bisect_right
import xml.etree.ElementTree as E
import hashlib, json, shutil, struct

root = Path(__file__).resolve().parent.parent
panel = '160_490_6p83_1272_x_2800_project_HD217_ver_100'
stock = root / 'artifacts/stock-product_h-extracted/etc/xml/lcd'
out = root / 'device/honor/HNAAP/display'
(out / 'stock').mkdir(parents=True, exist_ok=True)
paths = {key: stock / f'{key}_{panel}.xml' for key in ['LABCConfig', 'HnNormalizedBrightnessMapping']}
for path in paths.values():
    shutil.copyfile(path, out / 'stock' / path.name)

lab = E.parse(paths['LABCConfig']).getroot()
norm = E.parse(paths['HnNormalizedBrightnessMapping']).getroot()

def points(tree, name):
    return [tuple(map(float, p.text.split(','))) for p in tree.findall(name + '/Point')]

base = points(lab, 'DefaultBrightnessPoints')
mapping = points(norm, 'MappingBrightnessPoints')
assert base[0][0] == 0 and len(base) == 19
assert all(a[0] < b[0] and a[1] <= b[1] for a, b in zip(base, base[1:]))
assert all(a[0] < b[0] and a[1] <= b[1] for a, b in zip(mapping, mapping[1:]))

maximum = mapping[-1][1]
assert maximum == 16383

def interp(table, x):
    if x <= table[0][0]:
        return table[0][1]
    if x >= table[-1][0]:
        return table[-1][1]
    i = bisect_right([a for a, _ in table], x) - 1
    a, b = table[i:i + 2]
    return a[1] + (x - a[0]) * (b[1] - a[1]) / (b[0] - a[0])

def panel_code(level):
    return interp(mapping, level / 255.0 * 10000.0)

f32 = lambda value: struct.unpack('<f', struct.pack('<f', value))[0]

# Retain the original panel's published nits calibration, with its backlight
# coordinates translated into the actual AOSP/HWC raw panel-code domain.
calib_source = root / f'artifacts/stock-product_h-extracted/etc/displayconfig/display_{panel}.xml'
shutil.copyfile(calib_source, out / 'stock' / calib_source.name)
calib = E.parse(calib_source).getroot()
published = [(float(p.findtext('value')), float(p.findtext('nits'))) for p in calib.find('screenBrightnessMap')]
max_nits = published[-1][1]
min_nits = published[1][1]  # 1.0 nit at minimum hardware backlight

# Build strictly increasing (backlight, nits, brightness=nits/max_nits) triplets so
# AOSP's HLG brightness slider operates in linear-nits space instead of double-gamma panel codes.
logical_points = sorted({0.0, *[x / 10000.0 for x, _ in mapping], *[x for x, _ in published]})
triplets = []
for logical in logical_points:
    raw = f32(0.0 if logical == 0.0 else interp(mapping, logical * 10000.0) / maximum)
    nit = f32(interp(published, logical))
    br = f32(nit / max_nits)
    if triplets:
        prev_raw, prev_nit, prev_br = triplets[-1]
        if raw <= prev_raw or nit <= prev_nit or br <= prev_br:
            continue
    triplets.append((raw, nit, br))
assert triplets[0] == (0.0, 0.0, 0.0) and triplets[-1][0] == 1.0 and triplets[-1][2] == 1.0
bl_to_br = [(raw, br) for raw, _, br in triplets]

# Preserve every breakpoint of BOTH piecewise-linear stages, translated into linear-nits brightness.
composite = {lux: interp(bl_to_br, panel_code(level) / maximum) for lux, level in base}
for (lux0, level0), (lux1, level1) in zip(base, base[1:]):
    if level1 == level0:
        continue
    for code, _ in mapping:
        level = code / 10000.0 * 255.0
        if level0 < level < level1:
            lux = lux0 + (level - level0) * (lux1 - lux0) / (level1 - level0)
            composite[lux] = interp(bl_to_br, panel_code(level) / maximum)

quantized = {}
for lux, value in sorted(composite.items()):
    key = f32(lux)
    if key in quantized:
        assert abs(quantized[key] - value) < 1e-6
    quantized[key] = value
curve = sorted(quantized.items())
assert all(a[0] < b[0] and f32(a[1]) <= f32(b[1]) for a, b in zip(curve, curve[1:]))

config = E.Element('displayConfiguration')
E.SubElement(config, 'name').text = 'HONOR WIN HD217 stock brightness'

nits_el = E.SubElement(config, 'screenBrightnessMap', {'interpolation': 'linear'})
for raw, nit, _ in triplets:
    p = E.SubElement(nits_el, 'point')
    E.SubElement(p, 'value').text = f'{raw:.12g}'
    E.SubElement(p, 'nits').text = f'{nit:.12g}'

# Decouple framework brightness (linear nits for AOSP's HLG slider) from raw panel backlight code.
min_br = f32(min_nits / max_nits)
even = E.SubElement(config, 'evenDimmer', {'enabled': 'true'})
E.SubElement(even, 'transitionPoint').text = f'{min_br:.12g}'
bmap = E.SubElement(even, 'brightnessMapping')
for raw, nit, br in triplets:
    bp = E.SubElement(bmap, 'brightnessPoint')
    E.SubElement(bp, 'nits').text = f'{nit:.12g}'
    E.SubElement(bp, 'backlight').text = f'{raw:.12g}'
    E.SubElement(bp, 'brightness').text = f'{br:.12g}'
min_map = E.SubElement(even, 'luxToMinimumNitsMap')
for lx, mn in [(0.0, min_nits), (100000.0, min_nits)]:
    mp = E.SubElement(min_map, 'point')
    E.SubElement(mp, 'value').text = f'{lx:.12g}'
    E.SubElement(mp, 'nits').text = f'{mn:.12g}'

default_br = interp(bl_to_br, panel_code(float(lab.findtext('DefaultBrightness'))) / maximum)
E.SubElement(config, 'screenBrightnessDefault').text = f'{default_br:.12g}'

auto = E.SubElement(config, 'autoBrightness', {'enabled': 'true'})
E.SubElement(auto, 'brighteningLightDebounceMillis').text = lab.findtext('BrighenDebounceTime')
E.SubElement(auto, 'darkeningLightDebounceMillis').text = lab.findtext('DarkenDebounceTime')
port = E.SubElement(auto, 'luxToBrightnessMapping')
m = E.SubElement(port, 'map')
for lux, br in curve:
    p = E.SubElement(m, 'point')
    E.SubElement(p, 'first').text = f'{lux:.12g}'
    E.SubElement(p, 'second').text = f'{br:.12g}'
E.SubElement(port, 'mode').text = 'default'
E.SubElement(port, 'setting').text = 'normal'

# Port the stock HD217 piecewise ambient-light hysteresis (BrightenlinePoints / DarkenlinePoints)
# and short/long smoothing horizons from LABCConfig.
E.SubElement(config, 'ambientLightHorizonLong').text = '4000'
E.SubElement(config, 'ambientLightHorizonShort').text = '1500'
brighten_pts = points(lab, 'BrightenlinePoints')
darken_pts = points(lab, 'DarkenlinePoints')

def add_hysteresis(parent, tag):
    h = E.SubElement(parent, tag)
    bt = E.SubElement(h, 'brighteningThresholds')
    E.SubElement(bt, 'minimum').text = f'{brighten_pts[0][1]:.6g}'
    bp = E.SubElement(bt, 'brightnessThresholdPoints')
    for lux, delta in brighten_pts:
        pt = E.SubElement(bp, 'brightnessThresholdPoint')
        E.SubElement(pt, 'threshold').text = f'{lux:.6g}'
        pct = 0.0 if lux <= 0 else round(delta / lux * 100.0, 2)
        E.SubElement(pt, 'percentage').text = f'{pct:.6g}'
    dt = E.SubElement(h, 'darkeningThresholds')
    E.SubElement(dt, 'minimum').text = f'{darken_pts[0][1]:.6g}'
    dp = E.SubElement(dt, 'brightnessThresholdPoints')
    for lux, delta in darken_pts:
        pt = E.SubElement(dp, 'brightnessThresholdPoint')
        E.SubElement(pt, 'threshold').text = f'{lux:.6g}'
        pct = 0.0 if lux <= 0 else min(99.0, round(delta / lux * 100.0, 2))
        E.SubElement(pt, 'percentage').text = f'{pct:.6g}'

add_hysteresis(config, 'ambientBrightnessChangeThresholds')
add_hysteresis(config, 'ambientBrightnessChangeThresholdsIdle')

for key, value in [
    ('screenBrightnessRampFastDecrease', 0.70472443),
    ('screenBrightnessRampFastIncrease', 0.70472443),
    ('screenBrightnessRampSlowDecrease', 0.23228346),
    ('screenBrightnessRampSlowIncrease', 0.23228346),
]:
    E.SubElement(config, key).text = str(value)

sensor = E.SubElement(config, 'lightSensor')
E.SubElement(sensor, 'type').text = 'android.sensor.light'
E.SubElement(sensor, 'name').text = 'TCS3720ALSPRX Ambient Light Sensor Non-wakeup'

E.indent(config)
dest = out / 'display_id_4630947066336783251.xml'
E.ElementTree(config).write(dest, encoding='utf-8', xml_declaration=True)

overlay = root / 'device/honor/HNAAP/overlay/HonorFrameworkOverlay/res/values/brightness.xml'
r = E.Element('resources')
E.SubElement(r, 'bool', {'name': 'config_automatic_brightness_available'}).text = 'true'
E.SubElement(r, 'bool', {'name': 'config_evenDimmerEnabled'}).text = 'true'
for name in ['config_autoBrightnessLightSensorRate', 'config_autoBrightnessInitialLightSensorRate']:
    E.SubElement(r, 'integer', {'name': name}).text = lab.findtext('lightSensorRateMills')
E.SubElement(r, 'item', {'name': 'config_screenBrightnessSettingMinimumFloat', 'type': 'dimen', 'format': 'float'}).text = f'{min_br:.12g}'
E.SubElement(r, 'item', {'name': 'config_screenBrightnessSettingMaximumFloat', 'type': 'dimen', 'format': 'float'}).text = '1.0'
E.indent(r)
E.ElementTree(r).write(overlay, encoding='utf-8', xml_declaration=True)

report = {
    'panel': panel,
    'verified_physical_id': '4630947066336783251',
    'raw_panel_max': maximum,
    'max_nits': max_nits,
    'min_nits': min_nits,
    'triplets': len(triplets),
    'composed_knots': len(curve),
    'brightening_hysteresis_knots': len(brighten_pts),
    'darkening_hysteresis_knots': len(darken_pts),
    'ambient_horizon_short_ms': 1500,
    'ambient_horizon_long_ms': 4000,
    'even_dimmer_linear_nits_slider': True,
}
(root / 'artifacts/auto-brightness/port-manifest.json').write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n')
print('Generated stock brightness XML:', json.dumps(report))
