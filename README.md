# MyLife · 私人年鉴

MyLife 把生活日记、学习记录和重要事件串成一条可以缩放的时间线，既能回顾一年，也能翻到某一天。

提供**经典版**（界面中标为「简洁」）和**书页版**两种模式，均适配 **PC 端和移动端**。经典版适合快速查阅，书页版可以逐页翻读。年鉴、记录库和搜索可以分别选择模式，也可以在设置中统一切换。

首次打开时默认使用「花下石阶」风景、「亚麻」纸张与「素净」页边光影，年鉴、记录库和搜索均使用书页模式。记录库的书页从早到晚排列，简洁版从最近的记录往前看。可在「装帧与设置 → 装帧与阅读 → 阅读」中单独关闭翻页动画，保留年鉴开合动画。

前端使用 Vue 3 和 TypeScript，后端使用 Java 21 和 Spring Boot 3。Flyway 管理 MySQL 数据库变更，GitHub Actions 自动构建前后端并运行测试。

## Windows 一键启动

拉取源码或完整解压后，双击根目录的 **[启动MyLife.bat](启动MyLife.bat)**。首次启动需要联网，准备好后会自动打开浏览器。两种方式都无需手动配置数据库或导入 SQL。

- **已安装 Docker Desktop**　默认用当前源码构建并运行。请使用 Linux 容器模式。
- **没有 Docker**　按 `1` 安装 Docker Desktop 并启动，或按 `2` 下载 Windows x64 免安装版。免安装版运行已发布的版本，包含 Java 和 MySQL，不包含本地源码改动。

只想体验，可以直接[下载 Windows x64 免安装包](https://github.com/mengw-dev/MyLife/releases/latest/download/MyLife-Windows-x64.zip)，完整解压后双击启动。[发布页](https://github.com/mengw-dev/MyLife/releases)提供版本说明和 SHA-256 校验文件。

用完双击 **[停止MyLife.bat](停止MyLife.bat)**。源码目录会记住上次成功的选择，双击 **[选择启动方式.bat](选择启动方式.bat)** 可切换。两种方式的数据分开保存。

**快速体验** · 在登录页展开「先翻翻示例年鉴」，点击「开始体验」。

示例年鉴采用**写时复制（Copy-on-Write）**。访客共享同一份模板，首次修改某条记录时才创建该记录的私人副本，改动只对本次体验可见。

[拉取项目后的使用指南：本地启动、账号与常见问题](docs/getting-started.md)

## PC 端预览

从时间线选中一天，翻开当天的日记和照片。

![书页版时间线，选中 2025 年 8 月 21 日](docs/screenshots/timeline.png)

![书页版正文，左页是当天的日记，右页是配图](docs/screenshots/diary.png)

在年鉴索引中按日期和类型查找记录，也可以在经典版记录库中边选边读。

![书页版搜索，按月排列的年鉴索引](docs/screenshots/search.png)

![经典版记录库，左侧选择记录，右侧阅读图文](docs/screenshots/library.png)

在「装帧与设置」中选择长卷风景，调整动态背景和雨雪强度。

![长卷风景设置，展示花下石阶、湖畔和星野等场景](docs/screenshots/settings.png)

## 移动端预览

| 时间线 | 当日日记 | 年鉴索引 |
| :---: | :---: | :---: |
| ![手机端时间线](docs/screenshots/mobile-timeline.png) | ![手机端图文日记](docs/screenshots/mobile-diary.png) | ![手机端年鉴索引](docs/screenshots/mobile-search.png) |

[项目 MIT 许可证](LICENSE) · [前端字体许可](frontend/public/noto-sans-sc-LICENSE.txt)
