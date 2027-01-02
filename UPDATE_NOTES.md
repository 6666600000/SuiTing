## 本版 0.7.65
- 封面滑动动画深度复核修复：对照 0.7.34 定版逐行 diff，手势/offset/落位/槽位渲染逐字恢复定版实现（Animatable 承载 offset、拖拽 snapTo 跟手、松手 slowSpatial 落位后同帧轮转归零切歌、槽位 coverPagerSlotDp）。
- 删除偏离定版的叠加层：mutableFloatState 直写 offset、0.35 阻力衰减、slop 补偿、落位越页自停取消、graphicsLayer 残留路径；只保留守卫/邻位真相必要件（entryId 落位守卫、引擎邻位兜底、±2 fill 封面、邻位预加载、切歌返回值）。
- 门禁与单测同步：合同门禁改断言定版手势 token 并禁止 offsetPx 回归；新增拖拽位移序列单测，逐帧断言 offset 与槽位变化。
- 回归：封面慢拖跟手露出上一首/下一首封面、松手过阈切歌落位、不过阈回弹、落位中再拖接管、连滑不闪不卡、首尾曲拖拽回弹。
