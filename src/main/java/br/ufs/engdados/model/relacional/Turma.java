package br.ufs.engdados.model.relacional;

public class Turma {

    private Integer idTurma;
    private String codDisc;
    private Integer numero;
    private Integer ano;
    private Integer semestre;

    public Turma() {
    }

    public Turma(String codDisc, Integer numero, Integer ano, Integer semestre) {
        this.codDisc = codDisc;
        this.numero = numero;
        this.ano = ano;
        this.semestre = semestre;
    }

    public Turma(Integer idTurma, String codDisc, Integer numero, Integer ano, Integer semestre) {
        this.idTurma = idTurma;
        this.codDisc = codDisc;
        this.numero = numero;
        this.ano = ano;
        this.semestre = semestre;
    }

    public Integer getIdTurma() {
        return idTurma;
    }

    public void setIdTurma(Integer idTurma) {
        this.idTurma = idTurma;
    }

    public String getCodDisc() {
        return codDisc;
    }

    public void setCodDisc(String codDisc) {
        this.codDisc = codDisc;
    }

    public Integer getNumero() {
        return numero;
    }

    public void setNumero(Integer numero) {
        this.numero = numero;
    }

    public Integer getAno() {
        return ano;
    }

    public void setAno(Integer ano) {
        this.ano = ano;
    }

    public Integer getSemestre() {
        return semestre;
    }

    public void setSemestre(Integer semestre) {
        this.semestre = semestre;
    }

    @Override
    public String toString() {
        return "Turma{" +
                "idTurma=" + idTurma +
                ", codDisc='" + codDisc + '\'' +
                ", numero=" + numero +
                ", ano=" + ano +
                ", semestre=" + semestre +
                '}';
    }
}
