# Окружение для выгрузки: тесты чужих проектов - чужой код, поэтому они идут в контейнере.
# Внутри три JDK: Gradle-проекты сами выбирают нужный через toolchains,
# для Maven-проектов версия указывается в projects.txt
FROM eclipse-temurin:17-jdk AS jdk17
FROM eclipse-temurin:21-jdk AS jdk21
FROM eclipse-temurin:25-jdk

RUN apt-get update \
    && apt-get install -y --no-install-recommends git maven python3 \
    && rm -rf /var/lib/apt/lists/*

COPY --from=jdk17 /opt/java/openjdk /opt/jdk17
COPY --from=jdk21 /opt/java/openjdk /opt/jdk21

ENV JDK_17=/opt/jdk17 \
    JDK_21=/opt/jdk21 \
    JDK_25=/opt/java/openjdk \
    JAVA_HOME=/opt/jdk17 \
    PATH=/opt/jdk17/bin:$PATH \
    GRADLE_USER_HOME=/cache/gradle \
    MAVEN_OPTS=-Dmaven.repo.local=/cache/m2

# Gradle находит JDK по переменным и не скачивает свои
RUN mkdir -p /cache/gradle \
    && printf 'org.gradle.java.installations.fromEnv=JDK_17,JDK_21,JDK_25\norg.gradle.java.installations.auto-download=false\n' \
        > /cache/gradle/gradle.properties

WORKDIR /work
