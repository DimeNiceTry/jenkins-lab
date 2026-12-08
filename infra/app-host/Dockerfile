FROM eclipse-temurin:17-jre-jammy

RUN apt-get update \
    && apt-get install -y --no-install-recommends openssh-server python3 supervisor \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --create-home --shell /bin/bash deploy \
    && passwd -d deploy \
    && mkdir -p /run/sshd /opt/jenkins-lab/supervisor.d \
    && chown -R deploy:deploy /opt/jenkins-lab

COPY infra/app-host/supervisord.conf /etc/lab-supervisord.conf
COPY infra/app-host/start.sh /usr/local/bin/start-lab-host
RUN chmod 0755 /usr/local/bin/start-lab-host
EXPOSE 22 8080
ENTRYPOINT ["/usr/local/bin/start-lab-host"]
