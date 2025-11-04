-- ============================================
-- 审批规则配置表 V2.0 - 支持多规则匹配和通用条件引擎
-- ============================================

-- 主表：审批规则主表
DROP TABLE IF EXISTS approval_rule_master;

CREATE TABLE approval_rule_master (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_code VARCHAR(50) UNIQUE NOT NULL COMMENT '规则编码',
    rule_name VARCHAR(100) NOT NULL COMMENT '规则名称',
    approval_type VARCHAR(50) NOT NULL COMMENT '审批类型（如：请假、报销、采购、合同等）',
    rule_group VARCHAR(50) COMMENT '规则组（同一组的规则可以同时生效，返回多个审批人）',
    description VARCHAR(500) COMMENT '规则描述',
    priority INT DEFAULT 0 COMMENT '优先级（数字越大优先级越高）',
    
    -- 匹配模式
    match_mode VARCHAR(20) DEFAULT 'FIRST' COMMENT '匹配模式：FIRST(第一条)、ALL(所有匹配)、GROUP(按组匹配)',
    is_active TINYINT DEFAULT 1 COMMENT '是否启用：1启用，0禁用',
    
    -- 审计字段
    created_by BIGINT COMMENT '创建人',
    created_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_by BIGINT COMMENT '更新人',
    updated_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    
    INDEX idx_rule_code (rule_code),
    INDEX idx_approval_type (approval_type),
    INDEX idx_rule_group (rule_group),
    INDEX idx_active_priority (is_active, priority DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批规则主表';


-- 条件配置表：定义规则的匹配条件（通用化设计）
DROP TABLE IF EXISTS approval_rule_conditions;

CREATE TABLE approval_rule_conditions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_id BIGINT NOT NULL COMMENT '规则ID，关联approval_rule_master.id',
    condition_seq INT NOT NULL COMMENT '条件序号',
    
    -- 通用条件字段
    field_name VARCHAR(50) NOT NULL COMMENT '字段名称（如：amount、department_id、user_level等）',
    operator VARCHAR(20) NOT NULL COMMENT '操作符：=、!=、>、>=、<、<=、BETWEEN、IN、NOT_IN、LIKE、IS_NULL、IS_NOT_NULL',
    field_value VARCHAR(500) COMMENT '字段值（单值或JSON数组）',
    field_value_min VARCHAR(100) COMMENT '最小值（用于BETWEEN）',
    field_value_max VARCHAR(100) COMMENT '最大值（用于BETWEEN）',
    
    -- 数据类型
    value_type VARCHAR(20) DEFAULT 'STRING' COMMENT '值类型：STRING、NUMBER、DATE、BOOLEAN、JSON',
    
    -- 逻辑关系
    logic_operator VARCHAR(10) DEFAULT 'AND' COMMENT '与下一条件的逻辑关系：AND、OR',
    
    -- 条件组（用于复杂逻辑，如：(A AND B) OR (C AND D)）
    condition_group INT DEFAULT 1 COMMENT '条件组编号，同组内用logic_operator连接，不同组之间用OR',
    
    FOREIGN KEY (rule_id) REFERENCES approval_rule_master(id) ON DELETE CASCADE,
    INDEX idx_rule_id (rule_id),
    INDEX idx_field_name (field_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批规则条件表（通用化）';


-- 审批人配置表
DROP TABLE IF EXISTS approval_rule_approvers;

CREATE TABLE approval_rule_approvers (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_id BIGINT NOT NULL COMMENT '规则ID，关联approval_rule_master.id',
    sequence INT NOT NULL COMMENT '审批顺序（支持多级审批，从1开始）',
    
    -- 审批人确定方式
    approver_type VARCHAR(20) NOT NULL COMMENT '审批人类型：LEVEL_UP(N级上级)、SPECIFIC(指定人)、ROLE(角色)、DEPT_HEAD(部门负责人)、DYNAMIC(动态规则)',
    level_count INT COMMENT '向上层级数（当approver_type=LEVEL_UP时使用）',
    approver_ids VARCHAR(500) COMMENT '指定审批人ID列表，多个用逗号分隔（当approver_type=SPECIFIC时使用）',
    role_id BIGINT COMMENT '角色ID（当approver_type=ROLE时使用）',
    dynamic_rule VARCHAR(200) COMMENT '动态规则表达式（当approver_type=DYNAMIC时使用）',
    
    -- 审批策略
    approval_strategy VARCHAR(20) DEFAULT 'ALL' COMMENT '审批策略：ALL(全部通过)、ANY(任一通过)、MAJORITY(多数通过)',
    is_required TINYINT DEFAULT 1 COMMENT '是否必须：1必须，0可选',
    
    FOREIGN KEY (rule_id) REFERENCES approval_rule_master(id) ON DELETE CASCADE,
    INDEX idx_rule_id (rule_id),
    INDEX idx_sequence (rule_id, sequence)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批人配置表';


-- ============================================
-- 插入示例数据 - 展示多规则匹配场景
-- ============================================

-- 场景1：采购审批 - 同时需要部门主管和财务审核（多规则匹配）
-- 规则1：采购需要部门主管审批
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, rule_group, match_mode, priority, description) 
VALUES ('PURCHASE_DEPT', '采购-部门主管', '采购', 'PURCHASE_MULTI', 'GROUP', 10, '所有采购都需要部门主管审批');

SET @rule_id = LAST_INSERT_ID();

-- 条件：采购类型（这里不设置金额限制，表示所有采购都匹配）
INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value, value_type, logic_operator)
VALUES (@rule_id, 1, 'approval_type', '=', '采购', 'STRING', 'AND');

-- 审批人：直接上级
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy)
VALUES (@rule_id, 1, 'LEVEL_UP', 1, 'ALL');


-- 规则2：采购超过5000元需要财务审批（与规则1同时生效）
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, rule_group, match_mode, priority, description) 
VALUES ('PURCHASE_FINANCE', '采购-财务审核', '采购', 'PURCHASE_MULTI', 'GROUP', 20, '采购超过5000元需要财务审核');

SET @rule_id = LAST_INSERT_ID();

-- 条件：金额 >= 5000
INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value_min, value_type, logic_operator)
VALUES (@rule_id, 1, 'amount', '>=', '5000', 'NUMBER', 'AND');

-- 审批人：财务角色
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, role_id, approval_strategy)
VALUES (@rule_id, 1, 'ROLE', 1001, 'ALL');


-- 规则3：采购超过50000元还需要总经理审批（与规则1、2同时生效）
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, rule_group, match_mode, priority, description) 
VALUES ('PURCHASE_GM', '采购-总经理审批', '采购', 'PURCHASE_MULTI', 'GROUP', 30, '采购超过50000元需要总经理审批');

SET @rule_id = LAST_INSERT_ID();

-- 条件：金额 >= 50000
INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value_min, value_type, logic_operator)
VALUES (@rule_id, 1, 'amount', '>=', '50000', 'NUMBER', 'AND');

-- 审批人：总经理
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, approver_ids, approval_strategy)
VALUES (@rule_id, 1, 'SPECIFIC', '9999', 'ALL');


-- 场景2：报销审批 - 根据部门和金额匹配多个规则
-- 规则1：所有报销都需要直接上级审批
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, rule_group, match_mode, priority, description) 
VALUES ('REIMB_MANAGER', '报销-直接上级', '报销', 'REIMB_MULTI', 'GROUP', 10, '所有报销都需要直接上级审批');

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value, value_type)
VALUES (@rule_id, 1, 'approval_type', '=', '报销', 'STRING');

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy)
VALUES (@rule_id, 1, 'LEVEL_UP', 1, 'ALL');


-- 规则2：技术部门超过3000元需要技术总监审批
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, rule_group, match_mode, priority, description) 
VALUES ('REIMB_TECH_DIRECTOR', '报销-技术总监', '报销', 'REIMB_MULTI', 'GROUP', 20, '技术部超过3000元需要技术总监');

SET @rule_id = LAST_INSERT_ID();

-- 条件1：部门为技术部
INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value, value_type, logic_operator, condition_group)
VALUES (@rule_id, 1, 'department_id', '=', '1001', 'NUMBER', 'AND', 1);

-- 条件2：金额 >= 3000
INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value_min, value_type, logic_operator, condition_group)
VALUES (@rule_id, 2, 'amount', '>=', '3000', 'NUMBER', 'AND', 1);

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, role_id, approval_strategy)
VALUES (@rule_id, 1, 'ROLE', 2001, 'ALL');


-- 规则3：任何部门超过10000元需要财务总监审批
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, rule_group, match_mode, priority, description) 
VALUES ('REIMB_CFO', '报销-财务总监', '报销', 'REIMB_MULTI', 'GROUP', 30, '超过10000元需要财务总监');

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value_min, value_type)
VALUES (@rule_id, 1, 'amount', '>=', '10000', 'NUMBER');

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, role_id, approval_strategy)
VALUES (@rule_id, 1, 'ROLE', 3001, 'ALL');


-- 场景3：请假审批 - 使用BETWEEN和IN操作符
-- 规则1：请假3-7天需要二级主管
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, match_mode, priority, description) 
VALUES ('LEAVE_MEDIUM', '请假3-7天', '请假', 'FIRST', 10, '请假3-7天需要二级主管');

SET @rule_id = LAST_INSERT_ID();

-- 使用BETWEEN操作符
INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value_min, field_value_max, value_type)
VALUES (@rule_id, 1, 'days', 'BETWEEN', '3', '7', 'NUMBER');

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy)
VALUES (@rule_id, 1, 'LEVEL_UP', 2, 'ALL');


-- 规则2：特定部门（技术部、产品部）的请假需要部门总监审批
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, rule_group, match_mode, priority, description) 
VALUES ('LEAVE_DEPT_DIRECTOR', '特定部门请假', '请假', 'LEAVE_MULTI', 'GROUP', 20, '技术部和产品部请假需要部门总监');

SET @rule_id = LAST_INSERT_ID();

-- 使用IN操作符
INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value, value_type)
VALUES (@rule_id, 1, 'department_id', 'IN', '[1001,1002]', 'JSON');

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, approver_type, approval_strategy)
VALUES (@rule_id, 1, 'DEPT_HEAD', 'DEPT_HEAD', 'ALL');


-- 场景4：复杂条件组合 - (条件A AND 条件B) OR (条件C AND 条件D)
-- 合同审批：(金额>10万 AND 合同期>1年) OR (包含特殊条款) 需要法务审批
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, match_mode, priority, description) 
VALUES ('CONTRACT_LEGAL', '合同-法务审批', '合同', 'ALL', 10, '高金额长期合同或特殊条款需要法务');

SET @rule_id = LAST_INSERT_ID();

-- 条件组1：金额>10万 AND 合同期>1年
INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value_min, value_type, logic_operator, condition_group)
VALUES 
(@rule_id, 1, 'amount', '>', '100000', 'NUMBER', 'AND', 1),
(@rule_id, 2, 'contract_period', '>', '12', 'NUMBER', 'OR', 1);  -- OR连接到下一组

-- 条件组2：包含特殊条款
INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value, value_type, logic_operator, condition_group)
VALUES (@rule_id, 3, 'has_special_clause', '=', 'true', 'BOOLEAN', 'AND', 2);

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, role_id, approval_strategy)
VALUES (@rule_id, 1, 'ROLE', 4001, 'ALL');


-- ============================================
-- 通用查询SQL - 支持多规则匹配
-- ============================================

-- 查询1：获取采购6000元的所有匹配规则（多规则返回）
-- 预期：匹配规则1（部门主管）和规则2（财务）
SELECT 
    m.rule_code,
    m.rule_name,
    m.rule_group,
    m.priority,
    c.field_name,
    c.operator,
    c.field_value,
    c.field_value_min,
    c.field_value_max,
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
  AND m.match_mode = 'GROUP'
ORDER BY m.priority, a.sequence;


-- 查询2：获取技术部4000元报销的所有匹配规则
-- 预期：匹配规则1（直接上级）和规则2（技术总监）
SELECT 
    m.rule_code,
    m.rule_name,
    GROUP_CONCAT(DISTINCT 
        CASE 
            WHEN a.approver_type = 'LEVEL_UP' THEN CONCAT(a.level_count, '级上级')
            WHEN a.approver_type = 'ROLE' THEN CONCAT('角色:', a.role_id)
            WHEN a.approver_type = 'SPECIFIC' THEN CONCAT('指定人:', a.approver_ids)
        END
        ORDER BY a.sequence
        SEPARATOR ' → '
    ) AS approvers
FROM approval_rule_master m
INNER JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '报销'
  AND m.is_active = 1
  AND m.match_mode = 'GROUP'
GROUP BY m.id, m.rule_code, m.rule_name
ORDER BY m.priority;


-- 查询3：查看规则的完整条件配置
SELECT 
    m.rule_code AS '规则编码',
    m.rule_name AS '规则名称',
    c.condition_seq AS '条件序号',
    c.condition_group AS '条件组',
    c.field_name AS '字段名',
    c.operator AS '操作符',
    COALESCE(c.field_value, CONCAT(c.field_value_min, ' ~ ', c.field_value_max)) AS '值',
    c.logic_operator AS '逻辑关系'
FROM approval_rule_master m
INNER JOIN approval_rule_conditions c ON m.id = c.rule_id
WHERE m.rule_code = 'CONTRACT_LEGAL'
ORDER BY c.condition_seq;


-- 查询4：统计每种审批类型的规则数量和分组情况
SELECT 
    approval_type AS '审批类型',
    match_mode AS '匹配模式',
    rule_group AS '规则组',
    COUNT(*) AS '规则数量',
    GROUP_CONCAT(rule_name ORDER BY priority DESC SEPARATOR ' | ') AS '规则列表'
FROM approval_rule_master
WHERE is_active = 1
GROUP BY approval_type, match_mode, rule_group
ORDER BY approval_type, match_mode;
