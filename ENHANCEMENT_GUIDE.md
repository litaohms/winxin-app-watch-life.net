# 审批规则引擎 - 完善功能指南

## 📦 新增内容概览

基于原有的审批规则引擎设计，新增了以下生产级功能模块：

### 1. 数据访问层
- ✅ `ApprovalRuleMapper.xml` - 完整的MyBatis Mapper配置

### 2. 业务逻辑层
- ✅ `ApprovalRuleService.java` - 规则管理Service
- ✅ `ApprovalRuleController.java` - RESTful API控制器
- ✅ `RuleTestRequest.java` - 规则测试请求VO
- ✅ `RuleTestResult.java` - 规则测试结果VO

### 3. 前端界面
- ✅ `ApprovalRuleConfig.vue` - Vue.js可视化配置界面

## 🎯 核心新功能

### 1. 规则管理API（完整的CRUD）

#### 1.1 查询规则
```bash
# 分页查询规则列表
GET /api/approval/rules?approvalType=采购&page=1&pageSize=20

# 根据ID查询规则详情
GET /api/approval/rules/{id}

# 根据规则编码查询
GET /api/approval/rules/code/{ruleCode}

# 根据审批类型查询
GET /api/approval/rules/by-type/{approvalType}
```

#### 1.2 创建和更新规则
```bash
# 创建新规则
POST /api/approval/rules
Content-Type: application/json

{
  "ruleMaster": {
    "ruleCode": "PURCHASE_001",
    "ruleName": "采购审批规则",
    "approvalType": "采购",
    "ruleGroup": "PURCHASE_MULTI",
    "matchMode": "GROUP",
    "priority": 10,
    "isActive": 1,
    "description": "采购审批规则"
  },
  "conditions": [
    {
      "conditionSeq": 1,
      "fieldName": "amount",
      "operator": ">=",
      "fieldValueMin": "5000",
      "valueType": "NUMBER",
      "logicOperator": "AND",
      "conditionGroup": 1
    }
  ],
  "approvers": [
    {
      "sequence": 1,
      "approverType": "LEVEL_UP",
      "levelCount": 1,
      "approvalStrategy": "ALL",
      "isRequired": 1
    }
  ]
}

# 更新规则
PUT /api/approval/rules/{id}
```

#### 1.3 删除和状态管理
```bash
# 删除规则
DELETE /api/approval/rules/{id}

# 批量删除
DELETE /api/approval/rules/batch
Content-Type: application/json
[1, 2, 3]

# 启用/禁用规则
PUT /api/approval/rules/{id}/status?isActive=1
```

### 2. 规则测试功能 ⭐ 核心新功能

在保存规则之前，可以先测试规则是否能正确匹配：

```bash
POST /api/approval/rules/test
Content-Type: application/json

{
  "approvalType": "采购",
  "context": {
    "amount": 6000,
    "department_id": 1001,
    "user_id": 1001
  }
}
```

**返回结果**：
```json
{
  "code": 200,
  "message": "success",
  "data": {
    "success": true,
    "message": "测试成功，匹配到 2 条规则",
    "approvalType": "采购",
    "context": {
      "amount": 6000,
      "department_id": 1001,
      "user_id": 1001
    },
    "matchedRules": [
      {
        "rule": {
          "ruleName": "采购-部门主管",
          "priority": 10
        },
        "approvers": [
          {
            "approverType": "LEVEL_UP",
            "levelCount": 1
          }
        ]
      },
      {
        "rule": {
          "ruleName": "采购-财务审核",
          "priority": 20
        },
        "approvers": [
          {
            "approverType": "ROLE",
            "roleId": 1001
          }
        ]
      }
    ],
    "matchCount": 2,
    "approvers": ["1001", "2001", "2002"],
    "approverCount": 3,
    "details": [
      "✓ 匹配规则: 采购-部门主管 (优先级: 10)",
      "  - 审批人: 1级上级",
      "✓ 匹配规则: 采购-财务审核 (优先级: 20)",
      "  - 审批人: 角色: 1001"
    ]
  }
}
```

**使用场景**：
- ✅ 配置规则后立即测试是否正确
- ✅ 验证规则的优先级设置
- ✅ 检查多规则匹配是否符合预期
- ✅ 调试规则配置问题

### 3. 规则冲突检测

检测新规则是否与现有规则冲突：

```bash
POST /api/approval/rules/check-conflict
Content-Type: application/json

{
  "excludeRuleId": 1,
  "approvalType": "采购",
  "fieldName": "amount",
  "operator": ">="
}
```

**返回结果**：返回所有可能冲突的规则列表

**使用场景**：
- 创建新规则时检测冲突
- 避免规则重复配置
- 优化规则优先级设置

### 4. 规则复制功能

快速复制现有规则并创建新规则：

```bash
POST /api/approval/rules/{id}/copy?newRuleCode=NEW_CODE&newRuleName=新规则名称
```

**使用场景**：
- 快速创建相似规则
- 基于现有规则修改参数
- 批量创建规则

### 5. 规则导入导出

#### 5.1 导出规则
```bash
# 导出所有规则
GET /api/approval/rules/export

# 导出特定类型的规则
GET /api/approval/rules/export?approvalType=采购
```

返回JSON格式的规则配置，可以保存为文件。

#### 5.2 导入规则
```bash
POST /api/approval/rules/import
Content-Type: application/json

[规则配置JSON数据]
```

**使用场景**：
- 跨环境迁移规则（开发→测试→生产）
- 规则备份和恢复
- 批量导入初始规则

### 6. 规则统计功能

```bash
GET /api/approval/rules/statistics
```

**返回信息**：
- 按审批类型统计规则数量
- 启用/禁用规则数量
- 最近创建的规则
- 规则使用频率（如果有日志）

### 7. 辅助查询API

```bash
# 获取所有审批类型
GET /api/approval/rules/types

# 获取支持的操作符列表
GET /api/approval/rules/operators

# 获取字段的可选值
GET /api/approval/rules/field-options/{fieldName}

# 检查规则编码是否可用
GET /api/approval/rules/check-code/{ruleCode}
```

## 🎨 可视化配置界面

### Vue.js组件功能

`ApprovalRuleConfig.vue` 提供了完整的可视化配置界面：

#### 主要功能：
1. **规则列表展示**
   - 分页展示所有规则
   - 支持按类型、关键词搜索
   - 快速启用/禁用规则
   - 显示规则优先级和匹配模式

2. **规则编辑器**
   - 表单化配置规则基本信息
   - 动态添加/删除条件
   - 可视化配置审批人
   - 实时验证配置正确性

3. **条件配置**
   - 下拉选择字段名
   - 智能选择操作符
   - 支持BETWEEN、IN等复杂操作符
   - 条件组配置（支持复杂逻辑）

4. **审批人配置**
   - 选择审批人类型（N级上级、指定人、角色等）
   - 配置审批顺序
   - 设置审批策略（全部通过、任一通过）
   - 标记必须/可选审批人

5. **规则测试工具**
   - 输入测试数据（JSON格式）
   - 查看匹配的规则
   - 显示具体的审批人
   - 展示匹配详情

6. **批量操作**
   - 批量删除规则
   - 规则导入导出
   - 规则复制

### 界面预览

```
┌─────────────────────────────────────────────┐
│ [新建规则] [导出] [导入] [测试]   [搜索...]  │
├─────────────────────────────────────────────┤
│ 规则列表                                     │
│ ┌─┬──────┬──────┬────┬────┬──────┬────┐   │
│ │☐│编码  │名称  │类型│优先│状态  │操作│   │
│ ├─┼──────┼──────┼────┼────┼──────┼────┤   │
│ │☐│PUR_1│采购1 │采购│ 10 │[ON] │编辑│   │
│ │☐│PUR_2│采购2 │采购│ 20 │[ON] │编辑│   │
│ └─┴──────┴──────┴────┴────┴──────┴────┘   │
│ 共2条 [上一页] 1 [下一页]                   │
└─────────────────────────────────────────────┘

点击"新建规则"后：
┌─────────────────────────────────────────────┐
│ 新建规则                              [X]    │
├─────────────────────────────────────────────┤
│ 【基本信息】                                 │
│ 规则编码: [________]  规则名称: [________] │
│ 审批类型: [采购 ▼]  规则组: [________]     │
│                                              │
│ 【条件配置】                    [+ 添加条件] │
│ ┌────┬──────┬────┬────┬──────┬────┐       │
│ │序号│字段  │操作│值  │类型  │操作│       │
│ ├────┼──────┼────┼────┼──────┼────┤       │
│ │ 1  │amount│>= │5000│NUMBER│删除│       │
│ └────┴──────┴────┴────┴──────┴────┘       │
│                                              │
│ 【审批人配置】                  [+ 添加审批] │
│ ┌────┬──────┬──────┬──────┬────┐         │
│ │序号│类型  │配置  │策略  │操作│         │
│ ├────┼──────┼──────┼──────┼────┤         │
│ │ 1  │N级上级│ 1级 │全部  │删除│         │
│ └────┴──────┴──────┴──────┴────┘         │
│                                              │
│                        [取消] [保存]         │
└─────────────────────────────────────────────┘
```

## 📝 MyBatis Mapper说明

### 主要查询方法

1. **基础CRUD**
   ```java
   // 查询
   List<ApprovalRuleMaster> findActiveRulesByType(String approvalType);
   List<ApprovalRuleCondition> findConditionsByRuleId(Long ruleId);
   List<ApprovalRuleApprover> findApproversByRuleId(Long ruleId);
   
   // 插入
   void insertRuleMaster(ApprovalRuleMaster master);
   void batchInsertConditions(List<ApprovalRuleCondition> conditions);
   void batchInsertApprovers(List<ApprovalRuleApprover> approvers);
   
   // 更新
   void updateRuleMaster(ApprovalRuleMaster master);
   void updateRuleStatus(Long id, Integer isActive, Long updatedBy);
   
   // 删除
   void deleteRule(Long id);
   void deleteConditionsByRuleId(Long ruleId);
   void deleteApproversByRuleId(Long ruleId);
   ```

2. **高级查询**
   ```java
   // 分页查询
   List<ApprovalRuleMaster> findRulesWithPagination(Map<String, Object> params);
   int countRules(Map<String, Object> params);
   
   // 完整规则查询（一次性加载主表、条件、审批人）
   List<ApprovalRuleMaster> findCompleteRulesByType(String approvalType);
   
   // 冲突检测
   List<ApprovalRuleMaster> findConflictRules(
       String approvalType, 
       String fieldName, 
       String operator, 
       Long excludeRuleId
   );
   
   // 统计查询
   List<Map<String, Object>> countRulesByType();
   List<ApprovalRuleMaster> findRecentRules(Integer limit);
   ```

## 🚀 快速集成

### Step 1: 添加依赖（pom.xml）
```xml
<dependencies>
    <!-- Spring Boot Web -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>
    
    <!-- MyBatis -->
    <dependency>
        <groupId>org.mybatis.spring.boot</groupId>
        <artifactId>mybatis-spring-boot-starter</artifactId>
        <version>2.2.0</version>
    </dependency>
    
    <!-- MySQL Driver -->
    <dependency>
        <groupId>mysql</groupId>
        <artifactId>mysql-connector-java</artifactId>
    </dependency>
    
    <!-- Jackson -->
    <dependency>
        <groupId>com.fasterxml.jackson.core</groupId>
        <artifactId>jackson-databind</artifactId>
    </dependency>
</dependencies>
```

### Step 2: 配置MyBatis（application.yml）
```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/approval_db?useUnicode=true&characterEncoding=utf8
    username: root
    password: your_password
    driver-class-name: com.mysql.cj.jdbc.Driver

mybatis:
  mapper-locations: classpath:mapper/*.xml
  type-aliases-package: com.example.approval.entity
  configuration:
    map-underscore-to-camel-case: true
    log-impl: org.apache.ibatis.logging.stdout.StdOutImpl
```

### Step 3: 创建Entity类
需要创建对应的实体类：
- `ApprovalRuleMaster.java`
- `ApprovalRuleCondition.java`
- `ApprovalRuleApprover.java`
- `MatchedRule.java`

### Step 4: 创建Mapper接口
```java
@Mapper
public interface ApprovalRuleMapper {
    // 将XML中定义的方法声明在这里
    List<ApprovalRuleMaster> findActiveRulesByType(String approvalType);
    List<ApprovalRuleCondition> findConditionsByRuleId(Long ruleId);
    // ... 其他方法
}
```

### Step 5: 启动应用
```bash
# 确保数据库已创建并执行了SQL脚本
mysql -u root -p approval_db < approval_rules_v2_enhanced.sql

# 启动Spring Boot应用
mvn spring-boot:run
```

### Step 6: 测试API
```bash
# 测试获取所有审批类型
curl http://localhost:8080/api/approval/rules/types

# 测试规则匹配
curl -X POST http://localhost:8080/api/approval/rules/test \
  -H "Content-Type: application/json" \
  -d '{
    "approvalType": "采购",
    "context": {
      "amount": 6000,
      "user_id": 1001
    }
  }'
```

### Step 7: 集成前端界面
```bash
# 安装Vue.js和Element UI
npm install vue element-ui axios

# 将ApprovalRuleConfig.vue放到你的Vue项目中
# 在路由中注册组件
```

## 🎯 使用示例

### 示例1：创建一个采购规则

```java
@Autowired
private ApprovalRuleService ruleService;

public void createPurchaseRule() {
    // 创建规则主表
    ApprovalRuleMaster master = new ApprovalRuleMaster();
    master.setRuleCode("PURCHASE_HIGH");
    master.setRuleName("高额采购审批");
    master.setApprovalType("采购");
    master.setRuleGroup("PURCHASE_MULTI");
    master.setMatchMode("GROUP");
    master.setPriority(30);
    master.setIsActive(1);
    
    // 创建条件：金额 >= 50000
    ApprovalRuleCondition condition = new ApprovalRuleCondition();
    condition.setConditionSeq(1);
    condition.setFieldName("amount");
    condition.setOperator(">=");
    condition.setFieldValueMin("50000");
    condition.setValueType("NUMBER");
    condition.setLogicOperator("AND");
    condition.setConditionGroup(1);
    
    // 创建审批人：总经理
    ApprovalRuleApprover approver = new ApprovalRuleApprover();
    approver.setSequence(1);
    approver.setApproverType("SPECIFIC");
    approver.setApproverIds("9999");
    approver.setApprovalStrategy("ALL");
    approver.setIsRequired(1);
    
    // 组装请求
    RuleCreateRequest request = new RuleCreateRequest();
    request.setRuleMaster(master);
    request.setConditions(List.of(condition));
    request.setApprovers(List.of(approver));
    
    // 保存
    Long ruleId = ruleService.createRule(request);
    System.out.println("规则创建成功，ID: " + ruleId);
}
```

### 示例2：测试规则匹配

```java
public void testRuleMatching() {
    // 构建测试数据
    Map<String, Object> context = new HashMap<>();
    context.put("amount", 60000);
    context.put("user_id", 1001);
    context.put("department_id", 1001);
    
    // 测试匹配
    RuleTestResult result = ruleService.testRuleMatching("采购", context);
    
    // 输出结果
    System.out.println("匹配成功: " + result.isSuccess());
    System.out.println("匹配规则数: " + result.getMatchCount());
    System.out.println("审批人数: " + result.getApproverCount());
    System.out.println("审批人列表: " + result.getApprovers());
    
    // 输出详情
    for (String detail : result.getDetails()) {
        System.out.println(detail);
    }
}
```

## 📊 数据流程图

```
用户请求 → Controller → Service → Engine → Mapper → Database
   ↓           ↓          ↓        ↓        ↓          ↓
 前端界面   API接口   业务逻辑  规则匹配  数据访问   规则数据
```

### 典型请求流程：

1. **创建规则**
   ```
   Vue组件 → POST /api/rules → Service.createRule() 
   → Mapper.insertRuleMaster() → 数据库
   ```

2. **测试规则**
   ```
   Vue组件 → POST /api/rules/test → Service.testRuleMatching()
   → Engine.matchRules() → Mapper.findActiveRulesByType() 
   → 返回匹配结果
   ```

3. **获取审批人**
   ```
   业务代码 → Engine.getApprovers(type, context)
   → Engine.matchRules() → 评估条件 → 返回审批人列表
   ```

## 🔧 扩展建议

### 1. 添加规则变更日志
记录每次规则变更的历史，用于审计和回滚。

### 2. 添加规则生效时间
支持规则的定时生效和失效。

### 3. 添加规则使用统计
记录每条规则的匹配次数，优化规则配置。

### 4. 添加规则模板
预定义常用规则模板，快速创建规则。

### 5. 添加规则可视化流程图
使用流程图展示审批流程。

## 📚 相关文档

- [APPROVAL_README.md](APPROVAL_README.md) - 主文档
- [APPROVAL_RULE_ENGINE_GUIDE.md](APPROVAL_RULE_ENGINE_GUIDE.md) - 引擎使用指南
- [SOLUTION_COMPARISON.md](SOLUTION_COMPARISON.md) - 方案对比
- [INDEX.md](INDEX.md) - 文档索引

## 🎉 总结

通过这次完善，我们添加了：
1. ✅ 完整的MyBatis数据访问层
2. ✅ RESTful API控制器（15+个接口）
3. ✅ 规则管理Service（包含测试、冲突检测等）
4. ✅ Vue.js可视化配置界面
5. ✅ 规则测试功能
6. ✅ 规则导入导出功能
7. ✅ 规则复制和统计功能

现在这是一个**生产级完整的审批规则引擎系统**！🚀
