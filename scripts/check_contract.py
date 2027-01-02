#!/usr/bin/env python3
"""门禁①：合同数值 vs 代码——查存在、查使用、查绕过（批2假成功清零扩）。

- 注释/字符串剥离后解析：注释里写常量、字符串里提名字都不算数。
- 每合同常量：Contract.kt 定义恰一处且数值相等（反向：Contract.kt 数值常量
  必须全在合同里）；除 Contract.kt 外至少一处真实引用，或在 contract.json
  viaDefault 登记（靠官方组件默认值实现，门禁核该组件确在用；登记过期也红）。
- 硬编码 dp 白名单扫描：<=36 的间距/图标档字面量须在
  hardcodedDpAllowedValues 内；更大或档外值须是 Contract 常量，或在
  hardcodedDpExceptions 按 file+value+exact count 登记（多一处/少一处都红，
  防登记过期与悄悄新增）。RoundedCornerShape 字面量圆角须在 shapeLadderDp 内。
- 种子色/Fidelity/SPEC_2021 精确赋值查：Contract/Theme/PlayerPrefs 三处
  默认值逐字比对合同，改默认值即红（不再是子串存在）。
- shapeLadderDp/deviations/scaling/insets 字段校验 + 与代码交叉核对。
- motion 令牌校验（B 段）：contract.json 六档数值须等于官方
  MotionScheme.expressive 表（脚本内真值表，改合同数值即红）；
  Theme 须挂 MaterialExpressiveTheme(motionScheme=MotionScheme.expressive())，
  全站六档规格各至少一处真实取用，禁自研 spring 数值令牌与
  SuiTingMotion 残留，Shell 换页须 AnimatedContent。
- registeredGaps 登记校验：非空唯一字符串列表（缺口明示登记，
  不许悄悄删登记假装已接）。
- 同步门控接线校验（B 段）：AccountHub refreshAll/refreshPlaylists
  须读 shouldSync(prefs.syncPlaylists, manual) 门控。
不一致退出 1。
"""
import collections
import json
import pathlib
import re
import sys

root = pathlib.Path(__file__).resolve().parent.parent
contract = json.loads((root / "docs/contract.json").read_text())
fail = []


def strip_comments(text, blank_strings=False):
    """剥离 // 与 /* */ 注释（保行号）；blank_strings 时字符串内容一并抹空。

    Kotlin 块注释可嵌套；字符串含转义与 ${} 模板（模板内代码按字符串抹掉，
    本门禁只查常量/尺寸字面量，不依赖模板内引用）。
    """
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
            # char 字面量，避免其中 // 或 /* 被误判为注释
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


kt_files = sorted((root / "app/src/main/java").rglob("*.kt"))
raw = {f: f.read_text() for f in kt_files}
code = {f: strip_comments(t, blank_strings=True) for f, t in raw.items()}  # 无注释无字符串
code_str = {f: strip_comments(t) for f, t in raw.items()}  # 无注释，保留字符串
rel = {f: str(f.relative_to(root)) for f in kt_files}
contract_kt = root / "app/src/main/java/com/suiting/car/ui/Contract.kt"

# --- 常量定义：恰一处、数值相等、双向覆盖 ---
defined = {}
for m in re.finditer(
        r"\bconst val ([A-Z][A-Z0-9_]*)\s*=\s*(\d+(?:\.\d+)?)f?\b",
        code[contract_kt]):
    name = m.group(1)
    value = float(m.group(2))
    value = int(value) if value == int(value) else value
    if name in defined:
        fail.append(f"duplicate constant definition {name} in Contract.kt")
    defined[name] = value
for name, value in contract["constants"].items():
    if name not in defined:
        fail.append(f"missing constant {name} (contract {value})")
    elif defined[name] != value:
        fail.append(f"{name}: code {defined[name]} != contract {value}")
for name in defined:
    if name not in contract["constants"]:
        fail.append(f"Contract.kt constant {name} not in contract.json (双向覆盖)")

# --- 常量使用：至少一引用，或 viaDefault 登记且组件确在用 ---
via_default = contract.get("viaDefault", {})
if not isinstance(via_default, dict):
    fail.append("viaDefault must be an object")
    via_default = {}
def _strip_dead_blocks(text):
    """剔除 if (false) { ... } 死分支：死代码里的引用不算使用。"""
    out = []
    i = 0
    for m in re.finditer(r"\bif\s*\(\s*false\s*\)\s*\{", text):
        if m.start() < i:
            continue
        depth, j = 1, m.end()
        while j < len(text) and depth:
            if text[j] == "{":
                depth += 1
            elif text[j] == "}":
                depth -= 1
            j += 1
        out.append(text[i:m.start()])
        i = j
    out.append(text[i:])
    return "".join(out)


def _strip_dead_private_funs(text):
    """剔除本文件内从未被引用的 private fun 体（批5 N9 守使用）：
    常量只在死函数里引用不算使用。近似：private fun 名在定义外
    零引用即整段剔除（平衡大括号）。"""
    out = text
    for m in list(re.finditer(
            r"\bprivate\s+(?:suspend\s+)?fun\s+(?:[\w<>?, ]+\.)?(\w+)\s*\(",
            text)):
        name = m.group(1)
        refs = len(re.findall(rf"\b{name}\b", text))
        if refs > 1:
            continue
        # 表达式体 private fun f() = ...：整行剔除
        line_end = text.find("\n", m.end())
        seg = text[m.end():line_end if line_end >= 0 else len(text)]
        if "=" in seg and "{" not in seg.split("=", 1)[0]:
            out = out.replace(
                text[m.start():line_end],
                " " * (line_end - m.start()), 1)
            continue
        brace = text.find("{", m.end())
        if brace < 0:
            continue
        depth, j = 1, brace + 1
        while j < len(text) and depth:
            if text[j] == "{":
                depth += 1
            elif text[j] == "}":
                depth -= 1
            j += 1
        out = out.replace(text[m.start():j], " " * (j - m.start()), 1)
    return out


def _live_code(f):
    # import 行不算使用；死分支/死 private fun 不算使用；
    # 丢弃引用 val _ = X 不算使用
    text = re.sub(r"(?m)^import\s+[^\n]*$", "", code[f])
    text = _strip_dead_blocks(text)
    text = _strip_dead_private_funs(text)
    text = re.sub(r"\bval\s+_\s*=\s*[\w.]+", "val _ = 0", text)
    return text


all_code = "\n".join(_live_code(f) for f in kt_files if f != contract_kt)
for name in contract["constants"]:
    refs = len(re.findall(rf"\b{name}\b", all_code))
    if refs:
        if name in via_default:
            fail.append(f"{name}: already referenced ({refs}x), stale viaDefault entry")
        continue
    entry = via_default.get(name)
    if not entry:
        fail.append(f"{name}: defined but never referenced and no viaDefault entry")
        continue
    component = entry.get("component", "")
    if not component or not entry.get("reason"):
        fail.append(f"{name}: viaDefault needs component + reason")
    elif not re.search(rf"\b{re.escape(component)}\s*\(", all_code):
        fail.append(f"{name}: viaDefault component {component} not used in code")
for name in via_default:
    if name not in contract["constants"]:
        fail.append(f"viaDefault entry {name} is not a contract constant")

# --- 硬编码 dp 白名单扫描 ---
allowed = contract.get("hardcodedDpAllowedValues")
if (
    not isinstance(allowed, list)
    or not allowed
    or any(not isinstance(v, (int, float)) or v > 36 for v in allowed)
    or not contract.get("hardcodedDpAllowedReason")
):
    fail.append("hardcodedDpAllowedValues must be non-empty numbers <=36 + reason")
    allowed = allowed if isinstance(allowed, list) else []
exceptions = contract.get("hardcodedDpExceptions", [])
expected = {}
for e in exceptions:
    key = (e.get("file"), e.get("value"))
    if key in expected or not e.get("reason") or not isinstance(e.get("count"), int):
        fail.append(f"bad/duplicate hardcodedDpExceptions entry {e}")
    expected[key] = e.get("count")
found = collections.Counter()
for f in kt_files:
    if f == contract_kt:
        continue
    # 表达式形态一并扫：32.dp / 32f.dp / Dp(32f) / Dp(32)
    for pattern in (r"(?<![\w.])(\d+(?:\.\d+)?)f?\.dp\b",
                    r"\bDp\(\s*(\d+(?:\.\d+)?)f?\s*\)"):
        for m in re.finditer(pattern, code[f]):
            value = float(m.group(1))
            value = int(value) if value == int(value) else value
            if value in allowed:
                continue
            found[(rel[f], value)] += 1
    # 两档相加凑大尺寸（16.dp + 16.dp）绕白名单：直接红，用常量
    for m in re.finditer(
            r"(\d+(?:\.\d+)?)\.dp\s*[+\-*/]\s*(\d+(?:\.\d+)?)(?:\.dp)?\b",
            code[f]):
        fail.append(
            f"{rel[f]}: dp arithmetic {m.group(0)!r} bypasses whitelist; "
            "use a Contract constant")
    # 括号表达式凑尺寸 (40-8).dp / (32).dp 同样绕白名单
    for m in re.finditer(r"\(\s*\d[\d\s+\-*/.]*\)\s*\.dp\b", code[f]):
        fail.append(
            f"{rel[f]}: parenthesized dp {m.group(0)!r} bypasses "
            "whitelist; use a Contract constant")
    # 数字 .sp 字面量全禁（A-21）：字号走 Contract 常量 .sp 引用
    for m in re.finditer(r"(?<![\w.])(\d+(?:\.\d+)?)f?\.sp\b", code[f]):
        fail.append(
            f"{rel[f]}: numeric {m.group(1)}.sp literal; "
            "use a Contract *_SP constant")
for key, count in sorted(found.items(), key=lambda kv: (kv[0][0], str(kv[0][1]))):
    if key not in expected:
        fail.append(
            f"hardcoded {key[1]}.dp x{count} in {key[0]}: use a Contract constant "
            "or register hardcodedDpExceptions"
        )
    elif expected[key] != count:
        fail.append(
            f"hardcoded {key[1]}.dp in {key[0]}: found x{count}, "
            f"registered x{expected[key]} (登记过期)"
        )
for key in expected:
    if key not in found:
        fail.append(f"stale hardcodedDpExceptions entry {key}: no longer in code")

# --- shapeLadderDp：与 SHAPE_* 常量一致、Theme 绑定、字面量圆角在阶梯内 ---
ladder = contract.get("shapeLadderDp")
shape_constants = {
    k: v for k, v in contract["constants"].items() if k.startswith("SHAPE_")
}
if ladder != sorted(set(shape_constants.values())):
    fail.append(
        f"shapeLadderDp {ladder} != sorted SHAPE_* constants "
        f"{sorted(set(shape_constants.values()))}"
    )
theme_kt = root / "app/src/main/java/com/suiting/car/ui/theme/Theme.kt"
shape_slots = {
    "extraSmall": "SHAPE_EXTRA_SMALL_DP",
    "small": "SHAPE_SMALL_DP",
    "medium": "SHAPE_MEDIUM_DP",
    "large": "SHAPE_LARGE_DP",
    "largeIncreased": "SHAPE_LARGE_INCREASED_DP",
    "extraLarge": "SHAPE_EXTRA_LARGE_DP",
    "extraLargeIncreased": "SHAPE_EXTRA_LARGE_INCREASED_DP",
    "extraExtraLarge": "SHAPE_EXTRA_EXTRA_LARGE_DP",
}
for slot, const_name in shape_slots.items():
    if not re.search(
        rf"\b{slot}\s*=\s*RoundedCornerShape\(\s*Contract\.{const_name}\.dp\s*,?\s*\)",
        code[theme_kt],
    ):
        fail.append(f"Theme Shapes.{slot} not bound to Contract.{const_name}")
for f in kt_files:
    for m in re.finditer(r"RoundedCornerShape\(([^()]*)\)", code[f]):
        args = m.group(1)
        for lit in re.finditer(r"(\d+(?:\.\d+)?)f?\.dp\b", args):
            if float(lit.group(1)) not in (ladder or []):
                fail.append(
                    f"{rel[f]}: RoundedCornerShape({lit.group(1)}.dp) "
                    "not in shapeLadderDp")
        pct = re.search(r"percent\s*=\s*(\d+)", args)
        if pct and pct.group(1) != "50":
            fail.append(
                f"{rel[f]}: RoundedCornerShape(percent={pct.group(1)}) "
                "bypasses shape ladder (only percent=50 full)")

for f in kt_files:
    for m in re.finditer(r"\bCornerSize\(([^()]*)\)", code[f]):
        for lit in re.finditer(r"(\d+(?:\.\d+)?)f?\.dp\b", m.group(1)):
            if float(lit.group(1)) not in (ladder or []):
                fail.append(
                    f"{rel[f]}: CornerSize({lit.group(1)}.dp) "
                    "not in shapeLadderDp")

# --- 种子色 / Fidelity / SPEC_2021 精确赋值 ---
seed = contract["seedColor"].lstrip("#").upper()
style, spec = contract["colorStyle"], contract["colorSpec"]
prefs_kt = root / "app/src/main/java/com/suiting/car/data/PlayerPrefs.kt"
exact_checks = [
    (contract_kt, rf'const val SEED_COLOR_HEX\s*=\s*"#{seed}"', "Contract SEED_COLOR_HEX"),
    (theme_kt, rf"seedColorArgb\s*:\s*Long\s*=\s*0xFF{seed}L", "Theme seedColorArgb default"),
    (theme_kt, rf'paletteStyleName\s*:\s*String\s*=\s*"{style}"', "Theme paletteStyleName default"),
    (theme_kt, rf'colorSpecName\s*:\s*String\s*=\s*"{spec}"', "Theme colorSpecName default"),
    (theme_kt, rf"else\s*->\s*PaletteStyle\.{style}\b", "Theme style fallback"),
    (theme_kt, rf"ColorSpec\.SpecVersion\.{spec}\b", "Theme spec fallback"),
    (prefs_kt, rf"getLong\(KEY_SEED_COLOR,\s*0xFF{seed}L\)", "PlayerPrefs seed default"),
    (prefs_kt, rf'getString\(KEY_PALETTE_STYLE,\s*null\)\s*\?:\s*"{style}"', "PlayerPrefs style default"),
    (prefs_kt, rf'getString\(KEY_COLOR_SPEC,\s*null\)\s*\?:\s*"{spec}"', "PlayerPrefs spec default"),
]
for path, pattern, label in exact_checks:
    if not re.search(pattern, code_str[path]):
        fail.append(f"{label}: exact assignment not found in {rel[path]} (pattern {pattern})")

# --- deviations / scaling / insets 字段校验 ---
deviations = contract.get("deviations")
if (
    not isinstance(deviations, list)
    or not deviations
    or any(not isinstance(d, str) or not d.strip() for d in deviations)
    or len(set(deviations)) != len(deviations)
):
    fail.append("deviations must be a non-empty list of unique non-empty strings")
else:
    for d in deviations:
        m = re.search(r"(\d+)dp", d)
        if m and "play button" in d and contract["constants"].get("PLAY_BUTTON_DP") != int(m.group(1)):
            fail.append(f"deviation '{d}' disagrees with PLAY_BUTTON_DP")
scaling = contract.get("scaling", "")
canvas = f"{contract['constants']['CANVAS_WIDTH_DP']}x{contract['constants']['CANVAS_HEIGHT_DP']}"
for token in (canvas, "density", "availableWidthPx / 1280", "safeDrawing"):
    if token not in scaling:
        fail.append(f"scaling field missing '{token}': {scaling!r}")
insets_field = contract.get("insets", "")
for token in ("WindowInsets.safeDrawing", "enableEdgeToEdge", canvas):
    if token not in insets_field:
        fail.append(f"insets field missing '{token}'")
shell_kt = root / "app/src/main/java/com/suiting/car/ui/Shell.kt"
if "WindowInsets.safeDrawing" not in code[shell_kt]:
    fail.append("Shell.kt does not use WindowInsets.safeDrawing (inset/dock避让未落地)")
# 密度缩放门禁（2027-01-01 截图变形根因）：density 必须由可用区宽/1280 推导，
# 禁回退设备真实 density 直铺（布局被拉宽、合同数值相对变小）。
if not re.search(r"availWidthPx\s*/\s*Contract\.CANVAS_WIDTH_DP", code[shell_kt]):
    fail.append("Shell.kt canvas density must be availWidthPx / Contract.CANVAS_WIDTH_DP (density scaling)")
if "Density(baseDensity.density" in code[shell_kt]:
    fail.append("Shell.kt must not use device density directly (direct layout stretches contract layout)")
# cleartext 回归门禁（0.7.4 不能播放根因）：原版全局明文，取流/封面 http CDN
# 域名不在白名单内，收窄即断播放。Manifest 必须 usesCleartextTraffic=true，
# 且不得存在 base-config cleartextTrafficPermitted=false 的 network config。
manifest = (root / "app/src/main/AndroidManifest.xml").read_text()
if 'android:usesCleartextTraffic="true"' not in manifest:
    fail.append("AndroidManifest must keep usesCleartextTraffic=true (original parity; narrowing broke playback in 0.7.4)")
for xml in (root / "app/src/main/res").rglob("*.xml"):
    if 'cleartextTrafficPermitted="false"' in xml.read_text():
        fail.append(f"{xml.relative_to(root)} forbids cleartext (breaks http play/cover CDN URLs)")
main_kt = root / "app/src/main/java/com/suiting/car/MainActivity.kt"
if not re.search(r"\benableEdgeToEdge\s*\(\s*\)", code[main_kt]):
    fail.append("MainActivity does not call enableEdgeToEdge() (inset 不会上报)")

# --- motion 令牌：官方 expressive 六档真值表 + 代码取用分轨 ---
OFFICIAL_EXPRESSIVE = {
    "spatial": {
        "fast": {"stiffness": 800, "dampingRatio": 0.6},
        "default": {"stiffness": 380, "dampingRatio": 0.8},
        "slow": {"stiffness": 200, "dampingRatio": 0.8},
    },
    "effects": {
        "fast": {"stiffness": 3800, "dampingRatio": 1.0},
        "default": {"stiffness": 1600, "dampingRatio": 1.0},
        "slow": {"stiffness": 800, "dampingRatio": 1.0},
    },
}
motion = contract.get("motion", {})
if motion.get("scheme") != "expressive":
    fail.append(f"motion.scheme must be 'expressive', got {motion.get('scheme')!r}")
for track, tiers in OFFICIAL_EXPRESSIVE.items():
    for tier, expected in tiers.items():
        got = motion.get(track, {}).get(tier)
        if got != expected:
            fail.append(
                f"motion.{track}.{tier} {got} != official expressive {expected}"
            )
if not motion.get("source") or not motion.get("tracks"):
    fail.append("motion needs source + tracks (分轨口径登记)")
theme_code = code[theme_kt]
if not re.search(r"\bMaterialExpressiveTheme\s*\(", theme_code):
    fail.append("Theme.kt does not use MaterialExpressiveTheme (动效未纠轨)")
if not re.search(r"MotionScheme\.expressive\s*\(\s*\)", theme_code) or not re.search(r"motionScheme\s*=", theme_code):
    fail.append("Theme.kt motionScheme is not MotionScheme.expressive()")
# slowEffects 登记未用不强迫取用（B27：门禁查使用不查凑数）
for spec in (
    "fastSpatialSpec", "defaultSpatialSpec", "slowSpatialSpec",
    "fastEffectsSpec", "defaultEffectsSpec",
):
    if not re.search(rf"\b{spec}\s*\(\s*\)", all_code):
        fail.append(f"motion spec {spec} never used (六规格须齐且真取用)")
if re.search(r"\bSuiTingMotion\b", all_code):
    fail.append("SuiTingMotion self-made motion tokens still present (须删)")
for f in kt_files:
    # spring 任意参数位自研数值都拦（stiffness/dampingRatio 非首参同样）
    for m in re.finditer(r"(?<![\w.])spring\s*\(([^()]*)\)", code[f]):
        if re.search(r"\b(?:stiffness|dampingRatio)\s*=", m.group(1)):
            fail.append(
                f"{rel[f]}: self-made spring({m.group(1).strip()[:40]}) "
                "token; take specs from MaterialTheme.motionScheme")
    # tween 字面时长 / infiniteRepeatable 自研动画：仅 Shell EqBars
    # 登记一处（deviations eq-bar），其余全红
    tween_sites = len(re.findall(r"\btween\s*\(", code[f]))
    repeat_sites = len(re.findall(r"\binfiniteRepeatable\s*\(", code[f]))
    if f.name == "Shell.kt":
        if tween_sites != 1 or repeat_sites != 1:
            fail.append(
                f"{rel[f]}: EqBars tween/infiniteRepeatable sites "
                f"{tween_sites}/{repeat_sites} != registered 1/1")
    if re.search(r"\bkeyframes\s*\{", code[f]):
        fail.append(
            f"{rel[f]}: self-made keyframes animation; "
            "take specs from MaterialTheme.motionScheme")
    if f.name != "Shell.kt" and (tween_sites or repeat_sites):
        fail.append(
            f"{rel[f]}: self-made tween/infiniteRepeatable animation; "
            "take specs from MaterialTheme.motionScheme")
if not re.search(r"\bAnimatedContent\s*\(", code[shell_kt]):
    fail.append("Shell.kt page transition is not AnimatedContent (换页无动画)")

# --- registeredGaps：缺口明示登记，不许空登记 ---
gaps = contract.get("registeredGaps")
if (
    not isinstance(gaps, list)
    or not gaps
    or any(not isinstance(g, str) or not g.strip() for g in gaps)
    or len(set(gaps)) != len(gaps)
):
    fail.append("registeredGaps must be a non-empty list of unique non-empty strings")

# --- 同步门控接线：refreshAll/refreshPlaylists 读开关 ---
hub_kt = root / "app/src/main/java/com/suiting/car/ui/AccountHub.kt"
hub_code = code[hub_kt]
for fn in ("refreshAll", "refreshPlaylists"):
    if not re.search(rf"suspend fun {fn}\(manual: Boolean = false\)", hub_code):
        fail.append(f"AccountHub.{fn} must take manual flag (同步门控)")
def _fun_body(text, name):
    m = re.search(rf"suspend fun {name}\b", text)
    if not m:
        return ""
    brace = text.find("{", m.end())
    if brace < 0:
        return ""
    depth, j = 1, brace + 1
    while j < len(text) and depth:
        if text[j] == "{":
            depth += 1
        elif text[j] == "}":
            depth -= 1
        j += 1
    return text[brace:j]


for fn in ("refreshAll", "refreshPlaylists"):
    if "shouldSync(prefs.syncPlaylists, manual)" not in _fun_body(hub_code, fn):
        fail.append(
            f"AccountHub.{fn} body does not gate on "
            "shouldSync(prefs.syncPlaylists, manual) (接线绑函数体)")

# --- componentSpecs / typography / spacing / shapeFull / material3 (C 段) ---
OFFICIAL_COMPONENT_SPECS = {
    "navigationRail": {"widthDp": 80, "indicatorDp": [56, 32]},
    "searchBar": {"heightDp": 56, "shape": "full"},
    "filterChip": {"heightDp": 32, "cornerDp": 8, "touchPlaceholderDp": 48},
    "buttonGroup": {"heightDp": 40, "connectedSpaceBetweenDp": 2},
    "splitButton": {"heightDp": 56},
    "buttonTiersDp": [32, 40, 48, 52, 56, 96, 136],  # 52=tonal大档(裁决C9)
    "primaryButtonHeightDp": 56,
    "touchTargetMinDp": 48,
    "iconButton": {"touchDp": 48, "largeDp": 56},
    "listItem": {
        "twoLineDp": 72,
        "segmentedOuterCornerDp": 16,
        "segmentedInnerCornerDp": 12,
        "segmentedGapDp": 2,
    },
    "card": {"cornerDp": 16, "playButtonDp": 48},
    "switch": {"widthDp": 52, "heightDp": 32},
    "slider": {"trackHeightDp": 16},
    "menu": {"cornerDp": 12, "rowHeightDp": 48, "widthDp": 300},
    "dialog": {"widthDp": 440, "cornerDp": 28},
    "bottomSheet": {
        "widthDp": 680,
        "cornerDp": 28,
        "dragHandleDp": [32, 4],
        "scrimAlpha": 0.32,
    },
    "icon": {"sizeDp": 24, "largeDp": 28},
    "playButtonDp": 80,  # 2027-01-01 更正：v14 首页 CSS 80，88 为误登记
    "sideButtonDp": 56,
    "splash": {
        "blobDp": 120, "iconDp": 64,
        
# 系统 splash 隐身（照 OneBox Neo，用户 2027-01-01 拍板）：
        # 透明图标 + 同 surface 底色，衔接自绘启动页只见一页。
        "systemSplash": {
            "mode": "hidden-transparent-icon (照 OneBox Neo, 用户 2027-01-01 拍板)",
            "animatedIcon": "@drawable/splash_icon_transparent",
            "background": "@color/window_background",
            "iconBackgroundColor": "@android:color/transparent",
            "windowBackgroundLight": "#F9F9FF",
            "windowBackgroundDark": "#10131A",
            "note": "系统页隐身衔接自绘启动页只见一页; 底色为默认种子 surface 锚点, 用户改种子/动态取色时系统页固定此值; 桌面图标不受影响",
        },
    },
    "cachePolicy": {
        "diskSongCache": "none (online streaming only, no fake GB tiers)",
        "coverMemoryCacheLimitMb": 32,
        "tempFiles": "cacheDir+externalCacheDir measured, codeCacheDir never deleted",
        "source": "批2假成功清零 D-H1改口径: 旧2/5/10GB上限无磁盘缓存写入者为假口径, 删除",
    },
    "libraryTile": {
        "iconDp": 44, "previewCoverDp": 52, "heightDp": 140, "cornerDp": 20,
        "source": "v15 .ptile 屏面实测 16+44+12+52+16=140（裁决C11，旧.tile死CSS 112/48作废）",
    },
    "gridTiers": {
        "discover": {"columns": 3, "coverHeightDp": 130},
        "radioAndGuest": {"columns": 3, "coverHeightDp": 140},
        "collected": {"columns": 3, "coverHeightDp": 150},
        "defaultBaseline": {"columns": 4, "coverHeightDp": 120},
        "source": "裁决C12 分档登记",
    },
    "semanticHooks": {
        "qrow": {"minHeightDp": 72, "thumbDp": 48},
        "emptywrap": {"iconBoxDp": 72, "iconDp": 36},
        "dic": {"iconDp": 24},
        "note": "裁决C4：无CSS定义语义钩子，尺寸以此为准；likebtn/playtoggle/tog为JS钩子，mrow/qhead/loadshape/dialog/dacts/foot同为语义钩子",
    },
    "hero": {
        "widthDp": 756, "heightDp": 252, "compactHeightDp": 220,
        "multiselectHeightDp": 200, "cornerDp": 28,
        "source": "裁决C6 pane内756宽四角28（pane 816-28-32=756），非通栏；艺人/专辑220、多选200屏面内联",
    },
    "pane": {
        "paddingDp": [24, 32, 24, 28], "gapDp": 16,
        "source": "v15 .pane padding:24px 32px 24px 28px;gap:16",
    },
    "settingsCard": {
        "cornerDp": 28, "paddingDp": 8, "rowMinHeightDp": 64,
        "iconBoxDp": 48,
        "source": "v15 .set-card c-low/28/padding8 + .srow min64/ic48（裁决C8）",
    },
    "accountCard": {
        "cornerDp": 28, "avatarDp": 64, "paddingDp": [20, 24],
        "source": "v15 .acct c-low/28/padding20-24/ava64 tertiaryContainer",
    },
    "herobar": {
        "overlapDp": 28, "paddingHorizontalDp": 24, "gapDp": 12,
        "source": "v15 .herobar margin-top:-28;padding:0 24px;gap:12",
    },
    "shapeUsage": {
        "largeCardDp": 28, "tileAndPlaylistCoverDp": 20, "cardDp": 16,
        "source": "裁决C8 大卡28/磁贴封面20/Card16",
    },
}
if contract.get("componentSpecs") != OFFICIAL_COMPONENT_SPECS:
    fail.append("componentSpecs != official/contract truth table (C segment)")
OFFICIAL_TYPOGRAPHY = {
    "headlineLarge": [32, 40],
    "headlineSmall": [24, 32],
    "titleLarge": [22, 28],
    "titleMedium": [16, 24],
    "bodyMedium": [14, 20],
    "labelLarge": [14, 20],
    "labelMedium": [12, 16],
}
typo = contract.get("typography", {})
for name, expected in OFFICIAL_TYPOGRAPHY.items():
    if typo.get(name) != expected:
        fail.append(f"typography.{name} {typo.get(name)} != {expected}")
if not typo.get("emphasized"):
    fail.append("typography.emphasized registration missing")
EXPECTED_SCENE_TYPE = {
    "heroTitle": [40, 800], "splashBrand": [36, 800],
    "lyricCurrent": [30, 800], "carouselTitle": [26, 800],
    "lyricLine": [21, 600], "carouselSmallTitle": [18, 800],
    "stateTitle": [20, 700], "quickTitle": [15, 700],
    "lyricTranslation": [15, 500], "quickSubtitle": [13, 400],
    "coverLabel": [11, 700], "paneHeadTitle": [32, 800],
}
scene = typo.get("sceneType", {})
for name, expected in EXPECTED_SCENE_TYPE.items():
    if scene.get(name) != expected:
        fail.append(f"typography.sceneType.{name} {scene.get(name)} != {expected} (裁决C7)")
if contract.get("railOwnership", {}).get("library") != ["云盘", "收藏", "账号"] \
        or contract.get("railOwnership", {}).get("keepPrevious") != ["歌词", "登录"]:
    fail.append("railOwnership registration wrong (裁决C14)")
for token in ("NOW PLAYING pill", "checkbox corner 6", "52dp tonal"):
    if not any(token in d for d in contract.get("deviations", [])):
        fail.append(f"deviations missing merged entry '{token}' (裁决C5/C8/C9)")
if "eqSheetHeightDp" in contract.get("componentSpecs", {}):
    fail.append("eqSheetHeightDp must be deleted (裁决C11, 无代码对应)")
if contract["constants"].get("LIBRARY_TILE_MIN_HEIGHT_DP") != 140 \
        or contract["constants"].get("LIBRARY_TILE_ICON_DP") != 44:
    fail.append("library tile constants must be ptile 140/44 (裁决C11)")
spacing = contract.get("spacing", {})
if spacing.get("playerPaddingDp") != {
    "top": 28, "end": 4, "bottom": 24, "start": 24,
}:
    fail.append(f"spacing.playerPaddingDp {spacing.get('playerPaddingDp')} != contract 28/4/24/24")
if spacing.get("panePaddingHorizontalDp") != 32:
    fail.append("spacing.panePaddingHorizontalDp != 32")
if spacing.get("panePaddingVerticalDp") != 24 \
        or spacing.get("paneGapDp") != 16:
    fail.append("spacing pane vertical/gap != 24/16 (批1 pane统一)")
if "CircleShape" not in contract.get("shapeFull", ""):
    fail.append("shapeFull must register CircleShape/percent=50")
if not re.search(r"\bCircleShape\b", all_code):
    fail.append("shapeFull: CircleShape not used in code")
mat = contract.get("material3", {})
if mat.get("composeBom") != "2026.11.01" or mat.get("material3") != "1.5.0":
    fail.append(f"material3 lock registration wrong: {mat}")
toml = (root / "gradle/libs.versions.toml").read_text()
if 'composeBom = "2026.11.01"' not in toml:
    fail.append("libs.versions.toml composeBom != contract 2026.11.01")


# 手势/刷新回归门禁（0.7.8）：下拉刷新须官方 PullToRefreshBox，
# 禁自研 nestedScroll 抢横滑；轮播须横滑手势；EQ 抽屉须紧凑轨高。
content_common = code_str[root / "app/src/main/java/com/suiting/car/ui/ContentCommon.kt"]
if "androidx.compose.material3.pulltorefresh.PullToRefreshBox" not in content_common:
    fail.append("pull refresh must use official material3 PullToRefreshBox")
if "NestedScrollConnection" in content_common:
    fail.append("custom NestedScrollConnection pull-refresh is banned (steals horizontal swipe)")
home_discover = code_str[root / "app/src/main/java/com/suiting/car/ui/HomeDiscover.kt"]
if "detectHorizontalDragGestures" not in home_discover or "carouselSwipeTarget" not in home_discover:
    fail.append("home carousel must keep horizontal swipe (carouselSwipeTarget)")
# 轮播槽位动画门禁（批2 N1/N2，替代 0.7.12 权重形变）：BoxWithConstraints
# + 每卡 Animatable x/width 向 carouselSlot 目标形变，width 钳制 ≥0；
# 旧权重/padding 动画与 carouselSafe* 禁用词不得残留。
if "carouselSlot" not in home_discover \
        or "BoxWithConstraints" not in home_discover \
        or "Animatable" not in home_discover \
        or "carouselClampWidthDp(" not in home_discover \
        or "defaultSpatialSpec" not in home_discover:
    fail.append("home carousel must use slot animation (carouselSlot + BoxWithConstraints + Animatable + clamp)")
# 0.7.27 单一进度门禁：全卡槽位由同一 progressAnim 经
# carouselDragSlot 导出；每卡独立 Animatable（anims 列表/
# xAnim/widthAnim）已删，残留即红（重叠重影根因）。
if "progressAnim" not in home_discover \
        or "displayProgressState" not in home_discover:
    fail.append("home carousel must use single-progress slot interpolation (progressAnim + carouselDragSlot)")
# 0.7.29 形变动画门禁：进度弹簧 slowSpatial + 过冲外推
# （lerp 不钳 0..1）+ 圆角随进度插值，钳制回退即红。
# 0.7.31 标题 B 方案：字号固定不插值，55% 淡入+上移、
# 副题 65% 跟进；字号插值函数残留即红。
if "slowSpatialSpec()" not in home_discover \
        or "fun carouselCornerDp(" not in home_discover \
        or "fun carouselTitleAlpha(" not in home_discover \
        or "fun carouselSubtitleAlpha(" not in home_discover \
        or "carouselTitleFontSp" in home_discover \
        or "val p = progress.coerceIn(0f, 1f)" in home_discover:
    fail.append("home carousel morph/title regressed (slowSpatial + overshoot + B title fade)")
for banned in ("carouselTargetWeight", "carouselSafeWeight",
               "carouselSafeGapDp", "carouselCardWeight",
               "xAnim", "widthAnim", "dragSettleToken"):
    if banned in home_discover:
        fail.append(f"home carousel legacy weight morph token {banned} (批2槽位动画已删)")
player_pane = code_str[root / "app/src/main/java/com/suiting/car/ui/PlayerPane.kt"]
if "coverPagerSettleDone" not in player_pane or "detectHorizontalDragGestures" not in player_pane:
    fail.append("cover settle must finish on page crossing, slop counted in drag")
if "value.coerceIn(" in player_pane and "pagePxNow" in player_pane.split("value.coerceIn(")[1][:80]:
    fail.append("cover settle clamp freeze must not return (batch3 jank)")
if "coverPagerDragOffset" not in player_pane:
    fail.append("cover switch must page (B 横向分页), no blank underlay")
settings_page = code_str[root / "app/src/main/java/com/suiting/car/ui/SettingsPage.kt"]
if "EQ_SHEET_TRACK_HEIGHT_DP" not in settings_page or "compact = true" not in settings_page:
    fail.append("equalizer sheet must use compact layout with EQ_SHEET_TRACK_HEIGHT_DP")


# 批0功能bug门禁：dp/px单位、队列稳定key、overlay模态、IME inset。
settings_code = code[root / "app/src/main/java/com/suiting/car/ui/SettingsPage.kt"]
if "eqThumbOffsetDp(trackHeightDp, displayFraction)" not in settings_code \
        or ".dp.roundToPx()" not in settings_code:
    fail.append("EQ thumb offset must convert dp->px via roundToPx (dp当px回归)")
content_common_code = code[root / "app/src/main/java/com/suiting/car/ui/ContentCommon.kt"]
if "startY = 80f" in content_common_code or "80.dp.toPx()" in content_common_code \
        or "transparentFraction" not in content_common_code \
        or "(maxHeight * (1f - transparentFraction)).toPx()" not in content_common_code:
    fail.append("HeroScrim must parameterize start by height fraction (A-11, fixed 80dp banned)")
for f in kt_files:
    if "_$index" in code_str[f] and "key" in code_str[f]:
        fail.append(f"{rel[f]}: list key contains index (_$index), use stable key")
player_pane_code = code[root / "app/src/main/java/com/suiting/car/ui/PlayerPane.kt"]
if "queueEntryKey(" not in player_pane_code or "queueEntryIds" not in player_pane_code:
    fail.append("queue list must key by queueEntryKey(song, queueEntryIds)")
engine_code = code[root / "app/src/main/java/com/suiting/car/player/PlayerEngine.kt"]
if engine_code.count("queueEntryIds") < 6:
    fail.append("PlayerEngine must maintain queueEntryIds at every queue mutation")
overlay_code = code[root / "app/src/main/java/com/suiting/car/ui/CanvasOverlay.kt"]
if "BackHandler(enabled = state.entries.isNotEmpty())" not in overlay_code:
    fail.append("overlay host must BackHandler-close top entry")
if overlay_code.count("semantics { dialog() }") < 2:
    fail.append("overlay sheet+dialog must carry dialog() modal semantics")
if overlay_code.count("indication = null") < 2:
    fail.append("overlay content must consume blank clicks (no scrim/underlay passthrough)")
shell_code = code[shell_kt]
if not any("appearance-change mockup rule" in g for g in contract.get("registeredGaps", [])):
    fail.append("appearance-change mockup rule registration missing (外观改动先出图)")
if "WindowInsets.ime" not in shell_code or "availHeightPx / Contract.CANVAS_HEIGHT_DP" not in shell_code:
    fail.append("CarCanvas must deduct IME inset and cap density by height (IME裁切回归)")

# 批1 形态断言：共享件唯一实现 + 旧自绘件禁用词 + pane/rail/herobar
# 接线。防同类偏差再生（反复查证批4扩门禁提前到批1共享件）。
shared_kt = root / "app/src/main/java/com/suiting/car/ui/SharedComponents.kt"
if shared_kt not in code:
    fail.append("SharedComponents.kt missing (批1共享件落点)")
else:
    shared_code = code[shared_kt]
    for fn in (
        "SettingsCard", "SettingsRow", "SettingsSwitchRow",
        "SettingsNavRow", "AccountCard", "ToolButton",
        "TonalLargeButton", "HeroTonalButton", "HeroIconButton",
        "SplitPlayButton", "HeroHeader", "HeroBar", "CanvasMenuItem",
        "QualityMenuItems", "CanvasDialogScaffold", "ConfirmDialog",
        "panePadding", "paneContentPadding",
    ):
        defs = [
            rel[f] for f in kt_files
            if re.search(rf"\bfun (?:Modifier\.)?{fn}\s*\(", code[f])
        ]
        if defs != [rel[shared_kt]]:
            fail.append(
                f"shared component {fn} must be defined once in "
                f"SharedComponents.kt, found {defs}"
            )
    # herobar 布局高必须 = 内容高−28（0.7.67 −44 按钮被列表盖住裁切）
    if "(contentHeightDp - 28).dp" not in shared_code or "(contentHeightDp - 44)" in shared_code:
        fail.append("HeroBar layout height must be contentHeightDp-28")
    # HeroBar Row 必须 requiredHeight(内容高)，否则 Box 28dp 约束压扁按钮（0.7.68）
    if "requiredHeight(contentHeightDp.dp)" not in shared_code:
        fail.append("HeroBar Row must requiredHeight(contentHeightDp.dp)")
    # tonal/toolbtn disabled 容器恒全底色（默认 12% 压 hero 近透明跳灰 0.7.69）
    if shared_code.count("disabledContainerColor") < 3:
        fail.append("tonal buttons must set disabledContainerColor full")
    # 多选不按数据禁用（加载期透明、到齐跳灰）
    for f in kt_files:
        fcode = strip_comments(f.read_text(encoding="utf-8"))
        if "enabled = playablePool.isNotEmpty()" in fcode or \
                "enabled = hotSongs.isNotEmpty()" in fcode:
            fail.append(f"{f.name}: 多选不得按数据 enabled 门控")
    for token in (
        "surfaceContainerLow", "SHAPE_EXTRA_LARGE_DP",
        "SETTINGS_ROW_MIN_HEIGHT_DP", "ACCOUNT_AVATAR_DP",
        "TONAL_LARGE_BUTTON_HEIGHT_DP", "SplitButtonLayout",
        "MENU_ROW_HEIGHT_DP", "TOUCH_TARGET_MIN_DP",
    ):
        if token not in shared_code:
            fail.append(f"SharedComponents.kt missing form token {token}")
# 旧件禁用词：定义与调用都不得残留（注释已剥离，不误伤说明文字）
for banned in ("CanvasDropdownMenuItem", "SectionLabel"):
    for f in kt_files:
        if re.search(rf"\b{banned}\b", code[f]):
            fail.append(f"{rel[f]}: banned legacy component {banned} (批1已删)")
# 官方原语只许在共享件/宿主出现：菜单行、分割钮、弹窗宿主
for primitive, allowed_file in (
    ("DropdownMenuItem", "SharedComponents.kt"),
    ("SplitButtonLayout", "SharedComponents.kt"),
    ("DropdownMenu", "CanvasOverlay.kt"),
):
    for f in kt_files:
        if f.name == allowed_file:
            continue
        if re.search(rf"\b{primitive}\s*\(", code[f]):
            fail.append(
                f"{rel[f]}: {primitive} outside {allowed_file} "
                "(共享件唯一实现)"
            )
# pane padding/gap 统一：页面不得自填 32 全边或 gap20（N6）
for f in kt_files:
    if re.search(r"\.padding\(32\.dp\)", code[f]):
        fail.append(f"{rel[f]}: .padding(32.dp) pane自填 (用 panePadding)")
    if re.search(r"verticalArrangement\s*=\s*Arrangement\.spacedBy\(20\.dp\)", code[f]):
        fail.append(f"{rel[f]}: vertical spacedBy(20.dp) pane gap自填 (合同16)")
# rail 选中保持+滑移+语义（高12/裁决C14）
for token in ("railOwner(", "indicatorOffsetPx", "selectable(", "Role.Tab"):
    if token not in shell_code:
        fail.append(f"Shell.kt rail missing {token} (选中保持/滑移/语义)")
if "currentRoute == null" in shell_code and "selected = destination" in shell_code:
    fail.append("Shell.kt rail selected must not extinguish on subpages")
# herobar 多选/详情同构：底部悬浮批量栏禁用词
for f in kt_files:
    if "播放所选" in code_str[f]:
        fail.append(f"{rel[f]}: multiselect bottom bar label 播放所选 (M15 herobar)")



# 批2 形态断言：逐屏新形态 token + 旧形态禁用词（H3/H4/H5/H7/H8/H9/H10）。
_ui = root / "app/src/main/java/com/suiting/car/ui"
def _src(name):
    # 剥注释版（保留字符串）：注释里的 token 不算数（批2 N9）
    return code_str[_ui / name]
def _code(name):
    return code[_ui / name]
# H3 资料库 ptile + quick + 游客 3 列 140
_lib = _src("LibraryPage.kt")
for token in ("LIBRARY_TILE_PREVIEW_DP", "LIBRARY_TILE_SUBTITLE_FONT_SP",
              "QuickEntryCard", "RADIO_GUEST_COVER_HEIGHT_DP",
              "chunked(2)", "chunked(3)"):
    if token not in _lib:
        fail.append(f"batch2 H3 LibraryPage missing {token}")
if "chunked(3).forEach { rowTiles" in _lib or ".size(36.dp)" in _lib:
    fail.append("batch2 H3 legacy 3-col tile / 36dp preview still present")
# H4 发现标签换行流式（2027-01-02 用户改，旧单行横滑定位作废）+ 删排行榜钮/重复 secrow + 页签 14/700
for token in ("FlowRow(", "entries.forEach"):
    if token not in home_discover:
        fail.append(f"batch2 H4 discover missing {token}")
if "TagChipRow" in home_discover or 'SectionTitle("编辑精选")' in home_discover:
    fail.append("batch2 H4 legacy TagChipRow / duplicate 编辑精选 secrow present")
if 'Text("排行榜", style' in home_discover:
    fail.append("batch2 H4 discover head rank button must be deleted (home quick kept)")
_cc = _src("ContentCommon.kt")
if "labelLarge" not in _cc.split("fun ConnectedTabGroup")[1]:
    fail.append("batch2 H4 ConnectedTabGroup label must be labelLarge 14/700")
# H5 电台 FeatCard + 3 列 140，旧 FM 纵排宽卡禁用
_detail = _src("DetailPages.kt")
for token in ("FeatCard", "RADIO_GUEST_COVER_HEIGHT_DP", "chunked(3)",
              "开始收听", "recommended.firstOrNull()?.artworkUrl"):
    if token not in _detail:
        fail.append(f"batch2 H5 radio missing {token}")
if "160.dp" in _detail or "FeaturedWideCard" in home_discover:
    fail.append("batch2 H5 legacy FM 160 wide card / FeaturedWideCard present")
_shared = _src("SharedComponents.kt")
for fn in ("QuickEntryCard", "FeatCard"):
    defs = [rel[f] for f in kt_files
            if re.search(rf"\bfun {fn}\s*\(", code[f])]
    if defs != ["app/src/main/java/com/suiting/car/ui/SharedComponents.kt"]:
        fail.append(f"batch2 shared {fn} must be defined once in SharedComponents, found {defs}")
# H7 搜索：删标题/tonal 搜索钮/mic 内置/热搜 chip/单 LazyColumn/历史无单删
_search = _src("SearchPage.kt")
for token in ("onVoiceClick", "TrendingUp", "tertiaryContainer",
              "hotKeywords", "FilledTonalButton"):
    if token not in _search:
        fail.append(f"batch2 H7 search missing {token}")
if 'paneTitleStyle()' in _search or "historyStore.remove" in _search:
    fail.append("batch2 H7 legacy search title / history single-delete present")
_overlay = _src("CanvasOverlay.kt")
if "onVoiceClick" not in _overlay or "Filled.Mic" not in _overlay:
    fail.append("batch2 H7 CanvasSearchBar must support onVoiceClick mic48")
# H8 云盘 PaneHead
_scaffold = _src("SongListScaffold.kt")
for token in ("SongListHeaderMode", "PaneHead", "CLOUD_SEARCH_BAR_WIDTH_DP"):
    if token not in _scaffold:
        fail.append(f"batch2 H8 SongListScaffold missing {token}")
if "SongListHeaderMode.PaneHead" not in _lib:
    fail.append("batch2 H8 cloud page must use PaneHead headerMode")
# H9 收藏 3 列 150 单网格 + 卡右上菜单删除，旧下挂 TextButton/PlaylistGrid 禁用
for token in ("COLLECTED_COVER_HEIGHT_DP", "subtitleOverride",
              "deleteLabel", "已收藏", "自建"):
    if token not in _lib:
        fail.append(f"batch2 H9 collected missing {token}")
if "PlaylistGrid" in _lib or 'subtitle = "自建' in _lib:
    fail.append("batch2 H9 legacy PlaylistGrid / head subtitle present")
if "Filled.MoreVert" not in _cc or "scrim" not in _cc:
    fail.append("batch2 H9 PlaylistCard overflow scrim button missing")
# H10 排行榜单屏三榜 + 更多榜单二级页 + showMore=false
for token in ("更多榜单", "showMore = false", "飙升", "热歌", "新歌",
              "ConnectedTabGroup"):
    if token not in _detail:
        fail.append(f"batch2 H10 rank missing {token}")
if "showMore: Boolean = true" not in _cc:
    fail.append("batch2 H10 SongRow showMore param missing")
# 批2 登记项齐全（registeredGaps 不许悄悄删）
for token in ("discover tab group full-width", "radio section rows retained",
              "personal FM feat cover", "cloud pane-head has no play-all",
              "collected delete entry", "rank more-ranks",
              "search history single-item delete", "carousel degenerate"):
    if not any(token in g for g in contract.get("registeredGaps", [])):
        fail.append(f"batch2 registeredGaps missing '{token}'")

# 系统 splash 隐身（照 OneBox Neo）：透明图标 + 同 surface 底色双档，
# 改回桌面图标/种子蓝底即红（2027-01-01 用户拍板，两页闪烁回归防线）
_res = root / "app/src/main/res"
_splash_expect = {
    "values-v31/themes.xml": (
        "windowSplashScreenAnimatedIcon\">@drawable/splash_icon_transparent",
        "windowSplashScreenBackground\">@color/window_background",
        "windowSplashScreenIconBackgroundColor\">@android:color/transparent",
        "windowBackground\">@color/window_background",
    ),
    "values/themes.xml": ("windowBackground\">@color/window_background",),
    "values/colors.xml": ('name="window_background">#F9F9FF',),
    "values-night/colors.xml": ('name="window_background">#10131A',),
    "drawable/splash_icon_transparent.xml": (
        'android:fillColor="@android:color/transparent"',
    ),
}
for _rel, _tokens in _splash_expect.items():
    _p = _res / _rel
    if not _p.exists():
        fail.append(f"splash hidden: missing res/{_rel}")
        continue
    _text = _p.read_text()
    for _tok in _tokens:
        if _tok not in _text:
            fail.append(f"splash hidden: res/{_rel} missing {_tok}")
_v31 = _res / "values-v31/themes.xml"
if _v31.exists():
    _v31_text = _v31.read_text()
    if "ic_launcher_foreground" in _v31_text or "#0F6FD8" in _v31_text:
        fail.append(
            "splash hidden: values-v31 themes must not use launcher icon "
            "or seed-blue background (两页闪烁回归)"
        )

# 启动页下跳防线：SplashScreen 只能由整屏 SplashOverlay 调用，
# 不得回到 CarCanvas 的 inset 避让区内（冷启 inset 后上报致居中下跳）
_shell = code_str[shell_kt]
if "private fun SplashOverlay()" not in _shell or _shell.count("SplashScreen()") != 2:
    fail.append("splash jump: SplashScreen must be called once from SplashOverlay only")
# 桌面图标 G A线性版 Hugeicons music-note-01 圆角矩形底（用户 2027-01-02 选 A）
_fg = (root / "app/src/main/res/drawable/ic_launcher_foreground.xml").read_text(encoding="utf-8") if (root / "app/src/main/res/drawable/ic_launcher_foreground.xml").exists() else ""
for _tok in ("Hugeicons", "music-note-01", "strokeColor", "#FFFFFF", 'scaleX="2.0"', 'translateX="30"'):
    if _tok not in _fg:
        fail.append(f"launcher icon G: foreground missing {_tok}")
_bg = (root / "app/src/main/res/drawable/ic_launcher_background.xml").read_text(encoding="utf-8")
if "#0F6FD8" not in _bg:
    fail.append("launcher icon G: background must be seed blue #0F6FD8 rounded-rect base")

# 批3 动画地基断言：overlay退场/柄拖拽/按压/封面直跟/波浪语义/
# 歌词规格/animateItem/Crossfade/颜色effects轨，删任一即红
_batch3_expect = {
    "CanvasOverlay.kt": ("detectVerticalDragGestures", "paneTitle", "var visible by mutableStateOf"),
    "SharedComponents.kt": ("fun Modifier.pressScale", "fun Modifier.pressClickable(", "0.94f"),
    "PlayerPane.kt": ("coverPagerDragOffset", "progressBarRangeInfo", "queueNeighborShiftPx"),
    "LyricPage.kt": ("motion.defaultSpatialSpec()"),
    "ContentCommon.kt": ("fun LazyItemScope.animatedItemModifier", "animateColorAsState"),
    "CoverImage.kt": ("object CoverLoader",),
    "Shell.kt": ("animateColorAsState"),
}
for _name, _tokens in _batch3_expect.items():
    _code_text = _code(_name)
    for _tok in _tokens:
        if _tok not in _code_text:
            fail.append(f"batch3 {_name} missing {_tok}")
# 批4 UI A-06 卡共享件收口后 pressClickable 定义点集中到
# CoverCard/CardPlayButton，调用点按共享件计数（同按压口径）
_press_sites = sum(
    _code(_n).count("pressClickable") + _code(_n).count("CoverCard(")
    + _code(_n).count("CardPlayButton(")
    for _n in (
        "ContentCommon.kt", "DetailPages.kt", "HomeDiscover.kt",
        "LibraryPage.kt", "LibrarySheets.kt", "LoginScreen.kt",
        "LyricPage.kt", "PlayerPane.kt", "SearchPage.kt"))
if _press_sites < 15:
    fail.append(f"batch3 pressClickable sites {_press_sites} < 15 (按压共享件未全站接入)")
if "animateItem()" in "".join(_code(_n) for _n in ("ContentCommon.kt", "HomeDiscover.kt")):
    fail.append("batch3 bare animateItem() banned (须显式传 MotionScheme 规格)")



# 批4包A：登记补齐 + 扩门禁（共享件唯一补全/裸滚动/leadingIcon硬换/
# key稳定性/dp-px单位/批4形态断言）。登记与代码双向核：删登记或改形态都红。
_reg = contract.get("batch4Registrations", {})
_EXPECTED_REG = {
    "M8_homeExtension": ("chunked(2)", "240", "take(6)"),
    "M10_albumSingerGrid": ("chunked(4)", "120", "CircleShape"),
    "Q2_featLabel": ("0.12em", "tertiary", "120"),
    "L11_suggestionTypes": ("MusicTipCount=10", "SegmentedListItem", "300ms"),
    "L12_singerRowFollowCard": ("56", "96", "Fixed(3)"),
    "L15_coverPlaceholder": ("surfaceContainerHigh", "primaryContainer", "96"),
    "N15_detailInnerSearch": ("300", "在歌单内搜索"),
    "N18_inputField": ("OutlinedTextField", "CanvasSearchBar", "56"),
    "O2_updateDialog": ("稍后", "下载更新", "320"),
    "M4_blobBackdrop": ("tertiaryContainer", "0.52w", "320"),
    "M5_wave48Placeholder": ("48", "44", "4x24"),
    "L10_buttonGroupContainer": ("ConnectedSpaceBetween=2", "40"),
    "A6_homeOnlyPullRefresh": ("PullToRefreshBox", "唯一调用点"),
    "L1_discoverTabFade": ("defaultSpatialSpec", "fastSpatialSpec", "discoverTab", "fadeIn", "fadeOut", "defaultEffectsSpec", "fastEffectsSpec"),
    "O1_focusAutofocus": ("autoFocus", "FocusRequester", "onKeyEvent"),
    "L7_reducedMotion": ("MotionScheme.standard", "animatorDurationScale"),
    "L9_haptics": ("performHapticFeedback", "LongPress", "TextHandleMove"),
    "H10_crossfadeResidual": ("十一处", "fastEffectsSpec", "11"),
}
if set(_reg) != set(_EXPECTED_REG) | {"source"}:
    fail.append(
        f"batch4Registrations keys {sorted(_reg)} != expected "
        f"{sorted(set(_EXPECTED_REG) | {'source'})} (登记补齐不许缺项/多项)"
    )
for _key, _tokens in _EXPECTED_REG.items():
    _val = _reg.get(_key, "")
    if not isinstance(_val, str) or len(_val) < 80 or not re.search(r"\d", _val):
        fail.append(f"batch4Registrations.{_key} too vague (须推导规格数值, >=80字含数值)")
        continue
    for _tok in _tokens:
        if _tok not in _val:
            fail.append(f"batch4Registrations.{_key} missing spec token {_tok!r}")

# 共享件唯一实现补全（批1清单外）：定义恰一处且在指定文件
for _fn, _file in (
    ("ConnectedTabGroup", "ContentCommon.kt"),
    ("ChipCheckIcon", "ContentCommon.kt"),
    ("PullRefreshBox", "ContentCommon.kt"),
    ("SongRow", "ContentCommon.kt"),
    ("SectionTitle", "ContentCommon.kt"),
    ("SecondaryHeader", "ContentCommon.kt"),
    ("EmptyState", "ContentCommon.kt"),
    ("LoadingState", "ContentCommon.kt"),
    ("ErrorState", "ContentCommon.kt"),
    ("paneTitleStyle", "ContentCommon.kt"),
    ("CanvasSearchBar", "CanvasOverlay.kt"),
    ("CanvasBottomSheet", "CanvasOverlay.kt"),
    ("CanvasAlertDialog", "CanvasOverlay.kt"),
    ("CanvasDropdownMenu", "CanvasOverlay.kt"),
    ("CanvasLoadingIndicator", "CanvasOverlay.kt"),
    ("CoverImage", "CoverImage.kt"),
    ("CoverBackdrop", "CoverImage.kt"),
    ("SongListScaffold", "SongListScaffold.kt"),
    ("CardPlayButton", "ContentCommon.kt"),
    ("CoverCard", "ContentCommon.kt"),
    ("TonalLargeIconButton", "SharedComponents.kt"),
    ("BackButton", "SharedComponents.kt"),
):
    _defs = [rel[f] for f in kt_files
             if re.search(rf"\bfun {_fn}\s*\(", code[f])]
    if _defs != [f"app/src/main/java/com/suiting/car/ui/{_file}"]:
        fail.append(f"shared {_fn} must be defined once in {_file}, found {_defs}")

# 禁裸 animateScrollToItem（无规格参数走 foundation 默认，须
# animateScrollToItemWithSpec 传 MotionScheme 规格）；
# 禁 leadingIcon = if 硬换（勾显隐须 AnimatedVisibility 槽位常驻）。
for f in kt_files:
    if re.search(r"\.animateScrollToItem\s*\(", code[f]):
        fail.append(f"{rel[f]}: bare animateScrollToItem (use animateScrollToItemWithSpec)")
    if re.search(r"\bleadingIcon\s*=\s*if\b", code[f]):
        fail.append(f"{rel[f]}: leadingIcon = if hard swap (use AnimatedVisibility)")

# key 稳定性：禁 index 单独作 key（重排/增删即错位）与 _$index 拼接
# （后者批0已有，此处扩 index-only lambda 形态）。
for f in kt_files:
    for m in re.finditer(
        r"key\s*=\s*\{\s*(\w+)(?:\s*:\s*[\w<>?, ]+)?"
        r"(?:,\s*\w+(?:\s*:\s*[\w<>?, ]+)?)?\s*->\s*\1\s*\}", code[f]
    ):
        if m.group(1) in ("index", "i", "idx"):
            fail.append(f"{rel[f]}: list key is bare index ({m.group(0)!r})")

# dp/px 单位静态检查：禁 .dp.value 裸数参与 px 运算、禁 px 语义参数
# 填裸 float、禁 Offset/IntOffset 内混 .dp、禁 .dp 与 *Px 变量直算、
# .dp.toPx()/roundToPx() 须在 Density 接收者上下文（with(density)/
# LocalDensity/pointerInput/offset lambda）内，裸调用即误用嫌疑。
for f in kt_files:
    c = code[f]
    if re.search(r"\.dp\.value\b", c):
        fail.append(f"{rel[f]}: .dp.value raw extraction (dp/px unit misuse)")
    if re.search(r"\b(startY|endY|radius)\s*=\s*\d+(?:\.\d+)?f\b", c):
        fail.append(f"{rel[f]}: px-semantic param filled with bare float (dp当px)")
    if re.search(r"\b(?:Offset|IntOffset)\([^)]*\.dp\b", c):
        fail.append(f"{rel[f]}: .dp inside Offset/IntOffset (px context)")
    if re.search(r"\.dp\s*[-+*/]\s*\w*[Pp]x\b|\b\w*[Pp]x\s*[-+*/]\s*[\w.]*\.dp\b", c):
        fail.append(f"{rel[f]}: .dp arithmetic with Px variable (unit mix)")
    for m in re.finditer(r"\.dp\.(?:toPx|roundToPx)\s*\(", c):
        window = c[max(0, m.start() - 2500):m.start()]
        if not re.search(
            r"with\(\s*(?:LocalDensity|density)|pointerInput|\.offset\s*\{",
            window,
        ):
            fail.append(
                f"{rel[f]}: .dp.toPx()/roundToPx() outside Density "
                "receiver context (dp/px误用)"
            )

# 批4形态断言：登记形态在代码中真实存在（删改形态即红）
_batch4_expect = {
    "HomeDiscover.kt": ("take(6).chunked(2)", "width(240.dp)",
                        "albums.chunked(4)", "singers.chunked(4)",
                        "label = \"discoverTab\"", "PullRefreshBox("),
    "SharedComponents.kt": ("letterSpacing = 0.12.em", "fun FeatCard("),
    "SearchPage.kt": ("SongSuggestionRow", "SegmentedListItem",
                      "size(56.dp)"),
    "LibraryPage.kt": ("GridCells.Fixed(3)", "size(96.dp)"),
    "CoverImage.kt": ("surfaceContainerHigh", "primaryContainer"),
    "SongListScaffold.kt": ("CLOUD_SEARCH_BAR_WIDTH_DP", "在歌单内搜索"),
    "SettingsPage.kt": ("发现新版本", "下载更新", "height(320.dp)"),
    "PlayerPane.kt": ("fun BlobBackdrop(", "TOUCH_TARGET_MIN_DP.dp"),
    "ContentCommon.kt": ("ConnectedSpaceBetween", "fun ConnectedTabGroup("),
}
for _name, _tokens in _batch4_expect.items():
    _text = _src(_name)
    for _tok in _tokens:
        if _tok not in _text:
            fail.append(f"batch4 {_name} missing form token {_tok}")
# A6：PullRefreshBox 调用点仅首页（定义在 ContentCommon）
for f in kt_files:
    if f.name not in ("ContentCommon.kt", "HomeDiscover.kt") \
            and re.search(r"\bPullRefreshBox\s*\(", code[f]):
        fail.append(f"{rel[f]}: PullRefreshBox outside home (A6仅首页下拉)")
# H10：Crossfade 仅状态图标十一处（车机八处+手机批3三处）；切歌路径（标题/封面/背景）
# 禁淡入淡出——新旧重影即用户报的「闪一下」（2027-01-01 根治）
_crossfade = sum(len(re.findall(r"\bCrossfade\s*\(", code[f])) for f in kt_files)
if _crossfade != 11:
    fail.append(f"Crossfade sites {_crossfade} != 11 registered (H10残留登记)")
# O1 方向键导航仍不支持登记与代码一致；L7/L9 批4包D 已做，
# 登记已同步（见 batch4D 段形态断言），不再禁 performHapticFeedback/
# animatorDurationScale。
if re.search(r"\bonKeyEvent\b", all_code):
    fail.append("onKeyEvent present but O1 keyboard nav registered unsupported (先改登记)")
# N18：OutlinedTextField 形态统一圆角12（每处 shape=SHAPE_MEDIUM）
for f in kt_files:
    _n = len(re.findall(r"\bOutlinedTextField\s*\(", code[f]))
    _s = len(re.findall(r"shape\s*=\s*RoundedCornerShape\(\s*Contract\.SHAPE_MEDIUM_DP\.dp", code[f]))
    # 批D 低7：手机登录输入圆角16（SHAPE_LARGE）为例外档
    if "ui/phone/" in rel[f]:
        _s += len(re.findall(r"shape\s*=\s*RoundedCornerShape\(\s*Contract\.SHAPE_LARGE_DP\.dp", code[f]))
    if _n and _s < _n:
        fail.append(f"{rel[f]}: OutlinedTextField x{_n} but SHAPE_MEDIUM shape x{_s} (N18)")


# 批4包B：登记 + 形态断言（播放器/歌词/启动）
_reg_b = contract.get("batch4BRegistrations", {})
_EXPECTED_REG_B = {
    "M1_iconFill": ("FILL=0", "unselectedIcon"),
    "M3_playMorph": ("MaterialShapes", "Cookie9Sided", "slowSpatialSpec", "80"),
    "M20_N11_lyric": ("6dp", "96dp", "-0.5s"),
    "O3_selectedSemantics": ("Role.Switch", "selected"),
    "A8_statusIconAnim": ("Crossfade", "fastEffectsSpec"),
    "H5_pressResidual": ("pressScale", "clip"),
    "L1_snackbarShape": ("extraSmall", "4dp"),
    "L2_splash": ("120", "22sp", "gap20"),
    "L3_eqBars": ("3.5", "2.5", "defaultEffects"),
    "A5_noticeSeq": ("seq", "postNotice"),
    "L5_quickCounts": ("songCount", "recentCount"),
    "L6_playlistCardWeight": ("600", "SemiBold"),
    "N12_settingsValue": ("stateDescription", "value"),
    "A9_themeColorTransition": ("48", "defaultEffectsSpec"),
}
if set(_reg_b) != set(_EXPECTED_REG_B) | {"source"}:
    fail.append(
        f"batch4BRegistrations keys {sorted(_reg_b)} != expected "
        f"{sorted(set(_EXPECTED_REG_B) | {'source'})}"
    )
for _key, _tokens in _EXPECTED_REG_B.items():
    _val = _reg_b.get(_key, "")
    if not isinstance(_val, str) or len(_val) < 60 or not re.search(r"\d", _val):
        fail.append(f"batch4BRegistrations.{_key} too vague")
        continue
    for _tok in _tokens:
        if _tok not in _val:
            fail.append(f"batch4BRegistrations.{_key} missing token {_tok!r}")
_batch4b_expect = {
    "Shell.kt": ("iconOutlined", "postNotice", "SHAPE_EXTRA_SMALL_DP.dp",
                 "splashLogoShape()", "3.5.dp",
                 "eqPlayFraction", "pressScale(railSource)"),
    "PlayerPane.kt": ("rememberPlayButtonShape(",
                      "primaryContainer", "Role.Switch",
                      "label = \"playPauseIcon\""),
    "LyricPage.kt": ('label = "-0.5s"', "!isCurrent",
                     "LYRIC_LINE_GAP_DP", "pressClickable"),
    "SharedComponents.kt": ("class BlobCircleShape", "class PlayMorphShape", "splashLogoShape", "RoundedCornerShape(28.dp)",
                            "MaterialShapes.Flower", "unselectedIcon",
                            "stateDescription = value"),
    "HomeDiscover.kt": ("recentCount()", "likedCount",
                        "pressScale(cardSource)"),
    "ContentCommon.kt": ("fontWeight = FontWeight.SemiBold",),
}
for _name, _tokens in _batch4b_expect.items():
    _text = _src(_name)
    for _tok in _tokens:
        if _tok not in _text:
            fail.append(f"batch4B {_name} missing form token {_tok}")
_theme_text = code_str[theme_kt]
if _theme_text.count("by animateColorAsState") < 48:
    fail.append(
        f"batch4B A9 animateColorAsState x"
        f"{_theme_text.count('by animateColorAsState')} < 48 roles"
    )
if "defaultEffectsSpec" not in _theme_text:
    fail.append("batch4B A9 Theme missing defaultEffectsSpec")
# N12：value 动作词禁用
for f in kt_files:
    if re.search(r'value\s*=\s*"(查看|调整)"', code_str[f]):
        fail.append(f"{rel[f]}: settings value action verb (N12)")

# 批4包C：抽屉/行/逐屏登记 + 形态断言
_reg_c = contract.get("batch4CRegistrations", {})
_EXPECTED_REG_C = {
    "M7_Q4_queueSheet": ("qhead", "thumb48", "drag_handle", "420"),
    "M18_addToPlaylist": ("新建歌单", "thumb48", "360", "Transparent"),
    "N8_showMore": ("showMore=false", "more_vert"),
    "N16_sheetPadding": ("16/28/28", "横28/底28", "48"),
    "L9_secondaryHeader": ("gap16", "副标题参数已删"),
    "L13_mobileSupporting": ("bodyMedium14", "48"),
    "M12_guest": ("splitbtn", "qr_code_2", "140"),
    "M13_settingsSearch": ("320", "常显"),
    "M14_eqPage": ("Switch", "单行横滑", "gap28", "toolbar"),
    "M19_login": ("26/800", "1.7", "52", "padding24"),
    "M22_artistDerived": ("intro", "4列封面120", "宽200"),
    "N9_libraryHeaderSync": ("立即同步", "账号管理"),
    "N19_contrast": ("contrastLevel", "0.5", "1.0", "320"),
    "B1_visibility": ("expandVertically", "回到当前行", "安全确认"),
    "B2_queueRowColor": ("queueRowContainer", "defaultEffectsSpec"),
    "H8_animateItemGrids": ("animatedGridItemModifier", "animateItem"),
    "fourState": ("AnimatedStateContent", "fourState"),
}
if set(_reg_c) != set(_EXPECTED_REG_C) | {"source"}:
    fail.append(
        f"batch4CRegistrations keys {sorted(_reg_c)} != expected "
        f"{sorted(set(_EXPECTED_REG_C) | {'source'})}"
    )
for _key, _tokens in _EXPECTED_REG_C.items():
    _val = _reg_c.get(_key, "")
    if not isinstance(_val, str) or len(_val) < 60 or not re.search(r"\d", _val):
        fail.append(f"batch4CRegistrations.{_key} too vague")
        continue
    for _tok in _tokens:
        if _tok not in _val:
            fail.append(f"batch4CRegistrations.{_key} missing token {_tok!r}")
_batch4c_expect = {
    "PlayerPane.kt": ("queueRowContainer", "播放队列",
                      "animatedItemModifier()", "Color.Transparent"),
    "LibrarySheets.kt": ("新建歌单", "AnimatedStateContent(",
                         "animatedItemModifier()"),
    "CanvasOverlay.kt": ("start = 28.dp", "bottom = 28.dp"),
    "ContentCommon.kt": ("fun AnimatedStateContent(",
                         "fun LazyGridItemScope.animatedGridItemModifier(",
                         "PANE_GAP_DP.dp"),
    "SongListScaffold.kt": ("showMore: Boolean = true",
                            "AnimatedStateContent("),
    "DetailPages.kt": ("showMore = false", "animatedItemModifier()"),
    "LibraryPage.kt": ("立即同步", "animatedGridItemModifier()",
                       "AnimatedStateContent("),
    "SharedComponents.kt": ("fun SplitScanButton(", "QrCode2"),
    "SettingsPage.kt": ("对比度", "width(320.dp)", "保存为自定义",
                        "contrastLevel"),
    "LoginScreen.kt": ("LOGIN_TITLE_FONT_SP", "LOGIN_BODY_LINE_HEIGHT_SP", "padding(24.dp)"),
    "LyricPage.kt": ("回到当前行", "AnimatedVisibility("),
    "SearchPage.kt": ("animatedItemModifier()",),
}
for _name, _tokens in _batch4c_expect.items():
    _text = _src(_name)
    for _tok in _tokens:
        if _tok not in _text:
            fail.append(f"batch4C {_name} missing form token {_tok}")
# N9：资料库页头标题/同步钮不得回归；M13 折叠搜索不得回归
_lib_text = _src("LibraryPage.kt")
if 'Text(\n                "资料库"' in _lib_text:
    fail.append("batch4C N9 library pane-head title regressed")
if "searchOpen" in _src("SettingsPage.kt"):
    fail.append("batch4C M13 settings search fold regressed")
# L9：SecondaryHeader 副标题参数不得回归
if re.search(r"fun SecondaryHeader\([^)]*subtitle", _cc):
    fail.append("batch4C L9 SecondaryHeader subtitle regressed")
# N19：Theme contrastLevel 映射三档
_theme_c = code_str[theme_kt]
for _tok in ("contrastLevel = when (contrastLevel)", "1 -> 0.5", "2 -> 1.0"):
    if _tok not in _theme_c:
        fail.append(f"batch4C N19 Theme missing {_tok}")

# 批4包D：动画扫尾登记 + 形态断言（A2/N3/L8 + O1/L7/L9 已做同步）
_reg_d = contract.get("batch4DRegistrations", {})
_EXPECTED_REG_D = {
    "A2_carouselDragFollow": ("carouselDragProgress", "48dp", "carouselDragSlot"),
    "N3_carouselSubtitleResident": ("定高16dp", "定高20dp", "clearAndSetSemantics"),
    "L8_overlayPauseAutoRotate": ("LocalCanvasOverlay", "carouselAutoRotatePaused", "5s"),
}
if set(_reg_d) != set(_EXPECTED_REG_D) | {"source"}:
    fail.append(
        f"batch4DRegistrations keys {sorted(_reg_d)} != expected "
        f"{sorted(set(_EXPECTED_REG_D) | {'source'})}"
    )
for _key, _tokens in _EXPECTED_REG_D.items():
    _val = _reg_d.get(_key, "")
    if not isinstance(_val, str) or len(_val) < 60 or not re.search(r"\d", _val):
        fail.append(f"batch4DRegistrations.{_key} too vague")
        continue
    for _tok in _tokens:
        if _tok not in _val:
            fail.append(f"batch4DRegistrations.{_key} missing token {_tok!r}")
_batch4d_expect = {
    "HomeDiscover.kt": ("fun carouselDragProgress(", "fun carouselDragSlot(",
                        "fun carouselAutoRotatePaused(",
                        "LocalCanvasOverlay.current",
                        "LocalReducedMotion.current",
                        "clearAndSetSemantics", "progressAnim"),
    "CanvasOverlay.kt": ("autoFocus: Boolean = false",
                         "firstFocusRequester.requestFocus()",
                         "focusRequester.requestFocus()"),
    "SearchPage.kt": ("autoFocus = true", "AnimatedStateContent("),
    "PlayerPane.kt": ("LocalHapticFeedback.current",
                      "performHapticFeedback",
                      "KeyHapticAction.Play", "KeyHapticAction.Skip",
                      "KeyHapticAction.Favorite", "KeyHapticAction.Mode"),
    "ContentCommon.kt": ("fun fourStateKey(",),
    "LyricPage.kt": ("AnimatedStateContent(",),
    "DetailPages.kt": ("fourStateKey(", "rankcat-loading"),
    "LibraryPage.kt": ("fourStateKey(",),
}
for _name, _tokens in _batch4d_expect.items():
    _text = _src(_name)
    for _tok in _tokens:
        if _tok not in _text:
            fail.append(f"batch4D {_name} missing form token {_tok}")
_theme_d = code_str[theme_kt]
for _tok in ("MotionScheme.standard()", "animatorDurationScale",
             "ANIMATOR_DURATION_SCALE", "LocalReducedMotion",
             "fun reducedMotionEnabled("):
    if _tok not in _theme_d:
        fail.append(f"batch4D L7 Theme missing {_tok}")
# N3：轮播标题 maxLines 不得回归进度切换
if "maxLines = if (mainProgress" in _src("HomeDiscover.kt"):
    fail.append("batch4D N3 carousel title maxLines progress switch regressed")

# 封面滑切歌：框固定裁切、药丸/blob 不随封面、标题同帧直换
_pp = _src("PlayerPane.kt")
_seg = _pp[_pp.index("private fun CoverWithSwipe"):]
_seg = _seg[:_seg.index("private data class CoverArt")]
if ".clip(RoundedCornerShape(Contract.COVER_CORNER_DP.dp))" not in _seg:
    fail.append("cover swipe: fixed frame clip missing (溢出盖 rail)")
if _seg.index("BlobBackdrop") > _seg.index(".offset {"):
    fail.append("cover swipe: blob must be fixed before offset image")
if '"NOW PLAYING"' in _seg:
    fail.append("cover swipe: NOW PLAYING pill removed by user, regressed")
for _tok in ("coverPagerDecision", "coverPagerDragOffset",
             "coverPagerRotate", "displayUrls",
             "previousCoverUrl", "nextCoverUrl"):
    if _tok not in _seg:
        fail.append(f"cover pager B: missing {_tok}")
if "color = MaterialTheme.colorScheme.primaryContainer" in _seg:
    fail.append("cover pager: gap background blue regressed")
if "offsetPx = coverPagerDragOffset(" not in _seg or "snapTo(dragX)" in _seg:
    fail.append("cover pager: direct follow-hand offset missing")
if "art.url == url" not in _pp:
    fail.append("cover art: stale bitmap ghost guard missing")
if 'label = "playerTitle"' in _pp or "Crossfade(" in _src("CoverImage.kt"):
    fail.append("track change: Crossfade ghost regressed (标题/封面禁淡入淡出)")
# 封面统一加载器（深查：双缓存/重复下载/无超时重试致切歌空白）
_ci = _src("CoverImage.kt")
for _tok in ("object CoverLoader", "inFlight", "connectTimeout",
             "coverRequestUrl"):
    if _tok not in _ci:
        fail.append(f"cover loader: missing {_tok}")
if "coverBitmapCache" in _pp or "loadCoverBitmap" in _pp:
    fail.append("cover loader: player private cache regressed (双缓存)")
if "CoverLoader.load" not in _pp:
    fail.append("cover loader: PlayerPane not on unified loader")

# 波浪 C 方案断言：官方默认不传 stroke 覆盖 + Slider thumb 常量
_player = _src("PlayerPane.kt")
if "SNACKBAR_MAX_WIDTH_DP" not in code_str[shell_kt]:
    fail.append("snackbar: official max width 568 missing")
if "haloWidthPx" in _player:
    fail.append("wave thumb: white halo background regressed")
if "stroke = Stroke" in _player or "trackStroke = Stroke" in _player:
    fail.append("wave C: stroke override present, official defaults required")
for _c in ("WAVE_THUMB_WIDTH_DP", "WAVE_THUMB_HEIGHT_DP"):
    if _c not in _player:
        fail.append(f"wave C: {_c} not used in PlayerPane")

# 封面槽位 Modifier 顺序：offset 必须在 background/clip 之前，
# 否则邻位灰底画中心盖住当前封面（整块灰空白回归）
_slot = _player.split("arts.forEachIndexed", 1)[-1][:1200]
if not (0 <= _slot.find(".offset") < _slot.find(".background")):
    fail.append("cover pager: slot offset must precede background/clip")
if "WAVE_THUMB_PRESSED" in _player:
    fail.append("wave thumb: pressed-width narrowing regressed")

# 批1 播放止血门禁（C高12+N1/N2）：剥注释版断言，注释 token 不算数
_eng = code[root / "app/src/main/java/com/suiting/car/player/PlayerEngine.kt"]
_bridge = code[root / "app/src/main/java/com/suiting/car/eas/CarBridge.kt"]
_pane_code = _code("PlayerPane.kt")
for _tok in ("previousIndex", "nextIndex", "neighborIndices",
             "previousTrack", "errorSkipDecision", "lastHandledEntryId",
             "resolvedQualityByHash", "onPlayWhenReadyChanged",
             "evictUrlCache"):
    if _tok not in _eng:
        fail.append(f"playback batch1: PlayerEngine missing {_tok}")
for _bad in ("it.queue.filterIndexed", "consecutiveErrors = 0\n                CarBridge"):
    if _bad in _eng:
        fail.append(f"playback batch1: PlayerEngine regressed {_bad!r}")
if "staleEntryId" not in _pane_code or "staleCenter" in _pane_code:
    fail.append("playback batch1: cover guard identity must be entryId")
for _tok in ("hasNextNow", "hasPreviousNow", "entryIdNow",
             "enabledNow", "durationNow", "indexNow", "lastIndexNow"):
    if _tok not in _pane_code:
        fail.append(f"playback batch1: pointerInput stale capture {_tok}")
for _name, _tok in (("SettingsPage.kt", "onLevelChangeNow"),
                    ("HomeDiscover.kt", "mainIndexNow"),
                    ("CanvasOverlay.kt", "entryNow"),
                    ("LyricPage.kt", "stopFollowing")):
    if _tok not in _code(_name):
        fail.append(f"playback batch1: {_name} pointerInput capture {_tok}")
_ci_code = _code("CoverImage.kt")
for _tok in ("MAX_CACHE_BYTES", "coverSampleSize", "coverBitmapBytes",
             "MAX_DOWNLOAD_BYTES", "responseCode"):
    if _tok not in _ci_code:
        fail.append(f"playback batch1: CoverImage missing {_tok}")
for _tok in ("registerAsync", "easSongChanged", "trackKey",
             "pendingRequestPlay", "doPushState"):
    if _tok not in _bridge:
        fail.append(f"playback batch1: CarBridge missing {_tok}")
if "if (lyric != null) EasNowPlaying.lyric" in _bridge:
    fail.append("playback batch1: EAS stale lyric clear regressed")
if "main.post { register() }" in _bridge:
    fail.append("playback batch1: EAS register back on main thread")

# 批2 假成功清零断言：假口径/乐观文案/别名绕计数/prefs无消费者全红
_all_str = "\n".join(code_str[f] for f in kt_files)
for _bad, _why in (
    ("歌曲与封面缓存", "无磁盘歌曲缓存, 缓存口径假"),
    ("enforceCacheLimit", "按mtime删任意文件已删"),
    ("cacheLimitMb", "GB档位假上限已删"),
    ("codeCacheDir", "不许删系统codeCache"),
    ('onNotice("播放「', "取流未成功先报播放"),
    ('onNotice("播放全部', "取流未成功先报播放"),
    ('onNotice("随机播放', "取流未成功先报播放"),
    ("取关接口未接入", "已关注假按钮已改静态标签"),
    ("当前为自定义曲线", "EQ自定义chip只弹提示已改真应用"),
    ("已保存为$presetName", "EQ保存重复写已改真快照"),
):
    if _bad in _all_str:
        fail.append(f"fake-success regressed: {_bad!r} ({_why})")
_settings_str = _src("SettingsPage.kt")
for _tok in ("parseUpdateCheck", "coverCacheStats", "cacheClearNotice",
             "eqCustomLevels", "EqApplyResult"):
    if not re.search(rf"\b{_tok}\b", _settings_str):
        fail.append(f"batch2 SettingsPage missing {_tok}")
_hub_str = code_str[hub_kt]
for _tok in ("SyncState", "syncOutcome", "syncFailedParts",
             "runCatchingCancellable", "refreshGeneration"):
    if not re.search(rf"\b{_tok}\b", _hub_str):
        fail.append(f"batch2 AccountHub missing {_tok}")
if "lastSyncMs = System.currentTimeMillis()" in _fun_body(hub_code, "refreshPlaylists"):
    fail.append("refreshPlaylists must not stamp lastSyncMs (单路不假报全量同步)")
# VIP 徽章 A 短版：tertiary tonal + badgeLabel，日期进副标题
_lib_vip = _src("LibraryPage.kt")
_shared_vip = _src("SharedComponents.kt")
if "badgeLabel" not in _lib_vip or "expiryDate" not in _lib_vip:
    fail.append("VIP badge must use badgeLabel + expiryDate in subtitle")
if "vip?.displayLabel" in _lib_vip:
    fail.append("VIP badge must not use displayLabel (date in badge)")
_acct = _shared_vip.split("fun AccountCard")[1].split("fun ")[0] if "fun AccountCard" in _shared_vip else ""
if ".height(24.dp)" not in _acct or ".height(32.dp)" in _acct:
    fail.append("VIP badge height must be 24dp (below nickname line height 28)")
if "tertiaryContainer" not in _acct or "onTertiaryContainer" not in _acct:
    fail.append("VIP badge must be tertiary tonal")
if "BorderStroke" not in _acct or "scheme.tertiary," not in _acct:
    fail.append("VIP badge B hollow: tertiary orange border required")
if "contentColor = scheme.tertiary," not in _acct or "alpha = 0.18f" not in _acct or "1.5.dp" not in _acct:
    fail.append("VIP badge text/icon must be tertiary deep orange on alpha0.18 bg, 1.5dp border (onTertiaryContainer washed grey)")
if "outlineVariant" in _acct:
    fail.append("VIP badge grey outline must not return")
# split 官方间隙 2dp + EQ 默认关
if "spacing = 0.dp" in _shared_vip or _shared_vip.count("spacing = 2.dp") < 2:
    fail.append("split button spacing must be official 2dp")
_prefs = (root / "app/src/main/java/com/suiting/car/data/PlayerPrefs.kt").read_text(encoding="utf-8")
if "getBoolean(KEY_EQ_ENABLED, false)" not in _prefs:
    fail.append("EQ must default off")
# VIP 同步中只许 loading 时出现（同行守卫）
for f in kt_files:
    for _line in code_str[f].splitlines():
        if "VIP" in _line and "同步中" in _line and "loading" not in _line:
            fail.append(f"{rel[f]}: VIP同步中 without loading guard: {_line.strip()[:60]!r}")
# Crossfade/pressClickable 别名导入绕计数
for f in kt_files:
    if re.search(r"import\s+[\w.]*\b(?:Crossfade|pressClickable)\s+as\b",
                 code[f]):
        fail.append(f"{rel[f]}: Crossfade/pressClickable alias import bypasses count lock")
# LocalNotice/LocalOpenLogin 必须 Shell 真挂载（默认空实现已改 error）
for _tok in ("LocalNotice provides", "LocalOpenLogin provides"):
    if _tok not in code_str[shell_kt]:
        fail.append(f"Shell.kt missing {_tok} (漏挂即死控件)")
if re.search(r"compositionLocalOf<[^>]*>\s*\{\s*\{\s*\}\s*\}", _hub_str):
    fail.append("AccountHub CompositionLocal default empty lambda (静默死控件)")
# prefs 每键须有消费者（定义外至少一处引用）
_prefs_code = code[prefs_kt]
for _name in re.findall(r"^\s{4}var (\w+):", _prefs_code, re.M):
    if not re.search(rf"\b{_name}\b", all_code):
        fail.append(f"PlayerPrefs.{_name} has no consumer outside PlayerPrefs.kt")


# 批3动画高门禁（B27 查使用不查存在）：官方值/形态/捕获/停表
_anim_expect = {
    "Shell.kt": ("if (animating)", "LocalReducedMotion", "topLevel"),
    "CanvasOverlay.kt": ("0.32f", "width = 32.dp, height = 4.dp",
                         "ExitTransition.None", "56f * density"),
    "HomeDiscover.kt": ("carouselGrabProgress", "carouselSettleDirection",
                        "dragBaseProgress"),
    "PlayerPane.kt": ("queueDragTargetDelta", "coverPagerDragOffset",
                      "setProgress"),
    "SharedComponents.kt": ("pressTargetScale", "ButtonDefaults.shapes()"),
    "ContentCommon.kt": ("fadeInSpec = null", "SizeTransform"),
}
for _name, _tokens in _anim_expect.items():
    _text = _code(_name)
    for _tok in _tokens:
        if _tok not in _text:
            fail.append(f"batch3-anim {_name} missing {_tok}")
for _bad in ("0.42f", "sheetHeightPx * 0.3f", "initialScale = 0.92f",
             "pressedScale: Float = 0.94f"):
    if _bad in all_code:
        fail.append(f"batch3-anim banned legacy param {_bad} present")
# pointerInput 捕获扫描：每处手势文件须有 rememberUpdatedState
for _f in kt_files:
    _keys = re.findall(r"pointerInput\(([^)]*)\)", code[_f])
    if any(k.strip() != "Unit" for k in _keys) and "rememberUpdatedState" not in code[_f]:
        fail.append(f"{rel[_f]}: pointerInput without rememberUpdatedState (捕获陈旧风险)")
# 登记一致性：H10 十一处与代码计数一致（上方 _crossfade==11），禁旧十二处
if "十二处" in str(contract):
    fail.append("contract still registers 十二处 Crossfade (B25 登记未更正)")
if not motion.get("registeredParams"):
    fail.append("motion.registeredParams missing (B26 参数登记)")

# 批4 UI高（高2+中9）断言：压字恒白/已关注图标钮/图标档/
# SectionTitle 间距/卡共享/返回共享/波浪登记/罩参数/
# 新歌去 more/Snackbar 内容锚。任一回退即红。
_cc = _code("ContentCommon.kt")
_sh = _code("SharedComponents.kt")
_hd = _code("HomeDiscover.kt")
_sp = _src("SearchPage.kt")
_dp = _src("DetailPages.kt")
_lp = _code("LyricPage.kt")
_shell = _code("Shell.kt")
if "Color.White.copy(alpha = alpha)" not in _cc or "inverseOnSurface" in _cc:
    fail.append("A-01 coverTextColor must be constant white, inverseOnSurface banned")
if 'contentDescription = "已关注"' not in _dp or '"已关注",\n                                    style' in _dp:
    fail.append("A-02 artist followed must be 56 icon-only (no text pill)")
_hero_icon = re.search(r"fun HeroIconButton\(.*?\n\}", _sh, re.S)
if not _hero_icon or "ICON_SIZE_LARGE_DP" not in _hero_icon.group(0):
    fail.append("A-03 HeroIconButton icon must be ICON_SIZE_LARGE_DP (28)")
if '"搜索历史",' not in _sp or '"热门搜索",' not in _sp \
        or _sp.count("SectionTitle(") < 2 \
        or _sp.count("Arrangement.spacedBy(16.dp)") < 2:
    fail.append("A-05 search history/hot must use SectionTitle + 16dp gap")
for _fn, _calls in (("CardPlayButton(", 4), ("CoverCard(", 6), ("BackButton(", 5)):
    if all_code.count(_fn) < _calls:
        fail.append(f"A-06/A-07 {_fn} call sites {all_code.count(_fn)} < {_calls} (shared rollout regressed)")
if "private fun TonalLargeIconButton" in _lp or "size(28.dp)" in _lp:
    fail.append("A-07 lyric private tonal button / 28.dp literal regressed")
if "gap4/stop4, no stroke override" in str(contract) or "间隙4/stop点4" in all_code:
    fail.append("A-08 wave gap/stop zero registration writeback regressed")
if "bottomAlpha = 0.28f" not in _hd or "transparentFraction = 0.55f" not in _hd:
    fail.append("A-11 carousel HeroScrim must use cov alpha0.28/transparent55%")
if _hd.count("showMore = false") < 1:
    fail.append("A-12 home new-songs two-column rows must showMore=false")
if "PLAYER_PANE_WIDTH_DP) / 2).dp" not in _shell:
    fail.append("A-13 Snackbar must anchor content pane centre (offset 232)")


# 批5 中低+门禁扩断言：UI低14/动画遗漏/播放中低/守使用。
# 任一回退即红；登记保留项须在 batch5Registrations 明说。
_b5 = contract.get("batch5Registrations", {})
for _key in ("A04_discoverHead", "A14_lyricOffsetBar",
             "A15_playerSubtitle", "A16_minHeights",
             "A17_secondaryHeadGap", "A18_titleWeight22",
             "A20_splashType", "A21_spConstants",
             "A22_selectionToolbar", "A23_stateScaffold",
             "A24_heroLineHeight", "R25_eqSheetTitle",
             "R26_discoverTagGroups", "R27_settingsStyleSpec",
             "animN1N6", "playbackRetained"):
    if not _b5.get(_key):
        fail.append(f"batch5 registration missing {_key}")
if not motion.get("internalComponents"):
    fail.append("motion.internalComponents missing (动画遗漏N5登记)")
_pp5 = _code("PlayerPane.kt")
_hd5 = _code("HomeDiscover.kt")
_lp5 = _code("LyricPage.kt")
_sh5 = _code("SharedComponents.kt")
_cc5 = _code("ContentCommon.kt")
if "PANE_HEAD_MIN_HEIGHT_DP" not in _hd5:
    fail.append("A-04 discover header min56 regressed")
if "width(88.dp)" not in _lp5 or "width(96.dp)" in _lp5:
    fail.append("A-14 lyric offset bar width88 regressed")
if "joinToString" not in _pp5 or '"${it.singer}' in _src("PlayerPane.kt"):
    fail.append("A-15 player subtitle filter-empty regressed")
if "heightIn(min = Contract.SONG_ROW_MIN_HEIGHT_DP.dp)" not in _sh5:
    fail.append("A-16 QuickEntryCard min72 regressed")
if "heightIn(min = Contract.LIBRARY_TILE_MIN_HEIGHT_DP.dp)" \
        not in _code("LibraryPage.kt"):
    fail.append("A-16 LibraryTile min140 regressed")
# A-18: titleLargeEmphasized 须 +Bold/ExtraBold，登记例外仅名次数字一处
_bare_title = 0
for _f in kt_files:
    for _m in re.finditer(r"titleLargeEmphasized", code[_f]):
        _ctx = code[_f][_m.end():_m.end() + 160]
        if "FontWeight.Bold" not in _ctx and \
                "FontWeight.ExtraBold" not in _ctx:
            _bare_title += 1
if _bare_title != 1:
    fail.append(
        f"A-18 bare titleLargeEmphasized x{_bare_title} != 1 "
        "(only SongRow rank number registered exception)")
if all_code.count("SelectionToolbarContent(") < 4:
    fail.append("A-22 SelectionToolbarContent must serve 3 sites + def")
if "icon: ImageVector" not in _cc5 or \
        "STATE_PADDING_VERTICAL_DP" not in _cc5:
    fail.append("A-23 EmptyState icon param / state padding regressed")
if "HERO_TITLE_LINE_HEIGHT_SP" not in _sh5 or \
        "CAROUSEL_TITLE_LINE_HEIGHT_SP" not in _hd5:
    fail.append("A-24 hero/carousel line height regressed")
# 播放中低形态 token（引擎/EAS/封面/存储）
_engine = code[root / "app/src/main/java/com/suiting/car/player/PlayerEngine.kt"]
for _tok in ("toggleShuffle", "toggleRepeat", "seekTargetClamp",
             "clearResolveCaches", "resolveLocks", "lyricJob?.cancel()",
             "equalizerSessionId", "pruneRegistry"):
    if _tok not in _engine:
        fail.append(f"batch5 playback PlayerEngine missing {_tok}")
_bridge5 = code[root / "app/src/main/java/com/suiting/car/eas/CarBridge.kt"]
_binder5 = code[root / "app/src/main/java/com/suiting/car/eas/MusicClientBinder.kt"]
if "data class EasSnapshot" not in _binder5 or \
        "EasNowPlaying.snapshot" not in _bridge5:
    fail.append("C-M14 EAS atomic snapshot regressed")
if "selectedEntryIds" not in _pp5 or "selectedIndices" in _pp5:
    fail.append("C-M18 queue selection entryId identity regressed")
_cover5 = _code("CoverImage.kt")
if "generation++" not in _cover5 or "deferred.isCompleted" not in _cover5:
    fail.append("C-M03 cover generation/dedup guard regressed")
_store5 = code[root / "app/src/main/java/com/suiting/car/data/LibraryStore.kt"]
if "queueSnapshotWindow" not in _store5 or "submitIo" not in _store5:
    fail.append("C-M13/L07 snapshot window/async encode regressed")
# contentDescription=null 计数锁（D-L1）：装饰图标 52 处
# （车机 39 + 手机批3 播放/歌词播放键图标 2 + 手机批4
# 播放全部/收藏动作/播放热门/已关注/查看全部 chevron 5 +
# 手机批5 登录页品牌/扫码/游客/刷新/白卡状态图标 6，
# 语义都在同钮/相邻文字上），新增须逐处核语义并改计数
_null_desc = sum(
    len(re.findall(r"contentDescription\s*=\s*null", code[_f]))
    for _f in kt_files)
if _null_desc != 52:
    fail.append(
        f"contentDescription=null x{_null_desc} != registered 52 "
        "(新增装饰图标须核语义改登记)")


# 发现页签切换必须 slide+fade（只滑 full/8 新旧叠加重影）
_disc = home_discover
_di = _disc.find('label = "discoverTab"')
_dblock = _disc[max(0, _di - 1200):_di] if _di >= 0 else ""
if "fadeIn(" not in _dblock or "fadeOut(" not in _dblock:
    fail.append("discoverTab transitionSpec 缺 fadeIn/fadeOut（只滑不淡叠加重影）")


# 封面滑动跟手+落位动画防回归（动画被改没了实机反馈）
_pp = _src("PlayerPane.kt")
for _tok in ("detectHorizontalDragGestures(", "coverPagerDragOffset(",
             "slowSpatialSpec()", "prevIdx", "nextIdx"):
    if _tok not in _pp:
        fail.append(f"封面滑动动画缺 {_tok}（跟手/落位/邻位兜底）")


# 多选进入完成列表延迟上跳（spacedBy 间距随搜索栏节点移除瞬消）：
# 搜索栏间距必须在 AnimatedVisibility 内容 padding 内随 shrink 收，
# 纵向 bottom / 横向 start 两处缺一即红（2027-01-02 视频逐帧量测）
_scaf_ms = _src("SongListScaffold.kt")
for _tok in ("padding(bottom = Contract.PANE_GAP_DP.dp)",
             "padding(start = Contract.PANE_GAP_DP.dp)"):
    if _tok not in _scaf_ms:
        fail.append(f"多选搜索栏间距未内含 {_tok}（节点移除间距瞬消列表顿跳）")


# 我喜欢磁贴预览封面必须取曲目封面（歌单 coverUrl 常为空，
# 只用它磁贴只剩 +N，2027-01-02 实机）
_lib_ms = _src("LibraryPage.kt")
if "likedCovers" not in _lib_ms or "ensureLikedSongs()" not in _lib_ms:
    fail.append("我喜欢磁贴未取曲目封面 likedCovers/ensureLikedSongs")


# 搜索热搜换行+清词回首页（2027-01-02 实机）
_search = _src("SearchPage.kt")
if _search.count("FlowRow(") < 2 or "LazyRow" in _search:
    fail.append("搜索历史/热搜未换行 FlowRow 或残留 LazyRow 单行裁切")
_home = _src("HomeDiscover.kt")
if "FlowRow(" not in _home or "tagListState" in _home:
    fail.append("发现主题词未换行 FlowRow 或残留横滑定位")
if 'searchedKeyword = ""' not in _search:
    fail.append("清除搜索词未清 searchedKeyword 回搜索首页")


# 手机版批1 壳门禁：宽度切换集中一处、手机 UI 独立包、关键尺寸走合同常量、
# 偏差登记在案（D-P1/D-P11 不称官方）
_phone_dir = root / "app/src/main/java/com/suiting/car/ui/phone"
_phone_code = "\n".join(
    strip_comments(f.read_text(), blank_strings=True)
    for f in sorted(_phone_dir.glob("*.kt"))
)
_shell_code = strip_comments(
    (root / "app/src/main/java/com/suiting/car/ui/Shell.kt").read_text(),
    blank_strings=True,
)
if "isPhoneWidth(maxWidth.value)" not in _shell_code:
    fail.append("phone width switch missing in Shell.kt (isPhoneWidth)")
if _phone_code.count("NavigationBar(") != 1:
    fail.append("phone shell must use exactly one official NavigationBar")
for _const in (
    "PHONE_BREAKPOINT_DP", "PHONE_NAV_BAR_HEIGHT_DP",
    "PHONE_MINI_HEIGHT_DP", "PHONE_MINI_MARGIN_DP",
    "PHONE_MINI_GAP_DP", "PHONE_MINI_PROGRESS_DP",
    "PHONE_CAROUSEL_WIDTH_DP", "PHONE_CAROUSEL_HEIGHT_DP",
    "PHONE_PLAYER_COVER_DP",
):
    if f"Contract.{_const}" not in _phone_code and _const != "PHONE_BREAKPOINT_DP":
        fail.append(f"phone constant {_const} not used in ui/phone")
if "PHONE_BREAKPOINT_DP" not in _phone_code:
    fail.append("PHONE_BREAKPOINT_DP not used by isPhoneWidth")
_phone_dev = contract.get("phoneDeviations", [])
if not any(d.startswith("D-P1") for d in _phone_dev) or not any(
    d.startswith("D-P11") for d in _phone_dev
):
    fail.append("phoneDeviations must register D-P1 and D-P11")

# 手机版批2 内容页门禁：四页做实（无占位页残留）、批2 尺寸走合同
# 常量、tab 转场 slide+fade、音质副标题禁 Wi-Fi 假口径（D4）、
# 首页共享 loader 双端共用（车机/手机各一份即红）
for _const in (
    "PHONE_FEATURE_CARD_HEIGHT_DP", "PHONE_PLAYLIST_COVER_DP",
    "PHONE_GRID_GAP_DP", "PHONE_CARD_PLAY_BUTTON_DP",
    "PHONE_LIBRARY_TILE_MIN_HEIGHT_DP", "PHONE_ARTIST_AVATAR_DP",
    "PHONE_EQ_TRACK_HEIGHT_DP",
):
    if f"Contract.{_const}" not in _phone_code:
        fail.append(f"phone batch2 constant {_const} not used in ui/phone")
if "PhonePlaceholderPage" in _phone_code:
    fail.append("phone placeholder page remains (batch2 must be real)")
for _tok in ("PrimaryTabRow(", "slideInHorizontally(", "fadeIn(",
             "fadeOut(", "FlowRow("):
    if _tok not in _phone_code:
        fail.append(f"phone batch2 missing {_tok} (tab/flow layout)")
_phone_raw = "\n".join(
    f.read_text() for f in sorted(_phone_dir.glob("*.kt"))
)
# 自查批B H2：假口径禁词扩全 main（旧只扫 ui/phone 的
# 「优先 Wi-Fi」，共享菜单「自动（按网络）」漏网车机同受影响）。
# 剥注释保字符串：注释里否定句提及不算，界面文案命中即红。
_main_str_code = "\n".join(
    strip_comments(f.read_text())
    for f in sorted((root / "app/src/main/java").rglob("*.kt"))
)
for _fake in (
    "按网络", "优先 Wi-Fi", "优先Wi-Fi", "优先 WiFi", "优先WiFi",
    "Wi-Fi 优先", "WiFi 优先", "按流量", "流量分档", "省流量",
):
    if _fake in _main_str_code:
        fail.append(
            f"quality fake claim {_fake!r} in main strings "
            "(audit batchB H2, engine auto=lossless-first downgrade)"
        )
if "自动（无损优先逐档降）" not in _main_str_code:
    fail.append("quality auto true label missing (batchB H2)")
_home_discover_code = strip_comments(
    (root / "app/src/main/java/com/suiting/car/ui/HomeDiscover.kt")
    .read_text(), blank_strings=True)
if "loadHomeContent(" not in _home_discover_code or \
        "loadHomeContent(" not in _phone_code:
    fail.append("home loader not shared by car+phone (HomeLoader)")

# 手机版批3 播放门禁：三封面分页/歌词页/抽屉宿主/迷你滑切
# 真接线（token 在剥注释代码里，注释提名不算数）、批3 尺寸
# 走合同常量、偏差 D-P3/D-P12/D-P13 登记在案
for _const in (
    "PHONE_PLAYER_COVER_PEEK_DP", "PHONE_PLAYER_COVER_SPACING_DP",
    "PHONE_MINI_SWIPE_THRESHOLD_DP", "PHONE_LYRIC_PLAY_BUTTON_DP",
    "PHONE_LYRIC_HEADER_EXCLUDE_DP",
    "PHONE_LYRIC_FOOTER_EXCLUDE_DP",
):
    if f"Contract.{_const}" not in _phone_code:
        fail.append(f"phone batch3 constant {_const} not used in ui/phone")
for _tok in (
    "HorizontalPager(", "PageSize.Fixed(",
    "beyondViewportPageCount = 1", "currentPageOffsetFraction",
    "phoneCoverPagerDecision(", "settledPage",
    "PhoneLyricPage(", "showOffsetToolbar = false",
    "lineSeekEnabled = false", "phoneLayout = true",
    "detectHorizontalDragGestures(", "phoneMiniSwipeDecision(",
    "LocalOpenLogin provides",
    "QueueSheet(", "EqualizerSheet(",
):
    if _tok not in _phone_code:
        fail.append(f"phone batch3 missing {_tok} (player/lyric/mini wiring)")
if not (_phone_dir / "PhoneLyric.kt").exists():
    fail.append("phone batch3 PhoneLyric.kt missing")
# 抽屉宿主：AdaptiveBottomSheet 定义在 CanvasOverlay 且手机
# 走官方 ModalBottomSheet；队列/音效/加入歌单三抽屉都调用它
_overlay_code = _code("CanvasOverlay.kt")
if "fun AdaptiveBottomSheet(" not in _overlay_code or \
        "ModalBottomSheet(" not in _overlay_code:
    fail.append("AdaptiveBottomSheet/ModalBottomSheet host missing in CanvasOverlay")
for _sheet_file in ("PlayerPane.kt", "SettingsPage.kt", "LibrarySheets.kt"):
    if "AdaptiveBottomSheet(" not in _code(_sheet_file):
        fail.append(f"phone batch3 {_sheet_file} sheet not on AdaptiveBottomSheet")
# 工具行定稿顺序 歌词/音质/音效/队列（图标 token 先后）
_player_raw = (_phone_dir / "PhonePlayer.kt").read_text()
_tool_order = [
    _player_raw.find(_icon)
    for _icon in ("Filled.Lyrics", "Filled.HighQuality",
                  "Filled.GraphicEq", "Filled.QueueMusic")
]
if -1 in _tool_order or _tool_order != sorted(_tool_order):
    fail.append("phone batch3 tool order must be 歌词/音质/音效/队列")
# 歌曲行菜单宿主：手机各页 SongRow 须传下一首/艺人/专辑
for _tok in ("onPlayNext", "onOpenArtist", "onOpenAlbum"):
    if _phone_code.count(_tok) < 2:
        fail.append(f"phone batch3 SongRow {_tok} missing on a phone page")
for _dev in ("D-P3", "D-P12", "D-P13"):
    if not any(d.startswith(_dev) for d in _phone_dev):
        fail.append(f"phoneDeviations must register {_dev} (batch3)")

# 手机版批4 二级页门禁：导航栈/底栏隐藏/详情路由真接线、
# 批4 标注清零（只剩批5 登录标注）、批4 尺寸走合同常量、
# 偏差 D-P14/D-P15 登记在案
for _const in (
    "PHONE_HERO_HEIGHT_DP", "PHONE_TOOL_ICON_DP",
    "PHONE_MULTI_BAR_HEIGHT_DP", "PHONE_COLLECTED_COVER_DP",
):
    if f"Contract.{_const}" not in _phone_code:
        fail.append(f"phone batch4 constant {_const} not used in ui/phone")
for _tok in (
    "phoneRoutePush(", "phoneRoutePop(", "phoneBottomBarVisible(",
    "LocalPhoneOpenRoute provides", "PhoneRoutePage(",
    "PhoneSongListScaffold(", "PhoneMultiSelectBar(",
    "phoneFeaturedRanks(", "phoneCollectedFilter(",
    "RouteKind.RankMore", "RouteKind.PersonalFm",
    "RouteKind.CollectedPlaylists", "RouteKind.CollectedAlbums",
    "RouteKind.Follows", "RouteKind.Account",
    "songArtistRoute(", "songAlbumRoute(", "playlistRoute(",
    "PhoneCreatePlaylistDialog(",
):
    if _tok not in _phone_code:
        fail.append(f"phone batch4 missing {_tok} (secondary wiring)")
if "batch4Notice" in _phone_raw or "批4施工中" in _phone_raw:
    fail.append("phone batch4 label remains (must be real routes)")
for _f in ("PhoneDetail.kt", "PhoneLibraryDetail.kt"):
    if not (_phone_dir / _f).exists():
        fail.append(f"phone batch4 {_f} missing")
for _dev in ("D-P14", "D-P15"):
    if not any(d.startswith(_dev) for d in _phone_dev):
        fail.append(f"phoneDeviations must register {_dev} (batch4)")

# 手机版批5 登录与收尾门禁：批5 标注清零、短信首选+扫码四态
# 真接线（复用车机网关/状态机）、继续播放三分支、通知权限
# 首次播放请求、MediaSession 元数据完整、深色无硬编码色
if "batch5LoginNotice" in _phone_raw or "批5施工中" in _phone_raw \
        or "登录功能批5" in _phone_raw:
    fail.append("phone batch5 label remains (login must be real)")
if not (_phone_dir / "PhoneLogin.kt").exists():
    fail.append("phone batch5 PhoneLogin.kt missing")
for _const in ("PHONE_LOGIN_LOGO_DP", "PHONE_QR_STATE_ICON_DP"):
    if f"Contract.{_const}" not in _phone_code:
        fail.append(f"phone batch5 constant {_const} not used in ui/phone")
for _tok in (
    "PhoneLoginPage(", "phoneSmsMobileValid(", "phoneSmsCodeValid(",
    "phoneQrPhase(", "sendSmsCode(", "loginByMobile(",
    "LoginStateMachine(", "LocalOpenLogin.current",
    "phoneStartupDecision(", "PhoneStartupDecision.AutoPlay",
    "PhoneStartupDecision.AskConfirm", "phoneContinuePlayText(",
    "engine.clearQueue(", "PhoneGuestState(",
):
    if _tok not in _phone_code:
        fail.append(f"phone batch5 missing {_tok} (login/startup wiring)")
# 批E：通知引导卡抽共享件，系统设置跳转 token 在共享文件核
_notif_code = strip_comments(
    (root / "app/src/main/java/com/suiting/car/ui"
     / "NotificationPermission.kt").read_text(), blank_strings=True)
if "ACTION_APP_NOTIFICATION_SETTINGS" not in _notif_code:
    fail.append("phone batch5 missing ACTION_APP_NOTIFICATION_SETTINGS"
                " (shared guide card)")
if _phone_code.count("LocalOpenLogin.current") < 5:
    fail.append("phone batch5 guest entries must open login page")
if "Color(0x" in _phone_raw:
    fail.append("phone hardcoded hex color (dark token leak)")
for _dev in ("D-P5", "D-P7"):
    if not any(d.startswith(_dev) for d in _phone_dev):
        fail.append(f"phoneDeviations must register {_dev} (batch5)")
# 共享路径：冷启不请求通知权限、首次播放请求、元数据完整
_main_code = strip_comments(
    (root / "app/src/main/java/com/suiting/car/MainActivity.kt")
    .read_text(), blank_strings=True)
if "POST_NOTIFICATIONS" in _main_code:
    fail.append("notification permission must not request at cold start")
if "POST_NOTIFICATIONS" not in _shell_code:
    fail.append("notification permission first-play request missing in Shell")
_engine_code = strip_comments(
    (root / "app/src/main/java/com/suiting/car/player/PlayerEngine.kt")
    .read_text(), blank_strings=True)
for _tok in ("setTitle(", "setArtist(", "setAlbumTitle(",
             "setArtworkUri(", "setDisplayTitle(", "fun clearQueue("):
    if _tok not in _engine_code:
        fail.append(f"batch5 engine missing {_tok} (metadata/clear)")

# 手机版自查修复批A 底部 inset 家族门禁：统一策略真接线
# （H3 二级页底距/中3 Snackbar+seq/中13 IME 差额/中14 底栏
# heightIn/低5 多选浮动卡），防回退固定高/贴底/同文案不重弹
if "PHONE_SNACKBAR_MIN_BOTTOM_DP" not in _phone_code:
    fail.append("phone batchA snackbar min-bottom constant not used in ui/phone")
for _tok in (
    "rememberPhoneBottomInsets(",
    "phoneChromeBottomSpacerDp(",
    "phoneSnackbarBottomDp(",
    "phoneContentImePaddingDp(",
    "phoneFullScreenBottomClearanceDp(",
    "nextPhoneNotice(",
    "WindowInsets.navigationBars",
    "WindowInsets.ime",
):
    if _tok not in _phone_code:
        fail.append(f"phone batchA missing {_tok} (bottom inset strategy)")
if "Modifier.height(\n                            Contract.PHONE_NAV_BAR_HEIGHT_DP" in _phone_code \
        or ".height(Contract.PHONE_NAV_BAR_HEIGHT_DP" in _phone_code:
    fail.append("phone batchA nav bar fixed height regression (must be heightIn min)")
if "heightIn(" not in _phone_code or "PHONE_NAV_BAR_HEIGHT_DP.dp" not in _phone_code:
    fail.append("phone batchA nav bar heightIn(min=80) missing")
if not any("batchA" in d for d in _phone_dev):
    fail.append("phoneDeviations must register audit-fix batchA inset strategy")
if not any(d.startswith("D-P14") and "floating rounded card" in d for d in _phone_dev):
    fail.append("D-P14 must register floating-card form (batchA low5)")

# 手机版自查修复批B 假空/假成功门禁：错误上提唯一消费、
# 换一批轮换窗口、发现失败不缓存、搜索恢复重拉、关注错误、
# 首页部分失败合并——接线 token 在剥注释代码里才算数
for _tok in (
    "phonePlaybackErrorNotice(",
    "phoneRotatedWindow(",
    "phoneNextRotationOffset(",
    "pendingRotation",
    "discoverShouldCacheLoaded(",
    "discoverTabLoading(",
    "radioLoadOutcome(",
    "searchNeedsRestore(",
    "resultsForKeyword",
    "tagGroupsError",
    "followsError",
    "mergeHomeRefresh(",
    "homePartialFailureNotice(",
):
    if _tok not in _phone_code:
        fail.append(f"phone batchB missing {_tok} (fake-empty fix wiring)")
_player_phone_code = strip_comments(
    (_phone_dir / "PhonePlayer.kt").read_text(), blank_strings=True)
if "clearError(" in _player_phone_code:
    fail.append(
        "phone batchB player page re-consumes playback error "
        "(must be PhoneShell single consumer, no double notice)"
    )
if "albumsLoaded = true" in _phone_code and \
        _phone_code.count("discoverShouldCacheLoaded(") < 2:
    fail.append("phone batchB discover loaded set without success gate")
for _shared_file, _toks in (
    ("HomeLoader.kt", ("failedSections", "mergeHomeRefresh(",
                       "recommendedPoolOf(")),
    ("AccountHub.kt", ("followsSyncError(", "followsError")),
    ("HomeDiscover.kt", ("discoverShouldCacheLoaded(",
                         "radioLoadOutcome(", "mergeHomeRefresh(")),
    ("SearchPage.kt", ("searchNeedsRestore(", "resultsForKeyword")),
    ("DetailPages.kt", ("radioLoadOutcome(",)),
    ("LibraryPage.kt", ("followsError",)),
):
    _shared_code = strip_comments(
        (root / "app/src/main/java/com/suiting/car/ui" / _shared_file)
        .read_text(), blank_strings=True)
    for _tok in _toks:
        if _tok not in _shared_code:
            fail.append(
                f"batchB shared {_shared_file} missing {_tok} "
                "(car+phone same fake-empty fix)"
            )
if not any("batchB" in d for d in _phone_dev):
    fail.append("phoneDeviations must register audit-fix batchB")
if not any(d.startswith("D-P11") and "6" in d for d in _phone_dev):
    fail.append("D-P11 must register single-column 6 songs (batchB low11)")

# 手机版自查修复批C 状态语义门禁：返回层级内层先行+壳层
# 五档、瞬时态禁 saveable、pop removeState、登录零
# saveable（验证码/手机号不进 savedState）、搜索世代号
# 双端、详情缓存四页接线——token 在剥注释代码里才算数
for _tok in (
    "phoneShellBackAction(",
    "PhoneShellBackAction.GoHome",
    "phoneDetailBackAction(",
    "phoneSearchBackToInitial(",
    "resetToInitial(",
    "phoneRouteStateKey(",
    "removeState(",
    "SearchGeneration",
    "searchGeneration.next()",
    "searchGeneration.accepts(generation)",
    "searchGeneration.invalidate()",
    "PhoneDetailCache.store.get(",
    "PhoneDetailCache.store.put(",
    "PhoneDetailCache.clear()",
    "phoneDetailCacheKey(",
    "phoneDetailCacheIdentity(",
    "PhonePlaylistDetailPayload",
    "PhoneAlbumDetailPayload",
    "PhoneArtistDetailPayload",
    "PhoneRankDetailPayload",
):
    if _tok not in _phone_code:
        fail.append(f"phone batchC missing {_tok} (state semantics wiring)")
# 瞬时态不得回潮 rememberSaveable（多选/筛选/弹窗/子态）
import re as _re_c
for _name in (
    "selecting", "selectAll", "selectedKeys", "excludedKeys",
    "filterOpen", "filterQuery", "sortMenuOpen",
    "addToPlaylistOpen", "creating", "clearing", "loggingOut",
    "showNotes", "showLyric", "showQr", "mobile", "code",
    "countdown",
):
    if _re_c.search(rf"var {_name} by rememberSaveable", _phone_code):
        fail.append(
            f"phone batchC transient {_name} back to rememberSaveable "
            "(must stay remember, pop/resurrect leak)"
        )
_login_phone_code = strip_comments(
    (_phone_dir / "PhoneLogin.kt").read_text(), blank_strings=True)
if "rememberSaveable" in _login_phone_code:
    fail.append(
        "phone batchC PhoneLogin must have zero rememberSaveable "
        "(mobile/code plaintext must not enter savedInstanceState)"
    )
# 内层 BackHandler 覆盖：详情/搜索/登录/发现/设置/播放各在场
for _file in (
    "PhoneDetail.kt", "PhoneSearch.kt", "PhoneLogin.kt",
    "PhoneDiscover.kt", "PhoneSettings.kt", "PhonePlayer.kt",
    "PhoneShell.kt",
):
    _code_c = strip_comments(
        (_phone_dir / _file).read_text(), blank_strings=True)
    if "BackHandler(" not in _code_c:
        fail.append(f"phone batchC {_file} missing inner BackHandler")
# 车机搜索同世代号（共享 SearchGeneration 定义+接线）
_search_car_code = strip_comments(
    (root / "app/src/main/java/com/suiting/car/ui/SearchPage.kt")
    .read_text(), blank_strings=True)
for _tok in (
    "class SearchGeneration",
    "searchGeneration.next()",
    "searchGeneration.accepts(generation)",
    "searchGeneration.invalidate()",
    "searchNeedsRestore(",
    "resultsForKeyword",
):
    if _tok not in _search_car_code:
        fail.append(
            f"batchC car SearchPage missing {_tok} "
            "(search race generation, batchB restore kept)"
        )
if not any("audit-fix batchC" in d for d in _phone_dev):
    fail.append("phoneDeviations must register audit-fix batchC")

# 手机版自查修复批D 拍板数值形态门禁：轮播几何/标题20/
# 胶囊A/设置手机化/来源状态/Hero顶scrim/标注文案清零
for _tok in (
    "phoneCarouselCardWidthDp(",
    "phoneCarouselPeekDp(",
    "phonePageTitleFontSp(",
    "phonePlayerHeaderTexts(",
    "phoneQueueSource(",
    "phoneRouteHeroEdgeToEdge(",
    "HeroTopScrim(",
    "phoneLyricFontScaleStep(",
    "phoneGreetingSubtitle(",
    "PhoneMediaRow(",
    "phoneCompact = true",
    "PHONE_SETTINGS_ROW_MIN_HEIGHT_DP",
    "PHONE_DIALOG_WIDTH_DP",
    "PHONE_QR_CARD_DP",
    "PHONE_MENU_WIDTH_DP",
    "PHONE_ARTIST_HERO_HEIGHT_DP",
):
    if _tok not in _phone_code:
        fail.append(f"phone batchD missing {_tok} (ruled values wiring)")
for _const in (
    "PHONE_SECONDARY_TITLE_SP", "PHONE_SECTION_TITLE_SP",
    "PHONE_MINI_TITLE_SP", "PHONE_CAROUSEL_PLAY_BUTTON_DP",
    "PHONE_SETTINGS_SEARCH_HEIGHT_DP",
    "PHONE_DIALOG_BUTTON_HEIGHT_DP", "PHONE_QUEUE_SHEET_HEIGHT_DP",
    "PHONE_RANK_NUMBER_WIDTH_DP", "PHONE_SONG_ROW_SUBTITLE_SP",
    "PHONE_SONG_ROW_MIN_HEIGHT_DP", "PHONE_LIBRARY_AVATAR_DP",
    "PHONE_NEW_SONG_CARD_WIDTH_DP",
):
    if _const not in _phone_code and \
            _const not in ("PHONE_QUEUE_SHEET_HEIGHT_DP",
                           "PHONE_RANK_NUMBER_WIDTH_DP",
                           "PHONE_SONG_ROW_MIN_HEIGHT_DP"):
        fail.append(f"phone batchD constant {_const} not used in ui/phone")
# 标注文案清零：设计标注不进 UI 字符串（全 main）
_main_raw_d = "\n".join(
    strip_comments(f.read_text())
    for f in sorted((root / "app/src/main/java").rglob("*.kt"))
)
for _bad in ("名次 1–3 主色强调", "D-P6/D-P8", "自查全修收尾"):
    if _bad in _main_raw_d:
        fail.append(f"phone batchD design-annotation copy remains: {_bad}")
# 共享件默认值守车机：SongRow/SettingsRow/SearchBar/Menu/Queue
for _file, _toks in (
    ("ContentCommon.kt", ("phoneCompact: Boolean = false", "HeroTopScrim(")),
    ("SharedComponents.kt", ("minHeightDp: Int = Contract.SETTINGS_ROW_MIN_HEIGHT_DP",)),
    ("CanvasOverlay.kt", ("widthDp: Int = Contract.MENU_WIDTH_DP",
                          "heightDp: Int = Contract.SEARCH_BAR_HEIGHT_DP")),
    ("PlayerPane.kt", ("phoneLayout: Boolean = false", "420.dp")),
    ("SettingsPage.kt", ("phoneLayout: Boolean = false",)),
):
    _code_d = strip_comments(
        (root / "app/src/main/java/com/suiting/car/ui" / _file)
        .read_text(), blank_strings=True)
    for _tok in _toks:
        if _tok not in _code_d:
            fail.append(
                f"batchD shared {_file} missing {_tok} "
                "(car default must stay)"
            )
_engine_d = strip_comments(
    (root / "app/src/main/java/com/suiting/car/player/PlayerEngine.kt")
    .read_text(), blank_strings=True)
if "data class QueueSource" not in _engine_d or \
        "queueSource" not in _engine_d:
    fail.append("batchD engine queue source state missing")
if not any("audit-fix batchD" in d for d in _phone_dev):
    fail.append("phoneDeviations must register audit-fix batchD")
if not any("capsule A" in d for d in _phone_dev):
    fail.append("D-P1 must register capsule A final form (batchD)")
if not any("hero edge-to-edge" in d for d in _phone_dev):
    fail.append("phoneDeviations must register hero top scrim (batchD device-added)")

# 批E 共享层：中9 前台才请求 / 中10 世代串行 / 离线文案统一 / 引导双端
_shell_e = strip_comments(
    (root / "app/src/main/java/com/suiting/car/ui/Shell.kt").read_text(),
    blank_strings=True)
for _tok in ("shouldRequestNotificationPermission",
             "rememberActivityResumed"):
    if _tok not in _shell_e:
        fail.append(f"batchE Shell missing {_tok} (mid9 foreground-only)")
_store_e = strip_comments(
    (root / "app/src/main/java/com/suiting/car/data/LibraryStore.kt")
    .read_text(), blank_strings=True)
for _tok in ("queueGeneration", "queueSnapshotWriteAllowed"):
    if _tok not in _store_e:
        fail.append(f"batchE LibraryStore missing {_tok} (mid10 generation)")
_engine_e = strip_comments(
    (root / "app/src/main/java/com/suiting/car/player/PlayerEngine.kt")
    .read_text(), blank_strings=True)
for _tok in ("stopService", "clearNowPlaying", "queueSource = null"):
    if _tok not in _engine_e:
        fail.append(f"batchE clearQueue missing {_tok} (mid10 residual)")
if not (root / "app/src/main/java/com/suiting/car/data"
        / "NetworkStatus.kt").exists():
    fail.append("batchE NetworkStatus.kt missing (offline awareness)")
_main_e = "\n".join(
    strip_comments(f.read_text())
    for f in sorted((root / "app/src/main/java").rglob("*.kt")))
if "检查网络后重试" in _main_e:
    fail.append("batchE legacy check-network wording remains in main")
for _file in ("ui/SettingsPage.kt", "ui/phone/PhoneSettings.kt"):
    _code_e = strip_comments(
        (root / "app/src/main/java/com/suiting/car" / _file).read_text(),
        blank_strings=True)
    if "NotificationPermissionGuideCard" not in _code_e:
        fail.append(f"batchE {_file} missing permission guide card")
if not any("audit-fix batchE" in d for d in _phone_dev):
    fail.append("phoneDeviations must register audit-fix batchE")

if fail:
    print("CONTRACT GATE FAIL:")
    for f in fail:
        print(" -", f)
    sys.exit(1)
print(
    f"contract gate ok: {len(contract['constants'])} constants "
    f"({len(via_default)} viaDefault), seed/style/spec exact, "
    f"hardcoded dp whitelist ({len(exceptions)} exceptions), "
    "shapeLadder/deviations/scaling/insets, motion expressive six specs, "
    "registeredGaps, sync gate wiring, componentSpecs/typography/spacing, "
    "batch1/2/3/4 assertions + batch5 mid-low/gate-use + batch4 registrations/shared-unique/"
    "bare-scroll/leadingIcon/key/dp-px/form gates + batch4C/D + batch4-UI"
)
