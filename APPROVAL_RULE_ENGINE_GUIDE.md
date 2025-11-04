# 通用审批规则引擎使用指南

## 🎯 核心特性

### ✨ 完全配置驱动
- ✅ **零硬编码**：所有条件判断都通过数据库配置，不需要在代码中编写if-else
- ✅ **多规则匹配**：一次请求可以同时匹配多条规则，返回多个审批人
- ✅ **通用操作符**：支持 =、>、>=、<、<=、BETWEEN、IN、LIKE 等所有常见操作符
- ✅ **复杂条件组合**：支持 AND、OR 和条件组，可以实现 (A AND B) OR (C AND D) 这样的复杂逻辑

## 📋 快速开始

### 1. 创建表结构

```bash
# 执行SQL创建表
mysql -u root -p your_database < approval_rules_v2_enhanced.sql
```

### 2. 配置规则示例

#### 场景：采购审批 - 多规则同时生效

**需求**：
- 所有采购都需要**直接上级**审批
- 采购金额 ≥ 5000元还需要**财务**审批
- 采购金额 ≥ 50000元还需要**总经理**审批

**配置方式**：

```sql
-- 规则1：所有采购需要直接上级
INSERT INTO approval_rule_master 
(rule_code, rule_name, approval_type, rule_group, match_mode, priority) 
VALUES ('PURCHASE_DEPT', '采购-部门主管', '采购', 'PURCHASE_MULTI', 'GROUP', 10);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value, value_type)
VALUES (@rule_id, 1, 'approval_type', '=', '采购', 'STRING');

INSERT INTO approval_rule_approvers 
(rule_id, sequence, approver_type, level_count)
VALUES (@rule_id, 1, 'LEVEL_UP', 1);


-- 规则2：≥5000元需要财务
INSERT INTO approval_rule_master 
(rule_code, rule_name, approval_type, rule_group, match_mode, priority) 
VALUES ('PURCHASE_FINANCE', '采购-财务', '采购', 'PURCHASE_MULTI', 'GROUP', 20);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value_min, value_type)
VALUES (@rule_id, 1, 'amount', '>=', '5000', 'NUMBER');

INSERT INTO approval_rule_approvers 
(rule_id, sequence, approver_type, role_id)
VALUES (@rule_id, 1, 'ROLE', 1001);


-- 规则3：≥50000元需要总经理
INSERT INTO approval_rule_master 
(rule_code, rule_name, approval_type, rule_group, match_mode, priority) 
VALUES ('PURCHASE_GM', '采购-总经理', '采购', 'PURCHASE_MULTI', 'GROUP', 30);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value_min, value_type)
VALUES (@rule_id, 1, 'amount', '>=', '50000', 'NUMBER');

INSERT INTO approval_rule_approvers 
(rule_id, sequence, approver_type, approver_ids)
VALUES (@rule_id, 1, 'SPECIFIC', '9999');
```

**匹配结果**：

| 采购金额 | 匹配的规则 | 审批人 |
|---------|-----------|--------|
| 3000元 | 规则1 | 直接上级 |
| 6000元 | 规则1 + 规则2 | 直接上级 + 财务 |
| 60000元 | 规则1 + 规则2 + 规则3 | 直接上级 + 财务 + 总经理 |

### 3. 代码调用

#### Java版本

```java
@Autowired
private ApprovalRuleEngine ruleEngine;

public void submitPurchaseApproval() {
    // 构建审批上下文
    Map<String, Object> context = new HashMap<>();
    context.put("approval_type", "采购");
    context.put("amount", 6000);
    context.put("user_id", 1001L);
    context.put("department_id", 1001L);
    
    // 获取所有审批人
    List<String> approvers = ruleEngine.getApprovers("采购", context);
    
    System.out.println("需要审批人: " + approvers);
    // 输出：[1001(直接上级), 2001, 2002(财务人员)]
}
```

#### Python版本

```python
from approval_rule_engine import ApprovalRuleEngine
import pymysql

# 创建数据库连接
db = pymysql.connect(host='localhost', user='root', password='xxx', database='approval_db')

# 创建规则引擎
engine = ApprovalRuleEngine(db)

# 构建审批上下文
context = {
    'approval_type': '采购',
    'amount': 6000,
    'user_id': 1001,
    'department_id': 1001
}

# 获取审批人
approvers = engine.get_approvers('采购', context)
print(f"需要审批人: {approvers}")
```

## 🔧 支持的操作符

### 基础比较操作符

| 操作符 | 说明 | 示例配置 |
|--------|------|---------|
| `=` 或 `==` | 等于 | `field_name='status'`, `operator='='`, `field_value='active'` |
| `!=` 或 `<>` | 不等于 | `field_name='status'`, `operator='!='`, `field_value='deleted'` |
| `>` | 大于 | `field_name='amount'`, `operator='>'`, `field_value='1000'` |
| `>=` | 大于等于 | `field_name='amount'`, `operator='>='`, `field_value='1000'` |
| `<` | 小于 | `field_name='amount'`, `operator='<'`, `field_value='10000'` |
| `<=` | 小于等于 | `field_name='amount'`, `operator='<='`, `field_value='10000'` |

### 区间和集合操作符

| 操作符 | 说明 | 示例配置 |
|--------|------|---------|
| `BETWEEN` | 区间 | `operator='BETWEEN'`, `field_value_min='3'`, `field_value_max='7'` |
| `IN` | 在集合中 | `operator='IN'`, `field_value='[1001,1002,1003]'` (JSON数组) |
| `NOT_IN` | 不在集合中 | `operator='NOT_IN'`, `field_value='[9001,9002]'` |
| `LIKE` | 模糊匹配 | `operator='LIKE'`, `field_value='技术%'` (%表示任意字符) |

### 空值判断操作符

| 操作符 | 说明 | 示例配置 |
|--------|------|---------|
| `IS_NULL` | 为空 | `operator='IS_NULL'` |
| `IS_NOT_NULL` | 不为空 | `operator='IS_NOT_NULL'` |

## 📊 配置示例

### 示例1：单条件配置

```sql
-- 报销金额 >= 5000
INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value_min, value_type)
VALUES (1, 1, 'amount', '>=', '5000', 'NUMBER');
```

### 示例2：AND条件组合

```sql
-- 技术部 AND 金额>=3000
INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value, value_type, logic_operator, condition_group)
VALUES 
(1, 1, 'department_id', '=', '1001', 'NUMBER', 'AND', 1),
(1, 2, 'amount', '>=', '3000', 'NUMBER', 'AND', 1);
```

### 示例3：OR条件组合

```sql
-- 金额>=10000 OR 包含特殊条款
INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value, value_type, logic_operator, condition_group)
VALUES 
(1, 1, 'amount', '>=', '10000', 'NUMBER', 'OR', 1),
(1, 2, 'has_special_clause', '=', 'true', 'BOOLEAN', 'AND', 1);
```

### 示例4：复杂条件组合

```sql
-- (技术部 AND 金额>=5000) OR (产品部 AND 金额>=3000)
INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value, value_type, logic_operator, condition_group)
VALUES 
-- 条件组1：技术部 AND 金额>=5000
(1, 1, 'department_id', '=', '1001', 'NUMBER', 'AND', 1),
(1, 2, 'amount', '>=', '5000', 'NUMBER', 'OR', 1),  -- OR连接到下一组
-- 条件组2：产品部 AND 金额>=3000
(1, 3, 'department_id', '=', '1002', 'NUMBER', 'AND', 2),
(1, 4, 'amount', '>=', '3000', 'NUMBER', 'AND', 2);
```

### 示例5：BETWEEN和IN操作符

```sql
-- 请假3-7天
INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value_min, field_value_max, value_type)
VALUES (1, 1, 'days', 'BETWEEN', '3', '7', 'NUMBER');

-- 特定部门（技术部、产品部、设计部）
INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value, value_type)
VALUES (1, 1, 'department_id', 'IN', '[1001,1002,1003]', 'JSON');
```

## 🎮 匹配模式说明

### match_mode字段

| 值 | 说明 | 使用场景 |
|----|------|---------|
| `FIRST` | 只返回第一条匹配的规则 | 互斥规则，如请假1-3天、4-7天、8-15天 |
| `ALL` | 返回所有匹配的规则 | 所有符合条件的规则都生效 |
| `GROUP` | 按rule_group分组返回 | 同组规则可以同时生效（推荐） |

### 使用建议

**场景1：互斥规则（FIRST模式）**
```sql
-- 请假天数分级：1-3天/4-7天/8-15天（只匹配一条）
INSERT INTO approval_rule_master (..., match_mode) VALUES (..., 'FIRST');
```

**场景2：累加规则（GROUP模式）** ⭐ 推荐
```sql
-- 采购审批：所有采购需要上级 + 超过5000需要财务 + 超过50000需要总经理
INSERT INTO approval_rule_master (..., rule_group, match_mode) 
VALUES (..., 'PURCHASE_MULTI', 'GROUP');
```

## 💡 实战案例

### 案例1：复杂报销审批规则

**需求**：
1. 所有报销都需要直接上级审批
2. 技术部超过3000元需要技术总监
3. 任何部门超过10000元需要财务总监
4. 超过50000元需要总经理

**配置**：创建4条规则，都设置 `rule_group='REIMB_MULTI'` 和 `match_mode='GROUP'`

**测试**：
```sql
-- 技术部5000元报销，上下文：
-- {department_id: 1001, amount: 5000}

-- 匹配结果：规则1(直接上级) + 规则2(技术总监)
-- 审批人：直接上级 + 技术总监
```

### 案例2：合同审批 - 复杂条件组合

**需求**：满足以下任一条件需要法务审批
- (金额 > 10万 AND 合同期 > 1年)
- 或包含特殊条款

**配置**：
```sql
INSERT INTO approval_rule_master 
(rule_code, rule_name, approval_type, match_mode, priority) 
VALUES ('CONTRACT_LEGAL', '合同-法务', '合同', 'GROUP', 10);

SET @rule_id = LAST_INSERT_ID();

-- 条件组1：金额 > 10万 AND 合同期 > 1年
INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value_min, value_type, logic_operator, condition_group)
VALUES 
(@rule_id, 1, 'amount', '>', '100000', 'NUMBER', 'AND', 1),
(@rule_id, 2, 'contract_period', '>', '12', 'NUMBER', 'OR', 1);  -- OR连接下一组

-- 条件组2：包含特殊条款
INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value, value_type, logic_operator, condition_group)
VALUES (@rule_id, 3, 'has_special_clause', '=', 'true', 'BOOLEAN', 'AND', 2);
```

### 案例3：动态部门审批

**需求**：不同部门的报销由不同的人审批

**配置**：
```sql
-- 技术部报销 → 技术总监
INSERT INTO approval_rule_master 
(rule_code, rule_name, approval_type, rule_group, match_mode, priority) 
VALUES ('REIMB_TECH', '技术部报销', '报销', 'REIMB_DEPT', 'GROUP', 10);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value, value_type)
VALUES (@rule_id, 1, 'department_id', '=', '1001', 'NUMBER');

INSERT INTO approval_rule_approvers 
(rule_id, sequence, approver_type, role_id)
VALUES (@rule_id, 1, 'ROLE', 2001);  -- 技术总监角色


-- 产品部报销 → 产品总监
INSERT INTO approval_rule_master 
(rule_code, rule_name, approval_type, rule_group, match_mode, priority) 
VALUES ('REIMB_PRODUCT', '产品部报销', '报销', 'REIMB_DEPT', 'GROUP', 10);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions 
(rule_id, condition_seq, field_name, operator, field_value, value_type)
VALUES (@rule_id, 1, 'department_id', '=', '1002', 'NUMBER');

INSERT INTO approval_rule_approvers 
(rule_id, sequence, approver_type, role_id)
VALUES (@rule_id, 1, 'ROLE', 2002);  -- 产品总监角色
```

## 🔍 调试技巧

### 1. 查看某个审批会匹配哪些规则

```sql
-- 查看采购6000元会匹配的规则
SELECT 
    m.rule_code,
    m.rule_name,
    m.priority,
    c.field_name,
    c.operator,
    COALESCE(c.field_value, CONCAT(c.field_value_min, ' ~ ', c.field_value_max)) AS value,
    a.approver_type
FROM approval_rule_master m
LEFT JOIN approval_rule_conditions c ON m.id = c.rule_id
LEFT JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '采购'
  AND m.is_active = 1;
```

### 2. 测试规则匹配（SQL模拟）

```sql
-- 测试：采购6000元应该匹配哪些规则
SELECT 
    m.rule_name,
    m.priority,
    CASE 
        WHEN c.operator = '=' THEN c.field_value = '采购'
        WHEN c.operator = '>=' THEN 6000 >= CAST(c.field_value_min AS DECIMAL)
        ELSE TRUE
    END AS matched
FROM approval_rule_master m
INNER JOIN approval_rule_conditions c ON m.id = c.rule_id
WHERE m.approval_type = '采购'
  AND m.is_active = 1;
```

### 3. 添加日志

在代码中添加调试日志：

```java
// Java版本
System.out.println("条件评估: " + fieldName + " " + operator + " " + fieldValue + " = " + result);
```

```python
# Python版本
print(f"条件评估: {field_name} {operator} {field_value} = {result}")
```

## ⚠️ 注意事项

### 1. 优先级设置
- 同一`rule_group`内的规则，优先级不影响结果（都会返回）
- 不同`rule_group`或`match_mode='FIRST'`时，优先级决定返回顺序

### 2. 条件组使用
- 同组内条件用`logic_operator`连接（AND/OR）
- 不同组之间默认用OR连接
- `condition_group`字段用于实现 `(A AND B) OR (C AND D)` 这样的逻辑

### 3. 数据类型
- `value_type`必须正确设置（NUMBER/STRING/DATE/BOOLEAN/JSON）
- NUMBER类型会自动处理整数和小数
- DATE格式必须是 `YYYY-MM-DD`

### 4. 性能优化
- 为常用字段添加索引：`field_name`、`approval_type`、`rule_group`
- 规则数量建议控制在100条以内
- 考虑使用缓存（Redis）存储规则配置

## 📚 扩展建议

### 1. 添加规则版本控制
```sql
ALTER TABLE approval_rule_master ADD COLUMN version INT DEFAULT 1;
ALTER TABLE approval_rule_master ADD COLUMN effective_date DATE;
```

### 2. 添加审批人权重
```sql
ALTER TABLE approval_rule_approvers ADD COLUMN weight INT DEFAULT 1;
-- 用于实现"3人中任意2人通过"这样的逻辑
```

### 3. 添加规则测试功能
创建一个测试接口，输入条件，输出会匹配的规则和审批人，用于验证配置正确性。

## 🎉 总结

通过这个通用规则引擎，你可以：

✅ **完全通过配置管理审批流程**，无需修改代码
✅ **支持多规则同时匹配**，自动返回所有符合条件的审批人
✅ **支持任意复杂的条件组合**，满足各种业务场景
✅ **易于维护和扩展**，新增规则只需插入数据库记录

如有问题，请参考 `ApprovalRuleEngine.java` 和 `approval_rule_engine.py` 的实现代码。
