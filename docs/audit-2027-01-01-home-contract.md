# 随听 2027-01-01 首页对照合同 v14 修复 + 同类屏审计（0.7.7）

依据：`music-md3ex-car-design-v14.html` 首页屏 + CSS（rail/player/
p-tools/carousel/quick/plcard/grow/secrow/pane-head）、
`docs/contract.json`、用户截图（2278×1282，量测换算 1280×720dp）。
状态口径：已修 = 代码落地 + 门禁/CI 证据；登记 = 明确原因保留；
实机量测统一列待实机，不冒充已验证。

## 首页偏差修复对照表

| # | 截图偏差 | 合同值 | 修复落点 |
|---|---|---|---|
| 1 | 工具行 3 个横向 pill（队列/歌词/音效，高~45，音效竖排截断） | 4 竖排 tile 队列/音质/歌词/音效，宽336 gap8 高64，icon24+label12，圆角16，surfaceContainerLow，音质 label primary 加粗 | PlayerPane ToolTile 四 tile；音质入口从 controls HQ 小图标移回工具行（菜单不变） |
| 2 | controls 右端 HQ 无 repeat、shuffle 无选中点、play~88 | mode48(shuffle)/side56/play80 图标40/side56/mode48(repeat)，gap12 总宽336，选中 primary+底部4dp圆点 | ModeButton 左 shuffle 开关、右 repeat/单曲循环开关；PLAY_BUTTON_DP 88→80 更正登记（88 为误登记偏差，contract.json registeredGaps + check_contract 真值表同步） |
| 3 | 轮播单张全宽+圆点 | carousel 高216 gap12，主卡 flex1.9+两 small flex.62，圆角28，左上12sp ls.14em 标签，标题26/800 left24 bottom20，副14，播放钮56 right16 bottom16 | HomeCarousel 三卡式，数据取轮播前三（每日推荐+推荐歌单），主卡点按进详情/播放钮直达（原行为），small 点按切换主卡，5s 自动轮换，去圆点 |
| 4 | 下段「推荐歌单」4列 plgrid | secrow「推荐歌曲」+换一批 refresh + glist 行（min72 分段圆角、thumb48 r12、标题16/600、副14、dur14、more_vert、播放行 secondaryContainer+eq三柱） | 首页改推荐歌曲 glist（推荐歌曲卡曲目展平去重，空则新歌兜底，换一批 refreshKey 真刷新）；推荐歌单网格在发现页「编辑精选」已有，首页不重复；新歌速递/推荐歌曲卡保留在 glist 下方（入口不丢） |
| 5 | pane-head 标题~28、头像裸图标~28、副标题「发生·夜航有星，好歌有伴」 | 标题32/800，副14 onSurfaceVariant，头像 iconbtn tonal large 56（图标28） | paneTitleStyle() 共享 32/800；头像 FilledTonalIconButton 56；「发生」查为账号 profile 昵称（displayName），保留昵称+slogan 并登记 contract.json |
| 6 | 封面无 NOW PLAYING、喜欢裸心形、标题下蓝色歌词行、工具行宽~358 溢出 | .cs 左上 left20 top16 11/700 ls.14em；喜欢 tonal 圆形；p-title 仅标题24/700+副14；p-title/prog/tools 宽336 | 封面叠 NOW PLAYING（封面裁切未动，白边原图自带）；喜欢 FilledTonalIconButton 48；删歌词行（歌词在歌词页）；三行+controls 统一宽336 左对齐 |
| 7 | rail item pitch~84 过大 | .rail padding20/0/16 gap12，item 宽72 min-height56，icon24 label12/600，指示器56×32 | 官方 NavigationRail 默认分布致 pitch~84，改合同紧凑顶排（指示器形态/色角色与官方一致）；RAIL_* 常量入合同，viaDefault 指示器登记删除改显式引用 |
| 8 | 进度 thumb 几乎不可见 | wave 高28 svg20 stroke5，thumb 竖 pill 6×30 primary+5px surface 光环 | 官方 LinearWavyProgressIndicator stroke5/svg20/容器28 + .wthumb pill 叠加；material3 1.5.0 无带 thumb 的 wavy slider，登记 registeredGaps |
| 9 | 快捷卡四图标同形同色 | quick min72 padding12/14 圆角20 gap12，ic48 sh-a/b/c/d 四形状四色，b15/700 span13 | MaterialShapes 对应：排行榜 sh-a Cookie4Sided secondaryContainer / 私人FM sh-b Clover4Leaf tertiaryContainer / 我喜欢 sh-c Heart errorContainer / 最近 sh-d PuffyDiamond surfaceContainerHighest（登记映射） |
| 10 | 底部截断 | 首页首屏 head+216+72+secrow+glist 两行可见；播放器列 ≤720 | 首页 pane padding24/32/24/28 gap16：24+62+16+216+16+72+16+48+16+glist 三行220=706≤720（三行全可见）；播放器 28+320+20+52+12+64+12+80+16+64+24=692≤720 |

## 同类屏审计（发现/搜索/资料库/设置/详情/登录）

共享组件一处改全覆盖，grep 确认调用点：

- 工具行/controls/rail 为全局组件（PlayerPane/Shell），全屏一致。
- pane-head 标题：paneTitleStyle() 32/800 覆盖首页/发现/搜索/
  资料库/设置/SecondaryHeader（二级页）/登录；详情 Hero 标题按
  .hero .ht h3 改 40/800、kicker 12/700 ls.14em（SongListScaffold
  + 艺人页）。
- 头像/图标按钮 tonal：首页头像 tonal large 56、喜欢 tonal 48、
  二级页返回 FilledTonalIconButton 56 图标28、登录返回同形态；
  Hero 返回为封面压 scrim 圆钮（合同 .hero .back 56 rgba 形态保留）。
- plcard：共享 PlaylistCard 封面120 圆角20、go48、标题16/600、
  副14（发现/搜索/资料库共用）；发现页按发现屏 plgrid 3列封面130
  （DISCOVER_PLAYLIST_COVER_HEIGHT_DP 入合同）；专辑卡圆角16→20 与
  plcard 统一；发现精选卡改合同 .feat 横卡（封面120×120 圆角16、
  padding20、圆角28、标签12/700 ls.12em tertiary、标题22/800）。
- grow：共享 SongRow min72、thumb48 r12、标题16/600、副/dur14、
  more_vert、播放行 secondaryContainer+eq（eq 改合同高16）；
  首页 glist/歌单详情/艺人热门/搜索均传 groupIndex/groupCount
  分段圆角（官方 SegmentedListItem 外16内12、行间2）。
- secrow：共享 SectionTitle min48、标题22/700、more 14/700
  primary + refresh20 在文字后（首页/发现/详情/资料库共用）。
- pane padding：首页/发现/搜索/资料库/设置/账号管理/登录统一
  start28/end32/top24（.pane 24px 32px 24px 28px）；发现页签
  内容区同步、间距20→16。
- 登记保留：发现 ButtonGroup 页签全宽在标题下（合同 btngroup 与
  标题同行，车机触控取全宽）；发现四页签顺序歌单/专辑/歌手/电台
  （合同歌单/专辑/电台/歌手，既有顺序未动）；cleartext 全局 true
  未收窄（门禁断言保留）。

## 门禁证据

- contract.json 同步：PLAY 80 更正登记、工具行/轮播/rail/wave/
  快捷/页头等 23 个新常量入表，check_contract 查定义+引用+硬编码
  白名单；红证据：临时把 PLAY_BUTTON_DP 改回 88 →
  `CONTRACT GATE FAIL: PLAY_BUTTON_DP: code 80 != contract 88`
  exit1；恢复后 preflight 全绿（86 constants）。
- 本地 Gradle daemon socket 不通（已知环境问题），本地未编译；
  MaterialShapes.Cookie4Sided/Clover4Leaf/Heart/PuffyDiamond 与
  toShape()/FilledTonalIconButton 签名已从锁定 material3 1.5.0
  缓存 AAR 类文件核实；编译以 CI 为准。
