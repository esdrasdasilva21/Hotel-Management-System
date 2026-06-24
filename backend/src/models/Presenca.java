
package backend.src.models;

public class Presenca {

    private final int id;
    private final int idFuncionario;
    private final String nomeFuncionario;
    private final String estado;
    private final String dataHora;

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

    public String getEstado() {
        return estado;
    }

    public String getDataHora() {
        return dataHora;
    }
}
