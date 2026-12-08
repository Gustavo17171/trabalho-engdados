package br.ufs.engdados;

import br.ufs.engdados.config.ConexaoMongo;
import br.ufs.engdados.config.ConexaoPostgres;
import br.ufs.engdados.dao.nosql.CursoMongoDAO;
import br.ufs.engdados.dao.nosql.EstudanteMongoDAO;
import br.ufs.engdados.dao.nosql.UsuarioMongoDAO;
import br.ufs.engdados.dao.nosql.VinculoMongoDAO;
import br.ufs.engdados.dao.relacional.LecionaDAO;
import br.ufs.engdados.dao.relacional.ProfessorDAO;
import br.ufs.engdados.dao.relacional.TurmaDAO;
import br.ufs.engdados.dao.relacional.UsuarioDAO;
import br.ufs.engdados.model.relacional.Leciona;
import br.ufs.engdados.model.relacional.Professor;
import br.ufs.engdados.model.relacional.Turma;
import br.ufs.engdados.model.relacional.Usuario;
import br.ufs.engdados.service.MigradorSqlParaMongo;
import br.ufs.engdados.service.DemonstracaoMongo;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

public class App {

    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        boolean executando = true;

        while (executando) {
            System.out.println("\nMenu Principal");
            System.out.println("1 - Demo CRUD Parte 1 (PostgreSQL + Rollback)");
            System.out.println("2 - Migracao SQL -> MongoDB");
            System.out.println("3 - Demo CRUD Parte 2 (MongoDB local isolado)");
            System.out.println("4 - Menu interativo Parte 1 (PostgreSQL)");
            System.out.println("5 - Menu interativo Parte 2 (MongoDB)");
            System.out.println("0 - Sair");

            switch (lerString(sc, "Opcao: ")) {
                case "1" -> executarTestesParte1();
                case "2" -> executarMigracao();
                case "3" -> executarTestesParte2(sc);
                case "4" -> menuParte1(sc);
                case "5" -> menuParte2(sc);
                case "0" -> executando = false;
                default -> System.out.println("Opcao invalida.");
            }
        }
        sc.close();
    }

    private static void executarTestesParte1() {
        System.out.println("\nDemo Parte 1 (PostgreSQL)...");
        UsuarioDAO usuarioDAO = new UsuarioDAO();
        ProfessorDAO professorDAO = new ProfessorDAO();
        TurmaDAO turmaDAO = new TurmaDAO();
        LecionaDAO lecionaDAO = new LecionaDAO();

        long cpf = 99999999901L;
        String mat = "P9991";
        Integer idTurma = null;

        try {
            Usuario u = new Usuario(cpf, "Usuario Teste Java", LocalDate.of(1990, 5, 10),
                    List.of("teste.java@ufs.br"), List.of("79999990000"), "testejava", "senha123");
            usuarioDAO.inserir(u);
            u.setNome("Usuario Teste Java Atualizado");
            usuarioDAO.atualizar(u);

            Professor p = new Professor(mat, cpf, "DCOMP", "Doutorado",
                    LocalDate.of(2024, 2, 1), "DE", 8500.0);
            professorDAO.inserir(p);
            p.setSalario(9000.0);
            professorDAO.atualizar(p);

            Turma t = new Turma("COMP0311", 99, 2019, 1);
            turmaDAO.inserir(t);
            idTurma = t.getIdTurma();
            t.setNumero(98);
            turmaDAO.atualizar(t);

            lecionaDAO.inserir(new Leciona(idTurma, mat));
            System.out.println("Totais -> usuarios: " + usuarioDAO.listarTodos().size()
                    + ", professores: " + professorDAO.listarTodos().size()
                    + ", turmas: " + turmaDAO.listarTodos().size()
                    + ", leciona: " + lecionaDAO.listarTodos().size());

            lecionaDAO.deletar(idTurma, mat);
            turmaDAO.deletar(idTurma);
            idTurma = null;
            professorDAO.deletar(mat);
            usuarioDAO.deletar(cpf);

            testarRollback(usuarioDAO);
        } catch (Exception e) {
            System.out.println("Erro Parte 1: " + e.getMessage());
            limparTesteParte1(lecionaDAO, turmaDAO, professorDAO, usuarioDAO, idTurma, mat, cpf);
        }
    }

    private static void testarRollback(UsuarioDAO usuarioDAO) throws SQLException {
        long cpfRollback = 99999999988L;
        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO universidade.usuario (cpf, nome, login, senha) VALUES (?, ?, ?, ?)")) {
                    ps.setLong(1, cpfRollback);
                    ps.setString(2, "Usuario Rollback");
                    ps.setString(3, "rollback_test");
                    ps.setString(4, "123");
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO universidade.professor (mat_professor, cpf, departamento) VALUES (?, ?, ?)")) {
                    ps.setString(1, "PRB99");
                    ps.setLong(2, cpfRollback);
                    ps.setString(3, "INEX");
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                System.out.println("Rollback executado apos erro de FK: " + e.getMessage());
            }
        }
        boolean persistido = usuarioDAO.listarTodos().stream()
                .anyMatch(u -> Long.valueOf(cpfRollback).equals(u.getCpf()));
        System.out.println("Registro de rollback persistido? " + persistido);
    }

    private static void limparTesteParte1(LecionaDAO lecionaDAO, TurmaDAO turmaDAO, ProfessorDAO professorDAO,
                                          UsuarioDAO usuarioDAO, Integer idTurma, String matProf, long cpf) {
        try {
            if (idTurma != null) {
                lecionaDAO.deletar(idTurma, matProf);
                turmaDAO.deletar(idTurma);
            }
            professorDAO.deletar(matProf);
            usuarioDAO.deletar(cpf);
        } catch (SQLException ignored) {
        }
    }

    private static void executarMigracao() {
        try {
            new MigradorSqlParaMongo().migrarTudo();
        } catch (Exception e) {
            informarErroMongo(e);
        }
    }

    private static void executarTestesParte2(Scanner sc) {
        try {
            boolean pausar = "1".equals(System.getenv("UFS_MONGO_DEMO_PAUSAR"));
            DemonstracaoMongo.executarLocal(System.getenv("UFS_MONGO_DEMO_DB"), () -> {
                if (pausar) {
                    System.out.print("Pressione Enter para a próxima etapa: ");
                    sc.nextLine();
                }
            });
        } catch (RuntimeException e) {
            System.out.println("Demo interrompida: " + e.getClass().getSimpleName()
                    + ". Confira a configuração local em docs/parte2-execucao.md.");
        }
    }

    private static void menuParte1(Scanner sc) {
        UsuarioDAO usuarioDAO = new UsuarioDAO();
        ProfessorDAO professorDAO = new ProfessorDAO();
        TurmaDAO turmaDAO = new TurmaDAO();
        LecionaDAO lecionaDAO = new LecionaDAO();

        while (true) {
            System.out.println("\nParte 1 (PostgreSQL): 1-Usuario 2-Professor 3-Turma 4-Leciona 0-Voltar");
            switch (lerString(sc, "Opcao: ")) {
                case "1" -> crudUsuarioPg(sc, usuarioDAO);
                case "2" -> crudProfessorPg(sc, professorDAO);
                case "3" -> crudTurmaPg(sc, turmaDAO);
                case "4" -> crudLecionaPg(sc, lecionaDAO);
                case "0" -> { return; }
                default -> System.out.println("Opcao invalida.");
            }
        }
    }

    private static void crudUsuarioPg(Scanner sc, UsuarioDAO dao) {
        try {
            switch (escolherAcao(sc, "Usuario (PostgreSQL)")) {
                case "1" -> {
                    dao.inserir(new Usuario(
                            lerLong(sc, "CPF: "),
                            lerString(sc, "Nome: "),
                            lerDataOpcional(sc, "Nascimento (AAAA-MM-DD ou vazio): "),
                            lerListaOpcional(sc, "Emails (virgula ou vazio): "),
                            lerListaOpcional(sc, "Telefones (virgula ou vazio): "),
                            lerStringOpcional(sc, "Login (ou vazio): "),
                            lerStringOpcional(sc, "Senha (ou vazio): ")));
                    System.out.println("Inserido.");
                }
                case "2" -> dao.listarTodos().forEach(System.out::println);
                case "3" -> {
                    boolean ok = dao.atualizar(new Usuario(
                            lerLong(sc, "CPF: "),
                            lerStringOpcional(sc, "Novo nome (ou vazio): "),
                            lerDataOpcional(sc, "Novo nascimento AAAA-MM-DD (ou vazio): "),
                            lerListaOpcional(sc, "Novos emails (virgula ou vazio): "),
                            lerListaOpcional(sc, "Novos telefones (virgula ou vazio): "),
                            lerStringOpcional(sc, "Novo login (ou vazio): "),
                            lerStringOpcional(sc, "Nova senha (ou vazio): ")));
                    System.out.println(ok ? "Atualizado." : "Nao encontrado.");
                }
                case "4" -> System.out.println(dao.deletar(lerLong(sc, "CPF: ")) ? "Deletado." : "Nao encontrado.");
                case "0" -> { }
                default -> System.out.println("Opcao invalida.");
            }
        } catch (Exception e) {
            System.out.println("Erro: " + e.getMessage());
        }
    }

    private static void crudProfessorPg(Scanner sc, ProfessorDAO dao) {
        try {
            switch (escolherAcao(sc, "Professor (PostgreSQL)")) {
                case "1" -> {
                    dao.inserir(new Professor(
                            lerString(sc, "Matricula: "),
                            lerLongOpcional(sc, "CPF (ou vazio): "),
                            lerStringOpcional(sc, "Departamento (ou vazio): "),
                            lerStringOpcional(sc, "Formacao (Graduação/Especialização/Mestrado/Doutorado): "),
                            lerDataOpcional(sc, "Admissao (AAAA-MM-DD ou vazio): "),
                            lerStringOpcional(sc, "Jornada (20h/40h/DE): "),
                            lerDoubleOpcional(sc, "Salario (ou vazio): ")));
                    System.out.println("Inserido.");
                }
                case "2" -> dao.listarTodos().forEach(System.out::println);
                case "3" -> {
                    boolean ok = dao.atualizar(new Professor(
                            lerString(sc, "Matricula: "),
                            lerLongOpcional(sc, "Novo CPF (ou vazio): "),
                            lerStringOpcional(sc, "Novo depto (ou vazio): "),
                            lerStringOpcional(sc, "Nova formacao (ou vazio): "),
                            lerDataOpcional(sc, "Nova admissao AAAA-MM-DD (ou vazio): "),
                            lerStringOpcional(sc, "Nova jornada (ou vazio): "),
                            lerDoubleOpcional(sc, "Novo salario (ou vazio): ")));
                    System.out.println(ok ? "Atualizado." : "Nao encontrado.");
                }
                case "4" -> System.out.println(dao.deletar(lerString(sc, "Matricula: ")) ? "Deletado." : "Nao encontrado.");
                case "0" -> { }
                default -> System.out.println("Opcao invalida.");
            }
        } catch (Exception e) {
            System.out.println("Erro: " + e.getMessage());
        }
    }

    private static void crudTurmaPg(Scanner sc, TurmaDAO dao) {
        try {
            switch (escolherAcao(sc, "Turma (PostgreSQL)")) {
                case "1" -> {
                    Turma t = new Turma(
                            lerIntOpcional(sc, "ID turma (vazio = auto): "),
                            lerString(sc, "Cod disciplina: "),
                            lerIntOpcional(sc, "Numero (ou vazio): "),
                            lerIntOpcional(sc, "Ano (ou vazio): "),
                            lerIntOpcional(sc, "Semestre (ou vazio): "));
                    dao.inserir(t);
                    System.out.println("Inserida com id_turma=" + t.getIdTurma());
                }
                case "2" -> dao.listarTodos().forEach(System.out::println);
                case "3" -> {
                    boolean ok = dao.atualizar(new Turma(
                            lerInt(sc, "ID turma: "),
                            lerStringOpcional(sc, "Novo cod disciplina (ou vazio): "),
                            lerIntOpcional(sc, "Novo numero (ou vazio): "),
                            lerIntOpcional(sc, "Novo ano (ou vazio): "),
                            lerIntOpcional(sc, "Novo semestre (ou vazio): ")));
                    System.out.println(ok ? "Atualizada." : "Nao encontrada.");
                }
                case "4" -> System.out.println(dao.deletar(lerInt(sc, "ID turma: ")) ? "Deletada." : "Nao encontrada.");
                case "0" -> { }
                default -> System.out.println("Opcao invalida.");
            }
        } catch (Exception e) {
            System.out.println("Erro: " + e.getMessage());
        }
    }

    private static void crudLecionaPg(Scanner sc, LecionaDAO dao) {
        try {
            switch (escolherAcao(sc, "Leciona (PostgreSQL)")) {
                case "1" -> {
                    dao.inserir(new Leciona(lerInt(sc, "ID turma: "), lerString(sc, "Matricula professor: ")));
                    System.out.println("Inserido.");
                }
                case "2" -> dao.listarTodos().forEach(System.out::println);
                case "3" -> {
                    int idAtual = lerInt(sc, "ID turma atual: ");
                    String matAtual = lerString(sc, "Matricula atual: ");
                    boolean ok = dao.atualizar(idAtual, matAtual, new Leciona(
                            lerIntOpcional(sc, "Novo ID turma (ou vazio): "),
                            lerStringOpcional(sc, "Nova matricula (ou vazio): ")));
                    System.out.println(ok ? "Atualizado." : "Nao encontrado.");
                }
                case "4" -> {
                    boolean ok = dao.deletar(lerInt(sc, "ID turma: "), lerString(sc, "Matricula professor: "));
                    System.out.println(ok ? "Deletado." : "Nao encontrado.");
                }
                case "0" -> { }
                default -> System.out.println("Opcao invalida.");
            }
        } catch (Exception e) {
            System.out.println("Erro: " + e.getMessage());
        }
    }

    private static void menuParte2(Scanner sc) {
        try (MongoClient client = ConexaoMongo.criarClient()) {
            MongoDatabase db = ConexaoMongo.getDatabase(client);
            UsuarioMongoDAO usuarioDAO = new UsuarioMongoDAO(client, db);
            CursoMongoDAO cursoDAO = new CursoMongoDAO(client, db);
            EstudanteMongoDAO estudanteDAO = new EstudanteMongoDAO(client, db);
            VinculoMongoDAO vinculoDAO = new VinculoMongoDAO(client, db);

            while (true) {
                System.out.println("\nParte 2 (MongoDB): 1-Usuario 2-Curso 3-Estudante 4-Vinculo 0-Voltar");
                switch (lerString(sc, "Opcao: ")) {
                    case "1" -> crudUsuarioMongo(sc, usuarioDAO);
                    case "2" -> crudCursoMongo(sc, cursoDAO);
                    case "3" -> crudEstudanteMongo(sc, estudanteDAO);
                    case "4" -> crudVinculoMongo(sc, vinculoDAO);
                    case "0" -> { return; }
                    default -> System.out.println("Opcao invalida.");
                }
            }
        } catch (Exception e) {
            informarErroMongo(e);
        }
    }

    private static void crudUsuarioMongo(Scanner sc, UsuarioMongoDAO dao) {
        try {
            switch (escolherAcaoMongo(sc, "Usuario (MongoDB)")) {
                case "1" -> {
                    dao.inserir(new Document("cpf", lerLong(sc, "CPF: "))
                            .append("nome", lerString(sc, "Nome: "))
                            .append("data_nascimento", lerStringOpcional(sc, "Nascimento (AAAA-MM-DD ou vazio): "))
                            .append("email", lerListaOpcional(sc, "Emails (virgula ou vazio): "))
                            .append("telefone", lerListaOpcional(sc, "Telefones (virgula ou vazio): "))
                            .append("login", lerStringOpcional(sc, "Login (ou vazio): "))
                            .append("senha", lerStringOpcional(sc, "Senha (ou vazio): ")));
                    System.out.println("Inserido.");
                }
                case "2" -> dao.listarTodos().forEach(d -> System.out.println(d.toJson()));
                case "3" -> {
                    long cpf = lerLong(sc, "CPF: ");
                    Document campos = new Document();
                    adicionarSeNaoNulo(campos, "nome", lerStringOpcional(sc, "Novo nome (ou vazio): "));
                    lerAlteracaoMongo(sc, campos, "email", texto -> Arrays.stream(texto.split(",")).map(String::trim).toList());
                    lerAlteracaoMongo(sc, campos, "telefone", texto -> Arrays.stream(texto.split(",")).map(String::trim).toList());
                    lerAlteracaoMongo(sc, campos, "login", texto -> texto);
                    lerAlteracaoMongo(sc, campos, "data_nascimento", texto -> texto);
                    lerAlteracaoMongo(sc, campos, "senha", texto -> texto);
                    System.out.println(dao.atualizar(cpf, campos) ? "Atualizado." : "Nao encontrado.");
                }
                case "4" -> System.out.println(dao.deletar(lerLong(sc, "CPF: ")) ? "Deletado." : "Nao encontrado.");
                case "5" -> imprimirResultado(dao.buscarPorCpf(lerLong(sc, "CPF: ")));
                case "0" -> { }
                default -> System.out.println("Opcao invalida.");
            }
        } catch (Exception e) {
            informarErroMongo(e);
        }
    }

    private static void crudCursoMongo(Scanner sc, CursoMongoDAO dao) {
        try {
            switch (escolherAcaoMongo(sc, "Curso (MongoDB)")) {
                case "1" -> {
                    dao.inserir(new Document("idcurso", lerInt(sc, "ID curso: "))
                            .append("nome", lerString(sc, "Nome: "))
                            .append("grau", lerStringOpcional(sc, "Grau (Bacharelado/Licenciatura Plena): "))
                            .append("turno", lerString(sc, "Turno (Matutino/Vespertino/Noturno/Turno Indefinido): "))
                            .append("campus", lerStringOpcional(sc, "Campus (ou vazio): "))
                            .append("nivel", lerStringOpcional(sc, "Nivel (Graduação/Mestrado/Doutorado/Lato): ")));
                    System.out.println("Inserido.");
                }
                case "2" -> dao.listarTodos().forEach(d -> System.out.println(d.toJson()));
                case "3" -> {
                    int id = lerInt(sc, "ID curso: ");
                    Document campos = new Document();
                    adicionarSeNaoNulo(campos, "nome", lerStringOpcional(sc, "Novo nome (ou vazio): "));
                    adicionarSeNaoNulo(campos, "turno", lerStringOpcional(sc, "Novo turno (ou vazio): "));
                    lerAlteracaoMongo(sc, campos, "campus", texto -> texto);
                    lerAlteracaoMongo(sc, campos, "grau", texto -> texto);
                    lerAlteracaoMongo(sc, campos, "nivel", texto -> texto);
                    System.out.println(dao.atualizar(id, campos) ? "Atualizado." : "Nao encontrado.");
                }
                case "4" -> System.out.println(dao.deletar(lerInt(sc, "ID curso: ")) ? "Deletado." : "Nao encontrado.");
                case "5" -> imprimirResultado(dao.buscarPorId(lerInt(sc, "ID curso: ")));
                case "0" -> { }
                default -> System.out.println("Opcao invalida.");
            }
        } catch (Exception e) {
            informarErroMongo(e);
        }
    }

    private static void crudEstudanteMongo(Scanner sc, EstudanteMongoDAO dao) {
        try {
            switch (escolherAcaoMongo(sc, "Estudante (MongoDB)")) {
                case "1" -> {
                    dao.inserir(new Document("mat_estudante", lerString(sc, "Matricula: "))
                            .append("cpf", lerLongOpcional(sc, "CPF existente (ou vazio): "))
                            .append("mc", lerDoubleOpcional(sc, "MC (ou vazio): "))
                            .append("ano_ingresso", lerIntOpcional(sc, "Ano ingresso (ou vazio): ")));
                    System.out.println("Inserido.");
                }
                case "2" -> dao.listarTodos().forEach(d -> System.out.println(d.toJson()));
                case "3" -> {
                    String mat = lerString(sc, "Matricula: ");
                    Document campos = new Document();
                    lerAlteracaoMongo(sc, campos, "cpf", Long::valueOf);
                    lerAlteracaoMongo(sc, campos, "mc", Double::valueOf);
                    lerAlteracaoMongo(sc, campos, "ano_ingresso", Integer::valueOf);
                    System.out.println(dao.atualizar(mat, campos) ? "Atualizado." : "Nao encontrado.");
                }
                case "4" -> System.out.println(dao.deletar(lerString(sc, "Matricula: ")) ? "Deletado." : "Nao encontrado.");
                case "5" -> imprimirResultado(dao.buscarPorMatricula(lerString(sc, "Matricula: ")));
                case "0" -> { }
                default -> System.out.println("Opcao invalida.");
            }
        } catch (Exception e) {
            informarErroMongo(e);
        }
    }

    private static void crudVinculoMongo(Scanner sc, VinculoMongoDAO dao) {
        try {
            switch (escolherAcaoMongo(sc, "Vinculo (MongoDB)")) {
                case "1" -> {
                    String status = lerStringOpcional(sc, "Status (Ativo/Cancelada/Formando/Graduado): ");
                    dao.inserir(new Document("idvinculo", lerInt(sc, "ID vinculo: "))
                            .append("mat_estudante", lerStringOpcional(sc, "Matricula estudante (ou vazio): "))
                            .append("curso", lerIntOpcional(sc, "ID curso (ou vazio): "))
                            .append("data_entrada", lerStringOpcional(sc, "Data entrada (AAAA-MM-DD ou vazio): "))
                            .append("status", status)
                            .append("data_saida", lerStringOpcional(sc, "Data saida (AAAA-MM-DD ou vazio): ")));
                    System.out.println("Inserido.");
                }
                case "2" -> dao.listarTodos().forEach(d -> System.out.println(d.toJson()));
                case "3" -> {
                    int id = lerInt(sc, "ID vinculo: ");
                    Document campos = new Document();
                    lerAlteracaoMongo(sc, campos, "status", texto -> texto);
                    lerAlteracaoMongo(sc, campos, "mat_estudante", texto -> texto);
                    lerAlteracaoMongo(sc, campos, "curso", Integer::valueOf);
                    lerAlteracaoMongo(sc, campos, "data_entrada", texto -> texto);
                    lerAlteracaoMongo(sc, campos, "data_saida", texto -> texto);
                    System.out.println(dao.atualizar(id, campos) ? "Atualizado." : "Nao encontrado.");
                }
                case "4" -> System.out.println(dao.deletar(lerInt(sc, "ID vinculo: ")) ? "Deletado." : "Nao encontrado.");
                case "5" -> imprimirResultado(dao.buscarPorId(lerInt(sc, "ID vinculo: ")));
                case "0" -> { }
                default -> System.out.println("Opcao invalida.");
            }
        } catch (Exception e) {
            informarErroMongo(e);
        }
    }

    private static String escolherAcaoMongo(Scanner sc, String titulo) {
        System.out.println("\nCRUD " + titulo + ": 1-Inserir 2-Listar 3-Atualizar 4-Deletar 5-Buscar 0-Voltar");
        return lerString(sc, "Opcao: ");
    }

    private static void informarErroMongo(Exception erro) {
        if (erro instanceof com.mongodb.MongoException mongo) {
            System.out.println("Erro MongoDB, código " + mongo.getCode() + ".");
        } else if (erro instanceof IllegalArgumentException && !(erro instanceof NumberFormatException)
                || erro instanceof IllegalStateException) {
            System.out.println(erro.getMessage());
        } else {
            System.out.println("Operação inválida (" + erro.getClass().getSimpleName() + ").");
        }
    }

    private static void imprimirResultado(Document doc) {
        System.out.println(doc == null ? "Não encontrado." : doc.toJson());
    }

    private static void lerAlteracaoMongo(Scanner sc, Document campos, String nome,
                                         java.util.function.Function<String, ?> converter) {
        String valor = lerString(sc, nome + " (vazio mantém, :nulo limpa): ");
        if (!valor.isEmpty()) campos.put(nome, valor.equals(":nulo") ? null : converter.apply(valor));
    }

    private static String escolherAcao(Scanner sc, String titulo) {
        System.out.println("\nCRUD " + titulo + ": 1-Inserir 2-Listar 3-Atualizar 4-Deletar 0-Voltar");
        return lerString(sc, "Opcao: ");
    }

    private static void adicionarSeNaoNulo(Document doc, String chave, Object valor) {
        if (valor != null) {
            doc.append(chave, valor);
        }
    }

    private static String lerString(Scanner sc, String prompt) {
        System.out.print(prompt);
        return sc.nextLine().trim();
    }

    private static String lerStringOpcional(Scanner sc, String prompt) {
        String val = lerString(sc, prompt);
        return val.isEmpty() ? null : val;
    }

    private static int lerInt(Scanner sc, String prompt) {
        return Integer.parseInt(lerString(sc, prompt));
    }

    private static Integer lerIntOpcional(Scanner sc, String prompt) {
        String val = lerStringOpcional(sc, prompt);
        return val == null ? null : Integer.parseInt(val);
    }

    private static long lerLong(Scanner sc, String prompt) {
        return Long.parseLong(lerString(sc, prompt));
    }

    private static Long lerLongOpcional(Scanner sc, String prompt) {
        String val = lerStringOpcional(sc, prompt);
        return val == null ? null : Long.parseLong(val);
    }

    private static Double lerDoubleOpcional(Scanner sc, String prompt) {
        String val = lerStringOpcional(sc, prompt);
        return val == null ? null : Double.parseDouble(val);
    }

    private static LocalDate lerDataOpcional(Scanner sc, String prompt) {
        String val = lerStringOpcional(sc, prompt);
        return val == null ? null : LocalDate.parse(val);
    }

    private static List<String> lerListaOpcional(Scanner sc, String prompt) {
        String val = lerStringOpcional(sc, prompt);
        if (val == null) {
            return null;
        }
        return Arrays.stream(val.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
