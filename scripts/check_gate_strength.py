#!/usr/bin/env python3
"""门禁补强（手机版自查批F）：补 preflight 不编译/几何/命名色/
默认值/D-P 登记/token 使用的盲区（报告 2027-01-02 门禁盲区）。

1. 符号交叉扫描（替真编译的轻量版）：本机/CI preflight 环境无
   JDK 时真编译不可行（本地无 java，CI 编译在 preflight 之后），
   故静态交叉：① com.suiting.* import 的符号必须在 main 有定义
   （R 为生成类豁免）；② main+test 裸调用名必须在本仓有定义、
   被 import、或在外部白名单（stdlib/接收者作用域）登记——删函数
   残留引用（0.7.92 batch5LoginNotice 同包裸调用类）即未解析红；
   白名单过期（不再未解析）也红，防白名单腐烂；③ 未用 import
   红（委托 get/setValue 与 symbols 向量扩展属性文本不出现，豁免）。
   局限登记：成员调用 .name( 接收者未知不查；类型推断/重载/
   可见性不查——真编译仍靠 CI 单测步，preflight 只提前拦残留类。
2. 几何断言：轮播公式 token 锁 + 数值求值（400 宽内容 368→
   主卡 316/露邻 40，320→268/40，560→316，40→0）+ 批D 单测
   断言在场；队列抽屉 648-108=540/车机 420 公式 token 锁。
3. 命名色计数锁：Color.White/Black/DarkGray/Transparent 等命名色
   按 file+color+exact count 登记 contract.json namedColorExceptions，
   新增/减少/未登记文件即红（理由必填）；android.graphics.Color
   全限定透明系统栏 2 处单独计数锁。
4. 共享件默认值断言：参数化共享件签名默认值逐个锁车机原值
   （SongRow/SettingsRow/SearchBar/Menu/QueueSheet/EQ/状态件/
   LyricPage/WavySeekBar/Hero/Dialog 等），常量值同步锁。
5. D-P 全编号登记：代码/docs/scripts 引用的 D-P 编号必须在
   contract phoneDeviations 登记（孤儿引用红）；登记编号必须被
   代码/docs 引用（孤儿登记红）；D-P9 为历史空缺（从未登记，
   引用即红）。偏差数值抽查：登记文案关键数与合同常量一致。
6. token 使用补强：合同常量使用已由 check_contract 查（定义外
   引用>0 或 viaDefault）；此处补合同外顶层 const val（ui/phone
   两处）定义外引用>0，删光调用点即红。

--self-test：fixture 构造反例逐形态验红（删函数残留/未用 import/
命名色新增/D-P 孤儿/几何公式双扣）、干净 fixture 验绿。
"""
import json
import pathlib
import re
import sys
import tempfile


def _blank_keep_templates(seg):
    # 字符串置空但保留模板引用 ${...}/$name（真实代码引用，0.7.96 误报修复）
    out = []
    i, n = 0, len(seg)
    while i < n:
        if seg.startswith("${", i):
            depth, j = 1, i + 2
            while j < n and depth:
                if seg[j] == "{":
                    depth += 1
                elif seg[j] == "}":
                    depth -= 1
                j += 1
            out.append(seg[i:j])
            i = j
        elif seg[i] == "$" and i + 1 < n and (seg[i + 1].isalpha() or seg[i + 1] == "_"):
            j = i + 1
            while j < n and (seg[j].isalnum() or seg[j] == "_"):
                j += 1
            out.append(seg[i:j])
            i = j
        else:
            out.append("\n" if seg[i] == "\n" else " ")
            i += 1
    return "".join(out)


def strip_comments(text, blank_strings=False):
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
            out.append(_blank_keep_templates(seg) if blank_strings else seg)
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
            out.append(_blank_keep_templates(seg) if blank_strings else seg)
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


def definitions(code):
    """本仓定义名：fun（含扩展）/class/object/interface/typealias/
    val/var（含委托）/参数/循环变量/lambda 参数/枚举项。"""
    found = set()
    for pat in (
        r"\bfun\s+(?:<[^>]*>\s*)?(?:[\w.<>?,\s]+\.)?(\w+)\s*\(",
        r"\b(?:class|object|interface)\s+(\w+)",
        r"\btypealias\s+(\w+)",
        r"\b(?:val|var)\s+(\w+)\s*(?:[:=]|\bby\b)",
        r"[(,]\s*(?:val\s+|var\s+)?(\w+)\s*:",
        r"\bfor\s*\(\s*(\w+)\s+in\b",
    ):
        found.update(re.findall(pat, code))
    for m in re.finditer(r"\{\s*([\w\s,]+?)\s*->", code):
        found.update(x.strip() for x in m.group(1).split(",") if x.strip())
    for m in re.finditer(r"\benum\s+class\s+\w+[^{]*\{", code):
        i, depth, j = m.end(), 1, m.end()
        while j < len(code) and depth:
            if code[j] == "{":
                depth += 1
            elif code[j] == "}":
                depth -= 1
            j += 1
        body = code[i:j - 1].split(";")[0]
        chunks, cur, dep = [], "", 0
        for ch in body:
            if ch in "([{":
                dep += 1
            elif ch in ")]}":
                dep -= 1
            if ch == "," and dep == 0:
                chunks.append(cur)
                cur = ""
            else:
                cur += ch
        chunks.append(cur)
        for chunk in chunks:
            mm = re.search(r"^\s*(?:@\w+(?:\([^)]*\))?\s*)*(\w+)", chunk)
            if mm:
                found.add(mm.group(1))
    return found


# 外部裸调用白名单：kotlin 自动导入 / java 构造 / 接收者作用域
# （JsonObjectBuilder/DrawScope/Path/LazyListState 等 this 作用域内
# 裸调用，静态无接收者类型信息）。新外部裸调用须在此登记理由类；
# 条目不再未解析（过期）即红。删函数残留名不在表内必红。
EXTERNAL_CALLS = {
    # kotlin 自动导入 stdlib
    "listOf", "listOfNotNull", "emptyList", "emptyMap", "emptySet",
    "mapOf", "setOf", "arrayOf", "byteArrayOf", "intArrayOf",
    "longArrayOf", "maxOf", "minOf", "repeat", "require", "check",
    "buildString", "compareBy", "with", "synchronized", "Regex",
    "Triple", "StringBuilder", "ByteArray", "IntArray", "Array",
    "List", "String", "Thread", "Exception", "IllegalStateException",
    "Any", "Suppress", "OptIn", "sortedWith",
    # 接收者作用域裸调用
    "addProperty", "append", "arcTo", "cubicTo", "lineTo", "moveTo",
    "drawCircle", "drawPath", "awaitPointerEvent", "scrollToItem",
    "customItem", "putExtra", "close",
    "addSession", "removeSession", "setMediaNotificationProvider",
    "stopSelf",
}
KEYWORDS = {
    "if", "when", "for", "while", "catch", "return", "throw", "else",
    "try", "do", "super", "this", "init", "constructor", "get", "set",
    "val", "var", "in", "suspend", "object", "class", "fun", "is",
    "as", "out", "where", "by", "import", "package",
}
# 未用 import 豁免：委托运算符与 symbols 向量扩展属性（Filled.X
# 形态使用，导入名文本不出现）；其余文本零出现即真未用。
UNUSED_IMPORT_EXEMPT_NAMES = {"getValue", "setValue"}
UNUSED_IMPORT_EXEMPT_MARK = ".vectors."


def kt_files(root):
    return sorted((root / "app/src").rglob("*.kt"))


def scan_symbols(root):
    fail = []
    files = kt_files(root)
    code = {f: strip_comments(f.read_text(), blank_strings=True)
            for f in files}
    defined_all = set()
    defined_main = set()
    for f in files:
        defs = definitions(code[f])
        defined_all |= defs
        if "/main/" in str(f):
            defined_main |= defs
    unresolved = {}
    for f in files:
        rel = str(f.relative_to(root))
        imports = {}
        for m in re.finditer(
                r"(?m)^import\s+([\w.]+)(?:\s+as\s+(\w+))?", code[f]):
            imports[m.group(2) or m.group(1).split(".")[-1]] = m.group(1)
            # ① 本仓 import 符号须在 main 有定义（R 生成类豁免）
            if m.group(1).startswith("com.suiting."):
                name = m.group(1).split(".")[-1]
                if name != "R" and name not in defined_main:
                    fail.append(
                        f"{rel}: import {m.group(1)} has no definition "
                        "in main (deleted-symbol residue, batchF)")
        body = re.sub(r"(?m)^import\s+[^\n]*$", "", code[f])
        body = re.sub(r"(?m)^package\s+[^\n]*$", "", body)
        # ③ 未用 import
        for name, full in imports.items():
            if name in UNUSED_IMPORT_EXEMPT_NAMES or \
                    UNUSED_IMPORT_EXEMPT_MARK in full:
                continue
            if not re.search(rf"\b{re.escape(name)}\b", body):
                fail.append(
                    f"{rel}: unused import {full} (batchF lint residue)")
        # ② 裸调用未解析
        for m in re.finditer(r"(?<![\w.])(\w+)\s*\(", body):
            name = m.group(1)
            if name in KEYWORDS or name in defined_all or name in imports:
                continue
            unresolved.setdefault(name, rel)
    for name, rel in sorted(unresolved.items()):
        if name not in EXTERNAL_CALLS:
            fail.append(
                f"{rel}: unresolved bare call {name}( -- no definition "
                "in repo, not imported, not in EXTERNAL_CALLS "
                "(deleted-function residue class 0.7.92, batchF)")
    for name in sorted(EXTERNAL_CALLS - set(unresolved)):
        fail.append(
            f"EXTERNAL_CALLS stale entry {name} (no longer unresolved; "
            "remove it, batchF)")
    return fail


def carousel_width(content_dp, card=316, peek=40, gap=12):
    return max(0.0, min(float(card), content_dp - peek - gap))


def scan_geometry(root, contract):
    fail = []
    consts = contract["constants"]
    for name, value in (("PHONE_CAROUSEL_WIDTH_DP", 316),
                        ("PHONE_CAROUSEL_HEIGHT_DP", 240),
                        ("PHONE_CAROUSEL_PEEK_DP", 40),
                        ("PHONE_PAGE_MARGIN_DP", 16),
                        ("PHONE_QUEUE_SHEET_HEIGHT_DP", 648)):
        if consts.get(name) != value:
            fail.append(f"geometry constant {name}={consts.get(name)} "
                        f"!= ruled {value} (batchF)")
    home = strip_comments(
        (root / "app/src/main/java/com/suiting/car/ui/phone"
         / "PhoneHome.kt").read_text(), blank_strings=True)
    flat = " ".join(home.split())
    # 公式 token 锁：去双扣边距形态（H1），再加 -PAGE_MARGIN 即红
    formula = ("minOf( Contract.PHONE_CAROUSEL_WIDTH_DP.toFloat(), "
               "contentWidthDp - Contract.PHONE_CAROUSEL_PEEK_DP - 12f, "
               ").coerceAtLeast(0f)")
    if formula not in flat:
        fail.append("carousel width formula token changed "
                    "(H1 double-margin regression class, batchF)")
    if "contentWidthDp - phoneCarouselCardWidthDp(contentWidthDp) - 12f" \
            not in flat:
        fail.append("carousel peek formula token changed (batchF)")
    # 数值求值：400 设计宽内容 368（扣 16x2 边距）-> 316/露邻 40
    for content, want_card, want_peek in (
            (368, 316, 40), (320, 268, 40), (560, 316, 232), (40, 0, 28)):
        card = carousel_width(content)
        peek = content - card - 12
        if (card, peek) != (want_card, want_peek):
            fail.append(f"carousel geometry content={content} -> "
                        f"card={card} peek={peek} != "
                        f"{want_card}/{want_peek} (batchF)")
    test = (root / "app/src/test/java/com/suiting/car/ui/phone"
            / "PhoneAuditBatchDTest.kt").read_text()
    for token in ("assertEquals(316f, phoneCarouselCardWidthDp(content)",
                  "assertEquals(40f, phoneCarouselPeekDp(content)"):
        if token not in test:
            fail.append(f"carousel unit assert missing: {token} (batchF)")
    pane = strip_comments(
        (root / "app/src/main/java/com/suiting/car/ui"
         / "PlayerPane.kt").read_text(), blank_strings=True)
    pane_flat = " ".join(pane.split())
    if "(Contract.PHONE_QUEUE_SHEET_HEIGHT_DP - 108).dp" not in pane_flat \
            or "420.dp" not in pane_flat:
        fail.append("queue sheet height formula changed "
                    "(phone 648-108=540 / car 420, batchF)")
    if 648 - 108 != 540:
        fail.append("queue sheet arithmetic broken (batchF)")
    return fail


NAMED_COLOR_RE = re.compile(
    r"\bColor\.(White|Black|DarkGray|LightGray|Gray|Transparent|Red|"
    r"Green|Blue|Yellow|Cyan|Magenta|Unspecified)\b")


def scan_named_colors(root, contract):
    fail = []
    actual = {}
    for f in sorted((root / "app/src/main/java").rglob("*.kt")):
        code = strip_comments(f.read_text(), blank_strings=True)
        # android.graphics.Color.TRANSPARENT 全限定不进命名色表，
        # 下方单独计数锁（系统栏透明 2 处）
        code = code.replace("android.graphics.Color.TRANSPARENT", "")
        for m in NAMED_COLOR_RE.finditer(code):
            key = (f.name, m.group(1))
            actual[key] = actual.get(key, 0) + 1
    registered = {}
    for entry in contract.get("namedColorExceptions", []):
        key = (entry.get("file"), entry.get("color"))
        if key in registered:
            fail.append(f"namedColorExceptions duplicate {key} (batchF)")
        if not entry.get("reason"):
            fail.append(f"namedColorExceptions {key} needs reason (batchF)")
        registered[key] = entry.get("count")
    for key in sorted(set(actual) | set(registered)):
        if actual.get(key, 0) != registered.get(key, 0):
            fail.append(
                f"named color {key[0]} Color.{key[1]} count "
                f"{actual.get(key, 0)} != registered "
                f"{registered.get(key, 0)} (batchF count lock; "
                "new named color must register with reason)")
    shell = (root / "app/src/main/java/com/suiting/car/ui"
             / "Shell.kt").read_text()
    if shell.count("android.graphics.Color.TRANSPARENT") != 2:
        fail.append("android.graphics.Color.TRANSPARENT count != 2 "
                    "(status/nav bar transparent lock, batchF)")
    return fail


# 共享件默认值表：(文件, 函数, 签名内必须出现的默认值 token)
SHARED_DEFAULTS = [
    ("ContentCommon.kt", "SongRow", "phoneCompact: Boolean = false"),
    ("ContentCommon.kt", "SongRow", "showMore: Boolean = true"),
    ("ContentCommon.kt", "SongRow", "numberEmphasis: Boolean = false"),
    ("ContentCommon.kt", "LoadingState", "phoneLayout: Boolean = false"),
    ("ContentCommon.kt", "ErrorState", "phoneLayout: Boolean = false"),
    ("ContentCommon.kt", "EmptyState", "phoneLayout: Boolean = false"),
    ("ContentCommon.kt", "StateScaffold", "phoneLayout: Boolean = false"),
    ("SharedComponents.kt", "SettingsRow",
     "minHeightDp: Int = Contract.SETTINGS_ROW_MIN_HEIGHT_DP"),
    ("SharedComponents.kt", "SettingsRow", "showChevron: Boolean = false"),
    ("SharedComponents.kt", "SettingsSwitchRow",
     "minHeightDp: Int = Contract.SETTINGS_ROW_MIN_HEIGHT_DP"),
    ("SharedComponents.kt", "SettingsNavRow",
     "minHeightDp: Int = Contract.SETTINGS_ROW_MIN_HEIGHT_DP"),
    ("NotificationPermission.kt", "NotificationPermissionGuideCard",
     "minHeightDp: Int = Contract.SETTINGS_ROW_MIN_HEIGHT_DP"),
    ("CanvasOverlay.kt", "CanvasSearchBar",
     "heightDp: Int = Contract.SEARCH_BAR_HEIGHT_DP"),
    ("CanvasOverlay.kt", "CanvasSearchBar", "autoFocus: Boolean = false"),
    ("CanvasOverlay.kt", "CanvasDropdownMenu",
     "widthDp: Int = Contract.MENU_WIDTH_DP"),
    ("CanvasOverlay.kt", "AdaptiveBottomSheet", 'paneTitle: String = '),
    ("PlayerPane.kt", "QueueSheet", "phoneLayout: Boolean = false"),
    ("PlayerPane.kt", "WavySeekBar", "Contract.PLAYER_INNER_WIDTH_DP.dp"),
    ("SettingsPage.kt", "EqualizerSheet",
     "compactTrackHeightDp: Int = Contract.EQ_SHEET_TRACK_HEIGHT_DP"),
    ("SettingsPage.kt", "EqualizerPage", "compact: Boolean = false"),
    ("SettingsPage.kt", "EqualizerPage",
     "compactTrackHeightDp: Int = Contract.EQ_SHEET_TRACK_HEIGHT_DP"),
    ("SettingsPage.kt", "EqualizerPage", "phoneLayout: Boolean = false"),
    ("LyricPage.kt", "LyricPage", "showOffsetToolbar: Boolean = true"),
    ("LyricPage.kt", "LyricPage", "lineSeekEnabled: Boolean = true"),
    ("LyricPage.kt", "LyricPage", "phoneLayout: Boolean = false"),
    ("SharedComponents.kt", "HeroHeader",
     "heightDp: Int = Contract.HERO_HEIGHT_DP"),
    ("SharedComponents.kt", "HeroBar",
     "contentHeightDp: Int = Contract.SPLIT_BUTTON_HEIGHT_DP"),
    ("SharedComponents.kt", "CanvasMenuItem", "selected: Boolean = false"),
    ("SharedComponents.kt", "CanvasMenuItem", "enabled: Boolean = true"),
    ("SharedComponents.kt", "CanvasDialogScaffold",
     "confirmEnabled: Boolean = true"),
]
# 默认值所指车机原值（常量改值即红，防默认值 token 在但数值漂移）
CAR_ORIGINAL_VALUES = {
    "SETTINGS_ROW_MIN_HEIGHT_DP": 64,
    "SEARCH_BAR_HEIGHT_DP": 56,
    "MENU_WIDTH_DP": 300,
    "EQ_SHEET_TRACK_HEIGHT_DP": 240,
    "HERO_HEIGHT_DP": 252,
    "SPLIT_BUTTON_HEIGHT_DP": 56,
    "PLAYER_INNER_WIDTH_DP": 336,
}


def signature_of(code, fun):
    m = re.search(rf"\bfun\s+{re.escape(fun)}\s*\(", code)
    if not m:
        return None
    i, depth = m.end() - 1, 0
    for j in range(i, len(code)):
        if code[j] == "(":
            depth += 1
        elif code[j] == ")":
            depth -= 1
            if depth == 0:
                return " ".join(code[m.start():j + 1].split())
    return None


def scan_shared_defaults(root, contract):
    fail = []
    cache = {}
    for file_name, fun, token in SHARED_DEFAULTS:
        if file_name not in cache:
            path = next((root / "app/src/main/java").rglob(file_name), None)
            cache[file_name] = strip_comments(
                path.read_text(), blank_strings=False) if path else ""
        sig = signature_of(cache[file_name], fun)
        if sig is None:
            fail.append(f"shared {fun} definition missing in "
                        f"{file_name} (batchF defaults)")
        elif token not in sig:
            fail.append(f"shared {fun} default changed: {token!r} not "
                        f"in signature (car original must stay, batchF)")
    for name, value in CAR_ORIGINAL_VALUES.items():
        if contract["constants"].get(name) != value:
            fail.append(f"car original {name}="
                        f"{contract['constants'].get(name)} != {value} "
                        "(batchF defaults)")
    return fail


# 偏差数值抽查：D-P 编号 -> (登记文案须含子串, 合同常量=值)
DEVIATION_SPOT_CHECKS = {
    "D-P1": (["margin12", "height64", "corner32", "cover circle48"],
             {"PHONE_MINI_MARGIN_DP": 12, "PHONE_MINI_HEIGHT_DP": 64,
              "PHONE_MINI_COVER_DP": 48, "PHONE_MINI_PROGRESS_DP": 3}),
    "D-P2": (["316x240", "peek40"],
             {"PHONE_CAROUSEL_WIDTH_DP": 316,
              "PHONE_CAROUSEL_HEIGHT_DP": 240,
              "PHONE_CAROUSEL_PEEK_DP": 40}),
    "D-P3": (["cover312", "peek24", "spacing20"],
             {"PHONE_PLAYER_COVER_DP": 312,
              "PHONE_PLAYER_COVER_PEEK_DP": 24,
              "PHONE_PLAYER_COVER_SPACING_DP": 20}),
    "D-P11": (["single-column 6"], {}),
    "D-P13": (["threshold64"], {"PHONE_MINI_SWIPE_THRESHOLD_DP": 64}),
    "D-P14": (["h72", "corner20"], {"PHONE_MULTI_BAR_HEIGHT_DP": 72}),
}


def scan_deviations(root, contract):
    fail = []
    registered = {}
    for entry in contract.get("phoneDeviations", []):
        # 条目首部形如 "D-P1 ..." / "D-P2/D-P10 ..." / "D-P15 ..."
        head = entry.split(" ")[0]
        for m in re.finditer(r"D-P(\d+)", head):
            registered.setdefault(f"D-P{m.group(1)}", entry)
    referenced = set()
    sources = list((root / "app/src").rglob("*.kt")) + \
        list((root / "docs").glob("*.md")) + \
        list((root / "scripts").glob("*.py"))
    for f in sources:
        if f.name == "check_gate_strength.py":
            continue  # 本脚本内 D-P9/抽查表提及不算引用
        for m in re.finditer(r"\bD-P(\d+)\b", f.read_text()):
            referenced.add(f"D-P{m.group(1)}")
    for name in sorted(referenced - set(registered)):
        fail.append(f"{name} referenced but not registered in "
                    "phoneDeviations (orphan reference, batchF)")
    for name in sorted(set(registered) - referenced):
        fail.append(f"{name} registered but never referenced in "
                    "code/docs (orphan registration, batchF)")
    if "D-P9" in registered or "D-P9" in referenced:
        fail.append("D-P9 is a historical numbering gap, must stay "
                    "unregistered/unreferenced (batchF)")
    # 数值抽查：登记文案与合同常量一致（任一 D-P 条目含子串即可，
    # 因同编号多条登记分批追加）
    all_entries = contract.get("phoneDeviations", [])
    for name, (substrings, consts) in DEVIATION_SPOT_CHECKS.items():
        joined = " ".join(e for e in all_entries
                          if re.search(rf"\b{name}\b", e))
        for sub in substrings:
            if sub not in joined:
                fail.append(f"{name} registration missing {sub!r} "
                            "(deviation/code drift spot-check, batchF)")
        for const_name, value in consts.items():
            if contract["constants"].get(const_name) != value:
                fail.append(f"{name} spot-check {const_name}="
                            f"{contract['constants'].get(const_name)} "
                            f"!= registered {value} (batchF)")
    return fail


def scan_extra_consts(root):
    """合同外顶层 const val（ui/phone）定义外引用>0。"""
    fail = []
    phone_dir = root / "app/src/main/java/com/suiting/car/ui/phone"
    all_code = "\n".join(
        strip_comments(f.read_text(), blank_strings=True)
        for f in kt_files(root))
    for f in sorted(phone_dir.glob("*.kt")):
        code = strip_comments(f.read_text(), blank_strings=True)
        for m in re.finditer(r"(?m)^internal const val (\w+)", code):
            name = m.group(1)
            refs = len(re.findall(rf"\b{name}\b", all_code)) - 1
            if refs <= 0:
                fail.append(f"{name} defined but no call site outside "
                            "definition (token-use, batchF)")
    return fail


def scan(root):
    contract = json.loads((root / "docs/contract.json").read_text())
    fail = []
    fail += scan_symbols(root)
    fail += scan_geometry(root, contract)
    fail += scan_named_colors(root, contract)
    fail += scan_shared_defaults(root, contract)
    fail += scan_deviations(root, contract)
    fail += scan_extra_consts(root)
    if not any("audit-fix batchF" in d
               for d in contract.get("phoneDeviations", [])):
        fail.append("phoneDeviations must register audit-fix batchF")
    return fail


def _fixture(tmp, files):
    root = pathlib.Path(tmp)
    for rel, body in files.items():
        path = root / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(body)
    return root


def self_test():
    problems = []
    main = "app/src/main/java/com/suiting/car/ui/phone/A.kt"
    test = "app/src/test/java/com/suiting/car/ui/phone/ATest.kt"
    # 红1：删函数残留同包裸调用（0.7.92 类）
    with tempfile.TemporaryDirectory() as tmp:
        root = _fixture(tmp, {
            main: "package com.suiting.car.ui.phone\nfun alive() {}\n",
            test: "package com.suiting.car.ui.phone\n"
                  "fun t() { batch5LoginNotice(\"x\") }\n",
        })
        # 白名单过期项会一并红，只断言残留被抓
        if not any("batch5LoginNotice" in f for f in scan_symbols(root)):
            problems.append("self-test RED miss: deleted-function residue")
    # 红2：本仓 import 无定义 + 未用 import
    with tempfile.TemporaryDirectory() as tmp:
        root = _fixture(tmp, {
            main: "package com.suiting.car.ui.phone\n"
                  "import com.suiting.car.ui.GoneThing\n"
                  "import java.net.URLEncoder\nfun alive() {}\n",
        })
        got = scan_symbols(root)
        if not any("GoneThing" in f for f in got):
            problems.append("self-test RED miss: own import undefined")
        if not any("unused import" in f for f in got):
            problems.append("self-test RED miss: unused import")
    # 红3：命名色新增未登记
    with tempfile.TemporaryDirectory() as tmp:
        root = _fixture(tmp, {
            "app/src/main/java/com/suiting/car/ui/B.kt":
                "package com.suiting.car.ui\n"
                "val c = Color.Black\n",
            "app/src/main/java/com/suiting/car/ui/Shell.kt":
                "package com.suiting.car.ui\n",
        })
        got = scan_named_colors(root, {"namedColorExceptions": []})
        if not any("Color.Black" in f for f in got):
            problems.append("self-test RED miss: named color unregistered")
    # 红4：D-P 孤儿引用
    with tempfile.TemporaryDirectory() as tmp:
        root = _fixture(tmp, {
            main: "package com.suiting.car.ui.phone\n// D-P99 x\n",
        })
        (root / "docs").mkdir(exist_ok=True)
        (root / "scripts").mkdir(exist_ok=True)
        got = scan_deviations(root, {"phoneDeviations": [],
                                     "constants": {}})
        if not any("D-P99" in f for f in got):
            problems.append("self-test RED miss: D-P orphan reference")
    # 红5：几何双扣公式（H1 原形）数值即错：368-16-40-12=300 != 316
    if carousel_width(368 - 16) == 316:
        problems.append("self-test RED miss: geometry double-margin")
    if carousel_width(368) != 316 or 368 - carousel_width(368) - 12 != 40:
        problems.append("self-test GREEN miss: carousel 316/40")
    # 绿：干净 fixture（白名单过期红除外，只查无残留类失败）
    with tempfile.TemporaryDirectory() as tmp:
        root = _fixture(tmp, {
            main: "package com.suiting.car.ui.phone\n"
                  "fun alive() { listOf(1) }\n",
            test: "package com.suiting.car.ui.phone\n"
                  "fun t() { alive() }\n",
        })
        got = [f for f in scan_symbols(root) if "stale" not in f]
        if got:
            problems.append(f"self-test GREEN false positive: {got}")
    if problems:
        print("GATE-STRENGTH SELF-TEST FAIL:")
        for item in problems:
            print(" -", item)
        return 1
    print("gate-strength self-test ok: deleted-residue/import/"
          "named-color/D-P-orphan/geometry red, clean fixture green")
    return 0


def main():
    if "--self-test" in sys.argv:
        return self_test()
    root = pathlib.Path(__file__).resolve().parent.parent
    fail = scan(root)
    if fail:
        print("GATE-STRENGTH FAIL:")
        for item in fail:
            print(" -", item)
        return 1
    print("gate-strength ok: symbol cross-scan (own imports defined, "
          "bare calls resolved, no unused imports), carousel geometry "
          "316/40 + queue 540/420, named-color count lock, shared "
          "defaults = car originals, D-P registry complete/no orphans, "
          "extra const call sites")
    return 0


if __name__ == "__main__":
    sys.exit(main())
