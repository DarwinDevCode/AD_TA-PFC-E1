"""Prueba local aislada de Postulaciones y recuperación del outbox."""
import base64
import json
import os
import socket
import subprocess
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone
from pathlib import Path
from uuid import UUID, uuid4

from jsonschema import Draft202012Validator, FormatChecker

ROOT = Path(__file__).resolve().parents[1]
PROJECT = 'sgac-revision-local-' + uuid4().hex[:8]
COMPOSE = ['docker', 'compose', '-p', PROJECT, '-f', 'docker-compose.yml', '-f', 'compose.poc.yml']
ENV = {**os.environ, 'POSTGRES_TAG': '17.7', 'RABBITMQ_TAG': '4.2.2-management',
       'KC_ADMIN_USUARIO': 'sgac_qa_admin', 'KC_ADMIN_CLAVE': uuid4().hex,
       'PRUEBAS_CLAVE_USUARIOS': uuid4().hex}
for name in ('BD_IDENTIDAD', 'BD_POSTULACIONES', 'BD_NOTIFICACIONES', 'RABBITMQ'):
    ENV[name + '_USUARIO'] = 'sgac_qa'
    ENV[name + '_CLAVE'] = uuid4().hex
with socket.socket() as listener:
    listener.bind(('127.0.0.1', 0))
    PORT = listener.getsockname()[1]
BASE = f'http://localhost:{PORT}'
ENV.update(GATEWAY_PUERTO_HOST=str(PORT), SGAC_ISSUER_EXTERNO=BASE + '/auth/realms/sgac',
           SGAC_JWKS_INTERNO='http://keycloak:8080/auth/realms/sgac/protocol/openid-connect/certs')
EXCHANGE = 'sgac.eventos'
ROUTE = 'postulacion.estado-cambiado'
QUEUE = 'qa.outbox'


def compose(*args, capture=False):
    result = subprocess.run([*COMPOSE, *args], cwd=ROOT, env=ENV, check=True,
                            text=True, encoding='utf-8', stdout=subprocess.PIPE if capture else None)
    return result.stdout.strip() if capture else None


def http(method, path, status, token=None, payload=None, form=None):
    headers = {'Authorization': 'Bearer ' + token} if token else {}
    data = None
    if payload is not None:
        data = json.dumps(payload).encode()
        headers['Content-Type'] = 'application/json'
    if form is not None:
        data = urllib.parse.urlencode(form).encode()
        headers['Content-Type'] = 'application/x-www-form-urlencoded'
    try:
        response = urllib.request.urlopen(
            urllib.request.Request(BASE + path, data=data, headers=headers, method=method), timeout=12)
    except urllib.error.HTTPError as exc:
        response = exc
    with response:
        if response.status != status:
            raise AssertionError(f'{method} {path}: esperado {status}, recibido {response.status}')
        if status >= 400:
            assert response.headers.get_content_type() == 'application/problem+json', path
        print(f'{method} {path} -> {status}', flush=True)
        return json.load(response)


def token(username):
    return http('POST', '/auth/realms/sgac/protocol/openid-connect/token', 200,
                form={'grant_type': 'password', 'client_id': 'sgac-pruebas',
                      'username': username, 'password': ENV['PRUEBAS_CLAVE_USUARIOS']})['access_token']


def broker(method, endpoint, payload=None):
    auth = base64.b64encode(f"{ENV['RABBITMQ_USUARIO']}:{ENV['RABBITMQ_CLAVE']}".encode()).decode()
    args = ['exec', '-T', 'gateway', 'curl', '-fsS', '--max-time', '5', '-X', method,
            '-H', 'Authorization: Basic ' + auth, '-H', 'Content-Type: application/json']
    if payload is not None:
        args += ['--data', json.dumps(payload)]
    try:
        raw = compose(*args, 'http://rabbitmq:15672/api/' + endpoint, capture=True)
    except subprocess.CalledProcessError:
        raise RuntimeError(f'Falló la API local de RabbitMQ en {endpoint}') from None
    return json.loads(raw) if raw else None


def leer_outbox(post_id):
    post_id = str(UUID(post_id))
    return json.loads(compose(
        'exec', '-T', 'bd-postulaciones', 'psql', '-U', ENV['BD_POSTULACIONES_USUARIO'],
        '-d', 'postulaciones', '-Atc',
        "SELECT json_build_object('publicado', publicado_en IS NOT NULL, 'intentos', intentos, 'evento', contenido)"
        " FROM outbox_evento WHERE contenido->'datos'->>'postulacionId' = '" + post_id + "'",
        capture=True))


def esperar(comprobar, segundos, mensaje):
    fin = time.monotonic() + segundos
    while time.monotonic() < fin:
        resultado = comprobar()
        if resultado:
            return resultado
        time.sleep(1)
    raise AssertionError(mensaje)


def verificar():
    compose('config', '--quiet')
    compose('up', '--build', '-d', '--wait', '--wait-timeout', '240',
            'gateway', 'postulaciones', 'rabbitmq', 'bd-notificaciones')
    compose('ps')
    coord = token('coordinador.prueba')
    estudiante = token('estudiante.prueba')
    api = '/api/v1'
    ahora = datetime.now(timezone.utc)
    datos = {'asignatura': 'Aplicaciones distribuidas QA', 'requisitos': ['Certificado'],
             'cupos': 2, 'fechaInicio': (ahora-timedelta(minutes=2)).isoformat(),
             'fechaFin': (ahora+timedelta(minutes=30)).isoformat()}
    http('GET', api + '/convocatorias', 401)
    http('POST', api + '/convocatorias', 403, estudiante, datos)
    convocatoria = http('POST', api + '/convocatorias', 201, coord, datos)['id']
    cerrada = http('POST', api + '/convocatorias', 201, coord,
                   {**datos, 'fechaFin': (ahora-timedelta(minutes=1)).isoformat()})['id']
    body = {'convocatoriaId': convocatoria,
            'documentos': [{'nombre': 'Certificado', 'referencia': 'copia-sintetica'}]}
    http('POST', api + '/postulaciones', 422, estudiante, {**body, 'convocatoriaId': cerrada})

    broker('PUT', 'exchanges/%2F/' + EXCHANGE, {'type': 'topic', 'durable': True})
    broker('PUT', 'queues/%2F/' + QUEUE, {'durable': True})
    broker('POST', f'bindings/%2F/e/{EXCHANGE}/q/{QUEUE}', {'routing_key': ROUTE})
    compose('stop', 'rabbitmq')
    alta = http('POST', api + '/postulaciones', 201, estudiante, body)
    post_id = alta['id']
    saved = http('GET', api + '/postulaciones/' + post_id, 200, estudiante)
    assert (saved['id'], saved['estado'], saved['validacion']) == (post_id, 'ENVIADA', 'PENDIENTE')
    http('POST', api + '/postulaciones', 409, estudiante, body)
    pendiente = esperar(lambda: (row if (row := leer_outbox(post_id))['intentos'] > 0 else None),
                        35, 'El outbox no registró el intento fallido')
    assert not pendiente['publicado']
    print('Broker detenido: postulación persistida y evento pendiente.', flush=True)
    compose('up', '-d', '--force-recreate', '--wait', '--wait-timeout', '90', 'rabbitmq')

    evento = esperar(lambda: broker('POST', 'queues/%2F/' + QUEUE + '/get',
                                      {'count': 1, 'ackmode': 'ack_requeue_false', 'encoding': 'auto'}),
                     30, 'No llegó el evento a la cola de prueba')[0]
    payload = json.loads(evento['payload'])
    schema = json.loads((ROOT / 'api/eventos/postulacion-estado-cambiado-v1.schema.json').read_text(encoding='utf-8'))
    Draft202012Validator(schema, format_checker=FormatChecker()).validate(payload)
    assert payload == pendiente['evento']
    assert evento['properties']['message_id'] == payload['idEvento']
    assert evento['properties']['delivery_mode'] == 2
    esperar(lambda: leer_outbox(post_id)['publicado'], 15, 'El outbox no confirmó la publicación')
    print('Broker recuperado: se recibió el mismo evento, válido según JSON Schema.', flush=True)
    http('GET', api + '/notificaciones', 503, estudiante)
    print('Verificación de alcance parcial superada. La cola de prueba no es Notificaciones.', flush=True)


if __name__ == '__main__':
    try:
        verificar()
    finally:
        compose('down', '--volumes')
