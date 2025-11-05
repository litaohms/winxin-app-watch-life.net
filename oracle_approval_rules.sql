-- ============================================
-- 审批规则表 - Oracle版本
-- 适配Oracle数据库，包含版本控制和时间维度
-- ============================================

-- 创建序列
CREATE SEQUENCE seq_approval_rule_master START WITH 1 INCREMENT BY 1 NOCACHE;
CREATE SEQUENCE seq_approval_rule_condition START WITH 1 INCREMENT BY 1 NOCACHE;
CREATE SEQUENCE seq_approval_rule_approver START WITH 1 INCREMENT BY 1 NOCACHE;
CREATE SEQUENCE seq_approval_version_history START WITH 1 INCREMENT BY 1 NOCACHE;
CREATE SEQUENCE seq_approval_rule_snapshot START WITH 1 INCREMENT BY 1 NOCACHE;

-- 主表：审批规则主表
CREATE TABLE approval_rule_master (
    id NUMBER(20) PRIMARY KEY,
    rule_code VARCHAR2(50) NOT NULL,
    rule_name VARCHAR2(100) NOT NULL,
    approval_type VARCHAR2(50) NOT NULL,
    rule_group VARCHAR2(50),
    match_mode VARCHAR2(20) DEFAULT 'FIRST',
    priority NUMBER(10) DEFAULT 0,
    
    -- 版本控制
    version NUMBER(10) DEFAULT 1,
    parent_version_id NUMBER(20),
    version_status VARCHAR2(20) DEFAULT 'DRAFT',
    change_log CLOB,
    
    -- 时间维度
    effective_start_date DATE,
    effective_end_date DATE,
    effective_start_time TIMESTAMP,
    effective_end_time TIMESTAMP,
    
    is_active NUMBER(1) DEFAULT 1,
    description VARCHAR2(500),
    
    -- 审计字段
    created_by NUMBER(20),
    created_time TIMESTAMP DEFAULT SYSTIMESTAMP,
    updated_by NUMBER(20),
    updated_time TIMESTAMP DEFAULT SYSTIMESTAMP,
    published_by NUMBER(20),
    published_time TIMESTAMP,
    
    CONSTRAINT uk_rule_version UNIQUE (rule_code, version)
);

-- 创建索引
CREATE INDEX idx_arm_rule_code ON approval_rule_master(rule_code);
CREATE INDEX idx_arm_approval_type ON approval_rule_master(approval_type);
CREATE INDEX idx_arm_rule_group ON approval_rule_master(rule_group);
CREATE INDEX idx_arm_version_status ON approval_rule_master(version_status);
CREATE INDEX idx_arm_effective_date ON approval_rule_master(effective_start_date, effective_end_date);
CREATE INDEX idx_arm_active_priority ON approval_rule_master(is_active, priority DESC);

-- 创建注释
COMMENT ON TABLE approval_rule_master IS '审批规则主表';
COMMENT ON COLUMN approval_rule_master.version_status IS 'DRAFT草稿/ACTIVE生效/EXPIRED失效/ARCHIVED归档';


-- 条件配置表
CREATE TABLE approval_rule_conditions (
    id NUMBER(20) PRIMARY KEY,
    rule_id NUMBER(20) NOT NULL,
    condition_seq NUMBER(10) NOT NULL,
    field_name VARCHAR2(50) NOT NULL,
    operator VARCHAR2(20) NOT NULL,
    field_value VARCHAR2(500),
    field_value_min VARCHAR2(100),
    field_value_max VARCHAR2(100),
    value_type VARCHAR2(20) DEFAULT 'STRING',
    logic_operator VARCHAR2(10) DEFAULT 'AND',
    condition_group NUMBER(10) DEFAULT 1,
    
    CONSTRAINT fk_arc_rule_id FOREIGN KEY (rule_id) 
        REFERENCES approval_rule_master(id) ON DELETE CASCADE
);

CREATE INDEX idx_arc_rule_id ON approval_rule_conditions(rule_id);
CREATE INDEX idx_arc_field_name ON approval_rule_conditions(field_name);

COMMENT ON TABLE approval_rule_conditions IS '审批规则条件表';


-- 审批人配置表
CREATE TABLE approval_rule_approvers (
    id NUMBER(20) PRIMARY KEY,
    rule_id NUMBER(20) NOT NULL,
    sequence NUMBER(10) NOT NULL,
    approver_type VARCHAR2(20) NOT NULL,
    level_count NUMBER(10),
    approver_ids VARCHAR2(500),
    role_id NUMBER(20),
    dynamic_rule VARCHAR2(200),
    approval_strategy VARCHAR2(20) DEFAULT 'ALL',
    is_required NUMBER(1) DEFAULT 1,
    
    CONSTRAINT fk_ara_rule_id FOREIGN KEY (rule_id) 
        REFERENCES approval_rule_master(id) ON DELETE CASCADE
);

CREATE INDEX idx_ara_rule_id ON approval_rule_approvers(rule_id);

COMMENT ON TABLE approval_rule_approvers IS '审批人配置表';


-- 版本变更历史表
CREATE TABLE approval_rule_version_history (
    id NUMBER(20) PRIMARY KEY,
    rule_code VARCHAR2(50) NOT NULL,
    from_version NUMBER(10),
    to_version NUMBER(10) NOT NULL,
    from_version_id NUMBER(20),
    to_version_id NUMBER(20) NOT NULL,
    change_type VARCHAR2(20) NOT NULL,
    change_summary VARCHAR2(500),
    change_details CLOB,
    change_reason VARCHAR2(500),
    change_by NUMBER(20),
    change_time TIMESTAMP DEFAULT SYSTIMESTAMP
);

CREATE INDEX idx_arvh_rule_code ON approval_rule_version_history(rule_code);
CREATE INDEX idx_arvh_change_time ON approval_rule_version_history(change_time);

COMMENT ON TABLE approval_rule_version_history IS '版本变更历史表';


-- 规则快照表
CREATE TABLE approval_rule_snapshots (
    id NUMBER(20) PRIMARY KEY,
    rule_id NUMBER(20) NOT NULL,
    rule_code VARCHAR2(50) NOT NULL,
    version NUMBER(10) NOT NULL,
    snapshot_data CLOB NOT NULL,
    snapshot_time TIMESTAMP DEFAULT SYSTIMESTAMP,
    snapshot_reason VARCHAR2(100)
);

CREATE INDEX idx_ars_rule_id ON approval_rule_snapshots(rule_id);
CREATE INDEX idx_ars_rule_version ON approval_rule_snapshots(rule_code, version);

COMMENT ON TABLE approval_rule_snapshots IS '规则快照表';


-- ============================================
-- 触发器：自动设置ID
-- ============================================

CREATE OR REPLACE TRIGGER trg_arm_id
BEFORE INSERT ON approval_rule_master
FOR EACH ROW
BEGIN
    IF :NEW.id IS NULL THEN
        SELECT seq_approval_rule_master.NEXTVAL INTO :NEW.id FROM dual;
    END IF;
    :NEW.updated_time := SYSTIMESTAMP;
END;
/

CREATE OR REPLACE TRIGGER trg_arm_update
BEFORE UPDATE ON approval_rule_master
FOR EACH ROW
BEGIN
    :NEW.updated_time := SYSTIMESTAMP;
END;
/

CREATE OR REPLACE TRIGGER trg_arc_id
BEFORE INSERT ON approval_rule_conditions
FOR EACH ROW
BEGIN
    IF :NEW.id IS NULL THEN
        SELECT seq_approval_rule_condition.NEXTVAL INTO :NEW.id FROM dual;
    END IF;
END;
/

CREATE OR REPLACE TRIGGER trg_ara_id
BEFORE INSERT ON approval_rule_approvers
FOR EACH ROW
BEGIN
    IF :NEW.id IS NULL THEN
        SELECT seq_approval_rule_approver.NEXTVAL INTO :NEW.id FROM dual;
    END IF;
END;
/

CREATE OR REPLACE TRIGGER trg_arvh_id
BEFORE INSERT ON approval_rule_version_history
FOR EACH ROW
BEGIN
    IF :NEW.id IS NULL THEN
        SELECT seq_approval_version_history.NEXTVAL INTO :NEW.id FROM dual;
    END IF;
END;
/

CREATE OR REPLACE TRIGGER trg_ars_id
BEFORE INSERT ON approval_rule_snapshots
FOR EACH ROW
BEGIN
    IF :NEW.id IS NULL THEN
        SELECT seq_approval_rule_snapshot.NEXTVAL INTO :NEW.id FROM dual;
    END IF;
END;
/


-- ============================================
-- 插入示例数据
-- ============================================

-- 示例1：采购规则 - 版本1
INSERT INTO approval_rule_master (
    rule_code, rule_name, approval_type, rule_group, match_mode, priority,
    version, version_status, effective_start_date, effective_end_date,
    is_active, description, created_by, published_by, published_time
) VALUES (
    'PURCHASE_001', '采购-部门主管', '采购', 'PURCHASE_MULTI', 'GROUP', 10,
    1, 'ACTIVE', TO_DATE('2024-01-01', 'YYYY-MM-DD'), TO_DATE('2025-12-31', 'YYYY-MM-DD'),
    1, '所有采购需要部门主管审批', 1, 1, SYSTIMESTAMP
);

-- 获取刚插入的ID（Oracle方式）
DECLARE
    v_rule_id NUMBER;
BEGIN
    SELECT id INTO v_rule_id FROM approval_rule_master WHERE rule_code = 'PURCHASE_001' AND version = 1;
    
    -- 插入条件
    INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value, value_type)
    VALUES (v_rule_id, 1, 'approval_type', '=', '采购', 'STRING');
    
    -- 插入审批人
    INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, level_count, approval_strategy)
    VALUES (v_rule_id, 1, 'LEVEL_UP', 1, 'ALL');
    
    COMMIT;
END;
/


-- 示例2：报销规则 - 带金额条件
INSERT INTO approval_rule_master (
    rule_code, rule_name, approval_type, rule_group, match_mode, priority,
    version, version_status, effective_start_date, effective_end_date,
    is_active, description, created_by
) VALUES (
    'REIMB_001', '报销-财务审核', '报销', 'REIMB_MULTI', 'GROUP', 20,
    1, 'ACTIVE', TO_DATE('2024-01-01', 'YYYY-MM-DD'), TO_DATE('2025-12-31', 'YYYY-MM-DD'),
    1, '报销金额>=5000需要财务审核', 1
);

DECLARE
    v_rule_id NUMBER;
BEGIN
    SELECT id INTO v_rule_id FROM approval_rule_master WHERE rule_code = 'REIMB_001' AND version = 1;
    
    INSERT INTO approval_rule_conditions (rule_id, condition_seq, field_name, operator, field_value_min, value_type)
    VALUES (v_rule_id, 1, 'amount', '>=', '5000', 'NUMBER');
    
    INSERT INTO approval_rule_approvers (rule_id, sequence, approver_type, role_id, approval_strategy)
    VALUES (v_rule_id, 1, 'ROLE', 1001, 'ALL');
    
    COMMIT;
END;
/


-- ============================================
-- 常用查询SQL（Oracle版本）
-- ============================================

-- 查询1：获取当前生效的规则
SELECT * FROM approval_rule_master
WHERE approval_type = '采购'
  AND version_status = 'ACTIVE'
  AND is_active = 1
  AND (effective_start_date IS NULL OR effective_start_date <= TRUNC(SYSDATE))
  AND (effective_end_date IS NULL OR effective_end_date >= TRUNC(SYSDATE))
ORDER BY priority DESC;


-- 查询2：获取规则的所有版本（使用分页）
SELECT * FROM (
    SELECT a.*, ROWNUM rnum FROM (
        SELECT * FROM approval_rule_master
        WHERE rule_code = 'PURCHASE_001'
        ORDER BY version DESC
    ) a WHERE ROWNUM <= 20
) WHERE rnum > 0;


-- 查询3：获取即将生效的规则（未来7天）
SELECT * FROM approval_rule_master
WHERE version_status = 'ACTIVE'
  AND effective_start_date BETWEEN TRUNC(SYSDATE) AND TRUNC(SYSDATE) + 7
ORDER BY effective_start_date;


-- ============================================
-- 存储过程：自动切换规则版本
-- ============================================

CREATE OR REPLACE PROCEDURE sp_switch_rule_versions IS
    v_count NUMBER;
BEGIN
    -- 1. 激活今天生效的规则
    UPDATE approval_rule_master
    SET version_status = 'ACTIVE',
        published_time = SYSTIMESTAMP,
        published_by = 0
    WHERE version_status = 'DRAFT'
      AND TRUNC(effective_start_date) = TRUNC(SYSDATE)
      AND is_active = 1;
    
    v_count := SQL%ROWCOUNT;
    DBMS_OUTPUT.PUT_LINE('激活规则数: ' || v_count);
    
    -- 2. 使今天到期的规则失效
    UPDATE approval_rule_master
    SET version_status = 'EXPIRED'
    WHERE version_status = 'ACTIVE'
      AND TRUNC(effective_end_date) = TRUNC(SYSDATE);
    
    v_count := SQL%ROWCOUNT;
    DBMS_OUTPUT.PUT_LINE('失效规则数: ' || v_count);
    
    COMMIT;
    
EXCEPTION
    WHEN OTHERS THEN
        ROLLBACK;
        DBMS_OUTPUT.PUT_LINE('错误: ' || SQLERRM);
        RAISE;
END;
/


-- ============================================
-- 视图：当前生效的规则
-- ============================================

CREATE OR REPLACE VIEW v_active_rules AS
SELECT 
    m.*,
    (SELECT COUNT(*) FROM approval_rule_conditions WHERE rule_id = m.id) AS condition_count,
    (SELECT COUNT(*) FROM approval_rule_approvers WHERE rule_id = m.id) AS approver_count
FROM approval_rule_master m
WHERE m.version_status = 'ACTIVE'
  AND m.is_active = 1
  AND (m.effective_start_date IS NULL OR m.effective_start_date <= TRUNC(SYSDATE))
  AND (m.effective_end_date IS NULL OR m.effective_end_date >= TRUNC(SYSDATE))
  AND (m.effective_start_time IS NULL OR m.effective_start_time <= SYSTIMESTAMP)
  AND (m.effective_end_time IS NULL OR m.effective_end_time >= SYSTIMESTAMP);


-- 视图：规则版本概览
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
-- 性能优化：物化视图（可选）
-- ============================================

-- 创建物化视图，每小时刷新一次
CREATE MATERIALIZED VIEW mv_active_rules
BUILD IMMEDIATE
REFRESH COMPLETE ON DEMAND
START WITH SYSDATE NEXT SYSDATE + 1/24  -- 每小时刷新
AS
SELECT * FROM v_active_rules;

-- 创建物化视图日志（支持快速刷新）
CREATE MATERIALIZED VIEW LOG ON approval_rule_master
WITH ROWID, SEQUENCE (id, rule_code, version_status, is_active, effective_start_date, effective_end_date)
INCLUDING NEW VALUES;


-- ============================================
-- 授权（根据实际用户调整）
-- ============================================

-- GRANT SELECT, INSERT, UPDATE, DELETE ON approval_rule_master TO approval_user;
-- GRANT SELECT, INSERT, UPDATE, DELETE ON approval_rule_conditions TO approval_user;
-- GRANT SELECT, INSERT, UPDATE, DELETE ON approval_rule_approvers TO approval_user;
-- GRANT SELECT ON v_active_rules TO approval_user;
-- GRANT EXECUTE ON sp_switch_rule_versions TO approval_user;


-- ============================================
-- 性能监控SQL
-- ============================================

-- 查看表统计信息
-- SELECT table_name, num_rows, blocks, avg_row_len 
-- FROM user_tables 
-- WHERE table_name LIKE 'APPROVAL_RULE%';

-- 查看索引使用情况
-- SELECT index_name, table_name, uniqueness, status
-- FROM user_indexes
-- WHERE table_name LIKE 'APPROVAL_RULE%';
