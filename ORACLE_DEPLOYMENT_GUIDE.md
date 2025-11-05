# Oracle + Java + Vue 审批规则引擎 - 完整部署指南

## 📋 技术栈

- **后端**：Java 8 + Spring Boot 2.7.x + MyBatis
- **数据库**：Oracle 19c+
- **缓存**：Redis 6.0+ + Caffeine
- **前端**：Vue.js 2.x + Element UI
- **连接池**：Druid
- **分布式锁**：Redisson

## 🎯 系统架构

```
┌─────────────┐     ┌──────────────┐     ┌─────────────┐
│ Vue前端界面  │────▶│ Spring Boot  │────▶│   Oracle    │
│             │     │  API Server  │     │  Database   │
└─────────────┘     └──────────────┘     └─────────────┘
                           │
                           ├──▶ Redis缓存(L2)
                           │
                           └──▶ Caffeine缓存(L1)
```

## 📦 一、环境准备

### 1.1 软件要求

| 软件 | 版本要求 | 说明 |
|------|---------|------|
| JDK | 1.8+ | 推荐使用JDK 1.8 |
| Oracle | 19c+ | 兼容11g/12c/19c |
| Redis | 6.0+ | 用于分布式缓存 |
| Maven | 3.6+ | 构建工具 |
| Node.js | 14.0+ | 前端开发 |

### 1.2 Oracle数据库准备

```sql
-- 1. 创建用户
CREATE USER approval_user IDENTIFIED BY "YourPassword123";

-- 2. 授权
GRANT CONNECT, RESOURCE TO approval_user;
GRANT CREATE VIEW TO approval_user;
GRANT CREATE SEQUENCE TO approval_user;
GRANT UNLIMITED TABLESPACE TO approval_user;

-- 3. 连接到新用户
CONN approval_user/YourPassword123@ORCL;

-- 4. 执行建表脚本
@oracle_approval_rules.sql
```

### 1.3 Redis安装

```bash
# CentOS/RHEL
sudo yum install redis
sudo systemctl start redis
sudo systemctl enable redis

# 设置密码（可选）
redis-cli
> CONFIG SET requirepass "your_redis_password"
> CONFIG REWRITE
```

## 📂 二、项目结构

```
approval-rule-engine/
├── src/
│   ├── main/
│   │   ├── java/com/example/approval/
│   │   │   ├── config/          # 配置类
│   │   │   ├── controller/      # API控制器
│   │   │   ├── service/         # 业务逻辑
│   │   │   ├── engine/          # 规则引擎
│   │   │   ├── mapper/          # MyBatis接口
│   │   │   ├── entity/          # 实体类
│   │   │   └── ApprovalApplication.java  # 启动类
│   │   └── resources/
│   │       ├── mapper/          # MyBatis XML
│   │       ├── application.yml  # 配置文件
│   │       └── logback-spring.xml  # 日志配置
│   └── test/                    # 测试代码
├── pom.xml                      # Maven配置
└── README.md
```

## 🔧 三、项目配置

### 3.1 修改application.yml

```yaml
spring:
  datasource:
    url: jdbc:oracle:thin:@//your-oracle-host:1521/ORCL
    username: approval_user
    password: YourPassword123
    
  redis:
    host: your-redis-host
    port: 6379
    password: your_redis_password  # 如果设置了密码
```

### 3.2 Druid连接池优化（高并发）

```yaml
spring:
  datasource:
    druid:
      initial-size: 10
      min-idle: 20
      max-active: 100              # 根据服务器配置调整
      max-wait: 60000
      test-while-idle: true
      validation-query: SELECT 1 FROM DUAL
```

**推荐配置**：
- **小型系统（<1000并发）**：max-active: 50
- **中型系统（1000-5000并发）**：max-active: 100
- **大型系统（>5000并发）**：max-active: 200

### 3.3 Oracle数据库优化

```sql
-- 1. 调整连接数限制
ALTER SYSTEM SET processes=500 SCOPE=spfile;
ALTER SYSTEM SET sessions=555 SCOPE=spfile;

-- 2. 优化SGA和PGA
ALTER SYSTEM SET sga_target=4G SCOPE=spfile;
ALTER SYSTEM SET pga_aggregate_target=2G SCOPE=spfile;

-- 3. 重启数据库使配置生效
-- shutdown immediate;
-- startup;

-- 4. 更新表统计信息（定期执行）
EXEC DBMS_STATS.GATHER_TABLE_STATS('APPROVAL_USER', 'APPROVAL_RULE_MASTER', cascade=>TRUE);
EXEC DBMS_STATS.GATHER_TABLE_STATS('APPROVAL_USER', 'APPROVAL_RULE_CONDITIONS', cascade=>TRUE);
EXEC DBMS_STATS.GATHER_TABLE_STATS('APPROVAL_USER', 'APPROVAL_RULE_APPROVERS', cascade=>TRUE);
```

## 🏗️ 四、项目构建

### 4.1 后端构建

```bash
# 1. 克隆代码
cd /opt/apps
git clone your-repo-url approval-rule-engine
cd approval-rule-engine

# 2. 修改配置文件
vi src/main/resources/application.yml

# 3. 编译打包
mvn clean package -DskipTests

# 4. 查看生成的jar包
ls target/approval-rule-engine-1.0.0.jar
```

### 4.2 前端构建

```bash
# 1. 进入前端目录
cd frontend

# 2. 安装依赖
npm install

# 3. 开发环境运行
npm run dev

# 4. 生产环境打包
npm run build

# 5. 将打包后的文件部署到Nginx
cp -r dist/* /usr/share/nginx/html/approval-rule/
```

## 🚀 五、应用部署

### 5.1 使用systemd管理（推荐）

创建服务文件：
```bash
sudo vi /etc/systemd/system/approval-rule-engine.service
```

内容：
```ini
[Unit]
Description=Approval Rule Engine Service
After=syslog.target network.target

[Service]
Type=simple
User=app
WorkingDirectory=/opt/apps/approval-rule-engine
ExecStart=/usr/bin/java \
    -Xms2g -Xmx4g \
    -XX:+UseG1GC \
    -XX:MaxGCPauseMillis=200 \
    -XX:+HeapDumpOnOutOfMemoryError \
    -XX:HeapDumpPath=/opt/logs/approval-rule-engine/ \
    -Dspring.profiles.active=prod \
    -jar /opt/apps/approval-rule-engine/target/approval-rule-engine-1.0.0.jar

Restart=always
RestartSec=10
StandardOutput=journal
StandardError=journal
SyslogIdentifier=approval-rule-engine

[Install]
WantedBy=multi-user.target
```

启动服务：
```bash
# 重新加载systemd配置
sudo systemctl daemon-reload

# 启动服务
sudo systemctl start approval-rule-engine

# 设置开机自启
sudo systemctl enable approval-rule-engine

# 查看状态
sudo systemctl status approval-rule-engine

# 查看日志
sudo journalctl -u approval-rule-engine -f
```

### 5.2 JVM参数优化

```bash
# 高并发场景推荐参数
java -Xms4g -Xmx8g \
     -XX:+UseG1GC \
     -XX:MaxGCPauseMillis=200 \
     -XX:ParallelGCThreads=8 \
     -XX:ConcGCThreads=2 \
     -XX:InitiatingHeapOccupancyPercent=45 \
     -XX:+HeapDumpOnOutOfMemoryError \
     -XX:HeapDumpPath=/opt/logs/ \
     -XX:+PrintGCDetails \
     -XX:+PrintGCDateStamps \
     -Xloggc:/opt/logs/gc.log \
     -Dserver.port=8080 \
     -jar approval-rule-engine.jar
```

**参数说明**：
- `-Xms4g -Xmx8g`：堆内存初始4G，最大8G
- `-XX:+UseG1GC`：使用G1垃圾回收器（推荐）
- `-XX:MaxGCPauseMillis=200`：GC最大停顿时间200ms
- `-XX:+HeapDumpOnOutOfMemoryError`：OOM时自动dump

## ⚡ 六、高并发优化配置

### 6.1 多级缓存策略

```yaml
approval:
  cache:
    enabled: true
    # L1缓存：Caffeine（本地缓存）
    local-cache-max-size: 5000
    local-cache-expire-seconds: 600
    
    # L2缓存：Redis（分布式缓存）
    redis-cache-expire-seconds: 600
    
    # 是否启用二级缓存
    enable-two-level-cache: true
```

**缓存命中率监控**：
```bash
# 访问监控接口
curl http://localhost:8080/actuator/metrics/cache.gets

# 查看缓存统计
curl http://localhost:8080/api/approval/rules/cache/stats
```

### 6.2 限流配置

```yaml
resilience4j:
  ratelimiter:
    instances:
      approval-rule-engine:
        limit-for-period: 1000      # 1秒内最多1000请求
        limit-refresh-period: 1s
        timeout-duration: 0
```

**调整建议**：
- **开发环境**：1000 QPS
- **测试环境**：5000 QPS
- **生产环境**：根据压测结果调整（建议10000-50000 QPS）

### 6.3 数据库连接池监控

访问Druid监控界面：
```
http://your-server:8080/druid/index.html
用户名：admin
密码：admin123
```

**关键指标**：
- **活跃连接数**：应该 < max-active
- **等待线程数**：应该接近0
- **慢SQL**：耗时 > 100ms的SQL需要优化

### 6.4 Redis集群部署（高可用）

```bash
# 1. 使用Redis Sentinel
redis-sentinel /etc/redis-sentinel.conf

# 2. 或使用Redis Cluster
redis-cli --cluster create \
  192.168.1.1:6379 \
  192.168.1.2:6379 \
  192.168.1.3:6379 \
  --cluster-replicas 1
```

修改配置：
```yaml
spring:
  redis:
    cluster:
      nodes:
        - 192.168.1.1:6379
        - 192.168.1.2:6379
        - 192.168.1.3:6379
      max-redirects: 3
```

## 📊 七、性能监控

### 7.1 接入Prometheus + Grafana

1. **添加依赖**（已包含在pom.xml中）

2. **配置端点**
```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics,prometheus
  metrics:
    export:
      prometheus:
        enabled: true
```

3. **配置Prometheus**
```yaml
# prometheus.yml
scrape_configs:
  - job_name: 'approval-rule-engine'
    static_configs:
      - targets: ['localhost:8080']
    metrics_path: '/actuator/prometheus'
```

4. **导入Grafana Dashboard**
- JVM监控：Dashboard ID 4701
- Spring Boot监控：Dashboard ID 11378

### 7.2 关键指标告警

```yaml
# 告警规则
groups:
  - name: approval-rule-engine
    rules:
      - alert: HighResponseTime
        expr: http_server_requests_seconds_sum / http_server_requests_seconds_count > 1
        for: 5m
        annotations:
          summary: "响应时间过高"
      
      - alert: HighErrorRate
        expr: rate(http_server_requests_seconds_count{status="500"}[5m]) > 0.01
        for: 5m
        annotations:
          summary: "错误率过高"
      
      - alert: DatabaseConnectionPoolExhausted
        expr: hikaricp_connections_active >= hikaricp_connections_max * 0.9
        for: 5m
        annotations:
          summary: "数据库连接池接近耗尽"
```

## 🧪 八、性能测试

### 8.1 使用JMeter压测

```bash
# 1. 下载JMeter
wget https://dlcdn.apache.org//jmeter/binaries/apache-jmeter-5.6.2.tgz
tar -xzf apache-jmeter-5.6.2.tgz

# 2. 运行压测
cd apache-jmeter-5.6.2/bin
./jmeter -n -t approval-rule-test.jmx -l result.jtl
```

**测试场景**：
- 并发用户：1000-5000
- 持续时间：30分钟
- API：GET /api/approval/rules/match

**性能目标**：
- **响应时间**：P99 < 100ms
- **吞吐量**：> 10000 QPS
- **错误率**：< 0.01%

### 8.2 数据库性能测试

```sql
-- 1. 查看SQL执行计划
EXPLAIN PLAN FOR
SELECT * FROM v_active_rules WHERE approval_type = '采购';

SELECT * FROM TABLE(DBMS_XPLAN.DISPLAY);

-- 2. 查看表锁
SELECT * FROM v$locked_object;

-- 3. 查看会话等待
SELECT event, total_waits, time_waited
FROM v$system_event
WHERE event NOT LIKE 'SQL*Net%'
ORDER BY time_waited DESC;
```

## 🛡️ 九、高可用部署

### 9.1 负载均衡 - Nginx

```nginx
upstream approval_backend {
    # 健康检查
    check interval=3000 rise=2 fall=3 timeout=1000 type=http;
    
    server 192.168.1.101:8080 weight=1 max_fails=3 fail_timeout=30s;
    server 192.168.1.102:8080 weight=1 max_fails=3 fail_timeout=30s;
    server 192.168.1.103:8080 weight=1 max_fails=3 fail_timeout=30s;
}

server {
    listen 80;
    server_name approval.your-domain.com;

    location /api/approval/ {
        proxy_pass http://approval_backend;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        
        # 超时设置
        proxy_connect_timeout 3s;
        proxy_send_timeout 10s;
        proxy_read_timeout 10s;
        
        # 缓存设置
        proxy_cache approval_cache;
        proxy_cache_valid 200 60s;
        proxy_cache_key "$scheme$request_method$host$request_uri";
    }
}
```

### 9.2 Oracle RAC（可选）

如果使用Oracle RAC集群，修改JDBC连接字符串：
```yaml
spring:
  datasource:
    url: jdbc:oracle:thin:@(DESCRIPTION=(ADDRESS_LIST=(ADDRESS=(PROTOCOL=TCP)(HOST=rac1)(PORT=1521))(ADDRESS=(PROTOCOL=TCP)(HOST=rac2)(PORT=1521)))(CONNECT_DATA=(SERVER=DEDICATED)(SERVICE_NAME=ORCL)))
```

## 📝 十、运维建议

### 10.1 日志管理

```bash
# 1. 日志轮转配置
vi /etc/logrotate.d/approval-rule-engine

/opt/logs/approval-rule-engine/*.log {
    daily
    rotate 30
    compress
    delaycompress
    missingok
    notifempty
    create 0644 app app
}

# 2. 手动轮转
sudo logrotate -f /etc/logrotate.d/approval-rule-engine
```

### 10.2 定期维护任务

```bash
# 1. 规则缓存预热（每天凌晨）
0 1 * * * curl -X POST http://localhost:8080/api/approval/rules/cache/warmup

# 2. 归档旧版本（每月1号）
0 2 1 * * curl -X POST http://localhost:8080/api/approval/rules/versions/archive?days=365

# 3. 更新数据库统计信息（每周日）
0 3 * * 0 sqlplus approval_user/password@ORCL @/opt/scripts/gather_stats.sql

# 4. 清理过期快照（每月15号）
0 4 15 * * curl -X DELETE http://localhost:8080/api/approval/rules/snapshots/cleanup?days=180
```

### 10.3 故障排查

**常见问题**：

1. **数据库连接池耗尽**
```bash
# 查看当前连接数
curl http://localhost:8080/druid/weburi.json

# 解决方法：增加max-active
```

2. **Redis连接超时**
```bash
# 检查Redis状态
redis-cli -h your-redis-host ping

# 查看慢查询
redis-cli slowlog get 10
```

3. **规则匹配慢**
```bash
# 查看缓存命中率
curl http://localhost:8080/api/approval/rules/cache/stats

# 查看慢查询日志
tail -f /opt/logs/approval-rule-engine/slow-query.log
```

## 🎉 十一、验证部署

```bash
# 1. 健康检查
curl http://localhost:8080/actuator/health

# 2. 测试API
curl -X POST http://localhost:8080/api/approval/rules/test \
  -H "Content-Type: application/json" \
  -d '{
    "approvalType": "采购",
    "context": {
      "amount": 6000,
      "user_id": 1001
    }
  }'

# 3. 查看监控指标
curl http://localhost:8080/actuator/metrics

# 4. 访问Druid监控
http://your-server:8080/druid/index.html
```

## 📞 技术支持

如果遇到问题，请查看：
1. 应用日志：`/opt/logs/approval-rule-engine/app.log`
2. GC日志：`/opt/logs/approval-rule-engine/gc.log`
3. 慢查询日志：`/opt/logs/approval-rule-engine/slow-query.log`

---

**部署完成！**  
**预期性能指标**：
- ✅ 响应时间 P99 < 100ms
- ✅ 吞吐量 > 10000 QPS
- ✅ 可用性 > 99.9%
- ✅ 错误率 < 0.01%
