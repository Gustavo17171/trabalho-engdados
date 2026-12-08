package br.ufs.engdados.dao.relacional;

import br.ufs.engdados.config.ConexaoPostgres;
import br.ufs.engdados.model.relacional.Turma;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class TurmaDAO {

    public void inserir(Turma turma) throws SQLException {
        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try {
                if (turma.getIdTurma() != null) {
                    String sql = "INSERT INTO universidade.turma (id_turma, cod_disc, numero, ano, semestre) "
                            + "VALUES (?, ?, ?, ?, ?)";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setInt(1, turma.getIdTurma());
                        ps.setString(2, turma.getCodDisc());
                        definirIntOpcional(ps, 3, turma.getNumero(), Types.INTEGER);
                        definirIntOpcional(ps, 4, turma.getAno(), Types.SMALLINT);
                        definirIntOpcional(ps, 5, turma.getSemestre(), Types.SMALLINT);
                        ps.executeUpdate();
                    }
                } else {
                    sincronizarSequence(conn);
                    String sql = "INSERT INTO universidade.turma (cod_disc, numero, ano, semestre) "
                            + "VALUES (?, ?, ?, ?) RETURNING id_turma";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setString(1, turma.getCodDisc());
                        definirIntOpcional(ps, 2, turma.getNumero(), Types.INTEGER);
                        definirIntOpcional(ps, 3, turma.getAno(), Types.SMALLINT);
                        definirIntOpcional(ps, 4, turma.getSemestre(), Types.SMALLINT);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) {
                                turma.setIdTurma(rs.getInt("id_turma"));
                            }
                        }
                    }
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public List<Turma> listarTodos() throws SQLException {
        String sql = "SELECT id_turma, cod_disc, numero, ano, semestre "
                + "FROM universidade.turma ORDER BY id_turma";
        List<Turma> turmas = new ArrayList<>();

        try (Connection conn = ConexaoPostgres.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                Turma turma = new Turma(
                        rs.getInt("id_turma"),
                        rs.getString("cod_disc"),
                        extrairIntOpcional(rs, "numero"),
                        extrairIntOpcional(rs, "ano"),
                        extrairIntOpcional(rs, "semestre")
                );
                turmas.add(turma);
            }
        }
        return turmas;
    }

    public boolean atualizar(Turma turma) throws SQLException {
        String sql = "UPDATE universidade.turma "
                + "SET cod_disc = COALESCE(?, cod_disc), "
                + "    numero = COALESCE(CAST(? AS INTEGER), numero), "
                + "    ano = COALESCE(CAST(? AS SMALLINT), ano), "
                + "    semestre = COALESCE(CAST(? AS SMALLINT), semestre) "
                + "WHERE id_turma = ?";

        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, turma.getCodDisc());
                definirIntOpcional(ps, 2, turma.getNumero(), Types.INTEGER);
                definirIntOpcional(ps, 3, turma.getAno(), Types.SMALLINT);
                definirIntOpcional(ps, 4, turma.getSemestre(), Types.SMALLINT);
                ps.setInt(5, turma.getIdTurma());

                int linhas = ps.executeUpdate();
                conn.commit();
                return linhas > 0;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public boolean deletar(int idTurma) throws SQLException {
        String sql = "DELETE FROM universidade.turma WHERE id_turma = ?";

        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idTurma);
                int linhas = ps.executeUpdate();
                conn.commit();
                return linhas > 0;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private void sincronizarSequence(Connection conn) throws SQLException {
        String sqlSeq = "SELECT setval('universidade.seq_turma', "
                + "GREATEST(COALESCE((SELECT MAX(id_turma) FROM universidade.turma), 0), 1), "
                + "(SELECT COUNT(*) > 0 FROM universidade.turma))";
        try (PreparedStatement ps = conn.prepareStatement(sqlSeq)) {
            ps.executeQuery();
        }
    }

    private void definirIntOpcional(PreparedStatement ps, int indice, Integer valor, int sqlType)
            throws SQLException {
        if (valor != null) {
            ps.setInt(indice, valor);
        } else {
            ps.setNull(indice, sqlType);
        }
    }

    private Integer extrairIntOpcional(ResultSet rs, String coluna) throws SQLException {
        int val = rs.getInt(coluna);
        return rs.wasNull() ? null : val;
    }
}
