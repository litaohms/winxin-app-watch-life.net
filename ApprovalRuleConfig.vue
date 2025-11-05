<template>
  <div class="approval-rule-config">
    <!-- 顶部工具栏 -->
    <div class="toolbar">
      <el-button type="primary" icon="el-icon-plus" @click="handleCreate">新建规则</el-button>
      <el-button icon="el-icon-download" @click="handleExport">导出规则</el-button>
      <el-button icon="el-icon-upload2" @click="handleImport">导入规则</el-button>
      <el-button icon="el-icon-data-analysis" @click="showTestDialog = true">测试规则</el-button>
      
      <div class="search-box">
        <el-select v-model="searchParams.approvalType" clearable placeholder="审批类型" style="width: 150px">
          <el-option v-for="type in approvalTypes" :key="type" :label="type" :value="type"></el-option>
        </el-select>
        <el-input v-model="searchParams.keyword" placeholder="规则名称/编码" style="width: 200px; margin-left: 10px">
          <el-button slot="append" icon="el-icon-search" @click="loadRules"></el-button>
        </el-input>
      </div>
    </div>

    <!-- 规则列表 -->
    <el-table :data="rules" border stripe v-loading="loading">
      <el-table-column type="selection" width="55"></el-table-column>
      <el-table-column prop="ruleCode" label="规则编码" width="150"></el-table-column>
      <el-table-column prop="ruleName" label="规则名称" width="200"></el-table-column>
      <el-table-column prop="approvalType" label="审批类型" width="120"></el-table-column>
      <el-table-column prop="ruleGroup" label="规则组" width="150"></el-table-column>
      <el-table-column prop="matchMode" label="匹配模式" width="100">
        <template slot-scope="scope">
          <el-tag v-if="scope.row.matchMode === 'FIRST'" size="small">第一条</el-tag>
          <el-tag v-else-if="scope.row.matchMode === 'GROUP'" type="success" size="small">分组</el-tag>
          <el-tag v-else type="info" size="small">全部</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="priority" label="优先级" width="80" sortable></el-table-column>
      <el-table-column prop="isActive" label="状态" width="80">
        <template slot-scope="scope">
          <el-switch v-model="scope.row.isActive" :active-value="1" :inactive-value="0"
            @change="handleStatusChange(scope.row)">
          </el-switch>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="250" fixed="right">
        <template slot-scope="scope">
          <el-button type="text" icon="el-icon-view" @click="handleView(scope.row)">查看</el-button>
          <el-button type="text" icon="el-icon-edit" @click="handleEdit(scope.row)">编辑</el-button>
          <el-button type="text" icon="el-icon-copy-document" @click="handleCopy(scope.row)">复制</el-button>
          <el-button type="text" icon="el-icon-delete" @click="handleDelete(scope.row)" style="color: #F56C6C">
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 分页 -->
    <el-pagination
      @size-change="handleSizeChange"
      @current-change="handlePageChange"
      :current-page="pagination.page"
      :page-sizes="[10, 20, 50, 100]"
      :page-size="pagination.pageSize"
      :total="pagination.total"
      layout="total, sizes, prev, pager, next, jumper"
      style="margin-top: 20px; text-align: right">
    </el-pagination>

    <!-- 规则编辑对话框 -->
    <el-dialog :title="dialogTitle" :visible.sync="showDialog" width="80%" :close-on-click-modal="false">
      <el-form :model="currentRule" :rules="formRules" ref="ruleForm" label-width="120px">
        <!-- 基本信息 -->
        <el-card shadow="never" style="margin-bottom: 20px">
          <div slot="header"><strong>基本信息</strong></div>
          <el-row :gutter="20">
            <el-col :span="12">
              <el-form-item label="规则编码" prop="ruleMaster.ruleCode">
                <el-input v-model="currentRule.ruleMaster.ruleCode" placeholder="请输入规则编码"></el-input>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="规则名称" prop="ruleMaster.ruleName">
                <el-input v-model="currentRule.ruleMaster.ruleName" placeholder="请输入规则名称"></el-input>
              </el-form-item>
            </el-col>
          </el-row>
          <el-row :gutter="20">
            <el-col :span="8">
              <el-form-item label="审批类型" prop="ruleMaster.approvalType">
                <el-select v-model="currentRule.ruleMaster.approvalType" placeholder="请选择审批类型" style="width: 100%">
                  <el-option v-for="type in approvalTypes" :key="type" :label="type" :value="type"></el-option>
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="规则组" prop="ruleMaster.ruleGroup">
                <el-input v-model="currentRule.ruleMaster.ruleGroup" placeholder="相同规则组可同时生效"></el-input>
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="匹配模式" prop="ruleMaster.matchMode">
                <el-select v-model="currentRule.ruleMaster.matchMode" placeholder="请选择匹配模式" style="width: 100%">
                  <el-option label="第一条匹配" value="FIRST"></el-option>
                  <el-option label="分组匹配" value="GROUP"></el-option>
                  <el-option label="全部匹配" value="ALL"></el-option>
                </el-select>
              </el-form-item>
            </el-col>
          </el-row>
          <el-row :gutter="20">
            <el-col :span="12">
              <el-form-item label="优先级" prop="ruleMaster.priority">
                <el-input-number v-model="currentRule.ruleMaster.priority" :min="0" :max="999" 
                  style="width: 100%"></el-input-number>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="状态">
                <el-radio-group v-model="currentRule.ruleMaster.isActive">
                  <el-radio :label="1">启用</el-radio>
                  <el-radio :label="0">禁用</el-radio>
                </el-radio-group>
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item label="规则描述">
            <el-input v-model="currentRule.ruleMaster.description" type="textarea" :rows="2" 
              placeholder="请输入规则描述"></el-input>
          </el-form-item>
        </el-card>

        <!-- 条件配置 -->
        <el-card shadow="never" style="margin-bottom: 20px">
          <div slot="header">
            <strong>条件配置</strong>
            <el-button type="text" icon="el-icon-plus" @click="addCondition" style="float: right">添加条件</el-button>
          </div>
          <el-table :data="currentRule.conditions" border size="small">
            <el-table-column prop="conditionSeq" label="序号" width="60"></el-table-column>
            <el-table-column label="字段名" width="150">
              <template slot-scope="scope">
                <el-select v-model="scope.row.fieldName" placeholder="选择字段" size="small">
                  <el-option label="金额(amount)" value="amount"></el-option>
                  <el-option label="部门(department_id)" value="department_id"></el-option>
                  <el-option label="天数(days)" value="days"></el-option>
                  <el-option label="用户级别(user_level)" value="user_level"></el-option>
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="操作符" width="120">
              <template slot-scope="scope">
                <el-select v-model="scope.row.operator" placeholder="选择操作符" size="small">
                  <el-option label="等于(=)" value="="></el-option>
                  <el-option label="不等于(!=)" value="!="></el-option>
                  <el-option label="大于(>)" value=">"></el-option>
                  <el-option label="大于等于(>=)" value=">="></el-option>
                  <el-option label="小于(<)" value="<"></el-option>
                  <el-option label="小于等于(<=)" value="<="></el-option>
                  <el-option label="区间(BETWEEN)" value="BETWEEN"></el-option>
                  <el-option label="包含(IN)" value="IN"></el-option>
                  <el-option label="不包含(NOT_IN)" value="NOT_IN"></el-option>
                  <el-option label="模糊匹配(LIKE)" value="LIKE"></el-option>
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="值" width="250">
              <template slot-scope="scope">
                <el-input v-if="scope.row.operator === 'BETWEEN'" v-model="scope.row.fieldValueMin" 
                  placeholder="最小值" size="small" style="width: 100px"></el-input>
                <span v-if="scope.row.operator === 'BETWEEN'" style="margin: 0 5px">~</span>
                <el-input v-if="scope.row.operator === 'BETWEEN'" v-model="scope.row.fieldValueMax" 
                  placeholder="最大值" size="small" style="width: 100px"></el-input>
                <el-input v-else v-model="scope.row.fieldValue" placeholder="值" size="small"></el-input>
              </template>
            </el-table-column>
            <el-table-column label="数据类型" width="120">
              <template slot-scope="scope">
                <el-select v-model="scope.row.valueType" size="small">
                  <el-option label="数字" value="NUMBER"></el-option>
                  <el-option label="字符串" value="STRING"></el-option>
                  <el-option label="日期" value="DATE"></el-option>
                  <el-option label="布尔" value="BOOLEAN"></el-option>
                  <el-option label="JSON" value="JSON"></el-option>
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="逻辑关系" width="100">
              <template slot-scope="scope">
                <el-select v-model="scope.row.logicOperator" size="small">
                  <el-option label="AND" value="AND"></el-option>
                  <el-option label="OR" value="OR"></el-option>
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="条件组" width="80">
              <template slot-scope="scope">
                <el-input-number v-model="scope.row.conditionGroup" :min="1" size="small" 
                  controls-position="right"></el-input-number>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="80">
              <template slot-scope="scope">
                <el-button type="text" icon="el-icon-delete" @click="removeCondition(scope.$index)" 
                  style="color: #F56C6C">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>

        <!-- 审批人配置 -->
        <el-card shadow="never">
          <div slot="header">
            <strong>审批人配置</strong>
            <el-button type="text" icon="el-icon-plus" @click="addApprover" style="float: right">添加审批人</el-button>
          </div>
          <el-table :data="currentRule.approvers" border size="small">
            <el-table-column prop="sequence" label="审批顺序" width="80"></el-table-column>
            <el-table-column label="审批人类型" width="150">
              <template slot-scope="scope">
                <el-select v-model="scope.row.approverType" placeholder="选择类型" size="small">
                  <el-option label="N级上级" value="LEVEL_UP"></el-option>
                  <el-option label="指定人" value="SPECIFIC"></el-option>
                  <el-option label="角色" value="ROLE"></el-option>
                  <el-option label="部门负责人" value="DEPT_HEAD"></el-option>
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="配置" width="300">
              <template slot-scope="scope">
                <el-input-number v-if="scope.row.approverType === 'LEVEL_UP'" v-model="scope.row.levelCount" 
                  :min="1" :max="10" size="small" placeholder="级别"></el-input-number>
                <el-input v-else-if="scope.row.approverType === 'SPECIFIC'" v-model="scope.row.approverIds" 
                  placeholder="审批人ID，多个用逗号分隔" size="small"></el-input>
                <el-input-number v-else-if="scope.row.approverType === 'ROLE'" v-model="scope.row.roleId" 
                  size="small" placeholder="角色ID"></el-input-number>
              </template>
            </el-table-column>
            <el-table-column label="审批策略" width="120">
              <template slot-scope="scope">
                <el-select v-model="scope.row.approvalStrategy" size="small">
                  <el-option label="全部通过" value="ALL"></el-option>
                  <el-option label="任一通过" value="ANY"></el-option>
                  <el-option label="多数通过" value="MAJORITY"></el-option>
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="是否必须" width="100">
              <template slot-scope="scope">
                <el-switch v-model="scope.row.isRequired" :active-value="1" :inactive-value="0" size="small">
                </el-switch>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="80">
              <template slot-scope="scope">
                <el-button type="text" icon="el-icon-delete" @click="removeApprover(scope.$index)" 
                  style="color: #F56C6C">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-form>

      <div slot="footer">
        <el-button @click="showDialog = false">取消</el-button>
        <el-button type="primary" @click="handleSave" :loading="saving">保存</el-button>
      </div>
    </el-dialog>

    <!-- 规则测试对话框 -->
    <el-dialog title="规则测试" :visible.sync="showTestDialog" width="60%">
      <el-form :model="testParams" label-width="120px">
        <el-form-item label="审批类型">
          <el-select v-model="testParams.approvalType" placeholder="请选择审批类型">
            <el-option v-for="type in approvalTypes" :key="type" :label="type" :value="type"></el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="测试数据">
          <el-input v-model="testParamsJson" type="textarea" :rows="6" 
            placeholder='请输入JSON格式的测试数据，例如：{"amount": 6000, "department_id": 1001}'></el-input>
        </el-form-item>
      </el-form>

      <!-- 测试结果 -->
      <el-card v-if="testResult" shadow="never" style="margin-top: 20px">
        <div slot="header"><strong>测试结果</strong></div>
        <el-alert :title="testResult.message" :type="testResult.success ? 'success' : 'error'" 
          :closable="false" style="margin-bottom: 15px"></el-alert>
        
        <div v-if="testResult.success">
          <p><strong>匹配规则数：</strong>{{ testResult.matchCount }}</p>
          <p><strong>审批人数：</strong>{{ testResult.approverCount }}</p>
          <p><strong>审批人列表：</strong>{{ testResult.approvers.join(', ') }}</p>
          
          <el-divider></el-divider>
          
          <div><strong>匹配详情：</strong></div>
          <ul>
            <li v-for="(detail, index) in testResult.details" :key="index" style="margin: 5px 0">
              {{ detail }}
            </li>
          </ul>
        </div>
      </el-card>

      <div slot="footer">
        <el-button @click="showTestDialog = false">关闭</el-button>
        <el-button type="primary" @click="handleTest" :loading="testing">开始测试</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
import axios from 'axios';

export default {
  name: 'ApprovalRuleConfig',
  data() {
    return {
      loading: false,
      saving: false,
      testing: false,
      rules: [],
      approvalTypes: ['请假', '报销', '采购', '合同'],
      searchParams: {
        approvalType: '',
        ruleGroup: '',
        isActive: null,
        keyword: ''
      },
      pagination: {
        page: 1,
        pageSize: 20,
        total: 0
      },
      showDialog: false,
      dialogTitle: '新建规则',
      currentRule: this.getEmptyRule(),
      formRules: {
        'ruleMaster.ruleCode': [
          { required: true, message: '请输入规则编码', trigger: 'blur' }
        ],
        'ruleMaster.ruleName': [
          { required: true, message: '请输入规则名称', trigger: 'blur' }
        ],
        'ruleMaster.approvalType': [
          { required: true, message: '请选择审批类型', trigger: 'change' }
        ]
      },
      showTestDialog: false,
      testParams: {
        approvalType: '',
        context: {}
      },
      testParamsJson: '{"amount": 6000, "department_id": 1001, "user_id": 1001}',
      testResult: null
    };
  },
  created() {
    this.loadRules();
  },
  methods: {
    // 加载规则列表
    async loadRules() {
      this.loading = true;
      try {
        const params = {
          ...this.searchParams,
          page: this.pagination.page,
          pageSize: this.pagination.pageSize
        };
        const response = await axios.get('/api/approval/rules', { params });
        this.rules = response.data.data.list;
        this.pagination.total = response.data.data.total;
      } catch (error) {
        this.$message.error('加载规则失败: ' + error.message);
      } finally {
        this.loading = false;
      }
    },

    // 新建规则
    handleCreate() {
      this.dialogTitle = '新建规则';
      this.currentRule = this.getEmptyRule();
      this.showDialog = true;
    },

    // 编辑规则
    async handleEdit(row) {
      this.dialogTitle = '编辑规则';
      try {
        const response = await axios.get(`/api/approval/rules/${row.id}`);
        this.currentRule = response.data.data;
        this.showDialog = true;
      } catch (error) {
        this.$message.error('加载规则详情失败: ' + error.message);
      }
    },

    // 查看规则
    handleView(row) {
      this.handleEdit(row);
      // 设置表单为只读模式
      this.$nextTick(() => {
        this.$refs.ruleForm.$el.querySelectorAll('input, textarea, select').forEach(el => {
          el.disabled = true;
        });
      });
    },

    // 保存规则
    async handleSave() {
      try {
        await this.$refs.ruleForm.validate();
        this.saving = true;
        
        const url = this.currentRule.ruleMaster.id 
          ? `/api/approval/rules/${this.currentRule.ruleMaster.id}`
          : '/api/approval/rules';
        const method = this.currentRule.ruleMaster.id ? 'put' : 'post';
        
        await axios[method](url, this.currentRule);
        
        this.$message.success('保存成功');
        this.showDialog = false;
        this.loadRules();
      } catch (error) {
        if (error.message) {
          this.$message.error('保存失败: ' + error.message);
        }
      } finally {
        this.saving = false;
      }
    },

    // 删除规则
    async handleDelete(row) {
      try {
        await this.$confirm('确认删除该规则吗？', '提示', {
          confirmButtonText: '确定',
          cancelButtonText: '取消',
          type: 'warning'
        });
        
        await axios.delete(`/api/approval/rules/${row.id}`);
        this.$message.success('删除成功');
        this.loadRules();
      } catch (error) {
        if (error !== 'cancel') {
          this.$message.error('删除失败: ' + error.message);
        }
      }
    },

    // 复制规则
    async handleCopy(row) {
      try {
        const { value: newRuleCode } = await this.$prompt('请输入新规则编码', '复制规则');
        if (!newRuleCode) return;
        
        await axios.post(`/api/approval/rules/${row.id}/copy`, null, {
          params: {
            newRuleCode,
            newRuleName: row.ruleName + ' (复制)'
          }
        });
        
        this.$message.success('复制成功');
        this.loadRules();
      } catch (error) {
        if (error !== 'cancel') {
          this.$message.error('复制失败: ' + error.message);
        }
      }
    },

    // 切换规则状态
    async handleStatusChange(row) {
      try {
        await axios.put(`/api/approval/rules/${row.id}/status`, null, {
          params: { isActive: row.isActive }
        });
        this.$message.success(row.isActive ? '规则已启用' : '规则已禁用');
      } catch (error) {
        this.$message.error('操作失败: ' + error.message);
        row.isActive = row.isActive === 1 ? 0 : 1; // 回滚
      }
    },

    // 测试规则
    async handleTest() {
      try {
        this.testParams.context = JSON.parse(this.testParamsJson);
        this.testing = true;
        
        const response = await axios.post('/api/approval/rules/test', this.testParams);
        this.testResult = response.data.data;
      } catch (error) {
        this.$message.error('测试失败: ' + error.message);
      } finally {
        this.testing = false;
      }
    },

    // 导出规则
    async handleExport() {
      try {
        const response = await axios.get('/api/approval/rules/export', {
          params: { approvalType: this.searchParams.approvalType }
        });
        
        const blob = new Blob([response.data.data], { type: 'application/json' });
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `approval_rules_${Date.now()}.json`;
        a.click();
        
        this.$message.success('导出成功');
      } catch (error) {
        this.$message.error('导出失败: ' + error.message);
      }
    },

    // 导入规则
    handleImport() {
      // TODO: 实现文件上传和导入功能
      this.$message.info('导入功能待实现');
    },

    // 添加条件
    addCondition() {
      const seq = this.currentRule.conditions.length + 1;
      this.currentRule.conditions.push({
        conditionSeq: seq,
        fieldName: '',
        operator: '=',
        fieldValue: '',
        fieldValueMin: '',
        fieldValueMax: '',
        valueType: 'STRING',
        logicOperator: 'AND',
        conditionGroup: 1
      });
    },

    // 删除条件
    removeCondition(index) {
      this.currentRule.conditions.splice(index, 1);
      // 重新编号
      this.currentRule.conditions.forEach((item, idx) => {
        item.conditionSeq = idx + 1;
      });
    },

    // 添加审批人
    addApprover() {
      const seq = this.currentRule.approvers.length + 1;
      this.currentRule.approvers.push({
        sequence: seq,
        approverType: 'LEVEL_UP',
        levelCount: 1,
        approverIds: '',
        roleId: null,
        approvalStrategy: 'ALL',
        isRequired: 1
      });
    },

    // 删除审批人
    removeApprover(index) {
      this.currentRule.approvers.splice(index, 1);
      // 重新编号
      this.currentRule.approvers.forEach((item, idx) => {
        item.sequence = idx + 1;
      });
    },

    // 分页切换
    handlePageChange(page) {
      this.pagination.page = page;
      this.loadRules();
    },

    handleSizeChange(pageSize) {
      this.pagination.pageSize = pageSize;
      this.pagination.page = 1;
      this.loadRules();
    },

    // 获取空规则对象
    getEmptyRule() {
      return {
        ruleMaster: {
          ruleCode: '',
          ruleName: '',
          approvalType: '',
          ruleGroup: '',
          matchMode: 'GROUP',
          priority: 10,
          isActive: 1,
          description: ''
        },
        conditions: [],
        approvers: []
      };
    }
  }
};
</script>

<style scoped>
.approval-rule-config {
  padding: 20px;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.search-box {
  display: flex;
  align-items: center;
}
</style>
