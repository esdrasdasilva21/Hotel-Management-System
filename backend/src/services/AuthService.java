
package backend.src.services;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public class AuthService {

    private static final long TEMPO_EXPIRACAO =
            30 * 60 * 1000L;

    private final String usuarioCorreto;
    private final String senhaCorreta;

    private final Map<String, Sessao> sessoes =
            new ConcurrentHashMap<>();

    private final SecureRandom random = new SecureRandom();

    public AuthService() {

        usuarioCorreto = System.getenv("HOTEL_ADMIN_USER");
        senhaCorreta = System.getenv("HOTEL_ADMIN_PASSWORD");

        if (usuarioCorreto == null || usuarioCorreto.isBlank()
                || senhaCorreta == null || senhaCorreta.isBlank()) {

            throw new IllegalStateException(
                    "As variáveis de ambiente HOTEL_ADMIN_USER "
                    + "e HOTEL_ADMIN_PASSWORD devem estar configuradas."
            );
        }
    }

    public String autenticar(String usuario, String senha) {

        if (usuario == null || senha == null) {
            return null;
        }

        if (!usuarioCorreto.equals(usuario)
                || !senhaCorreta.equals(senha)) {
            return null;
        }

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);

        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);

        sessoes.put(token, new Sessao(usuario));

        return token;
    }

    public boolean validarToken(String token) {

        if (token == null) {
            return false;
        }

        long agora = System.currentTimeMillis();
        AtomicBoolean valido = new AtomicBoolean(false);

        sessoes.computeIfPresent(token, (chave, sessao) -> {

            if (agora - sessao.ultimoAcesso >= TEMPO_EXPIRACAO) {
                return null;
            }

            sessao.ultimoAcesso = agora;
            valido.set(true);

            return sessao;
        });

        return valido.get();
    }

    public String obterUsuario(String token) {

        if (token == null) {
            return null;
        }

        Sessao sessao = sessoes.get(token);

        return sessao == null ? null : sessao.usuario;
    }

    public void terminarSessao(String token) {

        if (token != null) {
            sessoes.remove(token);
        }
    }

    private static class Sessao {

        private final String usuario;
        private long ultimoAcesso;

        private Sessao(String usuario) {
            this.usuario = usuario;
            this.ultimoAcesso = System.currentTimeMillis();
        }
    }
}
