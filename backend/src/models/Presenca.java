
package backend.src.models;

public class Presenca {

    private int id;
    private int idFuncionario;
    private String nomeFuncionario;
    private String estado;
    private String dataHora;

    public Presenca(
            int id,
            int idFuncionario,
            String nomeFuncionario,
            String estado,
            String dataHora
    ) {
        this.id = id;
        this.idFuncionario = idFuncionario;
        this.nomeFuncionario = nomeFuncionario;
        this.estado = estado;
        this.dataHora = dataHora;
    }

    public int getId() {
        return id;
    }

    public int getIdFuncionario() {
        return idFuncionario;
    }

    public String getNomeFuncionario() {
        return nomeFuncionario;
    }
e
    public String getEstado() {
        return estado;
    }

    public String getDataHora() {
        return dataHora;
    }
}
