# qemo — QQ 贴表情（反应）面板 emoji 扩容模块

对象：`com.tencent.mobileqq` 9.3.50（arm64，Android 15/16 模拟器）。LSPosed 模块 + 自带设置页。

## 一、面板结构（实测）

「贴表情」面板已从旧 `AIOEmoReplyDialog` 迁到
`com.tencent.qqnt.aio.menu.emoreply.ui.AIOEmoReplyMorePanel`
（入口 `a(Context, MsgRecord, View, View, String, IAIOEmoReplyMorePanel$Source, int, j)`，调用方 `com.tencent.mobileqq.aio.helper.at.k`）。

面板数据 = `SystemAndEmojiEmoticonInfo.getRecentEmoticonPanelData(...)` 的合并结果：

| 组 | 来源 | 默认条数 |
|---|---|---|
| 系统表情（小黄脸） | `getSysEmotionPanelData` → `QQSysFaceUtil` | 216 |
| emoji 表情 | `QQEmojiUtil.getOrderList()` | **68** |
| 最近使用 | `com.tencent.qqnt.aio.emoReply.c.b(Integer)`（静态 6 项 ∪ 服务端配置） | 36 |

`c.b()` 没有条数上限，是去重并集；静态 6 项来自 `<clinit>` 硬编码的 server id
`76,124,66,277,282,99`（经 `QQSysFaceUtil.convertToLocal` + `isInEmoFilterList` 过滤）。

## 二、emoji 组为什么只有 68

- `QQEmojiUtil.getEmojiCount()` = 822（unicode 表长度，全部非空，所以 unicode 不能当合法性判据）。
- `QQSysAndEmojiResMgr.getResImpl(2)`：`getConfigEmoCount()` = 68、`getMaxLocalId()` = 223。
- `files/emoji/sys_emoji_config.json`（服端下发的面板配置，239 KB）四组：超级表情 30、小黄脸 192、隐藏 6、**emoji 68**。
- `QQSysFaceUtil.getFullFaceCodeList()` / `resInfo.getOrderList()` 也都只返回 68 —— 它们就是面板的候选集。

## 三、实测：1..223 全是真图（这是扩容依据）

对 `QQEmojiUtil.getEmojiDrawable(id)` 逐 id 取样：

```
distinct bitmaps=240   # 1..240 每个 id 都是独立位图，没有共用占位图
px: 1=56x56#ffca39  40=#f3f3f3  60=#0a42b4  100=#ac555a  150=#f8df89  200=#ac81ea  223=#ffcb3c
```

中心像素各不相同 → 都是真实表情图。只有 `id ≥ 224` 是 `URLDrawable`（远程/未下载，面板上画成灰笑脸）。

**结论**：emoji 组可以从 68 扩到 **223 个全真图**，不需要服端配置；再往上（224..822）只能是占位图。

## 四、模块行为

`QQEmojiUtil.getOrderList()` afterHook：把 `1..223` 里不在原列表的编号追加进去（去重、升序），
判据是 `getEmojiDrawable(id)` 返回 `BitmapDrawable`。实测 **68 → 223（+155）**，面板无假笑脸。

开关 `占位图（空 emoji）` 打开后，判据放宽到 `1..822`，`URLDrawable` 的编号也追加（会有灰占位图）。
`/data/data/com.tencent.mobileqq/files/qemo.off` 存在时整模块停用。

## 五、设置页（桌面「QEmo」应用）

- 纯代码布局：`Theme.DeviceDefault.NoActionBar`，背景取 `?android:attr/colorBackground`（跟随系统深浅色），
  文字颜色按背景亮度自动取深/浅。
- 居中一行：`占位图（空 emoji）` + Switch，下方一行小字说明。
- **不需要任何权限、不需要 `pm grant`**，通道是广播：
  1. 拨动开关 → `sendBroadcast(qemo.SETTING, v, pkg=com.tencent.mobileqq)`；
  2. QQ 侧模块（注册在应用进程里）收到后缓存 + 写 `files/qemo.showph`；
  3. QQ 冷启动时主动发 `qemo.QUERY`，设置页的 `QueryReceiver` 用当前值回广播 —— 所以即使先拨开关后开 QQ 也能同步；
  4. 模块取值顺序：内存缓存 → `files/qemo.showph` → `content://qemo.settings` → 默认关。
- `content://qemo.settings` 的 `call("get")` 仍保留，但 Android 11+ 的包可见性会让 QQ 读到
  `Unknown authority`，所以只当调试用，不再依赖它（也不再写 `Settings.Global`，那个才需要
  `WRITE_SECURE_SETTINGS`）。

## 六、构建（不依赖 Android SDK）

先准备 `lib/`（不入库）：

| 文件 | 来源 | 用途 |
|---|---|---|
| `lib/android-4.1.1.4.jar` | 任意 Android SDK `platforms/android-*/android.jar` | aapt 的 `-I`、javac 的 android 类 |
| `lib/r8-8.3.37.jar` | Maven `com.android.tools:r8:8.3.37` | 内含 `D8`，做 dex |
| `lib/qemo.keystore` | 首次运行 `build.sh` 自动生成 | 签名（自己保管，别提交） |

```sh
bash build.sh     # javac + d8 + aapt + apksigner，产物 qemo.apk
```

- `stub/` 是 Xposed API 的最小桩（编译用，运行期由 LSPosed 提供）；
- 安装：`pm install -r -d qemo.apk` → LSPosed 里确认模块已启用 → 强制停止并重启 QQ。

## 七、下载

预编译包挂在 [Release v1.1](https://github.com/XanderRiver/qemo/releases/tag/v1.1)：

- 附件 `qemo.apk`，20,939 字节
- sha256 `11e94f469c5d07aa71d890c4d6f6760834ecc5e8ddba0e41077351a4048579a7`
- 直链 <https://github.com/XanderRiver/qemo/releases/download/v1.1/qemo.apk>

## 八、日志

`/data/data/com.tencent.mobileqq/files/qemo.log`：

```
showPlaceholder=true/false
emojiOrderList size=68 -> 223 (+155/822 noUni=0 noValid=599 cfgCnt=68 maxLocal=223)
```

## 九、旧路径（已确认未被调用）

`com.tencent.qqnt.emotion.emoreply.EmoReplyUtils.b(List)` 里 `subList(0, COLUMNNUM*0)` 恒为空，
但 hook 计数为 0，不是本问题的原因。
