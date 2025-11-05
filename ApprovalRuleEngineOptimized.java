package com.example.approval.engine;

import com.example.approval.entity.*;
import com.example.approval.mapper.ApprovalRuleMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * 审批规则引擎 - 高并发优化版本
 * 
 * 核心优化点：
 * 1. 多级缓存（本地缓存 + Redis）
 * 2. 分布式锁（避免缓存穿透）
 * 3. 限流保护
 * 4. 批量查询优化
 * 5. 异步处理
 * 6. 连接池优化
 * 7. 性能监控
 */
@Slf4j
@Service
public class ApprovalRuleEngineOptimized {

    @Autowired
    private ApprovalRuleMapper ruleMapper;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private RedissonClient redissonClient;

    @Autowired
    private RateLimiterRegistry rateLimiterRegistry;

    @Autowired
    private ObjectMapper objectMapper;

    // 本地缓存（Caffeine）
    private com.github.benmanes.caffeine.cache.Cache<String, List<ApprovalRuleMaster>> localCache;

    // 异步线程池
    private ExecutorService executorService;

    // 限流器
    private RateLimiter rateLimiter;

    // Redis缓存Key前缀
    private static final String CACHE_KEY_PREFIX = "approval:rule:";
    private static final String CACHE_KEY_SNAPSHOT = "approval:snapshot:";
    private static final String LOCK_KEY_PREFIX = "approval:lock:";

    // 缓存过期时间（秒）
    private static final int CACHE_EXPIRE_SECONDS = 600;
    private static final int LOCAL_CACHE_MAX_SIZE = 5000;

    @PostConstruct
    public void init() {
        // 初始化本地缓存
        localCache = com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
                .maximumSize(LOCAL_CACHE_MAX_SIZE)
                .expireAfterWrite(10, TimeUnit.MINUTES)
                .recordStats()
                .build();

        // 初始化异步线程池
        executorService = new ThreadPoolExecutor(
                10, 20, 60L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(1000),
                new ThreadPoolExecutor.CallerRunsPolicy()
        );

        // 初始化限流器
        rateLimiter = rateLimiterRegistry.rateLimiter("approval-rule-engine");

        log.info("审批规则引擎初始化完成 - 高并发优化版本");
    }

    /**
     * 匹配审批规则并返回所有匹配的审批人
     * 核心方法 - 带限流保护和多级缓存
     * 
     * @param approvalType 审批类型
     * @param context 审批上下文数据
     * @return 匹配的审批规则列表
     */
    public List<MatchedRule> matchRules(String approvalType, Map<String, Object> context) {
        // 1. 限流保护
        if (!rateLimiter.acquirePermission()) {
            log.warn("请求被限流: approvalType={}", approvalType);
            throw new RuntimeException("系统繁忙，请稍后重试");
        }

        long startTime = System.currentTimeMillis();
        try {
            // 2. 查询规则（带缓存）
            List<ApprovalRuleMaster> rules = getActiveRulesWithCache(approvalType);

            if (rules == null || rules.isEmpty()) {
                log.debug("未找到规则: approvalType={}", approvalType);
                return Collections.emptyList();
            }

            // 3. 匹配规则
            List<MatchedRule> matchedRules = new ArrayList<>();
            for (ApprovalRuleMaster rule : rules) {
                // 获取规则的条件（带缓存）
                List<ApprovalRuleCondition> conditions = getRuleConditionsWithCache(rule.getId());

                // 评估条件
                if (evaluateConditions(conditions, context)) {
                    // 获取审批人（带缓存）
                    List<ApprovalRuleApprover> approvers = getRuleApproversWithCache(rule.getId());

                    MatchedRule matchedRule = new MatchedRule();
                    matchedRule.setRule(rule);
                    matchedRule.setApprovers(approvers);
                    matchedRules.add(matchedRule);

                    // 如果是FIRST模式，只返回第一条
                    if ("FIRST".equals(rule.getMatchMode())) {
                        break;
                    }
                }
            }

            // 4. 按优先级排序
            matchedRules.sort(Comparator.comparing(r -> r.getRule().getPriority(), Comparator.reverseOrder()));

            long cost = System.currentTimeMillis() - startTime;
            log.debug("规则匹配完成: approvalType={}, 匹配数={}, 耗时={}ms", 
                     approvalType, matchedRules.size(), cost);

            // 慢查询告警
            if (cost > 100) {
                log.warn("慢查询告警: approvalType={}, 耗时={}ms", approvalType, cost);
            }

            return matchedRules;

        } catch (Exception e) {
            log.error("规则匹配失败: approvalType={}, error={}", approvalType, e.getMessage(), e);
            throw new RuntimeException("规则匹配失败: " + e.getMessage());
        }
    }

    /**
     * 获取生效规则 - 多级缓存
     * L1: 本地缓存（Caffeine）
     * L2: Redis缓存
     * L3: 数据库查询
     */
    private List<ApprovalRuleMaster> getActiveRulesWithCache(String approvalType) {
        String cacheKey = CACHE_KEY_PREFIX + "type:" + approvalType;

        // L1: 本地缓存
        List<ApprovalRuleMaster> rules = localCache.getIfPresent(cacheKey);
        if (rules != null) {
            log.debug("命中本地缓存: key={}", cacheKey);
            return rules;
        }

        // L2: Redis缓存
        try {
            rules = (List<ApprovalRuleMaster>) redisTemplate.opsForValue().get(cacheKey);
            if (rules != null) {
                log.debug("命中Redis缓存: key={}", cacheKey);
                // 回填本地缓存
                localCache.put(cacheKey, rules);
                return rules;
            }
        } catch (Exception e) {
            log.warn("Redis缓存读取失败: key={}, error={}", cacheKey, e.getMessage());
        }

        // L3: 数据库查询（使用分布式锁防止缓存穿透）
        String lockKey = LOCK_KEY_PREFIX + approvalType;
        RLock lock = redissonClient.getLock(lockKey);

        try {
            // 尝试获取锁（最多等待3秒，锁定10秒）
            if (lock.tryLock(3, 10, TimeUnit.SECONDS)) {
                try {
                    // 双重检查
                    rules = (List<ApprovalRuleMaster>) redisTemplate.opsForValue().get(cacheKey);
                    if (rules != null) {
                        return rules;
                    }

                    // 从数据库查询
                    rules = ruleMapper.findActiveRulesByType(approvalType);

                    // 写入缓存
                    if (rules != null && !rules.isEmpty()) {
                        // 写入Redis
                        redisTemplate.opsForValue().set(cacheKey, rules, CACHE_EXPIRE_SECONDS, TimeUnit.SECONDS);
                        // 写入本地缓存
                        localCache.put(cacheKey, rules);
                        log.debug("数据库查询并缓存: key={}, size={}", cacheKey, rules.size());
                    } else {
                        // 空结果也缓存（防止缓存穿透），但过期时间短一些
                        redisTemplate.opsForValue().set(cacheKey, Collections.emptyList(), 60, TimeUnit.SECONDS);
                    }

                    return rules;
                } finally {
                    lock.unlock();
                }
            } else {
                // 获取锁超时，直接查询数据库（降级方案）
                log.warn("获取分布式锁超时，直接查询数据库: approvalType={}", approvalType);
                return ruleMapper.findActiveRulesByType(approvalType);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("获取分布式锁被中断: approvalType={}", approvalType);
            return ruleMapper.findActiveRulesByType(approvalType);
        } catch (Exception e) {
            log.error("查询规则失败: approvalType={}, error={}", approvalType, e.getMessage(), e);
            throw new RuntimeException("查询规则失败");
        }
    }

    /**
     * 获取规则条件 - 带缓存
     */
    @Cacheable(value = "ruleCache", key = "'conditions:' + #ruleId")
    private List<ApprovalRuleCondition> getRuleConditionsWithCache(Long ruleId) {
        return ruleMapper.findConditionsByRuleId(ruleId);
    }

    /**
     * 获取规则审批人 - 带缓存
     */
    @Cacheable(value = "ruleCache", key = "'approvers:' + #ruleId")
    private List<ApprovalRuleApprover> getRuleApproversWithCache(Long ruleId) {
        return ruleMapper.findApproversByRuleId(ruleId);
    }

    /**
     * 条件评估 - 通用引擎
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
                return true;
            }
        }

        return false;
    }

    /**
     * 评估单个条件组
     */
    private boolean evaluateConditionGroup(List<ApprovalRuleCondition> conditions, Map<String, Object> context) {
        boolean result = true;
        String previousLogic = "AND";

        for (int i = 0; i < conditions.size(); i++) {
            ApprovalRuleCondition condition = conditions.get(i);
            boolean conditionResult = evaluateSingleCondition(condition, context);

            if ("AND".equals(previousLogic)) {
                result = result && conditionResult;
            } else if ("OR".equals(previousLogic)) {
                result = result || conditionResult;
            }

            if (i < conditions.size() - 1) {
                previousLogic = condition.getLogicOperator();
            }
        }

        return result;
    }

    /**
     * 评估单个条件
     */
    private boolean evaluateSingleCondition(ApprovalRuleCondition condition, Map<String, Object> context) {
        String fieldName = condition.getFieldName();
        Object actualValue = context.get(fieldName);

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
                    return compareIn(actualValue, condition.getFieldValue());
                case "NOT_IN":
                    return !compareIn(actualValue, condition.getFieldValue());
                case "LIKE":
                    return compareLike(actualValue, condition.getFieldValue());
                case "IS_NULL":
                    return actualValue == null;
                case "IS_NOT_NULL":
                    return actualValue != null;
                default:
                    log.warn("不支持的操作符: {}", operator);
                    return false;
            }
        } catch (Exception e) {
            log.error("条件评估失败: field={}, operator={}, error={}", 
                     fieldName, operator, e.getMessage());
            return false;
        }
    }

    // ==================== 比较方法 ====================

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

    private boolean compareIn(Object actual, String listJson) {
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

    /**
     * 批量匹配规则（异步处理）
     */
    public CompletableFuture<Map<String, List<MatchedRule>>> batchMatchRules(
            List<BatchMatchRequest> requests) {
        
        return CompletableFuture.supplyAsync(() -> {
            Map<String, List<MatchedRule>> results = new ConcurrentHashMap<>();
            
            // 使用并行流处理
            requests.parallelStream().forEach(request -> {
                try {
                    List<MatchedRule> matched = matchRules(
                        request.getApprovalType(),
                        request.getContext()
                    );
                    results.put(request.getRequestId(), matched);
                } catch (Exception e) {
                    log.error("批量匹配失败: requestId={}, error={}", 
                             request.getRequestId(), e.getMessage());
                }
            });
            
            return results;
        }, executorService);
    }

    /**
     * 清除缓存
     */
    public void clearCache(String approvalType) {
        String cacheKey = CACHE_KEY_PREFIX + "type:" + approvalType;
        
        // 清除本地缓存
        localCache.invalidate(cacheKey);
        
        // 清除Redis缓存
        try {
            redisTemplate.delete(cacheKey);
            log.info("清除缓存成功: key={}", cacheKey);
        } catch (Exception e) {
            log.error("清除Redis缓存失败: key={}, error={}", cacheKey, e.getMessage());
        }
    }

    /**
     * 预热缓存
     */
    public void warmupCache() {
        log.info("开始预热缓存...");
        long startTime = System.currentTimeMillis();
        
        try {
            // 查询所有审批类型
            List<String> approvalTypes = ruleMapper.findAllApprovalTypes();
            
            // 并行预热
            approvalTypes.parallelStream().forEach(type -> {
                try {
                    getActiveRulesWithCache(type);
                } catch (Exception e) {
                    log.error("预热缓存失败: type={}, error={}", type, e.getMessage());
                }
            });
            
            long cost = System.currentTimeMillis() - startTime;
            log.info("缓存预热完成, 耗时={}ms, 类型数={}", cost, approvalTypes.size());
        } catch (Exception e) {
            log.error("缓存预热失败: error={}", e.getMessage(), e);
        }
    }

    /**
     * 获取缓存统计信息
     */
    public CacheStats getCacheStats() {
        com.github.benmanes.caffeine.cache.stats.CacheStats stats = localCache.stats();
        
        CacheStats cacheStats = new CacheStats();
        cacheStats.setHitCount(stats.hitCount());
        cacheStats.setMissCount(stats.missCount());
        cacheStats.setHitRate(stats.hitRate());
        cacheStats.setEvictionCount(stats.evictionCount());
        cacheStats.setSize(localCache.estimatedSize());
        
        return cacheStats;
    }
}

// ==================== 辅助类 ====================

@lombok.Data
class BatchMatchRequest {
    private String requestId;
    private String approvalType;
    private Map<String, Object> context;
}

@lombok.Data
class CacheStats {
    private long hitCount;
    private long missCount;
    private double hitRate;
    private long evictionCount;
    private long size;
}
