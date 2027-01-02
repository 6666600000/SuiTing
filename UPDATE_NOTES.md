## 本版 0.7.56
- 发现页四页签切换重叠修复：切换动画原为只横滑 1/8 宽、无淡入淡出，新旧两页大面积同屏叠加形成标题/卡片重影（歌手头像与歌单卡互相穿透）。现与二级页同式叠加官方 fadeIn（defaultEffects）/fadeOut（fastEffects），旧内容退场淡出不残留，快速连切不叠加。
- 合同登记更正：L1_discoverTabFade 原登记「不用 fade」为错误口径，已更正；门禁补真查 discoverTab 切换块内必须含 fadeIn/fadeOut，防登记有词代码无。
