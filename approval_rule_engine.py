"""
通用审批规则匹配引擎 - Python版本
核心特点：
1. 完全配置驱动，不需要硬编码条件匹配逻辑
2. 支持多种操作符（=、>、>=、<、<=、BETWEEN、IN等）
3. 支持多规则匹配，返回所有符合条件的审批人
4. 支持复杂条件组合（AND、OR、条件组）
"""

import json
from typing import List, Dict, Any, Optional
from datetime import datetime, date
from decimal import Decimal
from collections import defaultdict
import re


class ApprovalRuleEngine:
    """审批规则引擎"""
    
    def __init__(self, db_connection):
        """
        初始化
        :param db_connection: 数据库连接对象
        """
        self.db = db_connection
    
    def match_rules(self, approval_type: str, context: Dict[str, Any]) -> List[Dict]:
        """
        匹配审批规则并返回所有匹配的审批人
        
        :param approval_type: 审批类型
        :param context: 审批上下文数据（key-value形式）
        :return: 匹配的审批规则列表
        """
        # 1. 查询该审批类型的所有启用规则
        rules = self._get_active_rules(approval_type)
        
        matched_rules = []
        
        # 2. 遍历规则进行匹配
        for rule in rules:
            # 获取规则的所有条件
            conditions = self._get_rule_conditions(rule['id'])
            
            # 检查规则是否匹配
            if self._evaluate_conditions(conditions, context):
                # 获取该规则的审批人配置
                approvers = self._get_rule_approvers(rule['id'])
                
                matched_rules.append({
                    'rule': rule,
                    'approvers': approvers
                })
                
                # 如果是FIRST模式，只返回第一条匹配的
                if rule['match_mode'] == 'FIRST':
                    break
        
        # 3. 按优先级排序
        matched_rules.sort(key=lambda x: x['rule']['priority'], reverse=True)
        
        return matched_rules
    
    def _evaluate_conditions(self, conditions: List[Dict], context: Dict[str, Any]) -> bool:
        """
        通用条件评估引擎（核心方法）
        支持复杂的条件组合逻辑
        """
        if not conditions:
            return True
        
        # 按条件组分组
        grouped_conditions = defaultdict(list)
        for condition in conditions:
            grouped_conditions[condition['condition_group']].append(condition)
        
        # 不同条件组之间是OR关系
        for group_conditions in grouped_conditions.values():
            if self._evaluate_condition_group(group_conditions, context):
                return True  # 任一组满足即可
        
        return False
    
    def _evaluate_condition_group(self, conditions: List[Dict], context: Dict[str, Any]) -> bool:
        """评估单个条件组（组内是AND或OR关系）"""
        result = True
        previous_logic = 'AND'
        
        for i, condition in enumerate(conditions):
            condition_result = self._evaluate_single_condition(condition, context)
            
            # 根据上一个逻辑运算符组合结果
            if previous_logic == 'AND':
                result = result and condition_result
            elif previous_logic == 'OR':
                result = result or condition_result
            
            # 保存当前条件的逻辑运算符，用于下一次
            if i < len(conditions) - 1:
                previous_logic = condition['logic_operator']
        
        return result
    
    def _evaluate_single_condition(self, condition: Dict, context: Dict[str, Any]) -> bool:
        """
        评估单个条件（核心：完全配置驱动，不需要硬编码）
        """
        field_name = condition['field_name']
        actual_value = context.get(field_name)
        
        # 如果字段不存在，根据操作符决定
        if actual_value is None:
            return condition['operator'] == 'IS_NULL'
        
        operator = condition['operator']
        value_type = condition['value_type']
        
        try:
            # 根据操作符执行不同的比较
            if operator in ['=', '==']:
                return self._compare_equal(actual_value, condition['field_value'], value_type)
            
            elif operator in ['!=', '<>']:
                return not self._compare_equal(actual_value, condition['field_value'], value_type)
            
            elif operator == '>':
                return self._compare_greater(actual_value, condition['field_value'], value_type)
            
            elif operator == '>=':
                return self._compare_greater_or_equal(actual_value, condition['field_value'], value_type)
            
            elif operator == '<':
                return self._compare_less(actual_value, condition['field_value'], value_type)
            
            elif operator == '<=':
                return self._compare_less_or_equal(actual_value, condition['field_value'], value_type)
            
            elif operator == 'BETWEEN':
                return self._compare_between(
                    actual_value,
                    condition['field_value_min'],
                    condition['field_value_max'],
                    value_type
                )
            
            elif operator == 'IN':
                return self._compare_in(actual_value, condition['field_value'], value_type)
            
            elif operator == 'NOT_IN':
                return not self._compare_in(actual_value, condition['field_value'], value_type)
            
            elif operator == 'LIKE':
                return self._compare_like(actual_value, condition['field_value'])
            
            elif operator == 'IS_NULL':
                return actual_value is None
            
            elif operator == 'IS_NOT_NULL':
                return actual_value is not None
            
            else:
                raise ValueError(f"不支持的操作符: {operator}")
        
        except Exception as e:
            # 条件评估失败，记录日志并返回False
            print(f"条件评估失败: {field_name} {operator} {condition.get('field_value')}, 错误: {e}")
            return False
    
    # ==================== 比较方法（根据数据类型自动转换） ====================
    
    def _compare_equal(self, actual: Any, expected: str, value_type: str) -> bool:
        """等于比较"""
        return self._compare_values(actual, expected, value_type) == 0
    
    def _compare_greater(self, actual: Any, expected: str, value_type: str) -> bool:
        """大于比较"""
        return self._compare_values(actual, expected, value_type) > 0
    
    def _compare_greater_or_equal(self, actual: Any, expected: str, value_type: str) -> bool:
        """大于等于比较"""
        return self._compare_values(actual, expected, value_type) >= 0
    
    def _compare_less(self, actual: Any, expected: str, value_type: str) -> bool:
        """小于比较"""
        return self._compare_values(actual, expected, value_type) < 0
    
    def _compare_less_or_equal(self, actual: Any, expected: str, value_type: str) -> bool:
        """小于等于比较"""
        return self._compare_values(actual, expected, value_type) <= 0
    
    def _compare_between(self, actual: Any, min_val: str, max_val: str, value_type: str) -> bool:
        """区间比较"""
        return (self._compare_values(actual, min_val, value_type) >= 0 and
                self._compare_values(actual, max_val, value_type) <= 0)
    
    def _compare_in(self, actual: Any, list_json: str, value_type: str) -> bool:
        """IN操作符比较"""
        try:
            values = json.loads(list_json) if isinstance(list_json, str) else list_json
            return str(actual) in [str(v) for v in values]
        except Exception:
            return False
    
    def _compare_like(self, actual: Any, pattern: str) -> bool:
        """LIKE操作符比较"""
        actual_str = str(actual)
        regex_pattern = pattern.replace('%', '.*')
        return re.match(regex_pattern, actual_str) is not None
    
    def _compare_values(self, actual: Any, expected: str, value_type: str) -> int:
        """
        通用值比较方法（根据value_type自动转换类型）
        返回：-1(小于), 0(等于), 1(大于)
        """
        value_type = value_type.upper()
        
        if value_type == 'NUMBER':
            actual_num = Decimal(str(actual))
            expected_num = Decimal(expected)
            if actual_num < expected_num:
                return -1
            elif actual_num > expected_num:
                return 1
            return 0
        
        elif value_type == 'DATE':
            actual_date = self._parse_date(actual)
            expected_date = self._parse_date(expected)
            if actual_date < expected_date:
                return -1
            elif actual_date > expected_date:
                return 1
            return 0
        
        elif value_type == 'BOOLEAN':
            actual_bool = self._parse_bool(actual)
            expected_bool = self._parse_bool(expected)
            return int(actual_bool) - int(expected_bool)
        
        else:  # STRING
            actual_str = str(actual)
            expected_str = str(expected)
            if actual_str < expected_str:
                return -1
            elif actual_str > expected_str:
                return 1
            return 0
    
    @staticmethod
    def _parse_date(value: Any) -> date:
        """解析日期"""
        if isinstance(value, date):
            return value
        if isinstance(value, datetime):
            return value.date()
        return datetime.strptime(str(value), '%Y-%m-%d').date()
    
    @staticmethod
    def _parse_bool(value: Any) -> bool:
        """解析布尔值"""
        if isinstance(value, bool):
            return value
        return str(value).lower() in ['true', '1', 'yes', 'y']
    
    # ==================== 数据库查询方法 ====================
    
    def _get_active_rules(self, approval_type: str) -> List[Dict]:
        """获取启用的规则"""
        cursor = self.db.cursor()
        cursor.execute("""
            SELECT id, rule_code, rule_name, approval_type, rule_group, 
                   match_mode, priority, is_active
            FROM approval_rule_master
            WHERE approval_type = %s AND is_active = 1
            ORDER BY priority DESC, id ASC
        """, (approval_type,))
        
        columns = [col[0] for col in cursor.description]
        return [dict(zip(columns, row)) for row in cursor.fetchall()]
    
    def _get_rule_conditions(self, rule_id: int) -> List[Dict]:
        """获取规则的所有条件"""
        cursor = self.db.cursor()
        cursor.execute("""
            SELECT id, rule_id, condition_seq, field_name, operator,
                   field_value, field_value_min, field_value_max,
                   value_type, logic_operator, condition_group
            FROM approval_rule_conditions
            WHERE rule_id = %s
            ORDER BY condition_seq ASC
        """, (rule_id,))
        
        columns = [col[0] for col in cursor.description]
        return [dict(zip(columns, row)) for row in cursor.fetchall()]
    
    def _get_rule_approvers(self, rule_id: int) -> List[Dict]:
        """获取规则的审批人配置"""
        cursor = self.db.cursor()
        cursor.execute("""
            SELECT id, rule_id, sequence, approver_type, level_count,
                   approver_ids, role_id, approval_strategy
            FROM approval_rule_approvers
            WHERE rule_id = %s
            ORDER BY sequence ASC
        """, (rule_id,))
        
        columns = [col[0] for col in cursor.description]
        return [dict(zip(columns, row)) for row in cursor.fetchall()]
    
    # ==================== 使用示例 ====================
    
    def get_approvers(self, approval_type: str, context: Dict[str, Any]) -> List[str]:
        """
        获取审批人列表
        
        :param approval_type: 审批类型
        :param context: 审批上下文数据
        :return: 审批人ID列表
        """
        matched_rules = self.match_rules(approval_type, context)
        
        all_approvers = []
        
        for matched_rule in matched_rules:
            for approver in matched_rule['approvers']:
                approver_type = approver['approver_type']
                
                if approver_type == 'LEVEL_UP':
                    # 获取N级上级
                    user_id = context.get('user_id')
                    manager = self._get_user_level_up_manager(user_id, approver['level_count'])
                    if manager:
                        all_approvers.append(manager)
                
                elif approver_type == 'SPECIFIC':
                    # 指定审批人
                    approver_ids = approver['approver_ids'].split(',')
                    all_approvers.extend(approver_ids)
                
                elif approver_type == 'ROLE':
                    # 根据角色获取用户
                    role_users = self._get_users_by_role(approver['role_id'])
                    all_approvers.extend(role_users)
                
                elif approver_type == 'DEPT_HEAD':
                    # 获取部门负责人
                    dept_id = context.get('department_id')
                    dept_head = self._get_department_head(dept_id)
                    if dept_head:
                        all_approvers.append(dept_head)
        
        # 去重
        return list(set(all_approvers))
    
    def _get_user_level_up_manager(self, user_id: int, level: int) -> Optional[str]:
        """获取用户的N级上级"""
        # TODO: 实现获取N级上级的逻辑
        pass
    
    def _get_users_by_role(self, role_id: int) -> List[str]:
        """根据角色获取用户列表"""
        # TODO: 实现根据角色获取用户的逻辑
        return []
    
    def _get_department_head(self, dept_id: int) -> Optional[str]:
        """获取部门负责人"""
        # TODO: 实现获取部门负责人的逻辑
        pass


# ==================== 使用示例 ====================

def example_usage():
    """使用示例"""
    import pymysql
    
    # 1. 创建数据库连接
    db = pymysql.connect(
        host='localhost',
        user='root',
        password='password',
        database='approval_db',
        cursorclass=pymysql.cursors.DictCursor
    )
    
    # 2. 创建规则引擎
    engine = ApprovalRuleEngine(db)
    
    # 3. 示例1：采购6000元的审批
    context = {
        'approval_type': '采购',
        'amount': 6000,
        'user_id': 1001,
        'department_id': 1001
    }
    
    approvers = engine.get_approvers('采购', context)
    print(f"采购6000元需要的审批人: {approvers}")
    # 预期输出：直接上级 + 财务角色
    
    # 4. 示例2：技术部4000元报销
    context = {
        'approval_type': '报销',
        'amount': 4000,
        'department_id': 1001,  # 技术部
        'user_id': 1002
    }
    
    approvers = engine.get_approvers('报销', context)
    print(f"技术部4000元报销需要的审批人: {approvers}")
    # 预期输出：直接上级 + 技术总监
    
    # 5. 示例3：查看匹配的规则详情
    matched_rules = engine.match_rules('采购', {'amount': 6000})
    for matched_rule in matched_rules:
        rule = matched_rule['rule']
        print(f"匹配规则: {rule['rule_name']} (优先级: {rule['priority']})")
        for approver in matched_rule['approvers']:
            print(f"  审批人类型: {approver['approver_type']}")
    
    db.close()


if __name__ == '__main__':
    example_usage()
