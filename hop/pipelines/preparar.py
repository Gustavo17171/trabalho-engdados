from collections import Counter, defaultdict
from pathlib import Path
import csv
import hashlib
import json
import re
import unicodedata

ROOT = Path(__file__).resolve().parent
SOURCE = ROOT.parent / "csv-ufs"
STAGE = SOURCE
YEARS = (2024, 2025, 2026)
UNKNOWN = "NAO INFORMADO"


def ler(nome):
    with (SOURCE / nome).open(encoding="utf-8-sig", newline="") as file:
        return [{k: v.strip() for k, v in row.items()} for row in csv.DictReader(file, strict=True)]


def escrever(nome, campos, linhas):
    path = STAGE / ("dw-" + nome + ".csv")
    tmp = path.with_suffix(".tmp")
    with tmp.open("w", encoding="utf-8", newline="") as file:
        writer = csv.writer(file, lineterminator="\n")
        writer.writerow(campos)
        writer.writerows(linhas)
    tmp.replace(path)


def norm(value):
    return " ".join("".join(c for c in unicodedata.normalize("NFKD", value.upper())
                            if not unicodedata.combining(c)).split())


def natural(value):
    return hashlib.sha256(value.encode("utf-8")).hexdigest()


def main():
    STAGE.mkdir(exist_ok=True)
    units = ler("unidades-academicas.csv")
    unit_names = {norm(r["nome"]): r["nome"] for r in units}
    aliases = defaultdict(set)
    for r in units:
        if r["tipo_organizacional"].strip() != "DEPARTAMENTO":
            continue
        code = r["sigla"] or r["sigla_academica"]
        if not code:
            continue
        for alias in (r["sigla"], r["sigla_academica"], r["nome"]):
            if alias:
                aliases[norm(alias)].add((code, r["nome"]))

    docentes = defaultdict(set)
    for r in ler("docentes.csv"):
        key = norm(r["nome"])
        if key:
            lot = unit_names.get(norm(r["lotacao"]), r["lotacao"] or UNKNOWN)
            docentes[key].add((r["nome"], r["tipo_jornada_trabalho"] or UNKNOWN, r["formacao"] or UNKNOWN, lot))
    professores = {k: (natural(k), *next(iter(v))) for k,v in docentes.items() if len(v) == 1}

    components = defaultdict(set)
    levels = defaultdict(set)
    for r in ler("componentes-curriculares.csv"):
        code = r["codigo"]
        levels[code].add(r["nivel"])
        if r["nivel"] == "G" and r["ativo"].lower() in ("t", "true", "1") and r["cr_total"].isdigit():
            label = r["departamento"]
            matches = aliases.get(norm(label), set())
            dept = next(iter(matches)) if len(matches) == 1 else None
            components[code].add((r["nome"], dept, int(r["cr_total"])))
    disciplines = {k: next(iter(v)) for k, v in components.items() if len(v) == 1}
    departments = {codigo: nome for _, dep, _ in disciplines.values() if dep is not None for codigo,nome in [dep]}
    semesters = set()
    accepted = {}
    rejected = []
    counts = Counter()
    for year in YEARS:
        name = f"turmas-{year}.csv"
        for rownum, r in enumerate(ler(name), 1):
            counts["lidas"] += 1
            code = r["codigo_componente"]
            period = r["periodo"]
            if r["ano"] == str(year) and period in {"1", "2", "3", "4"}:
                semesters.add((year, int(period)))
            reason = None
            if r["ano"] != str(year) or period not in {"1", "2", "3", "4"}:
                reason = "PERIODO_OU_ANO_INVALIDO"
            elif r["situacao_turma"] not in {"ABERTA", "CONSOLIDADA"}:
                reason = "SITUACAO_FORA_DO_ESCOPO"
            elif not levels[code]:
                reason = "COMPONENTE_NAO_ENCONTRADO"
            elif "G" not in levels[code]:
                reason = "FORA_DA_GRADUACAO"
            elif levels[code] != {"G"}:
                reason = "NIVEL_AMBIGUO"
            elif code not in disciplines:
                reason = "DISCIPLINA_SEM_MAPEAMENTO_UNICO"
            elif disciplines[code][1] is None:
                reason = "DEPARTAMENTO_SEM_MAPEAMENTO_UNICO"
            elif not r["docentes"]:
                reason = "SEM_DOCENTE"
            elif norm(r["docentes"]) not in professores:
                reason = "MULTIPLOS_DOCENTES" if "," in r["docentes"] else "DOCENTE_SEM_MAPEAMENTO_UNICO"
            elif not r["matriculados"].isdigit():
                reason = "MATRICULADOS_INVALIDO"
            if reason:
                counts[reason] += 1
                rejected.append((name,rownum,code,r["codigo_turma"],reason))
                continue
            grain=(year,int(period),code,r["codigo_turma"],r["campus_turma"])
            row=(natural(json.dumps(grain,ensure_ascii=False)), name, rownum, code, r["codigo_turma"], year, int(period),
                 professores[norm(r["docentes"])][0], disciplines[code][1][0], int(r["matriculados"]))
            accepted.setdefault(grain,[]).append(row)
    facts=[]
    for group in accepted.values():
        if len(group)==1:
            facts.extend(group)
        else:
            for _,name,rownum,code,turma,*_ in group:
                rejected.append((name,rownum,code,turma,"GRAO_DUPLICADO"))
                counts["GRAO_DUPLICADO"]+=1
    counts["aceitas"]=len(facts)
    counts["rejeitadas"]=len(rejected)
    assert counts["lidas"]==counts["aceitas"]+counts["rejeitadas"]
    escrever("dim_departamento",["codigo","nome"],sorted(departments.items()))
    escrever("dim_semestre",["ano","periodo"],sorted(semesters))
    escrever("dim_professor",["nk_professor","nome","tipo_jornada_trabalho","formacao","departamento_lotacao"],
             sorted(professores.values()))
    escrever("dim_disciplina",["codigo","nome","departamento_responsavel","cr_total"],
             [(k,n,dep[0] if dep else UNKNOWN,credits) for k,(n,dep,credits) in sorted(disciplines.items())])
    escrever("fato_entrada",["nk_turma","arquivo","linha","codigo","codigo_turma","ano","periodo","nk_professor",
             "departamento","qtd_matriculados"],facts)
    escrever("turmas_fora_da_carga",["arquivo","linha","codigo","codigo_turma","motivo"],sorted(rejected))
    escrever("controle",["lidas","aceitas","rejeitadas"],[(counts["lidas"],len(facts),len(rejected))])
    escrever("motivos_fora_da_carga",["motivo","quantidade"],
             sorted((k,v) for k,v in counts.items() if k.isupper()))
    print(f"Turmas lidas: {counts['lidas']}; preparadas para o DW: {len(facts)}; fora da carga: {len(rejected)}")
    print("Dimensões preparadas:",len(departments),len(semesters),len(professores),len(disciplines))


if __name__ == "__main__":
    main()
