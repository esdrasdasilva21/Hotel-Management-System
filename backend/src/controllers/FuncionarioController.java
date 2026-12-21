package backend.src.controllers;


package backend.src.controllers;

import backend.src.models.Funcionario;
import backend.src.services.AuthService;
import backend.src.services.FuncionarioService;
import backend.src.utils.JsonUtil;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class FuncionarioController {

    private final FuncionarioService funcionarioService;
    private final AuthService authService;

    public FuncionarioController(
            FuncionarioService funcionarioService,
            AuthService authService
    ) {
        this.funcionarioService = funcionarioService;
        this.authService = authService;
    }

    public void tratarPedido(HttpExchange exchange) throws IOException {

        try {
            String metodo = exchange.getRequestMethod();
            String caminho = exchange.getRequestURI().getPath();

            // Verificar autenticação
            String token = obterToken(exchange);

            if (!authService.validarToken(token)) {
                responder(exchange, 401, Map.of(
                    "message", "Sessão inválida ou expirada."
                ));
                return;
            }

            // GET /api/funcionarios
            if ("/api/funcionarios".equals(caminho)
                    && "GET".equalsIgnoreCase(metodo)) {

                listar(exchange);
                return;
            }

            // POST /api/funcionarios
            if ("/api/funcionarios".equals(caminho)
                    && "POST".equalsIgnoreCase(metodo)) {

                cadastrar(exchange);
                return;
            }

            // PUT /api/funcionarios/{id}
            // DELETE /api/funcionarios/{id}
            String prefixo = "/api/funcionarios/";

            if (caminho.startsWith(prefixo)) {

                String identificador = caminho.substring(prefixo.length());

                int id;

                try {
                    id = Integer.parseInt(identificador);

                    if (id <= 0 || identificador.contains("/")) {
                        throw new NumberFormatException();
                    }

                } catch (NumberFormatException e) {
                    responder(exchange, 400, Map.of(
                        "message", "Identificador de funcionário inválido."
                    ));
                    return;
                }

                if ("PUT".equalsIgnoreCase(metodo)) {
                    atualizar(exchange, id);
                    return;
                }

                if ("DELETE".equalsIgnoreCase(metodo)) {
                    remover(exchange, id);
                    return;
                }
            }

            responder(exchange, 405, Map.of(
                "message", "Método ou endpoint não permitido."
            ));

        } catch (IllegalArgumentException e) {
            responder(exchange, 400, Map.of(
                "message", e.getMessage()
            ));

        } catch (IOException e) {
            responder(exchange, 500, Map.of(
                "message", "Erro ao aceder aos dados dos funcionários."
            ));
        }
    }

    private void listar(HttpExchange exchange) throws IOException {

        List<Map<String, Object>> resposta = new ArrayList<>();

        for (Funcionario f : funcionarioService.listar()) {
            resposta.add(converterFuncionario(f));
        }

        responder(exchange, 200, resposta);
    }

    private void cadastrar(HttpExchange exchange) throws IOException {

        Map<String, Object> dados = lerCorpo(exchange);

        String nome = obterTexto(dados, "nome");
        String bi = obterTexto(dados, "bi");
        String cargo = obterTexto(dados, "cargo");
        double salario = obterNumero(dados, "salario");
        String telefone = obterTexto(dados, "telefone");
        String turno = obterTexto(dados, "turno");

        Funcionario funcionario = funcionarioService.cadastrar(
            nome, bi, cargo, salario, telefone, turno
        );

        responder(exchange, 201, Map.of(
            "message", "Funcionário cadastrado com sucesso.",
            "funcionario", converterFuncionario(funcionario)
        ));
    }

    private void atualizar(
            HttpExchange exchange,
            int id
    ) throws IOException {

        Map<String, Object> dados = lerCorpo(exchange);

        String nome = obterTexto(dados, "nome");
        String cargo = obterTexto(dados, "cargo");
        double salario = obterNumero(dados, "salario");
        String telefone = obterTexto(dados, "telefone");
        String turno = obterTexto(dados, "turno");

        Funcionario funcionario = funcionarioService.atualizar(
            id, nome, cargo, salario, telefone, turno
        );

        if (funcionario == null) {
            responder(exchange, 404, Map.of(
                "message", "Funcionário não encontrado."
            ));
            return;
        }

        responder(exchange, 200, Map.of(
            "message", "Funcionário actualizado com sucesso.",
            "funcionario", converterFuncionario(funcionario)
        ));
    }

    private void remover(
            HttpExchange exchange,
            int id
    ) throws IOException {

        boolean removido = funcionarioService.remover(id);

        if (!removido) {
            responder(exchange, 404, Map.of(
                "message", "Funcionário não encontrado."
            ));
            return;
        }

        responder(exchange, 200, Map.of(
            "message", "Funcionário removido com sucesso."
        ));
    }

    private String obterToken(HttpExchange exchange) {

        String autorizacao = exchange.getRequestHeaders()
            .getFirst("Authorization");

        if (autorizacao == null
                || !autorizacao.startsWith("Bearer ")) {
            return null;
        }

        return autorizacao.substring(7).trim();
    }

    private Map<String, Object> lerCorpo(
            HttpExchange exchange
    ) throws IOException {

        byte[] bytes = exchange.getRequestBody().readNBytes(65537);

        if (bytes.length > 65536) {
            throw new IllegalArgumentException(
                "O corpo do pedido é demasiado grande."
            );
        }

        String corpo = new String(bytes, StandardCharsets.UTF_8);

        return JsonUtil.parseObject(corpo);
    }

    private String obterTexto(
            Map<String, Object> dados,
            String campo
    ) {

        Object valor = dados.get(campo);

        if (!(valor instanceof String)) {
            throw new IllegalArgumentException(
                "O campo " + campo + " é obrigatório e deve ser texto."
            );
        }

        return (String) valor;
    }

    private double obterNumero(
            Map<String, Object> dados,
            String campo
    ) {

        Object valor = dados.get(campo);

        if (!(valor instanceof Number)) {
            throw new IllegalArgumentException(
                "O campo " + campo + " é obrigatório e deve ser numérico."
            );
        }

        return ((Number) valor).doubleValue();
    }

    private Map<String, Object> converterFuncionario(
            Funcionario f
    ) {

        Map<String, Object> dados = new LinkedHashMap<>();

        dados.put("id", f.getId());
        dados.put("nome", f.getNome());
        dados.put("bi", f.getBi());
        dados.put("cargo", f.getCargo());
        dados.put("salario", f.getSalario());
        dados.put("telefone", f.getTelefone());
        dados.put("turno", f.getTurno());

        return dados;
    }

    private void responder(
            HttpExchange exchange,
            int status,
            Object dados
    ) throws IOException {

        byte[] conteudo = JsonUtil.stringify(dados)
            .getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
            "Content-Type",
            "application/json; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, conteudo.length);
        exchange.getResponseBody().write(conteudo);
        exchange.close();
    }
}
