package com.example.approval.vo;

import com.example.approval.entity.MatchedRule;

import java.util.List;
import java.util.Map;

/**
 * 规则测试结果
 * 返回匹配的规则和审批人信息
 */
public class RuleTestResult {
    
    /**
     * 测试是否成功
     */
    private boolean success;
    
    /**
     * 消息
     */
    private String message;
    
    /**
     * 审批类型
     */
    private String approvalType;
    
    /**
     * 测试上下文
     */
    private Map<String, Object> context;
    
    /**
     * 匹配的规则列表
     */
    private List<MatchedRule> matchedRules;
    
    /**
     * 匹配的规则数量
     */
    private int matchCount;
    
    /**
     * 审批人列表
     */
    private List<String> approvers;
    
    /**
     * 审批人数量
     */
    private int approverCount;
    
    /**
     * 匹配详情（可读的描述）
     */
    private List<String> details;

    // Getters and Setters
    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getApprovalType() {
        return approvalType;
    }

    public void setApprovalType(String approvalType) {
        this.approvalType = approvalType;
    }

    public Map<String, Object> getContext() {
        return context;
    }

    public void setContext(Map<String, Object> context) {
        this.context = context;
    }

    public List<MatchedRule> getMatchedRules() {
        return matchedRules;
    }

    public void setMatchedRules(List<MatchedRule> matchedRules) {
        this.matchedRules = matchedRules;
    }

    public int getMatchCount() {
        return matchCount;
    }

    public void setMatchCount(int matchCount) {
        this.matchCount = matchCount;
    }

    public List<String> getApprovers() {
        return approvers;
    }

    public void setApprovers(List<String> approvers) {
        this.approvers = approvers;
    }

    public int getApproverCount() {
        return approverCount;
    }

    public void setApproverCount(int approverCount) {
        this.approverCount = approverCount;
    }

    public List<String> getDetails() {
        return details;
    }

    public void setDetails(List<String> details) {
        this.details = details;
    }
}
