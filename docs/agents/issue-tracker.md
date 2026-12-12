# 问题追踪器：本地 Markdown

本仓库的 issue 作为 markdown 文件住在 `.scratch/` 里。

## 产品级规格与实现 issue 的分工

- **产品级规格**（PRD、里程碑、验收标准）放 `docs/prd/`，是长期文档、唯一源。当前主线：`docs/prd/um-android.md`。
- **`.scratch/`** 只放由 PRD 派生出来的**实现 issue**；不要在这里写产品级长文。
- 派 issue 时从 PRD 的里程碑拆，一个工单一个可验收的切片。

以下 `.scratch/` 惯例只约束实现 issue。

## 惯例

- 每个功能一个目录：`.scratch/<feature-slug>/`
- 产品级规格**不在** `.scratch/` 里，见上文分工；`.scratch/<feature-slug>/spec.md` 仅用于临时的功能内规格草稿
- 实现 issue 是 `.scratch/<feature-slug>/issues/<NN>-<slug>.md` 下每个工单一个文件，从 `01` 编号，绝不是一个合并的工单文件
- 分类流转状态记录为每个 issue 文件顶部附近的一行 `Status:`（角色字符串见 `triage-labels.md`）
- 评论和对话历史追加到文件底部一个 `## Comments` 标题下

## 当技能说"发布到问题追踪器"

在 `.scratch/<feature-slug>/` 下创建一个新文件（需要时创建目录）。

## 当技能说"取回相关工单"

读被引用路径处的文件。用户通常会直接传路径或 issue 编号。

## Wayfinding 操作

由 `/wayfinder` 使用。**地图**是一个文件，每个工单一个**子**文件。

- **地图**：`.scratch/<effort>/map.md`（Notes / Decisions-so-far / Fog 正文）。
- **子工单**：`.scratch/<effort>/issues/NN-<slug>.md`，从 `01` 编号，正文里放问题。一行 `Type:` 记录工单类型（`research`/`prototype`/`grilling`/`task`）；一行 `Status:` 记录 `claimed`/`resolved`。
- **阻塞**：顶部附近一行 `Blocked by: NN, NN`。当它列出的每个文件都是 `resolved` 时，工单解除阻塞。
- **前沿**：扫描 `.scratch/<effort>/issues/`，找未关闭、未阻塞、未被领取的文件；按编号第一个获胜。
- **领取**：在任何工作之前设 `Status: claimed` 并保存。
- **解决**：把答案追加到一个 `## Answer` 标题下，设 `Status: resolved`，然后给 `map.md` 里地图的 Decisions-so-far 追加一个上下文指针（gist + 链接）。
