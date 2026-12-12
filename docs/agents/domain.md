# 领域文档

工程技能在探索代码库时应该如何消费本仓库的领域文档。

## 探索之前，先读这些

- 仓库根目录的 **`CONTEXT.md`**，或
- 仓库根目录的 **`CONTEXT-MAP.md`**（如果存在）：它指向每个 context 各自的 `CONTEXT.md`。读每个与话题相关的。
- **`docs/adr/`**：读触及你即将工作的区域的 ADR。在多 context 仓库里，也检查 `src/<context>/docs/adr/` 里的 context 级决策。

如果这些文件都不存在，**安静地继续**。不要标志它们的缺席；不要建议提前创建它们。`/domain-modeling` 技能（经 `/grill-with-docs` 和 `/improve-codebase-architecture` 到达）会在术语或决策真正被敲定时懒创建它们。

## 文件结构

单 context 仓库（大多数仓库）：

```
/
├── CONTEXT.md
├── docs/adr/
│   ├── 0001-event-sourced-orders.md
│   └── 0002-postgres-for-write-model.md
└── src/
```

多 context 仓库（根目录存在 `CONTEXT-MAP.md`）：

```
/
├── CONTEXT-MAP.md
├── docs/adr/                          ← 系统级决策
└── src/
    ├── ordering/
    │   ├── CONTEXT.md
    │   └── docs/adr/                  ← 该 context 专属的决策
    └── billing/
        ├── CONTEXT.md
        └── docs/adr/
```

## 使用词汇表的词汇

当你的输出命名一个领域概念（issue 标题、重构提案、假设、测试名）时，用 `CONTEXT.md` 里定义的术语。不要漂移到词汇表明确避免的同义词上。

如果你需要的概念还不在词汇表里，那是一个信号：要么你在发明项目不用的语言（重新考虑），要么存在真实的缺口（为 `/domain-modeling` 记下来）。

## 标志 ADR 冲突

如果你的输出与现有 ADR 矛盾，显式把它摆出来，而不是悄悄覆盖：

> _与 ADR-0007（事件溯源订单）矛盾，但值得重新讨论，因为……_
