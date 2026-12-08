package br.ufs.engdados.model.relacional;

public class Leciona {

    private Integer idTurma;
    private String matProfessor;

    public Leciona() {
    }

    public Leciona(Integer idTurma, String matProfessor) {
        this.idTurma = idTurma;
        this.matProfessor = matProfessor;
    }

    public Integer getIdTurma() {
        return idTurma;
    }

    public void setIdTurma(Integer idTurma) {
        this.idTurma = idTurma;
    }

    public String getMatProfessor() {
        return matProfessor;
    }

    public void setMatProfessor(String matProfessor) {
        this.matProfessor = matProfessor;
    }

    @Override
    public String toString() {
        return "Leciona{" +
                "idTurma=" + idTurma +
                ", matProfessor='" + matProfessor + '\'' +
                '}';
    }
}
