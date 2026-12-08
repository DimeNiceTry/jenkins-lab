#!/bin/sh
set -eu

install -d -o deploy -g deploy -m 0700 /home/deploy/.ssh
install -o deploy -g deploy -m 0600 /run/lab/authorized_keys /home/deploy/.ssh/authorized_keys
install -m 0600 /run/lab/host_key /run/sshd/lab_host_key
/usr/sbin/sshd -h /run/sshd/lab_host_key \
    -o AuthenticationMethods=publickey -o PasswordAuthentication=no \
    -o PermitRootLogin=no -o AllowUsers=deploy

exec runuser -u deploy -- /usr/bin/supervisord -c /etc/lab-supervisord.conf
