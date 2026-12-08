FROM eclipse-temurin:17-jdk-jammy AS java17
FROM jenkins/jenkins:lts-jdk21

USER root
COPY --from=java17 /opt/java/openjdk /opt/java/jdk17
RUN apt-get update \
    && apt-get install -y --no-install-recommends ansible-core maven openssh-client \
    && rm -rf /var/lib/apt/lists/*

ARG ALLURE_VERSION=2.34.1
RUN curl -fsSL --retry 3 "https://repo.maven.apache.org/maven2/io/qameta/allure/allure-commandline/${ALLURE_VERSION}/allure-commandline-${ALLURE_VERSION}.tgz" -o /tmp/allure.tgz \
    && mkdir /opt/allure \
    && tar -xzf /tmp/allure.tgz -C /opt/allure --strip-components=1 \
    && rm /tmp/allure.tgz

USER jenkins
COPY infra/jenkins/plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt
COPY infra/jenkins/init.groovy /usr/share/jenkins/ref/init.groovy.d/10-lab.groovy
