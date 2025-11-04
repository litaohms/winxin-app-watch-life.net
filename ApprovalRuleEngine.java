package com.example.approval;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 通用审批规则匹配引擎
 * 核心特点：
 * 1. 完全配置驱动，不需要硬编码条件匹配逻辑
 * 2. 支持多种操作符（=、>、>=、<、<=、BETWEEN、IN等）
 * 3. 支持多规则匹配，返回所有符合条件的审批人
 * 4. 支持复杂条件组合（AND、OR、条件组）
 */
@Service
public class ApprovalRuleEngine {

    private final ApprovalRuleMapper approvalRuleMapper;
    private final ObjectMapper objectMapper;

    public ApprovalRuleEngine(ApprovalRuleMapper approvalRuleMapper) {
        this.approvalRuleMapper = approvalRuleMapper;
        this.objectMapper = new ObjectMapper();
    }

    /**
     * 匹配审批规则并返回所有匹配的审批人
     * 
     * @param approvalType 审批类型
     * @param context 审批上下文数据（key-value形式）
     * @return 匹配的审批规则列表
     */
    public List<MatchedRule> matchRules(String approvalType, Map<String, Object> context) {
        // 1. 查询该审批类型的所有启用规则
        List<ApprovalRuleMaster> rules = approvalRuleMapper.findActiveRulesByType(approvalType);
        
        List<MatchedRule> matchedRules = new ArrayList<>();
        
        // 2. 遍历规则进行匹配
        for (ApprovalRuleMaster rule : rules) {
            // 获取规则的所有条件
            List<ApprovalRuleCondition> conditions = approvalRuleMapper.findConditionsByRuleId(rule.getId());
            
            // 检查规则是否匹配
            if (evaluateConditions(conditions, context)) {
                // 获取该规则的审批人配置
                List<ApprovalRuleApprover> approvers = approvalRuleMapper.findApproversByRuleId(rule.getId());
                
                MatchedRule matchedRule = new MatchedRule();
                matchedRule.setRule(rule);
                matchedRule.setApprovers(approvers);
                matchedRules.add(matchedRule);
                
                // 如果是FIRST模式，只返回第一条匹配的
                if ("FIRST".equals(rule.getMatchMode())) {
                    break;
                }
            }
        }
        
        // 3. 按优先级排序
        matchedRules.sort(Comparator.comparing(r -> r.getRule().getPriority(), Comparator.reverseOrder()));
        
        return matchedRules;
    }

    /**
     * 通用条件评估引擎（核心方法）
     * 支持复杂的条件组合逻辑
     */
    private boolean evaluateConditions(List<ApprovalRuleCondition> conditions, Map<String, Object> context) {
        if (conditions == null || conditions.isEmpty()) {
            return true;
        }

        // 按条件组分组
        Map<Integer, List<ApprovalRuleCondition>> groupedConditions = conditions.stream()
                .collect(Collectors.groupingBy(ApprovalRuleCondition::getConditionGroup));

        // 不同条件组之间是OR关系
        for (List<ApprovalRuleCondition> groupConditions : groupedConditions.values()) {
            if (evaluateConditionGroup(groupConditions, context)) {
                return true;  // 任一组满足即可
            }
        }

        return false;
    }

    /**
     * 评估单个条件组（组内是AND或OR关系）
     */
    private boolean evaluateConditionGroup(List<ApprovalRuleCondition> conditions, Map<String, Object> context) {
        boolean result = true;
        String previousLogic = "AND";

        for (int i = 0; i < conditions.size(); i++) {
            ApprovalRuleCondition condition = conditions.get(i);
            boolean conditionResult = evaluateSingleCondition(condition, context);

            // 根据上一个逻辑运算符组合结果
            if ("AND".equals(previousLogic)) {
                result = result && conditionResult;
            } else if ("OR".equals(previousLogic)) {
                result = result || conditionResult;
            }

            // 保存当前条件的逻辑运算符，用于下一次
            if (i < conditions.size() - 1) {
                previousLogic = condition.getLogicOperator();
            }
        }

        return result;
    }

    /**
     * 评估单个条件（核心：完全配置驱动，不需要硬编码）
     */
    private boolean evaluateSingleCondition(ApprovalRuleCondition condition, Map<String, Object> context) {
        String fieldName = condition.getFieldName();
        Object actualValue = context.get(fieldName);

        // 如果字段不存在，根据操作符决定
        if (actualValue == null) {
            return "IS_NULL".equals(condition.getOperator());
        }

        String operator = condition.getOperator();
        String valueType = condition.getValueType();

        try {
            switch (operator) {
                case "=":
                case "==":
                    return compareEqual(actualValue, condition.getFieldValue(), valueType);
                
                case "!=":
                case "<>":
                    return !compareEqual(actualValue, condition.getFieldValue(), valueType);
                
                case ">":
                    return compareGreater(actualValue, condition.getFieldValue(), valueType);
                
                case ">=":
                    return compareGreaterOrEqual(actualValue, condition.getFieldValue(), valueType);
                
                case "<":
                    return compareLess(actualValue, condition.getFieldValue(), valueType);
                
                case "<=":
                    return compareLessOrEqual(actualValue, condition.getFieldValue(), valueType);
                
                case "BETWEEN":
                    return compareBetween(actualValue, condition.getFieldValueMin(), 
                            condition.getFieldValueMax(), valueType);
                
                case "IN":
                    return compareIn(actualValue, condition.getFieldValue(), valueType);
                
                case "NOT_IN":
                    return !compareIn(actualValue, condition.getFieldValue(), valueType);
                
                case "LIKE":
                    return compareLike(actualValue, condition.getFieldValue());
                
                case "IS_NULL":
                    return actualValue == null;
                
                case "IS_NOT_NULL":
                    return actualValue != null;
                
                default:
                    throw new IllegalArgumentException("不支持的操作符: " + operator);
            }
        } catch (Exception e) {
            // 条件评估失败，记录日志并返回false
            System.err.println("条件评估失败: " + condition.getFieldName() + " " + operator + " " + condition.getFieldValue());
            e.printStackTrace();
            return false;
        }
    }

    // ==================== 比较方法（根据数据类型自动转换） ====================

    private boolean compareEqual(Object actual, String expected, String valueType) {
        return compareValues(actual, expected, valueType) == 0;
    }

    private boolean compareGreater(Object actual, String expected, String valueType) {
        return compareValues(actual, expected, valueType) > 0;
    }

    private boolean compareGreaterOrEqual(Object actual, String expected, String valueType) {
        return compareValues(actual, expected, valueType) >= 0;
    }

    private boolean compareLess(Object actual, String expected, String valueType) {
        return compareValues(actual, expected, valueType) < 0;
    }

    private boolean compareLessOrEqual(Object actual, String expected, String valueType) {
        return compareValues(actual, expected, valueType) <= 0;
    }

    private boolean compareBetween(Object actual, String min, String max, String valueType) {
        return compareValues(actual, min, valueType) >= 0 && compareValues(actual, max, valueType) <= 0;
    }

    private boolean compareIn(Object actual, String listJson, String valueType) {
        try {
            List<String> values = objectMapper.readValue(listJson, List.class);
            String actualStr = actual.toString();
            return values.contains(actualStr);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean compareLike(Object actual, String pattern) {
        String actualStr = actual.toString();
        String regex = pattern.replace("%", ".*");
        return actualStr.matches(regex);
    }

    /**
     * 通用值比较方法（根据valueType自动转换类型）
     */
    private int compareValues(Object actual, String expected, String valueType) {
        switch (valueType.toUpperCase()) {
            case "NUMBER":
                BigDecimal actualNum = new BigDecimal(actual.toString());
                BigDecimal expectedNum = new BigDecimal(expected);
                return actualNum.compareTo(expectedNum);
            
            case "DATE":
                LocalDate actualDate = LocalDate.parse(actual.toString());
                LocalDate expectedDate = LocalDate.parse(expected);
                return actualDate.compareTo(expectedDate);
            
            case "BOOLEAN":
                Boolean actualBool = Boolean.parseBoolean(actual.toString());
                Boolean expectedBool = Boolean.parseBoolean(expected);
                return actualBool.compareTo(expectedBool);
            
            case "STRING":
            default:
                return actual.toString().compareTo(expected);
        }
    }

    // ==================== 使用示例 ====================

    /**
     * 示例：获取采购审批的所有审批人
     */
    public List<String> getApprovers(String approvalType, Map<String, Object> context) {
        List<MatchedRule> matchedRules = matchRules(approvalType, context);
        
        List<String> allApprovers = new ArrayList<>();
        
        for (MatchedRule matchedRule : matchedRules) {
            for (ApprovalRuleApprover approver : matchedRule.getApprovers()) {
                String approverType = approver.getApproverType();
                
                switch (approverType) {
                    case "LEVEL_UP":
                        // 获取N级上级（需要实现getUserLevelUpManager方法）
                        Long userId = (Long) context.get("user_id");
                        String manager = getUserLevelUpManager(userId, approver.getLevelCount());
                        if (manager != null) {
                            allApprovers.add(manager);
                        }
                        break;
                    
                    case "SPECIFIC":
                        // 指定审批人
                        String[] ids = approver.getApproverIds().split(",");
                        allApprovers.addAll(Arrays.asList(ids));
                        break;
                    
                    case "ROLE":
                        // 根据角色获取用户（需要实现getUsersByRole方法）
                        List<String> roleUsers = getUsersByRole(approver.getRoleId());
                        allApprovers.addAll(roleUsers);
                        break;
                    
                    case "DEPT_HEAD":
                        // 获取部门负责人（需要实现getDepartmentHead方法）
                        Long deptId = (Long) context.get("department_id");
                        String deptHead = getDepartmentHead(deptId);
                        if (deptHead != null) {
                            allApprovers.add(deptHead);
                        }
                        break;
                }
            }
        }
        
        // 去重
        return allApprovers.stream().distinct().collect(Collectors.toList());
    }

    // 这些方法需要根据实际业务实现
    private String getUserLevelUpManager(Long userId, Integer level) {
        // TODO: 实现获取N级上级的逻辑
        return null;
    }

    private List<String> getUsersByRole(Long roleId) {
        // TODO: 实现根据角色获取用户的逻辑
        return new ArrayList<>();
    }

    private String getDepartmentHead(Long deptId) {
        // TODO: 实现获取部门负责人的逻辑
        return null;
    }
}

// ==================== 数据模型类 ====================

class MatchedRule {
    private ApprovalRuleMaster rule;
    private List<ApprovalRuleApprover> approvers;

    // getters and setters
    public ApprovalRuleMaster getRule() {
        return rule;
    }

    public void setRule(ApprovalRuleMaster rule) {
        this.rule = rule;
    }

    public List<ApprovalRuleApprover> getApprovers() {
        return approvers;
    }

    public void setApprovers(List<ApprovalRuleApprover> approvers) {
        this.approvers = approvers;
    }
}

class ApprovalRuleMaster {
    private Long id;
    private String ruleCode;
    private String ruleName;
    private String approvalType;
    private String ruleGroup;
    private String matchMode;
    private Integer priority;
    private Integer isActive;

    // getters and setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRuleCode() { return ruleCode; }
    public void setRuleCode(String ruleCode) { this.ruleCode = ruleCode; }
    public String getRuleName() { return ruleName; }
    public void setRuleName(String ruleName) { this.ruleName = ruleName; }
    public String getApprovalType() { return approvalType; }
    public void setApprovalType(String approvalType) { this.approvalType = approvalType; }
    public String getRuleGroup() { return ruleGroup; }
    public void setRuleGroup(String ruleGroup) { this.ruleGroup = ruleGroup; }
    public String getMatchMode() { return matchMode; }
    public void setMatchMode(String matchMode) { this.matchMode = matchMode; }
    public Integer getPriority() { return priority; }
    public void setPriority(Integer priority) { this.priority = priority; }
    public Integer getIsActive() { return isActive; }
    public void setIsActive(Integer isActive) { this.isActive = isActive; }
}

class ApprovalRuleCondition {
    private Long id;
    private Long ruleId;
    private Integer conditionSeq;
    private String fieldName;
    private String operator;
    private String fieldValue;
    private String fieldValueMin;
    private String fieldValueMax;
    private String valueType;
    private String logicOperator;
    private Integer conditionGroup;

    // getters and setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getRuleId() { return ruleId; }
    public void setRuleId(Long ruleId) { this.ruleId = ruleId; }
    public Integer getConditionSeq() { return conditionSeq; }
    public void setConditionSeq(Integer conditionSeq) { this.conditionSeq = conditionSeq; }
    public String getFieldName() { return fieldName; }
    public void setFieldName(String fieldName) { this.fieldName = fieldName; }
    public String getOperator() { return operator; }
    public void setOperator(String operator) { this.operator = operator; }
    public String getFieldValue() { return fieldValue; }
    public void setFieldValue(String fieldValue) { this.fieldValue = fieldValue; }
    public String getFieldValueMin() { return fieldValueMin; }
    public void setFieldValueMin(String fieldValueMin) { this.fieldValueMin = fieldValueMin; }
    public String getFieldValueMax() { return fieldValueMax; }
    public void setFieldValueMax(String fieldValueMax) { this.fieldValueMax = fieldValueMax; }
    public String getValueType() { return valueType; }
    public void setValueType(String valueType) { this.valueType = valueType; }
    public String getLogicOperator() { return logicOperator; }
    public void setLogicOperator(String logicOperator) { this.logicOperator = logicOperator; }
    public Integer getConditionGroup() { return conditionGroup; }
    public void setConditionGroup(Integer conditionGroup) { this.conditionGroup = conditionGroup; }
}

class ApprovalRuleApprover {
    private Long id;
    private Long ruleId;
    private Integer sequence;
    private String approverType;
    private Integer levelCount;
    private String approverIds;
    private Long roleId;
    private String approvalStrategy;

    // getters and setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getRuleId() { return ruleId; }
    public void setRuleId(Long ruleId) { this.ruleId = ruleId; }
    public Integer getSequence() { return sequence; }
    public void setSequence(Integer sequence) { this.sequence = sequence; }
    public String getApproverType() { return approverType; }
    public void setApproverType(String approverType) { this.approverType = approverType; }
    public Integer getLevelCount() { return levelCount; }
    public void setLevelCount(Integer levelCount) { this.levelCount = levelCount; }
    public String getApproverIds() { return approverIds; }
    public void setApproverIds(String approverIds) { this.approverIds = approverIds; }
    public Long getRoleId() { return roleId; }
    public void setRoleId(Long roleId) { this.roleId = roleId; }
    public String getApprovalStrategy() { return approvalStrategy; }
    public void setApprovalStrategy(String approvalStrategy) { this.approvalStrategy = approvalStrategy; }
}

// Mapper接口
interface ApprovalRuleMapper {
    List<ApprovalRuleMaster> findActiveRulesByType(String approvalType);
    List<ApprovalRuleCondition> findConditionsByRuleId(Long ruleId);
    List<ApprovalRuleApprover> findApproversByRuleId(Long ruleId);
}
