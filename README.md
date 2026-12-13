# QQ音乐播放器（安卓）

本机运行的 QQ 音乐播放器 / 下载器：登录、搜索、歌单、推荐、播放（含无损解密）、逐字歌词、下载都在设备上完成，不依赖自建服务器。

## 安装

从 [Releases](https://github.com/Tianxiaodudou/qqmusic-android/releases) 下载 `*-qqmusic-player.apk`（Android 8.0+）。固定签名，可直接覆盖升级，不用卸载。

签名证书 SHA-256：

```
A0:F7:A1:C4:57:95:D1:0A:DB:31:41:AD:ED:77:03:16:FC:20:4E:08:E2:F7:F2:30:1E:20:F1:C3:47:B3:A9:CA
```

## 登录

- 微信扫码、手机验证码（发送/登录被拦时在 App 内弹半屏滑块验证）
- 多账号保存：未过期的账号一直保留，可随时切换；过期账号自动清理
- QQ 扫码接口对部分网络稳定返回 403，已移除入口

## 功能

- **首页**：推荐歌单、新歌速递、每日推荐、新碟上架、热门歌手、热搜榜、排行榜、猜你喜欢（可逐模块开关）
- **播放**：标准 / 高品质 / 无损 / Hi-Res / 母带 / 杜比六档，从设置上限向下自动降级；无损族走 EVkey + QMC2 解密并缓存
- **歌词**：QRC 逐字（平滑扫字），带翻译与音译；时间偏移按单曲记忆
- **下载**：按文件大小选档（无损 > 320k > 128k > 杜比，母带最后）；边听边存复用播放器缓存，不重复拉流；写标签/封面/歌词
- **桌面歌词**：系统悬浮窗，可拖动
- **其它**：续播（每首记住进度）、多选批量操作、睡眠定时、均衡器、倍速、检查更新

## 构建

需要 JDK 17 + Android SDK 36：

```bash
cd android
gradle assembleRelease -PappVersion=x.y.z
```

签名通过环境变量注入（`ANDROID_KEYSTORE_PATH` / `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_ALIAS` / `ANDROID_KEY_PASSWORD`），未设置时回退 debug 签名。

单元测试（3DES 与参考实现对拍）：

```bash
cd android && gradle testDebugUnitTest -PappVersion=x.y.z
```

## 目录

- `android/` —— Kotlin + Jetpack Compose
  - `net/` —— QQ 音乐接口、歌词、QMC2 解密、登录、下载
  - `player/` —— 全局播放器（队列 / 音质 / 模式 / 倍速 / 睡眠定时 / 均衡器 / 收藏 / 桌面歌词）
  - `ui/player/` —— 播放页
- `.github/workflows/build-apk.yml` —— 手动触发构建

## 说明

接口实现参考 [QQMusicApi](https://github.com/L-1124/QQMusicApi)，仅用于个人学习与自用；请勿用于绕过付费或分发版权内容。
