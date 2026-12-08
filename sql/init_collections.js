const dbName = (typeof process !== "undefined" && process.env && process.env.MONGO_DATABASE)
  ? process.env.MONGO_DATABASE
  : "universidade_nosql_v2";

const database = db.getSiblingDB(dbName);
print(`Configurando banco MongoDB '${dbName}'...`);

function ensureCollectionWithValidator(collName, jsonSchema) {
  const exists = database.getCollectionInfos({ name: collName }).length > 0;
  if (!exists) {
    database.createCollection(collName, {
      validator: { $jsonSchema: { title: "universidade-parte2-v2", ...jsonSchema } },
      validationLevel: "strict",
      validationAction: "error"
    });
    print(`Criada: ${collName}`);
  } else {
    print("Colecao existente: " + collName);
  }
}

const colecoes = ["usuarios", "departamentos", "professores", "cursos", "estudantes", "vinculos",
  "projetos", "planos", "disciplinas", "semestres", "salas", "horarios", "turmas", "leciona",
  "alocacoes", "cursa"];
for (const info of database.getCollectionInfos()) {
  if (colecoes.includes(info.name) &&
      info.options?.validator?.$jsonSchema?.title !== "universidade-parte2-v2") {
    throw new Error("Validador existente incompatível em " + info.name +
      ". Consulte docs/parte2-execucao.md antes de aplicar o esquema.");
  }
}

const BSON_MATRICULA = { bsonType: "string", maxLength: 7 };
const BSON_MATRICULA_NULLABLE = { bsonType: ["string", "null"], maxLength: 7 };
const BSON_CPF = { bsonType: "long", minimum: -9999999999999, maximum: 9999999999999 };
const BSON_CPF_NULLABLE = { ...BSON_CPF, bsonType: ["long", "null"] };
const BSON_DATA = { bsonType: ["string", "null"], pattern: "^\\d{4}-\\d{2}-\\d{2}$" };
const BSON_SMALLINT_NULLABLE = { bsonType: ["int", "null"], minimum: -32768, maximum: 32767 };
const BSON_SMALLINT = { ...BSON_SMALLINT_NULLABLE, bsonType: "int" };

ensureCollectionWithValidator("usuarios", {
  bsonType: "object",
  required: ["cpf", "nome"],
  properties: {
    _id: { bsonType: ["objectId", "long", "int", "string"] },
    cpf: BSON_CPF,
    nome: { bsonType: "string", maxLength: 100 },
    data_nascimento: BSON_DATA,
    email: { bsonType: ["array", "null"], items: { bsonType: ["string", "null"] } },
    telefone: { bsonType: ["array", "null"], items: { bsonType: ["string", "null"] } },
    login: { bsonType: ["string", "null"], maxLength: 45 },
    senha: { bsonType: ["string", "null"], maxLength: 32 }
  }
});
database.usuarios.createIndex({ cpf: 1 }, { unique: true, name: "pk_usuario_cpf" });
database.usuarios.createIndex(
  { login: 1 },
  { unique: true, partialFilterExpression: { login: { $type: "string" } }, name: "uq_usuario_login" }
);

ensureCollectionWithValidator("departamentos", {
  bsonType: "object",
  required: ["cod_depto", "nome"],
  properties: {
    _id: { bsonType: ["objectId", "string"] },
    cod_depto: { bsonType: "string", maxLength: 5 },
    nome: { bsonType: "string", maxLength: 50 },
    chefe: BSON_MATRICULA_NULLABLE,
    orcamento: { bsonType: ["double", "int", "long", "decimal", "null"], minimum: 0, exclusiveMinimum: true },
    comissal: { bsonType: ["double", "int", "long", "decimal", "null"] }
  }
});
database.departamentos.createIndex({ cod_depto: 1 }, { unique: true, name: "pk_departamento_cod_depto" });

ensureCollectionWithValidator("professores", {
  bsonType: "object",
  required: ["mat_professor"],
  properties: {
    _id: { bsonType: ["objectId", "string"] },
    mat_professor: BSON_MATRICULA,
    cpf: BSON_CPF_NULLABLE,
    departamento: { bsonType: ["string", "null"], maxLength: 5 },
    formacao: { bsonType: ["string", "null"], enum: ["Graduação", "Especialização", "Mestrado", "Doutorado", null] },
    data_admissao: BSON_DATA,
    tipo_jornada_trabalho: { bsonType: ["string", "null"], enum: ["20h", "40h", "DE", null] },
    salario: { bsonType: ["double", "null"] }
  }
});
database.professores.createIndex({ mat_professor: 1 }, { unique: true, name: "pk_professor_mat" });
database.professores.createIndex(
  { cpf: 1 },
  { unique: true, partialFilterExpression: { cpf: { $type: "long" } }, name: "uq_professor_cpf" }
);

ensureCollectionWithValidator("cursos", {
  bsonType: "object",
  required: ["idcurso", "nome", "turno"],
  properties: {
    _id: { bsonType: ["objectId", "int", "long"] },
    idcurso: { bsonType: "int" },
    nome: { bsonType: "string", maxLength: 100 },
    grau: { bsonType: ["string", "null"], enum: ["Bacharelado", "Licenciatura Plena", null] },
    turno: { bsonType: "string", enum: ["Matutino", "Vespertino", "Noturno", "Turno Indefinido"] },
    campus: { bsonType: ["string", "null"], maxLength: 100 },
    nivel: { bsonType: ["string", "null"], enum: ["Graduação", "Mestrado", "Doutorado", "Lato", null] }
  }
});
database.cursos.createIndex({ idcurso: 1 }, { unique: true, name: "pk_curso_idcurso" });
database.cursos.createIndex(
  { nome: 1, turno: 1, campus: 1, nivel: 1 },
  { unique: true, partialFilterExpression: { campus: { $type: "string" }, nivel: { $type: "string" } },
    name: "uq_curso_nome_turno_campus_nivel" }
);

ensureCollectionWithValidator("estudantes", {
  bsonType: "object",
  required: ["mat_estudante"],
  properties: {
    _id: { bsonType: ["objectId", "string"] },
    mat_estudante: BSON_MATRICULA,
    cpf: BSON_CPF_NULLABLE,
    mc: { bsonType: ["double", "null"], minimum: -99, maximum: 99, multipleOf: 1 },
    ano_ingresso: { bsonType: ["int", "null"] }
  }
});
database.estudantes.createIndex({ mat_estudante: 1 }, { unique: true, name: "pk_estudante_mat" });
database.estudantes.createIndex(
  { cpf: 1 },
  { unique: true, partialFilterExpression: { cpf: { $type: "long" } }, name: "uq_estudante_cpf" }
);

ensureCollectionWithValidator("vinculos", {
  bsonType: "object",
  required: ["idvinculo"],
  properties: {
    _id: { bsonType: ["objectId", "int", "long"] },
    idvinculo: { bsonType: "int" },
    mat_estudante: BSON_MATRICULA_NULLABLE,
    curso: { bsonType: ["int", "null"] },
    data_entrada: BSON_DATA,
    status: { bsonType: ["string", "null"], enum: ["Ativo", "Cancelada", "Formando", "Graduado", null] },
    data_saida: BSON_DATA
  }
});
database.vinculos.createIndex({ idvinculo: 1 }, { unique: true, name: "pk_vinculo_idvinculo" });

ensureCollectionWithValidator("projetos", {
  bsonType: "object",
  required: ["id_projeto"],
  properties: {
    _id: { bsonType: ["objectId", "int", "long"] },
    id_projeto: { bsonType: "int" },
    descricao: { bsonType: ["string", "null"] },
    planos: {
      bsonType: ["array", "null"],
      items: {
        bsonType: "object",
        required: ["mat_estudante", "ano"],
        properties: {
          mat_professor: BSON_MATRICULA_NULLABLE,
          mat_estudante: BSON_MATRICULA,
          ano: { bsonType: "int" }
        }
      }
    }
  }
});
database.projetos.createIndex({ id_projeto: 1 }, { unique: true, name: "pk_projeto_id" });

ensureCollectionWithValidator("planos", {
  bsonType: "object",
  required: ["mat_estudante", "ano"],
  properties: {
    _id: { bsonType: ["objectId", "string"] },
    id_projeto: { bsonType: ["int", "null"] },
    mat_professor: BSON_MATRICULA_NULLABLE,
    mat_estudante: BSON_MATRICULA,
    ano: { bsonType: "int" }
  }
});
database.planos.createIndex({ mat_estudante: 1, ano: 1 }, { unique: true, name: "pk_plano_estudante_ano" });

ensureCollectionWithValidator("disciplinas", {
  bsonType: "object",
  required: ["cod_disc", "nome"],
  properties: {
    _id: { bsonType: ["objectId", "string"] },
    cod_disc: { bsonType: "string", maxLength: 8 },
    nome: { bsonType: "string", maxLength: 40 },
    pre_req: { bsonType: ["string", "null"], maxLength: 8 },
    creditos: { bsonType: ["int", "null"], minimum: 1, maximum: 11 },
    depto_responsavel: { bsonType: ["string", "null"], maxLength: 5 }
  }
});
database.disciplinas.createIndex({ cod_disc: 1 }, { unique: true, name: "pk_disciplina_cod_disc" });

ensureCollectionWithValidator("semestres", {
  bsonType: "object",
  required: ["ano", "semestre"],
  properties: {
    _id: { bsonType: ["objectId", "string"] },
    ano: BSON_SMALLINT,
    semestre: BSON_SMALLINT,
    data_inicio: BSON_DATA,
    data_fom: BSON_DATA
  }
});
database.semestres.createIndex({ ano: 1, semestre: 1 }, { unique: true, name: "pk_semestre_ano_semestre" });

ensureCollectionWithValidator("salas", {
  bsonType: "object",
  required: ["id_sala"],
  properties: {
    _id: { bsonType: ["objectId", "int", "long"] },
    id_sala: { bsonType: "int" },
    descricao: { bsonType: ["string", "null"] }
  }
});
database.salas.createIndex({ id_sala: 1 }, { unique: true, name: "pk_sala_id_sala" });

ensureCollectionWithValidator("horarios", {
  bsonType: "object",
  required: ["id_horario", "dia", "slot"],
  properties: {
    _id: { bsonType: ["objectId", "int", "long"] },
    id_horario: { bsonType: "int" },
    dia: { bsonType: "string", maxLength: 15 },
    slot: BSON_SMALLINT
  }
});
database.horarios.createIndex({ id_horario: 1 }, { unique: true, name: "pk_horario_id_horario" });

ensureCollectionWithValidator("turmas", {
  bsonType: "object",
  required: ["id_turma", "cod_disc"],
  properties: {
    _id: { bsonType: ["objectId", "int", "long"] },
    id_turma: { bsonType: "int" },
    cod_disc: { bsonType: "string", maxLength: 8 },
    numero: { bsonType: ["int", "null"] },
    ano: BSON_SMALLINT_NULLABLE,
    semestre: BSON_SMALLINT_NULLABLE,
    semestre_info: {
      bsonType: ["object", "null"],
      properties: {
        data_inicio: BSON_DATA,
        data_fom: BSON_DATA
      }
    },
    professores_lecionam: { bsonType: ["array", "null"], items: BSON_MATRICULA },
    alocacoes: {
      bsonType: ["array", "null"],
      items: {
        bsonType: "object",
        properties: {
          id_horario: { bsonType: "int" },
          dia: { bsonType: ["string", "null"] },
          slot: { bsonType: ["int", "null"] },
          id_sala: { bsonType: ["int", "null"] },
          descricao_sala: { bsonType: ["string", "null"] }
        }
      }
    }
  }
});
database.turmas.createIndex({ id_turma: 1 }, { unique: true, name: "pk_turma_id_turma" });
database.turmas.createIndex(
  { cod_disc: 1, numero: 1, semestre: 1, ano: 1 },
  { unique: true, partialFilterExpression: { numero: { $type: "int" }, semestre: { $type: "int" },
    ano: { $type: "int" } }, name: "uq_turma_disc_num_sem_ano" }
);

ensureCollectionWithValidator("leciona", {
  bsonType: "object",
  required: ["id_turma", "mat_professor"],
  properties: {
    _id: { bsonType: ["objectId", "string"] },
    id_turma: { bsonType: "int" },
    mat_professor: BSON_MATRICULA
  }
});
database.leciona.createIndex({ id_turma: 1, mat_professor: 1 }, { unique: true, name: "pk_leciona_turma_prof" });

ensureCollectionWithValidator("alocacoes", {
  bsonType: "object",
  required: ["id_turma", "id_horario"],
  properties: {
    _id: { bsonType: ["objectId", "string"] },
    id_turma: { bsonType: "int" },
    id_horario: { bsonType: "int" },
    id_sala: { bsonType: ["int", "null"] }
  }
});
database.alocacoes.createIndex({ id_turma: 1, id_horario: 1 }, { unique: true, name: "pk_alocacao_turma_horario" });
database.alocacoes.createIndex({ id_horario: 1, id_sala: 1 }, { unique: true, partialFilterExpression: { id_sala: { $type: "int" } }, name: "uq_alocacao_horario_sala" });

ensureCollectionWithValidator("cursa", {
  bsonType: "object",
  required: ["mat_estudante", "id_turma"],
  properties: {
    _id: { bsonType: ["objectId", "string"] },
    mat_estudante: BSON_MATRICULA,
    id_turma: { bsonType: "int" },
    nota: { bsonType: ["double", "null"] }
  }
});
database.cursa.createIndex({ mat_estudante: 1, id_turma: 1 }, { unique: true, name: "pk_cursa_estudante_turma" });

print("Colecoes e indices configurados com sucesso.");
