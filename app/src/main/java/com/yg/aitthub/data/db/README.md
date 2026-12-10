# data/db —— 刻意留空

本项目不使用 Room，也没有任何数据库依赖。

配置量很小（几十条 API 配置 + 音色/参数），全部状态一次性序列化到
`filesDir/state.json`，由 `ConfigRepository` 统一读写；密钥单独放在
`EncryptedSharedPreferences`（见 `data/secure/SecretStore.kt`）。

选择 JSON 单文件的原因：

- 天然支持整包导出/导入，无需迁移框架；
- 本地 HTTP 服务与 UI 共享同一份内存状态，不必跨进程查库；
- 状态规模远达不到需要索引型数据库的程度。

因此不要在此目录新增 Room Entity/DAO，也不要为它引入依赖。
若未来状态规模真的增长到需要数据库，应先在 `docs/REFACTOR_PLAN.md`
中记录迁移方案，并同步处理 `state.json` 的兼容导出。
