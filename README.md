# 超级高德 · 广汽埃安 LX

[下载 v0.24.55](https://github.com/i6941/super-amap/releases/tag/v0.24.55) · [每版改了什么](https://github.com/i6941/super-amap/blob/main/CHANGELOG.md) · [手机反馈](https://amap.mantadesk.app/feedback/) · [改造笔记](https://github.com/i6941/super-amap/blob/main/docs/aion-lx-engineering-notes.md)

这是车友为广汽埃安 LX 做的导航适配。中控用新版高德，仪表同步导航，原车桌面入口和语音通过 LX 转接包衔接。不同年款、配置和固件的表现可能不同。

请驻车后在「高级设置 → 系统与更新 → 在线更新」升级主包至 324。已安装 LX 692 的车友无需重装转接包。语音测试 11、手机反馈 2 保持不变。

## 第一次装，选哪个包？

| 文件 | 装在哪里 | 用途 |
| --- | --- | --- |
| [超级高德 324](https://github.com/i6941/super-amap/releases/download/v0.24.55/super-amap-code26000324.apk) | 车机，先装 | 主屏地图、仪表导航、高级设置和更新。完整版本号为 26000324 |
| [LX 转接包 692](https://github.com/i6941/super-amap/releases/download/v0.24.55/aion-lx-amap-relay-code692.apk) | 适配的 LX 车机，后装 | 使用原车高德的包名，承接桌面、语音、飞屏唤起和部分车辆联动 |
| [语音测试 11](https://github.com/i6941/super-amap/releases/download/v0.24.55/super-voice-kws-code11.apk) | 车机，可选 | 测试麦克风与离线唤醒，日常使用原车语音无需安装 |
| [手机反馈 2](https://github.com/i6941/super-amap/releases/download/v0.24.55/feedback.apk) | Android 手机，可选 | 拍照、文字反馈。iPhone 用上方手机反馈网页 |

首次安装需手动完成。转接包涉及原车导航入口，先确认本车系统允许覆盖且有恢复途径。若出现签名不匹配或安装失败，请保留原车应用和数据，记下提示再反馈。一次只更新一个包，等高德重新打开后回到设置核对版本。

## 上车能用什么

| 场景 | 使用方法和限制 |
| --- | --- |
| 仪表导航 | 显示转向、车道、到达时间、路况和高速提示。仪表左侧有常驻车辆信息时，可在高级设置调避让。原车仪表是否隐藏胎压由车辆侧决定 |
| 路口放大 | 324 起提前加载仪表矢量样式，收到数据后优先在飞屏原生绘制。主屏在前台且布局符合条件、仪表矢量图绘制失败时，尝试补显主屏的普通岔路图。317 起补图在导航卡下方，补图期间暂时隐藏服务区和收费站，退图后恢复。并非每个路口都有图 |
| 服务区充电 | 316 新增。登录车机高德、联网并有有效定位后，导航中按本方向第一服务区匹配充电子站。无需打开搜索页。读法见下方 |
| 动态续航 | 主屏和仪表可分别设置。读数受近期有效行程、车况和驾驶习惯影响，不能据此判断实际电池容量 |
| 右屏桌面 | 可选择桌面宠物、原车地图或新版地图。新版地图仍在测试，出现黑屏可先切回宠物或原车地图 |
| 自动 360 | 可选关闭、上电或挂挡触发。自动打开后默认 10 秒请求关闭，可拖动选择 1～15 秒。调用原车界面，冷车可能延迟或黑屏。驻车后可在设置反馈上一次画面 |
| 车辆联动 | 多驾驶员、座椅和空调联动属于实验功能，依赖车辆配置。按需开启，先驻车核实实际动作。座椅默认停放满两小时后判断，6～72 小时旧天气最多一档，超过三天不自动开启 |

### 怎么看充电数字

「国3/6 理3/3」表示国网 6 个快充空闲 3 个，理想 3 个快充全部空闲。品牌固定用单字，国、理、蔚、特、星、鹏分别代表国网、理想、蔚来、特来电、星星充电、小鹏。慢充标「慢」。有空位的站优先，同等状态下先快充，再按国、理、蔚等顺序排列。+N 表示另有 N 个有读数的站，数字不跨站相加。

「共8」只知道总数。「0/8」表示本次数据明确返回零空闲。没有数字时，可能是账号尚未同步、距离较远、方向无法确认或运营商没有返回有效数据。缺失的站不计入 +N。

查询使用高德车机原生附近充电站服务，按当前位置查询，最多每分钟发起一次。空闲数据超过 75 秒不再展示，可能回到总数。只展示能与当前路线对应的站点，经过服务区、切换路线或会话过期后需重新匹配。到站时以现场为准。

## 遇到问题怎么反馈

1. 驻车后打开「高级设置 → 手机反馈」，首次按页面提示配对。iPhone 可在 Safari 中把网页添加到主屏幕。
2. 写清大概时间、主包与转接包版本、刚做的操作和实际现象。例如「冷车挂 D 后约 5 秒，360 有按钮但画面全黑」。拍照前注意遮挡地址、车牌和账号。
3. 也可使用 [GitHub 公开反馈](https://github.com/i6941/super-amap/issues/new?template=bug_report.yml)。公开页面请勿上传含个人信息的日志、照片或配对码。

高级设置里可以分别管理详细行程记录、主包诊断和转接包诊断。行程记录和主包诊断同时开启时会上传续航估算依据及有效行程汇总。转接包诊断涉及桌面、360、车辆配置和能源数据。双包诊断共用随机编号关联多次启动，不含 VIN，清除转接包数据后编号会更换。版本活跃统计另用本机随机编号。关闭诊断后，充电卡片仍可在本机匹配，查询附近充电站仍需联网。

## 特别致谢

车机上可在「高级设置 → 系统与更新」底部查看。

- **金牌测试车友「树叶」**，谢谢你一版接一版地跑实车，把仪表和中控拍在同一画面里。普通岔路主屏有图、仪表却没图，区间测速时有时无，360 弹出却黑屏，这些细节都帮我们找到了复测方向。也谢谢你在修完后再跑一趟。
- **车友「我要去钓蟹」**，感谢你分享早期改装包和修改经验。超级高德最初的适配参考了你的版本，许多修改方法也从中学来。感谢你为后续的 LX 适配打下基础。

## 开发与验证

[改造笔记](docs/aion-lx-engineering-notes.md) · [更新日志](CHANGELOG.md) · [历史构建报告](releases/code168.json)

公开仓库包含更新工具、诊断示例和部分客户端代码。早期报告用于追溯历史，当前安装包以上方链接为准。车机诊断与公开 Issue 分开处理。

## Local verification

Python 3.11 or later is required. Install `requirements.txt`, then run `python -m unittest discover -s . -v`. The test uses a generated TLS certificate, a synthetic event and a temporary database.

`release_manifest.py` generates and verifies detached RSA-SHA256 release metadata. It needs the Android SDK's `apksigner.jar`. The release URL must use HTTPS. The verifier checks the signature on the manifest, SHA-256 and size of the APK, package name, current and offered version codes, and the APK signing identity on Android API 27. Back up the APK signing key and the release metadata key independently. An already distributed key or its passphrase does not belong in Git history.


### 在线更新文件

主包与 LX 转接包独立读取 `updates/` 下各自的 JSON 清单和分离签名。扩展工具使用 `extensions.json`，版本摘要在 `updates/notes/`。发布时同步核对版本、文件大小、SHA-256 和安装包签名。
