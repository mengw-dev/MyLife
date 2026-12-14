# MyLife · 私人年鉴

MyLife 把生活日记、学习记录和重要事件串成一条可以缩放的时间线，既能回顾一年，也能翻到某一天。

前端使用 Vue 3 和 TypeScript，后端使用 Java 21 和 Spring Boot 3。Flyway 管理 MySQL 数据库变更，GitHub Actions 自动构建前后端并运行测试。

**快速体验** · 在登录页展开「体验示例年鉴」，选定一个模板或让系统随机选择，再点击「开始体验」。

示例年鉴采用**写时复制（Copy-on-Write）**。访客共享同一份模板，首次修改某条记录时才创建该记录的私人副本，改动只对本次体验可见。

[拉取项目后的使用指南：本地启动、账号与常见问题](docs/getting-started.md)

![MyLife 登录页与体验示例年鉴入口](docs/screenshots/login.png)

![按月份回顾这一年的时间线](docs/screenshots/timeline.png)

![记录库目录与日记阅读页](docs/screenshots/library.png)

![日记编辑与年鉴天气预览](docs/screenshots/diary.png)

[项目 MIT 许可证](LICENSE) · [阅读版第三方字体与 OFL 许可](docs/mylife-docs/_shared/fonts/README.md)
