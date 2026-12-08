"""Start the local Jenkins lab and configure Nexus and SonarQube."""

import base64
from http.client import HTTPException
import json
from pathlib import Path
import secrets
import subprocess
import time
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, urlopen


ROOT = Path(__file__).resolve().parent.parent
STATE = ROOT / '.lab'
ENV_FILE = ROOT / '.env'
NEXUS = 'http://127.0.0.1:8086/service/rest/v1'
SONAR = 'http://127.0.0.1:9005/api'
PROJECT = 'jenkins-lab'
REPOSITORY = 'lab-artifacts'


def compose(*args, capture=False):
    return subprocess.run(['docker', 'compose', *args], cwd=ROOT, check=True,
                          capture_output=capture, text=True)


def save_env(values):
    ENV_FILE.write_text(''.join(f'{name}={value}\n' for name, value in values.items()),
                        encoding='utf-8')


def prepare():
    STATE.mkdir(exist_ok=True)
    for name in ('deploy_key', 'host_key'):
        key = STATE / name
        if not key.exists():
            subprocess.run(['ssh-keygen', '-q', '-t', 'ed25519', '-N', '', '-f', str(key)],
                           check=True)

    host_public_key = (STATE / 'host_key.pub').read_text(encoding='utf-8').split()[:2]
    (STATE / 'known_hosts').write_text(f'app-host {" ".join(host_public_key)}\n',
                                     encoding='utf-8')

    values = {}
    if ENV_FILE.exists():
        for line in ENV_FILE.read_text(encoding='utf-8').splitlines():
            if '=' in line and not line.lstrip().startswith('#'):
                name, value = line.split('=', 1)
                values[name.strip()] = value.strip()

    for name in ('JENKINS_ADMIN_PASSWORD', 'NEXUS_ADMIN_PASSWORD',
                 'NEXUS_PIPELINE_PASSWORD', 'SONAR_ADMIN_PASSWORD'):
        if not values.get(name):
            values[name] = secrets.token_urlsafe(24) + 'Aa1!'
    save_env(values)
    return values


def request(url, method='GET', data=None, auth=None, content_type='application/json'):
    headers = {}
    body = None
    if auth:
        if isinstance(auth, tuple):
            encoded = base64.b64encode(':'.join(auth).encode()).decode()
            headers['Authorization'] = f'Basic {encoded}'
        else:
            headers['Authorization'] = f'Bearer {auth}'
    if data is not None:
        headers['Content-Type'] = content_type
        if content_type == 'application/json':
            body = json.dumps(data).encode()
        elif content_type == 'application/x-www-form-urlencoded':
            body = urlencode(data).encode()
        else:
            body = data.encode()
    with urlopen(Request(url, body, headers, method=method), timeout=15) as response:
        content = response.read()
        if content and 'application/json' in response.headers.get('Content-Type', ''):
            return json.loads(content)
        return content.decode()


def wait_for(label, check):
    deadline = time.monotonic() + 600
    while time.monotonic() < deadline:
        try:
            if check():
                print(f'{label} is ready', flush=True)
                return
        except (OSError, HTTPException):
            pass
        time.sleep(4)
    raise RuntimeError(f'{label} did not become ready in 10 minutes')


def setup_nexus(values):
    def nexus(path, method='GET', data=None, credentials=None, content_type='application/json'):
        return request(NEXUS + path, method, data, credentials or auth, content_type)

    wait_for('Nexus', lambda: request(NEXUS + '/status') == '')
    auth = ('admin', values['NEXUS_ADMIN_PASSWORD'])
    try:
        nexus('/security/users?userId=admin')
    except HTTPError as error:
        if error.code not in (401, 403):
            raise
        initial = compose('exec', '-T', 'nexus', 'cat', '/nexus-data/admin.password',
                          capture=True).stdout.strip()
        nexus('/security/users/admin/change-password', 'PUT', auth[1], ('admin', initial),
              'text/plain')

    repositories = nexus('/repositories')
    if not any(repo['name'] == REPOSITORY for repo in repositories):
        nexus('/repositories/raw/hosted', 'POST', {
            'name': REPOSITORY, 'online': True,
            'storage': {'blobStoreName': 'default', 'strictContentTypeValidation': False,
                        'writePolicy': 'ALLOW_ONCE'},
        })

    role = 'lab-pipeline'
    if not any(item['id'] == role for item in nexus('/security/roles')):
        nexus('/security/roles', 'POST', {
            'id': role, 'name': 'Lab pipeline', 'description': 'Read and publish lab JARs',
            'privileges': [f'nx-repository-view-raw-{REPOSITORY}-{action}'
                           for action in ('read', 'browse', 'add', 'edit')],
            'roles': [],
        })

    username = 'jenkins-pipeline'
    if not nexus(f'/security/users?userId={username}'):
        nexus('/security/users', 'POST', {
            'userId': username, 'firstName': 'Jenkins', 'lastName': 'Pipeline',
            'emailAddress': 'jenkins@lab.invalid', 'password': values['NEXUS_PIPELINE_PASSWORD'],
            'status': 'active', 'roles': [role],
        })
    anonymous = nexus('/security/anonymous')
    if anonymous['enabled']:
        nexus('/security/anonymous', 'PUT', {**anonymous, 'enabled': False})


def setup_sonar(values):
    def sonar_post(path, data, credentials=None):
        return request(SONAR + path, 'POST', data, credentials or auth,
                       'application/x-www-form-urlencoded')

    wait_for('SonarQube', lambda: request(SONAR + '/system/status')['status'] == 'UP')
    auth = ('admin', values['SONAR_ADMIN_PASSWORD'])
    if not request(SONAR + '/authentication/validate', auth=auth)['valid']:
        sonar_post('/users/change_password', {
            'login': 'admin', 'previousPassword': 'admin', 'password': auth[1],
        }, ('admin', 'admin'))

    projects = request(SONAR + f'/projects/search?projects={PROJECT}', auth=auth)['components']
    if not projects:
        sonar_post('/projects/create', {'project': PROJECT, 'name': 'Jenkins Lab'})

    if values.get('SONAR_TOKEN'):
        if request(SONAR + '/authentication/validate', auth=values['SONAR_TOKEN'])['valid']:
            return

    name = 'jenkins-lab-analysis'
    tokens = request(SONAR + '/user_tokens/search?login=admin', auth=auth)['userTokens']
    if any(token['name'] == name for token in tokens):
        sonar_post('/user_tokens/revoke', {'name': name})
    values['SONAR_TOKEN'] = sonar_post('/user_tokens/generate', {
        'name': name, 'type': 'PROJECT_ANALYSIS_TOKEN', 'projectKey': PROJECT,
    })['token']
    save_env(values)


def main():
    values = prepare()
    compose('up', '-d', '--build', 'nexus', 'sonarqube', 'app-host')
    setup_nexus(values)
    setup_sonar(values)
    compose('up', '-d', '--build', 'jenkins')
    wait_for('Jenkins', lambda: request('http://127.0.0.1:8085/login'))
    print('Jenkins: http://127.0.0.1:8085 (admin; password in .env)')


if __name__ == '__main__':
    main()
