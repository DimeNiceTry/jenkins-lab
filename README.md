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

### Проверка приложения после деплоя

```powershell
curl.exe -fsS http://localhost:8095/health
curl.exe -fsS http://localhost:8095/greet/Ada%20Lovelace
```

`/health` возвращает `status=UP release=<идентификатор релиза>`. Второй запрос возвращает `Hello, Ada Lovelace!`.

Остановить стенд с сохранением данных можно командой `docker compose stop`.

## Контрольный запуск

Сборка `jenkins-lab-build #2` автоматически запустила `jenkins-lab-deploy #1`. Оба задания завершились с `SUCCESS`. Приложение ответило на `/health` с идентификатором релиза `2-fcf1b1c8e800-20261208102223`.

Скриншоты сняты со страниц Jenkins Console Output и отчёта Allure.

- [Сборка JAR, 9 тестов JUnit и публикация отчёта Allure](evidence/01-jenkins-build-tests-allure.png)
- [SonarQube Quality Gate и загрузка JAR в Nexus](evidence/02-jenkins-build-sonar-nexus.png)
- [Автоматический запуск задания деплоя](evidence/06-jenkins-build-trigger.png)
- [Скачивание JAR из Nexus и проверка SHA-256](evidence/03-jenkins-deploy-download.png)
- [Ansible, проверка `/health` и завершение деплоя](evidence/04-jenkins-deploy-ansible.png)
- [Отчёт Allure](evidence/05-allure-report.png)
