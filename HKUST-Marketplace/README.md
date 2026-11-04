# HKUST Marketplace — Group 46

Java 21 + JavaFX + Maven + SQLite 的完整校园二手市场课程项目。

**请先阅读 [项目说明_中文.md](项目说明_中文.md)**，其中包含安装、账号、三个角色的操作流程、数据库、LLM 配置、业务规则、测试和需求对应表。

## 快速启动

1. 在 IntelliJ IDEA 中打开本目录的 `pom.xml`，选择 JDK 21 或以上。
2. 等待 Maven 下载依赖。
3. Windows 双击 `start.cmd`，或者在项目目录运行：

```powershell
.\mvnw.cmd javafx:run
```

初始管理员：`admin@ust.hk` / `AdminDemo!2026`。

管理员登录后点击 **Load demo data**，可创建以下演示账号和三类商品：

| 角色 | 用户名 | 密码 |
|---|---|---|
| BUYER | alice | BuyerDemo!2026 |
| BUYER | bob | BuyerDemo!2026 |
| SELLER | charlie | SellerDemo!2026 |

数据库首次启动自动创建在 `data/marketplace.db`。LLM 为可配置功能；不填写密钥也能操作市场的其他功能。

```powershell
# 自动化业务测试和 JaCoCo
.\mvnw.cmd clean verify

# 包含 JavaFX 界面渲染检查，需要有桌面环境
.\mvnw.cmd '-Dmarketplace.uiTest=true' verify

# 正常借用规则：最短 2 小时；默认演示模式为最短 5 秒
.\mvnw.cmd '-Dmarketplace.testMode=false' javafx:run
```

主入口为 `com.hkust.marketplace.MarketplaceApp`。建议通过 Maven `javafx:run` 启动，以便自动配置 JavaFX 原生库。
