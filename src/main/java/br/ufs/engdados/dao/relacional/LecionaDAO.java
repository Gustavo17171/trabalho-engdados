package br.ufs.engdados.dao.relacional;

import br.ufs.engdados.config.ConexaoPostgres;
import br.ufs.engdados.model.relacional.Leciona;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class LecionaDAO {

    public void inserir(Leciona leciona) throws SQLException {
        String sql = "INSERT INTO universidade.leciona (id_turma, mat_professor) VALUES (?, ?)";

        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, leciona.getIdTurma());
                ps.setString(2, leciona.getMatProfessor());

                ps.executeUpdate();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public List<Leciona> listarTodos() throws SQLException {
        String sql = "SELECT id_turma, mat_professor "
                + "FROM universidade.leciona ORDER BY id_turma, mat_professor";
        List<Leciona> alocacoes = new ArrayList<>();

        try (Connection conn = ConexaoPostgres.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                Leciona leciona = new Leciona(
                        rs.getInt("id_turma"),
                        rs.getString("mat_professor")
                );
                alocacoes.add(leciona);
            }
        }
        return alocacoes;
    }

    public boolean atualizar(int idTurmaAtual, String matProfessorAtual, Leciona novosDados) throws SQLException {
        String sql = "UPDATE universidade.leciona "
                + "SET id_turma = COALESCE(CAST(? AS INTEGER), id_turma), "
                + "    mat_professor = COALESCE(?, mat_professor) "
                + "WHERE id_turma = ? AND mat_professor = ?";

        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                if (novosDados.getIdTurma() != null) {
                    ps.setInt(1, novosDados.getIdTurma());
                } else {
                    ps.setNull(1, Types.INTEGER);
                }
                ps.setString(2, novosDados.getMatProfessor());
                ps.setInt(3, idTurmaAtual);
                ps.setString(4, matProfessorAtual);

                int linhas = ps.executeUpdate();
                conn.commit();
                return linhas > 0;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public boolean deletar(int idTurma, String matProfessor) throws SQLException {
        String sql = "DELETE FROM universidade.leciona WHERE id_turma = ? AND mat_professor = ?";

        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idTurma);
                ps.setString(2, matProfessor);

                int linhas = ps.executeUpdate();
                conn.commit();
                return linhas > 0;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }
}
