"""Abre o Hop com o projeto e as credenciais desta sessão."""
import argparse
from getpass import getpass
import json
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("hop", type=Path, help="Pasta onde o Apache Hop foi extraído")
parser.add_argument("--executar", action="store_true", help="Executa a carga no destino configurado")
args = parser.parse_args()
hop = args.hop.resolve()
project = Path(__file__).resolve().parent
extension = ".bat" if os.name == "nt" else ".sh"
required = ["hop-conf", "hop-run" if args.executar else "hop-gui"]
if not all((hop / (name + extension)).is_file() for name in required):
    parser.error("Informe a pasta que contém os scripts de inicialização do Hop.")
user = os.environ.get("PG_USER") or input("Usuário PostgreSQL [professor]: ").strip() or "professor"
password = os.environ.get("PG_PASSWORD") or getpass("Senha PostgreSQL: ")
if not password:
    parser.error("Informe a senha da conta PostgreSQL.")

with TemporaryDirectory(prefix="ufs-hop-") as temporary:
    private = Path(temporary)
    credentials = private / "rds.json"
    fd = os.open(credentials, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(fd, "w", encoding="utf-8") as stream:
        json.dump({"variables": [
            {"name": "PG_USER", "value": user, "description": ""},
            {"name": "PG_PASSWORD", "value": password, "description": ""},
        ]}, stream)
    env = os.environ.copy()
    env.pop("PG_USER", None)
    env.pop("PG_PASSWORD", None)
    env["HOP_CONFIG_FOLDER"] = str(private / "config")
    env["HOP_AUDIT_FOLDER"] = str(private / "audit")

    def invoke(name, *arguments):
        result = subprocess.run(
            [str(hop / (name + extension)), *arguments], cwd=hop, env=env,
        )
        if result.returncode:
            print(f"{name} terminou com erro. Confira o log acima.", file=sys.stderr)
            raise SystemExit(result.returncode)

    invoke("hop-conf", "-pc", "-p", "ufs-rds", "-ph", str(project), "-dp", "ufs-rds")
    invoke("hop-conf", "-ec", "-e", "rds", "-ep", "ufs-rds", "-eg", str(credentials), "-de", "rds")
    if args.executar:
        invoke("hop-run", "-j", "ufs-rds", "-e", "rds",
               "-f", str(project / "etl_dw_universidade.hwf"), "-r", "local", "-l", "Basic")
    else:
        print("No Hop, selecione ufs-rds e rds. Abra etl_dw_universidade.hwf.", flush=True)
        invoke("hop-gui")
