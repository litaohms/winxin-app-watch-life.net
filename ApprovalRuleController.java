package com.example.approval.controller;

import com.example.approval.entity.*;
import com.example.approval.service.ApprovalRuleService;
import com.example.approval.vo.RuleTestRequest;
import com.example.approval.vo.RuleTestResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 审批规则管理API
 * 提供规则的CRUD、测试、冲突检测等功能
 */
@RestController
@RequestMapping("/api/approval/rules")
@CrossOrigin(origins = "*")
public class ApprovalRuleController {

    @Autowired
    private ApprovalRuleService ruleService;

    /**
     * 获取所有审批类型
     */
    @GetMapping("/types")
    public ResponseEntity<ApiResponse<List<String>>> getAllApprovalTypes() {
        List<String> types = ruleService.getAllApprovalTypes();
        return ResponseEntity.ok(ApiResponse.success(types));
    }

    /**
     * 分页查询规则列表
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PageResult<ApprovalRuleMaster>>> getRules(
            @RequestParam(required = false) String approvalType,
            @RequestParam(required = false) String ruleGroup,
            @RequestParam(required = false) Integer isActive,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize) {
        
        PageResult<ApprovalRuleMaster> result = ruleService.getRulesWithPagination(
            approvalType, ruleGroup, isActive, keyword, page, pageSize
        );
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    /**
     * 根据审批类型查询规则
     */
    @GetMapping("/by-type/{approvalType}")
    public ResponseEntity<ApiResponse<List<ApprovalRuleMaster>>> getRulesByType(
            @PathVariable String approvalType) {
        List<ApprovalRuleMaster> rules = ruleService.getRulesByType(approvalType);
        return ResponseEntity.ok(ApiResponse.success(rules));
    }

    /**
     * 获取规则详情（包含条件和审批人）
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RuleDetailVO>> getRuleDetail(@PathVariable Long id) {
        RuleDetailVO detail = ruleService.getRuleDetail(id);
        return ResponseEntity.ok(ApiResponse.success(detail));
    }

    /**
     * 根据规则编码获取规则
     */
    @GetMapping("/code/{ruleCode}")
    public ResponseEntity<ApiResponse<RuleDetailVO>> getRuleByCode(@PathVariable String ruleCode) {
        RuleDetailVO detail = ruleService.getRuleByCode(ruleCode);
        return ResponseEntity.ok(ApiResponse.success(detail));
    }

    /**
     * 创建新规则
     */
    @PostMapping
    public ResponseEntity<ApiResponse<Long>> createRule(@RequestBody RuleCreateRequest request) {
        Long ruleId = ruleService.createRule(request);
        return ResponseEntity.ok(ApiResponse.success(ruleId, "规则创建成功"));
    }

    /**
     * 更新规则
     */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> updateRule(
            @PathVariable Long id,
            @RequestBody RuleUpdateRequest request) {
        request.setId(id);
        ruleService.updateRule(request);
        return ResponseEntity.ok(ApiResponse.success(null, "规则更新成功"));
    }

    /**
     * 启用/禁用规则
     */
    @PutMapping("/{id}/status")
    public ResponseEntity<ApiResponse<Void>> updateRuleStatus(
            @PathVariable Long id,
            @RequestParam Integer isActive) {
        ruleService.updateRuleStatus(id, isActive);
        String message = isActive == 1 ? "规则已启用" : "规则已禁用";
        return ResponseEntity.ok(ApiResponse.success(null, message));
    }

    /**
     * 删除规则
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteRule(@PathVariable Long id) {
        ruleService.deleteRule(id);
        return ResponseEntity.ok(ApiResponse.success(null, "规则删除成功"));
    }

    /**
     * 批量删除规则
     */
    @DeleteMapping("/batch")
    public ResponseEntity<ApiResponse<Void>> batchDeleteRules(@RequestBody List<Long> ids) {
        ruleService.batchDeleteRules(ids);
        return ResponseEntity.ok(ApiResponse.success(null, "批量删除成功"));
    }

    /**
     * 测试规则匹配（模拟）
     * 用于验证配置的规则是否能正确匹配
     */
    @PostMapping("/test")
    public ResponseEntity<ApiResponse<RuleTestResult>> testRule(@RequestBody RuleTestRequest request) {
        RuleTestResult result = ruleService.testRuleMatching(
            request.getApprovalType(),
            request.getContext()
        );
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    /**
     * 检测规则冲突
     * 检查当前规则是否与其他规则冲突
     */
    @PostMapping("/check-conflict")
    public ResponseEntity<ApiResponse<List<ApprovalRuleMaster>>> checkConflict(
            @RequestBody RuleConflictCheckRequest request) {
        List<ApprovalRuleMaster> conflicts = ruleService.checkRuleConflict(request);
        return ResponseEntity.ok(ApiResponse.success(conflicts));
    }

    /**
     * 复制规则
     */
    @PostMapping("/{id}/copy")
    public ResponseEntity<ApiResponse<Long>> copyRule(
            @PathVariable Long id,
            @RequestParam String newRuleCode,
            @RequestParam String newRuleName) {
        Long newRuleId = ruleService.copyRule(id, newRuleCode, newRuleName);
        return ResponseEntity.ok(ApiResponse.success(newRuleId, "规则复制成功"));
    }

    /**
     * 获取规则统计信息
     */
    @GetMapping("/statistics")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStatistics() {
        Map<String, Object> stats = ruleService.getRuleStatistics();
        return ResponseEntity.ok(ApiResponse.success(stats));
    }

    /**
     * 导出规则配置（JSON格式）
     */
    @GetMapping("/export")
    public ResponseEntity<ApiResponse<String>> exportRules(
            @RequestParam(required = false) String approvalType) {
        String json = ruleService.exportRules(approvalType);
        return ResponseEntity.ok(ApiResponse.success(json));
    }

    /**
     * 导入规则配置
     */
    @PostMapping("/import")
    public ResponseEntity<ApiResponse<Integer>> importRules(@RequestBody String rulesJson) {
        int count = ruleService.importRules(rulesJson);
        return ResponseEntity.ok(ApiResponse.success(count, "成功导入" + count + "条规则"));
    }

    /**
     * 获取条件字段的可选值
     * 用于前端配置界面的下拉选项
     */
    @GetMapping("/field-options/{fieldName}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getFieldOptions(
            @PathVariable String fieldName) {
        List<Map<String, Object>> options = ruleService.getFieldOptions(fieldName);
        return ResponseEntity.ok(ApiResponse.success(options));
    }

    /**
     * 获取操作符列表
     */
    @GetMapping("/operators")
    public ResponseEntity<ApiResponse<List<Map<String, String>>>> getOperators() {
        List<Map<String, String>> operators = List.of(
            Map.of("value", "=", "label", "等于", "supportTypes", "STRING,NUMBER,DATE,BOOLEAN"),
            Map.of("value", "!=", "label", "不等于", "supportTypes", "STRING,NUMBER,DATE,BOOLEAN"),
            Map.of("value", ">", "label", "大于", "supportTypes", "NUMBER,DATE"),
            Map.of("value", ">=", "label", "大于等于", "supportTypes", "NUMBER,DATE"),
            Map.of("value", "<", "label", "小于", "supportTypes", "NUMBER,DATE"),
            Map.of("value", "<=", "label", "小于等于", "supportTypes", "NUMBER,DATE"),
            Map.of("value", "BETWEEN", "label", "区间", "supportTypes", "NUMBER,DATE"),
            Map.of("value", "IN", "label", "包含", "supportTypes", "STRING,NUMBER"),
            Map.of("value", "NOT_IN", "label", "不包含", "supportTypes", "STRING,NUMBER"),
            Map.of("value", "LIKE", "label", "模糊匹配", "supportTypes", "STRING"),
            Map.of("value", "IS_NULL", "label", "为空", "supportTypes", "ALL"),
            Map.of("value", "IS_NOT_NULL", "label", "不为空", "supportTypes", "ALL")
        );
        return ResponseEntity.ok(ApiResponse.success(operators));
    }

    /**
     * 验证规则编码是否可用
     */
    @GetMapping("/check-code/{ruleCode}")
    public ResponseEntity<ApiResponse<Boolean>> checkRuleCodeAvailable(@PathVariable String ruleCode) {
        boolean available = ruleService.isRuleCodeAvailable(ruleCode);
        return ResponseEntity.ok(ApiResponse.success(available));
    }
}

// ==================== 响应对象 ====================

/**
 * 统一API响应格式
 */
class ApiResponse<T> {
    private int code;
    private String message;
    private T data;
    private long timestamp;

    public ApiResponse(int code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.timestamp = System.currentTimeMillis();
    }

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(200, "success", data);
    }

    public static <T> ApiResponse<T> success(T data, String message) {
        return new ApiResponse<>(200, message, data);
    }

    public static <T> ApiResponse<T> error(String message) {
        return new ApiResponse<>(500, message, null);
    }

    public static <T> ApiResponse<T> error(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }

    // Getters and Setters
    public int getCode() { return code; }
    public void setCode(int code) { this.code = code; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public T getData() { return data; }
    public void setData(T data) { this.data = data; }
    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
}

/**
 * 分页结果
 */
class PageResult<T> {
    private List<T> list;
    private long total;
    private int page;
    private int pageSize;
    private int totalPages;

    public PageResult(List<T> list, long total, int page, int pageSize) {
        this.list = list;
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = (int) Math.ceil((double) total / pageSize);
    }

    // Getters and Setters
    public List<T> getList() { return list; }
    public void setList(List<T> list) { this.list = list; }
    public long getTotal() { return total; }
    public void setTotal(long total) { this.total = total; }
    public int getPage() { return page; }
    public void setPage(int page) { this.page = page; }
    public int getPageSize() { return pageSize; }
    public void setPageSize(int pageSize) { this.pageSize = pageSize; }
    public int getTotalPages() { return totalPages; }
    public void setTotalPages(int totalPages) { this.totalPages = totalPages; }
}

/**
 * 规则详情VO
 */
class RuleDetailVO extends ApprovalRuleMaster {
    private List<ApprovalRuleCondition> conditions;
    private List<ApprovalRuleApprover> approvers;

    // Getters and Setters
    public List<ApprovalRuleCondition> getConditions() { return conditions; }
    public void setConditions(List<ApprovalRuleCondition> conditions) { this.conditions = conditions; }
    public List<ApprovalRuleApprover> getApprovers() { return approvers; }
    public void setApprovers(List<ApprovalRuleApprover> approvers) { this.approvers = approvers; }
}

/**
 * 规则创建请求
 */
class RuleCreateRequest {
    private ApprovalRuleMaster ruleMaster;
    private List<ApprovalRuleCondition> conditions;
    private List<ApprovalRuleApprover> approvers;

    // Getters and Setters
    public ApprovalRuleMaster getRuleMaster() { return ruleMaster; }
    public void setRuleMaster(ApprovalRuleMaster ruleMaster) { this.ruleMaster = ruleMaster; }
    public List<ApprovalRuleCondition> getConditions() { return conditions; }
    public void setConditions(List<ApprovalRuleCondition> conditions) { this.conditions = conditions; }
    public List<ApprovalRuleApprover> getApprovers() { return approvers; }
    public void setApprovers(List<ApprovalRuleApprover> approvers) { this.approvers = approvers; }
}

/**
 * 规则更新请求
 */
class RuleUpdateRequest extends RuleCreateRequest {
    private Long id;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
}

/**
 * 规则冲突检测请求
 */
class RuleConflictCheckRequest {
    private Long excludeRuleId;
    private String approvalType;
    private String fieldName;
    private String operator;

    // Getters and Setters
    public Long getExcludeRuleId() { return excludeRuleId; }
    public void setExcludeRuleId(Long excludeRuleId) { this.excludeRuleId = excludeRuleId; }
    public String getApprovalType() { return approvalType; }
    public void setApprovalType(String approvalType) { this.approvalType = approvalType; }
    public String getFieldName() { return fieldName; }
    public void setFieldName(String fieldName) { this.fieldName = fieldName; }
    public String getOperator() { return operator; }
    public void setOperator(String operator) { this.operator = operator; }
}
