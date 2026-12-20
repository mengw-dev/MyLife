# MyLife · 私人年鉴

MyLife 把生活日记、学习记录和重要事件串成一条可以缩放的时间线，既能回顾一年，也能翻到某一天。

提供**经典版**（界面中标为「简洁」）和**书页版**两种模式，均适配 **PC 端和移动端**。经典版适合快速查阅，书页版可以逐页翻读。年鉴、记录库和搜索可以分别选择模式，也可以在设置中统一切换。

前端使用 Vue 3 和 TypeScript，后端使用 Java 21 和 Spring Boot 3。Flyway 管理 MySQL 数据库变更，GitHub Actions 自动构建前后端并运行测试。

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
