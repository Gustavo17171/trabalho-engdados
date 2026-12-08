package br.ufs.engdados.model.relacional;

import java.time.LocalDate;

public class Professor {

    private String matProfessor;
    private Long cpf;
    private String departamento;
    private String formacao;
    private LocalDate dataAdmissao;
    private String tipoJornadaTrabalho;
    private Double salario;

    public Professor() {
    }

    public Professor(String matProfessor, Long cpf, String departamento, String formacao,
                     LocalDate dataAdmissao, String tipoJornadaTrabalho, Double salario) {
        this.matProfessor = matProfessor;
        this.cpf = cpf;
        this.departamento = departamento;
        this.formacao = formacao;
        this.dataAdmissao = dataAdmissao;
        this.tipoJornadaTrabalho = tipoJornadaTrabalho;
        this.salario = salario;
    }

    public String getMatProfessor() {
        return matProfessor;
    }

    public void setMatProfessor(String matProfessor) {
        this.matProfessor = matProfessor;
    }

    public Long getCpf() {
        return cpf;
    }

    public void setCpf(Long cpf) {
        this.cpf = cpf;
    }

    public String getDepartamento() {
        return departamento;
    }

    public void setDepartamento(String departamento) {
        this.departamento = departamento;
    }

    public String getFormacao() {
        return formacao;
    }

    public void setFormacao(String formacao) {
        this.formacao = formacao;
    }

    public LocalDate getDataAdmissao() {
        return dataAdmissao;
    }

    public void setDataAdmissao(LocalDate dataAdmissao) {
        this.dataAdmissao = dataAdmissao;
    }

    public String getTipoJornadaTrabalho() {
        return tipoJornadaTrabalho;
    }

    public void setTipoJornadaTrabalho(String tipoJornadaTrabalho) {
        this.tipoJornadaTrabalho = tipoJornadaTrabalho;
    }

    public Double getSalario() {
        return salario;
    }

    public void setSalario(Double salario) {
        this.salario = salario;
    }

    @Override
    public String toString() {
        return "Professor{" +
                "matProfessor='" + matProfessor + '\'' +
                ", cpf=" + cpf +
                ", departamento='" + departamento + '\'' +
                ", formacao='" + formacao + '\'' +
                ", dataAdmissao=" + dataAdmissao +
                ", tipoJornadaTrabalho='" + tipoJornadaTrabalho + '\'' +
                ", salario=" + salario +
                '}';
    }
}
