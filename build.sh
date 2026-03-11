#!/bin/bash

echo "Building LeashPhysicsPlugin for Minecraft 1.21.1..."

# 清理并构建
mvn clean package

if [ $? -eq 0 ]; then
    echo ""
    echo "✅ 构建成功！"
    echo "JAR文件位置: target/LeashPhysicsPlugin-1.0.0.jar"
    echo ""
    echo "使用方法："
    echo "1. 将JAR文件复制到服务器的 plugins/ 文件夹"
    echo "2. 重启服务器"
    echo "3. 玩家手持拴绳右键其他玩家即可使用"
else
    echo ""
    echo "❌ 构建失败！"
    exit 1
fi