package com.example.approval.service;

import com.example.approval.controller.*;
import com.example.approval.entity.*;
import com.example.approval.mapper.ApprovalRuleMapper;
import com.example.approval.vo.RuleTestResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 审批规则管理Service
 * 提供规则的CRUD、测试、冲突检测等业务逻辑
 */
@Service
public class ApprovalRuleService {

    @Autowired
    private ApprovalRuleMapper ruleMapper;

    @Autowired
    private ApprovalRuleEngine ruleEngine;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 获取所有审批类型
     */
    public List<String> getAllApprovalTypes() {
        return ruleMapper.findAllApprovalTypes();
    }

    /**
     * 分页查询规则
     */
    public PageResult<ApprovalRuleMaster> getRulesWithPagination(
            String approvalType, String ruleGroup, Integer isActive,
            String keyword, Integer page, Integer pageSize) {
        
        int offset = (page - 1) * pageSize;
        
        Map<String, Object> params = new HashMap<>();
        params.put("approvalType", approvalType);
        params.put("ruleGroup", ruleGroup);
        params.put("isActive", isActive);
        params.put("keyword", keyword);
        params.put("offset", offset);
        params.put("pageSize", pageSize);
        
        List<ApprovalRuleMaster> list = ruleMapper.findRulesWithPagination(params);
        int total = ruleMapper.countRules(params);
        
        return new PageResult<>(list, total, page, pageSize);
    }

    /**
     * 根据审批类型获取规则
     */
    public List<ApprovalRuleMaster> getRulesByType(String approvalType) {
        return ruleMapper.findActiveRulesByType(approvalType);
    }

    /**
     * 获取规则详情
     */
    public RuleDetailVO getRuleDetail(Long id) {
        ApprovalRuleMaster master = ruleMapper.findById(id);
        if (master == null) {
            throw new RuntimeException("规则不存在");
        }
        
        RuleDetailVO vo = new RuleDetailVO();
        // 复制属性
        vo.setId(master.getId());
        vo.setRuleCode(master.getRuleCode());
        vo.setRuleName(master.getRuleName());
        vo.setApprovalType(master.getApprovalType());
        vo.setRuleGroup(master.getRuleGroup());
        vo.setMatchMode(master.getMatchMode());
        vo.setPriority(master.getPriority());
        vo.setIsActive(master.getIsActive());
        vo.setDescription(master.getDescription());
        
        // 加载条件和审批人
        vo.setConditions(ruleMapper.findConditionsByRuleId(id));
        vo.setApprovers(ruleMapper.findApproversByRuleId(id));
        
        return vo;
    }

    /**
     * 根据规则编码获取规则
     */
    public RuleDetailVO getRuleByCode(String ruleCode) {
        ApprovalRuleMaster master = ruleMapper.findByRuleCode(ruleCode);
        if (master == null) {
            throw new RuntimeException("规则不存在");
        }
        return getRuleDetail(master.getId());
    }

    /**
     * 创建规则
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createRule(RuleCreateRequest request) {
        ApprovalRuleMaster master = request.getRuleMaster();
        
        // 检查规则编码是否重复
        if (!isRuleCodeAvailable(master.getRuleCode())) {
            throw new RuntimeException("规则编码已存在");
        }
        
        // 插入主表
        ruleMapper.insertRuleMaster(master);
        Long ruleId = master.getId();
        
        // 插入条件
        if (request.getConditions() != null && !request.getConditions().isEmpty()) {
            for (ApprovalRuleCondition condition : request.getConditions()) {
                condition.setRuleId(ruleId);
            }
            ruleMapper.batchInsertConditions(request.getConditions());
        }
        
        // 插入审批人
        if (request.getApprovers() != null && !request.getApprovers().isEmpty()) {
            for (ApprovalRuleApprover approver : request.getApprovers()) {
                approver.setRuleId(ruleId);
            }
            ruleMapper.batchInsertApprovers(request.getApprovers());
        }
        
        return ruleId;
    }

    /**
     * 更新规则
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateRule(RuleUpdateRequest request) {
        Long ruleId = request.getId();
        
        // 更新主表
        ruleMapper.updateRuleMaster(request.getRuleMaster());
        
        // 删除旧的条件和审批人
        ruleMapper.deleteConditionsByRuleId(ruleId);
        ruleMapper.deleteApproversByRuleId(ruleId);
        
        // 插入新的条件
        if (request.getConditions() != null && !request.getConditions().isEmpty()) {
            for (ApprovalRuleCondition condition : request.getConditions()) {
                condition.setRuleId(ruleId);
            }
            ruleMapper.batchInsertConditions(request.getConditions());
        }
        
        // 插入新的审批人
        if (request.getApprovers() != null && !request.getApprovers().isEmpty()) {
            for (ApprovalRuleApprover approver : request.getApprovers()) {
                approver.setRuleId(ruleId);
            }
            ruleMapper.batchInsertApprovers(request.getApprovers());
        }
    }

    /**
     * 更新规则状态
     */
    public void updateRuleStatus(Long id, Integer isActive) {
        ruleMapper.updateRuleStatus(id, isActive, getCurrentUserId());
    }

    /**
     * 删除规则
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteRule(Long id) {
        ruleMapper.deleteRule(id);
    }

    /**
     * 批量删除规则
     */
    @Transactional(rollbackFor = Exception.class)
    public void batchDeleteRules(List<Long> ids) {
        for (Long id : ids) {
            deleteRule(id);
        }
    }

    /**
     * 测试规则匹配
     * 模拟审批场景，查看会匹配哪些规则和审批人
     */
    public RuleTestResult testRuleMatching(String approvalType, Map<String, Object> context) {
        RuleTestResult result = new RuleTestResult();
        result.setApprovalType(approvalType);
        result.setContext(context);
        
        try {
            // 使用规则引擎匹配规则
            List<MatchedRule> matchedRules = ruleEngine.matchRules(approvalType, context);
            
            result.setMatchedRules(matchedRules);
            result.setMatchCount(matchedRules.size());
            
            // 获取所有审批人
            List<String> approvers = ruleEngine.getApprovers(approvalType, context);
            result.setApprovers(approvers);
            result.setApproverCount(approvers.size());
            
            // 生成匹配详情
            List<String> details = new ArrayList<>();
            for (MatchedRule matched : matchedRules) {
                ApprovalRuleMaster rule = matched.getRule();
                details.add(String.format("✓ 匹配规则: %s (优先级: %d)", 
                    rule.getRuleName(), rule.getPriority()));
                
                for (ApprovalRuleApprover approver : matched.getApprovers()) {
                    String approverDesc = getApproverDescription(approver);
                    details.add(String.format("  - 审批人: %s", approverDesc));
                }
            }
            result.setDetails(details);
            
            result.setSuccess(true);
            result.setMessage("测试成功，匹配到 " + matchedRules.size() + " 条规则");
            
        } catch (Exception e) {
            result.setSuccess(false);
            result.setMessage("测试失败: " + e.getMessage());
            result.setMatchCount(0);
            result.setApproverCount(0);
        }
        
        return result;
    }

    /**
     * 检测规则冲突
     */
    public List<ApprovalRuleMaster> checkRuleConflict(RuleConflictCheckRequest request) {
        return ruleMapper.findConflictRules(
            request.getApprovalType(),
            request.getFieldName(),
            request.getOperator(),
            request.getExcludeRuleId()
        );
    }

    /**
     * 复制规则
     */
    @Transactional(rollbackFor = Exception.class)
    public Long copyRule(Long sourceId, String newRuleCode, String newRuleName) {
        RuleDetailVO source = getRuleDetail(sourceId);
        
        // 创建新规则
        RuleCreateRequest request = new RuleCreateRequest();
        
        // 复制主表
        ApprovalRuleMaster newMaster = new ApprovalRuleMaster();
        newMaster.setRuleCode(newRuleCode);
        newMaster.setRuleName(newRuleName);
        newMaster.setApprovalType(source.getApprovalType());
        newMaster.setRuleGroup(source.getRuleGroup());
        newMaster.setMatchMode(source.getMatchMode());
        newMaster.setPriority(source.getPriority());
        newMaster.setIsActive(0); // 默认禁用
        newMaster.setDescription(source.getDescription() + " (复制)");
        request.setRuleMaster(newMaster);
        
        // 复制条件
        List<ApprovalRuleCondition> newConditions = source.getConditions().stream()
            .map(this::copyCondition)
            .collect(Collectors.toList());
        request.setConditions(newConditions);
        
        // 复制审批人
        List<ApprovalRuleApprover> newApprovers = source.getApprovers().stream()
            .map(this::copyApprover)
            .collect(Collectors.toList());
        request.setApprovers(newApprovers);
        
        return createRule(request);
    }

    /**
     * 获取规则统计信息
     */
    public Map<String, Object> getRuleStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        // 按类型统计
        List<Map<String, Object>> typeStats = ruleMapper.countRulesByType();
        stats.put("byType", typeStats);
        
        // 总数统计
        int totalRules = typeStats.stream()
            .mapToInt(m -> ((Number) m.get("ruleCount")).intValue())
            .sum();
        int activeRules = typeStats.stream()
            .mapToInt(m -> ((Number) m.get("activeCount")).intValue())
            .sum();
        
        stats.put("totalRules", totalRules);
        stats.put("activeRules", activeRules);
        stats.put("inactiveRules", totalRules - activeRules);
        
        // 最近创建的规则
        List<ApprovalRuleMaster> recentRules = ruleMapper.findRecentRules(5);
        stats.put("recentRules", recentRules);
        
        return stats;
    }

    /**
     * 导出规则配置
     */
    public String exportRules(String approvalType) {
        try {
            List<ApprovalRuleMaster> rules;
            if (approvalType != null && !approvalType.isEmpty()) {
                rules = ruleMapper.findActiveRulesByType(approvalType);
            } else {
                rules = ruleMapper.findAllRules();
            }
            
            // 加载每个规则的条件和审批人
            List<RuleDetailVO> details = new ArrayList<>();
            for (ApprovalRuleMaster rule : rules) {
                details.add(getRuleDetail(rule.getId()));
            }
            
            return objectMapper.writeValueAsString(details);
        } catch (Exception e) {
            throw new RuntimeException("导出规则失败: " + e.getMessage());
        }
    }

    /**
     * 导入规则配置
     */
    @Transactional(rollbackFor = Exception.class)
    public int importRules(String rulesJson) {
        try {
            List<RuleDetailVO> rules = objectMapper.readValue(
                rulesJson,
                new TypeReference<List<RuleDetailVO>>() {}
            );
            
            int count = 0;
            for (RuleDetailVO rule : rules) {
                // 检查规则编码是否存在
                String ruleCode = rule.getRuleCode();
                if (!isRuleCodeAvailable(ruleCode)) {
                    // 如果存在，添加后缀
                    ruleCode = ruleCode + "_IMPORT_" + System.currentTimeMillis();
                    rule.setRuleCode(ruleCode);
                }
                
                RuleCreateRequest request = new RuleCreateRequest();
                request.setRuleMaster(rule);
                request.setConditions(rule.getConditions());
                request.setApprovers(rule.getApprovers());
                
                createRule(request);
                count++;
            }
            
            return count;
        } catch (Exception e) {
            throw new RuntimeException("导入规则失败: " + e.getMessage());
        }
    }

    /**
     * 获取字段的可选值
     */
    public List<Map<String, Object>> getFieldOptions(String fieldName) {
        List<Map<String, Object>> options = new ArrayList<>();
        
        switch (fieldName) {
            case "department_id":
                // TODO: 从部门表查询
                options.add(Map.of("value", 1001, "label", "技术部"));
                options.add(Map.of("value", 1002, "label", "产品部"));
                options.add(Map.of("value", 1003, "label", "财务部"));
                break;
                
            case "role_id":
                // TODO: 从角色表查询
                options.add(Map.of("value", 2001, "label", "技术总监"));
                options.add(Map.of("value", 2002, "label", "财务总监"));
                options.add(Map.of("value", 2003, "label", "人力资源总监"));
                break;
                
            case "approval_type":
                options.add(Map.of("value", "请假", "label", "请假"));
                options.add(Map.of("value", "报销", "label", "报销"));
                options.add(Map.of("value", "采购", "label", "采购"));
                options.add(Map.of("value", "合同", "label", "合同"));
                break;
        }
        
        return options;
    }

    /**
     * 检查规则编码是否可用
     */
    public boolean isRuleCodeAvailable(String ruleCode) {
        ApprovalRuleMaster existing = ruleMapper.findByRuleCode(ruleCode);
        return existing == null;
    }

    // ==================== 辅助方法 ====================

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

    private String getApproverDescription(ApprovalRuleApprover approver) {
        switch (approver.getApproverType()) {
            case "LEVEL_UP":
                return approver.getLevelCount() + "级上级";
            case "SPECIFIC":
                return "指定人: " + approver.getApproverIds();
            case "ROLE":
                return "角色: " + approver.getRoleId();
            case "DEPT_HEAD":
                return "部门负责人";
            default:
                return approver.getApproverType();
        }
    }

    private Long getCurrentUserId() {
        // TODO: 从SecurityContext或Session获取当前用户ID
        return 1L;
    }
}
