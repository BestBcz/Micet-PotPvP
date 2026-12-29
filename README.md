# MicetPvP 构建依赖

## main · 1.8.8 R3

1. 更新 [main 分支](https://github.com/BestBcz/Micet-PotPvP/tree/main)，使用 JDK 17。
2. [下载依赖 ZIP](https://github.com/BestBcz/Micet-PotPvP/archive/refs/heads/lib.zip)，将解压后的整个 `lib` 文件夹复制到项目根目录，与 `pom.xml` 同级。已有 `lib` 时合并目录，保留 `repository` 的层级。
3. 在 IDEA 重新加载 Maven 项目，运行 `clean package`，或在项目根目录执行 `mvn clean package`。插件输出到 `target/MicetPvP-4.0.jar`。

```text
Micet-PotPvP/
├── pom.xml
└── lib/
    ├── LunarClient-API-4c84083.jar
    ├── worldedit-bukkit-6.1.jar
    └── repository/
        ├── gg/mineral/
        └── net/
```

Maven 自动从 `lib/repository` 解析 MicetSpigot 运行包和测试 API、PacketEvents、AquaCore、qLib、bot-identity-contract。首次构建时请关闭 Maven 离线模式，公共依赖和插件仍由 Maven 下载。无需运行安装脚本或手动复制到 `.m2`。

## backup/1.7

旧版依赖保留在 [legacy-1.7/lib](legacy-1.7/lib)。使用 [1.7 依赖 ZIP](https://github.com/BestBcz/Micet-PotPvP/archive/1fb6d93d840b0e675f90850a11b741292530f3cc.zip) 可以直接取得原有的 `lib` 目录。
