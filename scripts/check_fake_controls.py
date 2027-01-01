#!/usr/bin/env python3
"""门禁②：假控件扫描（A 段加固 + 批4扩：空内容钮/TODO()/空content槽/敬请期待类占位文案）。

拦（注释/字符串剥离后多行匹配，注释里写空 lambda 不算、真代码藏注释也逃不掉）：
- 空事件 lambda：onClick/onCheckedChange/onValueChange 及一切 onXxx = {}
  （含多行、含 { Unit }），clickable {} / clickable(...) {} 空体；
- enabled = false 字面量写死的控件（恒禁用即假控件）；
- 未标注 TODO/FIXME；占位文案（占位/TODO/待实现）无批次号。
占位合法形态（同处标注）：占位处注释 PLACEHOLDER(批N)，且同文件界面文案
Text("...批N...") 明示同一批次号；标注与文案批次号对不上也红。
上述任一形态若同处（同行或上一行）有 PLACEHOLDER(批N) 标注且同文件有
对应批N 界面文案，则放行——占位必须让用户在界面上看得见批次。
"""
import pathlib
import re
import sys

root = pathlib.Path(__file__).resolve().parent.parent
fail = []


def strip_comments(text, blank_strings=False):
    """剥离 // 与 /* */ 注释（保行号）；blank_strings 时字符串内容一并抹空。"""
    out = []
    i, n = 0, len(text)
    while i < n:
        if text.startswith("//", i):
            j = text.find("\n", i)
            j = n if j < 0 else j
            out.append(" " * (j - i))
            i = j
        elif text.startswith("/*", i):
            depth, j = 1, i + 2
            while j < n and depth:
                if text.startswith("/*", j):
                    depth += 1
                    j += 2
                elif text.startswith("*/", j):
                    depth -= 1
                    j += 2
                else:
                    j += 1
            out.append("".join(c if c == "\n" else " " for c in text[i:j]))
            i = j
        elif text.startswith('"""', i):
            j = text.find('"""', i + 3)
            j = n if j < 0 else j + 3
            seg = text[i:j]
            out.append(
                "".join(c if c == "\n" else " " for c in seg) if blank_strings else seg
            )
            i = j
        elif text[i] == '"':
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                elif text[j] == '"':
                    j += 1
                    break
                elif text[j] == "\n":
                    break
                else:
                    j += 1
            seg = text[i:j]
            out.append(" " * len(seg) if blank_strings else seg)
            i = j
        elif text[i] == "'":
            j = i + 1
            while j < n and text[j] not in "'\n":
                j += 2 if text[j] == "\\" else 1
            j = min(j + 1, n)
            out.append(text[i:j])
            i = j
        else:
            out.append(text[i])
            i += 1
    return "".join(out)


PLACEHOLDER_RE = re.compile(r"PLACEHOLDER\(\s*批\s*(\d+)\s*\)")

for f in sorted((root / "app/src/main/java").rglob("*.kt")):
    text = f.read_text()
    rel = str(f.relative_to(root))
    code = strip_comments(text, blank_strings=True)
    code_str = strip_comments(text)
    raw_lines = text.splitlines()

    # 界面文案中明示的批次号：Text("...批N...")（字符串保留版上查）
    visible_batches = set()
    for m in re.finditer(r'Text\(\s*"[^"]*?批\s*(\d+)', code_str):
        visible_batches.add(m.group(1))

    # PLACEHOLDER(批N) 标注位置（行号 -> 批次号），且须有对应界面文案
    annotations = {}
    for m in PLACEHOLDER_RE.finditer(text):
        line = text.count("\n", 0, m.start()) + 1
        annotations[line] = m.group(1)
        if m.group(1) not in visible_batches:
            fail.append(
                f"{rel}:{line} PLACEHOLDER(批{m.group(1)}) without visible "
                f'Text("...批{m.group(1)}...") hint in same file'
            )

    def exempt(line):
        """同行或上一行有批次标注、且该批次界面文案可见 -> 合法占位。"""
        for ln in (line, line - 1):
            batch = annotations.get(ln)
            if batch and batch in visible_batches:
                return True
        return False

    def line_of(pos):
        return code.count("\n", 0, pos) + 1

    patterns = [
        (r"\bon[A-Z]\w*\s*=\s*\{\s*(?:Unit\s*)?\}", "empty event lambda"),
        (r"\.clickable\s*(?:\([^()]*\))?\s*\{\s*(?:Unit\s*)?\}", "empty clickable"),
        (r"\benabled\s*=\s*false\b", "hardcoded enabled=false"),
        # 批4扩：空内容钮（有钮无文案/图标即假控件）、TODO() 调用、
        # 空 content 槽、恒禁用 clickable
        (r"\b(?:Button|IconButton|TextButton|FilledTonalButton|"
         r"OutlinedButton|FilledTonalIconButton|FilledIconButton)"
         r"\s*\((?:[^()]|\([^()]*\))*\)\s*\{\s*\}", "empty button content"),
        (r"\bTODO\s*\(", "TODO() call"),
        (r"\bcontent\s*=\s*\{\s*\}", "empty content slot"),
        (r"\.clickable\s*\(\s*enabled\s*=\s*false\b",
         "clickable hardcoded disabled"),
    ]
    for pattern, label in patterns:
        for m in re.finditer(pattern, code):
            line = line_of(m.start())
            if not exempt(line):
                fail.append(f"{rel}:{line} {label}: {m.group(0).strip()[:60]!r}")

    for i, line_text in enumerate(raw_lines, 1):
        if re.search(r"\b(TODO|FIXME)\b", line_text):
            # TODO(...) 函数调用同样算未实现；同行批次标注+可见文案才放行
            if not (PLACEHOLDER_RE.search(line_text) and exempt(i)):
                fail.append(f"{rel}:{i} unmarked TODO/FIXME")
    for m in re.finditer(
        r'Text\(\s*"[^"]*(占位|TODO|待实现|敬请期待|即将推出|功能开发中|暂未开放)[^"]*"',
        code_str,
    ):
        line = line_of(m.start())
        batch = re.search(r"批\s*(\d+)", m.group(0))
        if not (batch and exempt(line)):
            fail.append(f"{rel}:{line} placeholder text without batch label + annotation")

if fail:
    print("FAKE-CONTROL GATE FAIL:")
    for item in fail:
        print(" -", item)
    sys.exit(1)
print("fake-control gate ok")
