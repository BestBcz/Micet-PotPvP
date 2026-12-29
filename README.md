# MicetPvP 构建依赖

## Maven 自动下载

Micet-PotPvP、qLib、AquaCore、Killeffect 和 MicetSiteBridge 使用 JDK 17。更新对应仓库的 `main` 后，直接运行 `mvn clean package`。首次构建需要联网，Maven 会自动从本分支的 `lib/repository` 下载缺少的项目依赖并缓存到本地仓库。

各项目的 POM 固定引用本分支的提交。更新依赖时保留旧版本，提交新版本的 JAR、POM 和对应的 `.sha1` 校验文件，再更新使用方的版本和仓库地址。MicetSiteBridge 使用的 MicetPvP 4.0 来自 [8a2160b](https://github.com/BestBcz/Micet-PotPvP/commit/8a2160b8e0360a48fd350affe7141c3a9ba2ef98) 的打包产物。

## 手动准备 Micet-PotPvP 1.8.8 R3

1. 如果构建机无法访问 GitHub Raw，可以在其他电脑下载 ZIP 后复制到构建机。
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

公共依赖和 Maven 插件仍需通过 Maven 下载。首次使用文件仓库时也请关闭 Maven 离线模式。

## backup/1.7

旧版依赖保留在 [legacy-1.7/lib](legacy-1.7/lib)。使用 [1.7 依赖 ZIP](https://github.com/BestBcz/Micet-PotPvP/archive/1fb6d93d840b0e675f90850a11b741292530f3cc.zip) 可以直接取得原有的 `lib` 目录。
