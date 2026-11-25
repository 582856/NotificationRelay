# 更新记录

## 平板 0.1.38-beta.1 / 手机 0.1.12-beta.1（预发布）

- 增加双向超级岛、平板方向开关、可用按钮与手动清除同步。
- 手机息屏时首次发送；锁屏亮屏保留已同步的岛，连续解锁一分钟后撤回。
- 超级岛优先走局域网，六个外卖来源可回退远程通道。普通云通知使用真实来源，能否跨网送达取决于原厂支持。

GitHub 原仓库已不可访问。本记录完整保留本地已有更新日志，并补充本地 Git 历史中可恢复的版本与提交记录；无法保证与原 GitHub Release 说明逐字一致。Codeberg 仅发布最新版本安装包，历史版本保留更新记录。

## 平板 0.1.26 / 手机 RelayQuiet 0.1.4（云通道）

- 平板通知功能开启时，使用原厂 MiPush 流程请求云接收注册。
- 云通知接收保留账号、隐私、应用订阅、平板通知总开关和息屏过滤。
- 手机对已订阅的平板，在局域网及镜像链路均不可用且原厂加密就绪时，选择原厂云发送；局域网仍走原有通道。
- 每次通知选择一个发送通道，云端受理沿用原厂错误处理；手机的免亮屏判断继续使用原有近场成功回调与屏幕状态。
- 扩展应用使用兼容的云传输标识，加密通知保留真实身份；平板恢复真实来源后执行原厂应用订阅检查，显示对应应用名称和图标。
- 云端订阅请求自动补充传输标识，应用列表开关继续保存用户选择；订阅诊断记录云端业务返回码。
- 本机已验证微信与小红书跨网络投递；使用前在可互联环境完成订阅及原厂密钥交换。

## 平板 0.1.25 / Debug 诊断版

- 增加入口诊断版，提供桌面诊断入口与日志导出，记录框架加载、实际米联页面和通知设置跳转阶段。
- 正式版和诊断版使用相同包名及签名，均启用 R8 和资源压缩，可覆盖切换。
- 同批发布手机端 RelayQuiet 0.1.3，源码位于 `phone/`。

## 平板 0.1.24

- 隐藏游戏侧边栏白条，保留原有手势唤出。

## 平板 0.1.23

- 弹幕标题恢复显示来源设备机型。

## 平板 0.1.22

- 流转弹幕显示来源应用图标，图标不可用时显示应用名。
- 弹幕文字上限调整为 120 个 Unicode 字符。

## 平板 0.1.21

- 原厂弹幕通知的应用管理和接收名单支持设备互联。
- 弹幕功能作用域增加平板管家与弹幕通知。

## 平板 0.1.20

- 主动向手机端推送亮屏、息屏状态，配合手机模块判断流转通知的锁屏亮屏行为。

## 平板 0.1.19

- 合并通知的设备互联来源角标采用对应圆角。

## 手机 RelayQuiet 0.1.3

- 纳入同仓库源码与联合发布，配套平板 0.1.25。
- 沿用 200 毫秒判断窗口及订阅应用缓存机制。

## 手机 RelayQuiet 0.1.2

- 仅已开启跨设备通知的应用进入免亮屏判断。
- 应用名单启动时缓存，随订阅开关变化更新；通知到来时查询内存快照。

## 手机 RelayQuiet 0.1.1

- 免亮屏判断窗口调整为最多 200 毫秒，超时恢复系统提醒。

## 手机 RelayQuiet 0.1.0

- 通知发送成功且平板状态为亮屏时，抑制对应通知的手机锁屏亮屏。
- 平板息屏、状态未知或发送失败时，沿用手机原有提醒。


## Git 历史恢复的版本记录

### 0.1.25

- 2026-10-16：Release tablet 0.1.25 diagnostics and phone 0.1.3（`7ec018e`）

### 0.1.19

- 2026-10-15：Clip relay source badge to matching rounded corners（`550279d`）
- 2026-10-15：Match native relay badge size and outward placement（`e01b93e`）
- 2026-10-15：Preserve relay source badge on grouped notifications（`f71c2b5`）

### 0.1.18

- 2026-10-15：Fix relay status bar grouping and collapsed notification icons（`763a1bd`）

### 0.1.15

- 2026-10-15：Add phone-to-tablet notification icon（`df18cac`）
- 2026-10-15：Put module scope on a separate line（`7614597`）
- 2026-10-14：Rename module and add LSPosed settings shortcut（`5c87eb6`）
- 2026-10-14：Initial commit（`eb38f4d`）

## 本地完整提交记录

- 2026-10-16 · `7ec018e` · Release tablet 0.1.25 diagnostics and phone 0.1.3
- 2026-10-15 · `550279d` · Clip relay source badge to matching rounded corners
- 2026-10-15 · `e01b93e` · Match native relay badge size and outward placement
- 2026-10-15 · `f71c2b5` · Preserve relay source badge on grouped notifications
- 2026-10-15 · `763a1bd` · Fix relay status bar grouping and collapsed notification icons
- 2026-10-15 · `df18cac` · Add phone-to-tablet notification icon
- 2026-10-15 · `7614597` · Put module scope on a separate line
- 2026-10-14 · `5c87eb6` · Rename module and add LSPosed settings shortcut
- 2026-10-14 · `eb38f4d` · Initial commit
