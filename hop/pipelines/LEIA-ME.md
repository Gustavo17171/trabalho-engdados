# Parte 3 — Carga do DW da UFS

## Abrir no Apache Hop 2.20.0

1. Extraia o ZIP **dentro de `hop/`** na raiz do repositório. As pastas `csv-ufs/` e `pipelines/` são irmãs. Preserve o `sql/` do repositório.
2. Na instalação do Hop 2.20.0, copie `pipelines/drivers/postgresql-42.7.4.jar` para `lib/jdbc/`. Se houver outro `postgresql-*.jar` nessa pasta, guarde-o fora dela para carregar somente o driver especificado. Use Python 3.8 ou mais recente para o iniciador.
3. A partir da raiz do projeto, abra o Hop com um destes comandos, substituindo o caminho pela pasta onde o Apache Hop foi extraído.

   **Windows (PowerShell)**

   ```powershell
   py -3 .\hop\pipelines\abrir-hop.py "C:\Ferramentas\hop"
   ```

   **Linux/macOS**

   ```sh
   python3 hop/pipelines/abrir-hop.py "/caminho/para/hop"
   ```

4. Informe o usuário autorizado e digite a senha com entrada oculta. O usuário padrão do prompt é `professor`. Se for usar a conta dedicada criada pelo projeto, digite `etl_hop_user` e a senha correspondente. O iniciador também aceita `PG_USER` e `PG_PASSWORD` já definidos na sessão. O arquivo de variáveis fica na pasta temporária privada do usuário e é removido ao fechar o Hop normalmente.
5. Na GUI, confira o projeto `ufs-rds` e o ambiente `rds`. Abra `etl_dw_universidade.hwf` em **File → Open** e escolha a configuração de execução `local`. O nome `local` refere-se ao motor do Hop. A conexão de banco é `DW_Postgres_RDS`, para o banco `postgres` no RDS, com `sslmode=require`.

## Conferir e executar no RDS

- Antes de clicar em **Run**, abra `validar_dw.sql` no Query Tool do pgAdmin 4, conectado ao banco `postgres`. A tabela `dw.fato_turma` precisa estar vazia. Confirme que sua rede pode chegar ao RDS e que a conta de carga possui acesso ao schema `dw`, leitura e escrita nas tabelas necessárias e uso das sequências.
- Execute uma única instância do workflow. Aguarde a ação **Success** e confira as cinco contagens e o resultado `fatos_sem_dimensao = 0`. As contagens de dimensões da consulta são para tabelas inicialmente vazias. Se já houver dimensões, os registros preexistentes podem aumentar o total.
- O workflow atualiza dimensões pelas chaves naturais e faz carga inicial da fato. O DDL oficial da fato não guarda a chave natural da turma. Se já houver fatos, o workflow encerra antes de processar as dimensões. Se houver falha com a fato vazia, confira o log e reexecute após resolver a causa. Se houver fatos, confira o estado com o responsável antes de uma nova carga.
- Para executar pelo Terminal, acrescente `--executar` ao comando do iniciador. Essa opção escreve no destino assim que as credenciais forem aceitas.

## Arquivos e critérios da carga

Os seis CSVs de origem ficam em `csv-ufs/`. Os pipelines leem os CSVs tratados `dw-*.csv` por caminhos relativos. Para gerar novamente os arquivos tratados após trocar as fontes, execute `python3 hop/pipelines/preparar.py` (no Windows, `py -3 hop/pipelines/preparar.py`).

Das 36.737 linhas de turmas, 22.095 se qualificaram e 14.642 ficaram fora da carga. O arquivo `dw-turmas_fora_da_carga.csv` registra linha, arquivo e motivo. O resumo fica em `dw-motivos_fora_da_carga.csv`. A fato faz lookup das quatro chaves substitutas e grava a quantidade de matriculados. Os campos de aprovados, reprovados e média da turma permanecem nulos por falta de valores correspondentes na fonte.
