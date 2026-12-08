import com.cloudbees.jenkins.plugins.sshcredentials.impl.BasicSSHUserPrivateKey
import com.cloudbees.plugins.credentials.CredentialsProvider
import com.cloudbees.plugins.credentials.CredentialsScope
import com.cloudbees.plugins.credentials.domains.Domain
import com.cloudbees.plugins.credentials.impl.UsernamePasswordCredentialsImpl
import hudson.model.JDK
import hudson.plugins.git.BranchSpec
import hudson.plugins.git.GitSCM
import hudson.security.FullControlOnceLoggedInAuthorizationStrategy
import hudson.security.HudsonPrivateSecurityRealm
import hudson.util.Secret
import jenkins.model.Jenkins
import jenkins.model.JenkinsLocationConfiguration
import org.jenkinsci.plugins.plaincredentials.impl.StringCredentialsImpl
import org.jenkinsci.plugins.workflow.cps.CpsScmFlowDefinition
import org.jenkinsci.plugins.workflow.job.WorkflowJob

def jenkins = Jenkins.get()
def realm = jenkins.securityRealm
if (!(realm instanceof HudsonPrivateSecurityRealm)) {
    realm = new HudsonPrivateSecurityRealm(false)
    jenkins.securityRealm = realm
}
if (!realm.allUsers.any { it.id == 'admin' }) {
    realm.createAccount('admin', System.getenv('JENKINS_ADMIN_PASSWORD'))
}
def authorization = new FullControlOnceLoggedInAuthorizationStrategy()
authorization.allowAnonymousRead = false
jenkins.authorizationStrategy = authorization
jenkins.numExecutors = 2
JenkinsLocationConfiguration.get().setUrl('http://localhost:8085/')

jenkins.getDescriptorByType(JDK.DescriptorImpl).setInstallations(new JDK('jdk17', '/opt/java/jdk17'))

def loader = jenkins.pluginManager.uberClassLoader
def installationType
try {
    installationType = loader.loadClass('org.allurereport.jenkins.tools.AllureCommandlineInstallation')
} catch (ClassNotFoundException ignored) {
    installationType = loader.loadClass('ru.yandex.qatools.allure.jenkins.tools.AllureCommandlineInstallation')
}
def allure = installationType.getConstructor(String, String, List).newInstance('allure2', '/opt/allure', [])
jenkins.getDescriptorOrDie(installationType).setInstallations(allure)

def provider = CredentialsProvider.lookupStores(jenkins).iterator().next()
def domain = Domain.global()
def credentials = [
    new UsernamePasswordCredentialsImpl(CredentialsScope.GLOBAL, 'nexus_cred',
        'Nexus artifact repository', 'jenkins-pipeline', System.getenv('NEXUS_PIPELINE_PASSWORD')),
    new BasicSSHUserPrivateKey(CredentialsScope.GLOBAL, 'deploy_ssh', 'deploy',
        new BasicSSHUserPrivateKey.DirectEntryPrivateKeySource(new File('/run/lab/deploy_key').text),
        null, 'Application host SSH key'),
    new StringCredentialsImpl(CredentialsScope.GLOBAL, 'sonar_token', 'SonarQube project analysis',
        Secret.fromString(System.getenv('SONAR_TOKEN'))),
]
credentials.each { credential ->
    def previous = provider.getCredentials(domain).find { it.id == credential.id }
    if (previous) {
        provider.updateCredentials(domain, previous, credential)
    } else {
        provider.addCredentials(domain, credential)
    }
}

def repository = System.getenv('LAB_REPO_URL')
['jenkins-lab-build': 'Jenkinsfile', 'jenkins-lab-deploy': 'Jenkinsfile.deploy'].each { name, path ->
    def job = jenkins.getItemByFullName(name, WorkflowJob) ?: jenkins.createProject(WorkflowJob, name)
    def scm = new GitSCM(repository)
    scm.branches = [new BranchSpec('*/main')]
    job.definition = new CpsScmFlowDefinition(scm, path)
    job.definition.lightweight = true
    job.save()
}
jenkins.save()
