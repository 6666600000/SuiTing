# 随听手势/刷新/均衡器/NOW PLAYING 对照合同 v14 清单（2027-01-01）

用户反馈：首页推荐歌单无法右滑、一右滑就刷新且刷新有问题；均衡器抽屉
过宽过大、五段竖滑杆底部截断看不到频段标签、预设 chip 折三行；顶部
中央刷新指示圆点常驻；NOW PLAYING 压封面自带字。逐项量测如下。

## 1. 首页轮播（推荐歌单）横滑
- 合同 v14 首页屏：三卡轮播主卡 flex1.9 + 两 small flex.62、高 216、
  圆角 28，small 露出暗示可切换。
- 现状（0.7.7）：轮播只有点 small 切换 + 5s 自动轮换，无横滑手势；
  右滑落到外层纵向 LazyColumn，被自研下拉刷新 onPreScroll 抢走
  （ContentCommon 旧 PullRefreshBox 对 available.y>0 全量消费）。
- 修复：轮播加 detectHorizontalDragGestures，左滑下一张/右滑上一张
  （阈值 48dp，循环，纯函数 carouselSwipeTarget 单测覆盖），手动
  切换重置自动轮换计时；横向手势在轮播内消费，纵向下拉归刷新。

## 2. 下拉刷新
- 合同/官方：Material3 官方 PullToRefreshBox（签名经官方 API 参考
  核实，material3 1.5.0 锁定版 pulltorefresh 包）。
- 现状问题：自研 nestedScroll 实现——横滑纵向分量触发刷新；触发只
  挂 onPreFling；0.5 阻尼使 72dp 阈值实际要拉 144dp；指示器无回弹
  动画，pullPx 未复位时圆点常驻顶部中央（截图②同源）；刷新失败
  整表替换清空已有内容；下拉与「换一批」连点取消在途请求重发。
- 修复：换官方 PullToRefreshBox（enabled=!loading）；刷新入口统一
  守卫（loading/refreshing 中忽略重复触发）；刷新全空失败保留旧
  数据并提示；状态复位按 refreshKey 代次校验。
- 同类审计：下拉刷新仅首页一处；发现/搜索 LazyRow 横滑区无下拉
  刷新包裹，不受影响；封面横滑切歌为独立横向手势，无冲突。

## 3. 均衡器抽屉
- 合同 v14 均衡器屏：整页占内容窗格——页头返回+标题 32/800+右侧
  Switch、单行预设 Chip（7 个）、五段竖滑杆轨 16×300 + 频段标签
  在轨下（60Hz/230Hz/910Hz/3.6kHz/14kHz）、重置/保存工具栏。
- 现状（0.7.7 截图量测）：整页塞进宽 680（合同 SHEET_WIDTH）×
  固定高 640 抽屉，页头+开关卡+16 预设折三行+轨 300 卡片总高
  超 640，频段标签截在折叠线下（可滚但首屏不可见）。
- 修复：抽屉紧凑同构——标题+Switch 同行（对合同页头）、预设单行
  横滑（16 预设全保留可滑）、轨高 240（新常量
  EQ_SHEET_TRACK_HEIGHT_DP 入合同，整页仍 300）、去掉固定抽屉高
  改内容自适应，总高约 593 < 画布上限 688，一屏可见不滚动；
  频段标签完整露出。设置页整页形态不变。

## 4. NOW PLAYING
- 合同 v14：.p-cover .cs 左上 left20 top16、11/700、ls.14em；
  .p-cover .hint 药丸底 rgba(10,16,30,.5)、padding 4/12、full 圆角。
- 现状：位置/字阶对合同，但裸白字压浅色封面与封面自带字重叠。
- 修复：位置字阶不变，改 .hint 药丸底（scrim 50%）承载，封面
  裁切不动（白边为原图自带，用户已确认）。

## 门禁
- check_contract.py 新增断言：官方 PullToRefreshBox 必用、自研
  NestedScrollConnection 禁用、轮播横滑必在、EQ 抽屉紧凑轨高必用。
- CarouselSwipeTest 单测 5 例（左/右/循环/阈值/单张）。

## 5. 半屏经典歌词滚动/逐字
- 合同 v14 经典歌词屏：逐行滚动跟随（当前行 30/800、近行 .75、
  远行 .5）、逐字高亮（已唱 primary）、翻译副行 15、点行跳转、
  偏移工具栏。
- 根因（代码实查）：LyricPage 旧跟随判定用 isScrollInProgress 且
  当前行不在可视区 => 暂停跟随。中途打开歌词页时程序
  animateScrollToItem 途中当前行必然不在可视区，跟随被误关，
  且 followCurrent 变化使跟随 effect 重启、动画被取消，歌词停在
  顶部不再滚动。逐字方面解析（KRC words）与 sungFraction 本身
  正常，但位置 ticker 250ms 一跳，高亮跳格不顺。
- 修复：程序滚动打标记不误判；手动拖动靠 Initial pass 指针观察
  （不消费）暂停跟随，「回到当前行」恢复；歌词页本地 50ms 位置
  插值；已唱字符数按逐字时间逐字推进（sungCharCount 单测）。
- 同类：蓝牙/通知歌词走引擎 ticker syncMetadata（行变化才
  replace，蓝牙提前 400ms），与歌词页跟随判定无关，未受影响；
  EAS HUD 行同理。

## 6. 切 tab 状态保持
- 根因：Shell AnimatedContent 换页销毁页面组合，首页/发现数据在
  plain remember 里随之丢失，LaunchedEffect 重跑重新请求并闪加载
  态。S-16 当时只保目的地/路由栈/登录态，没保页面数据，非回归
  而是未覆盖。
- 修复：首页/发现进程级数据缓存（已加载数据+refreshKey/标签
  标记，切回恢复不请求；下拉刷新/换一批才重载）；Shell 用
  rememberSaveableStateHolder 按目的地保 rememberSaveable 状态
  （滚动位置/选中页签）。搜索历史走 prefs、资料库走账号状态、
  设置走 prefs，本就不重载。

## 7. 状态栏黑条
- 根因：CarCanvas Surface 先 padding(insets) 后上色，状态栏/dock
  inset 区未涂色露出窗口默认黑底；enableEdgeToEdge 默认图标明暗
  按系统夜模式，与 App 内主题选择不一致。
- 修复：外层先铺 surface 背景再扣 inset；系统栏透明、图标明暗
  随 App isDark。inset/dock 避让口径不变。
