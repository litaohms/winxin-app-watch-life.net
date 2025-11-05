# 审批人动态确定表设计

## 一、需求分析

1. **按层级返回**：根据审批流程返回N级主管
2. **按部门返回**：根据审批类型+部门返回指定审批人
3. **按金额返回**：根据审批类型+金额范围返回指定审批人

## 二、表结构设计

### 方案一：单表灵活配置（推荐）

```sql
CREATE TABLE approval_rules (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_name VARCHAR(100) NOT NULL COMMENT '规则名称',
    approval_type VARCHAR(50) NOT NULL COMMENT '审批类型（如：请假、报销、采购等）',
    rule_type VARCHAR(20) NOT NULL COMMENT '规则类型：LEVEL(层级)、DEPARTMENT(部门)、AMOUNT(金额)',
    
    -- 条件字段
    department_id BIGINT COMMENT '部门ID（当rule_type=DEPARTMENT时使用）',
    amount_min DECIMAL(18,2) COMMENT '金额下限（当rule_type=AMOUNT时使用）',
    amount_max DECIMAL(18,2) COMMENT '金额上限（当rule_type=AMOUNT时使用）',
    
    -- 审批人确定方式
    approver_type VARCHAR(20) NOT NULL COMMENT '审批人类型：LEVEL_UP(上级)、SPECIFIC(指定人)、ROLE(角色)',
    level_count INT COMMENT '层级数量（当approver_type=LEVEL_UP时使用，如1表示直接上级，2表示二级上级）',
    approver_ids VARCHAR(500) COMMENT '审批人ID列表（当approver_type=SPECIFIC时使用，多个用逗号分隔）',
    approver_role_id BIGINT COMMENT '审批角色ID（当approver_type=ROLE时使用）',
    
    -- 优先级和状态
    priority INT DEFAULT 0 COMMENT '优先级（数字越大优先级越高，用于多条规则匹配时的选择）',
    is_active TINYINT DEFAULT 1 COMMENT '是否启用：1启用，0禁用',
    
    -- 审计字段
    created_by BIGINT COMMENT '创建人',
    created_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_by BIGINT COMMENT '更新人',
    updated_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    remark VARCHAR(500) COMMENT '备注说明',
    
    INDEX idx_approval_type (approval_type),
    INDEX idx_department (department_id),
    INDEX idx_active (is_active)
) COMMENT='审批规则配置表';
```

### 方案二：主从表设计（更规范）

**主表：审批规则主表**
```sql
CREATE TABLE approval_rule_master (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_code VARCHAR(50) UNIQUE NOT NULL COMMENT '规则编码',
    rule_name VARCHAR(100) NOT NULL COMMENT '规则名称',
    approval_type VARCHAR(50) NOT NULL COMMENT '审批类型',
    description VARCHAR(500) COMMENT '规则描述',
    is_active TINYINT DEFAULT 1 COMMENT '是否启用',
    priority INT DEFAULT 0 COMMENT '优先级',
    created_by BIGINT,
    created_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_by BIGINT,
    updated_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    
    INDEX idx_approval_type (approval_type),
    INDEX idx_active (is_active)
) COMMENT='审批规则主表';
```

**从表：审批规则条件表**
```sql
CREATE TABLE approval_rule_conditions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_id BIGINT NOT NULL COMMENT '规则ID，关联approval_rule_master.id',
    condition_type VARCHAR(20) NOT NULL COMMENT '条件类型：DEPARTMENT(部门)、AMOUNT(金额)、USER_LEVEL(用户级别)等',
    
    -- 条件值字段（根据condition_type使用不同字段）
    department_id BIGINT COMMENT '部门ID',
    amount_min DECIMAL(18,2) COMMENT '金额下限',
    amount_max DECIMAL(18,2) COMMENT '金额上限',
    condition_value VARCHAR(200) COMMENT '其他条件值（JSON格式存储复杂条件）',
    
    logic_operator VARCHAR(10) DEFAULT 'AND' COMMENT '逻辑运算符：AND、OR',
    
    FOREIGN KEY (rule_id) REFERENCES approval_rule_master(id),
    INDEX idx_rule_id (rule_id)
) COMMENT='审批规则条件表';
```

**从表：审批人配置表**
```sql
CREATE TABLE approval_rule_approvers (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_id BIGINT NOT NULL COMMENT '规则ID，关联approval_rule_master.id',
    sequence INT NOT NULL COMMENT '审批顺序（支持多级审批）',
    
    approver_type VARCHAR(20) NOT NULL COMMENT '审批人类型：LEVEL_UP(上级)、SPECIFIC(指定人)、ROLE(角色)、DEPARTMENT_HEAD(部门负责人)',
    level_count INT COMMENT '向上层级数',
    approver_ids VARCHAR(500) COMMENT '指定审批人ID列表',
    role_id BIGINT COMMENT '角色ID',
    
    is_required TINYINT DEFAULT 1 COMMENT '是否必须：1必须，0可选',
    
    FOREIGN KEY (rule_id) REFERENCES approval_rule_master(id),
    INDEX idx_rule_id (rule_id),
    INDEX idx_sequence (rule_id, sequence)
) COMMENT='审批人配置表';
```

## 三、配置示例数据

### 示例1：请假审批 - 3天以内直接上级审批
```sql
-- 方案一（单表）
INSERT INTO approval_rules (
    rule_name, approval_type, rule_type, 
    amount_min, amount_max, 
    approver_type, level_count, 
    priority, remark
) VALUES (
    '请假3天以内', '请假', 'AMOUNT',
    0, 3,
    'LEVEL_UP', 1,
    10, '3天以内请假由直接上级审批'
);

-- 方案二（主从表）
-- 主表
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, priority) 
VALUES ('LEAVE_3D', '请假3天以内', '请假', 10);

-- 条件表
INSERT INTO approval_rule_conditions (rule_id, condition_type, amount_min, amount_max)
VALUES (1, 'AMOUNT', 0, 3);

-- 审批人表
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count)
VALUES (1, 1, 'LEVEL_UP', 1);
```

### 示例2：请假审批 - 3-7天需要二级主管审批
```sql
-- 方案一
INSERT INTO approval_rules (
    rule_name, approval_type, rule_type, 
    amount_min, amount_max, 
    approver_type, level_count, 
    priority, remark
) VALUES (
    '请假3-7天', '请假', 'AMOUNT',
    3, 7,
    'LEVEL_UP', 2,
    20, '3-7天请假需二级主管审批'
);
```

### 示例3：财务部门报销审批 - 指定财务主管
```sql
-- 方案一
INSERT INTO approval_rules (
    rule_name, approval_type, rule_type, 
    department_id, 
    approver_type, approver_ids, 
    priority, remark
) VALUES (
    '财务部报销', '报销', 'DEPARTMENT',
    10001,
    'SPECIFIC', '1001,1002',
    15, '财务部报销由指定财务主管审批'
);

-- 方案二
-- 主表
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, priority) 
VALUES ('REIMB_FIN', '财务部报销', '报销', 15);

-- 条件表
INSERT INTO approval_rule_conditions (rule_id, condition_type, department_id)
VALUES (2, 'DEPARTMENT', 10001);

-- 审批人表
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, approver_ids)
VALUES (2, 1, 'SPECIFIC', '1001,1002');
```

### 示例4：采购审批 - 按金额分级审批
```sql
-- 1万以内：直接上级
INSERT INTO approval_rules (
    rule_name, approval_type, rule_type, 
    amount_min, amount_max, 
    approver_type, level_count, 
    priority
) VALUES (
    '采购1万以内', '采购', 'AMOUNT',
    0, 10000,
    'LEVEL_UP', 1,
    10
);

-- 1-5万：二级主管
INSERT INTO approval_rules (
    rule_name, approval_type, rule_type, 
    amount_min, amount_max, 
    approver_type, level_count, 
    priority
) VALUES (
    '采购1-5万', '采购', 'AMOUNT',
    10000, 50000,
    'LEVEL_UP', 2,
    20
);

-- 5万以上：财务总监+总经理
INSERT INTO approval_rules (
    rule_name, approval_type, rule_type, 
    amount_min, amount_max, 
    approver_type, approver_ids, 
    priority
) VALUES (
    '采购5万以上', '采购', 'AMOUNT',
    50000, 999999999,
    'SPECIFIC', '2001,2002',
    30
);
```

## 四、查询审批人的SQL示例

### 场景1：根据审批类型和金额查询审批规则
```sql
SELECT * FROM approval_rules
WHERE approval_type = '请假'
  AND rule_type = 'AMOUNT'
  AND is_active = 1
  AND amount_min <= 5  -- 请假5天
  AND (amount_max >= 5 OR amount_max IS NULL)
ORDER BY priority DESC
LIMIT 1;
```

### 场景2：根据审批类型和部门查询审批规则
```sql
SELECT * FROM approval_rules
WHERE approval_type = '报销'
  AND rule_type = 'DEPARTMENT'
  AND department_id = 10001
  AND is_active = 1
ORDER BY priority DESC
LIMIT 1;
```

### 场景3：使用主从表查询（方案二）
```sql
SELECT 
    m.rule_name,
    m.approval_type,
    a.sequence,
    a.approver_type,
    a.level_count,
    a.approver_ids,
    a.role_id
FROM approval_rule_master m
INNER JOIN approval_rule_conditions c ON m.id = c.rule_id
INNER JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '采购'
  AND m.is_active = 1
  AND c.condition_type = 'AMOUNT'
  AND c.amount_min <= 30000
  AND c.amount_max >= 30000
ORDER BY m.priority DESC, a.sequence ASC;
```

## 五、扩展字段建议

如果需要更复杂的规则，可以考虑添加以下字段：

1. **时间维度**：
   - `effective_start_date` - 生效开始日期
   - `effective_end_date` - 生效结束日期

2. **组织维度**：
   - `company_id` - 公司ID（多公司场景）
   - `org_level` - 组织层级

3. **规则组合**：
   - `parent_rule_id` - 父规则ID（支持规则继承）
   - `rule_group` - 规则分组

4. **审批策略**：
   - `approval_strategy` - 审批策略（ALL全部通过、ANY任一通过、SEQUENCE顺序审批）
   - `auto_approve_conditions` - 自动审批条件（JSON格式）

## 六、推荐方案

**建议使用方案一（单表设计）**，原因：
1. ✅ 结构简单，易于理解和维护
2. ✅ 查询性能好，无需JOIN
3. ✅ 对于大多数审批场景已经足够灵活
4. ✅ 配置和管理更直观

**何时使用方案二（主从表）**：
- 需要支持复杂的多条件组合（如：部门+金额+时间）
- 需要支持多级审批流程（如：一级审批、二级审批、三级审批）
- 规则条件经常变化，需要更灵活的扩展性

## 七、使用建议

1. **优先级设计**：数字越大优先级越高，当多条规则同时匹配时，选择优先级最高的
2. **金额范围**：注意处理边界情况，建议左闭右开区间或者明确区间规则
3. **缓存策略**：审批规则变化不频繁，建议使用缓存提升性能
4. **版本控制**：如需审计，可以添加版本号字段，规则变更时创建新版本
5. **测试规则**：建议添加规则测试功能，验证规则配置的正确性
