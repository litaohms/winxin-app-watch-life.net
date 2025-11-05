package com.example.approval.vo;

import java.util.Map;

/**
 * 规则测试请求
 * 用于模拟审批场景，测试规则匹配
 */
public class RuleTestRequest {
    
    /**
     * 审批类型
     */
    private String approvalType;
    
    /**
     * 测试上下文数据
     * 例如：{"amount": 6000, "department_id": 1001, "user_id": 1001}
     */
    private Map<String, Object> context;
    
    /**
     * 是否显示详细信息
     */
    private Boolean showDetails = true;

    // Getters and Setters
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

    public Boolean getShowDetails() {
        return showDetails;
    }

    public void setShowDetails(Boolean showDetails) {
        this.showDetails = showDetails;
    }
}
