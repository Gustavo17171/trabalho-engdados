# Trabalho Prático de Engenharia de Dados — UFS

**Disciplina:** Engenharia de Dados  
**Professor:** Prof. Dr. André Britto de Carvalho  
**Instituição:** Universidade Federal de Sergipe (UFS)

---

## Visão Geral

Projeto em **Java 21 + Maven** dividido em três partes integradas:
1. **Parte 1 (PostgreSQL / AWS RDS):** CRUD via JDBC com `PreparedStatement` e controle explícito de transações para `usuario`, `professor`, `turma` e `leciona`.
2. **Parte 2 (MongoDB / AWS):** Migração do esquema relacional para o MongoDB e CRUD NoSQL com `$jsonSchema`, índices únicos e validação de integridade referencial para `usuarios`, `cursos`, `estudantes` e `vinculos`.
3. **Parte 3 (Data Warehouse / Apache Hop):** Carga em esquema estrela (`dim_professor`, `dim_disciplina`, `dim_departamento`, `dim_semestre` e `fato_turma`) no schema `dw` do PostgreSQL.

---

## Estrutura do Projeto

```text
Trabalho Eng Dados/
├── pom.xml                                  # Dependências: postgresql e mongodb-driver-sync (Java 21)
├── mvnw / mvnw.cmd                          # Maven Wrapper (dispensa instalação global do Maven)
├── config.properties.example                # Modelo de configuração (PostgreSQL e MongoDB)
├── .gitignore
├── README.md
├── hop/
│   ├── csv-ufs/                             # CSVs de dados.ufs.br (2020-2026)
│   └── pipelines/                           # Pipelines (.hpl) e workflow (.hwf) do Apache Hop
├── sql/
│   ├── 01_schema_universidade.sql           # DDL e carga inicial do esquema relacional
│   ├── 02_create_database_user.sql          # Criação do schema dw e usuário etl_hop_user
│   ├── 03_create_star_schema.sql            # DDL das 4 dimensões e fato_turma
│   └── init_collections.js                  # Criação das 16 coleções, $jsonSchema e índices no MongoDB
└── src/main/java/br/ufs/engdados/
    ├── App.java                             # Menu CLI principal (demonstrações e CRUD interativo)
    ├── config/
    │   ├── ConexaoPostgres.java             # Conexão JDBC via DriverManager
    │   └── ConexaoMongo.java                # Conexão MongoClient / MongoDatabase
    ├── model/relacional/
    │   ├── Usuario.java
    │   ├── Professor.java
    │   ├── Turma.java
    │   └── Leciona.java
    ├── dao/relacional/
    │   ├── UsuarioDAO.java
    │   ├── ProfessorDAO.java
    │   ├── TurmaDAO.java
    │   └── LecionaDAO.java
    ├── dao/nosql/
    │   ├── UsuarioMongoDAO.java
    │   ├── CursoMongoDAO.java
    │   ├── EstudanteMongoDAO.java
    │   └── VinculoMongoDAO.java
    └── service/
        └── MigradorSqlParaMongo.java        # Migração PostgreSQL -> MongoDB com replaceOne + upsert
```

---

## Configuração do Ambiente

### 1. Pré-requisitos
- **Java 21** (ou superior)
- **PostgreSQL** (AWS RDS com o script `sql/01_schema_universidade.sql` executado)
- **MongoDB** (AWS com o script `sql/init_collections.js` aplicado via `mongosh`)
- **Apache Hop 2.x+** (para execução dos pipelines da Parte 3)

### 2. Configurar `config.properties`
Na pasta `Trabalho Eng Dados/`, copie `config.properties.example` para `config.properties` e preencha suas credenciais reais (o arquivo `config.properties` está no `.gitignore`):

```powershell
Copy-Item config.properties.example config.properties
```

Exemplo das chaves esperadas em `config.properties`:
```properties
# PostgreSQL (AWS RDS)
pg.url=jdbc:postgresql://database-1.clo4urudxt7e.us-east-1.rds.amazonaws.com:5432/postgres?sslmode=require
pg.user=professor
pg.password=professor

# MongoDB Community (AWS EC2 via túnel SSH)
# EC2: 3.80.43.96. O cliente usa a porta local 27018.
mongo.uri=mongodb://engdados_app:admin0812&@127.0.0.1:27018/?authSource=admin&directConnection=true&retryWrites=false
mongo.db=universidade_nosql_v2
```

---

## Compilação e Execução (Windows PowerShell)

Dentro da pasta `Trabalho Eng Dados/`:

1. **Compilar o projeto:**
```powershell
.\mvnw.cmd compile
```

2. **Executar a aplicação CLI (`App`):**
```powershell
.\mvnw.cmd exec:java -Dexec.mainClass="br.ufs.engdados.App"
```

Pelo menu interativo é possível:
- Rodar a demonstração completa do CRUD da Parte 1 (PostgreSQL) com teste de rollback transacional;
- Executar a migração inicial das 16 tabelas do PostgreSQL para o MongoDB (`MigradorSqlParaMongo`);
- Rodar a demonstração completa do CRUD da Parte 2 (MongoDB) com teste de bloqueio de integridade referencial;
- Acessar os submenus interativos para inserir, listar, atualizar e remover registros manualmente em cada entidade.

---

## Execução da Parte 2

O MongoDB Community roda na EC2 `3.80.43.96`, no replica set de nó único
`engdados_rs`. A aplicação acessa o banco pela porta local `27018`, que o
SSH encaminha para a porta `27017` da EC2.

Em um terminal, abra o túnel com sua chave SSH autorizada e mantenha a sessão
aberta enquanto usar a aplicação:

```sh
ssh -NT -o ExitOnForwardFailure=yes -i ~/.ssh/SUA_CHAVE.pem \
  -L 127.0.0.1:27018:127.0.0.1:27017 ubuntu@3.80.43.96
```

Use o usuário `engdados_app`, o banco `universidade_nosql_v2` e o banco de
autenticação `admin`. Substitua `SENHA_MONGO_CODIFICADA` no
`config.properties` local pela sua senha com os caracteres reservados
codificados para URI. A senha e a chave SSH ficam fora do repositório.

Com o túnel ativo, compile e abra a aplicação na raiz do projeto:

```sh
mvn compile
sh tools/java-parte2.sh br.ufs.engdados.App
```

A opção **5** abre o CRUD da Parte 2. No Compass, aponte para
`127.0.0.1:27018`, habilite conexão direta e informe a senha no campo de
autenticação. O vídeo será compartilhado pelo Google Drive.

## Preparação do Data Warehouse (Parte 3)

1. Execute `sql/02_create_database_user.sql` no PostgreSQL (cria o schema `dw` no banco atual e o usuário `etl_hop_user`, evitando problemas de permissão `CREATEDB` no AWS RDS).
2. Execute `sql/03_create_star_schema.sql` para criar as dimensões `dim_departamento`, `dim_semestre`, `dim_professor`, `dim_disciplina` e a tabela de fatos `fato_turma`.
3. Coloque os CSVs de [dados.ufs.br/group/ensino](https://dados.ufs.br/group/ensino) em `hop/csv-ufs/` e execute seus pipelines/workflow a partir de `hop/pipelines/`.
