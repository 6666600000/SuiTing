# 四层机器门禁（随听先行）

1. 合同进仓库 CI 验：docs/contract.json + scripts/check_contract.py。注释/字符串剥离后解析（注释里写常量不算）；每常量定义恰一处、数值相等、双向覆盖，且至少一处真实引用或 viaDefault 登记（靠官方组件默认值，核组件确在用，登记过期红）；硬编码 dp 白名单扫描（间距/图标档 ≤36 字面量须在档内，更大须用 Contract 常量或按 file+value+count 登记例外）；种子色/Fidelity/SPEC_2021 三处默认值精确赋值查；shapeLadderDp 与 SHAPE_* 常量/Theme 绑定/字面量圆角交叉核，deviations/scaling/insets 字段校验（含 Shell safeDrawing 避让 + MainActivity enableEdgeToEdge 落地核）。协议映射单测模拟原版响应（kugou/ui 测试）。
2. 假控件机器拦：scripts/check_fake_controls.py。多行空事件 lambda（一切 onXxx = {}，含 { Unit }）、空 clickable{}、写死 enabled=false、未标注 TODO/FIXME、占位文案无批次号，全部红；合法占位须同处 PLACEHOLDER(批N) 标注 + 同文件界面文案 Text("...批N...") 明示同一批次。
3. 构建链双向断言：workflow 内版本单调（versionName 与上一 tag 比、versionCode 与上一 tag 的 version.properties 比对必须递增，读不到直接红）、同版覆盖拒绝（tag 已存在则失败）、UPDATE_NOTES 本版段校验（恰一节且标题为本版）、APK 核验验包名+versionCode+versionName、release 形态 CI 验证（assembleRelease 出包 + 身份/签名/非 debuggable，只验不发，交付仍 debug 形态）、核验真失败（禁 || true 全写法与 continue-on-error，preflight 扫）、CI 跑单测+黄金测试。签名指纹比对 contract.json 只防误签/换钥匙漂移：密钥与口令在公开仓内，指纹不具防伪意义（自查 2026-12-31 表述更正）。
4. 交付前自查：scripts/preflight.sh（合同 + 假控件 + 版本单一源格式/重复查 + UPDATE_NOTES 本版段 + 禁 || true 全写法扫），结果附交付汇报；凌晨自查只作复核。

## 自查全修 B 段（2026-12-31，本地未推未升版）

- 动效纠轨：MaterialExpressiveTheme(motionScheme=MotionScheme.expressive())，删自研 SuiTingMotion standard 数值令牌；六档数值进 contract.json motion，check_contract 对官方 expressive 真值表 + 六档真取用 + 禁 spring(stiffness=) 自研令牌 + Shell AnimatedContent 换页。分轨：位移/尺寸 spatial，alpha/颜色 effects。
- 同步开关真停：refreshAll/refreshPlaylists 读 shouldSync(prefs.syncPlaylists, manual)，自动入口关掉不发请求，手动入口（同步键/重试/开开关/变更回读）放行；单测 SyncPolicyTest 覆盖两态；check_contract 核接线。
- 发现四页签：官方 ButtonGroup+ToggleButton 连接组（S40，合同 BUTTON_GROUP_HEIGHT_DP）；专辑接 top_album、歌手接 singer_list（请求逐字对原版 rust，响应防御式解析，实机待验），电台嵌入既有 RadioPage。
- 艺人页：关注状态读 follow_list 真数据（已关注明示）；关注/取关写接口、粉丝数、相似歌手原版无接口，登记 contract.json registeredGaps，不做假按钮。
- C 段待改清单已在 0.7.0 升版时完成：UPDATE_NOTES 动效表述更正为 expressive 原生六档，audit S-17/S-20/S-27 同步更新。

## 自查全修 C 段（2026-12-31，0.7.0）

- 合同覆盖补齐：形状 32/48/full、componentSpecs（ButtonGroup/SplitButton/
  按钮档/Card 圆角/Slider 轨/图标档/菜单/弹窗/抽屉/缓存档）、typography
  字阶表、spacing 内边距、material3 1.5.0/BOM 2026.11.01 锁定登记，
  check_contract 对脚本内官方真值表校验，改合同数值即红。
- 中/低全项落地见 UPDATE_NOTES 0.7.0；登记保留项（IME/手机触控/
  fontScale/cleartext 运行时域名/封面压字/二维码白卡/FM thumb_down
  本地动作/缓存旧档迁移）进 contract.json registeredGaps。

## 批1共享件形态门禁（2027-01-01，本地未推未升版）

- `SharedComponents.kt` 为 pane padding、SettingsCard/Row、AccountCard、toolbtn/tonal大档/Hero按钮/SplitPlayButton、HeroHeader/HeroBar、CanvasMenuItem/QualityMenuItems、CanvasDialogScaffold/ConfirmDialog 的唯一实现；`check_contract.py` 逐件断言定义恰一处且落点正确。
- 旧件禁用词：`CanvasDropdownMenuItem`、`SectionLabel`、多选底部栏“播放所选”不得以代码形态残留；官方 `DropdownMenuItem`/`SplitButtonLayout` 只许在共享件，`DropdownMenu` 容器只许在 `CanvasOverlay.kt`。
- pane 统一断言：页面不得 `.padding(32.dp)` 自填、不得纵向 `spacedBy(20.dp)` 自填 pane gap；rail 断言 `railOwner`、指示器 `animateDpAsState`、`selectable` 与 `Role.Tab` 选中语义齐备，二级页不熄灭选中。

## 手机版自查批F 门禁补强（2027-01-02，本地未推未升版）

- `scripts/check_gate_strength.py` 进 preflight（+自测）：符号交叉扫描（本仓 import 定义在场、main+test 裸调用未解析红、未用 import 红；拦 0.7.92 删函数残留类。真编译本地无 JDK 不可行，CI 单测步仍为真编译门禁；成员调用/类型推断不查）、轮播几何公式 token+数值断言（368→316/露邻40）、命名色计数锁（contract `namedColorExceptions` file+color+exact count）、共享件签名默认值=车机原值逐个断言、D-P 登记双向无孤儿+数值抽查、合同外 const 调用点>0。
- 假控件补强：占位语义字符串扩任意字面量（只弹提示占位 handler 拦）、只读 Switch/Checkbox/RadioButton null handler 计数锁 0；乐观成功静态不可判登记。
- 未用 import 清 34 处。CI lint 步/警告升 error 未加：本地无 JDK 验不了 lint 基线，盲加可能因无关错误红 CI，登记待拍板（preflight 未用 import 扫描先覆盖残留类）。
- 自查销账汇总：`docs/audit-2027-01-02-phone-closure.md`（高3/中16/低12+附录+Hero scrim 逐条对批 A–F 或登记未做）。
