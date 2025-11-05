-- ============================================
-- 审批规则配置表 - 主从表方案（更灵活）
-- ============================================

-- 主表：审批规则主表
DROP TABLE IF EXISTS approval_rule_master;

CREATE TABLE approval_rule_master (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_code VARCHAR(50) UNIQUE NOT NULL COMMENT '规则编码',
    rule_name VARCHAR(100) NOT NULL COMMENT '规则名称',
    approval_type VARCHAR(50) NOT NULL COMMENT '审批类型（如：请假、报销、采购、合同等）',
    description VARCHAR(500) COMMENT '规则描述',
    priority INT DEFAULT 0 COMMENT '优先级（数字越大优先级越高）',
    is_active TINYINT DEFAULT 1 COMMENT '是否启用：1启用，0禁用',
    
    -- 审计字段
    created_by BIGINT COMMENT '创建人',
    created_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_by BIGINT COMMENT '更新人',
    updated_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    
    INDEX idx_rule_code (rule_code),
    INDEX idx_approval_type (approval_type),
    INDEX idx_active_priority (is_active, priority DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批规则主表';


-- 从表1：审批规则条件表
DROP TABLE IF EXISTS approval_rule_conditions;

CREATE TABLE approval_rule_conditions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_id BIGINT NOT NULL COMMENT '规则ID，关联approval_rule_master.id',
    condition_type VARCHAR(20) NOT NULL COMMENT '条件类型：DEPARTMENT(部门)、AMOUNT(金额)、USER_LEVEL(用户级别)、DATE_RANGE(日期范围)等',
    
    -- 条件值字段（根据condition_type使用不同字段）
    department_id BIGINT COMMENT '部门ID',
    amount_min DECIMAL(18,2) COMMENT '金额下限',
    amount_max DECIMAL(18,2) COMMENT '金额上限',
    user_level INT COMMENT '用户级别',
    date_start DATE COMMENT '日期开始',
    date_end DATE COMMENT '日期结束',
    condition_value VARCHAR(500) COMMENT '其他条件值（JSON格式存储复杂条件）',
    
    logic_operator VARCHAR(10) DEFAULT 'AND' COMMENT '与下一条件的逻辑关系：AND、OR',
    
    FOREIGN KEY (rule_id) REFERENCES approval_rule_master(id) ON DELETE CASCADE,
    INDEX idx_rule_id (rule_id),
    INDEX idx_condition_type (condition_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批规则条件表';


-- 从表2：审批人配置表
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
    timeout_hours INT COMMENT '超时时间（小时）',
    
    FOREIGN KEY (rule_id) REFERENCES approval_rule_master(id) ON DELETE CASCADE,
    INDEX idx_rule_id (rule_id),
    INDEX idx_sequence (rule_id, sequence)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批人配置表';


-- ============================================
-- 插入示例数据
-- ============================================

-- 示例1：请假审批 - 按天数分级
-- 规则1：1-3天请假
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, description, priority, is_active) 
VALUES ('LEAVE_001', '请假1-3天', '请假', '3天以内由直接上级审批', 10, 1);

INSERT INTO approval_rule_conditions (rule_id, condition_type, amount_min, amount_max, logic_operator)
VALUES (LAST_INSERT_ID(), 'AMOUNT', 0, 3, 'AND');

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy, is_required)
VALUES (LAST_INSERT_ID(), 1, 'LEVEL_UP', 1, 'ALL', 1);


-- 规则2：4-7天请假
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, description, priority, is_active) 
VALUES ('LEAVE_002', '请假4-7天', '请假', '4-7天需直接上级+二级主管审批', 20, 1);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions (rule_id, condition_type, amount_min, amount_max, logic_operator)
VALUES (@rule_id, 'AMOUNT', 3, 7, 'AND');

-- 第一级：直接上级
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy, is_required)
VALUES (@rule_id, 1, 'LEVEL_UP', 1, 'ALL', 1);

-- 第二级：二级主管
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy, is_required)
VALUES (@rule_id, 2, 'LEVEL_UP', 2, 'ALL', 1);


-- 规则3：15天以上请假（需要多级审批）
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, description, priority, is_active) 
VALUES ('LEAVE_003', '请假15天以上', '请假', '15天以上需多级审批', 40, 1);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions (rule_id, condition_type, amount_min, amount_max, logic_operator)
VALUES (@rule_id, 'AMOUNT', 15, 999, 'AND');

-- 第一级：直接上级
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy, is_required)
VALUES (@rule_id, 1, 'LEVEL_UP', 1, 'ALL', 1);

-- 第二级：HR总监
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, role_id, approval_strategy, is_required)
VALUES (@rule_id, 2, 'ROLE', 1001, 'ALL', 1);

-- 第三级：总经理
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, approver_ids, approval_strategy, is_required)
VALUES (@rule_id, 3, 'SPECIFIC', '9999', 'ALL', 1);


-- 示例2：报销审批 - 技术部按金额分级
-- 规则1：技术部1000元以内
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, description, priority, is_active) 
VALUES ('REIMB_001', '技术部小额报销', '报销', '技术部1000元以内由直接上级审批', 10, 1);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions (rule_id, condition_type, department_id, logic_operator)
VALUES (@rule_id, 'DEPARTMENT', 1001, 'AND');

INSERT INTO approval_rule_conditions (rule_id, condition_type, amount_min, amount_max, logic_operator)
VALUES (@rule_id, 'AMOUNT', 0, 1000, 'AND');

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy, is_required)
VALUES (@rule_id, 1, 'LEVEL_UP', 1, 'ALL', 1);


-- 规则2：技术部1000-5000元
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, description, priority, is_active) 
VALUES ('REIMB_002', '技术部中额报销', '报销', '技术部1000-5000元需直接上级+二级主管审批', 20, 1);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions (rule_id, condition_type, department_id, logic_operator)
VALUES (@rule_id, 'DEPARTMENT', 1001, 'AND');

INSERT INTO approval_rule_conditions (rule_id, condition_type, amount_min, amount_max, logic_operator)
VALUES (@rule_id, 'AMOUNT', 1000, 5000, 'AND');

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy, is_required)
VALUES (@rule_id, 1, 'LEVEL_UP', 1, 'ALL', 1);

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy, is_required)
VALUES (@rule_id, 2, 'LEVEL_UP', 2, 'ALL', 1);


-- 示例3：采购审批 - 按金额分级
-- 规则1：5-20万采购（需要多人会签）
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, description, priority, is_active) 
VALUES ('PURCHASE_001', '采购5-20万', '采购', '5-20万需采购经理+财务经理会签', 30, 1);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions (rule_id, condition_type, amount_min, amount_max, logic_operator)
VALUES (@rule_id, 'AMOUNT', 50000, 200000, 'AND');

-- 采购经理和财务经理需要都审批（会签）
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, approver_ids, approval_strategy, is_required)
VALUES (@rule_id, 1, 'SPECIFIC', '2001,2002', 'ALL', 1);


-- 规则2：20万以上采购（多级审批）
INSERT INTO approval_rule_master (rule_code, rule_name, approval_type, description, priority, is_active) 
VALUES ('PURCHASE_002', '采购20万以上', '采购', '20万以上需三级审批', 40, 1);

SET @rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions (rule_id, condition_type, amount_min, amount_max, logic_operator)
VALUES (@rule_id, 'AMOUNT', 200000, 99999999, 'AND');

-- 第一级：部门负责人
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, approval_strategy, is_required)
VALUES (@rule_id, 1, 'DEPT_HEAD', 'ALL', 1);

-- 第二级：采购总监+财务总监（会签）
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, approver_ids, approval_strategy, is_required)
VALUES (@rule_id, 2, 'SPECIFIC', '3001,3002', 'ALL', 1);

-- 第三级：总经理
INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, approver_ids, approval_strategy, is_required)
VALUES (@rule_id, 3, 'SPECIFIC', '9999', 'ALL', 1);


-- ============================================
-- 常用查询SQL示例
-- ============================================

-- 查询1：获取请假5天的完整审批流程
SELECT 
    m.rule_code,
    m.rule_name,
    m.approval_type,
    m.description,
    c.condition_type,
    c.amount_min,
    c.amount_max,
    a.sequence,
    a.approver_type,
    a.level_count,
    a.approver_ids,
    a.role_id,
    a.approval_strategy
FROM approval_rule_master m
LEFT JOIN approval_rule_conditions c ON m.id = c.rule_id
LEFT JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '请假'
  AND m.is_active = 1
  AND c.condition_type = 'AMOUNT'
  AND c.amount_min < 5
  AND c.amount_max >= 5
ORDER BY m.priority DESC, a.sequence ASC
LIMIT 10;


-- 查询2：获取技术部3000元报销的审批流程
SELECT 
    m.rule_code,
    m.rule_name,
    a.sequence AS '审批顺序',
    CASE 
        WHEN a.approver_type = 'LEVEL_UP' THEN CONCAT(a.level_count, '级上级')
        WHEN a.approver_type = 'SPECIFIC' THEN CONCAT('指定人:', a.approver_ids)
        WHEN a.approver_type = 'ROLE' THEN CONCAT('角色ID:', a.role_id)
        WHEN a.approver_type = 'DEPT_HEAD' THEN '部门负责人'
        ELSE a.approver_type
    END AS '审批人',
    a.approval_strategy AS '审批策略'
FROM approval_rule_master m
INNER JOIN approval_rule_conditions c1 ON m.id = c1.rule_id AND c1.condition_type = 'DEPARTMENT'
INNER JOIN approval_rule_conditions c2 ON m.id = c2.rule_id AND c2.condition_type = 'AMOUNT'
INNER JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '报销'
  AND m.is_active = 1
  AND c1.department_id = 1001
  AND c2.amount_min <= 3000
  AND c2.amount_max >= 3000
ORDER BY m.priority DESC, a.sequence ASC;


-- 查询3：获取采购15万的审批流程（格式化输出）
SELECT 
    m.rule_name AS '规则名称',
    GROUP_CONCAT(
        CONCAT('第', a.sequence, '级: ', 
            CASE 
                WHEN a.approver_type = 'LEVEL_UP' THEN CONCAT(a.level_count, '级上级')
                WHEN a.approver_type = 'SPECIFIC' THEN CONCAT('指定人(', a.approver_ids, ')')
                WHEN a.approver_type = 'ROLE' THEN CONCAT('角色(', a.role_id, ')')
                WHEN a.approver_type = 'DEPT_HEAD' THEN '部门负责人'
            END,
            ' [', a.approval_strategy, ']'
        )
        ORDER BY a.sequence 
        SEPARATOR ' → '
    ) AS '审批流程'
FROM approval_rule_master m
INNER JOIN approval_rule_conditions c ON m.id = c.rule_id
INNER JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '采购'
  AND m.is_active = 1
  AND c.condition_type = 'AMOUNT'
  AND c.amount_min <= 150000
  AND c.amount_max >= 150000
GROUP BY m.id, m.rule_name
ORDER BY m.priority DESC
LIMIT 1;


-- 查询4：查看所有规则的配置概览
SELECT 
    m.rule_code AS '规则编码',
    m.rule_name AS '规则名称',
    m.approval_type AS '审批类型',
    COUNT(DISTINCT c.id) AS '条件数量',
    COUNT(DISTINCT a.id) AS '审批级数',
    m.priority AS '优先级',
    CASE WHEN m.is_active = 1 THEN '启用' ELSE '禁用' END AS '状态'
FROM approval_rule_master m
LEFT JOIN approval_rule_conditions c ON m.id = c.rule_id
LEFT JOIN approval_rule_approvers a ON m.id = a.rule_id
GROUP BY m.id, m.rule_code, m.rule_name, m.approval_type, m.priority, m.is_active
ORDER BY m.approval_type, m.priority DESC;


-- 查询5：查看某个规则的完整详情
SELECT 
    '主表信息' AS section,
    CONCAT('规则编码: ', m.rule_code) AS info
FROM approval_rule_master m
WHERE m.rule_code = 'LEAVE_003'
UNION ALL
SELECT 
    '条件信息',
    CONCAT('  ', c.condition_type, ': ', 
        COALESCE(CONCAT('部门', c.department_id), ''),
        COALESCE(CONCAT(c.amount_min, '-', c.amount_max), ''),
        COALESCE(c.condition_value, '')
    )
FROM approval_rule_master m
INNER JOIN approval_rule_conditions c ON m.id = c.rule_id
WHERE m.rule_code = 'LEAVE_003'
UNION ALL
SELECT 
    '审批人信息',
    CONCAT('  第', a.sequence, '级: ', a.approver_type, 
        COALESCE(CONCAT(' (层级:', a.level_count, ')'), ''),
        COALESCE(CONCAT(' (ID:', a.approver_ids, ')'), ''),
        COALESCE(CONCAT(' (角色:', a.role_id, ')'), '')
    )
FROM approval_rule_master m
INNER JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.rule_code = 'LEAVE_003'
ORDER BY section DESC, info;
