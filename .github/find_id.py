"""Prints 'x y' for the centre of the element whose resource-id equals the given id.

Usage: find_id.py ui.xml ID [INDEX]
The app exposes its test tags as resource ids, so every field and button has a fixed name.
"""
import re
import sys
import xml.etree.ElementTree as ET

path, wanted = sys.argv[1], sys.argv[2]
index = int(sys.argv[3]) if len(sys.argv) > 3 else 0
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)

hits = []
for node in root.iter("node"):
    rid = node.get("resource-id") or ""
    if rid == wanted or rid.endswith(":id/" + wanted):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds") or "")
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            hits.append(f"{(x1 + x2) // 2} {(y1 + y2) // 2}")
if len(hits) > index:
    print(hits[index])
