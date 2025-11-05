package com.example.approval.controller;

import com.example.approval.entity.*;
import com.example.approval.service.ApprovalRuleVersionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 审批规则版本管理API
 * 提供版本控制、时间维度管理等功能
 */
@RestController
@RequestMapping("/api/approval/rules/versions")
@CrossOrigin(origins = "*")
public class ApprovalRuleVersionController {

    @Autowired
    private ApprovalRuleVersionService versionService;

    /**
     * 获取规则的所有版本
     */
    @GetMapping("/{ruleCode}")
    public ResponseEntity<ApiResponse<List<RuleVersionVO>>> getRuleVersions(@PathVariable String ruleCode) {
        List<RuleVersionVO> versions = versionService.getRuleVersions(ruleCode);
        return ResponseEntity.ok(ApiResponse.success(versions));
    }

    /**
     * 创建新版本（基于现有版本）
     */
    @PostMapping("/create")
    public ResponseEntity<ApiResponse<Long>> createNewVersion(@RequestBody CreateVersionRequest request) {
        Long newVersionId = versionService.createNewVersion(
            request.getSourceRuleId(),
            request.getChangeLog()
        );
        return ResponseEntity.ok(ApiResponse.success(newVersionId, "新版本创建成功"));
    }

    /**
     * 发布规则版本
     */
    @PostMapping("/{ruleId}/publish")
    public ResponseEntity<ApiResponse<Void>> publishVersion(
            @PathVariable Long ruleId,
            @RequestBody PublishVersionRequest request) {
        versionService.publishVersion(
            ruleId,
            request.getEffectiveStartDate(),
            request.getEffectiveEndDate()
        );
        return ResponseEntity.ok(ApiResponse.success(null, "版本发布成功"));
    }

    /**
     * 使规则版本失效
     */
    @PostMapping("/{ruleId}/expire")
    public ResponseEntity<ApiResponse<Void>> expireVersion(
            @PathVariable Long ruleId,
            @RequestParam String reason) {
        versionService.expireVersion(ruleId, reason);
        return ResponseEntity.ok(ApiResponse.success(null, "版本已失效"));
    }

    /**
     * 回滚到指定版本
     */
    @PostMapping("/rollback")
    public ResponseEntity<ApiResponse<Long>> rollbackVersion(@RequestBody RollbackRequest request) {
        Long newVersionId = versionService.rollbackToVersion(
            request.getRuleCode(),
            request.getTargetVersion()
        );
        return ResponseEntity.ok(ApiResponse.success(newVersionId, "版本回滚成功，已创建新版本"));
    }

    /**
     * 获取版本变更历史
     */
    @GetMapping("/{ruleCode}/history")
    public ResponseEntity<ApiResponse<List<VersionChangeHistoryVO>>> getVersionHistory(
            @PathVariable String ruleCode) {
        List<VersionChangeHistoryVO> history = versionService.getVersionHistory(ruleCode);
        return ResponseEntity.ok(ApiResponse.success(history));
    }

    /**
     * 比较两个版本的差异
     */
    @GetMapping("/compare")
    public ResponseEntity<ApiResponse<VersionDiffVO>> compareVersions(
            @RequestParam Long version1Id,
            @RequestParam Long version2Id) {
        VersionDiffVO diff = versionService.compareVersions(version1Id, version2Id);
        return ResponseEntity.ok(ApiResponse.success(diff));
    }

    /**
     * 创建规则快照（用于审批单）
     */
    @PostMapping("/{ruleId}/snapshot")
    public ResponseEntity<ApiResponse<Long>> createSnapshot(
            @PathVariable Long ruleId,
            @RequestParam(required = false, defaultValue = "APPROVAL_USE") String reason) {
        Long snapshotId = versionService.createRuleSnapshot(ruleId, reason);
        return ResponseEntity.ok(ApiResponse.success(snapshotId, "快照创建成功"));
    }

    /**
     * 获取规则快照
     */
    @GetMapping("/snapshot/{snapshotId}")
    public ResponseEntity<ApiResponse<RuleDetailVO>> getSnapshot(@PathVariable Long snapshotId) {
        RuleDetailVO snapshot = versionService.getRuleSnapshot(snapshotId);
        return ResponseEntity.ok(ApiResponse.success(snapshot));
    }

    /**
     * 时间旅行查询 - 获取指定日期生效的规则
     */
    @GetMapping("/time-travel")
    public ResponseEntity<ApiResponse<List<ApprovalRuleMaster>>> getRulesAtTime(
            @RequestParam String approvalType,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate targetDate) {
        List<ApprovalRuleMaster> rules = versionService.getRulesAtTime(approvalType, targetDate);
        return ResponseEntity.ok(ApiResponse.success(rules));
    }

    /**
     * 获取即将生效的规则
     */
    @GetMapping("/upcoming")
    public ResponseEntity<ApiResponse<List<ApprovalRuleMaster>>> getUpcomingRules(
            @RequestParam(defaultValue = "7") int days) {
        List<ApprovalRuleMaster> rules = versionService.getUpcomingRules(days);
        return ResponseEntity.ok(ApiResponse.success(rules));
    }

    /**
     * 获取即将失效的规则
     */
    @GetMapping("/expiring")
    public ResponseEntity<ApiResponse<List<ApprovalRuleMaster>>> getExpiringRules(
            @RequestParam(defaultValue = "7") int days) {
        List<ApprovalRuleMaster> rules = versionService.getExpiringRules(days);
        return ResponseEntity.ok(ApiResponse.success(rules));
    }

    /**
     * 归档旧版本
     */
    @PostMapping("/archive")
    public ResponseEntity<ApiResponse<Integer>> archiveOldVersions(
            @RequestParam(defaultValue = "365") int daysBeforeExpired) {
        int count = versionService.archiveOldVersions(daysBeforeExpired);
        return ResponseEntity.ok(ApiResponse.success(count, "成功归档 " + count + " 个版本"));
    }

    /**
     * 获取版本统计信息
     */
    @GetMapping("/statistics")
    public ResponseEntity<ApiResponse<VersionStatistics>> getVersionStatistics() {
        VersionStatistics stats = versionService.getVersionStatistics();
        return ResponseEntity.ok(ApiResponse.success(stats));
    }

    /**
     * 预览版本发布影响
     * 查看如果发布该版本，会影响哪些规则
     */
    @GetMapping("/{ruleId}/publish-preview")
    public ResponseEntity<ApiResponse<PublishPreviewVO>> previewPublish(@PathVariable Long ruleId) {
        PublishPreviewVO preview = versionService.previewPublish(ruleId);
        return ResponseEntity.ok(ApiResponse.success(preview));
    }

    /**
     * 批量发布版本
     */
    @PostMapping("/batch-publish")
    public ResponseEntity<ApiResponse<BatchPublishResult>> batchPublish(
            @RequestBody List<BatchPublishRequest> requests) {
        BatchPublishResult result = versionService.batchPublish(requests);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    /**
     * 克隆版本到另一个审批类型
     * 例如：将"采购"的规则克隆到"合同"审批
     */
    @PostMapping("/{ruleId}/clone")
    public ResponseEntity<ApiResponse<Long>> cloneVersion(
            @PathVariable Long ruleId,
            @RequestBody CloneVersionRequest request) {
        Long newRuleId = versionService.cloneVersionToType(
            ruleId,
            request.getNewApprovalType(),
            request.getNewRuleCode(),
            request.getNewRuleName()
        );
        return ResponseEntity.ok(ApiResponse.success(newRuleId, "版本克隆成功"));
    }
}

// ==================== 请求对象 ====================

/**
 * 创建版本请求
 */
class CreateVersionRequest {
    private Long sourceRuleId;
    private String changeLog;

    public Long getSourceRuleId() { return sourceRuleId; }
    public void setSourceRuleId(Long sourceRuleId) { this.sourceRuleId = sourceRuleId; }
    public String getChangeLog() { return changeLog; }
    public void setChangeLog(String changeLog) { this.changeLog = changeLog; }
}

/**
 * 发布版本请求
 */
class PublishVersionRequest {
    private LocalDate effectiveStartDate;
    private LocalDate effectiveEndDate;

    public LocalDate getEffectiveStartDate() { return effectiveStartDate; }
    public void setEffectiveStartDate(LocalDate effectiveStartDate) { this.effectiveStartDate = effectiveStartDate; }
    public LocalDate getEffectiveEndDate() { return effectiveEndDate; }
    public void setEffectiveEndDate(LocalDate effectiveEndDate) { this.effectiveEndDate = effectiveEndDate; }
}

/**
 * 回滚请求
 */
class RollbackRequest {
    private String ruleCode;
    private Integer targetVersion;

    public String getRuleCode() { return ruleCode; }
    public void setRuleCode(String ruleCode) { this.ruleCode = ruleCode; }
    public Integer getTargetVersion() { return targetVersion; }
    public void setTargetVersion(Integer targetVersion) { this.targetVersion = targetVersion; }
}

/**
 * 克隆版本请求
 */
class CloneVersionRequest {
    private String newApprovalType;
    private String newRuleCode;
    private String newRuleName;

    public String getNewApprovalType() { return newApprovalType; }
    public void setNewApprovalType(String newApprovalType) { this.newApprovalType = newApprovalType; }
    public String getNewRuleCode() { return newRuleCode; }
    public void setNewRuleCode(String newRuleCode) { this.newRuleCode = newRuleCode; }
    public String getNewRuleName() { return newRuleName; }
    public void setNewRuleName(String newRuleName) { this.newRuleName = newRuleName; }
}

/**
 * 批量发布请求
 */
class BatchPublishRequest {
    private Long ruleId;
    private LocalDate effectiveStartDate;
    private LocalDate effectiveEndDate;

    public Long getRuleId() { return ruleId; }
    public void setRuleId(Long ruleId) { this.ruleId = ruleId; }
    public LocalDate getEffectiveStartDate() { return effectiveStartDate; }
    public void setEffectiveStartDate(LocalDate effectiveStartDate) { this.effectiveStartDate = effectiveStartDate; }
    public LocalDate getEffectiveEndDate() { return effectiveEndDate; }
    public void setEffectiveEndDate(LocalDate effectiveEndDate) { this.effectiveEndDate = effectiveEndDate; }
}

// ==================== 响应对象 ====================

/**
 * 版本统计信息
 */
class VersionStatistics {
    private int totalVersions;
    private int activeVersions;
    private int draftVersions;
    private int expiredVersions;
    private int archivedVersions;
    private List<Map<String, Object>> versionsByType;

    // Getters and Setters省略...
}

/**
 * 发布预览VO
 */
class PublishPreviewVO {
    private RuleDetailVO ruleToPublish;
    private List<ApprovalRuleMaster> affectedRules;  // 会被影响（失效）的规则
    private List<String> warnings;  // 警告信息

    // Getters and Setters省略...
}

/**
 * 批量发布结果
 */
class BatchPublishResult {
    private int successCount;
    private int failCount;
    private List<String> errors;

    // Getters and Setters省略...
}
