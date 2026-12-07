#!/usr/bin/env python3
"""Port of Prayer.kt: prints shell vars for the emulator prayer-notification test.
Sets the test clock to maghrib-2min in the given timezone (today, that tz)."""
import math, sys, struct
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

lat, lon, tzname = float(sys.argv[1]), float(sys.argv[2]), sys.argv[3]

def rad(d): return math.radians(d)
def deg(r): return math.degrees(r)
def fixA(a):
    x = a % 360.0
    return x + 360.0 if x < 0 else x
def fixH(a):
    x = a % 24.0
    return x + 24.0 if x < 0 else x
def julian(y, m, d):
    if m <= 2: y, m = y - 1, m + 12
    a = math.floor(y / 100.0); b = 2 - a + math.floor(a / 4.0)
    return math.floor(365.25 * (y + 4716)) + math.floor(30.6001 * (m + 1)) + d + b - 1524.5
def sun(jd):
    D = jd - 2451545.0
    g = fixA(357.529 + 0.98560028 * D); q = fixA(280.459 + 0.98564736 * D)
    L = fixA(q + 1.915 * math.sin(rad(g)) + 0.020 * math.sin(rad(2 * g)))
    e = 23.439 - 0.00000036 * D
    ra = fixH(deg(math.atan2(math.cos(rad(e)) * math.sin(rad(L)), math.cos(rad(L)))) / 15.0)
    eqt = q / 15.0 - ra
    decl = deg(math.asin(math.sin(rad(e)) * math.sin(rad(L))))
    return decl, eqt
def mid(jd, t): return fixH(12 - sun(jd + t)[1])
def angle_time(jd, lat, angle, t, ccw):
    decl = sun(jd + t)[0]
    v = (-math.sin(rad(angle)) - math.sin(rad(decl)) * math.sin(rad(lat))) / (math.cos(rad(decl)) * math.cos(rad(lat)))
    h = deg(math.acos(v)) / 15.0
    return mid(jd, t) + (-h if ccw else h)

now_loc = datetime.now(ZoneInfo(tzname))
tz_hours = now_loc.utcoffset().total_seconds() / 3600.0
jd = julian(now_loc.year, now_loc.month, now_loc.day) - lon / (15.0 * 24.0)
t = 18 / 24.0
mag = 0.0
for _ in range(2):
    mag = angle_time(jd, lat, 0.833, t, False)
    t = mag / 24.0
mag += tz_hours - lon / 15.0  # local hour of maghrib
maghrib = now_loc.replace(hour=0, minute=0, second=0, microsecond=0) + timedelta(hours=mag)
start = maghrib - timedelta(minutes=2)
quran = maghrib + timedelta(minutes=2)
print(f"DATE_ARG={start.strftime('%m%d%H%M%Y.%S')}")
print(f"MAGHRIB={maghrib.strftime('%H:%M')}")
print(f"QURAN_MIN={quran.hour * 60 + quran.minute}")
print(f"CITY_LAT_BITS={struct.unpack('<q', struct.pack('<d', lat))[0]}")
print(f"CITY_LON_BITS={struct.unpack('<q', struct.pack('<d', lon))[0]}")
