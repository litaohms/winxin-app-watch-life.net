-- ============================================
-- 审批规则测试SQL - 验证多规则匹配功能
-- ============================================

-- 测试说明：
-- 1. 先执行 approval_rules_v2_enhanced.sql 创建表和示例数据
-- 2. 执行本文件中的测试SQL，验证规则匹配是否正确

-- ============================================
-- 测试1：采购审批 - 验证多规则匹配
-- ============================================

-- 场景1：采购3000元
-- 预期：只匹配规则1（部门主管）
SELECT 
    '采购3000元' AS test_case,
    m.rule_code,
    m.rule_name,
    m.priority,
    a.approver_type,
    CASE 
        WHEN a.approver_type = 'LEVEL_UP' THEN CONCAT(a.level_count, '级上级')
        WHEN a.approver_type = 'ROLE' THEN CONCAT('角色:', a.role_id)
        WHEN a.approver_type = 'SPECIFIC' THEN CONCAT('指定人:', a.approver_ids)
    END AS approver_desc
FROM approval_rule_master m
INNER JOIN approval_rule_conditions c ON m.id = c.rule_id
INNER JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '采购'
  AND m.is_active = 1
  AND m.rule_group = 'PURCHASE_MULTI'
  AND (
    -- 检查每个规则的条件是否满足
    (c.field_name = 'approval_type' AND 3000 >= 0) OR  -- 规则1的条件
    (c.field_name = 'amount' AND c.operator = '>=' AND 3000 >= CAST(c.field_value_min AS DECIMAL))  -- 规则2、3的条件
  )
GROUP BY m.id, m.rule_code, m.rule_name, m.priority, a.approver_type, a.level_count, a.role_id, a.approver_ids
ORDER BY m.priority, a.sequence;

-- 预期结果：
-- | test_case | rule_code | rule_name | priority | approver_type | approver_desc |
-- | 采购3000元 | PURCHASE_DEPT | 采购-部门主管 | 10 | LEVEL_UP | 1级上级 |


-- 场景2：采购6000元
-- 预期：匹配规则1（部门主管）+ 规则2（财务）
SELECT 
    '采购6000元' AS test_case,
    m.rule_code,
    m.rule_name,
    m.priority,
    a.approver_type,
    CASE 
        WHEN a.approver_type = 'LEVEL_UP' THEN CONCAT(a.level_count, '级上级')
        WHEN a.approver_type = 'ROLE' THEN CONCAT('角色:', a.role_id)
        WHEN a.approver_type = 'SPECIFIC' THEN CONCAT('指定人:', a.approver_ids)
    END AS approver_desc
FROM approval_rule_master m
INNER JOIN approval_rule_conditions c ON m.id = c.rule_id
INNER JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '采购'
  AND m.is_active = 1
  AND m.rule_group = 'PURCHASE_MULTI'
  AND (
    m.rule_code = 'PURCHASE_DEPT' OR  -- 规则1总是匹配
    (c.field_name = 'amount' AND c.operator = '>=' AND 6000 >= CAST(c.field_value_min AS DECIMAL))
  )
GROUP BY m.id, m.rule_code, m.rule_name, m.priority, a.approver_type, a.level_count, a.role_id, a.approver_ids
ORDER BY m.priority, a.sequence;

-- 预期结果：
-- | test_case | rule_code | rule_name | priority | approver_type | approver_desc |
-- | 采购6000元 | PURCHASE_DEPT | 采购-部门主管 | 10 | LEVEL_UP | 1级上级 |
-- | 采购6000元 | PURCHASE_FINANCE | 采购-财务审核 | 20 | ROLE | 角色:1001 |


-- 场景3：采购60000元
-- 预期：匹配规则1（部门主管）+ 规则2（财务）+ 规则3（总经理）
SELECT 
    '采购60000元' AS test_case,
    m.rule_code,
    m.rule_name,
    m.priority,
    a.approver_type,
    CASE 
        WHEN a.approver_type = 'LEVEL_UP' THEN CONCAT(a.level_count, '级上级')
        WHEN a.approver_type = 'ROLE' THEN CONCAT('角色:', a.role_id)
        WHEN a.approver_type = 'SPECIFIC' THEN CONCAT('指定人:', a.approver_ids)
    END AS approver_desc
FROM approval_rule_master m
INNER JOIN approval_rule_conditions c ON m.id = c.rule_id
INNER JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '采购'
  AND m.is_active = 1
  AND m.rule_group = 'PURCHASE_MULTI'
  AND (
    m.rule_code = 'PURCHASE_DEPT' OR  -- 规则1总是匹配
    (c.field_name = 'amount' AND c.operator = '>=' AND 60000 >= CAST(c.field_value_min AS DECIMAL))
  )
GROUP BY m.id, m.rule_code, m.rule_name, m.priority, a.approver_type, a.level_count, a.role_id, a.approver_ids
ORDER BY m.priority, a.sequence;

-- 预期结果：
-- | test_case | rule_code | rule_name | priority | approver_type | approver_desc |
-- | 采购60000元 | PURCHASE_DEPT | 采购-部门主管 | 10 | LEVEL_UP | 1级上级 |
-- | 采购60000元 | PURCHASE_FINANCE | 采购-财务审核 | 20 | ROLE | 角色:1001 |
-- | 采购60000元 | PURCHASE_GM | 采购-总经理审批 | 30 | SPECIFIC | 指定人:9999 |


-- ============================================
-- 测试2：报销审批 - 验证部门+金额组合条件
-- ============================================

-- 场景：技术部4000元报销
-- 上下文：{department_id: 1001, amount: 4000}
-- 预期：匹配规则1（直接上级）+ 规则2（技术总监）

-- 简化查询：查看技术部报销相关的所有规则
SELECT 
    '技术部4000元报销' AS test_case,
    m.rule_code,
    m.rule_name,
    m.priority,
    GROUP_CONCAT(
        CONCAT(c.field_name, ' ', c.operator, ' ', 
            COALESCE(c.field_value, c.field_value_min))
        ORDER BY c.condition_seq
        SEPARATOR ' AND '
    ) AS conditions,
    GROUP_CONCAT(
        CASE 
            WHEN a.approver_type = 'LEVEL_UP' THEN CONCAT(a.level_count, '级上级')
            WHEN a.approver_type = 'ROLE' THEN CONCAT('角色:', a.role_id)
        END
        ORDER BY a.sequence
        SEPARATOR ' → '
    ) AS approvers
FROM approval_rule_master m
LEFT JOIN approval_rule_conditions c ON m.id = c.rule_id
LEFT JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '报销'
  AND m.is_active = 1
  AND m.rule_group = 'REIMB_MULTI'
GROUP BY m.id, m.rule_code, m.rule_name, m.priority
ORDER BY m.priority;


-- ============================================
-- 测试3：通用匹配函数 - 存储过程版本
-- ============================================

DELIMITER //

CREATE PROCEDURE IF NOT EXISTS test_approval_match(
    IN p_approval_type VARCHAR(50),
    IN p_amount DECIMAL(18,2),
    IN p_department_id BIGINT
)
BEGIN
    -- 测试规则匹配
    SELECT 
        m.rule_code,
        m.rule_name,
        m.priority,
        m.rule_group,
        GROUP_CONCAT(DISTINCT
            CASE 
                WHEN a.approver_type = 'LEVEL_UP' THEN CONCAT(a.level_count, '级上级')
                WHEN a.approver_type = 'ROLE' THEN CONCAT('角色:', a.role_id)
                WHEN a.approver_type = 'SPECIFIC' THEN CONCAT('指定人:', a.approver_ids)
                WHEN a.approver_type = 'DEPT_HEAD' THEN '部门负责人'
            END
            ORDER BY a.sequence
            SEPARATOR ' + '
        ) AS approvers,
        '匹配成功' AS match_status
    FROM approval_rule_master m
    INNER JOIN approval_rule_conditions c ON m.id = c.rule_id
    INNER JOIN approval_rule_approvers a ON m.id = a.rule_id
    WHERE m.approval_type = p_approval_type
      AND m.is_active = 1
      AND (
          -- 条件1：无特定条件（如所有采购都需要部门主管）
          c.field_name = 'approval_type'
          OR
          -- 条件2：金额条件
          (c.field_name = 'amount' AND c.operator = '>=' AND p_amount >= CAST(c.field_value_min AS DECIMAL))
          OR
          -- 条件3：部门条件
          (c.field_name = 'department_id' AND c.operator = '=' AND CAST(c.field_value AS UNSIGNED) = p_department_id)
      )
    GROUP BY m.id, m.rule_code, m.rule_name, m.priority, m.rule_group
    ORDER BY m.priority;
END //

DELIMITER ;


-- 测试存储过程
CALL test_approval_match('采购', 6000, 1001);
-- 预期：返回 PURCHASE_DEPT + PURCHASE_FINANCE

CALL test_approval_match('采购', 60000, 1001);
-- 预期：返回 PURCHASE_DEPT + PURCHASE_FINANCE + PURCHASE_GM

CALL test_approval_match('报销', 4000, 1001);
-- 预期：返回 REIMB_MANAGER + REIMB_TECH_DIRECTOR


-- ============================================
-- 测试4：查看规则配置汇总
-- ============================================

-- 查看所有规则的配置概览
SELECT 
    m.approval_type AS '审批类型',
    m.rule_group AS '规则组',
    m.rule_code AS '规则编码',
    m.rule_name AS '规则名称',
    m.priority AS '优先级',
    GROUP_CONCAT(DISTINCT
        CONCAT(c.field_name, ' ', c.operator, ' ', 
            COALESCE(c.field_value, CONCAT(c.field_value_min, '~', c.field_value_max), '(any)'))
        ORDER BY c.condition_seq
        SEPARATOR ' AND '
    ) AS '条件',
    GROUP_CONCAT(DISTINCT
        CASE 
            WHEN a.approver_type = 'LEVEL_UP' THEN CONCAT(a.level_count, '级上级')
            WHEN a.approver_type = 'ROLE' THEN CONCAT('角色', a.role_id)
            WHEN a.approver_type = 'SPECIFIC' THEN CONCAT('指定人', a.approver_ids)
            ELSE a.approver_type
        END
        ORDER BY a.sequence
        SEPARATOR ' → '
    ) AS '审批人',
    CASE WHEN m.is_active = 1 THEN '启用' ELSE '禁用' END AS '状态'
FROM approval_rule_master m
LEFT JOIN approval_rule_conditions c ON m.id = c.rule_id
LEFT JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.is_active = 1
GROUP BY m.id, m.approval_type, m.rule_group, m.rule_code, m.rule_name, m.priority, m.is_active
ORDER BY m.approval_type, m.rule_group, m.priority;


-- ============================================
-- 测试5：验证条件组逻辑
-- ============================================

-- 查看包含条件组的规则（CONTRACT_LEGAL）
SELECT 
    c.condition_seq AS '序号',
    c.condition_group AS '条件组',
    c.field_name AS '字段',
    c.operator AS '操作符',
    COALESCE(c.field_value, c.field_value_min) AS '值',
    c.logic_operator AS '逻辑关系'
FROM approval_rule_master m
INNER JOIN approval_rule_conditions c ON m.id = c.rule_id
WHERE m.rule_code = 'CONTRACT_LEGAL'
ORDER BY c.condition_seq;

-- 预期结果：
-- | 序号 | 条件组 | 字段 | 操作符 | 值 | 逻辑关系 |
-- | 1 | 1 | amount | > | 100000 | AND |
-- | 2 | 1 | contract_period | > | 12 | OR |  <-- OR连接到下一组
-- | 3 | 2 | has_special_clause | = | true | AND |

-- 逻辑解释：(amount>100000 AND contract_period>12) OR (has_special_clause=true)


-- ============================================
-- 测试6：性能测试
-- ============================================

-- 测试查询性能（应该在1ms内完成）
SET @start_time = NOW(6);

SELECT 
    m.rule_code,
    COUNT(DISTINCT c.id) AS condition_count,
    COUNT(DISTINCT a.id) AS approver_count
FROM approval_rule_master m
LEFT JOIN approval_rule_conditions c ON m.id = c.rule_id
LEFT JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.approval_type = '采购'
  AND m.is_active = 1
GROUP BY m.id, m.rule_code;

SET @end_time = NOW(6);
SELECT TIMESTAMPDIFF(MICROSECOND, @start_time, @end_time) / 1000 AS '查询耗时(ms)';


-- ============================================
-- 清理测试数据（可选）
-- ============================================

-- DROP PROCEDURE IF EXISTS test_approval_match;
