# AI 净化规则生成与离线评测说明

本文档说明 Reading NG 当前章节/段落 AI 净化的协议设计，以及 `scripts/` 下配套的离线规则评测与规则挖掘脚本。

## 1. 当前 App 净化协议

旧版直接改写整段正文的 `CHAPTER_OPTIMIZE`（`[{"id":75,"output":"..."}]`）协议已废弃。当前 App 统一采用 **规则候选生成协议**：

- **内置提示词与技能**：
  - 章节净化：`AiPromptStore.Prompt.CHAPTER_PURIFY`，默认加载 `app/src/main/assets/skills/chapter_purify.md`。
  - 段落净化：`AiPromptStore.Prompt.PARAGRAPH_PURIFY`，默认加载 `app/src/main/assets/skills/paragraph_purify.md`。
- **调用实现**：`app/src/main/java/io/legado/app/help/ai/AiPurifyHelper.kt`（`generateRuleCandidates`）。
- **输出结构**：模型返回可复用的净化规则候选 JSON（如 `{"rules":[{"id", "type", "old", "new"}]}`），在 App 内经规则校验、预览确认后再写入书籍/全局替换规则，避免直接改写正文导致的语义漂移与不可回滚问题。

## 2. 规则评测脚本（`scripts/ai_purify_rule_eval.py`）

用于直接复用源码中的 `AiPurifyHelper.kt` 与 `AiPromptStore.kt` 提示词，对指定 TXT 小说样本运行实时模型评测，检查必删广告/乱码是否遗漏、受保护正文是否被误删或误改。

### 运行方式

脚本会自动加载仓库根目录 `.env` 中的 `AI_API_KEY`（或 `DEEPSEEK_API_KEY`）、`AI_BASE_URL`、`AI_MODEL`、`AI_THINKING` 等环境变量，命令行参数优先级更高：

```powershell
python .\scripts\ai_purify_rule_eval.py `
  --book "data\你的测试小说.txt" `
  --case all `
  --model deepseek-v4-flash `
  --thinking disabled `
  --save-raw .\build\ai-purify-rule-eval.json
```

常用参数：
- `--book`：本地 TXT 样例路径（相对仓库根目录）。
- `--case`：`front` / `materials` / `ps` / `all`（默认 `all`）。
- `--thinking`：`disabled`（默认，匹配 App 兼容默认值）/ `enabled` / `omit`。
- `--save-raw`：保存模型原始响应与解析报告 JSON，用于复盘和规则挖掘。

退出码：当存在 `missing_required_deletes`、`forbidden_deletes` 或 `forbidden_replacements` 时返回 `1`，全部通过返回 `0`。

## 3. 规则挖掘与离线复评（`scripts/ai_purify_rule_mining_eval.py`）

从已有的评测原始输出 JSON 中取前 N 章作为样本，自动挖掘高置信度可复用字面/删除规则，并在全量样本上评估精确率与召回率：

```powershell
python .\scripts\ai_purify_rule_mining_eval.py `
  --raw .\build\ai-purify-rule-eval.json `
  --sample-chapters 10 `
  --min-evidence 2 `
  --max-rules 200 `
  --save-rules .\build\mined-purify-rules.json
```

> **提示**：仓库中保留的早期脚本 `scripts/ai_purify_live_eval.py` 与 `scripts/build_ai_purify_dataset.py` 对应旧版 `CHAPTER_OPTIMIZE` 实验流程，仅作历史参考；新的协议回归请使用 `ai_purify_rule_eval.py` 与 `ai_purify_rule_mining_eval.py`。
