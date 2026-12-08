pipeline {
    agent any

    tools {
        jdk 'jdk17'
    }

    options {
        skipDefaultCheckout(true)
        disableConcurrentBuilds()
        timeout(time: 20, unit: 'MINUTES')
    }

    environment {
        NEXUS_URL = 'http://nexus:8081'
        NEXUS_CREDENTIALS_ID = 'nexus_cred'
        NEXUS_REPOSITORY = 'lab-artifacts'
        SONAR_HOST_URL = 'http://sonarqube:9000'
    }

    stages {
        stage('Environment Check') {
            steps {
                sh '''
                    java -version
                    mvn -version
                    printf 'JAVA_HOME=%s\\n' "$JAVA_HOME"
                    pwd
                '''
            }
        }

        stage('Checkout') {
            steps {
                deleteDir()
                script {
                    def revision = checkout scm
                    env.APP_COMMIT = revision.GIT_COMMIT
                    def stamp = sh(script: 'date -u +%Y%m%d%H%M%S', returnStdout: true).trim()
                    env.RELEASE = "${env.BUILD_NUMBER}-${env.APP_COMMIT.take(12)}-${stamp}"
                    currentBuild.displayName = "#${env.BUILD_NUMBER} ${env.APP_COMMIT.take(12)}"
                }
            }
        }

        stage('Build') {
            steps {
                sh 'mvn -B -ntp clean test-compile'
            }
        }

        stage('Run tests and package') {
            steps {
                script {
                    env.MAVEN_TEST_STATUS = sh(script: 'mvn -B -ntp verify', returnStatus: true).toString()
                }
                junit testResults: 'target/surefire-reports/*.xml', allowEmptyResults: true
            }
        }

        stage('Generate Allure report') {
            steps {
                script {
                    if (fileExists('target/allure-results')) {
                        allure commandline: 'allure2', results: [[path: 'target/allure-results']]
                    }
                    if (env.MAVEN_TEST_STATUS != '0') {
                        error('Maven verify failed. See the test results and Maven log.')
                    }
                    if (!fileExists('target/allure-results')) {
                        error('The Allure adapter produced no test results.')
                    }
                }
            }
        }

        stage('SonarQube Analysis') {
            steps {
                withCredentials([string(credentialsId: 'sonar_token', variable: 'SONAR_TOKEN')]) {
                    sh '''
                        mvn -B -ntp org.sonarsource.scanner.maven:sonar-maven-plugin:5.2.0.4988:sonar \\
                            -Dsonar.projectKey=jenkins-lab \\
                            -Dsonar.qualitygate.wait=true -Dsonar.qualitygate.timeout=180
                    '''
                }
            }
        }

        stage('Deploy to Nexus') {
            steps {
                script {
                    env.ARTIFACT_SHA256 = sh(script: "sha256sum target/jenkins-lab.jar | cut -d ' ' -f 1",
                        returnStdout: true).trim()
                }
                withCredentials([usernamePassword(credentialsId: env.NEXUS_CREDENTIALS_ID,
                    usernameVariable: 'NEXUS_USER', passwordVariable: 'NEXUS_PASSWORD')]) {
                    sh '''
                        status=$(curl --fail-with-body --silent --show-error \\
                            --user "$NEXUS_USER:$NEXUS_PASSWORD" --upload-file target/jenkins-lab.jar \\
                            --write-out '%{http_code}' --output /dev/null \\
                            "$NEXUS_URL/repository/$NEXUS_REPOSITORY/jenkins-lab/$RELEASE/jenkins-lab.jar")
                        printf 'Nexus upload HTTP %s: %s/jenkins-lab.jar\\n' "$status" "$RELEASE"
                        printf 'SHA-256: %s\\n' "$ARTIFACT_SHA256"
                    '''
                }
            }
        }

        stage('Run Job') {
            steps {
                build job: 'jenkins-lab-deploy', wait: true, propagate: true, parameters: [
                    string(name: 'RELEASE', value: env.RELEASE),
                    string(name: 'GIT_REVISION', value: env.APP_COMMIT),
                    string(name: 'ARTIFACT_SHA256', value: env.ARTIFACT_SHA256),
                ]
            }
        }
    }
}
