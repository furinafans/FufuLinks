FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app
# 保留 Lombok 的注解复制配置，使 Spring 能注入生成构造器的 @Value 参数。
COPY pom.xml lombok.config ./
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp package

FROM eclipse-temurin:25-jre-noble
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && install -d -m 0700 -o 10001 -g 10001 /var/lib/fufulinks
COPY --from=build /app/target/fufulinks.jar ./fufulinks.jar
USER 10001:10001
# 后端镜像使用生产配置，匹配部署目录提供的数据库环境变量和 Secret。
ENV FUFULINKS_BIND_ADDRESS=0.0.0.0 SPRING_PROFILES_ACTIVE=prod \
    FUFULINKS_AI_SETTINGS_KEY_FILE=/var/lib/fufulinks/ai-settings.key
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "fufulinks.jar"]
