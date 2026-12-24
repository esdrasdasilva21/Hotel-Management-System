
package backend.src.models;

public class Funcionario {

    private final int id;
    private final String uuid;
    private final String nome;
    private final String bi;
    private final String cargo;
    private final double salario;
    private final String telefone;
    private final String turno;

    public Funcionario(
            int id,
            String uuid,
            String nome,
            String bi,
            String cargo,
            double salario,
            String telefone,
            String turno
    ) {
        this.id = id;
        this.uuid = uuid;
        this.nome = nome;
        this.bi = bi;
        this.cargo = cargo;
        this.salario = salario;
        this.telefone = telefone;
        this.turno = turno;
    }

    public int getId() {
        return id;
    }

    public String getUuid() {
        return uuid;
    }

    public String getNome() {
        return nome;
    }

    public String getBi() {
        return bi;
    }

    public String getCargo() {
        return cargo;
    }

    public double getSalario() {
        return salario;
    }

    public String getTelefone() {
        return telefone;
    }

    public String getTurno() {
        return turno;
    }
}
