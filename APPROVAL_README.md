# 审批规则表设计文档

## 📁 文件说明

本目录包含审批流程动态审批人配置的完整数据库设计方案：

### 1. `approval_rule_design.md` 
**设计文档** - 详细的需求分析、方案对比、使用建议

### 2. `approval_rules_table.sql`
**单表方案（推荐）** - 简单直接的单表设计，适合大多数场景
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

## 🚀 快速开始

### 方案选择

**推荐使用单表方案** `approval_rules_table.sql`，除非你需要：
- 复杂的多条件组合（3个以上条件）
- 5级以上的审批流程
- 频繁的规则变更和扩展

### 安装步骤

1. **执行建表SQL**
```bash
# 单表方案
mysql -u root -p your_database < approval_rules_table.sql

# 或主从表方案
mysql -u root -p your_database < approval_rules_master_detail.sql
```

2. **查看示例数据**
```sql
-- 查看所有规则
SELECT * FROM approval_rules;

-- 测试查询
SELECT * FROM approval_rules
WHERE approval_type = '请假' 
  AND amount_min < 5 
  AND amount_max >= 5
  AND is_active = 1
ORDER BY priority DESC
LIMIT 1;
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

### 场景1：查询请假5天的审批人
```sql
-- 单表方案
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

### 场景2：查询技术部3000元报销的审批人
```sql
SELECT * FROM approval_rules
WHERE approval_type = '报销'
  AND is_active = 1
  AND (rule_type = 'DEPARTMENT' OR rule_type = 'MIXED')
  AND department_id = 1001
  AND (amount_min IS NULL OR amount_min <= 3000)
  AND (amount_max IS NULL OR amount_max >= 3000)
ORDER BY priority DESC
LIMIT 1;
```

### 场景3：添加新规则
```sql
INSERT INTO approval_rules (
    rule_name, approval_type, rule_type,
    amount_min, amount_max,
    approver_type, level_count,
    priority, remark
) VALUES (
    '加班审批', '加班', 'AMOUNT',
    0, 10,  -- 加班10小时以内
    'LEVEL_UP', 1,  -- 直接上级
    10, '加班10小时以内由直接上级审批'
);
```

## 🔍 常见问题

### Q1: 如何处理多条规则匹配的情况？
A: 使用 `priority` 字段，查询时 `ORDER BY priority DESC` 取优先级最高的规则。

### Q2: 金额范围的边界如何处理？
A: 建议使用左闭右开区间，或者在条件中明确 `amount_min <= value AND amount_max >= value`。

### Q3: 如何支持多级审批？
A: 单表方案适合简单多级（通过level_count实现）；复杂多级建议使用主从表方案。

### Q4: 如何实现"或"逻辑？
A: 插入多条规则，每条规则代表一个可能的审批路径，通过priority控制优先级。

### Q5: 规则变更后历史审批单如何处理？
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
