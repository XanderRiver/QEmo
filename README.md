# QEmo — QQ 贴表情面板 emoji 扩容模块

仅在QQ版本9.3.50测试通过，其余版本请自行测试。

## 面板结构（实测）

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
