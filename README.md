<div align="center">

<img src="docs/icon.png" width="112" alt="轻递" />

# 轻递 · QingDi

**不登录、无广告的 Android 快递查询与物流订阅 App**

输入单号就能查快递；第一次查询后自动订阅，物流有变化时通知你。

[![Android](https://img.shields.io/badge/Android-6.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![No Ads](https://img.shields.io/badge/ads-none-2ea44f?style=flat-square)](#为什么没有广告)
[![Free](https://img.shields.io/badge/price-free-3b82f6?style=flat-square)](#支持开发)
[![License](https://img.shields.io/badge/license-MIT-8b5cf6?style=flat-square)](LICENSE)

[功能](#功能) · [安装](#安装) · [使用](#使用) · [主题](#主题) · [隐私](#隐私与数据) · [免责声明](#免责声明) · [构建](#构建) · [支持开发](#支持开发)

</div>

---

## 简介

轻递是一个完全免费、无广告、不需要注册账号的原生 Android 快递查询工具。

- 单号自己填，自动识别快递公司，也可手动选择
- 第一次查询后自动加入订阅
- 后台约每 30 分钟检查一次物流，有变化发通知
- 点通知直达该快递的完整物流时间线
- 深色 / 浅色主题可切换
- 数据只保存在本机，没有服务器、统计 SDK 或广告 SDK

> 这是个人开源项目，不是快递公司或快递100的官方客户端。

## 功能

- **查询与识别**：支持字母 / 数字单号，自动匹配常用快递公司
- **物流订阅**：查询后自动订阅，列表集中管理
- **通知提醒**：物流轨迹变化时发通知；通知点开直达详情
- **完整时间线**：最新轨迹高亮，支持复制单号
- **批量操作**：全部刷新、单条刷新、删除、清空订阅
- **手机后四位**：适配顺丰等需要验证的单号
- **深色 / 浅色主题**：设置页一键切换，立即生效
- **关于与免责声明**：GitHub、完整免责声明、开源许可均可在系统浏览器中打开
- **赞赏支持**：微信赞赏码完全自愿，不影响任何功能，可保存到相册
- **隐私友好**：不登录、不采集账号、不接入广告或分析 SDK

## 安装

### 方式一：下载 APK

发布页：[GitHub Releases](https://github.com/lilaixuan/qingdi/releases/latest)

仓库内也保留了一份构建产物：

- [`dist/QingDi-1.1.0.apk`](https://github.com/lilaixuan/qingdi/raw/main/dist/QingDi-1.1.0.apk)

> 手机提示「未知来源应用」时，需要在系统设置里允许当前文件管理器或浏览器安装应用。

### 方式二：自行构建

见下方[构建](#构建)章节。

最低支持 **Android 6.0（API 23）**，目标版本 API 34。

## 使用

1. 输入快递单号，可选填手机后四位
2. 点「查询并订阅」
3. 在「订阅」页查看全部订阅，点卡片查看物流时间线
4. 在「设置」里开启通知、切换主题、查看关于或赞赏码

订阅后不需要保持 App 打开。系统会通过 `JobScheduler` 在后台检查，约每 30 分钟一次；省电模式或厂商后台限制可能让检查延后。

## 主题

设置 → 外观 → 深色模式：

- 打开：深色主题（默认）
- 关闭：白色主题

切换后会立即重新加载界面。主题偏好只保存在本机。

## 通知

- 首次订阅时会请求 Android 13+ 的通知权限
- 只有物流信息发生变化才会通知
- 第一次订阅不会重复提醒
- 接口暂时查不到结果时，会保留上一次的轨迹，不会清空记录
- 若收不到通知：系统设置 → 应用 → 轻递 → 通知，允许通知
- 强行停止 App 后后台检查会暂停，重新打开即可恢复

## 隐私与数据

- 单号只发送给快递100公开查询页（`kuaidi100.com`），用于查询物流
- 订阅列表、主题偏好保存在本机 `SharedPreferences`
- 没有账号、云同步、广告、统计 SDK
- 赞赏码是外部微信二维码；App 不读取、不记录任何支付信息
- 删除 App 即清除本机订阅记录

完整说明见 [PRIVACY.md](PRIVACY.md)。

## 为什么没有广告

不卖会员、不接广告，查询使用免登录的公开物流查询页；没有服务器成本需要转嫁给你。免费功能完整可用。

## 免责声明

> **本项目为个人学习与技术交流项目，与快递100及各快递公司无隶属或合作关系。**
>
> 物流数据来自第三方公开查询页，可能存在延迟、缺失或错误，查询结果**仅供参考**，不构成任何承诺或保证。请勿将本应用用于商业用途或任何违法用途；因使用本应用产生的任何后果由使用者自行承担。

完整免责声明见 [DISCLAIMER.md](DISCLAIMER.md)。

App 内「关于轻递 → 完整免责声明」会通过系统浏览器打开 GitHub 上的说明。

## 支持开发

轻递完全免费，所有功能无需捐赠即可正常使用。赞赏完全自愿，不会解锁功能，也不影响查询和通知。

<p align="center">
  <img src="docs/donate.png" width="280" alt="微信赞赏码" />
</p>

保存二维码后打开微信「扫一扫」→ 相册选择图片即可。

## 构建

本仓库使用原生 Android 视图（Java），不依赖 Gradle 第三方库。项目在 ARM64 Ubuntu 手机上使用系统 `aapt2` + API 29 平台 + Java 版 `d8` 构建。

```bash
cd qingdi-express
./build.sh
```

输出：`qingdi-express.apk`

依赖：

- JDK 21（其他 JDK 8+ 也可尝试）
- Android SDK build-tools（`aapt2`、`d8.jar`、`zipalign`、`apksigner`）
- Android platform `android-29`（或更新的、兼容当前 aapt2 的平台）

也可以使用 Android Studio / Gradle 重新搭建工程；源码不依赖任何第三方库。

## 项目结构

```text
src/com/qingdi/express/
  MainActivity.java      界面、深色/浅色主题、详情、赞赏页
  AppConfig.java         作者、GitHub、免责声明、赞赏文案（集中维护）
  Store.java             本机订阅存储
  TrackApi.java          快递识别 + 查询 + 解析
  CheckJobService.java   后台定时检查和变化判断
  BootReceiver.java      开机恢复任务
  Notify.java            通知渠道和通知
  Ui.java                两套 Material 3 配色与 UI 工具
res/
  drawable-nodpi/donate_code.png   微信赞赏码
  drawable/                        图标
  values/                          主题与颜色
docs/                    仓库配图、赞赏码
keystore/qingdi.jks      签名证书（仅本地维护）
build.sh                 一键构建脚本
```

## 维护指南

- **改作者 / GitHub 地址 / 免责声明链接**：编辑 `src/com/qingdi/express/AppConfig.java`
- **换赞赏码**：替换 `res/drawable-nodpi/donate_code.png`，同时更新 `docs/donate.png`
- **改完整免责声明**：编辑 `DISCLAIMER.md`
- **改 About / 赞赏文案**：编辑 `MainActivity.java` 里的 `showAbout()` / `showDonate()`
- **改主题色**：编辑 `Ui.java` 的 `setDark()` 两套配色

## 致谢

界面视觉方向参考了 [CYQawa/YunX](https://github.com/CYQawa/YunX) 的深色 Material 3 风格，未复制其代码。

物流查询数据来自快递100公开查询页。

## 许可

[MIT License](LICENSE) © 2026 lilaixuan

## 免责声明（完整版）

见 [DISCLAIMER.md](DISCLAIMER.md)。使用本项目即表示你已阅读并同意其中的条款。
