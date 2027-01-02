#!/usr/bin/env bash
# 门禁④ 交付前自查：合同 + 假控件 + 版本单一源（格式/重复）+ UPDATE_NOTES 本版段 + 无假核验
set -euo pipefail
cd "$(dirname "$0")/.."
python3 scripts/check_contract.py
python3 scripts/check_fake_controls.py
python3 scripts/check_fake_controls.py --self-test
python3 scripts/check_gate_strength.py
python3 scripts/check_gate_strength.py --self-test

# 版本单一源：version.properties 恰一处 versionCode/versionName，格式合法、无重复键；
# app/build.gradle.kts 不得硬编码版本号（必须读 versionProps）。
python3 - <<'PY'
import pathlib, re, sys
lines = [l.strip() for l in pathlib.Path("version.properties").read_text().splitlines()
         if l.strip() and not l.strip().startswith("#")]
keys = [l.split("=", 1)[0].strip() for l in lines if "=" in l]
fail = []
for key in ("versionCode", "versionName"):
    if keys.count(key) != 1:
        fail.append(f"version.properties: {key} must appear exactly once, found {keys.count(key)}")
dup = sorted({k for k in keys if keys.count(k) > 1})
if dup:
    fail.append(f"version.properties: duplicate keys {dup}")
props = dict(l.split("=", 1) for l in lines if "=" in l)
vc = props.get("versionCode", "").strip()
vn = props.get("versionName", "").strip()
if not re.fullmatch(r"[1-9]\d*", vc):
    fail.append(f"versionCode format invalid: {vc!r} (positive integer)")
if not re.fullmatch(r"\d+\.\d+\.\d+", vn):
    fail.append(f"versionName format invalid: {vn!r} (x.y.z)")
gradle = pathlib.Path("app/build.gradle.kts").read_text()
if re.search(r"versionCode\s*=\s*\d", gradle) or re.search(r'versionName\s*=\s*"', gradle):
    fail.append("app/build.gradle.kts hardcodes versionCode/versionName (single source is version.properties)")

# UPDATE_NOTES 本版段：恰一个 ## 标题且就是本版，正文非空（防旧版说明堆叠进 Release）。
notes = pathlib.Path("UPDATE_NOTES.md").read_text().splitlines()
headings = [l.strip() for l in notes if l.startswith("## ")]
if headings != [f"## 本版 {vn}"]:
    fail.append(f"UPDATE_NOTES.md headings {headings} != ['## 本版 {vn}'] (only current version section)")
body = [l for l in notes[1:] if l.strip()] if notes else []
if len(body) < 1:
    fail.append("UPDATE_NOTES.md current-version section is empty")
if fail:
    print("PREFLIGHT FAIL:")
    for item in fail:
        print(" -", item)
    sys.exit(1)
print(f"version ok: versionCode={vc} versionName={vn}, UPDATE_NOTES current section only")
PY

# 无假核验：禁 || true 全写法、; true、|| echo 吞失败、continue-on-error、
# if: always() 掩盖失败。扫 workflow + scripts（排除本文件模式串本身）。
# set +e 仅许与 exit $CODE 配对（单测步抓日志后如实退出），裸 set +e 红。
if grep -rnE '\|\|[[:space:]]*(true|:|exit[[:space:]]+0|echo)([[:space:]]|;|$)' \
    .github/workflows/ scripts/check_contract.py scripts/check_fake_controls.py scripts/check_gate_strength.py; then
  echo "FAIL: failure-swallowing || true/echo form in workflow/scripts"; exit 1
fi
if grep -rnE ';[[:space:]]*true([[:space:]]|;|$)' \
    .github/workflows/ scripts/check_contract.py scripts/check_fake_controls.py scripts/check_gate_strength.py; then
  echo "FAIL: failure-swallowing '; true' in workflow/scripts"; exit 1
fi
if grep -rnE 'continue-on-error:[[:space:]]*true|if:[[:space:]]*always\(\)' .github/workflows/; then
  echo "FAIL: continue-on-error/always() masks failure in workflow"; exit 1
fi
if grep -rn 'set +e' .github/workflows/ scripts/check_contract.py scripts/check_fake_controls.py scripts/check_gate_strength.py \
    | grep -v 'exit \$CODE' >/dev/null; then
  if ! grep -rq 'exit \$CODE' .github/workflows/; then
    echo "FAIL: bare set +e without exit \$CODE pairing"; exit 1
  fi
fi
echo "preflight ok"
