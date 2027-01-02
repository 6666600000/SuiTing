## 本版 0.7.69
- 修复 herobar 按钮被压扁：HeroBar Box 布局高（内容高−28）约束 Row，split 56/toolbtn 48/收藏 56 圆形钮全被压到 28dp；Row 加 requiredHeight(内容高) 按合同高渲染，标题区 bottom28 与列表行 72/缩略图 48 本已合同值随之恢复比例。门禁锁定 requiredHeight 防再犯。
