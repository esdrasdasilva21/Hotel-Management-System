
package backend.src.services;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class AuthService {

     private static final long TEMPO_EXPIRACAO =
            30 * 60 * 1000L;

  private static final long TEMPO_EXPIRACAO_ABSOLUTA =
            8 * 60 * 60 * 1000L;

    public static final String PERFIL_ADMIN = "ADMIN";
    public static final String PERFIL_FUNCIONARIO = "FUNCIONARIO";

    private final String usuarioCorreto;
    private final String senhaCorreta;

    private final ContaFuncionarioService contaFuncionarioService;

    private final Map<String, Sessao> sessoes =
            new ConcurrentHashMap<>();

    private final SecureRandom random = new SecureRandom();

    private static final ScheduledExecutorService
    AGENDADOR_LIMPEZA = Executors.newSingleThreadScheduledExecutor(
                tarefa -> {
                    Thread thread = new Thread(
                            tarefa,
                            "auth-session-cleanup"
                    );
                     thread.setDaemon(true);

                    return thread;
                }
        );


    /**
     * Mantém compatibilidade com a instanciação antiga.
     * Nesta modalidade, apenas o administrador pode autenticar-se.
     */
    public AuthService() {
        this(null);
    }
public AuthService(
        ContaFuncionarioService contaFuncionarioService
) {

    this.contaFuncionarioService = contaFuncionarioService;

    usuarioCorreto = System.getenv("HOTEL_ADMIN_USER");
    senhaCorreta = System.getenv("HOTEL_ADMIN_PASSWORD");

    if (usuarioCorreto == null || usuarioCorreto.isBlank()
            || senhaCorreta == null || senhaCorreta.isBlank()) {

        throw new IllegalStateException(
                "As variáveis de ambiente HOTEL_ADMIN_USER "
                + "e HOTEL_ADMIN_PASSWORD devem estar configuradas."
        );
    }

    AGENDADOR_LIMPEZA.scheduleAtFixedRate(
            this::limparSessoesExpiradas,
            5,
            5,
            TimeUnit.MINUTES
    );
}
    /**
     * Instanciação com suporte à autenticação de funcionários.
     */
    
    /**
     * Autentica o administrador ou um funcionário.
     *
     * Retorna o token da sessão ou null se as credenciais
     * forem inválidas.
     */
    public String autenticar(String usuario, String senha) {

        if (usuario == null || senha == null
                || usuario.isBlank() || senha.isBlank()) {
            return null;
        }

        // 1. Autenticação do administrador.
        if (usuarioCorreto.equals(usuario)
                && senhaCorreta.equals(senha)) {

            return criarSessao(
                    usuario,
                    PERFIL_ADMIN,
                    null
            );
        }

        // 2. Autenticação de funcionários.
        if (contaFuncionarioService != null) {

            ContaFuncionarioService.ContaAutenticada conta =
                    contaFuncionarioService.autenticar(
                            usuario,
                            senha
                    );

            if (conta != null) {

                return criarSessao(
                        conta.usuario(),
                        PERFIL_FUNCIONARIO,
                        conta.uuid()
                );
            }
        }

        return null;
    }

    /**
     * Cria uma sessão com token aleatório.
     */
    private String criarSessao(
            String usuario,
            String perfil,
            String uuidFuncionario
    ) {

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);

        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);

        sessoes.put(
                token,
                new Sessao(
                        usuario,
                        perfil,
                        uuidFuncionario
                )
        );

        return token;
    }

    /**
     * Verifica se o token existe e não expirou.
     * Renova o último acesso da sessão válida.
     */
    public boolean validarToken(String token) {
        return obterSessaoAtiva(token) != null;
    }

/**
 * Remove sessões expiradas por inactividade
 * ou pelo limite absoluto de duração.
 *
 * Protege a execução periódica contra falhas pontuais.
 */
private void limparSessoesExpiradas() {

    try {

        long agora = System.currentTimeMillis();

        sessoes.entrySet().removeIf(entrada -> {

            Sessao sessao = entrada.getValue();

            boolean expirouPorInactividade =
                    agora - sessao.ultimoAcesso
                    >= TEMPO_EXPIRACAO;

            boolean expirouAbsolutamente =
                    agora - sessao.criadaEm
                    >= TEMPO_EXPIRACAO_ABSOLUTA;

            return expirouPorInactividade
                    || expirouAbsolutamente;
        });

    } catch (RuntimeException e) {

        System.err.println(
                "Erro durante a limpeza automática de sessões: "
                + e.getMessage()
        );

        e.printStackTrace(System.err);
    }
}

    /**
     * Obtém uma sessão válida e actualiza o último acesso.
     */
   private Sessao obterSessaoAtiva(String token) {

    if (token == null || token.isBlank()) {
        return null;
    }

    long agora = System.currentTimeMillis();

    return sessoes.computeIfPresent(
            token,
            (chave, sessao) -> {

                boolean expirouPorInactividade =
                        agora - sessao.ultimoAcesso
                        >= TEMPO_EXPIRACAO;

                boolean expirouAbsolutamente =
                        agora - sessao.criadaEm
                        >= TEMPO_EXPIRACAO_ABSOLUTA;

                if (expirouPorInactividade
                        || expirouAbsolutamente) {

                    return null;
                }

                sessao.ultimoAcesso = agora;

                return sessao;
            }
    );
}

    /**
     * Obtém o nome de utilizador associado ao token.
     */
    public String obterUsuario(String token) {

        Sessao sessao = obterSessaoAtiva(token);

        return sessao == null ? null : sessao.usuario;
    }

    /**
     * Obtém o perfil associado ao token.
     */
    public String obterPerfil(String token) {

        Sessao sessao = obterSessaoAtiva(token);

        return sessao == null ? null : sessao.perfil;
    }

    /**
     * Obtém o UUID permanente do funcionário autenticado.
     * Para administradores, retorna null.
     */
    public String obterUuidFuncionario(String token) {

        Sessao sessao = obterSessaoAtiva(token);

        return sessao == null
                ? null
                : sessao.uuidFuncionario;
    }

    /**
     * Verifica se a sessão pertence a um administrador.
     */
    public boolean esAdministrador(String token) {

        return PERFIL_ADMIN.equals(obterPerfil(token));
    }

    /**
     * Verifica se a sessão pertence a um funcionário.
     */
    public boolean esFuncionario(String token) {

        return PERFIL_FUNCIONARIO.equals(obterPerfil(token));
    }

    /**
     * Termina uma sessão específica.
     */
    public void terminarSessao(String token) {

        if (token != null) {
            sessoes.remove(token);
        }
    }

    /**
     * Termina todas as sessões de um funcionário.
     *
     * Útil depois de alterar as credenciais ou desactivar
     * a conta.
     */
    public void terminarSessoesFuncionario(String uuid) {

        if (uuid == null || uuid.isBlank()) {
            return;
        }

        sessoes.entrySet().removeIf(
                entrada -> uuid.equals(
                        entrada.getValue().uuidFuncionario
                )
        );
    }

 private static class Sessao {

    private final String usuario;
    private final String perfil;
    private final String uuidFuncionario;

    private final long criadaEm;

    private volatile long ultimoAcesso;

    private Sessao(
            String usuario,
            String perfil,
            String uuidFuncionario
    ) {

        this.usuario = usuario;
        this.perfil = perfil;
        this.uuidFuncionario = uuidFuncionario;

        long agora = System.currentTimeMillis();

        this.criadaEm = agora;
        this.ultimoAcesso = agora;
    }
}


}