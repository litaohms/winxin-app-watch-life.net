# 审批规则版本控制和时间维度使用指南

## 🎯 功能概述

本指南介绍审批规则系统的**版本控制**和**时间维度**功能，这些是企业级审批系统的核心特性。

### 核心特性

#### 1. 版本控制 📌
- ✅ **多版本管理**：同一规则可以有多个版本
- ✅ **版本状态**：DRAFT(草稿)、ACTIVE(生效)、EXPIRED(已失效)、ARCHIVED(已归档)
- ✅ **版本追溯**：记录父版本，可追溯历史
- ✅ **变更日志**：每个版本记录变更内容
- ✅ **版本回滚**：可回滚到历史版本
- ✅ **版本比较**：对比两个版本的差异

#### 2. 时间维度 📅
- ✅ **生效日期**：规则在指定日期范围内生效
- ✅ **精确时间**：支持精确到时分秒的生效时间
- ✅ **定时发布**：规则可以定时自动生效
- ✅ **自动失效**：规则到期自动失效
- ✅ **时间旅行查询**：查询任意历史时间点的规则配置

#### 3. 规则快照 📸
- ✅ **审批单关联**：审批单创建时保存规则快照
- ✅ **规则不变性**：即使规则变更，历史审批单的规则保持不变
- ✅ **审计追溯**：可以查看审批单当时使用的规则版本

## 📊 数据库表结构

### 1. 主表新增字段

```sql
-- 版本控制字段
version INT DEFAULT 1                   -- 版本号
parent_version_id BIGINT                -- 父版本ID
version_status VARCHAR(20)              -- 版本状态
change_log TEXT                         -- 变更日志

-- 时间维度字段
effective_start_date DATE               -- 生效开始日期
effective_end_date DATE                 -- 生效结束日期
effective_start_time DATETIME           -- 生效开始时间（精确）
effective_end_time DATETIME             -- 生效结束时间（精确）

-- 发布信息
published_by BIGINT                     -- 发布人
published_time DATETIME                 -- 发布时间
```

### 2. 新增表

#### approval_rule_version_history - 版本变更历史表
记录每次版本变更的详细信息。

#### approval_rule_snapshots - 规则快照表
保存审批单使用的规则快照。

## 🚀 快速开始

### Step 1: 更新数据库

```bash
# 执行V3版本的SQL脚本
mysql -u root -p your_database < approval_rules_v3_versioned.sql
```

### Step 2: 理解版本状态流转

```
创建规则
   ↓
[DRAFT 草稿] ──发布──→ [ACTIVE 生效] ──到期──→ [EXPIRED 失效] ──归档──→ [ARCHIVED 已归档]
   ↑                        ↓
   └────────回滚────────────┘
```

### Step 3: 基本操作示例

#### 3.1 创建新版本

```bash
POST /api/approval/rules/versions/create
Content-Type: application/json

{
  "sourceRuleId": 1,
  "changeLog": "增加金额范围限制条件"
}
```

**场景**：基于现有规则创建新版本，用于规则升级。

**响应**：
```json
{
  "code": 200,
  "message": "新版本创建成功",
  "data": 2  // 新版本ID
}
```

#### 3.2 发布版本

```bash
POST /api/approval/rules/versions/2/publish
Content-Type: application/json

{
  "effectiveStartDate": "2025-01-01",
  "effectiveEndDate": "2025-12-31"
}
```

**场景**：将草稿版本发布为生效状态，并设置生效时间。

**重要说明**：
- 如果生效日期是今天或过去，规则立即生效
- 如果是未来日期，规则等到那天自动生效
- 发布时会自动使同一规则的旧版本失效

#### 3.3 查看所有版本

```bash
GET /api/approval/rules/versions/PURCHASE_001
```

**响应**：
```json
{
  "code": 200,
  "data": [
    {
      "id": 2,
      "ruleCode": "PURCHASE_001",
      "version": 2,
      "versionStatus": "ACTIVE",
      "changeLog": "增加金额范围限制",
      "effectiveStartDate": "2025-01-01",
      "effectiveEndDate": "2025-12-31",
      "isCurrent": true,
      "publishedTime": "2024-12-25 10:00:00"
    },
    {
      "id": 1,
      "ruleCode": "PURCHASE_001",
      "version": 1,
      "versionStatus": "EXPIRED",
      "effectiveStartDate": "2024-01-01",
      "effectiveEndDate": "2024-12-31",
      "isCurrent": false
    }
  ]
}
```

## 💡 典型使用场景

### 场景1：规则升级（保持历史审批单不变）

**需求**：2025年1月1日起，采购审批规则需要调整，但不影响2024年的审批单。

**操作步骤**：

1. **创建新版本**
```bash
POST /api/approval/rules/versions/create
{
  "sourceRuleId": 1,
  "changeLog": "2025年新规则：增加金额限制"
}
```

2. **编辑新版本**
```bash
PUT /api/approval/rules/2
{
  "ruleMaster": { ... },
  "conditions": [ ... ],  // 修改条件
  "approvers": [ ... ]
}
```

3. **发布新版本**
```bash
POST /api/approval/rules/versions/2/publish
{
  "effectiveStartDate": "2025-01-01",
  "effectiveEndDate": "2025-12-31"
}
```

4. **结果**：
- 2024年的审批单：使用版本1的快照，规则不变
- 2025年1月1日后的审批单：使用版本2
- 2024年12月31日，版本1自动失效

### 场景2：临时规则（年底紧急审批流程）

**需求**：12月25日-31日期间，采购审批走特殊流程。

**操作步骤**：

```sql
-- 创建临时规则，设置精确的生效时间
INSERT INTO approval_rule_master (
    rule_code, rule_name, approval_type, version,
    version_status,
    effective_start_time, effective_end_time,
    is_active, description
) VALUES (
    'URGENT_PURCHASE', '年底紧急采购', '采购', 1,
    'ACTIVE',
    '2024-12-25 00:00:00', '2024-12-31 23:59:59',
    1, '年底紧急采购特殊流程'
);
```

**特点**：
- 使用 `effective_start_time` 和 `effective_end_time` 精确控制
- 12月25日0点自动生效
- 12月31日23:59:59自动失效

### 场景3：规则回滚

**需求**：新规则发布后发现问题，需要紧急回滚。

**操作步骤**：

```bash
POST /api/approval/rules/versions/rollback
{
  "ruleCode": "PURCHASE_001",
  "targetVersion": 1
}
```

**执行过程**：
1. 系统基于版本1创建新版本（版本3）
2. 新版本3立即发布并生效
3. 版本2自动失效
4. 记录回滚操作到历史

**注意**：回滚不是简单的恢复，而是创建新版本，保留完整的历史记录。

### 场景4：版本比较

**需求**：查看版本2相比版本1做了哪些修改。

```bash
GET /api/approval/rules/versions/compare?version1Id=1&version2Id=2
```

**响应**：
```json
{
  "code": 200,
  "data": {
    "version1": { ... },
    "version2": { ... },
    "masterDiffs": [
      "优先级: 10 → 20",
      "匹配模式: FIRST → GROUP"
    ],
    "conditionDiffs": [
      "条件数量: 1 → 2",
      "新增条件: amount BETWEEN 0-10000"
    ],
    "approverDiffs": [
      "审批人数量: 1 → 2",
      "新增审批人: 财务总监"
    ]
  }
}
```

### 场景5：时间旅行查询

**需求**：查询2024年6月1日那天，采购审批使用的是哪些规则。

```bash
GET /api/approval/rules/versions/time-travel?approvalType=采购&targetDate=2024-06-01
```

**应用场景**：
- 审计追溯
- 历史数据分析
- 规则变更影响分析

### 场景6：审批单创建快照

**需求**：创建审批单时，保存当前规则的完整快照。

```java
// 在创建审批单时
public Long createApproval(ApprovalRequest request) {
    // 1. 获取当前生效的规则
    List<MatchedRule> rules = ruleEngine.matchRules(
        request.getApprovalType(),
        request.getContext()
    );
    
    // 2. 为每条匹配的规则创建快照
    List<Long> snapshotIds = new ArrayList<>();
    for (MatchedRule rule : rules) {
        Long snapshotId = versionService.createRuleSnapshot(
            rule.getRule().getId(),
            "APPROVAL_USE"
        );
        snapshotIds.add(snapshotId);
    }
    
    // 3. 创建审批单，关联快照ID
    Approval approval = new Approval();
    approval.setRuleSnapshotIds(snapshotIds);
    approval.setApprovalData(request.getData());
    
    return approvalMapper.insert(approval);
}
```

**重要性**：
- ✅ 保证规则不变性：即使规则修改，历史审批单的规则不会改变
- ✅ 审计追溯：可以准确还原审批单创建时的规则
- ✅ 合规性：满足审计要求

## 📋 API接口完整列表

### 版本管理

| 接口 | 方法 | 说明 |
|------|------|------|
| `/versions/{ruleCode}` | GET | 获取规则的所有版本 |
| `/versions/create` | POST | 创建新版本 |
| `/versions/{ruleId}/publish` | POST | 发布版本 |
| `/versions/{ruleId}/expire` | POST | 使版本失效 |
| `/versions/rollback` | POST | 回滚到指定版本 |
| `/versions/{ruleCode}/history` | GET | 获取版本变更历史 |
| `/versions/compare` | GET | 比较两个版本的差异 |

### 快照管理

| 接口 | 方法 | 说明 |
|------|------|------|
| `/versions/{ruleId}/snapshot` | POST | 创建规则快照 |
| `/versions/snapshot/{snapshotId}` | GET | 获取规则快照 |

### 时间维度

| 接口 | 方法 | 说明 |
|------|------|------|
| `/versions/time-travel` | GET | 时间旅行查询 |
| `/versions/upcoming` | GET | 获取即将生效的规则 |
| `/versions/expiring` | GET | 获取即将失效的规则 |

### 批量操作

| 接口 | 方法 | 说明 |
|------|------|------|
| `/versions/batch-publish` | POST | 批量发布版本 |
| `/versions/archive` | POST | 归档旧版本 |
| `/versions/{ruleId}/clone` | POST | 克隆版本到其他审批类型 |

## 🔧 高级功能

### 1. 定时任务 - 自动切换版本

**数据库存储过程**：
```sql
CALL sp_switch_rule_versions();
```

**功能**：
- 自动激活到期的规则
- 自动失效过期的规则

**建议**：
- 使用Linux crontab每天凌晨执行
- 或使用Spring的@Scheduled注解

**Spring实现**：
```java
@Scheduled(cron = "0 0 0 * * ?")  // 每天0点执行
public void autoSwitchVersions() {
    jdbcTemplate.execute("CALL sp_switch_rule_versions()");
}
```

### 2. 发布预览

**需求**：发布前查看会影响哪些规则。

```bash
GET /api/approval/rules/versions/2/publish-preview
```

**响应**：
```json
{
  "ruleToPublish": { ... },
  "affectedRules": [
    {
      "id": 1,
      "version": 1,
      "status": "ACTIVE",
      "willBeExpired": true
    }
  ],
  "warnings": [
    "版本1将被自动失效",
    "当前有3个审批单正在使用版本1"
  ]
}
```

### 3. 批量发布

**需求**：同时发布多个规则版本。

```bash
POST /api/approval/rules/versions/batch-publish
[
  {
    "ruleId": 2,
    "effectiveStartDate": "2025-01-01",
    "effectiveEndDate": "2025-12-31"
  },
  {
    "ruleId": 4,
    "effectiveStartDate": "2025-01-01",
    "effectiveEndDate": "2025-12-31"
  }
]
```

### 4. 版本克隆

**需求**：将"采购"的规则复制到"合同"审批。

```bash
POST /api/approval/rules/versions/1/clone
{
  "newApprovalType": "合同",
  "newRuleCode": "CONTRACT_001",
  "newRuleName": "合同审批规则"
}
```

## 📊 视图和统计

### 1. 当前生效规则视图

```sql
SELECT * FROM v_active_rules;
```

自动过滤：
- 状态为ACTIVE
- 在生效日期范围内
- 在生效时间范围内

### 2. 规则版本概览视图

```sql
SELECT * FROM v_rule_versions;
```

显示：
- 每个规则的总版本数
- 当前生效版本
- 草稿版本数量

### 3. 版本统计

```bash
GET /api/approval/rules/versions/statistics
```

**响应**：
```json
{
  "totalVersions": 15,
  "activeVersions": 8,
  "draftVersions": 3,
  "expiredVersions": 3,
  "archivedVersions": 1,
  "versionsByType": [
    {
      "approvalType": "采购",
      "totalVersions": 5,
      "activeVersions": 2
    }
  ]
}
```

## 🎯 最佳实践

### 1. 版本命名规范

```
版本号规则：主版本.次版本.修订号
例如：1.0.0 → 1.1.0 → 2.0.0

变更日志格式：
[类型] 变更内容
类型：新增(feat)、修复(fix)、优化(opt)、重构(refactor)

示例：
"[feat] 新增金额范围限制条件"
"[fix] 修复审批人配置错误"
"[opt] 优化规则匹配性能"
```

### 2. 生效时间设置

**推荐**：
- 重要规则变更：提前7-14天发布，设置未来生效日期
- 紧急修复：立即生效
- 季度/年度规则：在季度/年初的第一天生效

**示例**：
```java
// 下个季度生效
LocalDate nextQuarter = LocalDate.now()
    .plusMonths(3)
    .withDayOfMonth(1);

publishVersion(ruleId, nextQuarter, nextQuarter.plusMonths(3).minusDays(1));
```

### 3. 审批单快照创建时机

**必须创建快照的场景**：
- ✅ 创建审批单时
- ✅ 审批流程启动时
- ✅ 规则变更通知已有审批单时

**不需要快照的场景**：
- ❌ 规则测试
- ❌ 规则预览

### 4. 版本归档策略

```java
// 每季度归档一次，归档1年前失效的版本
@Scheduled(cron = "0 0 2 1 */3 *")  // 每季度第一天2点
public void archiveQuarterly() {
    versionService.archiveOldVersions(365);  // 365天前
}
```

### 5. 版本回滚流程

```
发现问题 
  → 评估影响范围
  → 决定回滚目标版本
  → 执行回滚（创建新版本）
  → 立即发布新版本
  → 通知相关人员
  → 分析问题原因
```

## ⚠️ 注意事项

### 1. 版本一致性

- 同一规则的多个版本，`rule_code` 必须相同
- `version` 字段自动递增，不可手动修改
- 已发布的版本不可直接修改，只能创建新版本

### 2. 时间范围

- `effective_start_date` 可以为空，表示从创建时就生效
- `effective_end_date` 可以为空，表示永久有效
- 时间范围不能重叠（同一规则的不同ACTIVE版本）

### 3. 规则快照

- 快照数据是完整的JSON，包含主表、条件、审批人
- 快照不会被删除，即使规则被删除
- 快照数据较大，建议定期归档到冷存储

### 4. 性能考虑

- 查询当前生效规则时，使用视图 `v_active_rules`
- 频繁查询的规则建议缓存（Redis）
- 快照查询较慢，避免实时查询，提前加载

## 📚 相关文档

- [APPROVAL_README.md](APPROVAL_README.md) - 主文档
- [ENHANCEMENT_GUIDE.md](ENHANCEMENT_GUIDE.md) - 完善功能指南
- [APPROVAL_RULE_ENGINE_GUIDE.md](APPROVAL_RULE_ENGINE_GUIDE.md) - 引擎使用指南

## 🎉 总结

通过版本控制和时间维度功能，你的审批规则系统现在具备了：

✅ **完整的版本管理** - 可追溯、可回滚、可比较  
✅ **灵活的时间控制** - 定时生效、自动失效  
✅ **规则不变性保证** - 通过快照机制  
✅ **审计合规性** - 完整的变更历史记录  
✅ **企业级特性** - 满足大型企业的复杂需求  

这是一个**真正的企业级审批规则管理系统**！🚀
