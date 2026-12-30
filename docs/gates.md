# 四层机器门禁（随听先行）

1. 合同进仓库 CI 验：docs/contract.json + scripts/check_contract.py（代码常量不一致红）；协议映射单测模拟原版响应（kugou/ui 测试）。
2. 假控件机器拦：scripts/check_fake_controls.py（空 onClick/未标注 TODO/占位无批次提示红）。
3. 构建链双向断言：workflow 内签名指纹比对 contract.json、版本单调（与上一 Release tag 比）、同版覆盖拒绝（tag 已存在且非本次则失败）、核验真失败（禁 || true，preflight 扫）、CI 跑单测+黄金测试。
4. 交付前自查：scripts/preflight.sh，结果附交付汇报；凌晨自查只作复核。

