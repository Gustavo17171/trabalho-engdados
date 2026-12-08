package br.ufs.engdados.dao.relacional;

import br.ufs.engdados.config.ConexaoPostgres;
import br.ufs.engdados.model.relacional.Professor;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class ProfessorDAO {

    public void inserir(Professor professor) throws SQLException {
        String sql = "INSERT INTO universidade.professor "
                + "(mat_professor, cpf, departamento, formacao, data_admissao, tipo_jornada_trabalho, salario) "
                + "VALUES (?, ?, ?, CAST(? AS universidade.tipo_formacao), ?, CAST(? AS universidade.tipo_jornada), ?)";

        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, professor.getMatProfessor());
                definirLongOpcional(ps, 2, professor.getCpf());
                ps.setString(3, professor.getDepartamento());
                ps.setString(4, professor.getFormacao());
                definirData(ps, 5, professor.getDataAdmissao());
                ps.setString(6, professor.getTipoJornadaTrabalho());
                definirDoubleOpcional(ps, 7, professor.getSalario());

                ps.executeUpdate();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public List<Professor> listarTodos() throws SQLException {
        String sql = "SELECT mat_professor, cpf, departamento, formacao, "
                + "data_admissao, tipo_jornada_trabalho, salario "
                + "FROM universidade.professor ORDER BY mat_professor";
        List<Professor> professores = new ArrayList<>();

        try (Connection conn = ConexaoPostgres.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                long cpfVal = rs.getLong("cpf");
                Long cpf = rs.wasNull() ? null : cpfVal;

                Date dataAdm = rs.getDate("data_admissao");

                double salVal = rs.getDouble("salario");
                Double salario = rs.wasNull() ? null : salVal;

                Professor professor = new Professor(
                        rs.getString("mat_professor"),
                        cpf,
                        rs.getString("departamento"),
                        rs.getString("formacao"),
                        dataAdm != null ? dataAdm.toLocalDate() : null,
                        rs.getString("tipo_jornada_trabalho"),
                        salario
                );
                professores.add(professor);
            }
        }
        return professores;
    }

    public boolean atualizar(Professor professor) throws SQLException {
        String sql = "UPDATE universidade.professor "
                + "SET cpf = COALESCE(CAST(? AS NUMERIC), cpf), "
                + "    departamento = COALESCE(?, departamento), "
                + "    formacao = COALESCE(CAST(? AS universidade.tipo_formacao), formacao), "
                + "    data_admissao = COALESCE(CAST(? AS DATE), data_admissao), "
                + "    tipo_jornada_trabalho = COALESCE(CAST(? AS universidade.tipo_jornada), tipo_jornada_trabalho), "
                + "    salario = COALESCE(CAST(? AS DOUBLE PRECISION), salario) "
                + "WHERE mat_professor = ?";

        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                definirLongOpcional(ps, 1, professor.getCpf());
                ps.setString(2, professor.getDepartamento());
                ps.setString(3, professor.getFormacao());
                definirData(ps, 4, professor.getDataAdmissao());
                ps.setString(5, professor.getTipoJornadaTrabalho());
                definirDoubleOpcional(ps, 6, professor.getSalario());
                ps.setString(7, professor.getMatProfessor());

                int linhas = ps.executeUpdate();
                conn.commit();
                return linhas > 0;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public boolean deletar(String matProfessor) throws SQLException {
        String sql = "DELETE FROM universidade.professor WHERE mat_professor = ?";

        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, matProfessor);
                int linhas = ps.executeUpdate();
                conn.commit();
                return linhas > 0;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private void definirLongOpcional(PreparedStatement ps, int indice, Long valor) throws SQLException {
        if (valor != null) {
            ps.setLong(indice, valor);
        } else {
            ps.setNull(indice, Types.NUMERIC);
        }
    }

    private void definirDoubleOpcional(PreparedStatement ps, int indice, Double valor) throws SQLException {
        if (valor != null) {
            ps.setDouble(indice, valor);
        } else {
            ps.setNull(indice, Types.DOUBLE);
        }
    }

    private void definirData(PreparedStatement ps, int indice, java.time.LocalDate data) throws SQLException {
        if (data != null) {
            ps.setDate(indice, Date.valueOf(data));
        } else {
            ps.setNull(indice, Types.DATE);
        }
    }
}
