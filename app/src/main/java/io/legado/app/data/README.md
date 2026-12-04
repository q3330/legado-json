# 数据层（`io.legado.app.data`）

本包负责 Room 数据库定义、迁移、DAO、实体模型与 AI 工具大结果落盘存储：

- `AppDatabase.kt`：Room 数据库主入口（`room.generateKotlin = true`）
- `DatabaseMigrations.kt`：历次数据库 Schema 升级迁移脚本
- `AgentToolResultStore.kt`：AI 对话长工具输出持久化存储
- `dao/`：全部 Room DAO 接口（书架、书源、订阅、朗读、AI 会话、本地记忆、角色卡、浏览历史、BGM 等）
- `entities/`：数据库实体与规则模型（45+ 实体文件及 `rule/` 子包），涵盖：
  - 书籍、章节、书签、分组、搜索缓存、阅读记录、浏览历史
  - 书源、订阅源、订阅文章、订阅收藏、替换规则、目录规则、字典规则、HTTP/JS TTS
  - AI 服务商、聊天会话与消息、Agent 本地记忆、书籍角色卡、多角色配音配置与分镜
  - 背景音乐歌单与曲目等
