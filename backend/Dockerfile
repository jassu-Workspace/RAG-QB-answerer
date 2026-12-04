FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /build
COPY backend/src ./src
RUN mkdir -p bin && javac -encoding UTF-8 -d bin $(find src -name "*.java")

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=builder /build/bin ./bin
COPY frontend ./frontend
EXPOSE 8000
CMD ["java", "-cp", "bin", "com.rag.Main"]
