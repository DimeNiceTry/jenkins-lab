# Jenkins Lab

Практическая работа по CI/CD. Исходный код Java-приложения, два Jenkins Pipeline и Ansible-плейбук находятся в одном репозитории.

| Job | Что выполняет |
| --- | --- |
| [`jenkins-lab-build`](Jenkinsfile) | Checkout, сборка на JDK 17 и Maven, тесты JUnit, публикация Allure, анализ SonarQube с проверкой Quality Gate, загрузка JAR в Nexus и вызов задания деплоя |
| [`jenkins-lab-deploy`](Jenkinsfile.deploy) | Скачивание JAR из Nexus, проверка SHA-256, checkout Ansible-кода из того же Git-коммита, деплой по SSH и проверка номера релиза через `/health` |

Nexus Repository OSS 3.76.1 хранит релизы в репозитории `lab-artifacts` формата Raw Hosted. У каждого релиза отдельный путь. Плейбук устанавливает JAR на отдельный Linux-хост `app-host` и запускает его под Supervisor.

## Запуск стенда

Нужны Docker Compose v2, Git, Python 3.10+ и OpenSSH (`ssh-keygen`). Jenkins, Nexus, SonarQube и целевой хост запускаются в Docker. Для первого запуска нужен доступ к Docker Hub, Jenkins Update Center, Maven Central и GitHub.

```powershell
git clone https://github.com/DimeNiceTry/jenkins-lab.git
cd jenkins-lab
python infra/setup.py
```

Скрипт создаёт локальные `.env` и `.lab/`, конфигурирует Nexus и SonarQube и запускает Jenkins с двумя Pipeline jobs. Первый запуск может занять несколько минут.

| Сервис | Адрес | Доступ |
| --- | --- | --- |
| Jenkins | http://localhost:8085 | `admin`, пароль `JENKINS_ADMIN_PASSWORD` из `.env` |
| Nexus | http://localhost:8086 | `admin`, пароль `NEXUS_ADMIN_PASSWORD` из `.env` |
| SonarQube | http://localhost:9005 | `admin`, пароль `SONAR_ADMIN_PASSWORD` из `.env` |
| Приложение | http://localhost:8095 | Доступно после первого деплоя |

В Jenkins откройте **jenkins-lab-build → Build Now**. Задание деплоя запускается автоматически после проверки Quality Gate и публикации артефакта. У завершившейся сборки доступны **Console Output**, **Test Result** и **Allure Report**.

Проверка приложения после деплоя:

```powershell
curl.exe -fsS http://localhost:8095/health
curl.exe -fsS http://localhost:8095/greet/Ada%20Lovelace
```

`/health` возвращает `status=UP release=<идентификатор релиза>`. Второй запрос возвращает `Hello, Ada Lovelace!`.

Остановить стенд с сохранением данных можно командой `docker compose stop`.
