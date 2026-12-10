import argparse
import base64
import hashlib
import hmac
import json
import os
import time
from pathlib import Path

DOCENTE_SINTETICO = "b225776d-02a5-425e-abbf-8309281ba809"


def leer_env(ruta):
    valores = {}
    if ruta.exists():
        for linea in ruta.read_text(encoding="utf-8").splitlines():
            clave, separador, valor = linea.partition("=")
            if separador and not clave.strip().startswith("#"):
                valores[clave.strip()] = valor.strip()
    return valores


def b64url(datos):
    return base64.urlsafe_b64encode(datos).rstrip(b"=").decode("ascii")


def emitir(secreto, emisor, docente, minutos):
    ahora = int(time.time())
    cabecera = {"alg": "HS256", "typ": "JWT"}
    datos = {"iss": emisor, "sub": docente, "iat": ahora, "exp": ahora + minutos * 60}
    firmado = ".".join(b64url(json.dumps(parte, separators=(",", ":")).encode()) for parte in (cabecera, datos))
    firma = hmac.new(secreto.encode("utf-8"), firmado.encode("ascii"), hashlib.sha256).digest()
    return f"{firmado}.{b64url(firma)}"


def main():
    parser = argparse.ArgumentParser(description="Emite un JWT HS256 de prueba para Evaluación y actas.")
    parser.add_argument("--docente", default=DOCENTE_SINTETICO, help="UUID del docente (claim sub).")
    parser.add_argument("--minutos", type=int, default=60, help="Vigencia del token.")
    parser.add_argument("--env", type=Path, default=Path(__file__).resolve().parent.parent / ".env")
    args = parser.parse_args()

    configuracion = leer_env(args.env) | {k: v for k, v in os.environ.items() if k.startswith("JWT_")}
    print(emitir(configuracion["JWT_SECRETO"], configuracion["JWT_EMISOR"], args.docente, args.minutos))


if __name__ == "__main__":
    main()
