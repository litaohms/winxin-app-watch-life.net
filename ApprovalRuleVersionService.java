package com.example.approval.service;

import com.example.approval.controller.*;
import com.example.approval.entity.*;
import com.example.approval.mapper.ApprovalRuleMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 审批规则版本管理Service
 * 提供版本控制、时间维度管理等功能
 */
@Service
public class ApprovalRuleVersionService {

    @Autowired
    private ApprovalRuleMapper ruleMapper;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 创建新版本（基于现有版本）
     * 
     * @param sourceRuleId 源规则ID
     * @param changeLog 变更日志
     * @return 新版本ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createNewVersion(Long sourceRuleId, String changeLog) {
        // 1. 获取源规则详情
        RuleDetailVO sourceRule = getRuleDetail(sourceRuleId);
        
        // 2. 计算新版本号
        int newVersion = getNextVersion(sourceRule.getRuleCode());
        
        // 3. 创建新版本主表记录
        ApprovalRuleMaster newMaster = new ApprovalRuleMaster();
        copyRuleMasterFields(sourceRule, newMaster);
        newMaster.setVersion(newVersion);
        newMaster.setParentVersionId(sourceRuleId);
        newMaster.setVersionStatus("DRAFT");
        newMaster.setChangeLog(changeLog);
        newMaster.setPublishedBy(null);
        newMaster.setPublishedTime(null);
        
        ruleMapper.insertRuleMaster(newMaster);
        Long newRuleId = newMaster.getId();
        
        // 4. 复制条件
        if (sourceRule.getConditions() != null && !sourceRule.getConditions().isEmpty()) {
            List<ApprovalRuleCondition> newConditions = sourceRule.getConditions().stream()
                .map(c -> {
                    ApprovalRuleCondition newCondition = copyCondition(c);
                    newCondition.setRuleId(newRuleId);
                    return newCondition;
                })
                .collect(Collectors.toList());
            ruleMapper.batchInsertConditions(newConditions);
        }
        
        // 5. 复制审批人
        if (sourceRule.getApprovers() != null && !sourceRule.getApprovers().isEmpty()) {
            List<ApprovalRuleApprover> newApprovers = sourceRule.getApprovers().stream()
                .map(a -> {
                    ApprovalRuleApprover newApprover = copyApprover(a);
                    newApprover.setRuleId(newRuleId);
                    return newApprover;
                })
                .collect(Collectors.toList());
            ruleMapper.batchInsertApprovers(newApprovers);
        }
        
        // 6. 记录版本变更历史
        recordVersionChange(sourceRule.getRuleCode(), 
            sourceRule.getVersion(), newVersion,
            sourceRuleId, newRuleId,
            "UPDATE", changeLog, "创建新版本");
        
        return newRuleId;
    }

    /**
     * 发布规则版本
     * 将草稿状态的规则发布为生效状态
     * 
     * @param ruleId 规则ID
     * @param effectiveStartDate 生效开始日期
     * @param effectiveEndDate 生效结束日期
     */
    @Transactional(rollbackFor = Exception.class)
    public void publishVersion(Long ruleId, LocalDate effectiveStartDate, LocalDate effectiveEndDate) {
        ApprovalRuleMaster rule = ruleMapper.findById(ruleId);
        if (rule == null) {
            throw new RuntimeException("规则不存在");
        }
        
        if (!"DRAFT".equals(rule.getVersionStatus())) {
            throw new RuntimeException("只能发布草稿状态的规则");
        }
        
        // 1. 更新规则状态
        rule.setVersionStatus("ACTIVE");
        rule.setEffectiveStartDate(effectiveStartDate);
        rule.setEffectiveEndDate(effectiveEndDate);
        rule.setPublishedBy(getCurrentUserId());
        rule.setPublishedTime(LocalDateTime.now());
        ruleMapper.updateRuleMaster(rule);
        
        // 2. 如果设置了立即生效，且有旧版本在生效，则使旧版本失效
        if (effectiveStartDate.equals(LocalDate.now()) || effectiveStartDate.isBefore(LocalDate.now())) {
            expireOldVersions(rule.getRuleCode(), ruleId);
        }
        
        // 3. 记录版本变更历史
        recordVersionChange(rule.getRuleCode(), 
            rule.getVersion(), rule.getVersion(),
            ruleId, ruleId,
            "PUBLISH", "发布版本", 
            String.format("发布版本，生效时间：%s - %s", effectiveStartDate, effectiveEndDate));
    }

    /**
     * 使规则版本失效
     */
    @Transactional(rollbackFor = Exception.class)
    public void expireVersion(Long ruleId, String reason) {
        ApprovalRuleMaster rule = ruleMapper.findById(ruleId);
        if (rule == null) {
            throw new RuntimeException("规则不存在");
        }
        
        rule.setVersionStatus("EXPIRED");
        rule.setEffectiveEndDate(LocalDate.now());
        ruleMapper.updateRuleMaster(rule);
        
        recordVersionChange(rule.getRuleCode(), 
            rule.getVersion(), rule.getVersion(),
            ruleId, ruleId,
            "EXPIRE", "使版本失效", reason);
    }

    /**
     * 回滚到指定版本
     * 
     * @param ruleCode 规则编码
     * @param targetVersion 目标版本号
     * @return 新创建的版本ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long rollbackToVersion(String ruleCode, int targetVersion) {
        // 1. 获取目标版本的规则
        ApprovalRuleMaster targetRule = ruleMapper.findByRuleCodeAndVersion(ruleCode, targetVersion);
        if (targetRule == null) {
            throw new RuntimeException("目标版本不存在");
        }
        
        // 2. 创建新版本（基于目标版本）
        String changeLog = String.format("回滚到版本 %d", targetVersion);
        Long newVersionId = createNewVersion(targetRule.getId(), changeLog);
        
        // 3. 获取当前生效的版本
        ApprovalRuleMaster currentActiveRule = ruleMapper.findActiveVersionByRuleCode(ruleCode);
        
        // 4. 记录回滚历史
        recordVersionChange(ruleCode,
            currentActiveRule != null ? currentActiveRule.getVersion() : null,
            getVersion(newVersionId),
            currentActiveRule != null ? currentActiveRule.getId() : null,
            newVersionId,
            "ROLLBACK",
            String.format("回滚到版本 %d", targetVersion),
            "执行版本回滚操作");
        
        return newVersionId;
    }

    /**
     * 获取规则的所有版本
     */
    public List<RuleVersionVO> getRuleVersions(String ruleCode) {
        List<ApprovalRuleMaster> versions = ruleMapper.findAllVersionsByRuleCode(ruleCode);
        
        return versions.stream().map(v -> {
            RuleVersionVO vo = new RuleVersionVO();
            vo.setId(v.getId());
            vo.setRuleCode(v.getRuleCode());
            vo.setRuleName(v.getRuleName());
            vo.setVersion(v.getVersion());
            vo.setVersionStatus(v.getVersionStatus());
            vo.setChangeLog(v.getChangeLog());
            vo.setEffectiveStartDate(v.getEffectiveStartDate());
            vo.setEffectiveEndDate(v.getEffectiveEndDate());
            vo.setCreatedTime(v.getCreatedTime());
            vo.setPublishedTime(v.getPublishedTime());
            vo.setCreatedBy(v.getCreatedBy());
            vo.setPublishedBy(v.getPublishedBy());
            
            // 判断是否为当前生效版本
            vo.setIsCurrent(isCurrentActiveVersion(v));
            
            return vo;
        }).collect(Collectors.toList());
    }

    /**
     * 获取版本变更历史
     */
    public List<VersionChangeHistoryVO> getVersionHistory(String ruleCode) {
        return ruleMapper.findVersionHistory(ruleCode);
    }

    /**
     * 比较两个版本的差异
     */
    public VersionDiffVO compareVersions(Long version1Id, Long version2Id) {
        RuleDetailVO v1 = getRuleDetail(version1Id);
        RuleDetailVO v2 = getRuleDetail(version2Id);
        
        VersionDiffVO diff = new VersionDiffVO();
        diff.setVersion1(v1);
        diff.setVersion2(v2);
        
        // 比较主表差异
        List<String> masterDiffs = new ArrayList<>();
        compareMasterFields(v1, v2, masterDiffs);
        diff.setMasterDiffs(masterDiffs);
        
        // 比较条件差异
        List<String> conditionDiffs = new ArrayList<>();
        compareConditions(v1.getConditions(), v2.getConditions(), conditionDiffs);
        diff.setConditionDiffs(conditionDiffs);
        
        // 比较审批人差异
        List<String> approverDiffs = new ArrayList<>();
        compareApprovers(v1.getApprovers(), v2.getApprovers(), approverDiffs);
        diff.setApproverDiffs(approverDiffs);
        
        return diff;
    }

    /**
     * 创建规则快照（用于审批单）
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createRuleSnapshot(Long ruleId, String reason) {
        RuleDetailVO rule = getRuleDetail(ruleId);
        
        try {
            // 将规则完整数据转为JSON
            Map<String, Object> snapshotData = new HashMap<>();
            snapshotData.put("master", rule);
            snapshotData.put("conditions", rule.getConditions());
            snapshotData.put("approvers", rule.getApprovers());
            
            String jsonData = objectMapper.writeValueAsString(snapshotData);
            
            // 插入快照记录
            RuleSnapshot snapshot = new RuleSnapshot();
            snapshot.setRuleId(ruleId);
            snapshot.setRuleCode(rule.getRuleCode());
            snapshot.setVersion(rule.getVersion());
            snapshot.setSnapshotData(jsonData);
            snapshot.setSnapshotReason(reason);
            
            return ruleMapper.insertSnapshot(snapshot);
        } catch (Exception e) {
            throw new RuntimeException("创建规则快照失败: " + e.getMessage());
        }
    }

    /**
     * 获取规则快照
     */
    public RuleDetailVO getRuleSnapshot(Long snapshotId) {
        RuleSnapshot snapshot = ruleMapper.findSnapshotById(snapshotId);
        if (snapshot == null) {
            throw new RuntimeException("快照不存在");
        }
        
        try {
            Map<String, Object> snapshotData = objectMapper.readValue(
                snapshot.getSnapshotData(),
                Map.class
            );
            
            // 从JSON恢复规则对象
            RuleDetailVO rule = objectMapper.convertValue(
                snapshotData.get("master"),
                RuleDetailVO.class
            );
            
            return rule;
        } catch (Exception e) {
            throw new RuntimeException("解析规则快照失败: " + e.getMessage());
        }
    }

    /**
     * 获取指定时间点生效的规则
     * 时间旅行查询
     */
    public List<ApprovalRuleMaster> getRulesAtTime(String approvalType, LocalDate targetDate) {
        return ruleMapper.findActiveRulesAtDate(approvalType, targetDate);
    }

    /**
     * 获取即将生效的规则
     */
    public List<ApprovalRuleMaster> getUpcomingRules(int days) {
        LocalDate startDate = LocalDate.now();
        LocalDate endDate = startDate.plusDays(days);
        return ruleMapper.findUpcomingRules(startDate, endDate);
    }

    /**
     * 获取即将失效的规则
     */
    public List<ApprovalRuleMaster> getExpiringRules(int days) {
        LocalDate startDate = LocalDate.now();
        LocalDate endDate = startDate.plusDays(days);
        return ruleMapper.findExpiringRules(startDate, endDate);
    }

    /**
     * 归档旧版本
     * 将已失效的旧版本标记为已归档
     */
    @Transactional(rollbackFor = Exception.class)
    public int archiveOldVersions(int daysBeforeExpired) {
        LocalDate cutoffDate = LocalDate.now().minusDays(daysBeforeExpired);
        return ruleMapper.archiveExpiredVersions(cutoffDate);
    }

    // ==================== 私有辅助方法 ====================

    private RuleDetailVO getRuleDetail(Long ruleId) {
        ApprovalRuleMaster master = ruleMapper.findById(ruleId);
        if (master == null) {
            throw new RuntimeException("规则不存在");
        }
        
        RuleDetailVO vo = new RuleDetailVO();
        // 复制字段...
        vo.setId(master.getId());
        vo.setRuleCode(master.getRuleCode());
        vo.setRuleName(master.getRuleName());
        vo.setVersion(master.getVersion());
        vo.setVersionStatus(master.getVersionStatus());
        
        vo.setConditions(ruleMapper.findConditionsByRuleId(ruleId));
        vo.setApprovers(ruleMapper.findApproversByRuleId(ruleId));
        
        return vo;
    }

    private int getNextVersion(String ruleCode) {
        Integer maxVersion = ruleMapper.findMaxVersion(ruleCode);
        return (maxVersion != null ? maxVersion : 0) + 1;
    }

    private int getVersion(Long ruleId) {
        ApprovalRuleMaster rule = ruleMapper.findById(ruleId);
        return rule != null ? rule.getVersion() : 0;
    }

    private void copyRuleMasterFields(ApprovalRuleMaster source, ApprovalRuleMaster target) {
        target.setRuleCode(source.getRuleCode());
        target.setRuleName(source.getRuleName());
        target.setApprovalType(source.getApprovalType());
        target.setRuleGroup(source.getRuleGroup());
        target.setMatchMode(source.getMatchMode());
        target.setPriority(source.getPriority());
        target.setIsActive(source.getIsActive());
        target.setDescription(source.getDescription());
        target.setEffectiveStartDate(source.getEffectiveStartDate());
        target.setEffectiveEndDate(source.getEffectiveEndDate());
    }

    private ApprovalRuleCondition copyCondition(ApprovalRuleCondition source) {
        ApprovalRuleCondition copy = new ApprovalRuleCondition();
        copy.setConditionSeq(source.getConditionSeq());
        copy.setFieldName(source.getFieldName());
        copy.setOperator(source.getOperator());
        copy.setFieldValue(source.getFieldValue());
        copy.setFieldValueMin(source.getFieldValueMin());
        copy.setFieldValueMax(source.getFieldValueMax());
        copy.setValueType(source.getValueType());
        copy.setLogicOperator(source.getLogicOperator());
        copy.setConditionGroup(source.getConditionGroup());
        return copy;
    }

    private ApprovalRuleApprover copyApprover(ApprovalRuleApprover source) {
        ApprovalRuleApprover copy = new ApprovalRuleApprover();
        copy.setSequence(source.getSequence());
        copy.setApproverType(source.getApproverType());
        copy.setLevelCount(source.getLevelCount());
        copy.setApproverIds(source.getApproverIds());
        copy.setRoleId(source.getRoleId());
        copy.setDynamicRule(source.getDynamicRule());
        copy.setApprovalStrategy(source.getApprovalStrategy());
        copy.setIsRequired(source.getIsRequired());
        return copy;
    }

    private void expireOldVersions(String ruleCode, Long excludeRuleId) {
        List<ApprovalRuleMaster> activeVersions = ruleMapper.findActiveVersionsByRuleCode(ruleCode);
        for (ApprovalRuleMaster oldVersion : activeVersions) {
            if (!oldVersion.getId().equals(excludeRuleId)) {
                oldVersion.setVersionStatus("EXPIRED");
                oldVersion.setEffectiveEndDate(LocalDate.now());
                ruleMapper.updateRuleMaster(oldVersion);
            }
        }
    }

    private void recordVersionChange(String ruleCode, Integer fromVersion, Integer toVersion,
                                     Long fromVersionId, Long toVersionId,
                                     String changeType, String changeSummary, String changeReason) {
        VersionChangeHistory history = new VersionChangeHistory();
        history.setRuleCode(ruleCode);
        history.setFromVersion(fromVersion);
        history.setToVersion(toVersion);
        history.setFromVersionId(fromVersionId);
        history.setToVersionId(toVersionId);
        history.setChangeType(changeType);
        history.setChangeSummary(changeSummary);
        history.setChangeReason(changeReason);
        history.setChangeBy(getCurrentUserId());
        
        ruleMapper.insertVersionHistory(history);
    }

    private boolean isCurrentActiveVersion(ApprovalRuleMaster rule) {
        if (!"ACTIVE".equals(rule.getVersionStatus())) {
            return false;
        }
        
        LocalDate now = LocalDate.now();
        
        if (rule.getEffectiveStartDate() != null && rule.getEffectiveStartDate().isAfter(now)) {
            return false;
        }
        
        if (rule.getEffectiveEndDate() != null && rule.getEffectiveEndDate().isBefore(now)) {
            return false;
        }
        
        return true;
    }

    private void compareMasterFields(ApprovalRuleMaster v1, ApprovalRuleMaster v2, List<String> diffs) {
        if (!Objects.equals(v1.getPriority(), v2.getPriority())) {
            diffs.add(String.format("优先级: %d → %d", v1.getPriority(), v2.getPriority()));
        }
        if (!Objects.equals(v1.getMatchMode(), v2.getMatchMode())) {
            diffs.add(String.format("匹配模式: %s → %s", v1.getMatchMode(), v2.getMatchMode()));
        }
        // 可以继续添加其他字段的比较...
    }

    private void compareConditions(List<ApprovalRuleCondition> c1, List<ApprovalRuleCondition> c2, List<String> diffs) {
        if (c1.size() != c2.size()) {
            diffs.add(String.format("条件数量: %d → %d", c1.size(), c2.size()));
        }
        // 详细比较每个条件...
    }

    private void compareApprovers(List<ApprovalRuleApprover> a1, List<ApprovalRuleApprover> a2, List<String> diffs) {
        if (a1.size() != a2.size()) {
            diffs.add(String.format("审批人数量: %d → %d", a1.size(), a2.size()));
        }
        // 详细比较每个审批人...
    }

    private Long getCurrentUserId() {
        // TODO: 从SecurityContext获取
        return 1L;
    }
}

// ==================== VO对象 ====================

/**
 * 规则版本VO
 */
class RuleVersionVO {
    private Long id;
    private String ruleCode;
    private String ruleName;
    private Integer version;
    private String versionStatus;
    private String changeLog;
    private LocalDate effectiveStartDate;
    private LocalDate effectiveEndDate;
    private LocalDateTime createdTime;
    private LocalDateTime publishedTime;
    private Long createdBy;
    private Long publishedBy;
    private Boolean isCurrent;  // 是否为当前生效版本

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRuleCode() { return ruleCode; }
    public void setRuleCode(String ruleCode) { this.ruleCode = ruleCode; }
    public String getRuleName() { return ruleName; }
    public void setRuleName(String ruleName) { this.ruleName = ruleName; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public String getVersionStatus() { return versionStatus; }
    public void setVersionStatus(String versionStatus) { this.versionStatus = versionStatus; }
    public String getChangeLog() { return changeLog; }
    public void setChangeLog(String changeLog) { this.changeLog = changeLog; }
    public LocalDate getEffectiveStartDate() { return effectiveStartDate; }
    public void setEffectiveStartDate(LocalDate effectiveStartDate) { this.effectiveStartDate = effectiveStartDate; }
    public LocalDate getEffectiveEndDate() { return effectiveEndDate; }
    public void setEffectiveEndDate(LocalDate effectiveEndDate) { this.effectiveEndDate = effectiveEndDate; }
    public LocalDateTime getCreatedTime() { return createdTime; }
    public void setCreatedTime(LocalDateTime createdTime) { this.createdTime = createdTime; }
    public LocalDateTime getPublishedTime() { return publishedTime; }
    public void setPublishedTime(LocalDateTime publishedTime) { this.publishedTime = publishedTime; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
    public Long getPublishedBy() { return publishedBy; }
    public void setPublishedBy(Long publishedBy) { this.publishedBy = publishedBy; }
    public Boolean getIsCurrent() { return isCurrent; }
    public void setIsCurrent(Boolean isCurrent) { this.isCurrent = isCurrent; }
}

/**
 * 版本变更历史VO
 */
class VersionChangeHistoryVO {
    private Long id;
    private String ruleCode;
    private Integer fromVersion;
    private Integer toVersion;
    private String changeType;
    private String changeSummary;
    private String changeReason;
    private Long changeBy;
    private LocalDateTime changeTime;

    // Getters and Setters省略...
}

/**
 * 版本差异VO
 */
class VersionDiffVO {
    private RuleDetailVO version1;
    private RuleDetailVO version2;
    private List<String> masterDiffs;
    private List<String> conditionDiffs;
    private List<String> approverDiffs;

    // Getters and Setters
    public RuleDetailVO getVersion1() { return version1; }
    public void setVersion1(RuleDetailVO version1) { this.version1 = version1; }
    public RuleDetailVO getVersion2() { return version2; }
    public void setVersion2(RuleDetailVO version2) { this.version2 = version2; }
    public List<String> getMasterDiffs() { return masterDiffs; }
    public void setMasterDiffs(List<String> masterDiffs) { this.masterDiffs = masterDiffs; }
    public List<String> getConditionDiffs() { return conditionDiffs; }
    public void setConditionDiffs(List<String> conditionDiffs) { this.conditionDiffs = conditionDiffs; }
    public List<String> getApproverDiffs() { return approverDiffs; }
    public void setApproverDiffs(List<String> approverDiffs) { this.approverDiffs = approverDiffs; }
}

/**
 * 规则快照实体
 */
class RuleSnapshot {
    private Long id;
    private Long ruleId;
    private String ruleCode;
    private Integer version;
    private String snapshotData;
    private LocalDateTime snapshotTime;
    private String snapshotReason;

    // Getters and Setters省略...
}

/**
 * 版本变更历史实体
 */
class VersionChangeHistory {
    private Long id;
    private String ruleCode;
    private Integer fromVersion;
    private Integer toVersion;
    private Long fromVersionId;
    private Long toVersionId;
    private String changeType;
    private String changeSummary;
    private String changeDetails;
    private String changeReason;
    private Long changeBy;
    private LocalDateTime changeTime;

    // Getters and Setters省略...
}
