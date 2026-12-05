"""Generate the native design token bindings."""
import argparse
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1]
t = json.loads((root / "design/tokens.json").read_text())
def name(k):
    first, *rest = k.split(".")
    return first + "".join(s[0].upper()+s[1:] for s in rest)
def cap(k):
    return k[0].upper()+k[1:]
swift = ["// Generated from design/tokens.json. Do not edit.", "import SwiftUI", "", "enum Tokens {"]
kt = ["// Generated from design/tokens.json. Do not edit.", "package com.skime.pro", "import androidx.compose.ui.graphics.Color", "import androidx.compose.ui.unit.dp", "import androidx.compose.ui.unit.sp", "", "object Tokens {"]
for k,(d,l) in t["colors"].items():
    swift.append(f"    static func {name(k)}(_ dark: Bool) -> Color {{ rgb(dark ? 0x{d[1:]} : 0x{l[1:]}) }}")
    kt.append(f"    fun {name(k)}(dark: Boolean) = Color(if (dark) 0xFF{d[1:]} else 0xFF{l[1:]})")
swift.append("    private static func rgb(_ n: UInt32) -> Color { Color(red: Double((n >> 16) & 255)/255, green: Double((n >> 8) & 255)/255, blue: Double(n & 255)/255) }")
for n in t["spacing"]:
    swift.append(f"    static let space{n}: CGFloat = {n}")
    kt.append(f"    val space{n} = {n}.dp")
for k,v in t["typography"].items():
    swift.append(f"    static let type{cap(k)}: CGFloat = {v[0]}")
    kt.append(f"    val type{cap(k)} = {v[0]}.sp")
def add(n, v, swift_type, kotlin=None):
    literal = json.dumps(v)
    swift.append(f"    static let {n}: {swift_type} = {literal}")
    kt.append(f"    val {n} = {literal if kotlin is None else kotlin}")
for k,v in t["typography"].items():
    add("line"+cap(k),v[1],"CGFloat",f"{v[1]}.sp")
for k,v in t["radius"].items():
    add("radius"+cap(k),v,"CGFloat",f"{v}.dp")
for k,v in t["layout"].items():
    add(k,v,"CGFloat",f"{v}.dp")
for k,v in t["motion"].items():
    if isinstance(v,list):
        add(k+"Response",v[0],"Double")
        add(k+"Damping",v[1],"Double")
    elif k=="pressScale":
        add(k,v,"Double")
    else:
        add(k+"Ms",v,"Int")
for k,v in t["haptics"].items():
    add("haptic"+cap(k),v,"String")
for k,v in t["elevation"].items():
    add(k,v,"Int" if k=="levels" else "Double")
for k,v in t["fonts"].items():
    add("font"+cap(k),v,"String")
parser = argparse.ArgumentParser()
parser.add_argument("--check", action="store_true")
args = parser.parse_args()
for path, lines in [(root/"ios/SkimePro/Tokens.swift",swift),(root/"android/app/src/main/java/com/skime/pro/Tokens.kt",kt)]:
    value = "\n".join(lines+["}",""])
    if args.check:
        if path.read_text() != value:
            raise SystemExit(f"Generated token drift: {path}")
    else:
        path.write_text(value)
