## 本版 0.7.4

随听自查全修收尾（A+B+C 段合版）：对照自查中/低严重度全项落地，动效表述更正。0.7.4 为 CI 编译修复版（Text 参数顺序/队列拖拽柄结构/Clear 图标导入/context 作用域），功能同 0.7.0 目标版。

- 动效：Material Expressive 原生六档（MaterialExpressiveTheme + MotionScheme.expressive()，spatial/effects 双轨），删自研动效令牌；换页 AnimatedContent、歌词 alpha 走 effects 轨、同步开关真停、发现四页签（歌单/专辑/歌手/电台）、艺人关注状态读真数据（写接口/粉丝/相似原版无接口，登记缺口不做假按钮）。
- 搜索与列表：官方 SearchBar（搜索页/详情内搜/设置搜索）、FilterChip 官方 32+48 占位、历史删除触控 ≥48、联想类型图标+副标题+north_west 填词、歌曲行官方 SegmentedListItem 分段圆角组外 16 内 12 行间 2。
- 视觉统一：图标单库 Material Symbols Rounded 实心（清双源与描边收藏）、emphasized 字阶替手加 Bold、Text 显式 style、手填遮罩/白字改 scrim/inverseOnSurface 角色（封面压字与二维码白卡登记例外）、形状补 32/48/full、阴影官方阶、菜单圆角 12 行高 48、LoadingIndicator 单实现、通知条官方 Snackbar。
- 画布与启动：弹窗/底抽屉锚定 1280×720 画布内 overlay（EQ 抽屉高入合同）、启动 slogan 整屏「夜航有星，好歌有伴」、fontScale 锁定 1f 同画面、Rail 图标对合同无标题/账号键、播放器内边距对稿、播放/侧键清 contentPadding。
- 屏级补齐：首页快捷入口四项对合同（我喜欢/私人 FM 直达/排行榜/最近播放）、排行榜两级+前三名 tertiary、电台 SplitButton+thumb_down（本地不喜欢切下一首，原版无写接口）、排序补按时长/按添加时间、队列拖拽重排、游客整屏+磁贴直达登录+游客也能听、音质自动档+当前档勾选、存储上限 2/5/10GB ButtonGroup（旧档迁移，启动/进页清理）、设置搜索过滤。
- 安全与错误态：cleartext 收窄 login.user.kugou.com 与 www2.kugou.kugou.com 两域名 networkSecurityConfig、错误态标题去原始串（错误码降副文）、IME adjustResize 登记。
- 合同门禁：形状 32/48/full、ButtonGroup/SplitButton/按钮档/Card 圆角/Slider 轨/图标档/字阶表/内边距进 contract.json 并由 check_contract 对官方真值表校验；material3 锁定 1.5.0（BOM 2026.11.01）登记。
- 待实机：inset/dock、SearchBar 输入法、画布 overlay 手机竖屏位置、队列拖拽、音质自动降档、cleartext 后封面/播放域名、游客推荐、排行榜两级数据、存储清理、启动页、Snackbar、fontScale 锁定观感。
