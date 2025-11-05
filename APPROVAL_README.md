# 审批规则表设计文档

## 📁 文件说明

本目录包含审批流程动态审批人配置的完整数据库设计方案：

### 1. `approval_rule_design.md` 
**设计文档** - 详细的需求分析、方案对比、使用建议

### 2. `approval_rules_table.sql`
**单表方案** - 简单直接的单表设计，适合简单场景
- ✅ 结构简单，易于维护
- ✅ 查询性能好
- ✅ 配置直观
- 包含完整的示例数据和查询SQL

### 3. `approval_rules_master_detail.sql`
**主从表方案** - 更灵活的分表设计，适合复杂场景
- ✅ 支持复杂多条件组合
- ✅ 支持多级审批流程
- ✅ 更好的扩展性
- 包含完整的示例数据和查询SQL

### 4. `approval_rules_v2_enhanced.sql` ⭐ **推荐**
**通用规则引擎方案** - 完全配置驱动的增强版设计
- ✅ **支持多规则匹配**：一次返回所有符合条件的审批人
- ✅ **零硬编码**：通用条件匹配引擎，支持所有操作符
- ✅ **复杂条件组合**：支持 (A AND B) OR (C AND D) 的逻辑
- 包含完整的示例数据和测试SQL

### 5. `ApprovalRuleEngine.java`
**Java规则引擎实现** - 通用条件匹配引擎
- 完全配置驱动，不需要硬编码
- 支持所有常见操作符（=、>、>=、<、<=、BETWEEN、IN、LIKE等）

### 6. `approval_rule_engine.py`
**Python规则引擎实现** - 与Java版本功能相同

### 7. `APPROVAL_RULE_ENGINE_GUIDE.md` 📖
**规则引擎使用指南** - 详细的配置说明和实战案例
- 快速开始教程
- 支持的操作符说明
- 配置示例和实战案例
- 调试技巧

### 8. `test_approval_rules.sql`
**测试SQL** - 验证规则匹配的正确性

### 9. `SOLUTION_COMPARISON.md` 📊
**方案对比文档** - 帮助你选择最适合的方案
- 三种方案详细对比
- 适用场景分析
- 迁移建议

---

## ⭐ 完善新增（生产级功能）

### 10. `ApprovalRuleMapper.xml`
**MyBatis Mapper配置** - 完整的数据访问层
- CRUD操作
- 分页查询
- 批量操作
- 统计查询

### 11. `ApprovalRuleService.java`
**规则管理Service** - 业务逻辑层
- 规则CRUD
- 规则测试功能
- 规则冲突检测
- 导入导出功能

### 12. `ApprovalRuleController.java`
**RESTful API控制器** - 15+个API接口
- 规则管理接口
- 规则测试接口
- 规则统计接口

### 13. `RuleTestRequest.java` & `RuleTestResult.java`
**规则测试VO** - 测试功能的数据对象

### 14. `ApprovalRuleConfig.vue`
**可视化配置界面** - Vue.js前端组件
- 规则列表管理
- 可视化规则编辑器
- 规则测试工具

### 15. `ENHANCEMENT_GUIDE.md` 📖
**完善功能指南** - 详细说明新增的所有功能
- API接口文档
- 前端界面说明
- 集成步骤
- 使用示例

## 🎯 支持的审批场景

### ✨ 按层级审批
- 根据审批类型返回N级主管
- 示例：请假1-3天 → 直接上级；4-7天 → 二级主管

### 🏢 按部门审批  
- 根据部门返回指定审批人
- 示例：财务部报销 → 财务总监审批

### 💰 按金额审批
- 根据金额范围返回不同审批人
- 示例：采购1万以内 → 直接上级；5万以上 → 财务总监+总经理

### 🔄 组合条件审批
- 支持多条件组合（部门+金额、类型+金额等）
- 示例：技术部1000-5000元报销 → 二级主管审批

### 🎯 **多规则匹配（新）** ⭐
- **一次请求同时匹配多条规则**，返回多个审批人
- 示例：采购6000元 → 同时匹配3条规则
  - 规则1：所有采购需要直接上级 ✓
  - 规则2：≥5000元需要财务 ✓
  - 规则3：≥50000元需要总经理 ✗
  - **结果**：直接上级 + 财务（2个审批人）

### 🤖 **自动条件匹配（新）** ⭐
- **完全配置驱动**，无需在代码中硬编码条件判断
- 支持12种操作符：=、!=、>、>=、<、<=、BETWEEN、IN、NOT_IN、LIKE、IS_NULL、IS_NOT_NULL
- 支持复杂逻辑：(A AND B) OR (C AND D)
- **配置一次，自动生效**

## 🚀 快速开始

### 方案选择

#### ⭐ **推荐：通用规则引擎方案** `approval_rules_v2_enhanced.sql`
**适用场景**：
- ✅ 需要一次匹配多条规则，返回多个审批人
- ✅ 不想在代码中硬编码条件判断逻辑
- ✅ 需要灵活的条件组合（支持所有操作符）
- ✅ 规则经常变化，希望通过配置管理

**优势**：
- 🎯 **零硬编码**：所有条件通过配置，代码无需修改
- 🚀 **多规则匹配**：自动返回所有符合条件的审批人
- 🔧 **易于维护**：新增/修改规则只需修改数据库配置

#### 基础方案
- **单表方案** `approval_rules_table.sql`：简单场景，快速上手
- **主从表方案** `approval_rules_master_detail.sql`：复杂多级审批流程

### 安装步骤

1. **执行建表SQL（推荐使用v2增强版）**
```bash
# 推荐：通用规则引擎方案
mysql -u root -p your_database < approval_rules_v2_enhanced.sql

# 或基础方案
mysql -u root -p your_database < approval_rules_table.sql
```

2. **查看示例数据并测试**
```sql
-- V2增强版：查看所有规则
SELECT * FROM approval_rule_master;

-- 测试多规则匹配：采购6000元会匹配哪些规则？
SELECT 
    m.rule_name,
    m.priority,
    a.approver_type
FROM approval_rule_master m
INNER JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '采购'
  AND m.is_active = 1
ORDER BY m.priority;
-- 结果：匹配2条规则（部门主管 + 财务）

-- 或执行测试SQL
source test_approval_rules.sql
```

## 📊 数据结构

### 单表方案核心字段

| 字段 | 类型 | 说明 |
|------|------|------|
| approval_type | VARCHAR(50) | 审批类型（请假、报销、采购等） |
| rule_type | VARCHAR(20) | 规则类型（LEVEL/DEPARTMENT/AMOUNT/MIXED） |
| department_id | BIGINT | 部门ID |
| amount_min/max | DECIMAL | 金额范围 |
| approver_type | VARCHAR(20) | 审批人类型（LEVEL_UP/SPECIFIC/ROLE） |
| level_count | INT | 层级数（几级主管） |
| approver_ids | VARCHAR(500) | 指定审批人ID列表 |
| priority | INT | 优先级（数字越大越高） |

### 主从表方案结构

- **approval_rule_master** - 规则主表
- **approval_rule_conditions** - 条件配置表
- **approval_rule_approvers** - 审批人配置表

## 💡 使用示例

### 场景1：多规则匹配 - 采购6000元 ⭐ 新功能

**需求**：采购6000元需要哪些人审批？

**使用规则引擎（推荐）**：
```java
// Java代码
Map<String, Object> context = new HashMap<>();
context.put("amount", 6000);
context.put("user_id", 1001);

List<String> approvers = ruleEngine.getApprovers("采购", context);
// 返回：["1001"(直接上级), "2001", "2002"(财务人员)]
```

```python
# Python代码
context = {'amount': 6000, 'user_id': 1001}
approvers = engine.get_approvers('采购', context)
# 返回：["1001", "2001", "2002"]
```

**匹配过程**：
- ✓ 规则1：所有采购需要直接上级 → 返回直接上级
- ✓ 规则2：金额≥5000需要财务 → 返回财务角色用户
- ✗ 规则3：金额≥50000需要总经理 → 不匹配

**结果**：自动返回2个规则的审批人（直接上级 + 财务）

---

### 场景2：零硬编码 - 自动条件匹配 ⭐ 新功能

**需求**：新增一个规则"采购≥100000需要董事会审批"

**传统方式**（需要改代码）：
```java
// ❌ 需要在代码中添加if-else
if (amount >= 100000) {
    approvers.add(getBoardMembers());
}
```

**规则引擎方式**（只需配置）：
```sql
-- ✅ 只需插入配置，代码无需修改
INSERT INTO approval_rule_master 
(rule_code, rule_name, approval_type, rule_group, match_mode, priority) 
VALUES ('PURCHASE_BOARD', '采购-董事会', '采购', 'PURCHASE_MULTI', 'GROUP', 40);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value_min, value_type)
VALUES (@rule_id, 1, 'amount', '>=', '100000', 'NUMBER');

INSERT INTO approval_rule_approvers 
(rule_id, sequence, approver_type, role_id)
VALUES (@rule_id, 1, 'ROLE', 5001);

-- 配置完成！代码自动生效，无需重启
```

---

### 场景3：复杂条件组合

**需求**：(技术部 AND 金额≥5000) OR (产品部 AND 金额≥3000) 需要部门总监

```sql
INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value, value_type, logic_operator, condition_group)
VALUES 
-- 组1：技术部 AND 金额≥5000
(1, 1, 'department_id', '=', '1001', 'NUMBER', 'AND', 1),
(1, 2, 'amount', '>=', '5000', 'NUMBER', 'OR', 1),
-- 组2：产品部 AND 金额≥3000
(1, 3, 'department_id', '=', '1002', 'NUMBER', 'AND', 2),
(1, 4, 'amount', '>=', '3000', 'NUMBER', 'AND', 2);

-- 引擎自动处理复杂逻辑，无需编写代码！
```

---

### 场景4：传统单表方案 - 查询请假5天的审批人
```sql
-- 单表方案（基础版）
SELECT * FROM approval_rules
WHERE approval_type = '请假'
  AND rule_type = 'AMOUNT'
  AND is_active = 1
  AND amount_min < 5
  AND amount_max >= 5
ORDER BY priority DESC
LIMIT 1;

-- 结果：返回 rule_type='LEVEL_UP', level_count=2
-- 说明：需要二级主管审批
```

## 🔍 常见问题

### Q1: 如何实现多规则匹配？⭐
A: **V2增强版**支持多规则匹配！设置 `match_mode='GROUP'` 和相同的 `rule_group`，引擎会自动返回所有匹配的规则。

**示例**：采购6000元
- 规则1：所有采购需要上级 ✓
- 规则2：≥5000元需要财务 ✓
- **结果**：自动返回2条规则的审批人

### Q2: 如何避免在代码中硬编码条件？⭐
A: 使用**通用规则引擎**（`ApprovalRuleEngine.java` 或 `approval_rule_engine.py`）
- 所有条件通过 `approval_rule_conditions` 表配置
- 支持12种操作符（=、>、>=、<、<=、BETWEEN、IN等）
- 新增规则只需插入数据库，代码无需修改

### Q3: 金额范围的边界如何处理？
A: 建议使用 `operator='BETWEEN'` 和 `field_value_min`、`field_value_max` 字段，或者使用 `>=` 和 `<` 组合。

### Q4: 如何支持多级审批？
A: 
- **简单多级**：使用 `level_count` 字段（如：1级上级、2级上级）
- **复杂多级**：使用 `sequence` 字段配置审批顺序（第1级、第2级、第3级）

### Q5: 如何实现复杂条件组合，如 (A AND B) OR (C AND D)？
A: 使用 `condition_group` 字段：
- 同组内条件用 `logic_operator` 连接（AND/OR）
- 不同组之间默认OR连接
- 详见 `APPROVAL_RULE_ENGINE_GUIDE.md`

### Q6: 传统方案如何处理多条规则匹配？
A: 使用 `priority` 字段，查询时 `ORDER BY priority DESC LIMIT 1` 取优先级最高的规则。

### Q7: 规则变更后历史审批单如何处理？
A: 建议在审批单表中保存当时的规则快照（rule_id + rule_snapshot），而不是实时查询。

## 📝 最佳实践

1. **优先级设计**：相同审批类型的规则，按条件从严格到宽松设置递减的优先级
2. **金额设置**：避免区间重叠或遗漏，建议连续设置
3. **缓存策略**：规则表数据量小且变化不频繁，建议全量缓存
4. **审计日志**：重要规则变更建议记录操作日志
5. **测试工具**：开发规则测试功能，输入条件验证返回的审批人是否正确

## 📚 扩展建议

如需要更高级功能，可考虑添加：

- **时间维度**：生效日期、失效日期
- **版本控制**：规则版本号、历史版本查询
- **审批策略**：会签、或签、顺序审批、并行审批
- **自动审批**：满足特定条件自动通过
- **委托代理**：审批人不在时的代理人配置
- **提醒机制**：超时提醒配置

## 📞 支持

如有问题或建议，请查看 `approval_rule_design.md` 获取更详细的设计说明。
