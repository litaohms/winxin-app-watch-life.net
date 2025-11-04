-- ============================================
-- 审批规则配置表 - 单表方案（推荐）
-- ============================================

DROP TABLE IF EXISTS approval_rules;

CREATE TABLE approval_rules (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_name VARCHAR(100) NOT NULL COMMENT '规则名称',
    approval_type VARCHAR(50) NOT NULL COMMENT '审批类型（如：请假、报销、采购、合同等）',
    rule_type VARCHAR(20) NOT NULL COMMENT '规则类型：LEVEL(层级)、DEPARTMENT(部门)、AMOUNT(金额)、MIXED(混合)',
    
    -- ==================== 条件字段 ====================
    department_id BIGINT COMMENT '部门ID（当rule_type包含DEPARTMENT时使用）',
    amount_min DECIMAL(18,2) COMMENT '金额下限（当rule_type包含AMOUNT时使用）',
    amount_max DECIMAL(18,2) COMMENT '金额上限（当rule_type包含AMOUNT时使用）',
    condition_json JSON COMMENT '扩展条件（JSON格式，用于存储复杂条件）',
    
    -- ==================== 审批人确定方式 ====================
    approver_type VARCHAR(20) NOT NULL COMMENT '审批人类型：LEVEL_UP(N级上级)、SPECIFIC(指定人)、ROLE(角色)、DEPT_HEAD(部门负责人)',
    level_count INT COMMENT '层级数量（当approver_type=LEVEL_UP时使用）',
    approver_ids VARCHAR(500) COMMENT '审批人ID列表，多个用逗号分隔（当approver_type=SPECIFIC时使用）',
    approver_role_id BIGINT COMMENT '审批角色ID（当approver_type=ROLE时使用）',
    
    -- ==================== 优先级和状态 ====================
    priority INT DEFAULT 0 COMMENT '优先级（数字越大优先级越高）',
    is_active TINYINT DEFAULT 1 COMMENT '是否启用：1启用，0禁用',
    
    -- ==================== 审计字段 ====================
    created_by BIGINT COMMENT '创建人',
    created_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_by BIGINT COMMENT '更新人',
    updated_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    remark VARCHAR(500) COMMENT '备注说明',
    
    -- ==================== 索引 ====================
    INDEX idx_approval_type (approval_type),
    INDEX idx_rule_type (rule_type),
    INDEX idx_department (department_id),
    INDEX idx_active (is_active),
    INDEX idx_priority (priority DESC),
    INDEX idx_composite (approval_type, rule_type, is_active, priority)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批规则配置表';


-- ============================================
-- 插入示例数据
-- ============================================

-- 示例1：请假审批 - 按天数分级
INSERT INTO approval_rules (rule_name, approval_type, rule_type, amount_min, amount_max, approver_type, level_count, priority, remark) VALUES
('请假1-3天', '请假', 'AMOUNT', 0, 3, 'LEVEL_UP', 1, 10, '3天以内由直接上级审批'),
('请假4-7天', '请假', 'AMOUNT', 3, 7, 'LEVEL_UP', 2, 20, '4-7天需二级主管审批'),
('请假8-15天', '请假', 'AMOUNT', 7, 15, 'LEVEL_UP', 3, 30, '8-15天需三级主管审批'),
('请假15天以上', '请假', 'AMOUNT', 15, 999, 'SPECIFIC', NULL, 40, '15天以上需HR总监+总经理审批');

-- 示例2：报销审批 - 按部门和金额
INSERT INTO approval_rules (rule_name, approval_type, rule_type, department_id, amount_min, amount_max, approver_type, level_count, priority, remark) VALUES
('技术部报销-小额', '报销', 'MIXED', 1001, 0, 1000, 'LEVEL_UP', 1, 10, '技术部1000元以内由直接上级审批'),
('技术部报销-中额', '报销', 'MIXED', 1001, 1000, 5000, 'LEVEL_UP', 2, 20, '技术部1000-5000元由二级主管审批'),
('财务部报销', '报销', 'DEPARTMENT', 1002, NULL, NULL, 'SPECIFIC', NULL, 15, '财务部报销由财务总监审批');

-- 示例3：采购审批 - 按金额分级
INSERT INTO approval_rules (rule_name, approval_type, rule_type, amount_min, amount_max, approver_type, level_count, priority, remark) VALUES
('采购1万以内', '采购', 'AMOUNT', 0, 10000, 'LEVEL_UP', 1, 10, '1万以内由直接上级审批'),
('采购1-5万', '采购', 'AMOUNT', 10000, 50000, 'LEVEL_UP', 2, 20, '1-5万需二级主管审批'),
('采购5-20万', '采购', 'AMOUNT', 50000, 200000, 'ROLE', NULL, 30, '5-20万需采购经理审批'),
('采购20万以上', '采购', 'AMOUNT', 200000, 99999999, 'SPECIFIC', NULL, 40, '20万以上需财务总监+总经理审批');

-- 示例4：合同审批 - 按金额分级
INSERT INTO approval_rules (rule_name, approval_type, rule_type, amount_min, amount_max, approver_type, level_count, priority, remark) VALUES
('合同10万以内', '合同', 'AMOUNT', 0, 100000, 'LEVEL_UP', 2, 10, '10万以内需二级主管审批'),
('合同10-50万', '合同', 'AMOUNT', 100000, 500000, 'SPECIFIC', NULL, 20, '10-50万需法务+财务总监审批'),
('合同50万以上', '合同', 'AMOUNT', 500000, 99999999, 'SPECIFIC', NULL, 30, '50万以上需法务+财务总监+总经理审批');


-- ============================================
-- 常用查询SQL示例
-- ============================================

-- 查询1：获取请假5天的审批规则
SELECT * FROM approval_rules
WHERE approval_type = '请假'
  AND rule_type = 'AMOUNT'
  AND is_active = 1
  AND amount_min < 5
  AND amount_max >= 5
ORDER BY priority DESC
LIMIT 1;

-- 查询2：获取技术部3000元报销的审批规则
SELECT * FROM approval_rules
WHERE approval_type = '报销'
  AND is_active = 1
  AND (rule_type = 'DEPARTMENT' OR rule_type = 'MIXED')
  AND (department_id = 1001 OR department_id IS NULL)
  AND (amount_min IS NULL OR amount_min <= 3000)
  AND (amount_max IS NULL OR amount_max >= 3000)
ORDER BY priority DESC
LIMIT 1;

-- 查询3：获取采购15万的审批规则
SELECT * FROM approval_rules
WHERE approval_type = '采购'
  AND rule_type = 'AMOUNT'
  AND is_active = 1
  AND amount_min <= 150000
  AND amount_max >= 150000
ORDER BY priority DESC
LIMIT 1;

-- 查询4：获取所有启用的审批规则统计
SELECT 
    approval_type AS '审批类型',
    COUNT(*) AS '规则数量',
    GROUP_CONCAT(rule_name SEPARATOR '、') AS '规则列表'
FROM approval_rules
WHERE is_active = 1
GROUP BY approval_type;

-- 查询5：查看审批规则详细配置
SELECT 
    id,
    rule_name AS '规则名称',
    approval_type AS '审批类型',
    rule_type AS '规则类型',
    CASE 
        WHEN rule_type = 'AMOUNT' THEN CONCAT(amount_min, '-', amount_max, '元')
        WHEN rule_type = 'DEPARTMENT' THEN CONCAT('部门ID:', department_id)
        WHEN rule_type = 'MIXED' THEN CONCAT('部门', department_id, ', ', amount_min, '-', amount_max, '元')
        ELSE '其他'
    END AS '条件',
    CASE 
        WHEN approver_type = 'LEVEL_UP' THEN CONCAT(level_count, '级上级')
        WHEN approver_type = 'SPECIFIC' THEN CONCAT('指定人:', approver_ids)
        WHEN approver_type = 'ROLE' THEN CONCAT('角色ID:', approver_role_id)
        ELSE approver_type
    END AS '审批人',
    priority AS '优先级',
    is_active AS '状态',
    remark AS '备注'
FROM approval_rules
ORDER BY approval_type, priority DESC;
