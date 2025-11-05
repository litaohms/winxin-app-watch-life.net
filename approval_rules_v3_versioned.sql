-- ============================================
-- 审批规则配置表 V3.0 - 增加时间维度和版本控制
-- ============================================

-- 主表：审批规则主表（增加版本和时间字段）
DROP TABLE IF EXISTS approval_rule_master;

CREATE TABLE approval_rule_master (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_code VARCHAR(50) NOT NULL COMMENT '规则编码（同一规则的不同版本使用相同的rule_code）',
    rule_name VARCHAR(100) NOT NULL COMMENT '规则名称',
    approval_type VARCHAR(50) NOT NULL COMMENT '审批类型',
    rule_group VARCHAR(50) COMMENT '规则组',
    match_mode VARCHAR(20) DEFAULT 'FIRST' COMMENT '匹配模式：FIRST、ALL、GROUP',
    priority INT DEFAULT 0 COMMENT '优先级',
    
    -- ==================== 版本控制 ====================
    version INT DEFAULT 1 COMMENT '版本号',
    parent_version_id BIGINT COMMENT '父版本ID（用于追溯历史）',
    version_status VARCHAR(20) DEFAULT 'DRAFT' COMMENT '版本状态：DRAFT(草稿)、ACTIVE(生效)、EXPIRED(已失效)、ARCHIVED(已归档)',
    change_log TEXT COMMENT '变更日志（记录本版本的变更内容）',
    
    -- ==================== 时间维度 ====================
    effective_start_date DATE COMMENT '生效开始日期',
    effective_end_date DATE COMMENT '生效结束日期',
    effective_start_time DATETIME COMMENT '生效开始时间（精确到时分秒）',
    effective_end_time DATETIME COMMENT '生效结束时间（精确到时分秒）',
    
    is_active TINYINT DEFAULT 1 COMMENT '是否启用：1启用，0禁用',
    description VARCHAR(500) COMMENT '规则描述',
    
    -- ==================== 审计字段 ====================
    created_by BIGINT COMMENT '创建人',
    created_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_by BIGINT COMMENT '更新人',
    updated_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    published_by BIGINT COMMENT '发布人',
    published_time DATETIME COMMENT '发布时间',
    
    INDEX idx_rule_code (rule_code),
    INDEX idx_approval_type (approval_type),
    INDEX idx_rule_group (rule_group),
    INDEX idx_version (rule_code, version),
    INDEX idx_version_status (version_status),
    INDEX idx_effective_date (effective_start_date, effective_end_date),
    INDEX idx_effective_time (effective_start_time, effective_end_time),
    INDEX idx_active_priority (is_active, priority DESC),
    UNIQUE KEY uk_rule_version (rule_code, version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批规则主表（支持版本控制）';


-- 条件配置表（不变）
DROP TABLE IF EXISTS approval_rule_conditions;

CREATE TABLE approval_rule_conditions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_id BIGINT NOT NULL COMMENT '规则ID，关联approval_rule_master.id',
    condition_seq INT NOT NULL COMMENT '条件序号',
    
    -- 通用条件字段
    field_name VARCHAR(50) NOT NULL COMMENT '字段名称',
    operator VARCHAR(20) NOT NULL COMMENT '操作符',
    field_value VARCHAR(500) COMMENT '字段值',
    field_value_min VARCHAR(100) COMMENT '最小值',
    field_value_max VARCHAR(100) COMMENT '最大值',
    value_type VARCHAR(20) DEFAULT 'STRING' COMMENT '值类型',
    logic_operator VARCHAR(10) DEFAULT 'AND' COMMENT '逻辑关系',
    condition_group INT DEFAULT 1 COMMENT '条件组',
    
    FOREIGN KEY (rule_id) REFERENCES approval_rule_master(id) ON DELETE CASCADE,
    INDEX idx_rule_id (rule_id),
    INDEX idx_field_name (field_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批规则条件表';


-- 审批人配置表（不变）
DROP TABLE IF EXISTS approval_rule_approvers;

CREATE TABLE approval_rule_approvers (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_id BIGINT NOT NULL COMMENT '规则ID，关联approval_rule_master.id',
    sequence INT NOT NULL COMMENT '审批顺序',
    approver_type VARCHAR(20) NOT NULL COMMENT '审批人类型',
    level_count INT COMMENT '向上层级数',
    approver_ids VARCHAR(500) COMMENT '指定审批人ID列表',
    role_id BIGINT COMMENT '角色ID',
    dynamic_rule VARCHAR(200) COMMENT '动态规则表达式',
    approval_strategy VARCHAR(20) DEFAULT 'ALL' COMMENT '审批策略',
    is_required TINYINT DEFAULT 1 COMMENT '是否必须',
    
    FOREIGN KEY (rule_id) REFERENCES approval_rule_master(id) ON DELETE CASCADE,
    INDEX idx_rule_id (rule_id),
    INDEX idx_sequence (rule_id, sequence)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批人配置表';


-- 新增：版本变更历史表
DROP TABLE IF EXISTS approval_rule_version_history;

CREATE TABLE approval_rule_version_history (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_code VARCHAR(50) NOT NULL COMMENT '规则编码',
    from_version INT COMMENT '源版本号',
    to_version INT NOT NULL COMMENT '目标版本号',
    from_version_id BIGINT COMMENT '源版本ID',
    to_version_id BIGINT NOT NULL COMMENT '目标版本ID',
    
    -- 变更类型
    change_type VARCHAR(20) NOT NULL COMMENT '变更类型：CREATE(创建)、UPDATE(更新)、PUBLISH(发布)、EXPIRE(失效)、ROLLBACK(回滚)',
    change_summary VARCHAR(500) COMMENT '变更摘要',
    change_details TEXT COMMENT '变更详情（JSON格式）',
    
    -- 审计信息
    change_by BIGINT COMMENT '变更人',
    change_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
    change_reason VARCHAR(500) COMMENT '变更原因',
    
    INDEX idx_rule_code (rule_code),
    INDEX idx_version (rule_code, to_version),
    INDEX idx_change_time (change_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='规则版本变更历史表';


-- 新增：规则快照表（用于审批单关联）
DROP TABLE IF EXISTS approval_rule_snapshots;

CREATE TABLE approval_rule_snapshots (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    rule_id BIGINT NOT NULL COMMENT '规则ID',
    rule_code VARCHAR(50) NOT NULL COMMENT '规则编码',
    version INT NOT NULL COMMENT '版本号',
    snapshot_data LONGTEXT NOT NULL COMMENT '规则快照数据（JSON格式，包含主表、条件、审批人）',
    snapshot_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '快照时间',
    snapshot_reason VARCHAR(100) COMMENT '快照原因：APPROVAL_USE(审批使用)、MANUAL_BACKUP(手动备份)',
    
    INDEX idx_rule_id (rule_id),
    INDEX idx_rule_version (rule_code, version),
    INDEX idx_snapshot_time (snapshot_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='规则快照表';


-- ============================================
-- 插入示例数据（带版本和时间维度）
-- ============================================

-- 示例1：采购规则 - 版本1（当前生效版本）
INSERT INTO approval_rule_master (
    rule_code, rule_name, approval_type, rule_group, match_mode, priority,
    version, parent_version_id, version_status,
    effective_start_date, effective_end_date,
    is_active, description, created_by, published_by, published_time
) VALUES (
    'PURCHASE_001', '采购-部门主管', '采购', 'PURCHASE_MULTI', 'GROUP', 10,
    1, NULL, 'ACTIVE',
    '2024-01-01', '2025-12-31',
    1, '所有采购需要部门主管审批', 1, 1, NOW()
);

SET @rule_v1_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value, value_type)
VALUES (@rule_v1_id, 1, 'approval_type', '=', '采购', 'STRING');

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy)
VALUES (@rule_v1_id, 1, 'LEVEL_UP', 1, 'ALL');


-- 示例2：采购规则 - 版本2（升级版，增加金额条件）
INSERT INTO approval_rule_master (
    rule_code, rule_name, approval_type, rule_group, match_mode, priority,
    version, parent_version_id, version_status, change_log,
    effective_start_date, effective_end_date,
    is_active, description, created_by, published_by, published_time
) VALUES (
    'PURCHASE_001', '采购-部门主管', '采购', 'PURCHASE_MULTI', 'GROUP', 10,
    2, @rule_v1_id, 'DRAFT',
    '2025-01-01', '2025-12-31',
    0, '增加了金额范围限制：0-10000元', 1, NULL, NULL
);

SET @rule_v2_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value, value_type, logic_operator, condition_group)
VALUES 
(@rule_v2_id, 1, 'approval_type', '=', '采购', 'STRING', 'AND', 1),
(@rule_v2_id, 2, 'amount', 'BETWEEN', NULL, 'NUMBER', 'AND', 1);

UPDATE approval_rule_conditions 
SET field_value_min = '0', field_value_max = '10000'
WHERE rule_id = @rule_v2_id AND field_name = 'amount';

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy)
VALUES (@rule_v2_id, 1, 'LEVEL_UP', 1, 'ALL');


-- 记录版本变更历史
INSERT INTO approval_rule_version_history (
    rule_code, from_version, to_version, from_version_id, to_version_id,
    change_type, change_summary, change_by, change_reason
) VALUES (
    'PURCHASE_001', 1, 2, @rule_v1_id, @rule_v2_id,
    'UPDATE', '新增金额范围限制条件', 1, '细化采购审批规则'
);


-- 示例3：带生效时间的规则（精确到时分秒）
INSERT INTO approval_rule_master (
    rule_code, rule_name, approval_type, rule_group, match_mode, priority,
    version, version_status,
    effective_start_time, effective_end_time,
    is_active, description, created_by
) VALUES (
    'URGENT_PURCHASE', '紧急采购特殊规则', '采购', 'URGENT', 'GROUP', 50,
    1, 'ACTIVE',
    '2024-12-25 00:00:00', '2024-12-31 23:59:59',
    1, '年底紧急采购特殊审批流程', 1
);

SET @urgent_rule_id = LAST_INSERT_ID();

INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value, value_type)
VALUES (@urgent_rule_id, 1, 'is_urgent', '=', 'true', 'BOOLEAN');

INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, approver_ids, approval_strategy)
VALUES (@urgent_rule_id, 1, 'SPECIFIC', '9999', 'ALL');


-- 示例4：周期性规则（每年生效）
INSERT INTO approval_rule_master (
    rule_code, rule_name, approval_type, match_mode, priority,
    version, version_status,
    effective_start_date, effective_end_date,
    is_active, description, created_by
) VALUES (
    'ANNUAL_BUDGET', '年度预算审批', '预算', 'FIRST', 10,
    1, 'ACTIVE',
    '2024-01-01', '2024-12-31',
    1, '每年1月的预算审批（需要每年更新版本）', 1
);


-- ============================================
-- 常用查询SQL - 支持版本和时间维度
-- ============================================

-- 查询1：获取当前生效的规则（考虑版本状态和时间范围）
SELECT * FROM approval_rule_master
WHERE approval_type = '采购'
  AND version_status = 'ACTIVE'
  AND is_active = 1
  AND (effective_start_date IS NULL OR effective_start_date <= CURDATE())
  AND (effective_end_date IS NULL OR effective_end_date >= CURDATE())
ORDER BY priority DESC;


-- 查询2：获取某个规则的所有版本
SELECT 
    id,
    rule_code,
    rule_name,
    version,
    version_status,
    effective_start_date,
    effective_end_date,
    created_time,
    published_time,
    created_by,
    change_log
FROM approval_rule_master
WHERE rule_code = 'PURCHASE_001'
ORDER BY version DESC;


-- 查询3：获取规则的最新版本
SELECT * FROM approval_rule_master
WHERE rule_code = 'PURCHASE_001'
ORDER BY version DESC
LIMIT 1;


-- 查询4：获取规则的当前生效版本
SELECT * FROM approval_rule_master
WHERE rule_code = 'PURCHASE_001'
  AND version_status = 'ACTIVE'
  AND (effective_start_date IS NULL OR effective_start_date <= CURDATE())
  AND (effective_end_date IS NULL OR effective_end_date >= CURDATE())
ORDER BY version DESC
LIMIT 1;


-- 查询5：获取即将生效的规则（未来7天内）
SELECT * FROM approval_rule_master
WHERE version_status = 'ACTIVE'
  AND effective_start_date BETWEEN CURDATE() AND DATE_ADD(CURDATE(), INTERVAL 7 DAY)
ORDER BY effective_start_date;


-- 查询6：获取即将失效的规则（未来7天内）
SELECT * FROM approval_rule_master
WHERE version_status = 'ACTIVE'
  AND effective_end_date BETWEEN CURDATE() AND DATE_ADD(CURDATE(), INTERVAL 7 DAY)
ORDER BY effective_end_date;


-- 查询7：查看规则版本变更历史
SELECT 
    h.change_type,
    h.from_version,
    h.to_version,
    h.change_summary,
    h.change_reason,
    h.change_by,
    h.change_time,
    m.rule_name,
    m.version_status
FROM approval_rule_version_history h
INNER JOIN approval_rule_master m ON h.to_version_id = m.id
WHERE h.rule_code = 'PURCHASE_001'
ORDER BY h.change_time DESC;


-- 查询8：获取指定时间点生效的规则（时间旅行查询）
SELECT * FROM approval_rule_master
WHERE approval_type = '采购'
  AND version_status = 'ACTIVE'
  AND (effective_start_date IS NULL OR effective_start_date <= '2024-06-01')
  AND (effective_end_date IS NULL OR effective_end_date >= '2024-06-01')
ORDER BY priority DESC;


-- 查询9：比较两个版本的差异
SELECT 
    v1.version AS '版本1',
    v2.version AS '版本2',
    v1.priority AS '版本1优先级',
    v2.priority AS '版本2优先级',
    v1.effective_start_date AS '版本1生效日期',
    v2.effective_start_date AS '版本2生效日期',
    v2.change_log AS '版本2变更说明'
FROM approval_rule_master v1
CROSS JOIN approval_rule_master v2
WHERE v1.rule_code = 'PURCHASE_001' AND v1.version = 1
  AND v2.rule_code = 'PURCHASE_001' AND v2.version = 2;


-- 查询10：统计各状态的规则版本数量
SELECT 
    approval_type AS '审批类型',
    version_status AS '版本状态',
    COUNT(*) AS '数量'
FROM approval_rule_master
GROUP BY approval_type, version_status
ORDER BY approval_type, version_status;


-- ============================================
-- 存储过程：自动切换规则版本
-- ============================================

DELIMITER //

-- 每日定时任务：激活到期的规则，失效过期的规则
CREATE PROCEDURE sp_switch_rule_versions()
BEGIN
    -- 1. 激活今天生效的规则
    UPDATE approval_rule_master
    SET version_status = 'ACTIVE',
        published_time = NOW(),
        published_by = 0  -- 系统自动发布
    WHERE version_status = 'DRAFT'
      AND effective_start_date = CURDATE()
      AND is_active = 1;
    
    -- 2. 使今天到期的规则失效
    UPDATE approval_rule_master
    SET version_status = 'EXPIRED'
    WHERE version_status = 'ACTIVE'
      AND effective_end_date = CURDATE();
    
    -- 3. 记录自动切换日志
    INSERT INTO approval_rule_version_history (
        rule_code, from_version, to_version, from_version_id, to_version_id,
        change_type, change_summary, change_by, change_reason, change_time
    )
    SELECT 
        rule_code, version, version, id, id,
        'PUBLISH', '系统自动激活', 0, '到达生效日期', NOW()
    FROM approval_rule_master
    WHERE version_status = 'ACTIVE'
      AND effective_start_date = CURDATE();
END //

DELIMITER ;


-- ============================================
-- 视图：简化常用查询
-- ============================================

-- 视图1：当前生效的所有规则
CREATE OR REPLACE VIEW v_active_rules AS
SELECT 
    m.*,
    COUNT(DISTINCT c.id) AS condition_count,
    COUNT(DISTINCT a.id) AS approver_count
FROM approval_rule_master m
LEFT JOIN approval_rule_conditions c ON m.id = c.rule_id
LEFT JOIN approval_rule_approvers a ON m.id = a.rule_id
WHERE m.version_status = 'ACTIVE'
  AND m.is_active = 1
  AND (m.effective_start_date IS NULL OR m.effective_start_date <= CURDATE())
  AND (m.effective_end_date IS NULL OR m.effective_end_date >= CURDATE())
  AND (m.effective_start_time IS NULL OR m.effective_start_time <= NOW())
  AND (m.effective_end_time IS NULL OR m.effective_end_time >= NOW())
GROUP BY m.id;


-- 视图2：规则版本概览
CREATE OR REPLACE VIEW v_rule_versions AS
SELECT 
    rule_code,
    rule_name,
    approval_type,
    COUNT(*) AS total_versions,
    MAX(version) AS latest_version,
    SUM(CASE WHEN version_status = 'ACTIVE' THEN 1 ELSE 0 END) AS active_versions,
    SUM(CASE WHEN version_status = 'DRAFT' THEN 1 ELSE 0 END) AS draft_versions,
    MAX(CASE WHEN version_status = 'ACTIVE' THEN version END) AS current_active_version
FROM approval_rule_master
GROUP BY rule_code, rule_name, approval_type;


-- ============================================
-- 示例：创建规则快照
-- ============================================

-- 为审批单创建规则快照
INSERT INTO approval_rule_snapshots (rule_id, rule_code, version, snapshot_data, snapshot_reason)
SELECT 
    m.id,
    m.rule_code,
    m.version,
    JSON_OBJECT(
        'master', JSON_OBJECT(
            'rule_name', m.rule_name,
            'approval_type', m.approval_type,
            'priority', m.priority,
            'version', m.version
        ),
        'conditions', (
            SELECT JSON_ARRAYAGG(JSON_OBJECT(
                'field_name', field_name,
                'operator', operator,
                'field_value', field_value
            ))
            FROM approval_rule_conditions
            WHERE rule_id = m.id
        ),
        'approvers', (
            SELECT JSON_ARRAYAGG(JSON_OBJECT(
                'sequence', sequence,
                'approver_type', approver_type,
                'level_count', level_count
            ))
            FROM approval_rule_approvers
            WHERE rule_id = m.id
        )
    ),
    'APPROVAL_USE'
FROM approval_rule_master m
WHERE m.id = @rule_v1_id;
