#!/usr/bin/env bash
# 门禁④ 交付前自查：合同 + 假控件 + 版本单一源 + 无假核验
set -euo pipefail
cd "$(dirname "$0")/.."
python3 scripts/check_contract.py
python3 scripts/check_fake_controls.py
grep -q '^versionCode=' version.properties
grep -q '^versionName=' version.properties
if grep -rn '|| true' .github/workflows/; then echo "FAIL: || true in workflow"; exit 1; fi
echo "preflight ok"
