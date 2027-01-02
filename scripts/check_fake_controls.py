#!/usr/bin/env python3
"""门禁②：假控件扫描（批2假成功清零扩绕过形态）。

拦（注释/字符串剥离后多行匹配，注释里写空 lambda 不算）：
- 空事件 lambda：onClick/onCheckedChange/onValueChange 及一切 onXxx = {}
  （含多行、含 { Unit }、含 { if (false) ... }、含 { scope.launch {} }），
  方法引用空操作 ::noop/::empty/::doNothing；
- clickable 空体（平衡括号扫描，嵌套参数不逃逸）；
  唯一豁免：CanvasOverlay 拦截空白点击恰 2 处（计数锁，多一处即红）；
- enabled 恒假：enabled = false / (false) / !true，clickable(false)、
  clickable(enabled = false)；
- 空内容钮/空槽：Button 等空 content，label/leadingIcon/trailingIcon/
  icon = {} 空槽；BackHandler 空体；detectTapGestures 空体；
- 不可见可点面：alpha(0f)/size(0.dp) 与 clickable 同链；
- chevron 假 affordance：SettingsRow showChevron = true 无 onClick；
- 未标注 TODO/FIXME（大小写不敏感）；占位文案无批次号；
  strings.xml 占位文案同样拦。
批F 补强：
- 占位语义字符串扩到任意字符串字面量（不只 Text）：只弹提示的
  占位 handler（onClick = { notice("敬请期待") } 类）同样拦，
  合法形态仍须 PLACEHOLDER(批N) 标注 + 可见批次文案；
- 只读假开关计数锁：Switch/Checkbox onCheckedChange=null、
  RadioButton onClick=null 现 0 处，新增即红（只读展示开关须
  先登记理由改计数，防假开关冒充可操作；行点击切换的官方
  只读形态登记后放行）。乐观成功静态不可判（须知接口结果），
  登记局限不硬扫。
占位合法形态（同处标注）：占位处注释 PLACEHOLDER(批N)，且同文件界面文案
Text("...批N...") 明示同一批次号（死分支 if (false) 内的文案不算可见）。

--self-test：临时 fixture 逐形态验红、干净 fixture 验绿（preflight 调用）。
"""
import pathlib
import re
import sys
import tempfile

PLACEHOLDER_RE = re.compile(r"PLACEHOLDER\(\s*批\s*(\d+)\s*\)")
# 拦截空白点击豁免：文件 -> 恰好处数（多/少都红，防豁免扩散）
EMPTY_CLICKABLE_ALLOW = {"CanvasOverlay.kt": 2}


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


def balanced_span(text, start, open_ch, close_ch):
    """start 处 open_ch 的平衡区间 (start, end_exclusive)，无则 None。"""
    depth = 0
    for i in range(start, len(text)):
        if text[i] == open_ch:
            depth += 1
        elif text[i] == close_ch:
            depth -= 1
            if depth == 0:
                return (start, i + 1)
    return None


def scan(root):
    fail = []
    main_java = root / "app/src/main/java"
    for f in sorted(main_java.rglob("*.kt")):
        text = f.read_text()
        rel = str(f.relative_to(root))
        code = strip_comments(text, blank_strings=True)
        code_str = strip_comments(text)
        raw_lines = text.splitlines()

        # 界面文案批次号：死分支 if (false) { ... } 内的 Text 不算可见
        dead_spans = []
        for m in re.finditer(r"\bif\s*\(\s*false\s*\)\s*\{", code):
            span = balanced_span(code, m.end() - 1, "{", "}")
            if span:
                dead_spans.append(span)
        visible_batches = set()
        for m in re.finditer(r'Text\(\s*"[^"]*?批\s*(\d+)', code_str):
            if any(a <= m.start() < b for a, b in dead_spans):
                continue
            visible_batches.add(m.group(1))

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
            for ln in (line, line - 1):
                batch = annotations.get(ln)
                if batch and batch in visible_batches:
                    return True
            return False

        def line_of(pos):
            return code.count("\n", 0, pos) + 1

        patterns = [
            (r"\bon[A-Z]\w*\s*=\s*\{\s*(?:Unit\s*)?\}", "empty event lambda"),
            (r"\bon[A-Z]\w*\s*=\s*\{\s*if\s*\(\s*false\s*\)",
             "event lambda gated by if (false)"),
            (r"\bon[A-Z]\w*\s*=\s*\{\s*(?:\w+\.)?launch\s*\{\s*\}\s*\}",
             "event lambda with empty launch"),
            (r"\bon[A-Z]\w*\s*=\s*::\s*(?:noop|noOp|empty|doNothing)\b",
             "event bound to noop reference"),
            (r"\benabled\s*=\s*(?:false|\(\s*false\s*\)|!\s*true)(?![\w])",
             "hardcoded enabled=false"),
            (r"\b(?:Button|IconButton|TextButton|FilledTonalButton|"
             r"OutlinedButton|FilledTonalIconButton|FilledIconButton|"
             r"FilterChip|AssistChip|SuggestionChip|ElevatedFilterChip|"
             r"ElevatedAssistChip|InputChip)"
             r"\s*\((?:[^()]|\([^()]*\))*\)\s*\{\s*\}", "empty button content"),
            (r"\bTODO\s*\(", "TODO() call"),
            (r"\b(?:content|label|leadingIcon|trailingIcon|icon)"
             r"\s*=\s*\{\s*\}", "empty content/label/icon slot"),
            (r"\.clickable\s*\(\s*(?:enabled\s*=\s*)?(?:false|\(\s*false\s*\))",
             "clickable hardcoded disabled"),
            (r"\bBackHandler\s*(?:\([^()]*\))?\s*\{\s*\}",
             "empty BackHandler"),
            (r"\bdetectTapGestures\s*(?:\([^()]*\))?\s*\{\s*\}",
             "empty detectTapGestures"),
            (r"\bon[A-Z]\w*\s*=\s*\{\s*(?:Unit\s*)?;\s*\}",
             "event lambda with only semicolon/Unit"),
            (r"\benabled\s*=\s*false\s*\|\|\s*false\b",
             "hardcoded enabled=false||false"),
            (r"\bdetect(?:Horizontal|Vertical)?DragGestures"
             r"\s*(?:\([^()]*\))?\s*\{\s*\}",
             "empty drag gestures"),
            (r"\.alpha\(\s*0(?:\.0+)?f?\s*\)[^;{}]{0,240}?\.clickable\b",
             "invisible clickable (alpha 0)"),
            (r"\.clickable\b[^;{}]{0,240}?\.alpha\(\s*0(?:\.0+)?f?\s*\)",
             "invisible clickable (alpha 0)"),
            (r"\.size\(\s*0(?:\.0+)?\.dp\s*\)[^;{}]{0,240}?\.clickable\b",
             "zero-size clickable"),
        ]
        for pattern, label in patterns:
            for m in re.finditer(pattern, code):
                line = line_of(m.start())
                if not exempt(line):
                    fail.append(
                        f"{rel}:{line} {label}: {m.group(0).strip()[:60]!r}")

        # clickable 空体：平衡括号扫描（参数嵌套不逃逸）
        empty_clickable = 0
        for m in re.finditer(r"\.clickable\b", code):
            i = m.end()
            while i < len(code) and code[i] in " \t\r\n":
                i += 1
            if i < len(code) and code[i] == "(":
                span = balanced_span(code, i, "(", ")")
                if not span:
                    continue
                i = span[1]
                while i < len(code) and code[i] in " \t\r\n":
                    i += 1
            if i < len(code) and code[i] == "{":
                span = balanced_span(code, i, "{", "}")
                if span and code[span[0] + 1:span[1] - 1].strip() in ("", "Unit"):
                    empty_clickable += 1
                    line = line_of(m.start())
                    allowed = EMPTY_CLICKABLE_ALLOW.get(f.name, 0)
                    if empty_clickable > allowed and not exempt(line):
                        fail.append(
                            f"{rel}:{line} empty clickable body "
                            f"(allowance {allowed} in {f.name})")
        allowed = EMPTY_CLICKABLE_ALLOW.get(f.name, 0)
        if allowed and empty_clickable != allowed:
            fail.append(
                f"{rel}: empty clickable count {empty_clickable} != "
                f"registered allowance {allowed} (拦截空白点击计数锁)")

        # chevron 假 affordance：SettingsRow showChevron=true 须有 onClick
        for m in re.finditer(r"\bSettingsRow\s*\(", code):
            span = balanced_span(code, m.end() - 1, "(", ")")
            if not span:
                continue
            args = code[span[0]:span[1]]
            if re.search(r"\bshowChevron\s*=\s*true\b", args) and \
                    not re.search(r"\bonClick\s*=", args):
                fail.append(
                    f"{rel}:{line_of(m.start())} SettingsRow showChevron "
                    "without onClick (假 affordance)")

        for i, line_text in enumerate(raw_lines, 1):
            if re.search(r"\b(?i:todo|fixme)\b", line_text):
                if not (PLACEHOLDER_RE.search(line_text) and exempt(i)):
                    fail.append(f"{rel}:{i} unmarked TODO/FIXME")
        # 批F：占位语义字符串任意字面量（Text/notice/Toast 同拦，
        # 只弹提示占位 handler 不再漏网）；注释已剥离不误伤说明。
        for m in re.finditer(
            r'"[^"\n]*(占位|TODO|待实现|敬请期待|即将推出|功能开发中|暂未开放|施工中)[^"\n]*"',
            code_str,
        ):
            line = line_of(m.start())
            batch = re.search(r"批\s*(\d+)", m.group(0))
            if not (batch and exempt(line)):
                fail.append(
                    f"{rel}:{line} placeholder text without batch label + annotation")

        # 批F：只读假开关计数锁（现 0 处；新增须登记理由改计数）
        for pattern, label in (
            (r"\b(?:Switch|Checkbox)\s*\((?:[^()]|\([^()]*\))*?"
             r"\bonCheckedChange\s*=\s*null\b",
             "read-only Switch/Checkbox null handler (假开关计数锁 0)"),
            (r"\bRadioButton\s*\((?:[^()]|\([^()]*\))*?"
             r"\bonClick\s*=\s*null\b",
             "read-only RadioButton null handler (假开关计数锁 0)"),
        ):
            for m in re.finditer(pattern, code):
                line = line_of(m.start())
                if not exempt(line):
                    fail.append(f"{rel}:{line} {label}")

    # strings.xml 占位文案不许绕过
    res = root / "app/src/main/res"
    if res.exists():
        for f in sorted(res.glob("values*/strings.xml")):
            for i, line_text in enumerate(f.read_text().splitlines(), 1):
                if re.search(r"(占位|待实现|敬请期待|即将推出|功能开发中|暂未开放)",
                             line_text):
                    fail.append(
                        f"{f.relative_to(root)}:{i} placeholder text in strings.xml")
    return fail


SELF_TEST_CASES = {
    "empty lambda": "Button(onClick = {}) { Text(\"x\") }",
    "if false lambda": "Button(onClick = { if (false) go() }) { Text(\"x\") }",
    "empty launch": "Button(onClick = { scope.launch {} }) { Text(\"x\") }",
    "noop ref": "Button(onClick = ::noop) { Text(\"x\") }",
    "enabled paren false": "Button(onClick = { go() }, enabled = (false)) { Text(\"x\") }",
    "clickable positional false": "Box(Modifier.clickable(false) { go() })",
    "nested clickable empty": "Box(Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {})",
    "empty label slot": "FilterChip(selected = true, onClick = { go() }, label = {})",
    "empty BackHandler": "BackHandler {}",
    "empty tap gestures": "Box(Modifier.pointerInput(Unit) { detectTapGestures {} })",
    "alpha0 clickable": "Box(Modifier.alpha(0f).clickable { go() })",
    "chevron no click": "SettingsRow(title = \"x\", showChevron = true)",
    "lowercase todo": "// todo later\nText(\"x\")",
    "semicolon lambda": "Button(onClick = { ; }) { Text(\"x\") }",
    "unit semicolon lambda": "Button(onClick = { Unit; }) { Text(\"x\") }",
    "enabled false or false": "Button(onClick = { go() }, enabled = false || false) { Text(\"x\") }",
    "empty drag gestures": "Box(Modifier.pointerInput(Unit) { detectHorizontalDragGestures {} })",
    "notice-only placeholder": "Button(onClick = { notice(\"敬请期待\") }) { Text(\"x\") }",
    "read-only switch": "Switch(checked = on, onCheckedChange = null)",
    "read-only checkbox": "Checkbox(checked = on, onCheckedChange = null)",
    "read-only radio": "RadioButton(selected = on, onClick = null)",
    "dead branch placeholder": (
        "if (false) { Text(\"批9\") }\n"
        "// PLACEHOLDER(批9)\nButton(onClick = {}) { Text(\"x\") }"),
}
CLEAN_CASE = (
    "Button(onClick = { go() }) { Text(\"播放\") }\n"
    "SettingsRow(title = \"x\", showChevron = true, onClick = { go() })\n"
    "Switch(checked = on, onCheckedChange = { go() })\n"
)


def self_test():
    problems = []
    for name, body in SELF_TEST_CASES.items():
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            src = root / "app/src/main/java/com/example"
            src.mkdir(parents=True)
            (src / "Fixture.kt").write_text(
                "package com.example\nfun f() {\n" + body + "\n}\n")
            if not scan(root):
                problems.append(f"self-test RED miss: {name} not caught")
    with tempfile.TemporaryDirectory() as tmp:
        root = pathlib.Path(tmp)
        src = root / "app/src/main/java/com/example"
        src.mkdir(parents=True)
        (src / "Fixture.kt").write_text(
            "package com.example\nfun f() {\n" + CLEAN_CASE + "\n}\n")
        got = scan(root)
        if got:
            problems.append(f"self-test GREEN false positive: {got}")
    if problems:
        print("FAKE-CONTROL SELF-TEST FAIL:")
        for item in problems:
            print(" -", item)
        return 1
    print(f"fake-control self-test ok: {len(SELF_TEST_CASES)} bypass "
          "forms red, clean fixture green")
    return 0


def main():
    if "--self-test" in sys.argv:
        return self_test()
    root = pathlib.Path(__file__).resolve().parent.parent
    fail = scan(root)
    if fail:
        print("FAKE-CONTROL GATE FAIL:")
        for item in fail:
            print(" -", item)
        return 1
    print("fake-control gate ok")
    return 0


if __name__ == "__main__":
    sys.exit(main())
