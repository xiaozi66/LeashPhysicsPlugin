# LeashPhysicsPlugin 修改总结

## 修改内容

### 1. 修改了胡克定律计算逻辑
- 原逻辑：始终以`player1`作为胡克定律的计算目标
- 新逻辑：直接检测拴着兔子的拴绳另一端拴在哪个实体上，以该实体作为胡克定律的计算目标

### 2. 修改了`applyHookeLawPhysics`方法
- 添加了代码直接从兔子身上获取拴绳持有者：
  ```java
  Entity leashHolder = null;
  if (rabbit instanceof LivingEntity) {
      LivingEntity livingRabbit = (LivingEntity) rabbit;
      leashHolder = livingRabbit.getLeashHolder();
  }
  ```
- 如果无法获取拴绳持有者，则使用`player1`作为默认目标

### 3. 移除了不必要的代码
- 移除了`RabbitData`类中的`leashHolderId`字段
- 移除了`updateLeashHolderForPlayer`方法
- 移除了相关的事件处理代码

## 工作原理

1. 当`player1`右键点击`player2`时，创建一个隐形的兔子拴在`player2`身上
2. `player1`用拴绳拴住兔子
3. 如果`player1`把拴绳的另一端拴在别的生物或栅栏上，兔子会检测到这个变化
4. 胡克定律计算时，会以拴绳另一端拴着的实体作为计算目标
5. 这样就能实现：当拴绳一端拴着`player2`，另一端拴着栅栏或生物时，胡克定律以栅栏或生物为计算目标

## 测试方法

1. 编译插件：`mvn clean package`
2. 将生成的jar文件放入服务器的plugins文件夹
3. 启动服务器
4. 测试场景：
   - `player1`右键点击`player2`创建拴绳连接
   - `player1`把拴绳的另一端拴在栅栏上
   - `player2`移动时，应该受到来自栅栏的拉力（而不是来自`player1`的拉力）
   - `player1`把拴绳的另一端拴在别的生物上
   - `player2`移动时，应该受到来自该生物的拉力

## 注意事项

- 插件使用了异步传送来避免阻塞服务器线程
- 兔子被设置为隐形、无AI、无重力、无敌、不可碰撞
- 胡克定律参数：自然长度3格，弹性系数0.5，最大力2.0，最大速度1.2
- 当绳子被拉伸时（距离>4格），会显示粒子效果