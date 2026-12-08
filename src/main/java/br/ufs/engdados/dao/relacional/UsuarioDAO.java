package br.ufs.engdados.dao.relacional;

import br.ufs.engdados.config.ConexaoPostgres;
import br.ufs.engdados.model.relacional.Usuario;

import java.sql.Array;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class UsuarioDAO {

    public void inserir(Usuario usuario) throws SQLException {
        String sql = "INSERT INTO universidade.usuario "
                + "(cpf, nome, data_nascimento, email, telefone, login, senha) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, usuario.getCpf());
                ps.setString(2, usuario.getNome());
                definirData(ps, 3, usuario.getDataNascimento());
                definirArrayTexto(conn, ps, 4, usuario.getEmail());
                definirArrayTexto(conn, ps, 5, usuario.getTelefone());
                ps.setString(6, usuario.getLogin());
                ps.setString(7, usuario.getSenha());

                ps.executeUpdate();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public List<Usuario> listarTodos() throws SQLException {
        String sql = "SELECT cpf, nome, data_nascimento, email, telefone, login, senha "
                + "FROM universidade.usuario ORDER BY cpf";
        List<Usuario> usuarios = new ArrayList<>();

        try (Connection conn = ConexaoPostgres.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                Date dataNasc = rs.getDate("data_nascimento");
                Usuario usuario = new Usuario(
                        rs.getLong("cpf"),
                        rs.getString("nome"),
                        dataNasc != null ? dataNasc.toLocalDate() : null,
                        extrairListaTexto(rs, "email"),
                        extrairListaTexto(rs, "telefone"),
                        rs.getString("login"),
                        rs.getString("senha")
                );
                usuarios.add(usuario);
            }
        }
        return usuarios;
    }

    public boolean atualizar(Usuario usuario) throws SQLException {
        String sql = "UPDATE universidade.usuario "
                + "SET nome = COALESCE(?, nome), "
                + "    data_nascimento = COALESCE(CAST(? AS DATE), data_nascimento), "
                + "    email = COALESCE(CAST(? AS VARCHAR[]), email), "
                + "    telefone = COALESCE(CAST(? AS VARCHAR[]), telefone), "
                + "    login = COALESCE(?, login), "
                + "    senha = COALESCE(?, senha) "
                + "WHERE cpf = ?";

        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, usuario.getNome());
                definirData(ps, 2, usuario.getDataNascimento());
                definirArrayTexto(conn, ps, 3, usuario.getEmail());
                definirArrayTexto(conn, ps, 4, usuario.getTelefone());
                ps.setString(5, usuario.getLogin());
                ps.setString(6, usuario.getSenha());
                ps.setLong(7, usuario.getCpf());

                int linhas = ps.executeUpdate();
                conn.commit();
                return linhas > 0;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public boolean deletar(Long cpf) throws SQLException {
        String sql = "DELETE FROM universidade.usuario WHERE cpf = ?";

        try (Connection conn = ConexaoPostgres.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, cpf);
                int linhas = ps.executeUpdate();
                conn.commit();
                return linhas > 0;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private void definirData(PreparedStatement ps, int indice, java.time.LocalDate data) throws SQLException {
        if (data != null) {
            ps.setDate(indice, Date.valueOf(data));
        } else {
            ps.setNull(indice, Types.DATE);
        }
    }

    private void definirArrayTexto(Connection conn, PreparedStatement ps, int indice, List<String> valores)
            throws SQLException {
        if (valores != null) {
            Array arraySql = conn.createArrayOf("varchar", valores.toArray(new String[0]));
            ps.setArray(indice, arraySql);
        } else {
            ps.setNull(indice, Types.ARRAY);
        }
    }

    private List<String> extrairListaTexto(ResultSet rs, String coluna) throws SQLException {
        Array arraySql = rs.getArray(coluna);
        if (arraySql == null) {
            return null;
        }
        String[] valores = (String[]) arraySql.getArray();
        return new ArrayList<>(Arrays.asList(valores));
    }
}
