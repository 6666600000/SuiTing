#!/usr/bin/env python3
"""门禁①：合同数值 vs 代码常量，不一致退出 1。"""
import json, pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
contract = json.loads((root / "docs/contract.json").read_text())
kt_files = list((root / "app/src/main/java").rglob("*.kt"))
src = "\n".join(f.read_text() for f in kt_files)
fail = []
for name, value in contract["constants"].items():
    m = re.search(rf"const val {name}\s*=\s*(\d+)", src)
    if not m:
        fail.append(f"missing constant {name} (contract {value})")
    elif int(m.group(1)) != value:
        fail.append(f"{name}: code {m.group(1)} != contract {value}")
seed = contract["seedColor"].lstrip("#")
if seed not in src:
    fail.append(f"seed color {contract['seedColor']} not found in code")
for token in ("PaletteStyle.Fidelity", "SPEC_2021"):
    if token not in src:
        fail.append(f"theme token {token} not found")
if fail:
    print("CONTRACT GATE FAIL:"); [print(" -", f) for f in fail]; sys.exit(1)
print(f"contract gate ok: {len(contract['constants'])} constants + seed/style/spec")
