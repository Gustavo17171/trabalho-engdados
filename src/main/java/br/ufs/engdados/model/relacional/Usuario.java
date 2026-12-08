package br.ufs.engdados.model.relacional;

import java.time.LocalDate;
import java.util.List;

public class Usuario {

    private Long cpf;
    private String nome;
    private LocalDate dataNascimento;
    private List<String> email;
    private List<String> telefone;
    private String login;
    private String senha;

    public Usuario() {
    }

    public Usuario(Long cpf, String nome, LocalDate dataNascimento, List<String> email,
                   List<String> telefone, String login, String senha) {
        this.cpf = cpf;
        this.nome = nome;
        this.dataNascimento = dataNascimento;
        this.email = email;
        this.telefone = telefone;
        this.login = login;
        this.senha = senha;
    }

    public Long getCpf() {
        return cpf;
    }

    public void setCpf(Long cpf) {
        this.cpf = cpf;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public LocalDate getDataNascimento() {
        return dataNascimento;
    }

    public void setDataNascimento(LocalDate dataNascimento) {
        this.dataNascimento = dataNascimento;
    }

    public List<String> getEmail() {
        return email;
    }

    public void setEmail(List<String> email) {
        this.email = email;
    }

    public List<String> getTelefone() {
        return telefone;
    }

    public void setTelefone(List<String> telefone) {
        this.telefone = telefone;
    }

    public String getLogin() {
        return login;
    }

    public void setLogin(String login) {
        this.login = login;
    }

    public String getSenha() {
        return senha;
    }

    public void setSenha(String senha) {
        this.senha = senha;
    }

    @Override
    public String toString() {
        return "Usuario{" +
                "cpf=" + cpf +
                ", nome='" + nome + '\'' +
                ", dataNascimento=" + dataNascimento +
                ", email=" + email +
                ", telefone=" + telefone +
                ", login='" + login + '\'' +
                '}';
    }
}
