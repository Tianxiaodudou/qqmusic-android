# 更新日志

## v3.3.0 (2026-12-13)

### 命令行可以「真实点击」了（画面完全跟随）
- 根节点开启 `testTagsAsResourceId`，关键控件加 testTag：
  - 底部 tab：`tab_home` / `tab_search` / `tab_library` / `tab_mine`
  - 歌单列表项：`playlist_<歌单id>`
  - 歌单页「全部下载」按钮：`toolbar_download_all`
- 配合 `uiautomator dump` + `input tap`，命令行能完整走用户路径：点「歌单」→ 点「我喜欢」→ 点「全部下载」，
  每一步手机屏幕上都能看到，不再后台直接入队

### 修复音质面板的大小显示
- Hi-Res / 母带的大小之前取 `size_new`，而它的档位顺序服务端并不保证，会把母带的 200+MB 显示成 Hi-Res
- 现在这两档显示「—」；128k / 320k / 无损 / 杜比仍显示服务端给出的明确大小

## v3.2.0 (2026-12-13)

### 命令行控制增强（手机画面跟随）
- 新增 `openDownloads`：命令行直接打开「下载管理」页，进度在手机屏幕上可见
- 新增 `redownloadPlaylist`：`{"cmd":"redownloadPlaylist","id":"...","limit":N,"clear":true}`
  - 先删掉这些歌的旧文件（`_` 与 `-` 两种命名都认）以及曲库 / 历史索引
  - 再按「最高可用音质」重新排队下载（无损 FLAC 优先于 Hi-Res OGG）
  - 自动切到「下载管理」页，下载过程在屏幕上实时可见

## v3.1.0 (2026-12-13)

### 命令行控制（纯 adb，不需要截图 / 图形界面）
- 新增 `CliBridge`：往 `/sdcard/Android/data/<包名>/files/cli/in.json` 写一条 JSON 命令，
  App 执行后把结果写回同目录 `out.json`，**手机画面随命令同步变化**
- 命令一览：
  - `state` 当前页 / 正在播放（本地还是在线）/ 队列 / 下载任务（状态、音质、路径、错误）
  - `log` 诊断日志尾部 N 行
  - `dump` 界面可点击元素的文本 + 屏幕坐标
  - `nav` 切底部 tab（home/search/library/mine）、`openPlaylist` 打开歌单
  - `downloadPlaylist` 后台下载歌单前 N 首、`play` / `toggle` / `pause`
- `dump` 的坐标可直接配 `adb shell input tap x y`，覆盖所有可点击位置；全程不需要读取屏幕图像

## v3.0.0 (2026-12-13)

### 修「会员下载全是 OGG / 播放取不到地址」
- 用手机上的真实账号票据复现后确认：**微信登录的 Web(cookie) 票据对所有无损/母带档位返回 `104003`（无权限）**，
  而 **Android(authst) 票据能正常拿到无损 FLAC（`F000` / `F0M0`）**
- 之前 vkey / EVkey 走「Web → Android → 匿名」，而且 **Web 返回“成功但 purl 全空”就停住**，
  所以会员账号也拿不到无损，一路降级到 Hi-Res 的 OGG(640k) —— 这就是「下载全是 OGG」的根因
- 现在两种票据都请求、按档位合并结果（Android 优先），无损 FLAC 能正常拿到；播放也不会再报「取不到播放地址」

### 音质顺序修正
- 新增 `Quality.BY_QUALITY`：杜比 → 母带 → **无损(FLAC 1411k)** → Hi-Res(OGG 640k) → 高品质 → 标准
- 无损排在 Hi-Res 前面（640k 的 OGG 不算“更高音质”），播放选档和下载降级都用这个顺序

### 实测差异
- 该账号权限实测：**无损 ✓**；母带 / Hi-Res / 杜比 ✗（`104003`），所以最高能下到无损 FLAC，
  这属于服务端按账号给的权限，客户端无法绕过

## v2.99.1 (2026-12-04)

### 歌曲列表标签加「本地」
- 歌名后的小标签从「无损 28 MB」改成 **「本地 无损 28 MB」**，一眼能看出是本地文件

## v2.99.0 (2026-12-04)

### 文件名恢复「歌名_歌手_mid.后缀」
- 下载文件名改回**下划线**格式；v2.90 ~ v2.98 生成的 `歌名-歌手-mid` 旧文件依然能被识别

### 本地文件自动识别（不用重新下载）
- 新增 `LocalImporter`：扫描下载目录，按文件名里的 mid 把已有音频补登记进本地曲库与下载历史
- 两种命名都认：`歌名_歌手_mid.ext` / `歌名-歌手-mid.ext`，扩展名支持 `mp3 / flac / ogg / m4a / mp4`
- 音质按扩展名推断（flac→无损、ogg→Hi-Res、mp4→杜比、其它→高品质），大小取文件真实大小
- 触发时机：打开「下载管理」时、以及 App 启动时（后台执行，60 秒内不重复扫）
- 效果：歌曲列表的歌名标签、播放页「本地」标签、下载管理列表、播放优先本地，**对旧文件全部生效**

## v2.98.0 (2026-12-04)

### 本地文件提示
- 歌曲列表：本地已有文件的歌，**歌名后面跟一个小标签「音质 + 大小」**（例如「无损 28 MB」），
  下载完成后列表自动刷新（`LocalLibrary` 加了版本号订阅）
- 播放页：**标题后面加「本地 / 在线」标签**，一眼看出当前放的是本地文件还是在线流

### 边听边存（设置 → 播放）
- 新增「边听边存」开关：开启后播放某一首时自动把它下载到本地，已下载的自动跳过
- 需要先设置下载目录；没选目录时开启会给出提示，不会静默失败
- 走完整下载流程（最高音质逐级降级、写标签、登记本地曲库），完成后列表标签与播放页标签同步更新

## v2.97.0 (2026-12-02)

### 捐赠卡改为单文件纯 UI（自包含）
- `DonateCard.kt` 现在**不引用项目里任何其它文件**：不再用 `AppTheme`、不再读 `R.drawable`
- 两个收款码以 **PNG base64 直接内嵌在文件里**（离线可用，单独拷走这一个文件也能跑）
- 颜色只取 `MaterialTheme.colorScheme`（跟随深浅色）；尺寸 / 字号 / 圆角都在文件内自带常量
- 删除 `res/drawable-nodpi/donate_wx.png`、`donate_ali.png`（图片已内嵌，资源文件不再需要）
- 首页调用方式不变：`DonateCard()`

## v2.96.1 (2026-12-02)

### 首页捐赠卡改为平铺展示
- 去掉折叠：不再有「展开/收起」箭头和点击切换，进去就能看到开源说明、打赏说明和两个收款码
- 收款码仍然可以点开放大，配色/间距沿用主题 token

## v2.96.0 (2026-12-02)

### 歌单「全部下载」
- 歌单页工具条在「全部入队」旁边新增**「全部下载」**；自建歌单、收藏歌单、别人的歌单共用同一个列表组件，
  一处改动三处生效
- 批量入队一次整理、一次落盘，已在队列里的自动跳过；按钮变多后工具条支持横向滚动，窄屏也挤不掉

### 下载提示（安卓原生）
- 加入队列：Toast「已加入下载队列：歌名」，重复时提示「已在下载队列」；批量显示「已加入下载队列：N 首」
- 下载完成：Toast + **系统通知**（App 在后台也能看到，点击通知回到应用）
- 下载失败：Toast + 系统通知（带失败原因）

## v2.95.1 (2026-12-02)

### 修「能播放却提示取不到播放地址」
- `TrackResolver.onFailed` 之前**不区分是哪首歌**：预取下一首解析失败、或本地播放时后台解析失败，
  也会把错误写进当前播放页
- 现在只有失败曲目就是当前这首时才记错误；**切歌时也会清掉上一首的错误**，本地文件可播不会再挂旧红字
- 音质档位校验（返回 filename 与请求 code）改成比较**前 4 位、忽略大小写与路径**，避免误杀正常返回

### 失败提示不再挤占媒体控制按钮
- 播放页的失败原因从工具栏（播放/上一首/下一首中间）移到**顶栏下方整行显示**，按钮排布恢复原样

## v2.95.0 (2026-12-02)

### 启动时后台检查更新
- 冷启动后静默请求 GitHub Release，**有新版本才弹更新弹窗**；
  请求失败或没有新版本时完全静默，不打扰
- 「我的 → 检查更新」手动入口保持不变

### 修「音质显示可能是假的」
- `streamBatchEx` 现在校验返回的 filename 前缀：请求「母带 `AI00`」却回了「`M800`」这类降级文件时，
  该档直接判为无权限并继续往下降，播放页/下载显示的就是**真实拿到的档位**
- 提醒：默认音质是「无损」（`F000`），想听母带要把「我的 → 音质」改成「臻品母带」；
  服务端不给该档时会如实显示降到的档位（如「高品质」），不会再假装成母带

## v2.94.2 (2026-12-02)

### 桌面歌词在播放页里自动隐藏
- 新增 `DesktopLyrics.suppressed`：`PlayerScreen` 组合时置 `true`、`onDispose` 恢复 `false`
- 悬浮窗定时器判断从「正在播放」改成「正在播放 **且** 没在看播放页」，避免和 App 内的大字歌词叠在一起
- 只是临时隐藏，不改「桌面歌词」开关；退出播放页立即恢复悬浮窗

## v2.94.1 (2026-12-02)

### 修「蓝牙歌词只在开关打开的一瞬间更新一次」
- 原因：`LyricsRuntime` 的歌词跟随循环**只有开「桌面歌词」时才会 `start()`**，
  普通播放时歌词行根本不更新，`onLineChanged` 永远不触发；
  点开关那一下会调一次 `refreshMetadata()`，于是只在那一瞬间变一次
- `PlayerController.attach` 现在常驻启动歌词跟随，并注册 `onLineChanged`：
  每换一行、且开着蓝牙歌词时，把当前行写进 `MediaMetadata`，车机标题实时滚动
- `refreshMetadata` 加标题判重：标题没变就不重建 MediaItem，避免无谓的 MediaSource 重建

## v2.94.0 (2026-12-02)

### 修「能听 100MB 母带、下载却只有 20MB」
- 原因：**播放和下载走的不是同一条通道**
  - 播放：`GetVkey` 明文直链（`AI00` → `.flac`），拿到的是整曲母带 FLAC
  - 下载：只走 `GetEVkey` 加密通道（`AIM0` → `.mflac`），服务端对这个请求可能悄悄回一份低一档的文件，
    我们解密后得到的是普通无损（20MB 左右），于是「听的是大文件、下的是小文件」
- 下载改为**先走明文直链**（和播放完全同一条通道），拿不到再走加密音源 + QMC2 解密
- `vkey` 增加档位校验：请求 A 档却返回 B 档（返回 filename 前缀不符）时判该档失败、继续降级，
  避免把低档文件当成高档存下来

## v2.93.0 (2026-12-02)

### 移除「多连接下载（实验）」
- 参考实现（飞牛端）同样是**单连接**就能跑满带宽，说明瓶颈从来不是连接数，而是 CDN 节点；
  v2.92.0 接上就近 sip 之后，多连接只剩下复杂度和风控风险，整块删除
- 删掉 `MultiConnDataSource`、设置里的「多连接下载 / 并行连接数」、诊断卡片的「多连接」统计
- 播放数据源收敛成单连接 `DefaultHttpDataSource`（`content://` 仍走 `DefaultDataSource`），
  配合 v2.92.0 的 `CdnRouter` 就近节点

## v2.92.0 (2026-12-02)

### 提速：直链改用 CDN 调度节点（对齐参考实现 qqmcxzjm）
- 新增 `net/CdnRouter`：用 `GetCdnDispatch` 拿 sip 就近节点（缓存 8 分钟），purl 统一拼在就近节点上，
  替换原先三处写死的 `https://dl.stream.qqmusic.qq.com/`。参考实现把 purl 拼在同样的调度节点上，
  单连接就能跑 10–20MB/s；我们固定老域名时只有 100–300KB/s
- 下载前做 3×32KB 小探测选最快节点（总等待 ≤900ms，5 分钟内复用结果）；播放路径不做同步测速，
  直接用已知最优节点
- `Extras.cdnSips()` 从死代码变成真正被调用（dispatch 参数与参考实现一致：`use_new_domain` / `use_ipv6`）

### 起播与多连接
- `CdnPicker` 不再自己跑 256KB×4 同步测速（慢网下光探测就要好几秒），统一委托 `CdnRouter`
- 多连接「读超时」250ms → 1.5s、熔断 5 分钟 → 60s：慢网下不再刚开起来就退回单连接

### 其他
- vkey 的 filename 后缀按档位生成（之前一律 `.mp3`）
- 识别 30 秒试听片段（`RS02` / `O802` 开头），该档直接判为无权限并继续降级
- 主通道拿不到直链时，显式用 Web 票据再要一次

## v2.91.0 (2026-12-01)

### 下载的文件内嵌完整元数据
- 写入 **标题 / 歌手 / 专辑艺人 / 专辑 / 曲目号 / 发行年份 / 来源说明 / 封面 / 歌词（LRC）**，
  第三方播放器、系统音乐库都能直接看到这些信息
- 每个字段单独写入：ogg/mp4 这类容器对个别字段支持不好时，只跳过该字段，不会整首标签都丢
- `MusicApi.Song` 补了 `track`（专辑内曲目号）与 `date`（发行日期）两个字段，从搜索/详情接口解析

### 下载记录显示文件信息
- 每条记录显示 **音质、文件大小、文件是否还在**（实时检查 SAF 文件，可见即查）
- 文件被删 → 红色「已删除」；旧版本留下的记录没有 uri → 灰色「旧记录」
- 记录里同时保存 mid 与 document uri，后续可据此直接定位/重播

## v2.90.0 (2026-12-01)

### 搜索
- **修复上滑不加载**：翻页复用同一个 `searchid`（QQ 搜索的服务端会话 id），
  之前每次翻页都生成新 id，服务端把它当成新搜索、原地返回第 1 页，列表自然「加载不出来」
- 单曲翻页如果服务端仍回空，自动退到老搜索接口按页续取一次
- 输入框支持键盘回车（「搜索」键）直接开始搜索
- 已经到底时不再显示「上滑继续加载」

### 下载
- 从最高音质开始**逐级降级**：杜比 → 母带 → Hi-Res → 无损 → 高品质 → 标准，
  哪一档真正拿到资源就存哪一档；每档失败都会清掉半截临时文件，避免续传接错数据
- 文件名改为 `歌名-歌手-mid.后缀`
- 下载卡片显示实际拿到的音质档位

### 播放
- 本地已下载、且音质不低于当前设置的歌曲，**直接播本地文件**（不走网络、无缓冲）
- 新增本地曲库索引（mid → 文件 uri + 音质）；文件被用户删掉时自动失效并回退在线
- 诊断卡片新增「播放来源：本地已下载 / 在线流」

## v2.89.1 (2026-12-01)

### 清掉升级后新冒出的 16 条编译警告
- OkHttp 5 的 `Response.body` 非空：`LoginApi` / `MusicApi` 里剩下的 `?.` 与 elvis 一并去掉，
  `PlaylistApi` 多余的 `toString()`、`DetailScreens` 多余的 `!!` 也清掉
- media3 1.11：`setEnableAudioTrackPlaybackParams` → `setEnableAudioOutputPlaybackParameters`；
  `setAudioOffloadSupportProvider` / `setAudioTrackBufferSizeProvider` 已被标弃用但**没有替代物**
  （抗抖动的 PCM 缓冲策略还要用），改成 `@Suppress("DEPRECATION")` 并注明原因
- Compose Material3 1.5：`rememberModalBottomSheetState` → `rememberBottomSheetState(Hidden)`；
  `Slider(value, onValueChange)` → `rememberSliderState` + `Slider(state = …)`
- `Object()` 监视器换成 `ReentrantLock` + `Condition`（Kotlin 不建议直接用 `java.lang.Object`）

### 构建链
- AGP `9.5.3`（内置 Kotlin 由 `buildscript classpath` 顶到 KGP `2.4.21`）、Gradle `9.9.3`、
  `compileSdk 37` + `compileSdkMinor 2`（Compose 1.13 的 AAR 要求）

## v2.89.0 (2026-12-01)

### 依赖整体升级
- 构建链：AGP `8.13.2 → 9.5.3`、Kotlin `2.2.20 → 2.4.21`、Gradle `8.14.3 → 9.9.3`
- UI：Compose BOM `2025.09.00 → 2026.11.01`（Compose 1.13）、activity-compose `1.9.3 → 1.13.0`、
  core-ktx `1.15.0 → 1.19.1`、Coil `3.0.4 → 3.6.3`
- 媒体/网络：Media3 `1.6.1 → 1.11.1`、OkHttp `4.12.0 → 5.5.1`、
  kotlinx-coroutines `1.9.0 → 1.11.0`、slf4j-nop `2.0.13 → 2.0.20`

### 随之适配的两处 API 变化
- OkHttp 5 的 `Response.body` 变成非空：去掉 13 处多余的 `?:` 与 `?.`（不再有「对非空值做空判断」的警告）
- Media3 1.11 的 `buildAudioSink` 形参改名为 `enableAudioOutputPlaybackParams`，覆写签名同步改名

## v2.88.2 (2026-12-01)

### 清掉 CI 里最后三条「已弃用」
- action 全部换到 Node 24 时代的版本：`checkout@v4 → v7`、`setup-java@v4 → v6`、
  `gradle/actions/setup-gradle@v4 → v6`、`upload-artifact@v4 → v7`、`action-gh-release@v2 → v3`
  → 不再有 `setup-java v4 is deprecated`、`Node.js 20 is deprecated`
- `gradle-home-cache-cleanup: true` → `cache-cleanup: on-failure`（setup-gradle v5+ 改了这个输入名）
  → 不再有 `This job uses deprecated functionality from the 'gradle/actions/setup-gradle' action`
- 至此构建日志里 Kotlin / Gradle / Actions 的弃用告警为 0

## v2.88.1 (2026-12-01)

### 清掉构建日志里代码侧的弃用
- `kotlinOptions { jvmTarget }` → `compilerOptions { jvmTarget }`（Kotlin 2.x 的官方 DSL，Gradle 不再报 jvmTarget 弃用）
- `AudioManager.isBluetoothA2dpOn / isWiredHeadsetOn / isSpeakerphoneOn` → `getDevices(GET_DEVICES_OUTPUTS)`
  自己判断实际路由（API 31 起这三个属性废弃），蓝牙/有线/扬声器的显示结果不变
- `SimpleCache(File, CacheEvictor)` → 传入 `StandaloneDatabaseProvider`（media3 1.6 起的推荐构造）
- `Icons.Rounded.QueueMusic` → `Icons.AutoMirrored.Rounded.QueueMusic`（5 处，RTL 也正确了）
- `LocalClipboardManager` → 系统 `ClipboardManager`（Compose 对应 API 已废弃）
- `CookieJar` 覆写方法的参数名对齐为 `url`，去掉「参数名与父类型不一致」的警告

## v2.88.0 (2026-12-01)

### 下载管理：从「一行字」变成能用的管理器
- 队列化：同时最多 2 个任务，其余按加入时间排队；列表同时显示全部任务（之前只有一条的文字）
- 逐条操作：**暂停 / 继续 / 重试 / 取消 / 删除 / 重新下载**；批量操作：**全部开始 / 全部暂停 / 清空已完成**
- 真实进度：已下载 / 总大小、百分比、实时速度；加密档位（mflac/mgg/mmp4）也走同一套进度
- 断点续传：临时文件按 mid 落盘，暂停后「继续」用 Range 从断点接上；「重试」则清掉临时文件从头来
- 分类筛选（全部 / 进行中 / 已完成 / 失败）+ 任务状态徽章 + 失败原因直接显示在卡片里
- 下载历史支持**单条删除**；任务列表持久化，重启 App 后仍在（未完成的自动转为「已暂停」等待续传）
- 修正：没选下载目录时明确提示「我的 → 下载目录」，不再等整个文件下完才报错

### 修复：开启多连接后播放一直报「时间戳跳变」
- 根因是**读线程被分段下载卡住**：N 条连接一起抢带宽，开头那段常常喂不满，AudioTrack 缓冲被抽干后重置轨道 → `discontinuity`
- 首段优先：先只开第 1 段，攒到 1MB 再放开其余连接，起播不会饿
- 读不再阻塞：最多等 250ms，超时立刻切「单连接 Range 续播」，在同一条字节流上换来源继续喂，播放器无感
- 分段线程降到后台优先级；文件读写改用 `FileChannel` 定位写，去掉多线程 seek 竞争与全局锁

### 首页新增捐赠区
- `DonateCard.vue` 改写为 Compose（`ui/DonateCard.kt`）：默认收起成一行标题，点开展示微信 / 支付宝收款码，点码放大
- 收款码由原 Vue 组件里的 base64 解成 `res/drawable-nodpi` 内置 PNG，离线可用；配色跟随日间 / 夜间主题
- 文案保持原意：完全开源、完全自愿，不解锁 / 不加速 / 不影响使用

## v2.87.1 (2026-11-06)

### 列表也不再区分免费 / 绿钻 / 付费
- 删掉残留的「付费内容」策略（置灰 / 隐藏）和对应设置项：列表不再按 `pay_*` 字段过滤或置灰，**所有歌曲都显示、可点、可加入队列、可下载**
- 删除随之失效的「批量校准付费判定」诊断、`Calibrator`、`probeBatch` 与 `Song.paid` 字段：判定权彻底交还给服务端

### 下载失败给出具体原因
- 下载与播放共用同一套直链解析：拿不到直链时按 vkey 的 result 提示
  - `104003` → **因账户权限无法下载（需要会员或购买该歌曲）**
  - `104013` → **因账户权限无法下载（该歌曲限制了播放设备）**
  - 其他 → 取不到播放地址，请稍后重试
- 失败时弹系统提示条，同时下载列表里的红字保留原因

## v2.87.0 (2026-11-06)

### 彻底取消「免费/绿钻/付费」预判
- 删除 `SongAccess`、`PlayableProbe` 及列表里的所有徽章与置灰逻辑：**所有歌曲都可以点、都可以尝试播放**
- 不再在点击前做任何权限判断，也不再为了打徽章去批量请求 vkey（省流量、省时间）

### 播放失败时才提示原因
- 取不到直链时按 vkey 的 result 给出提示：
  - `104003` → **因账户权限无法播放（需要会员或购买该歌曲）**
  - `104013` → **因账户权限无法播放（该歌曲限制了播放设备）**
  - `104004` / 空结果 → 取不到播放地址，请稍后重试
- 提示同时出现在播放页工具栏旁和页面底部的浮动提示条里；能放的自然就放出来了
## v2.86.0 (2026-11-05)

### 徽章改为「实测 vkey 结果」，不再靠字段猜
- 我用 197 首真实数据做了对拍（`[probe]` 日志，含每首的 320k/FLAC result）：
  - 能播（result=0）：41 首
  - 全档位 104003（无权限）：156 首
  - **`pay_month=1` 但 320k 仍能播的有 16 首** → 这正是「免费歌被标绿钻」的来源
  - 也有 `price_track=0` 却全档位 104003 的
- 结论：`pay_month` / `price_track` 都不可单独作为判据，**只有 vkey 的 result 可靠**
- 因此列表徽章改为：进入列表时后台批量探测（25 首/次、每首只探一次），
  只有实测 `104003` 才打徽章（按价格/会员信息细分为 单曲付费/专辑付费/绿钻/无版权），
  未探测或能播的歌**一律不标** —— 不会再出现“免费歌标绿钻”
## v2.85.0 (2026-11-05)

### 校准入口改为 intent（便于自动化取证）
- `adb shell am start -n com.tianxiaodudou.qqmusicdownloader/.MainActivity --ez calib true`
  会搜索 25 组关键词（约 150 首）并分批探测 320k / FLAC 的 vkey result，逐首写入 `diag.log`（tag=probe），
  同时记录当前判定结果 `judge=...`，用于和真实可播性对拍
## v2.84.0 (2026-11-05)

### 歌曲信息弹窗显示唯一 ID
- 新增「歌曲 ID（songmid）」与「音乐库 ID（mediaMid）」，反馈问题时报这个最准确

### 付费判定校准工具
- 音频诊断新增「批量校准付费判定」：搜索 20 组关键词（约 150 首）+ 分批 `GetVkey` 探测 320k/FLAC 的 result，
  把「payPlay/payMonth/priceTrack/priceAlbum/size128/size320/sizeFlac + r320/rFlac」逐首写入 `diag.log`（tag=probe）
- 目的：用真实数据确定「免费 / 绿钻 / 单曲付费 / 无版权」的判别式（当前仍有 pay_month=1 但实际全曲可播的免费歌）
## v2.83.0 (2026-11-05)

### 修正付费判定优先级（依据真机抓到的原始字段）
- 抓到的样例：`隔岸 | 鸾音社 | payPlay=1 payMonth=1 payDown=1 priceTrack=200 s128=3.7MB s320=9.3MB flac=51MB`
  → **VIP 歌也会带 `price_track=200`**，之前「先看价格」把 VIP 歌误标成「单曲付费」
- 新的优先级：
  1. 无任何文件（size 全 0）→ **无版权**
  2. `pay_month == 1` 且非绿钻 → **绿钻**
  3. `pay_play == 1` 且 `price_track/price_album > 0` → **单曲付费 / 专辑付费**
  4. 其余（含 `price_track > 0` 但 `pay_play == 0`，实测「隔岸-姚六一」属于这种）→ **免费，不标**

### v2.82.0 附带
- 音频诊断里新增「抓取付费字段样例」按钮：搜索「隔岸 / 点歌的人」等样例并把原始字段写进 `diag.log`
## v2.81.0 (2026-11-05)

### 诊断：把付费判定用到的原始字段落盘
- 每首歌解析时写一条 `[song]` 到 `diag.log`（单次会话上限 400 条）：
  `payPlay / payMonth / payDown / priceTrack / priceAlbum / size128 / size320 / sizeFlac / sizeNew`
- 目的：用真实字段校准「免费 / 绿钻 / 单曲付费 / 专辑付费 / 无版权」的判定
  （已知误判：隔岸-姚六一 免费却标单曲付费；隔岸-柳丁 是绿钻却标单曲付费）
- 同时补上 `pay_down` 字段解析（下载付费标识）
## v2.80.0 (2026-11-05)

### 按 QQMusicApi 的字段语义重做「付费/会员/无版权」判定
- 参考 `L-1124/QQMusicApi` 的模型与文档（`models/base.py`、`docs/tutorial/download.md`）：
  - `pay.price_track > 0` → 单曲售价（分），需单独购买 → 标「单曲付费」
  - `pay.price_album > 0` → 专辑售价（分），需购买专辑 → 标「专辑付费」
  - `pay.pay_month == 1` → 需要绿钻/付费包 → 标「绿钻」
  - `file.size_128mp3 / size_320mp3 / size_flac` 全为 0 → 没有任何可下发文件 → 标「无版权」
- 删除了上一版用 `pay_play == 1` 当 VIP 的推测式判断（免费歌误报就是它造成的）

### 真正的「能不能播」以 vkey 结果码为准
- `GetVkey` 的 `midurlinfo[i].result` 现在会被带回上层：
  `0` 成功 / `104003` 无权限（等级不够或需付费）/ `104004` VKey 失败 / `104013` 设备受限
- 一首歌所有音质都拿不到 purl 时，播放页会直接显示对应原因，而不是静默进播放页
## v2.79.0 (2026-11-05)

### 修复：免费歌曲被误标 VIP
- 之前只要 `pay_play == 1` 就标 VIP，但 QQ 这个字段对很多免费歌也是 1；
  现在以「**连 128k 免费版都没有**」才判 VIP，数字单曲/专辑（`price_track/price_album > 0`）单独标「付费」

### 修复：真正的 VIP/付费歌曲点进去没有原因说明
- 点歌前先做可播性判断：无版权/需购买直接留在列表并弹出提示条说明原因；VIP 歌给出「需要绿钻会员」提示后再进播放页试听
- 提示条 3.5 秒自动消失，不再“点了没反应”

### 修复：播放键上的缓冲环是静止的
- 环形进度加了**无限旋转动画**（900ms/圈），一眼能看出是在加载，而不是卡住的静态图标
## v2.78.0 (2026-11-05)

### 缓冲加载态做到播放/暂停键上
- 去掉了单独一行「正在缓冲…」文字：缓冲时**播放键本身**显示环形进度（已缓冲比例），
  不再只是「…」三个点，也不会把工具栏挤变形
- 环形进度 = (buffered − position) / duration，缓冲不足时按 5/6 圈显示，避免长时间看着像静止

### 新增：按账号标注歌曲可播性（非会员一眼看出）
- 新增 `SongAccess`：按 `pay_play / pay_month / price_track / size_*` + 当前账号等级判断
  - **VIP**：需要绿钻才能完整播放（非会员可试听）
  - **付费**：数字单曲/专辑，需购买
  - **无版权**：没有任何可用音源
- 歌曲列表里直接在歌名后显示对应徽章；点了不可播的歌会给出原因提示，不再“点了没反应”
## v2.77.0 (2026-11-05)

### 修复：切音质后卡死（按钮变三个点、无加载提示）
- 实测复现：播放中切音质后 `state=BUFFERING`，**position 与 buffered position 十几秒纹丝不动**，
  但整机下行仍有 ~430KB/s —— 数据在下，播放器却读不到，典型是“分段里有一段没就绪”
- 三个真问题一起修：
  1. 分段线程原来只判断 `isSuccessful`，节点无视 Range 返回 **200 + 整包** 时会把整首歌写到错误偏移；
     现在严格要求 **HTTP 206**，否则立刻退回单连接；
  2. `open()` 原来只等第一段，其余段可能永远不来；现在**所有分段都要有数据**才开播，否则回退；
  3. 读超时从 30 秒缩到 **10 秒**，并加**熔断**：一旦超时，5 分钟内不再尝试多连接，直接用单连接，
     避免每次切歌都卡 30 秒

### UI：缓冲状态可见
- 播放页在「已缓冲不足」时显示「正在缓冲…」，不再只有按钮变成三个点
## v2.76.0 (2026-11-05)

### 并行连接数上限收到 8
- 档位改为 4 / 6 / 8 三档（默认 6），`Settings` 与数据源都强制 `coerceIn(4, 8)`，避免高并发触发 CDN 限速

### 疑似「多段合并导致破音/断续」：找到真实隐患并修掉
- 原来临时文件按 **URL 哈希** 命名：同一首歌被两个 DataSource 实例（播放器 + 缓存写入、或 seek 后重开）
  同时打开时，会往**同一个文件**里交错写入 → 读出的字节错位 → 解码破音/断续
- 现在每个实例使用独立随机文件名（URL 哈希 + UUID），关闭即删；另外清理 10 分钟以上的残留文件

### 音频诊断卡片扩充
新增：采样率、输出路由（蓝牙/有线/扬声器）、音频会话号、**缓冲余量**（buffered-position）、
**实时下行 KB/s**、多连接统计（段数/打开次数/回退次数/累计流量）、Sink 错误次数与时间戳跳变次数；
原有：文件、音质、文件大小（实际播放档位）、音质上限、码率、位数、声道、硬件卸载与 HAL 支持、PCM 缓冲、LoadControl、underrun 计数
## v2.75.0 (2026-11-05)

### 多连接实测：带宽够了，但播放被 AudioTrack 报错中断
- 6 条连接 20 秒下了 **22.9MB（≈1.15MB/s）**，带宽已经达到母带（192kHz FLAC）所需，
  但随后播放器报 `ERROR_CODE_FAILED_RUNTIME_CHECK`，`diag.log` 里前一条是
  `AUDIO_SINK_ERROR: Unexpected audio track timestamp discontinuity`
- 原因是**高采样率下 PCM 缓冲放太大**：192kHz 时 AudioTrack 用 12×（约 480ms）会触发时间戳不连续检查
- 修复：`sampleRate >= 96kHz` 时把缓冲倍数压到 **2×**（低采样率仍用 12×），既避开报错又保留抗抖动余量
- 顺带把切歌/关闭时中断分段线程的 `seg.. error: null` 日志静音（那是正常取消，不是错误）
## v2.74.0 (2026-11-05)

### 多连接并行数改为用户可调（4–32 条）
- 设置路径：我的 → 播放 → 多连接下载（实验）→ 开启后出现「并行连接数」
- 档位与说明（每档都标了大致带宽与风险）：
  `4 条`（≈0.8MB/s，保守） · `6 条 · 默认`（≈1.2MB/s） · `8 条`（≈1.6MB/s） · `10` · `12` · `16` · `20` · `24` · `32`
  条数越多总带宽越高，但 CDN 可能限速或触发风控，手机发热/耗电/流量也会上升
- 实现上还做了收敛：**每段不少于 512KB**，小文件不会开一堆空连接；仍保持「任何异常退回单连接」
- `diag.log` 会记录 `[mc] open size=..MB segs=N` 与关闭时每段的下载量，便于判断哪种条数在你的网络下最划算
## v2.73.0 (2026-11-05)

### 实测结果（方案 1+2）
**1) vkey 里没有 CDN 节点列表**
- 日志：`[cdn] vkey mid=... code=AI00/O801/F000/M800/M500 sips=0 urls=5 default=dl.stream.qqmusic.qq.com`
- 也就是说 **`sip` 一直是 0**，择优逻辑没有候选，只能落回默认节点 `dl.stream.qqmusic.qq.com`。
  这就是为什么无论怎么测速都是同一条慢链路

**2) 多连接确实能翻倍，但 4 条还不够**
- 同一首母带（162MB）实测：4 条连接各自 ~210KB/s，合计 **~845KB/s**（单连接是 208KB/s，约 4 倍）
- 192kHz FLAC 需要 ~1.1MB/s，4 条仍差一点；期间出现 `AUDIO_SINK_ERROR: timestamp discontinuity` → 掉缓冲后
  播放器报 `ERROR_CODE_FAILED_RUNTIME_CHECK`
- 因此把分段数从 4 提到 **6**（理论 ~1.26MB/s）

### 说明
- 多连接开关仍在「我的 → 播放 → 多连接下载（实验）」，默认关闭；失败会自动退回单连接
## v2.72.0 (2026-11-05)

### 母带缓冲：按方案 1+2 落地
**1) 先确认 vkey 到底给不给 CDN 节点**
- `TrackResolver` 现在会把 `sips=` 数量、请求到的音质 code、默认节点域名写进 `diag.log`（tag=cdn），
  一眼看出「是没节点可选」还是「选了慢节点」；CDN 选点也改为按 256KB 持续吞吐（上一版）

**2) 多连接分段下载（实验开关）**
- 新增 `MultiConnDataSource`：文件 > 4MB 时切成 4 段 Range 并行下载到本地临时文件，播放器按需读取；
  - 启动前先探 `Content-Range` 拿文件大小，不支持 Range 直接走单连接；
  - 等第一段有 64KB 或 4 秒超时才交给播放器，避免一上来卡死；
  - **任何异常（HTTP 错误、超时、分段线程失败）立即退回普通单连接**，保证一定能播；
  - 关闭/切歌时清理临时文件，只保留最近 3 个；
- 设置入口：我的 → 播放 → 「多连接下载（实验）」，默认关闭；`diag.log` 会记录每首的分段下载量（tag=mc）
## v2.71.0 (2026-11-04)

### 母带（192kHz FLAC）缓冲很久：实测定位
- 在手机上测到：缓冲期间整机下行只有 **208 KB/s（≈1.7 Mbps）**，而 192kHz/24bit FLAC 大约需要
  **1.1 MB/s（≈9 Mbps）**，差 5 倍以上 —— 无论缓冲多大都补不上，必然是反复 BUFFERING
- 同时 `diag.log` 记录到母带流的真实格式：`audio/flac 192000Hz ch=2`

### 改动：CDN 节点改用「持续吞吐」测速
- 原来只用 32KB 测「首个包延迟」，延迟低但带宽小的节点最容易被选中；
  现在对最多 4 个候选节点各拉 256KB，按 KB/s 选最快，并把候选速度和最终选择写进 diag.log（tag=cdn）
## v2.70.0 (2026-11-04)

### 修复：音质选择器与音频诊断里的文件大小对不上
- 两处各写了一套映射：选择器按所选档位算，诊断卡片里 Hi-Res 落到 `else` 分支显示成了 **FLAC** 的大小，
  于是同一首 Hi-Res 曲目在面板里是 229MB、卡片里却是另一个数
- 现在抽出统一的 `SongSize`：选择器、诊断卡片、下载都用同一份映射（128k/320k/FLAC/杜比取对应字段，Hi-Res/母带取 size_new）
- 诊断卡片把两个概念分开显示：
  - **文件大小** = 实际在播那个文件的大小，后面标注实际档位（例如「13.4 MB（实际播放：高品质）」）
  - **音质上限** = 你在选择器里选的档位及其对应文件大小（例如「Hi-Res · 229 MB」）
- 两者不一致是**正常的**：开了「卸载优先（播放用 MP3）」时，实际播的是 320k MP3，而音质上限仍是 Hi-Res
## v2.69.0 (2026-11-04)

### 新增：卸载优先（播放用 MP3）
- 你的设备 HAL 只支持 MP3 卸载（`hal mp3=true aac=false flac=false`），所以听 FLAC/OGG 必然要 CPU 解码+混音
- 新增开关（我的 → 播放 → 「卸载优先（播放用 MP3）」）：开启后**播放**统一走 320k MP3，从而激活硬件卸载；
  **下载仍按你选的音质（无损/母带）**，不受影响

### 关于「先把 FLAC/OGG 转成 MP3 再播」
- 不建议在设备上转码：① FLAC→MP3 是有损重编码，320k 已经达不到无损信息量；② 要先解码再编码，
  CPU 开销比直接解 FLAC 更大，恰好抵消卸载省下的 CPU；③ 还要处理 seek/无缝播放，复杂度高、收益为负
- 正确做法是直接用 QQ 源站提供的 320k MP3（M800）——零转码、零额外 CPU，这就是本开关做的事
## v2.68.0 (2026-11-04)

### 修复：切换音质其实没换源（一直播旧的 FLAC）
- 之前换档只是 `replaceMediaItem` 一个**完全相同 URI** 的 MediaItem，ExoPlayer 认为没变化，不会重新解析；
  状态卡片里编码一直是 `audio/flac` 就是这么来的
- 现在 MediaItem 的 URI 带上 `?q=<音质上限>`，换档即换 URI，数据源重新解析（顺带让「切音质立即生效」真正成立）

### 硬件卸载定位（本机实测）
- 启动探测结果：`hal mp3=true aac=false flac=false` —— 这台设备的 HAL **只支持 MP3 卸载**；
  AAC/FLAC 都不支持，所以听无损/母带永远不可能激活卸载
- QQ 的「Hi-Res」是 OGG/Vorbis，Android 卸载通道不支持 OGG
- 状态卡片新增：当前编码、HAL 对 MP3/AAC/FLAC 的支持、未激活原因
- 会话上的 Dolby「Music Listener」是 MIUI/Dolby 系统挂在媒体会话上的效果链，应用无权移除；
  想验证卸载需要：系统设置里关掉杜比音效 + 音质上限设为「高品质（MP3 320k）」
## v2.67.0 (2026-11-04)

### 修复：服务侧诊断日志丢失
- `Diag` 原来只在 `MainActivity.onCreate` 初始化，而播放服务往往先起来，导致 `offload`/`glitch` 这类服务侧日志一条都写不进去
- 现在 `PlaybackService.onCreate` 也会初始化，卸载支持探测结果（`hal mp3=.. aac=.. flac=..`）能正常落到 diag.log
## v2.66.0 (2026-11-04)

### 硬件卸载为什么没生效：状态卡片现在直接告诉你
- 状态卡片新增：**当前编码**（audio/mpeg、audio/vorbis、audio/flac…）、**设备 HAL 对 MP3/AAC/FLAC 的卸载支持**、
  以及未激活时的具体原因（编码不支持 / HAL 不支持 / 会话被系统音效占用）
- 启动时探测 `AudioManager.isOffloadedPlaybackSupported` 并写入 `diag.log`（tag=offload）
- 说明：QQ 的「Hi-Res」是 OGG/Vorbis，Android 的卸载通道**不支持 OGG**，这种曲目永远会走应用解码+混音；
  把音质上限设成「高品质（MP3 320k）」才有机会激活卸载
- 会话上的 Dolby「Music Listener」是系统（MIUI/Dolby）挂在媒体会话上的效果链，应用无权移除；
  有它挂着时框架不会选择卸载路径。要试卸载，需要先在系统设置里关掉杜比音效，并把音质上限设为高品质
## v2.65.0 (2026-11-04)

### 卡顿日志：开启时真正申请 root（兼容多种管理器）
- 新增 `RootShell`：依次尝试 `su`、`/system/bin/su`、`/system/xbin/su`、`/sbin/su`、`/vendor/bin/su`、
  `/debug_ramdisk/su`、Magisk（`/data/adb/magisk/magisk`）、KernelSU（`/data/adb/ksu/bin/ksud`），
  执行 `id` 等待最长 20 秒——首次调用会弹出管理器的授权框（有的管理器默认拒绝，需要手动允许本应用）
- 授权成功后，出现 underrun 时会自动用 root 抓 `logcat -d -t 400` 与 `dumpsys media.audio_flinger`，
  连同应用层事件一起写入 `/sdcard/Android/data/<包名>/files/diag-root.log`
- 开关打开时会在界面提示“正在申请 root 权限”，并回报最终结果（已授权/未授权）

### QQ 扫码登录：进一步确认是服务端 403
- 我在 PC 上复刻了完整链路（`xlogin` 预热拿 `pt_login_sig` → `ptqrshow` → `ptqrlogin`），
  三个域名（ssl.ptlogin2.qq.com / ptlogin2.qq.com / xui.ptlogin2.qq.com）全部 403 空响应；
  手机上同样记录 `ptqrlogin http=403 len=0` —— 与代码无关，是 QQ 对当前网络出口的拒绝
## v2.64.0 (2026-11-04)

### 我的页面重新分区（原来「播放与下载」一栏塞了 11 项）
- 拆成 5 张卡片：
  - **播放**：硬件音频卸载、PCM 缓冲、LoadControl 缓冲、卡顿自动降音质、付费内容（5 项）
  - **歌词与外观**：桌面歌词、蓝牙歌词、主题、清除歌词偏移（4 项）
  - **下载与存储**：下载管理、下载目录、清理缓存（3 项）
  - **音频诊断**（默认收起）：实时状态卡片 + 卡顿日志探测开关
  - **账号与关于**：登录状态、检查更新、关于
- 每行只留一句状态说明，详细解释移到对应档位对话框里，视觉上不再一屏塞满
## v2.63.0 (2026-11-04)

### QQ 扫码登录：找到真凶（HTTP 403，多为 VPN/代理）
- 我用 PC 直接打 QQ 的登录接口复现：`ptqrshow` 正常返回二维码，但 `ptqrlogin` 返回 **403 且响应体为空**，
  于是 App 里解析 `ptuiCB(...)` 必然失败 → 未扫码就报「无法解析扫码状态」
- 现在会把 HTTP 状态码写进错误提示：`扫码接口 HTTP 403（可能被 VPN/代理拦截，关掉 VPN 再试）`，
  并同时落盘到 `diag.log`
- 如果你手机上开着 VPN/代理，请先关掉再扫（微信登录走的域名不同，所以它不受影响）
## v2.62.0 (2026-11-04)

### 新增：两类缓冲可调（各 11 档，带说明）
- **PCM 缓冲（AudioTrack）**：解码后 PCM 的队列长度（系统最小缓冲 × 1…48 倍），越长越抗“相机/亮屏/桌面模糊”造成的断粮，代价是操作延迟；
- **LoadControl 缓冲**：提前下载/解码的音频量（15s/60s … 600s/1800s），越长越抗网络抖动；
- 两个入口都在「我的 → 播放与下载」，每个档位都有中文说明，默认值分别为 12× 与 60s/240s；改完重放生效

### 新增：音频状态卡片（实时刷新）
- 显示：当前文件、音质、文件大小、PCM 码率、位数、声道、**硬件卸载是否激活**、PCM 缓冲实际字节与毫秒、LoadControl 档位、underrun 计数与最近时间

### 新增：卡顿日志探测（可开关）
- 打开后通过 `AnalyticsListener` 记录 `onAudioUnderrun`（音频断粮）、`onAudioSinkError`、`onPlayerError`、
  缓冲状态切换、格式变化、音频属性变化，并附带当前前台应用、卸载状态、缓冲大小，写入 `diag.log` 持久留存；
- 系统层（AudioFlinger）日志需要 root，开关提示里已注明

### 修复
- **播放进度只保留当前曲**：切歌一律从 0 秒开始，不再把每首歌的进度都存下来；切歌时清掉其它曲目的记录
- **QQ 扫码「无法解析扫码状态」**：把 QQ 返回的原始响应前 240 字写进 `diag.log`，便于定位；
  （实测复现：未扫码时就报错，说明 ptqrlogin 返回的不是 `ptuiCB(...)`）
## v2.61.0 (2026-11-03)

### 修复：退出登录后仍在放歌、系统媒体键还能切歌
- 退出登录现在会调用 `PlayerController.stopAndClear()`：暂停、清空播放列表、释放 MediaController、
  清掉持久化队列并 `stopService`，通知栏/锁屏/蓝牙的媒体控件随之消失

### 排查：QQ 扫码登录点了没反应
- 之前轮询异常被 `getOrNull()` 静默吞掉，界面永远停在“已扫码，请确认”，也没有任何日志
- 现在：轮询连续失败会把错误显示在二维码下方；同时新增**落盘诊断日志** `Diag`
  （release 包被 R8 去掉 `Log.*`，logcat 看不到），写入
  `/sdcard/Android/data/com.tianxiaodudou.qqmusicdownloader/files/diag.log`，记录了 
  `ptuiCB` 状态码、授权跳转地址、最终 URL、code 以及异常栈
## v2.60.0 (2026-11-03)

### 修复：「推荐歌单」进去一直是空白（真因找到了）
- 上一版怀疑接口返回空，但真因是 `LaunchedEffect(view)` 里**根本没有 `HomeView.Songlists` 分支**：
  页面永远不会触发加载，`songlists` 一直是初始值，于是既没有列表也没有空态提示
- 现在补上分支：进入页面时若没有缓存就拉取，配合骨架屏与「暂无推荐歌单」空态；
  接口偶发返回空时仍会用「为你推荐」里的歌单卡片兜底
## v2.59.0 (2026-11-03)

### 修复：「推荐歌单」模块空白（实测发现）
- 我用 adb 逐个进入 9 个首页模块，「推荐歌单」页只有标题和返回按钮、没有任何歌单（`PlaylistSquare/GetRecommendFeed` 返回空）
- 现在该接口返回空时，自动回退为从「为你推荐」信息流里提取歌单卡片填充，页面不会再空
- 该页加载态也换成骨架屏；真的拿不到数据时显示「暂无推荐歌单」而不是空白
## v2.58.0 (2026-11-03)

### 移除播放速度
- 音乐播放器不需要倍速：删掉「更多」里的「播放速度」入口、速度面板、`changeSpeed` 与 `Settings` 读写，
  播放速度固定 1.0x（`PlayerController.speed` 保留为常量以兼容歌词/外推计算）

### 模块页加载态
- 「猜你喜欢」这类模块页在请求期间改成**骨架屏**（`SongListSkeleton`：封面块 + 标题条 + 副标题条 ×8），
  之前是居中的空白转圈，网络快时几乎看不到，看起来像白屏
- 骨架用主题色块绘制，没引入动画库，滚动不额外开销
## v2.57.0 (2026-11-03)

### 修复：面板开着时按返回会把面板和播放页一起关掉
- 原因：`ModalBottomSheet` 自己消费返回并关闭面板，同时 PlayerScreen 的 BackHandler 也在处理返回，
  面板刚被置空的瞬间它就走到了 `onExit()`，于是整页关闭
- 修复：面板打开期间禁用页面级返回（`BackHandler(enabled = sheet == null)`），返回只关面板
## v2.56.0 (2026-11-03)

### 修复：单曲循环不生效（唱完仍跳到下一首）
- 根因：切换播放模式只改了 UI 状态，**从未把模式同步给播放器**；播放列表走到末尾时 ExoPlayer 按默认行为自动前进，
  所以“单曲循环（图标带 1）”看起来只是换了图标
- 修复：`changeMode()` 现在把模式映射为播放器状态：
  - 列表循环 → `repeatMode = REPEAT_MODE_ALL`、`shuffleModeEnabled = false`
  - 单曲循环 → `repeatMode = REPEAT_MODE_ONE`
  - 随机播放 → `REPEAT_MODE_ALL` + `shuffleModeEnabled = true`
- 连接控制器时也会应用一次当前模式（重启后模式与 UI 一致）
- 「播完当前曲停止」改为在真正换曲时触发（单曲循环不会误触发）
## v2.55.0 (2026-11-03)

### 修复：播放页/迷你播放器的「上一首」点了没反应
- 根因：上一首/下一首用的是应用侧维护的 `index`，而它可能与播放器实际播放项不同步
  （恢复队列、系统媒体键切歌后都会漂移），导致算出来的目标就是当前曲，看起来“点了不动”
- 修复：**以上一首/下一首一律以 `controller.currentMediaItemIndex` 和 `mediaItemCount` 为准**，
  不再依赖本地 index；`playAt` 也改为按播放列表长度校验
- 顺带：上一首在所有入口都是直接切歌（不回本曲开头），迷你播放器新增的上一首按钮同样走这条路径
## v2.54.0 (2026-11-03)

### 音频
- AudioTrack 缓冲 8 倍 → **12 倍**：继续压缩“关相机回桌面”这类系统合成尖峰造成的 underrun 余量
  （代价：拖动进度/切歌的响应再慢约 50–80ms）

### 播放控制
- **所有入口的「上一首」都直接切上一首**，不再“超过 3 秒先回到本曲开头”（应用内按钮、迷你播放器、
  耳机/车机/锁屏统一同一行为）
- 迷你播放器新增「上一首」按钮（上一首 / 播放暂停 / 下一首 / 播放列表）
- 播放模式按钮的 `contentDescription` 带上当前模式（列表循环 / 单曲循环 / 随机播放），便于读屏与自动化验证
## v2.53.0 (2026-11-03)

### 排查结论与调整（相机/桌面切换时的咔顿）
- 现场证据（adb 复现 3+6 次相机开关）：卡顿全部发生在**关闭相机回到桌面**的瞬间，
  `RenderEngine makePassBlurBetterDownShader` + launcher `backgroundBlur` 同时出现，
  紧接着 `AudioFlinger: track(sessionID=473 我们的) ACTIVE underrun due to thread sleep of 1920 frames`（约 43ms）
- 同一时刻 `dumpsys media.audio_flinger` 显示我们的输出线程类型是 **MIXER**（不是 OFFLOAD），
  且会话上被系统挂了 Dolby「Music Listener」效果链——所以硬件卸载对当前曲目没有生效，
  音频必然经过混音线程，系统动画抢 CPU 时就会饿死
- 调整：AudioTrack 缓冲从 4 倍提到 **8 倍**（约 +80ms 余量），用延迟换抗抖动；
  「硬件音频卸载」开关保留，可 A/B 对比
## v2.52.0 (2026-11-03)

### 诊断增强：能对账「音频会话 / 硬件卸载 / underrun」
- 新增日志 `QQAudio: audioSession=<id>`（播放器音频会话号）与 `QQAudio: offload=true/false`、
  `offloadSleeping=...`（是否真的走了硬件卸载通道、是否进入卸载休眠）
- 新增设置项「硬件音频卸载」（我的 → 播放与下载，默认开启）：
  关闭后不再注册 `AudioOffloadSupportProvider`、不请求卸载模式，用于 A/B 对比咔顿是否与卸载有关（下次播放生效）
- 定位依据（上一轮日志）：`AudioFlinger: threadLoop: blocked before threadloop_write() for 51326 msecs, thread 37`
  与 `updateOffloaded() => offload 1 on audio io 37`、Dolby `EFFECT_CMD_OFFLOAD` 同刻发生，
  随后 ours（sessionId 473 / com.tianxiaodudou.qqmusicdownloader）出现 `ACTIVE underrun`（9 次）
## v2.51.0 (2026-11-03)

### 修复：2.49 起无法播放（媒体键全失效、不自动播放）
- 根因：2.49 加入的硬件卸载能力探测在**创建播放器之前**执行，其中构造 `AudioFormat` 的部分
  （FLAC 编码常量、`isOffloadedPlaybackSupported` 反射）在部分系统上会抛异常，
  而它外层只有服务 `onCreate` 的 `runCatching`，异常被吞掉 → 播放器与会话都没建起来 →
  `MediaController` 连不上 → 所有媒体键失效、点歌不自动播放
- 修复：探测整体用 `runCatching` 包住、逐项构造也各自兜底，并**挪到 MediaSession 建好之后**，
  失败只打一行 `AudioOffload` 日志，绝不影响播放器创建
- 服务初始化失败现在会打 `E/PlaybackService: 初始化失败`，不再静默
## v2.50.0 (2026-11-03)

### 修复：点歌后白屏并显示「还没有正在播放的歌曲」
- 根因：`play()` 里先判断 `controller` 是否已连上，没连上就直接返回，**队列和当前曲目都没写入状态**；
  界面于是拿到 `current == null`，显示空态白屏，表现为「没法放歌」
- 修复：先把队列/当前曲目写进状态（界面立刻有内容），控制器没连上时把播放请求挂起，
  连上后自动补执行；同时给 `MediaController` 连接加了失败重试（2 秒一次）与日志
- `playAt` 同样先更新当前曲目，避免同样的空态
## v2.49.0 (2026-11-03)

### 硬件卸载链路加诊断日志（确认是否真的绕过 CPU 解码）
- 启动时用 `AudioManager.isOffloadedPlaybackSupported` 逐项打印 MP3 / AAC / FLAC(44.1k) / FLAC(96k) 的结果，
  tag 为 `AudioOffload`，格式：`MP3 44.1k -> 支持卸载` / `不支持（会走 CPU 解码）`
- 说明：v2.48 起的配置走的是 Android 官方 offload 通道——**受支持的编码不再由应用解码**，
  压缩帧直接写入 AudioTrack 的卸载模式，由 DSP/音频 HAL 解码并输出；不支持时框架自动回退 PCM 路径
- FLAC 常量按 API 30+ 才存在的情况做了兼容（直接使用数值），避免老系统取不到
## v2.48.0 (2026-11-03)

### 新增：硬件音频卸载（audio offload）
- `DefaultAudioSink` 接入 `DefaultAudioOffloadSupportProvider`，并给播放器设置
  `AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED`：解码后的 PCM 直接走芯片的硬件音频通道，
  由 DSP/音频 HAL 硬件混音，**CPU 不再参与混音**，因此系统调度抖动、亮屏/回桌面时的抢 CPU 都不再影响出声
- 设备或编码不支持卸载时（例如部分蓝牙编解码、倍速播放、非整数采样率），框架会自动回退到普通 AudioTrack 路径，不会没声音
- 保留 AudioTrack 缓冲 4 倍的兜底设置（回退路径时仍然生效）
- 提示：卸载通道下系统级音效、均衡器这类后处理无法生效（这也是它省 CPU 的原因）；本版本来就不含任何效果器
## v2.47.0 (2026-11-03)

### 彻底移除音频效果器（干净版本）
- 删除 `EqProcessor` / `GainProcessor` / `ProcessorState` / `AudioFx`（文件与单测一并移除）
  以及 `DefaultAudioSink.setAudioProcessorChain(...)` 的接入，播放链路回到**原生 ExoPlayer 默认处理**
- 删除播放页「均衡器」入口与面板、设置里的「音量增益」入口与对话框，以及对应的 Settings 读写和键
- 保留 2.44 的两项与音效无关的稳定性改动：默认不创建任何系统 AudioEffect、AudioTrack 缓冲放大 4 倍
## v2.46.0 (2026-11-03)

### 修复：2.45 起全程咔咔声、没有正常音
- 根因：两个 AudioProcessor 的 `queueInput` 里用了「绝对下标写 + 手动设置 position」的方式填充输出缓冲区，
  没有走 Media3 要求的 `replaceOutputBuffer → 相对写入 → flip()` 流程，输出缓冲区的 limit 与实际数据长度不一致，
  播放器读到未初始化的尾部字节，表现为全程爆音
- 现在按官方示例重写：`replaceOutputBuffer(size)` → 逐样本 `putShort` → `flip()`，输入按帧相对读取；
  同时把声道数限制在 1–2（其它布局直接旁路），避免多声道时下标错位
## v2.45.0 (2026-11-03)

### 均衡器与音量增益改成播放器内部处理（AudioProcessor）
- 新增 `EqProcessor`（7 段 biquad，60/150/400/1k/2.5k/6k/12k Hz，预设沿用原来的 7 套曲线）与
  `GainProcessor`（0–9 dB + 峰值限幅），两者通过 `DefaultAudioSink.setAudioProcessorChain` 挂在
  **解码之后、写入 AudioTrack 之前**，不再使用系统 `AudioEffect`
- 为什么改：会话上挂任何 AudioEffect 都会强制 AudioFlinger 走混音+效果链，
  亮屏/回桌面时被系统动画抢调度就 underrun 爆音（上次日志已定位）。现在音频会话是干净的，
  AudioTrack 可以走直通/快速路径
- **即时生效**：两个处理器常驻不增删，改预设/改档位只写一个 volatile 参数，下一个 buffer 就生效，
  不重建 AudioSink、不暂停、不重配；感知延迟约等于当前 AudioTrack 缓冲深度（100–200ms）
- **无咔声**：增益做逐样本斜坡（约 40ms 过渡）；EQ 系数按 buffer 平滑逼近目标曲线；换预设是渐变而不是硬切
- 单测覆盖：EQ 旁路（±1 量化误差）、EQ 改变信号且不越界、增益旁路、增益放大且限幅不过载
## v2.44.0 (2026-11-03)

### 修复：亮屏 / 回桌面时 1–2 秒「咔啦咔啦」噪音（已抓到现场证据）
- 现象对应系统日志：`AudioFlinger: threadLoop: track(sessionID=305041) ACTIVE underrun due to thread sleep of 480 frames`，
  同一时刻系统正在做 `TO_BACK` 回到桌面、launcher 启动 `backgroundBlur……blurRadius(155)` 的重度模糊动画，
  音频混音线程被抢调度 → 缓冲被吃空 → 爆音
- 我们的放大器：只要给音频会话挂了任何 AudioEffect（均衡器/低音增强/响度增强），
  AudioFlinger 就必须走混音+效果链，抗抖动能力显著下降。之前即使均衡器「关闭」也会挂上效果器
- 修复 ①：效果器**按需创建**——均衡器预设为 0 时完全不创建 Equalizer/BassBoost，
  音量增益为 0 时完全不创建 LoudnessEnhancer；关闭时立即 release
- 修复 ②：把 AudioTrack 缓冲放大到系统最小值的 4 倍（自定义 RenderersFactory），
  给亮屏/返回桌面这类系统级卡顿留出余量（代价是少量输出延迟）
## v2.43.0 (2026-11-02)

### 新增：全局音量增益（10 档）
- 我的 → 播放与下载 → 「音量增益」，0 = 关闭（原始音量），1–9 对应 +1…+9 dB
- 实现用系统 `LoudnessEnhancer`（挂在服务侧播放器的音频会话上，与均衡器同一套 AudioFx），
  设置持久化，切歌/重启后自动生效；关闭时把 enhancer 置为 disabled，不参与音频链路
## v2.42.0 (2026-11-02)

### 修复：播放页顶栏的实时音质又不见了
- 原因：解耦后音质是异步解析的（服务侧 ResolvingDataSource），而徽章只在「解析回调」和「切歌事件」两个时刻写值，
  两者顺序不固定；命中直链缓存时又不会回调，于是经常落成空值。
- 现在三重保障：① 命中直链缓存也回调音质；② 切歌时若还没解析出结果，保留旧值不闪空；
  ③ 播放循环里每 200ms 用实际解析结果校正一次（自愈）
## v2.41.0 (2026-11-02)

### 修复
- **迷你播放器的播放列表按钮**：不再先进播放页，直接在桌面弹队列面板（AppRoot 里挂 `AppSheet + QueueSheet`，
  支持点歌、移除、清空、全部随机）
- **播放页要按两次返回才退出**：之前 PlayerScreen 的返回拦截只在「有面板打开」时启用，没面板时落到根层的返回链，
  中间又被覆盖层吃掉一次。现在播放页自己始终接管返回：有面板先关面板，否则直接退出播放页（一次就退）
## v2.40.0 (2026-11-02)

### 播放队列
- **队列持久化**：新增 QueueStore，把队列歌曲、当前曲目、播放进度写入 SharedPreferences；
  应用被杀/重启后自动恢复队列并定位到上次那首（不自动播放），播放位置也一并恢复
  - 保存时机：起播、入队、移除、切歌、清空队列，以及播放中每 5 秒存一次进度
  - 清空队列会同时清除本地快照
- **迷你播放器的播放列表按钮**：之前点了只是打开播放器，现在会直接弹出队列面板（PlayerScreen 新增 openQueue 参数）
## v2.39.0 (2026-11-02)

### 修复：检查更新下载失败/超时直接崩溃
- 根因：`Updater.download()` 里直接 `execute()` 拉流，网络超时/连接被重置/磁盘写失败都会抛异常，
  而调用方 `scope.launch` 没有 try-catch，未捕获异常直接把进程带走
- 现在：下载过程整体 `runCatching`，失败落日志并删除半成品文件，返回 null；
  调用侧再兜一层，失败只提示「下载失败，请检查网络后重试」，不影响应用运行
- 安装步骤也加了保护（无「安装未知应用」权限时只提示，不崩）
## v2.38.0 (2026-11-02)

### 修复 / 新增
- **切换音质立即生效**：之前换档只是清了直链缓存并重新定位，ExoPlayer 仍在用旧的 MediaSource，
  必须切歌才生效。现在替换当前 MediaItem 让数据源重新解析，并按原进度续播（播放中继续播、暂停仍暂停）
- **我的页账号卡片显示登录方式**：按会话里的 loginType 显示「QQ 登录 / 微信登录 / 手机号登录」标签，
  与会员标签同一行展示
## v2.37.0 (2026-11-02)

### 音质选择器显示文件信息
- 每一档都按当前歌曲的接口字段显示实际文件大小（128k/320k/FLAC/杜比的 size 字段，Hi-Res/母带取 size_new），
  例如「SQ 无损 · FLAC · 需会员 · 32.4 MB」；拿不到大小的档位不显示体积
- 配合上一版的两级着色：灰色=这首歌没有该档位、红色=有档位但账号无权限，可用档位直接显示格式与体积
## v2.36.0 (2026-11-02)

### 回退与修复
- **回退多连接数据源**：2.35 的 MultiConnDataSource 让起播直接失败（分段等待逻辑在真机上会卡住），
  已把数据源链路恢复到 2.34 的单连接 + 磁盘缓存，先保证能正常播放；多连接方案之后单独做并加保护开关
- **均衡器重新可用**：关闭时会完全脱离播放器，导致再次开启时效果器为空。现在记住最近一次音频会话，
  重新开启时按它重新挂载 Equalizer/BassBoost
- **音质面板两级着色**：灰色 = 这首歌没有该档位（不可点）；**红色 = 有档位但账号无权限**（提示需要会员）
- **全局播放器常驻**：迷你播放器不再因为未播放而隐藏，未播放时显示「未在播放」，右侧新增播放列表入口
- **桌面歌词自动隐藏**：不在播放状态时悬浮窗自动隐藏，恢复播放再显示
## v2.35.0 (2026-11-02)

### 多连接分段下载 + 本地缓存喂播放器（母带卡顿）
- 新增 MultiConnDataSource：播放器读数据时接到的请求会按 **6 段 HTTP Range 并行下载**到本地
  `cacheDir/parallel/<key>.bin`，播放器读到哪就到哪一段等数据，对外仍是一个普通 DataSource
- 小于 6MB 的文件、或服务端不支持 Range 时，自动退回原来的单连接 HTTP 数据源，不影响普通歌曲
- 整首下完会写 `.done` 标记：再次播放同一首直接本地读取（秒开、不再走网络），
  并只保留最近 6 首的分段缓存
- 数据源链路变为：qqmusic://track/<mid> → TrackResolver 解析直链（含 CDN 节点测速）→ 多连接分段缓存
- 说明：这是绕过「ExoPlayer 单连接」限制的标准做法（自定义 DataSource），代价是首次播放仍需等第一段到达
## v2.34.0 (2026-11-02)

### 修复：下载/播放速度只有 200KB/s（官方客户端能到 10MB/s）
- 根因：我们一直把直链写死成 `dl.stream.qqmusic.qq.com`，而 vkey 响应里本来就带一份 **sip 节点列表**，
  官方客户端正是从这份列表里测速择优。跨网/跨运营商时写死的那台节点很容易只有几百 KB/s
- 现在解析 vkey 时会读出 `sip`，对前 3 个节点各拉 32KB 做一次耗时探测，按最快节点拼直链，
  并把名次记在本进程内（之后同一首歌直接用最快节点，不再重复探测）
- 解析逻辑放在服务侧（`TrackResolver`），UI 不感知；有 8 分钟直链缓存

### 说明
- 首次播放每首会多花约 0.2–0.8s 做节点测速；如果实测仍然慢，下一步会做「多连接分段下载 + 本地缓存喂给播放器」
  （ExoPlayer 自身是单连接拉流，单连接跑不满带宽时只能靠这条路提速）
## v2.33.0 (2026-11-02)

### 播放器与 UI 完全解耦（按谷歌范例）
- **UI 不再持有 ExoPlayer**：`PlayerController` 重写为 `MediaController` 门面，
  `grep` 校验其内部已无任何 `exo` 引用
- 播放器与 `MediaSession` 完全由 `PlaybackService.onCreate` 创建并持有（`PlayerFactory` 统一构建）
- 所有命令（播放/暂停/上一首/下一首/seek/倍速/播放列表）都通过 `MediaController` 发给服务；
  状态（播放中、进度、缓冲、时长、当前曲目、音质）由控制器回调镜像成 Compose 可观察状态
- 歌曲元数据通过 `TrackCatalog`（mid → Song）共享，服务和 UI 不再互相持有对象；直链解析也在服务侧完成
- 删除不再需要的 `QueuePlayer`、`SessionBridge`（这两处正是之前媒体按键失效的根源），会话直接用原生 Player
- 均衡器挂在服务持有的播放器上；`preset=0` 时完全不创建效果器
- 进度做外推（`positionNow()`），逐字歌词仍然跟手
## v2.32.0 (2026-11-02)

### 播放器归属改成谷歌范例
- 新增 PlayerFactory：ExoPlayer 的构建（缓存、懒解析 DataSource、缓冲、音频属性）集中到一处
- **PlaybackService.onCreate 里创建 ExoPlayer 与 MediaSession 并持有**（之前是应用侧建好再交给服务），
  服务销毁时一并释放；PlayerController 通过 onPlayerReady 接管这个实例
- PlayerController 不再自己 new 播放器，只保留队列、音质、进度记忆等业务状态

### 均衡器
- **关闭状态完全脱离播放器**：preset=0 时直接 release，不创建 Equalizer/BassBoost，也不挂在音频会话上
- 播放页「更多」里的均衡器入口现在显示**均衡器的当前预设**（关闭 / 流行 / 摇滚 …），不再显示音质

### 说明
- 这一步把「播放器归服务」做到位了，但 UI 仍在同进程读 PlayerController 的门面状态，没有改走 MediaController；
  要完全对齐谷歌范例（UI 只通过 MediaController 拿状态和发命令）需要把队列/音质/进度这些状态整体搬到服务侧，
  是下一步，单独验证更稳
## v2.31.0 (2026-11-02)

### 修复
- **播放页顶栏的实时音质不见了**：切歌时读的是「解析前的缓存」，解析是懒加载的，所以拿到空值。
  现在 TrackResolver 解析完成后回调，命中当前曲就把实际音质写回徽章
- **音质上限选择器按歌曲置灰**：每首歌的可用档位不同（看 file.size_128mp3 / size_320mp3 / size_flac / size_dolby / size_new），
  没有的档位显示「这首歌没有该音质」并置灰不可点
- **均衡器重挂载加固**：同一 audioSessionId 不再重建 Equalizer/BassBoost（重复 new 会在输出链上产生咔哒声），
  短时间内重复回调也做去抖；仍然没有解决的话下一步会做「播放稳定后再挂效果器」
## v2.30.0 (2026-11-02)

### 系统接管改成「真·播放列表」（谷歌规范做法）
- 播放队列整体交给 ExoPlayer：每首歌一个 MediaItem，uri 是 qqmusic://track/<mid>，
  真实直链由 ResolvingDataSource 在播放到那首时才解析（音质上限、替换音源、缓存都在解析层做）
- 于是系统拿到的是**标准 Player**：通知栏/锁屏/蓝牙的上一首下一首由框架按时间线自动给出，
  不再依赖 ForwardingPlayer 包装或自定义按钮（这两样都删掉了）
- 会话直接用原生 Player 构建，命令随播放列表自然可用
- 上一首语义修正：系统侧「上一首」永远切上一首（不再先回到本曲开头）；应用内仍保留
  「3 秒内回上一首、超过 3 秒先回开头」的常见行为
## v2.29.0 (2026-11-02)

### 桌面歌词外观
- **更贴合文字**：水平内边距 10→6dp、垂直 10→4dp、行距 3→2dp，窗口几乎只剩文字本身
- **荧光描边**：窗口边缘加了一圈发光边框，由 3 层低透明度粗描边 + 1 层亮描边叠加，颜色取主题品牌色
  （日间也是同一套逻辑，换皮肤自动跟随）
- 测量宽度时为描边光晕预留 4dp，避免被窗口裁掉
## v2.28.0 (2026-11-02)

### 修复：通知/锁屏媒体卡片整体消失
- 2.26 改成「队列变化就重建 MediaSession」，重建过程一旦失败卡片就整块没了，而且不恢复。
  现在会话只在启动时建一次，永不重建
- 同时解决「没有下一首」：MediaSession 只在构建时读一次可用命令，而队列是后来才有的，
  所以 QueuePlayer 对「上一首/下一首」始终报告可用（真没队列时点了是空操作），
  并额外挂两个自定义按钮（上一首/下一首）由 onCustomCommand 转发到队列操作，保证三键齐全
- 应用内控制保持直连 PlayerController（2.25 起已验证可用），不受系统侧影响
## v2.27.0 (2026-11-02)

### 桌面歌词
- **换行更跟手**：旧实现里悬浮窗读的是 LyricsRuntime 的缓存字段（两层 ticker 叠加 + 按行时间戳判定），
  换行会慢半拍。现在悬浮窗自己按播放进度算当前句/下一句，40ms 刷新，并用「行首第一个字的时间」判定换行，
  第二行开口即变第一行
- **两行同字号**：第一行（当前句，逐字染色）与第二行（预告句）统一为 18sp 等宽加粗，只靠颜色区分主次
- **窗口贴字**：内边距从 18dp 收紧到 10dp，行距 3dp，宽度 = max(两行文字宽) + 内边距，高度 = 两行 + 内边距
- **限制在屏幕内**：拖动时实时 clamp，松手与重新显示时也会把坐标夹回屏幕范围，不会拖到屏幕外
## v2.26.0 (2026-11-02)

### 修复：通知栏/锁屏按钮缺失且无响应
- **会话改由服务创建**：MediaSessionService 在 onCreate 里创建并持有 MediaSession（之前是在应用侧建好再交给服务），
  onGetSession 直接返回它，符合 Media3 的生命周期约定
- **去掉自定义 Callback**：默认回调即可接受一切控制器与命令，避免我们自己的 onConnect/onPlayerCommandRequest 把命令挡掉
- **队列变化后重建会话**：MediaSession 缓存的是构建时的可用命令，队列从 1 首变成 20 首后不会自动多出「上一首/下一首」。
  现在 play()/enqueue() 改变队列长度时重建一次会话，命令与按钮跟着刷新

### 说明（关于「按不按谷歌规范」）
- 目前是 Media3 官方组件：MediaSessionService + MediaSession + MediaController
- 仍有一处结构性偏差：ExoPlayer 实例由应用内单例持有（因为播放队列、音质解析、缓存都在那一层），服务只承载会话。
  官方范例是服务自己 new ExoPlayer；彻底对齐需要把播放器、队列、音质解析整体迁进服务，代价较大，我打算下一版单独做
## v2.25.0 (2026-11-02)

### 修复：应用内控制全失效
- 2.22 起把应用内播放/暂停/上一首/下一首/seek 全改走 MediaController，控制器那侧没生效就导致
  按钮、进度条拖动、歌词点行全部失灵（列表点歌走的是另一条直连路径所以正常）。现在应用内一律直连
  PlayerController，恢复可靠操作；系统侧（通知/锁屏/蓝牙）仍由 MediaSession 承载
- MediaSession 继续用 QueuePlayer 包装补上上一首/下一首命令，另外加了两个自定义通知按钮
  （上一首/下一首，onCustomCommand 里转发到队列操作），保证通知卡片三个键齐全
- 播放器补上音频焦点与「耳机拔出暂停」（AudioAttributes usage=media + handleAudioBecomingNoisy）

### 修复：桌面歌词
- 之前 measure 只在首次做，文字变了只重绘不重新测量，窗口宽度停在占位文案上，所以只能显示四个半字。
  现在文字变化会 requestLayout 重新测量
- 改为两行：第一行当前句（逐字染色），第二行下一句（暗色小字）
- 尺寸自适应内容，并限制不超过屏幕宽度；单行超长时自动横向滚动，染色按文字宽度推进
## v2.24.0 (2026-11-02)

### 修复
- **媒体按钮全失效 / 通知卡片按钮不全**：我们一次只往 ExoPlayer 里放一首歌（队列在 PlayerController 里），
  所以系统看到的播放器没有「上一首/下一首」命令，通知栏就不显示这两个按钮，蓝牙和耳机按键也变成空操作。
  现在给 MediaSession 套了一层 QueuePlayer（ForwardingPlayer）把这两个命令补上并转发到队列操作，
  in-app、通知栏、锁屏、蓝牙按键都走同一条链路
- **夜间模式下局部黑字黑底**：Material3 的 MaterialTheme 本身不提供 LocalContentColor，
  没有 Surface 包裹时 Text 默认取黑色；深色皮肤下没写 color 的文字就成了黑底黑字。
  现在在主题根节点显式提供 LocalContentColor = 当前皮肤正文色，日间/夜间都正确
## v2.23.0 (2026-11-02)

### 新增：日间模式
- 新增浅色皮肤 LightColors（与深色同一套语义键）：背景 4 档、文字 5 档、品牌绿改用更深的 #12A150
  以保证白底对比度，状态色/控件色/描边/歌词色全部重算
- 主题模式三档：跟随系统 / 日间 / 夜间（我的 → 主题），持久化，切换即时生效
- 状态栏与导航栏图标随主题自动反转（浅色背景用深色图标）
- 桌面歌词悬浮窗跟随当前主题取色，切换主题后重建窗口
- Material 配色方案也切成 lightColorScheme / darkColorScheme，原生控件与主题一致
## v2.22.0 (2026-11-02)

### 系统接管（补齐文档要求的 UI ↔ Service 链路）
- 新增 SessionBridge：UI 的传输命令（播放/暂停/上一首/下一首/seek/倍速）优先经 MediaController
  发给 PlaybackService 里的 MediaSession，控制器未连上时自动退回直接操作播放器，不阻塞操作
- 播放页与迷你播放器的按钮、进度条拖动、歌词跳转全部改走 SessionBridge（ui 层已经没有直接调
  PlayerController 传输命令的地方）；状态展示仍读 PlayerController，避免两套状态源
- 应用启动时连接一次控制器（MediaController.Builder + SessionToken 指向 PlaybackService）
## v2.21.0 (2026-11-02)

### 主题系统（第七步：原生控件全部收口到组件层）
- 页面里的 Material 原生 Button / TextButton / OutlinedButton / IconButton / Switch / OutlinedTextField /
  HorizontalDivider / CircularProgressIndicator 全部替换为 App* 组件（`grep` 统计：ui/Components.kt 之外均为 0）
- 组件签名与 Material 保持一致（onClick/modifier/enabled/content），页面只换函数名，不改调用结构
- 新增 AppSpinner（内联小转圈）与 AppInput 的 label/placeholder 支持；AppDivider 支持自定义颜色与粗细
- 歌单选择弹层改用 AppSheet 统一容器

### 其它收尾
- 桌面歌词记住横向 + 纵向位置（之前只存纵向）
- MediaSession 显式实现 Callback（接受外部控制器连接、放行播放器命令）
## v2.20.0 (2026-11-02)

### 主题系统（第六步：组件层补齐）
- 新增组件：AppPrimaryButton（主按钮）、AppSecondaryButton（描边按钮）、AppTextButton（文字按钮）、
  AppIconButton（图标按钮，固定 44dp 热区）、AppSwitch（开关）、AppLinearProgress（进度条）、
  AppInput（输入框）、AppSheet（底部弹层容器：统一圆角/拖柄/底色）
- 已接入：歌曲列表多选工具条四个按钮、首页模块开关、搜索页输入框与搜索按钮、更新弹窗下载进度条
- 组件内部只引用 AppTheme，页面不再直接写 Material 组件的颜色参数
## v2.19.0 (2026-11-02)

### 主题系统（第五步：字面值清零 + 基础组件成型）
- 页面文件里的 `Color(0x…)`、`.sp`、`.dp` 字面值全部清零（`ui/theme/` 之外 `grep` 计数 0/0/0），
  尺寸与间距全部来自 AppDimens / AppShapes / AppTypography / AppColors
- 新增基础组件：AppChip（胶囊筛选片）、AppDivider（分割线）、LoadingBox（统一加载态）、EmptyState（统一空状态）
- 已接入：搜索页类型切换片、搜索中提示、歌单页的加载/空状态；后续页面逐步替换为这些组件
## v2.18.0 (2026-11-02)

### 主题系统（第四步：圆角与控件尺寸收敛）
- 圆角：所有 RoundedCornerShape(x.dp) 改为 AppTheme.shapes 语义 token（tag 4 / cover 8 / iconBlock 9 /
  cardSmall 10 / button 12 / cardMedium 14 / cardLarge 16 / dialog 18 / sheet 20 / pill）
- 图标尺寸：Modifier.size 改为 iconXs 10 / iconSm 16 / iconMd 20 / iconLg 22 / iconXl 24 / touchTarget 44
- 封面尺寸：coverXs 34 / coverSm 40 / coverLg 48 / coverXl 64 / coverHero 84–92；按钮高度、热区、
  线宽（hairline 0.6 / divider 1 / trackThin 1.5 / stroke2 2 / trackHeight 3.5）、弹层最大高度也都有 token
- 间距补档：1/3/7/9/10/11/13/18/20/22 进 AppDimens，页面里不再出现零散 dp 间距
- 尺寸类 dp 字面值从 179 处降到 36 处，剩余为个别一次性偏移（52/56/46/32 等），下一步继续收口
## v2.17.0 (2026-11-02)

### 主题系统（第三步：字号与间距收敛）
- 字号：全部 fontSize 字面值改为 AppTheme.typography 的 token（角标/说明/正文/标题/大标题五档），
  页面里不再出现 `.sp` 字面值（仅剩歌词区按字号缩放计算的动态值，属于业务计算）
- 间距：padding 参数与 Spacer 的高/宽改为 AppTheme.dimens（xs/sm/md/lg/xl 阶梯 + pagePadding），
  可读性上统一了页面边距与行内边距
- 桌面歌词悬浮窗的配色改为从 DarkColors 取（背景/未唱/已唱），不再写死十六进制

### 说明
- 还有约 180 处「尺寸类」dp 字面值（图标大小、封面尺寸、线宽、偏移等），
  这些不是间距阶梯能覆盖的，下一步按组件补语义 token（iconSm/Md/Lg、coverSm/Md/Lg、divider、knob 等）再替换
## v2.16.0 (2026-11-01)

### 蓝牙车机歌词（P2）
- 我的 → 播放与下载 新增「蓝牙歌词」开关（默认关闭）：开启后把当前歌词行写进 MediaMetadata 的 Title，
  车机蓝牙显示 Title 的位置就会滚歌词；歌手、封面、时长等字段保持不变
- 由 LyricsRuntime 的行变化回调驱动，只在换行时重建一次 MediaItem（整行粒度，不逐字）
- 关闭后立刻恢复显示歌名；开关状态持久化
- 说明：这是非标准协议（借 Title 字段），不同车机/协议栈兼容性不保证，所以默认关闭

### 说明
- 上一版的桌面歌词与这版共用 LyricsRuntime；播放器启动即开启歌词跟随（80ms），切歌自动切歌词
## v2.15.0 (2026-11-01)

### 桌面逐字歌词（P1）
- 新增 LyricsRuntime：当前歌词行 + 行内逐字进度的共享状态，播放页与悬浮窗用同一套 word 时间轴，
  切歌自动切歌词（命中歌词缓存不发请求）
- 新增 DesktopLyrics 悬浮窗：TYPE_APPLICATION_OVERLAY + FLAG_NOT_FOCUSABLE，不抢焦点；
  已唱部分用品牌色按宽度裁切、未唱部分低亮度，逐字推进不退化为整行；可拖动并记住纵向位置
- 我的 → 播放与下载 新增「桌面歌词」开关：未授权时跳系统「显示在其他应用上层」授权页，
  授权回来自动开启；服务（播放中）存活期间保持悬浮窗，服务销毁时一并移除
- Manifest 增加 SYSTEM_ALERT_WINDOW

### 说明
- 悬浮窗颜色暂按深色皮肤写死一组语义色；等主题支持多皮肤时改为从 AppColors 取
## v2.14.0 (2026-11-01)

### 系统接管（P0：MediaSession）
- 新增 PlaybackService（MediaSessionService）：把播放器的 MediaSession 交给系统，
  通知栏、锁屏、蓝牙车机、耳机/表冠按键都能控制播放、暂停、上一首/下一首与进度
- 每首歌都构造带元数据的 MediaItem：标题、歌手、专辑、时长、cover（artworkUri 500 封面），
  通知栏与锁屏直接显示；播放状态/进度/速度由播放器自动同步，无需手动拼 PlaybackState
- 会话 activity 指向 MainActivity（singleTop），点通知回到播放页
- Manifest：前台服务类型 mediaPlayback、MEDIA_BUTTON intent-filter、MediaButtonReceiver，
  权限 WAKE_LOCK / FOREGROUND_SERVICE / FOREGROUND_SERVICE_MEDIA_PLAYBACK / POST_NOTIFICATIONS
- Android 13+ 启动时申请通知权限；退到后台仍可继续播放，划掉任务时未在播放则停服务

### 说明
- UI 仍直接读 PlayerController 的状态（同一份 ExoPlayer），没有额外接一层 MediaController 转发；
  系统侧通过 MediaSession 拿到的状态与 UI 完全一致
## v2.13.0 (2026-11-01)

### 主题系统（第二步：页面颜色全部走主题变量）
- 播放页、歌词页、底部弹层、歌曲列表、我的页、评论/扩展弹层、社交页、登录页、搜索页、首页、详情页、
  模块设置页的颜色全部改成 AppTheme.colors / shapes / dimens / typography，不再有 Color(0x…) 字面值
- 语义映射：背景 4 档、文字 5 档、品牌色、状态色、控件色、描边、歌词三色；
  播放页进度条（已播/缓冲/轨道/圆点）分别走 progress / progressBuffered / textDisabled / bg
- 若干文字块从 fontSize 字面值改为 typography 样式（标题/正文/说明/角标）

### 下一步（进行中）
- 剩余 .sp / .dp 字面值继续收敛到 AppTypography / AppDimens
- MediaSession 系统接管（P0）、桌面逐字歌词（P1）、蓝牙歌词 Title（P2）
## v2.12.0 (2026-11-01)

### 主题系统（第一步：定义层 + 组件层）
- 新增 ui/theme 定义层：AppColors / AppShapes / AppStrokes / AppTypography / AppDimens / AppTheme，
  统一走 CompositionLocalProvider 注入，结构支持以后加浅色或其他皮肤
- DarkColors 从现有页面取值并重排语义（背景 4 档、文字 5 档、品牌 3 档、状态 4 组、控件色、描边、歌词色）
- 基础组件（入口卡、方形封面、分组卡、折叠卡、小节标题）改为只引用 AppTheme，不再写死颜色/圆角/字号
- 兼容层：Theme.kt 的 Brand/Bg/Surface/Text 常量保留为 DarkColors 别名，未改造的页面继续编译

### 下一步（进行中）
- 逐页把 Color(0x…) / .sp / .dp 字面值换成主题变量（播放页、列表、歌词页优先）
- 之后接入 MediaSession 系统接管、桌面逐字歌词、蓝牙歌词 Title
## v2.11.0 (2026-11-01)

### 新增设置项
- 「缓冲卡顿自动降音质」开关（我的 → 播放与下载）：关闭后卡顿不再自动降档，保持当前音质不变；
  默认开启（卡住 6 秒降一档，同一首最多两次）

### 修复
- **模块页返回直接跳回首页**：首页各模块的返回栈处理器在上次重构里丢了，现在恢复逐级返回
  （榜单歌曲 → 榜单列表 → 首页，专辑曲目 → 新碟列表，歌手歌曲 → 歌手列表，歌单曲目 → 歌单列表，卡片 → 为你推荐）
## v2.10.0 (2026-11-01)

### 首页模块重构
- **为你推荐改成模块入口**：首页不再直接铺信息流，只留入口墙；「为你推荐」和
  「从你的红心歌曲开始搜索」这类搜索引导书架不再出现在首页（后者直接过滤掉）
- **设置里只保留模块显隐开关**，条数设置取消：所有模块固定 **每页 15 条**
- **无限流**：所有模块列表滑到底继续加载 15 条（推荐歌单 / 新碟上架 / 每日推荐 / 猜你喜欢 / 榜单 / 歌单 / 专辑 / 歌手歌曲）
- **搜索也改成无限流**：单曲 / 歌手 / 专辑 / 歌单四个标签都是每页 15 条，滑到底自动续

### 修复
- **每日推荐、猜你喜欢每次点进去都是新内容**：模块列表内容会缓存下来，
  进出模块、切标签都复用同一份，只有手动「刷新」或改模块显隐才重新拉取
## v2.9.0 (2026-11-01)

### 音质上限（严格生效）
- 正在播放的音源不会超过设置里的音质上限：解析链路只从上限往下退；
  之前按旧上限预取的直链、以及已经下到本地的整首缓存，超过上限的一律作废，不再偷跑高码率
- 改上限立即生效：正在播放的歌会用当前进度马上重新解析并切过去（不重头播），同时清掉旧直链与卡顿降档状态
- 歌手名旁的音质徽章跟随实际音源实时刷新：本地缓存、网络直链、卡顿降档都会立刻改显示

### Media3 与预加载
- Media3 从 1.4.1 升到 **1.6.1**
- 当前这首起播稳定 2.5 秒后，用 4 个连接把整首并行拉到本地；中途网络一抖直接切本地文件续播，
  不再等降档重来（还是受音质上限约束）
- 说明：1.6.1 仍未提供 ExoPlayer.Builder 级的音频 offload 总开关（offload 走 RenderersFactory/AudioSink 内部），
  官方 PreloadManager 仍是实验 API，因此预加载继续用自己这套「并行整首下载 + 本地播放」
## v2.8.0 (2026-11-01)

### 缓冲 / 卡顿（这一版重点）
- **LoadControl 重新调参**：维持播放的最小缓冲 30s → **60s**，上限 180s → **240s**，
  起播 3s、卡顿后补 12s 再续播，另加 30s 回拖缓冲、优先按时间而非字节数。用几秒起播延迟换稳定
- **整首多连接预下载**（新增 AudioFetch）：对「下一首」按 HTTP Range 切成 4 段**并行**下载到本地
  （≤80MB），切歌时直接本地播放，起播和拖动都不碰网络。只在前一首已缓冲 15s 以上时开工，避免抢带宽；
  同一首并发去重、本地最多留 20 首 / 1.2GB
- **磁盘播放缓存**（上一版已加）继续生效：缓冲过的字节重听、回拖不再重下
- 「清理缓存」现在会一并清掉播放缓存与多连接音频缓存目录

### 说明
- ExoPlayer 1.4.1 还没有 PreloadConfiguration / 音频硬件卸载开关（setEnableAudioOffload 在 1.6+ 才有），
  所以预加载用自己实现的「整首并行预下」替代；要上官方 PreloadManager 需要升 Media3 大版本，风险另评
## v2.7.0 (2026-11-01)

### 调整
- **搜索入口挪到首页右上角**（顶栏图标），底部导航原来「搜索」的位置改成 **刷新首页**
- **首页数据会话内缓存**：切标签、进出模块页不再重新请求接口；只有手动点「刷新」或改首页模块设置才重载

### 修复
- **歌词一行太长被折成两行时，第二行一开始就整行染色**：改成按「视觉行」分别裁剪，
  第一行扫完才轮到第二行
- **高音质播放一卡一卡**：加了磁盘播放缓存（LRU 1.5GB，缓冲过的字节重听/回拖不用再下），
  缓冲窗口放大到「起播 2s / 保底 30s / 上限 180s」，并且卡住超过 6 秒会自动降一档音质重来（同一首最多两次）

### 体验
- 加到歌单弹层补了加载态：读取歌单显示转圈「正在读取歌单…」，点加入后显示「正在加入…」

## v2.6.1 (2026-11-01)

### 修复
- **播放页歌词上方压着一张小专辑图**：这是之前做的「旋转小封面」，画在歌词列表上层，歌词滚动时会和文字叠在一起。
  现在去掉这张覆盖图，歌词区只保留文字（背景的模糊封面不变），顶部留白也相应收紧

## v2.6.0 (2026-11-01)

### 新增
- **歌单编辑**：进入自己的歌单 → 多选 → 工具条多出「移出歌单」，从云端歌单直接删歌；
  添加歌曲继续用列表里的「收藏到歌单」（含新建歌单）

### 修复
- **搜索只出 4 条、还没有封面**：那 4 条来自最后的 smartbox 快搜，前面的接口在你的网络下都被挡了。
  现在多一层老版网页搜索（client_search_cp，实测匿名可用，一次 20 条、带专辑 mid 所以有封面），
  链路变成：移动端搜索 → 综合搜索适配器 → 老版网页搜索 → smartbox
- **首页模块里进二级/三级页面返回直接回首页**：模块页改成栈式导航，返回逐级退
  （榜单列表 → 榜单歌曲 → 首页），左上的「返回」按钮与系统返回键同步生效
- **播放页音质徽章显示的是文件格式**：之前显示 FLAC / Hi-Res 之类，现在显示音质名称
  （标准 / 高品质 / 无损 / Hi-Res / 母带 / 杜比）

## v2.5.9 (2026-11-01)

### 修复
- **检查更新看不到更新日志**：之前只读 GitHub API 的 release body，手机上网关一挡（API 被限流/不可达）就退化到
  「只用 302 跳转拿版本号」，断更日志也随之丢失。现在分开取：
  1. GitHub API 正文
  2. jsDelivr 上按 tag 取的 CHANGELOG.md（同源、国内可达、不受 API 限流）
  3. raw.githubusercontent 的 CHANGELOG.md
  4. releases.atom 的正文
  按顺序取到第一个非空即止，所以「有版本号没日志」的情况不会再出现

## v2.5.8 (2026-11-01)

### 新增
- **歌曲行右侧操作按钮**（参考 qqmcxzjm 的列表设计）：加入队列 / 收藏（我喜欢）/ 下载 / 更多，
  更多里是「收藏到歌单、查看歌手、查看专辑」；付费曲目的加入与下载置灰；时长挪到歌手名后面，给按钮让位
- **热搜词直接搜索**：点热搜词会跳到搜索页并立刻执行同一条搜索链路，不再单独走一套取歌逻辑

## v2.5.7 (2026-11-01)

### 修复
- **专辑里同一首歌重复出现**：专辑曲目的 name 字段对原版/伴奏是同一个字符串（如「天下有情人」×2），
  现在优先用 title 显示，能区分出「天下有情人 (伴奏)」
- **搜索整块搜不到东西**（搜索页所有类型、热搜词点进去）：搜索改成三路兜底，
  依次尝试移动端搜索接口 → 综合搜索适配器 do_search_v2 → smartbox 快搜；
  匿名也有结果，不再一次失败就空白
- **搜索页歌手 / 专辑标签空**：综合搜索与 smartbox 的歌手、专辑结果都补上了
- **专辑 / 歌手曲目偶发整页空白**：登录态异常时退回匿名读取公开数据，不再被 104403 卡死

## v2.5.6 (2026-11-01)

### 修复
- **新碟 / 歌手 / 排行榜点进去「暂无歌曲」**：这些接口把歌曲包在 `songInfo` 里（数组名是 `songList`），
  之前只按 `song_list` 找、也不解包，每首都拿不到 mid。现在统一解包，专辑与歌手曲目恢复正常
- **热搜词点进去没歌**：桌面版搜索接口在 Web comm 下常回空，改用移动端搜索接口 + Android comm
- **检查更新看不到更新日志**：更新弹窗现在显示完整 Release 更新日志（可滚动，去掉 Markdown 井号/星号）

### 优化
- 「我的」页改为折叠分组（内容与发现 / 播放与下载 / 账号与关于）：默认全部收起，一屏看完；
  同一时间只展开一组，点另一组会自动收起当前组

## v2.5.5 (2026-11-01)

### 修复
- **新碟上架没封面**：新碟接口经常不给封面字段，现在用专辑 mid 直接拼 CDN 地址；http 链接统一升级成 https
- **专辑点进去报 104403**：部分专辑只认数字 albumId，只传 albumMid 会被拒。现在先用 mid 查
  GetAlbumDetail 拿 albumId，再依次尝试 mid / albumId 两种参数
- **热门歌手显示「暂无歌手」**：SingerList 在 Web comm 下常回空，改用 Android comm 请求，
  并兼容 singerlist / singer_list / hotlist 三种返回字段
- **猜你喜欢只有 5 首**：服务端单次固定回 5 首（num 参数无效），现在按 from 偏移翻页凑够设置的条数
- **排行榜没有封面**：解析并显示榜单的 frontPicUrl / headPicUrl，榜单行加封面与曲目数
- 接口报错时的降级更彻底：非鉴权的错误码（104403 等）也会换一种 comm 重试，不再一次失败就整块空白

### 新增
- **返回键按层级回退**：下载管理 → 播放页（先关面板/词典/分享/关于）→ 详情页栈 → 非首页标签回到首页，
  到首页才交给系统退到桌面。模块页、搜索页、歌单详情、歌手/专辑详情都逐级返回

## v2.5.4 (2026-11-01)

### 修复
- **我的歌单没有封面**：歌单列表之前根本没渲染封面，接口里的 picurl/bigpicUrl/albumPicUrl 也没解析。
  现在「我的歌单」「收藏的歌单」「我的页-收藏的歌单」都显示 48dp 封面；
  自建歌单服务端封面为空时，自动取第一首歌的专辑封面补上
- **首页模块条数设置不生效**：条数原来没在客户端兜底，服务端单页有条数上限（约 20），
  设 30/50 也只拿到 20 条，设 5 条对推荐歌单更是完全没裁剪。现在两种情况都修了：
  先按设置的条数翻页凑够（推荐歌单 / 每日推荐 / 新碟上架 / 新歌速递），再在客户端按设置截止
- 首页模块设置里补了「当前 N 条」提示，改完能立刻看到值
- 首页「为你推荐」信息流组数从 2 组放宽到 3 组，条数设置同样生效

## v2.5.3 (2026-11-01)

### 修复
- 专辑封面全部不显示：QQ 封面 CDN 只认 300/500/800 三档，之前用了 200/400，全部 404；
  歌曲行/迷你播放器/播放页/详情页统一改用 300 或 500

### 预加载
- 列表：进入任意歌曲列表预取前 40 张封面；首页信息流与推荐歌单的封面也预取
- 播放：起播后预取上一首/下一首的直链（10 分钟有效），切歌直接命中
- 歌词：预取前后各一首的歌词，切歌不用等
- 播放器缓冲加大：起播 1.5s、缓冲合计 20–90s，弱网更稳

## v2.5.2 (2026-11-01)

- 修正音质「上限」语义：只会从所选档位往下自动降级，不会反向升档

## v2.5.1 (2026-11-01)

### 播放器
- 进度条新增「已缓冲」进度（白色），与已播放（绿色）、未播放（深灰）区分
- 顶栏演唱家旁新增实际音质标记（128k / 320k / FLAC / Hi-Res / 母带 / 杜比），显示真正在播的档位
- 音质弹层文案改为「音质上限」：设置的是上限，账号无权限时自动降级

## v2.5.0 (2026-11-01)

### UI 布局优化
- 首页入口墙从按钮堆改为 4 列图标卡（图标 + 名称），新增「发现」小节标题，间距统一
- 所有歌曲列表统一加 42dp 圆角封面缩略图，正在播放的歌曲显示高亮标记
- 「我的」页改为分组卡片：内容与发现 / 播放与下载 / 账号与关于，整页可滚动
- 搜索类型切换改为胶囊标签，热词/联想词也用胶囊样式
- 账号信息卡整体加卡片底色与圆角，会员到期信息与等级排布更紧凑

### 美化
- 统一卡片圆角（14–18dp）、卡片底色与低亮度描边，减少纯分割线
- 入口图标加浅色底块，标题/副标题字重与亮度分级
- 歌曲行、设置行的按压反馈与右侧箭头统一
- 首页、我的、搜索的留白与分组节奏统一

### 其他
- 发版时自动从本文件生成本页更新日志

## v2.4.4 (2026-11-01)

- 起播只发一次 vkey 请求（打包全部候选码率），点歌到出声约一次网络往返
- 解析音源期间点播放键不再重启解析，避免越点越慢

## v2.4.3 (2026-11-01)

- 起播不再整首下载无损，SQ 直链不可用时自动降 320k/128k，不再卡在「正在准备音源」

## v2.4.2 (2026-11-01)

- 修正付费判定：`pay_month=1` 的会员曲不再被置灰
- 我的页可滚动，检查更新/关于不再被挤到屏幕外；移除重复的收藏歌单入口

## v2.4.1 (2026-11-01)

- 修复只有超级会员时把豪华绿钻到期日误显示为普通会员

## v2.4.0 (2026-11-01)

- 登录态自动续期（保存 refresh 字段，失效时自动续期）
- 首页模块设置：逐模块开关 + 条数（5/10/20/30/50）
- 播放进度记忆（每 5 秒/切歌/暂停记录，重进续播）
- 我的页移除 uin，新增普通会员/超级会员到期时间

## v2.3.0 (2026-10-31)

- 六档音质（标准/高品质/SQ/Hi-Res/臻品母带/杜比），取不到自动降级
- 专辑/歌手/歌单详情页、收藏的专辑与歌单、歌单删除
- 搜索联想与分类搜索，相似歌曲/相关歌单/其他版本/标签/制作人/曲谱
- 评论、歌词 AI 词典、关注与粉丝、登录态检查

## v2.2.0 (2026-10-31)

- 付费内容设置（置灰/隐藏）、检查更新（内置下载 + 安装）、关于

## v2.1.1 / v2.1.0 (2026-10-31)

- 歌曲列表多选、全选/反选、批量入队/收藏/下载，新建歌单、收藏歌单
- 我的页账号资料（头像/昵称/会员类型/等级/剩余天数）
- 歌词逐帧平滑扫字

## v2.0.0 (2026-10-31)

- 从下载器改为播放器：新播放页（顶栏/滚动歌词/工具栏/进度与控制）、底部弹层体系
