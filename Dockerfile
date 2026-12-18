
# Этап сборки Spring Boot приложения
FROM maven:3.10.2-eclipse-temurin-25 AS builder

WORKDIR /app

# Копируем описание зависимостей
COPY pom.xml .

# Загружаем зависимости Maven
RUN mvn -B dependency:go-offline

# Копируем исходный код
COPY src ./src

# Собираем приложение
RUN mvn -B clean package -DskipTests

# Этап запуска приложения
FROM eclipse-temurin:25-jre

WORKDIR /app

# Создаём непривилегированного пользователя
RUN groupadd --system spring \
    && useradd --system --gid spring spring

# Копируем собранный JAR
COPY --from=builder /app/target/*.jar app.jar

RUN chown spring:spring app.jar

USER spring

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]