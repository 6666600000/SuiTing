#!/usr/bin/env python3
"""门禁②：假控件扫描。空 onClick / 未标注 TODO / 占位文案无标注 -> 退出 1。
占位合法形态：注释含 PLACEHOLDER(批N) 且同文件界面文案含「批」提示。"""
import pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
fail = []
for f in (root / "app/src/main/java").rglob("*.kt"):
    text = f.read_text()
    for i, line in enumerate(text.splitlines(), 1):
        if re.search(r"onClick\s*=\s*\{\s*\}", line):
            fail.append(f"{f.relative_to(root)}:{i} empty onClick")
        if "TODO" in line and "PLACEHOLDER" not in line:
            fail.append(f"{f.relative_to(root)}:{i} unmarked TODO")
        if re.search(r'Text\("(占位|TODO|待实现)"\)', line):
            fail.append(f"{f.relative_to(root)}:{i} placeholder text without batch label")
    if "PLACEHOLDER(" in text and "批" not in text:
        fail.append(f"{f.relative_to(root)} PLACEHOLDER without visible batch hint")
if fail:
    print("FAKE-CONTROL GATE FAIL:"); [print(" -", f) for f in fail]; sys.exit(1)
print("fake-control gate ok")
