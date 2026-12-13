# 博客园 · 第三方 Android 原生客户端

使用 Kotlin、Jetpack Compose 和 Material 3 构建，支持 Android 12 及以上。本项目不是博客园官方客户端。

[下载 APK 与查看发行说明](https://github.com/kotuyako/cnblogs/releases/latest)

## 功能

- 首页分类、作者文章、新闻、闪存和博问。
- 原生阅读、目录跳转、代码高亮、表格、收藏与阅读统计。
- 浮动玻璃导航、动态取色、深色和纯黑模式。

## 账号与隐私

账号通过博客园官方登录页验证。闪存、我的问题、部分新闻与评论需要有效站点会话。站点登录不等于 Open API 授权。收藏与阅读统计保存在本机。请勿提交密码、Cookie 或令牌。

## 构建

使用 Android Studio 打开项目，配置 Android SDK 后执行 `gradlew.bat :app:testDebugUnitTest :app:assembleDebug`。

Glasmio 相关许可见[第三方声明](https://github.com/NEORUAA/Glasmio/blob/v0.1.6/THIRD_PARTY_NOTICES.md)。
